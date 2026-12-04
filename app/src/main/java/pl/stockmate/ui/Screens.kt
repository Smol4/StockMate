package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.stockmate.BuildConfig
import pl.stockmate.data.Product
import pl.stockmate.domain.MeasureUnit

@Composable
fun DashboardScreen(products: List<Product>?, onScan: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onScan) { Text("Skanuj kod") }
        DashboardSummary(products)
    }
}

@Composable
private fun DashboardSummary(products: List<Product>?) {
    if (products == null) {
        CircularProgressIndicator()
        return
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Stan magazynu", style = MaterialTheme.typography.titleMedium)
            val totals = products.groupBy { it.unit }.mapValues { (_, rows) -> rows.sumOf { it.quantity.toLong() } }
            if (totals.isEmpty()) Text("0 szt.", style = MaterialTheme.typography.displaySmall)
            MeasureUnit.entries.forEach { unit ->
                totals[unit]?.let { Text("$it ${unit.label}", style = MaterialTheme.typography.displaySmall) }
            }
            val lowStock = products.count { it.belowMinimum }
            if (lowStock > 0) Text("Poniżej minimum: $lowStock")
            Text("Liczba produktów: ${products.size}")
        }
    }
}

@Composable
fun SettingsScreen() {
    Column {
        ListItem(headlineContent = { Text("Motyw") }, supportingContent = { Text("Zgodny z ustawieniami systemu") })
        ListItem(headlineContent = { Text("Dane magazynu") }, supportingContent = { Text("Na tym urządzeniu") })
        ListItem(headlineContent = { Text("Wersja StockMate") }, supportingContent = { Text(BuildConfig.VERSION_NAME) })
    }
}
