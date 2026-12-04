package pl.stockmate.domain

import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.data.StockMovement
import java.math.BigDecimal
import java.math.BigInteger
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ReportPeriod(val label: String) {
    Week("Ostatnie 7 dni"), Month30("Ostatnie 30 dni"), CalendarMonth("Bieżący miesiąc"), Custom("Własny zakres")
}

data class ReportRange(val start: Long, val endExclusive: Long) {
    val groupByMonth: Boolean get() = endExclusive - start > 62L * 86_400_000
}

fun reportRange(
    period: ReportPeriod,
    from: String = "",
    to: String = "",
    now: Long = System.currentTimeMillis(),
    zone: TimeZone = TimeZone.getDefault()
): ReportRange? {
    val today = Calendar.getInstance(zone).apply { timeInMillis = now }
    val start: Calendar
    val end: Calendar
    if (period == ReportPeriod.Custom) {
        start = parseReportDate(from, zone) ?: return null
        end = parseReportDate(to, zone) ?: return null
        if (start.after(end)) return null
    } else {
        end = today
        start = (today.clone() as Calendar).apply {
            when (period) {
                ReportPeriod.Week -> add(Calendar.DATE, -6)
                ReportPeriod.Month30 -> add(Calendar.DATE, -29)
                ReportPeriod.CalendarMonth -> set(Calendar.DAY_OF_MONTH, 1)
                ReportPeriod.Custom -> Unit
            }
        }
    }
    end.add(Calendar.DATE, 1)
    return ReportRange(dayStart(start), dayStart(end))
}

private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

private fun parseReportDate(text: String, zone: TimeZone): Calendar? {
    if (!datePattern.matches(text) || text.startsWith("0000") || text.startsWith("9999")) return null
    val parser = SimpleDateFormat("yyyy-MM-dd HH", Locale.ROOT).apply {
        timeZone = zone
        isLenient = false
    }
    val value = parser.parse("$text 12", ParsePosition(0)) ?: return null
    return Calendar.getInstance(zone).apply { time = value }
}

private fun dayStart(day: Calendar): Long = day.apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun Product.stockValue(): BigInteger = BigInteger.valueOf(priceCents).multiply(BigInteger.valueOf(quantity.toLong()))
fun pln(cents: BigInteger): String = BigDecimal(cents, 2).toPlainString().replace('.', ',')

data class ValueRow(val name: String, val cents: BigInteger)
data class StockSummary(
    val count: Int,
    val quantities: Map<MeasureUnit, BigInteger>,
    val totalValue: BigInteger,
    val lowStock: List<Product>,
    val emptyCount: Int,
    val productsByValue: List<ValueRow>,
    val categoriesByValue: List<ValueRow>
)

fun summarizeStock(products: List<Product>): StockSummary {
    val values = products.associateWith { it.stockValue() }
    return StockSummary(
        products.size,
        products.groupBy { it.unit }.mapValues { (_, rows) -> rows.sumOf { it.quantity.toBigInteger() } },
        values.values.sumOf { it },
        products.filter { it.belowMinimum },
        products.count { it.quantity == 0 },
        values.entries.sortedByDescending { it.value }.take(5).map { ValueRow(it.key.name, it.value) },
        values.entries.groupBy { it.key.category }
            .map { (category, rows) -> ValueRow(category, rows.sumOf { it.value }) }
            .sortedByDescending { it.cents }
    )
}

data class MovementCounts(val receipts: Long = 0, val issues: Long = 0)
data class ActivityPoint(val label: String, val counts: MovementCounts)
data class IssuedProduct(val name: String, val quantity: BigInteger)
data class MovementSummary(
    val counts: MovementCounts,
    val totals: Map<MovementType, Map<MeasureUnit, BigInteger>>,
    val issued: Map<MeasureUnit, List<IssuedProduct>>,
    val activity: List<ActivityPoint>
)

fun summarizeMovements(rows: List<StockMovement>, monthly: Boolean, zone: TimeZone = TimeZone.getDefault()): MovementSummary {
    val types = rows.groupBy { it.type }
    val issues = types[MovementType.WZ].orEmpty()
    val dates = SimpleDateFormat(if (monthly) "yyyy-MM" else "yyyy-MM-dd", Locale.ROOT).apply { timeZone = zone }
    return MovementSummary(
        countMovements(rows),
        types.mapValues { (_, movements) ->
            movements.groupBy { it.unit }.mapValues { (_, items) -> items.sumOf { it.quantity.toBigInteger() } }
        },
        issues.groupBy { it.unit }.mapValues { (_, movements) ->
            movements.groupBy { it.productId }.values.map { items ->
                val latest = items.maxWith(compareBy<StockMovement> { it.occurredAt }.thenBy { it.id })
                IssuedProduct(latest.productName, items.sumOf { it.quantity.toBigInteger() })
            }.sortedByDescending { it.quantity }.take(5)
        },
        rows.groupBy { dates.format(Date(it.occurredAt)) }.toSortedMap()
            .map { (date, items) -> ActivityPoint(date, countMovements(items)) }
    )
}

private fun countMovements(rows: List<StockMovement>): MovementCounts {
    val receipts = rows.count { it.type == MovementType.PZ }.toLong()
    return MovementCounts(receipts, rows.size.toLong() - receipts)
}
