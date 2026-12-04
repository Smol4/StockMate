package pl.stockmate

import android.app.Application
import androidx.room.Room
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.data.migrateStock1To2
import pl.stockmate.data.migrateStock2To3
import pl.stockmate.data.migrateStock3To4
import pl.stockmate.sync.AuthRepository
import java.security.MessageDigest

class StockMateApplication : Application() {
    internal val auth by lazy {
        val firebase = if (BuildConfig.FIREBASE_EMULATOR) {
            val options = FirebaseOptions.Builder().setProjectId("demo-stockmate")
                .setApplicationId("1:123456789:android:0123456789abcdef").setApiKey("demo-stockmate").build()
            FirebaseApp.getApps(this).firstOrNull { it.name == "stockmate-emulator" }
                ?: FirebaseApp.initializeApp(this, options, "stockmate-emulator")
        } else FirebaseApp.getApps(this).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        AuthRepository(firebase, BuildConfig.FIREBASE_EMULATOR)
    }
    val repository by lazy { ProductRepository(open("stockmate.db")) }
    private val accounts = mutableMapOf<String, ProductRepository>()

    @Synchronized
    internal fun warehouse(uid: String?): ProductRepository {
        if (uid == null) return repository
        return accounts.getOrPut(uid) {
            val hash = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray(Charsets.UTF_8))
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
            ProductRepository(open("stockmate-account-$hash.db"), account = true)
        }
    }

    private fun open(name: String) = Room.databaseBuilder(this, StockDatabase::class.java, name)
        .addMigrations(migrateStock1To2, migrateStock2To3, migrateStock3To4)
        .build()
}
