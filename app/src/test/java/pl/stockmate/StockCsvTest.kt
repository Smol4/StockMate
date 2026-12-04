package pl.stockmate

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.data.StockMovement
import pl.stockmate.domain.MeasureUnit
import pl.stockmate.domain.StockCsv
import pl.stockmate.domain.writeStagedCsv
import java.io.IOException
import java.io.OutputStream
import java.io.StringWriter
import java.util.TimeZone

class StockCsvTest {
    @get:Rule val temp = TemporaryFolder()
    private val utc = TimeZone.getTimeZone("UTC")

    @Test fun quotesPolishTextAndNeutralizesFormulas() {
        val writer = StringWriter()
        StockCsv(writer, utc).products(listOf(Product(
            id = 15, name = "Żółć; \"Łódź\"", quantity = 2, createdAt = 0, modifiedAt = 0,
            description = "pierwszy\ndrugi", code = "00019", category = "  =1+1", priceCents = 109
        )))
        val csv = writer.toString()
        assertTrue(csv.startsWith("\uFEFF\"ID produktu\";"))
        assertTrue(csv.contains("\"15\";\"Żółć; \"\"Łódź\"\"\";\"00019\";\"'  =1+1\";\"pierwszy\ndrugi\""))
        assertTrue(csv.contains("\"1,09\";\"2,18\""))
        assertTrue(csv.endsWith("\"1970-01-01 00:00:00 +0000\"\r\n"))
    }

    @Test fun exportsArchivedMovementWithEscapedNoteAndEmptyHistoryWithHeader() {
        val writer = StringWriter()
        val row = StockMovement(4, 1, null, "+Produkt", MeasureUnit.Pieces, MovementType.WZ, 2, 5, 3, 0, "\t@SUM(1)")
        StockCsv(writer, utc).history(listOf(row))
        assertTrue(writer.toString().contains("\"4\";\"'+Produkt\";\"WZ\";\"2\";\"szt.\";\"5\";\"3\""))
        assertTrue(writer.toString().endsWith("\"'\t@SUM(1)\"\r\n"))
        val empty = StringWriter()
        StockCsv(empty, utc).history(emptyList())
        assertEquals(1, empty.toString().windowed(2).count { it == "\r\n" })
    }

    @Test fun reportsWriteFailureAndRemovesTemporaryContent() = runBlocking {
        val directory = temp.newFolder()
        try {
            writeStagedCsv(directory, {
                object : OutputStream() {
                    override fun write(value: Int) { throw IOException("Brak miejsca") }
                }
            }) { it.products(emptyList()) }
            fail("Expected write failure")
        } catch (error: IOException) {
            assertEquals("Brak miejsca", error.message)
            assertTrue(directory.list().orEmpty().isEmpty())
        }
    }
}
