package pl.stockmate

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.stockmate.data.*
import pl.stockmate.domain.ProductDraft

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StockMovementTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val filename = "movements-test.db"
    private lateinit var database: StockDatabase
    private lateinit var repo: ProductRepository

    @Before fun open() {
        database = Room.databaseBuilder(context, StockDatabase::class.java, filename).build()
        repo = ProductRepository(database)
    }

    @After fun close() {
        database.close()
        context.deleteDatabase(filename)
    }

    @Test fun recordsReceiptAndIssuesUntilZero() = runBlocking {
        val id = product()
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.PZ, 15, " Dostawa "))
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.WZ, 3, null))
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.WZ, 12, "   "))
        assertEquals(0, repo.products.first().single().quantity)
        val rows = repo.history(null, null, false, 10).first()
        assertEquals(listOf(0, 15, 12), rows.map { it.beforeQuantity })
        assertEquals(listOf(15, 12, 0), rows.map { it.afterQuantity })
        assertEquals(listOf("Dostawa", null, null), rows.map { it.note })
    }

    @Test fun rejectsInvalidOverstockAndOverflowWithoutWriting() = runBlocking {
        val id = product()
        for (type in MovementType.entries) {
            for (quantity in listOf(0, -1)) {
                assertEquals(MovementResult.InvalidQuantity, repo.move(id, type, quantity, null))
            }
        }
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.PZ, 15, null))
        assertEquals(MovementResult.InsufficientStock, repo.move(id, MovementType.WZ, 20, null))
        assertEquals(MovementResult.Overflow, repo.move(id, MovementType.PZ, Int.MAX_VALUE, null))
        assertEquals(15, repo.products.first().single().quantity)
        assertEquals(1, repo.history(null, null, true, 10).first().size)
    }

    @Test fun rollsBackQuantityIfWritingHistoryFails() = runBlocking {
        val id = product()
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject_movement BEFORE INSERT ON stock_movements BEGIN SELECT RAISE(ABORT, 'test'); END"
        )
        try {
            repo.move(id, MovementType.PZ, 1, null)
            fail("Oczekiwano wycofania transakcji")
        } catch (_: SQLiteException) {
            assertEquals(0, repo.products.first().single().quantity)
            assertTrue(repo.history(null, null, true, 10).first().isEmpty())
        }
    }

    @Test fun serializesConcurrentReceiptsAndIssues() = runBlocking {
        val id = product()
        val receipts = (1..16).map { async { repo.move(id, MovementType.PZ, 1, null) } }.awaitAll()
        assertTrue(receipts.all { it == MovementResult.Saved })
        val issues = (1..20).map { async { repo.move(id, MovementType.WZ, 1, null) } }.awaitAll()
        assertEquals(16, issues.count { it == MovementResult.Saved })
        assertEquals(4, issues.count { it == MovementResult.InsufficientStock })
        val rows = repo.history(id, null, false, 50).first()
        assertEquals(32, rows.size)
        assertTrue(rows.zipWithNext().all { (previous, next) -> previous.afterQuantity == next.beforeQuantity })
        assertEquals(0, repo.products.first().single().quantity)
    }

    @Test fun retainsSnapshotsAndFiltersAfterReopening() = runBlocking {
        val id = product()
        val other = product("Pojemnik")
        val before = repo.products.first().first { it.id == id }
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.PZ, 9, null))
        assertTrue(repo.save(requireNotNull(ProductDraft(name = "Karton duży", quantity = "99").parse()), before))
        assertEquals(9, repo.products.first().first { it.id == id }.quantity)
        assertEquals(MovementResult.Saved, repo.move(id, MovementType.WZ, 2, "Test"))
        assertEquals(MovementResult.Saved, repo.move(other, MovementType.PZ, 5, null))
        assertTrue(repo.delete(id))
        database.close()
        open()

        assertEquals(5, repo.products.first().single().quantity)
        val oldest = repo.history(id, null, false, 10).first()
        assertEquals(listOf("Karton", "Karton duży"), oldest.map { it.productName })
        assertTrue(oldest.all { it.liveProductId == null && it.productId == id })
        assertEquals(oldest.reversed(), repo.history(id, null, true, 10).first())
        assertEquals(listOf(oldest.last()), repo.history(id, MovementType.WZ, false, 10).first())
        assertEquals(listOf(oldest.first()), repo.history(id, MovementType.PZ, false, 1).first())
        assertEquals(2, repo.history(null, MovementType.PZ, true, 10).first().size)
        assertEquals(setOf(id, other), repo.historyProducts.first().map { it.productId }.toSet())
    }

    private suspend fun product(name: String = "Karton"): Long {
        assertTrue(repo.save(requireNotNull(ProductDraft(name = name).parse()), null))
        return repo.products.first().first { it.name == name }.id
    }
}
