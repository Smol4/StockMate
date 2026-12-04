package pl.stockmate

import org.junit.Assert.*
import org.junit.Test
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.data.StockMovement
import pl.stockmate.domain.*
import java.math.BigInteger
import java.util.TimeZone

class StockReportsTest {
    @Test fun usesExactValuesAndKeepsUnitsAndAlertsSeparate() {
        val items = listOf(
            Product(id = 1, name = "Śruba", quantity = 3, minimum = 3, priceCents = 105, category = "Metal"),
            Product(id = 2, name = "Farba", quantity = 2, priceCents = Long.MAX_VALUE, unit = MeasureUnit.Liters),
            Product(id = 3, name = "Wkręt", quantity = 0, minimum = 0, category = "Metal")
        )
        val summary = summarizeStock(items)
        assertEquals(3, summary.count)
        assertEquals(mapOf(MeasureUnit.Pieces to 3.toBigInteger(), MeasureUnit.Liters to 2.toBigInteger()), summary.quantities)
        assertEquals(BigInteger("18446744073709551929"), summary.totalValue)
        assertEquals("184467440737095519,29", pln(summary.totalValue))
        assertEquals(listOf("Śruba"), summary.lowStock.map { it.name })
        assertEquals(1, summary.emptyCount)
        assertEquals(listOf("Farba", "Śruba", "Wkręt"), summary.productsByValue.map { it.name })
        assertEquals(BigInteger("315"), summary.categoriesByValue.single { it.name == "Metal" }.cents)
    }

    @Test fun localDateRangeIncludesWholeDayAcrossDaylightSavingChange() {
        val warsaw = TimeZone.getTimeZone("Europe/Warsaw")
        val range = requireNotNull(reportRange(ReportPeriod.Custom, "2026-03-29", "2026-03-29", zone = warsaw))
        assertEquals(23 * 3_600_000L, range.endExclusive - range.start)
        assertEquals(1_774_738_800_000L, range.start)
        assertNull(reportRange(ReportPeriod.Custom, "2026-02-30", "2026-03-01", zone = warsaw))
        assertNull(reportRange(ReportPeriod.Custom, "2026-03-30", "2026-03-29", zone = warsaw))
        val week = requireNotNull(reportRange(ReportPeriod.Week, now = range.endExclusive - 1, zone = warsaw))
        assertEquals(range.endExclusive, week.endExclusive)
        assertEquals(167 * 3_600_000L, week.endExclusive - week.start)
    }

    @Test fun buildsActivityAndTopIssuesUsingProductIdentityAndUnit() {
        val movements = listOf(
            movement(1, 10, "Karton", MovementType.WZ, 3, 0),
            movement(2, 10, "Karton duży", MovementType.WZ, 5, 86_400_000),
            movement(3, 11, "Karton", MovementType.WZ, 2, 86_400_000),
            movement(4, 12, "Benzyna", MovementType.PZ, 60, 86_400_000, MeasureUnit.Liters)
        )
        val summary = summarizeMovements(movements, false, TimeZone.getTimeZone("UTC"))
        assertEquals(MovementCounts(1, 3), summary.counts)
        assertEquals(60.toBigInteger(), summary.totals[MovementType.PZ]?.get(MeasureUnit.Liters))
        assertEquals(listOf("Karton duży", "Karton"), summary.issued.getValue(MeasureUnit.Pieces).map { it.name })
        assertEquals(listOf(8.toBigInteger(), 2.toBigInteger()), summary.issued.getValue(MeasureUnit.Pieces).map { it.quantity })
        assertEquals(listOf("1970-01-01", "1970-01-02"), summary.activity.map { it.label })
        assertEquals(MovementCounts(1, 2), summary.activity.last().counts)
        assertEquals("1970-01", summarizeMovements(movements, true, TimeZone.getTimeZone("UTC")).activity.single().label)
    }

    private fun movement(
        id: Long, product: Long, name: String, type: MovementType, quantity: Int, at: Long,
        unit: MeasureUnit = MeasureUnit.Pieces
    ) = StockMovement(id, product, product, name, unit, type, quantity, 0, quantity, at, null)
}
