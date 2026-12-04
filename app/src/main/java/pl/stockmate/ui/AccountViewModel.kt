package pl.stockmate.ui

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import pl.stockmate.StockMateApplication
import pl.stockmate.sync.PendingChange
import pl.stockmate.sync.SyncEngine
import pl.stockmate.sync.connection

internal enum class AuthAction { Login, Register, Reset }

internal fun validateCredentials(email: String, password: String, action: AuthAction): String? = when {
    !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(email.trim()) -> "Podaj poprawny adres e-mail."
    action == AuthAction.Register && password.length < 6 -> "Hasło musi mieć co najmniej 6 znaków."
    action == AuthAction.Login && password.isEmpty() -> "Podaj hasło."
    else -> null
}

internal data class SyncStatus(
    val uid: String? = null,
    val busy: Boolean = false,
    val last: Long? = null,
    val message: String? = null,
    val cloudEmpty: Boolean? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountViewModel(private val app: StockMateApplication) : ViewModel() {
    private val auth = app.auth
    private val prefs = app.getSharedPreferences("warehouse_accounts", 0)
    val configured = auth.configured
    val user = auth.users.stateIn(viewModelScope, SharingStarted.Eagerly, auth.currentUser)
    val online = (if (configured) connection(app) else flowOf(false))
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val enabledByUser = MutableStateFlow<String?>(null)
    val enabled = combine(user, enabledByUser) { session, _ ->
        session?.uid?.takeIf { prefs.getBoolean("enabled:$it", false) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val queue = user.flatMapLatest { session ->
        val uid = session?.uid
        val rows = uid?.let { app.warehouse(it).sync?.queue } ?: flowOf(emptyList<PendingChange>())
        rows.map { uid to it }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null to emptyList())

    val guestHasData = combine(app.repository.products, app.repository.history(null, null, true, 1)) { products, history ->
        products.isNotEmpty() || history.isNotEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val mutableSync = MutableStateFlow(SyncStatus())
    val sync = mutableSync.asStateFlow()
    private val manual = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val mutableBusy = MutableStateFlow(false)
    val authBusy = mutableBusy.asStateFlow()
    private val mutableMessage = MutableStateFlow<String?>(null)
    val authMessage = mutableMessage.asStateFlow()

    init {
        viewModelScope.launch {
            combine(user, enabledByUser, online) { session, _, connected ->
                Session(session, session?.let { prefs.getBoolean("enabled:${it.uid}", false) } == true, connected)
            }.distinctUntilChanged().collectLatest { session ->
                val uid = session.user?.uid
                val last = uid?.let { prefs.getLong("last:$it", 0).takeIf { date -> date > 0 } }
                mutableSync.value = SyncStatus(uid = uid, last = last)
                if (uid == null || !session.online) return@collectLatest
                val remote = auth.remote(uid)
                val store = requireNotNull(app.warehouse(uid).sync)
                if (!session.enabled) {
                    manual.onStart { emit(Unit) }.collect {
                        mutableSync.value = try {
                            SyncStatus(uid = uid, last = last, cloudEmpty = withTimeout(15_000) { remote.isEmpty() })
                        } catch (error: Exception) {
                            SyncStatus(uid = uid, last = last, message = syncMessage(error))
                        }
                    }
                    return@collectLatest
                }
                val engine = SyncEngine(store, remote)
                merge(manual, remote.changes, store.queue.map { rows ->
                    rows.filter { it.conflict == null }.map { it.eventId }
                }.distinctUntilChanged().map { Unit }).conflate().collect {
                    mutableSync.value = mutableSync.value.copy(busy = true, message = null)
                    try {
                        var attempt = 0
                        while (true) {
                            try {
                                withTimeout(45_000) { engine.run() }
                                break
                            } catch (error: Exception) {
                                if (!temporary(error) || attempt >= 2) throw error
                                delay(1_000L shl attempt++)
                            }
                        }
                        val completed = System.currentTimeMillis()
                        prefs.edit().putLong("last:$uid", completed).apply()
                        mutableSync.value = SyncStatus(uid = uid, last = completed, cloudEmpty = store.sequence() == 0L)
                    } catch (error: Exception) {
                        mutableSync.value = mutableSync.value.copy(busy = false, message = syncMessage(error))
                    }
                }
            }
        }
    }

    fun authenticate(action: AuthAction, email: String, password: String) {
        if (!configured || !mutableBusy.compareAndSet(false, true)) return
        mutableMessage.value = validateCredentials(email, password, action)
        if (mutableMessage.value != null) {
            mutableBusy.value = false
            return
        }
        viewModelScope.launch {
            try {
                when (action) {
                    AuthAction.Login -> auth.login(email.trim(), password)
                    AuthAction.Register -> auth.register(email.trim(), password)
                    AuthAction.Reset -> {
                        auth.reset(email.trim())
                        mutableMessage.value = "Jeśli konto istnieje, otrzymasz wiadomość z instrukcją."
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableMessage.value = when (error) {
                    is FirebaseNetworkException -> "Brak połączenia z internetem."
                    is FirebaseTooManyRequestsException -> "Zbyt wiele prób. Spróbuj później."
                    is FirebaseAuthException -> when (error.errorCode) {
                        "ERROR_INVALID_EMAIL" -> "Podaj poprawny adres e-mail."
                        "ERROR_WEAK_PASSWORD" -> "Hasło jest zbyt słabe."
                        "ERROR_EMAIL_ALREADY_IN_USE" -> "Nie można zarejestrować tego adresu. Spróbuj się zalogować."
                        "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                            if (action == AuthAction.Reset) "Jeśli konto istnieje, otrzymasz wiadomość z instrukcją."
                            else "Niepoprawny adres e-mail lub hasło."
                        else -> "Nie udało się uwierzytelnić. Spróbuj ponownie."
                    }
                    else -> "Nie udało się skontaktować z usługą kont."
                }
            } finally {
                mutableBusy.value = false
            }
        }
    }

    fun clearMessage() { mutableMessage.value = null }

    fun logout() {
        auth.logout()
        clearMessage()
    }

    fun enable() {
        val uid = user.value?.uid ?: return
        prefs.edit().putBoolean("enabled:$uid", true).apply()
        enabledByUser.value = uid
    }

    fun refresh() { manual.tryEmit(Unit) }

    fun importGuest() {
        val uid = user.value?.uid ?: return
        if (mutableSync.value.uid != uid || mutableSync.value.cloudEmpty != true || !online.value || mutableSync.value.busy) return
        mutableSync.value = mutableSync.value.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val snapshot = app.repository.snapshot()
                    if (auth.currentUser?.uid != uid) return@withContext
                    requireNotNull(app.warehouse(uid).sync).prepareImport(snapshot)
                }
                if (auth.currentUser?.uid == uid) {
                    if (enabled.value == uid) refresh() else enable()
                }
            } catch (error: IllegalStateException) {
                mutableSync.value = mutableSync.value.copy(busy = false, message = error.message)
            } catch (error: SQLException) {
                mutableSync.value = mutableSync.value.copy(busy = false, message = syncMessage(error))
            }
        }
    }

    fun resolve(entry: PendingChange, retry: Boolean) {
        val uid = user.value?.uid ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (auth.currentUser?.uid == uid) app.warehouse(uid).sync?.resolve(entry.eventId, retry)
                }
                refresh()
            } catch (error: SQLException) {
                mutableSync.value = mutableSync.value.copy(message = syncMessage(error))
            }
        }
    }

    private data class Session(val user: FirebaseUser?, val enabled: Boolean, val online: Boolean)
}

private fun temporary(error: Exception): Boolean = error is TimeoutCancellationException ||
    error is FirebaseNetworkException ||
    error is FirebaseFirestoreException && error.code in setOf(
        FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED
    )

private fun syncMessage(error: Exception): String {
    if (error is CancellationException && error !is TimeoutCancellationException) throw error
    return when {
        temporary(error) -> "Połączenie z Firebase zostało przerwane. Zmiany pozostają w kolejce."
        error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Firestore odrzucił dostęp. Sprawdź reguły i sesję konta."
        error is SQLException -> "Nie udało się odczytać lub zapisać magazynu na urządzeniu."
        else -> "Nie udało się zsynchronizować magazynu. Zmiany pozostają w kolejce."
    }
}
