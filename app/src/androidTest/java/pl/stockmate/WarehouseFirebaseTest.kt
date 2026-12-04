package pl.stockmate

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.stockmate.data.MovementResult
import pl.stockmate.data.MovementType
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.domain.ProductDraft
import pl.stockmate.sync.AuthRepository
import pl.stockmate.sync.SyncEngine
import pl.stockmate.sync.decodeChange
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WarehouseFirebaseTest {
    @Test fun twoFirebaseSdkClientsReconcileConcurrentOfflineWithdrawals() = runBlocking {
        assumeTrue(BuildConfig.FIREBASE_EMULATOR)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val options = FirebaseOptions.Builder().setProjectId("demo-stockmate")
            .setApplicationId("1:123456789:android:0123456789abcdef").setApiKey("demo-stockmate").build()
        val firstApp = FirebaseApp.initializeApp(context, options, UUID.randomUUID().toString())
        val secondApp = FirebaseApp.initializeApp(context, options, UUID.randomUUID().toString())
        val firstDb = Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build()
        val secondDb = Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build()
        try {
            withTimeout(90_000) {
                val aAuth = AuthRepository(firstApp, true)
                val bAuth = AuthRepository(secondApp, true)
                val email = "stock-${UUID.randomUUID()}@example.test"
                val password = "demo-only-password!"
                aAuth.register(email, password)
                bAuth.login(email, password)
                val uid = checkNotNull(aAuth.currentUser).uid
                assertEquals(uid, bAuth.currentUser?.uid)
                val remote = aAuth.remote(uid)
                val a = ProductRepository(firstDb, account = true)
                val b = ProductRepository(secondDb, account = true)
                val aStore = checkNotNull(a.sync)
                val bStore = checkNotNull(b.sync)
                val aEngine = SyncEngine(aStore, remote)
                val bEngine = SyncEngine(bStore, bAuth.remote(uid))
                a.save(checkNotNull(ProductDraft(name = "Śruba", quantity = "5", code = "TEST-ABC").parse()), null)
                val product = a.products.first().single()
                val initial = decodeChange(checkNotNull(aStore.next()).payload)
                aEngine.run()
                remote.commit(initial)
                bEngine.run()
                assertEquals(product.id, b.findProductIdByCode("TEST-ABC"))
                assertEquals(MovementResult.Saved, a.move(product.id, MovementType.WZ, 4, null))
                assertEquals(MovementResult.Saved, b.move(product.id, MovementType.WZ, 4, null))
                val aUpload = async { aEngine.run() }
                val bUpload = async { bEngine.run() }
                aUpload.await()
                bUpload.await()
                aEngine.run()
                bEngine.run()
                assertEquals(1, a.products.first().single().quantity)
                assertEquals(1, b.products.first().single().quantity)
                assertEquals(1, a.history(product.id, MovementType.WZ, true, 100).first().size)
                assertEquals(1, b.history(product.id, MovementType.WZ, true, 100).first().size)
                assertEquals(1, (aStore.queue.first() + bStore.queue.first()).count { it.conflict != null })
                assertEquals(2, remote.pull(0).size)
                aAuth.logout()
                assertNull(aAuth.currentUser)
                assertEquals(uid, bAuth.currentUser?.uid)
            }
        } finally {
            firstDb.close()
            secondDb.close()
            firstApp.delete()
            secondApp.delete()
        }
    }
}
