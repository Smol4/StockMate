package pl.stockmate.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.stockmate.data.MovementType
import pl.stockmate.data.StockMovement
import java.text.DateFormat
import java.util.Date

private const val PAGE_SIZE = 50L

@Composable
internal fun HistoryScreen(model: InventoryViewModel, initialProductId: Long?) {
    var productId by rememberSaveable(initialProductId) { mutableStateOf(initialProductId) }
    var type by rememberSaveable { mutableStateOf<MovementType?>(null) }
    var newest by rememberSaveable { mutableStateOf(true) }
    var limit by rememberSaveable { mutableLongStateOf(PAGE_SIZE) }
    var retry by remember { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val products by model.historyProducts.collectAsStateWithLifecycle()
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM) }

    key(productId, type, newest, retry) {
        val source = remember(limit) { model.history(productId, type, newest, limit + 1L) }
        val state by source.collectAsStateWithLifecycle(HistoryState.Loading)
        val operations = (state as? HistoryState.Ready)?.movements.orEmpty()
        val operation = operations.firstOrNull { it.id == selectedId }

        BackHandler(enabled = operation != null) { selectedId = null }
        if (operation != null) {
            MovementDetails(operation, dates) { selectedId = null }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    ProductChoice("Typ", type, listOf(null) + MovementType.entries,
                        { it?.name ?: "Wszystkie" }, { type = it; limit = PAGE_SIZE })
                    val choices = (listOf(null, productId) + products.map { it.productId }).distinct()
                    ProductChoice("Produkt", productId, choices, { id ->
                        if (id == null) "Wszystkie produkty"
                        else products.firstOrNull { it.productId == id }?.productName ?: "Produkt nr $id"
                    }, { productId = it; limit = PAGE_SIZE })
                    ProductChoice("Sortowanie", newest, listOf(true, false),
                        { if (it) "Od najnowszych" else "Od najstarszych" },
                        { newest = it; limit = PAGE_SIZE })
                }
                when (state) {
                    HistoryState.Loading -> item { CircularProgressIndicator() }
                    HistoryState.Failed -> item {
                        Text("Nie udało się odczytać historii.", color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = { model.retry(); retry++ }) { Text("Spróbuj ponownie") }
                    }
                    is HistoryState.Ready -> {
                        if (operations.isEmpty()) item { Text("Brak operacji dla wybranych filtrów.") }
                        val displayed = if (operations.size > limit) operations.dropLast(1) else operations
                        items(displayed, key = { it.id }) { movement ->
                            OutlinedCard(onClick = { selectedId = movement.id }, modifier = Modifier.fillMaxWidth()) {
                                ListItem(
                                    headlineContent = { Text(movement.productName) },
                                    overlineContent = { Text("${movement.type.name} · ${dates.format(Date(movement.occurredAt))}") },
                                    supportingContent = {
                                        Column {
                                            Text("Stan po operacji: ${movement.afterQuantity} ${movement.unit.label}")
                                            movement.note?.let { Text(it, maxLines = 2) }
                                        }
                                    },
                                    trailingContent = { Text(signedAmount(movement)) }
                                )
                            }
                        }
                        if (operations.size > limit) item {
                            OutlinedButton(onClick = { limit += PAGE_SIZE }) { Text("Pokaż kolejne operacje") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovementDetails(movement: StockMovement, dates: DateFormat, onBack: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { TextButton(onClick = onBack) { Text("Wróć do historii") } }
        item { Text(movement.productName, style = MaterialTheme.typography.headlineMedium) }
        item { DetailRow("Operacja", if (movement.type == MovementType.PZ) "Przyjęcie (PZ)" else "Wydanie (WZ)") }
        item { DetailRow("Ilość", signedAmount(movement)) }
        item { DetailRow("Stan przed operacją", "${movement.beforeQuantity} ${movement.unit.label}") }
        item { DetailRow("Stan po operacji", "${movement.afterQuantity} ${movement.unit.label}") }
        item { DetailRow("Data i godzina", dates.format(Date(movement.occurredAt))) }
        movement.note?.let { note -> item { DetailRow("Notatka", note) } }
    }
}

private fun signedAmount(movement: StockMovement): String {
    val sign = if (movement.type == MovementType.PZ) "+" else "−"
    return "$sign${movement.quantity} ${movement.unit.label}"
}
