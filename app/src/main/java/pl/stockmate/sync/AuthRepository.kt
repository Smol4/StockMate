package pl.stockmate.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

internal class AuthRepository(app: FirebaseApp?, emulator: Boolean) {
    private val auth = app?.let { FirebaseAuth.getInstance(it) }?.apply {
        if (emulator) useEmulator("10.0.2.2", 9099)
        useAppLanguage()
    }
    private val firestore by lazy {
        app?.let {
            FirebaseFirestore.getInstance(it).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
                if (emulator) useEmulator("10.0.2.2", 8080)
            }
        }
    }
    val configured = auth != null
    val currentUser: FirebaseUser? get() = auth?.currentUser
    val users: Flow<FirebaseUser?> = if (auth == null) flowOf(null) else callbackFlow<FirebaseUser?> {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun register(email: String, password: String) {
        requireNotNull(auth).createUserWithEmailAndPassword(email, password).await()
    }

    suspend fun login(email: String, password: String) {
        requireNotNull(auth).signInWithEmailAndPassword(email, password).await()
    }

    suspend fun reset(email: String) {
        requireNotNull(auth).sendPasswordResetEmail(email).await()
    }

    fun logout() { auth?.signOut() }
    fun remote(uid: String) = CloudWarehouse(requireNotNull(firestore), uid)
}

internal fun connection(context: Context): Flow<Boolean> = callbackFlow {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val defaultCallback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
    fun validated(capabilities: NetworkCapabilities?) =
        capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    trySend(validated(connectivity.getNetworkCapabilities(connectivity.activeNetwork)))
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            if (defaultCallback) trySend(false)
            else {
                val current = connectivity.activeNetwork
                trySend(current != network && validated(connectivity.getNetworkCapabilities(current)))
            }
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (defaultCallback || connectivity.activeNetwork == network) trySend(validated(capabilities))
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) connectivity.registerDefaultNetworkCallback(callback)
    else connectivity.registerNetworkCallback(
        NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback
    )
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
}
