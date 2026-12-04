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
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.data.StockMovement
import pl.stockmate.domain.MeasureUnit
import pl.stockmate.domain.MovementCounts
import pl.stockmate.domain.ProductDraft
import pl.stockmate.domain.ReportRange
import pl.stockmate.domain.summarizeStock

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnalyticsStorageTest {
    @Test fun queriesRoomForUpdatedStockAndFiltersOperationsPrecisely() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, StockDatabase::class.java).build()
        try {
            val repo = ProductRepository(database)
            repo.save(requireNotNull(ProductDraft(name = "Śruba", price = "2,51", minimum = "2").parse()), null)
            val product = repo.products.first().single()
            assertEquals(MovementResult.Saved, repo.move(product.id, MovementType.PZ, 4, null))
            assertEquals(1004.toBigInteger(), summarizeStock(repo.products.first()).totalValue)
            assertEquals(MovementResult.Saved, repo.move(product.id, MovementType.WZ, 2, null))
            val state = summarizeStock(repo.products.first())
            assertEquals(502.toBigInteger(), state.totalValue)
            assertEquals(listOf(product.id), state.lowStock.map { it.id })
            assertEquals(MovementCounts(1, 1), repo.movementCounts(ReportRange(0, Long.MAX_VALUE)).first())
            for (stamp in listOf(10L, 20L, 30L)) {
                database.movements().insert(StockMovement(
                    productId = product.id, liveProductId = product.id, productName = product.name,
                    unit = MeasureUnit.Pieces, type = MovementType.WZ,
                    quantity = 1, beforeQuantity = 2, afterQuantity = 1, occurredAt = stamp, note = null
                ))
            }
            val range = ReportRange(20, 30)
            assertEquals(listOf(20L), repo.movementsInRange(range).first().map { it.occurredAt })
            assertEquals(MovementCounts(0, 1), repo.movementCounts(range).first())
            repo.delete(product.id)
            assertTrue(repo.exportProducts().isEmpty())
            val archived = repo.exportMovements(range).single()
            assertEquals(product.name, archived.productName)
            assertNull(archived.liveProductId)
        } finally {
            database.close()
        }
    }
}
