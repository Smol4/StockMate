package pl.stockmate

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.stockmate.data.MovementResult
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.domain.ProductDraft
import pl.stockmate.sync.AppliedChange
import pl.stockmate.sync.ChangeKind
import pl.stockmate.sync.StockChange
import pl.stockmate.sync.SyncConflict
import pl.stockmate.sync.SyncEngine
import pl.stockmate.sync.WarehouseRemote
import pl.stockmate.sync.applyTo
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncEngineTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun offlineChangesSurviveReopeningAndLostAcknowledgement() = runBlocking {
        val name = "warehouse-${UUID.randomUUID()}.db"
        try {
            val id = Room.databaseBuilder(context, StockDatabase::class.java, name).build().withOpenDatabase { db ->
                val repo = ProductRepository(db, account = true)
                assertTrue(repo.save(checkNotNull(ProductDraft(name = "Łożysko", code = "ABC-01").parse()), null))
                val id = repo.products.first().single().id
                assertEquals(MovementResult.Saved, repo.move(id, MovementType.PZ, 5, "Dostawa"))
                assertEquals(MovementResult.Saved, repo.move(id, MovementType.WZ, 2, null))
                assertEquals(3, repo.products.first().single().quantity)
                assertEquals(3, checkNotNull(repo.sync).queue.first().size)
                id
            }
            Room.databaseBuilder(context, StockDatabase::class.java, name).build().withOpenDatabase { db ->
                val repo = ProductRepository(db, account = true)
                val remote = TestCloud()
                val store = checkNotNull(repo.sync)
                val engine = SyncEngine(store, remote)
                remote.dropReply = true
                try {
                    engine.run()
                    fail("The first acknowledgement should be lost")
                } catch (_: IOException) {
                    assertEquals(3, store.queue.first().size)
                }
                engine.run()
                engine.run()
                assertEquals(3L, store.sequence())
                assertEquals(3, remote.events.size)
                assertTrue(store.queue.first().isEmpty())
                assertEquals(3, repo.products.first().single().quantity)
                assertEquals(id, repo.findProductIdByCode("ABC-01"))
                assertEquals(2, repo.history(id, null, true, 100).first().size)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun twoRoomClientsDetectAnOfflineWithdrawalConflictAndCanRetry() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build().withOpenDatabase { first ->
            Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build().withOpenDatabase { second ->
                val a = ProductRepository(first, account = true)
                val b = ProductRepository(second, account = true)
                val remote = TestCloud()
                val bStore = checkNotNull(b.sync)
                val aSync = SyncEngine(checkNotNull(a.sync), remote)
                val bSync = SyncEngine(bStore, remote)
                a.save(checkNotNull(ProductDraft(name = "Śruba", quantity = "5").parse()), null)
                val id = a.products.first().single().id
                aSync.run()
                bSync.run()
                assertEquals(MovementResult.Saved, a.move(id, MovementType.WZ, 4, null))
                assertEquals(MovementResult.Saved, b.move(id, MovementType.WZ, 4, "Klient B"))
                aSync.run()
                bSync.run()
                val conflict = bStore.queue.first().single()
                assertNotNull(conflict.conflict)
                assertEquals(1, b.products.first().single().quantity)
                assertEquals(1, b.history(id, MovementType.WZ, true, 100).first().size)

                a.move(id, MovementType.PZ, 6, null)
                aSync.run()
                bSync.run()
                bStore.resolve(conflict.eventId, retry = true)
                bSync.run()
                aSync.run()
                assertTrue(bStore.queue.first().isEmpty())
                assertEquals(3, a.products.first().single().quantity)
                assertEquals(3, b.products.first().single().quantity)
                assertEquals(2, a.history(id, MovementType.WZ, true, 100).first().size)
            }
        }
    }

    @Test fun guestImportRetainsHistoryAndCompetingImportIsReported() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build().withOpenDatabase { first ->
            Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build().withOpenDatabase { second ->
                val guest = ProductRepository(first)
                guest.save(checkNotNull(ProductDraft(name = "Archiwalny", quantity = "2").parse()), null)
                guest.delete(guest.products.first().single().id)
                guest.save(checkNotNull(ProductDraft(name = "Aktywny", quantity = "3").parse()), null)
                val snapshot = guest.snapshot()
                val account = ProductRepository(second, account = true)
                val store = checkNotNull(account.sync)
                val remote = TestCloud()
                store.prepareImport(snapshot)
                remote.commit(StockChange(ChangeKind.Import, products = snapshot.first, operations = snapshot.second))
                val engine = SyncEngine(store, remote)
                engine.run()
                assertNotNull(store.queue.first().single().conflict)
                store.resolve(store.queue.first().single().eventId, retry = false)
                assertTrue(store.queue.first().isEmpty())
                assertEquals(snapshot, guest.snapshot())
                assertEquals(snapshot, account.snapshot())
                assertEquals(1, remote.events.size)
            }
        }
    }

    private inline fun <T> StockDatabase.withOpenDatabase(block: (StockDatabase) -> T): T = try {
        block(this)
    } finally {
        close()
    }

    private class TestCloud : WarehouseRemote {
        val events = mutableListOf<AppliedChange>()
        private val products = mutableMapOf<Long, Product>()
        var dropReply = false

        override suspend fun pull(after: Long) = events.filter { it.sequence > after }.take(100)

        override suspend fun commit(change: StockChange) {
            if (events.any { it.id == change.id }) return
            val sequence = events.size + 1L
            if (change.kind == ChangeKind.Import) {
                if (events.isNotEmpty()) throw SyncConflict("Already imported")
                change.products.forEach { products[it.id] = it }
                events.add(AppliedChange(change.id, sequence, change.kind, 0, null, null, change.products, change.operations))
            } else {
                val (product, movement) = change.applyTo(products[change.productId])
                if (product == null) products.remove(change.productId) else products[product.id] = product
                events.add(AppliedChange(change.id, sequence, change.kind, change.productId, product, movement))
            }
            if (dropReply) {
                dropReply = false
                throw IOException()
            }
        }
    }
}
