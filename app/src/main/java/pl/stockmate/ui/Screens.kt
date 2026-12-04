package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.stockmate.BuildConfig
import pl.stockmate.data.Product
import pl.stockmate.domain.ProductInput
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(products: List<Product>?) {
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
            Text("${products.sumOf { it.quantity.toLong() }} szt.", style = MaterialTheme.typography.displaySmall)
            Text("Liczba produktów: ${products.size}")
        }
    }
}

@Composable
fun ProductsScreen(
    products: List<Product>?,
    saveState: SaveState,
    onAdd: (ProductInput) -> Unit,
    onReset: () -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(saveState) {
        if (saveState == SaveState.Saved) {
            editing = false
            onReset()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Button(onClick = { editing = true }) { Text("Dodaj produkt") }
        when {
            products == null -> CircularProgressIndicator()
            products.isEmpty() -> Text("Brak produktów w magazynie.")
            else -> LazyColumn {
                items(products, key = { it.id }) { product ->
                    ListItem(
                        headlineContent = { Text(product.name) },
                        trailingContent = { Text("${product.quantity} szt.") }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
    if (editing) {
        ProductDialog(saveState, onAdd) {
            editing = false
            onReset()
        }
    }
}

@Composable
private fun ProductDialog(saveState: SaveState, onAdd: (ProductInput) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("0") }
    val input = ProductInput.parse(name, quantity)
    val enabled = saveState != SaveState.Saving && saveState != SaveState.Saved
    AlertDialog(
        onDismissRequest = { if (enabled) onClose() },
        title = { Text("Nowy produkt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nazwa") }, singleLine = true, enabled = enabled)
                OutlinedTextField(
                    quantity, { quantity = it }, label = { Text("Liczba sztuk") }, singleLine = true,
                    enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                if (saveState == SaveState.Failed) {
                    Text("Zapis nie powiódł się. Spróbuj ponownie.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { input?.let(onAdd) }, enabled = enabled && input != null) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = enabled) { Text("Anuluj") } }
    )
}

@Composable
fun HistoryScreen(products: List<Product>?) {
    if (products == null) {
        CircularProgressIndicator()
        return
    }
    if (products.isEmpty()) {
        Text("Tutaj pojawią się wpisy o dodaniu produktów.")
        return
    }
    val recent = remember(products) {
        products.sortedWith(compareByDescending<Product> { it.createdAt }.thenByDescending { it.id })
    }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn {
        items(recent, key = { it.id }) { product ->
            ListItem(
                headlineContent = { Text(product.name) },
                supportingContent = { Text("Dodano · ${format.format(Date(product.createdAt))}") }
            )
            HorizontalDivider()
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
