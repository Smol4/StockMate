package pl.stockmate

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.data.migrateStock1To2
import pl.stockmate.data.migrateStock2To3
import pl.stockmate.data.migrateStock3To4
import pl.stockmate.domain.DEFAULT_CATEGORY
import pl.stockmate.domain.MeasureUnit
import pl.stockmate.domain.ProductDraft

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StockDatabaseTest {
    @Test fun migratesExistingProductsAndUpdatesRealDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = "migration-test.db"
        context.openOrCreateDatabase(file, Context.MODE_PRIVATE, null).use { old ->
            old.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, quantity INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
            old.execSQL("INSERT INTO products VALUES (7, 'Karton', 8, 1234), (8, 'Taśma', 3, 1500)")
            old.version = 1
        }
        val database = Room.databaseBuilder(context, StockDatabase::class.java, file)
            .addMigrations(migrateStock1To2, migrateStock2To3, migrateStock3To4).build()
        try {
            val repository = ProductRepository(database)
            val migrated = repository.products.first()
            assertEquals(2, migrated.size)
            assertTrue(migrated.all { it.code == null })
            val original = migrated.first { it.id == 7L }
            assertEquals("Karton", original.name)
            assertEquals(8, original.quantity)
            assertEquals(1234L, original.createdAt)
            assertEquals(original.createdAt, original.modifiedAt)
            assertEquals(DEFAULT_CATEGORY, original.category)
            assertEquals(MeasureUnit.Pieces, original.unit)
            assertEquals(0L, original.priceCents)

            val draft = ProductDraft(
                name = "Karton duży", description = "Opakowanie", code = " 001234 ",
                category = "Dostawa", quantity = "2", unit = MeasureUnit.Kilograms,
                price = "12,99", minimum = "3"
            )
            val input = requireNotNull(draft.parse())
            assertTrue(repository.save(input, original))
            val edited = repository.products.first().first { it.id == original.id }
            assertEquals(original.createdAt, edited.createdAt)
            assertTrue(edited.modifiedAt > edited.createdAt)
            assertEquals("Opakowanie", edited.description)
            assertEquals("001234", edited.code)
            assertEquals(1299L, edited.priceCents)
            assertEquals(8, edited.quantity)
            assertEquals(MeasureUnit.Pieces, edited.unit)
            assertTrue(repository.history(null, null, true, 50).first().isEmpty())
            assertTrue(repository.save(input, edited))
            try {
                repository.save(requireNotNull(draft.copy(name = "Inny produkt").parse()), null)
                fail("Oczekiwano błędu unikalności kodu")
            } catch (_: SQLiteConstraintException) {
                assertEquals(2, repository.products.first().size)
            }
            assertTrue(repository.delete(edited.id))
            assertFalse(repository.delete(edited.id))
            assertEquals(listOf(8L), repository.products.first().map { it.id })
        } finally {
            database.close()
            context.deleteDatabase(file)
        }
    }
}
