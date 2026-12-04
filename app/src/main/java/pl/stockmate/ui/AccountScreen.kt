package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import pl.stockmate.sync.ChangeKind
import pl.stockmate.sync.PendingChange
import pl.stockmate.sync.decodeChange
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AccountScreen(model: AccountViewModel) {
    val user by model.user.collectAsStateWithLifecycle()
    val connected by model.online.collectAsStateWithLifecycle()
    val enabledFor by model.enabled.collectAsStateWithLifecycle()
    val queue by model.queue.collectAsStateWithLifecycle()
    val sync by model.sync.collectAsStateWithLifecycle()
    val uid = user?.uid
    val enabled = uid != null && enabledFor == uid
    val changes = queue.second.takeIf { uid != null && queue.first == uid }.orEmpty()
    val status = sync.takeIf { it.uid == uid } ?: SyncStatus()
    val localData by model.guestHasData.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf<AuthAction?>(null) }
    var confirmImport by rememberSaveable(uid) { mutableStateOf(false) }
    var confirmChange by remember(uid) { mutableStateOf<Pair<PendingChange, Boolean>?>(null) }
    val pending = changes.count { it.conflict == null }
    val conflicts = changes.filter { it.conflict != null }

    Text("Konto i synchronizacja", style = MaterialTheme.typography.titleLarge)
    if (!model.configured) {
        Text("Tryb lokalny. Firebase nie jest skonfigurowany w tej wersji.")
        return
    }
    if (user == null) {
        Text("Tryb lokalny · bez konta")
        if (mode == null) {
            Button(onClick = { mode = AuthAction.Login }) { Text("Zaloguj się") }
        } else {
            CredentialsForm(requireNotNull(mode), model, { mode = it }, { mode = null })
        }
        return
    }

    Text(user?.email.orEmpty(), style = MaterialTheme.typography.titleMedium)
    Text(if (connected) "Internet dostępny" else "Brak internetu")
    Text("Oczekujące zmiany: $pending")
    val last = status.last?.let { DateFormat.getDateTimeInstance().format(Date(it)) }
    Text("Ostatnia synchronizacja: ${last ?: "brak"}")
    val label = when {
        conflicts.isNotEmpty() -> "Konflikt danych wymagający działania"
        status.busy -> "Synchronizacja w toku"
        !connected && enabled -> "Oczekiwanie na internet"
        status.message != null && enabled -> "Błąd synchronizacji"
        !enabled -> "Synchronizacja wyłączona"
        pending != 0 -> "Oczekujące lokalne zmiany"
        status.last != null -> "Dane zsynchronizowane"
        else -> "Oczekiwanie na pierwszą synchronizację"
    }
    Text(label, color = if (conflicts.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    status.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    if (!enabled) {
        Text("Magazyn konta jest oddzielny od magazynu lokalnego.")
        Button(onClick = model::enable, enabled = !status.busy) { Text("Włącz synchronizację") }
    }
    if (localData) {
        when (status.cloudEmpty) {
            true -> OutlinedButton(onClick = { confirmImport = true }, enabled = connected && !status.busy) {
                Text("Importuj lokalny magazyn na konto")
            }
            false -> Text("Konto ma już magazyn w chmurze. Dane lokalne są dostępne po wylogowaniu.")
            null -> Text("Dostępność importu wymaga sprawdzenia magazynu w chmurze.")
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = model::refresh, enabled = connected && !status.busy) {
            Text(if (enabled) "Synchronizuj teraz" else "Sprawdź dane w chmurze")
        }
        TextButton(onClick = {
            mode = null
            confirmImport = false
            confirmChange = null
            model.logout()
        }) { Text("Wyloguj się") }
    }

    conflicts.forEach { entry ->
        val change = remember(entry.payload) { decodeChange(entry.payload) }
        val description = when (change.kind) {
            ChangeKind.Import -> "Import magazynu lokalnego"
            ChangeKind.Move -> change.movement?.let { "${it.type.name} · ${it.productName} · ${it.quantity} ${it.unit.label}" }
            else -> change.product?.name ?: change.expected?.name
        }
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(description ?: "Zmiana produktu", style = MaterialTheme.typography.titleSmall)
                Text(entry.conflict.orEmpty())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { confirmChange = entry to true }, enabled = !status.busy) { Text("Ponów zmianę") }
                    TextButton(onClick = { confirmChange = entry to false }, enabled = !status.busy) { Text("Odrzuć zmianę") }
                }
            }
        }
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Import lokalnych danych") },
            text = { Text("Produkty i historia z trybu lokalnego zostaną skopiowane na to konto Firebase.") },
            confirmButton = { TextButton(onClick = { confirmImport = false; model.importGuest() }) { Text("Importuj do chmury") } },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Anuluj") } }
        )
    }
    confirmChange?.let { (entry, retry) ->
        AlertDialog(
            onDismissRequest = { confirmChange = null },
            title = { Text(if (retry) "Ponowić zmianę?" else "Odrzucić oczekującą zmianę?") },
            text = { Text(if (retry) "Aplikacja ponownie sprawdzi zmianę względem aktualnego stanu konta."
                else "Zostanie zachowana wersja z konta i pozostałe oczekujące zmiany.") },
            confirmButton = { TextButton(onClick = { confirmChange = null; model.resolve(entry, retry) }) {
                Text(if (retry) "Ponów" else "Odrzuć")
            } },
            dismissButton = { TextButton(onClick = { confirmChange = null }) { Text("Anuluj") } }
        )
    }
}

@Composable
private fun CredentialsForm(mode: AuthAction, model: AccountViewModel, onMode: (AuthAction) -> Unit, onClose: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember(mode) { mutableStateOf("") }
    val busy by model.authBusy.collectAsStateWithLifecycle()
    val message by model.authMessage.collectAsStateWithLifecycle()
    val title = when (mode) {
        AuthAction.Login -> "Logowanie"
        AuthAction.Register -> "Rejestracja"
        AuthAction.Reset -> "Przywracanie hasła"
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
        label = { Text("Adres e-mail") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
    if (mode != AuthAction.Reset) {
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
            label = { Text("Hasło") }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    }
    message?.let { Text(it) }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Button(onClick = { model.authenticate(mode, email, password) }, enabled = !busy) {
        Text(when (mode) {
            AuthAction.Login -> "Zaloguj"
            AuthAction.Register -> "Utwórz konto"
            AuthAction.Reset -> "Wyślij link"
        })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mode != AuthAction.Register) TextButton(onClick = {
            model.clearMessage(); onMode(AuthAction.Register)
        }, enabled = !busy) { Text("Zarejestruj się") }
        if (mode != AuthAction.Reset) TextButton(onClick = {
            model.clearMessage(); onMode(AuthAction.Reset)
        }, enabled = !busy) { Text("Nie pamiętam hasła") }
        if (mode != AuthAction.Login) TextButton(onClick = {
            model.clearMessage(); onMode(AuthAction.Login)
        }, enabled = !busy) { Text("Wróć do logowania") }
        TextButton(onClick = { model.clearMessage(); onClose() }, enabled = !busy) { Text("Kontynuuj lokalnie") }
    }
}
