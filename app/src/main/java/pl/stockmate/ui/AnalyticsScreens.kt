package pl.stockmate.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.stockmate.data.MovementType
import pl.stockmate.domain.*
import java.math.BigInteger
import java.text.DateFormat
import java.util.Date

@Composable
internal fun DashboardScreen(
    model: DashboardViewModel,
    onScan: () -> Unit,
    onProduct: (Long) -> Unit,
    onHistory: () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item {
            Button(onClick = onScan) { Text("Skanuj kod") }
        }
        item("dashboard-period") {
            val range = PeriodControls(allowCustom = false)
            LaunchedEffect(range) { if (range != null) model.filter(range) }
        }
        when (val current = state) {
            AnalyticsState.FilterRequired -> Unit
            AnalyticsState.Loading -> item { CircularProgressIndicator() }
            AnalyticsState.Failed -> item { AnalyticsError(model::retry) }
            is AnalyticsState.Ready -> {
                val (stock, counts, recent) = current.data
                item {
                    StatCard("Stan magazynu") {
                        Text("Liczba produktów: ${stock.count}")
                        if (stock.count == 0) Text("Brak produktów w magazynie.")
                        UnitTotals(stock.quantities)
                    }
                }
                item {
                    StatCard("Aktualna wartość magazynu") {
                        Text("${pln(stock.totalValue)} PLN", style = MaterialTheme.typography.titleLarge)
                    }
                }
                item {
                    StatCard("Alerty magazynowe") {
                        Text("Niski stan: ${stock.lowStock.size}")
                        Text("Zerowy stan: ${stock.emptyCount}")
                    }
                }
                item {
                    StatCard("Operacje w okresie") {
                        if (counts.receipts == 0L && counts.issues == 0L) Text("Brak operacji w wybranym okresie.")
                        Text("Przyjęcia PZ: ${counts.receipts}")
                        Text("Wydania WZ: ${counts.issues}")
                    }
                }
                item { SectionTitle("Niski stan magazynowy") }
                if (stock.lowStock.isEmpty()) item { Text("Brak produktów wymagających uzupełnienia.") }
                items(stock.lowStock, key = { "low-${it.id}" }) { product ->
                    OutlinedCard(onClick = { onProduct(product.id) }, modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(product.name) },
                            supportingContent = {
                                Text("Stan: ${product.quantity} ${product.unit.label} · minimum: ${product.minimum} ${product.unit.label}")
                            },
                            overlineContent = { Text("Uzupełnij zapas", color = MaterialTheme.colorScheme.error) }
                        )
                    }
                }
                item {
                    SectionTitle("Ostatnie operacje")
                    TextButton(onClick = onHistory) { Text("Otwórz pełną historię") }
                    if (recent.isEmpty()) Text("Brak zapisanych operacji.")
                }
                items(recent, key = { "recent-${it.id}" }) { movement ->
                    ListItem(
                        headlineContent = { Text(movement.productName) },
                        overlineContent = { Text(dates.format(Date(movement.occurredAt))) },
                        trailingContent = { Text("${movement.type.name} · ${movement.quantity} ${movement.unit.label}") }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReportsScreen(model: ReportsViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val export by model.export.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var shareFailed by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        model.completeExport(context.applicationContext, it)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item("reports-controls") {
            val range = PeriodControls()
            LaunchedEffect(range) { model.filter(range) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = export != ExportState.Writing, onClick = {
                    shareFailed = false
                    model.prepareExport(ExportKind.Products, range ?: requireNotNull(reportRange(ReportPeriod.Week)))
                    picker.launch(ExportKind.Products.filename)
                }) { Text("Eksport produktów") }
                OutlinedButton(enabled = range != null && export != ExportState.Writing, onClick = {
                    if (range != null) {
                        shareFailed = false
                        model.prepareExport(ExportKind.History, range)
                        picker.launch(ExportKind.History.filename)
                    }
                }) { Text("Eksport historii") }
            }
            when (val result = export) {
                ExportState.Idle -> Unit
                ExportState.Writing -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Zapisuję CSV…")
                }
                ExportState.Cancelled -> Text("Anulowano eksport.")
                is ExportState.Failed -> Text(
                    if (result.partialMayRemain) "Eksport nie powiódł się. W miejscu zapisu mógł pozostać niepełny plik."
                    else "Eksport nie powiódł się. Sprawdź dostęp do wybranej lokalizacji i wolne miejsce.",
                    color = MaterialTheme.colorScheme.error
                )
                is ExportState.Saved -> {
                    Text("Zapisano plik CSV.")
                    TextButton(onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_STREAM, result.uri)
                            clipData = ClipData.newRawUri("StockMate CSV", result.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "Udostępnij CSV"))
                        } catch (_: ActivityNotFoundException) {
                            shareFailed = true
                        } catch (_: SecurityException) {
                            shareFailed = true
                        }
                    }) { Text("Udostępnij CSV") }
                    if (shareFailed) Text("Nie udało się udostępnić pliku.", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        when (val current = state) {
            AnalyticsState.FilterRequired -> Unit
            AnalyticsState.Loading -> item { CircularProgressIndicator() }
            AnalyticsState.Failed -> item { AnalyticsError(model::retry) }
            is AnalyticsState.Ready -> {
                val (stock, movements, monthly) = current.data
                item {
                    StatCard("Przyjęcia i wydania w wybranym okresie") {
                        Text("Przyjęcia PZ: ${movements.counts.receipts}")
                        UnitTotals(movements.totals[MovementType.PZ].orEmpty())
                        Text("Wydania WZ: ${movements.counts.issues}")
                        UnitTotals(movements.totals[MovementType.WZ].orEmpty())
                    }
                }
                item {
                    SectionTitle("Aktywność magazynowa")
                    Text(if (monthly) "Liczba operacji w miesiącach z ruchem." else "Liczba operacji w dniach z ruchem.")
                    if (movements.activity.isEmpty()) Text("Brak operacji w wybranym okresie.")
                }
                val peak = movements.activity.maxOfOrNull { maxOf(it.counts.receipts, it.counts.issues) }?.toBigInteger()
                    ?: BigInteger.ZERO
                items(movements.activity, key = { "date-${it.label}" }) { day ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(day.label, style = MaterialTheme.typography.labelLarge)
                        ChartBar("PZ", day.counts.receipts.toString(), day.counts.receipts.toBigInteger(), peak,
                            MaterialTheme.colorScheme.primary)
                        ChartBar("WZ", day.counts.issues.toString(), day.counts.issues.toBigInteger(), peak,
                            MaterialTheme.colorScheme.tertiary)
                    }
                }
                item {
                    SectionTitle("Najczęściej wydawane produkty")
                    if (movements.issued.isEmpty()) Text("Brak wydań w wybranym okresie.")
                }
                items(movements.issued.entries.toList(), key = { "issue-${it.key.name}" }) { (unit, rows) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(unit.label, style = MaterialTheme.typography.labelLarge)
                        val maximum = rows.first().quantity
                        rows.forEach { ChartBar(it.name, "${it.quantity} ${unit.label}", it.quantity, maximum,
                            MaterialTheme.colorScheme.tertiary) }
                    }
                }
                item {
                    StatCard("Aktualna wartość magazynu") {
                        Text("${pln(stock.totalValue)} PLN", style = MaterialTheme.typography.titleLarge)
                        Text("Bieżący stan według aktualnych cen, niezależny od wybranego okresu.")
                    }
                }
                item {
                    SectionTitle("Największa bieżąca wartość produktów")
                    if (stock.productsByValue.isEmpty()) Text("Brak produktów do zestawienia.")
                }
                items(stock.productsByValue) { Text("${it.name} · ${pln(it.cents)} PLN") }
                item {
                    SectionTitle("Wartość magazynu według kategorii")
                    if (stock.categoriesByValue.isEmpty()) Text("Brak kategorii do zestawienia.")
                }
                val maxValue = stock.categoriesByValue.firstOrNull()?.cents ?: BigInteger.ZERO
                items(stock.categoriesByValue, key = { "category-${it.name}" }) {
                    ChartBar(it.name, "${pln(it.cents)} PLN", it.cents, maxValue, MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun PeriodControls(allowCustom: Boolean = true): ReportRange? {
    var period by rememberSaveable { mutableStateOf(ReportPeriod.Week) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var appliedFrom by rememberSaveable { mutableStateOf("") }
    var appliedTo by rememberSaveable { mutableStateOf("") }
    var today by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleResumeEffect(Unit) {
        today = System.currentTimeMillis()
        onPauseOrDispose {}
    }
    val choices = if (allowCustom) ReportPeriod.entries else ReportPeriod.entries.dropLast(1)
    ProductChoice("Okres", period, choices, { it.label }, { period = it })
    if (period == ReportPeriod.Custom) {
        val draft = reportRange(period, from, to, today)
        OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(), label = { Text("Od (RRRR-MM-DD)") }, singleLine = true)
        OutlinedTextField(to, { to = it }, Modifier.fillMaxWidth(), label = { Text("Do (RRRR-MM-DD)") }, singleLine = true)
        FilledTonalButton(onClick = { appliedFrom = from; appliedTo = to }, enabled = draft != null) {
            Text("Zastosuj zakres")
        }
        if (draft == null && (from.isNotEmpty() || to.isNotEmpty())) Text(
            "Wpisz poprawne daty w kolejności od wcześniejszej do późniejszej.",
            color = MaterialTheme.colorScheme.error
        )
        if (appliedFrom.isNotEmpty()) Text("Wybrany zakres: $appliedFrom – $appliedTo")
        else Text("Wybierz zakres i zastosuj go, aby wyświetlić raport.")
    }
    return reportRange(period, appliedFrom, appliedTo, today)
}

@Composable
private fun ChartBar(label: String, value: String, amount: BigInteger, maximum: BigInteger, color: Color) {
    val fraction = if (maximum.signum() > 0)
        amount.multiply(BigInteger.valueOf(1000)).divide(maximum).toFloat() / 1000f
    else 0f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label · $value")
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (fraction > 0) Box(Modifier.fillMaxWidth(fraction.coerceAtMost(1f)).fillMaxHeight().background(color))
        }
    }
}

@Composable
private fun StatCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun UnitTotals(quantities: Map<MeasureUnit, BigInteger>) {
    MeasureUnit.entries.forEach { unit -> quantities[unit]?.let { Text("$it ${unit.label}") } }
}

@Composable
private fun AnalyticsError(onRetry: () -> Unit) {
    Text("Nie udało się odczytać danych magazynu.", color = MaterialTheme.colorScheme.error)
    OutlinedButton(onClick = onRetry) { Text("Spróbuj ponownie") }
}
