package pl.stockmate.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.domain.ProductInput
import pl.stockmate.domain.priceText
import java.text.Collator
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class ProductSort(val label: String) {
    NameAscending("Nazwa A–Z"), NameDescending("Nazwa Z–A"), Newest("Najnowsze"),
    Quantity("Stan rosnąco"), Price("Cena rosnąco")
}

@Composable
fun ProductsScreen(
    inventory: InventoryState,
    state: SaveState,
    snackbar: SnackbarHostState,
    onSave: (ProductInput, Product?) -> Unit,
    onDelete: (Long) -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onMove: (Long, MovementType, Int, String) -> Unit,
    onHistory: (Long) -> Unit,
    onScan: (Long?) -> Unit,
    scannedProduct: Long?,
    newProductCode: String?,
    formCode: String?,
    onProductOpened: () -> Unit,
    onNewCodeConsumed: () -> Unit,
    onFormCodeConsumed: () -> Unit
) {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var movement by rememberSaveable { mutableStateOf<MovementType?>(null) }
    var initialCode by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(scannedProduct, newProductCode) {
        if (scannedProduct != null) {
            selectedId = scannedProduct
            formOpen = false
            movement = null
            onProductOpened()
        } else if (newProductCode != null) {
            selectedId = null
            formOpen = true
            movement = null
            initialCode = newProductCode
            onNewCodeConsumed()
        }
    }
    val scope = rememberCoroutineScope()
    val listState = rememberSaveableStateHolder()
    val busy = state == SaveState.Saving

    fun close() {
        if (formOpen) formOpen = false else selectedId = null
        onReset()
    }

    BackHandler(enabled = formOpen || selectedId != null) {
        if (!busy) close()
    }
    LaunchedEffect(state) {
        val message = when (state) {
            SaveState.Saved -> if (selectedId == null) "Dodano produkt." else "Zapisano zmiany."
            SaveState.Deleted -> "Usunięto produkt."
            SaveState.Received -> "Zapisano przyjęcie PZ."
            SaveState.Issued -> "Zapisano wydanie WZ."
            else -> return@LaunchedEffect
        }
        formOpen = false
        movement = null
        if (state == SaveState.Deleted) selectedId = null
        onReset()
        scope.launch { snackbar.showSnackbar(message) }
    }

    when (inventory) {
        InventoryState.Loading -> CircularProgressIndicator(Modifier.padding(8.dp))
        InventoryState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Nie udało się odczytać produktów.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRetry) { Text("Spróbuj ponownie") }
        }
        is InventoryState.Ready -> {
            val product = inventory.products.firstOrNull { it.id == selectedId }
            when {
                selectedId != null && product == null -> Column {
                    Text("Produkt jest już niedostępny.")
                    TextButton(onClick = { formOpen = false; selectedId = null; onReset() }) {
                        Text("Wróć do listy")
                    }
                }
                formOpen -> ProductForm(
                    product, state, { onSave(it, product) }, ::close, formCode ?: initialCode,
                    { initialCode = null; onFormCodeConsumed() },
                    { onScan(product?.id ?: 0L) }
                )
                product != null -> ProductDetails(product, state, {
                    onReset()
                    formOpen = true
                }, { onDelete(product.id) }, ::close, {
                    onReset()
                    movement = it
                }, { onHistory(product.id) }, movement != null)
                else -> listState.SaveableStateProvider("productList") {
                    ProductList(inventory.products, { formOpen = true }, { selectedId = it }, { onScan(null) })
                }
            }
            val active = movement
            if (active != null && product != null) {
                MovementDialog(product, active, state, { quantity, note ->
                    onMove(product.id, active, quantity, note)
                }, {
                    movement = null
                    onReset()
                })
            }
        }
    }
}

@Composable
private fun ProductList(products: List<Product>, onAdd: () -> Unit, onOpen: (Long) -> Unit, onScan: () -> Unit) {
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(ProductSort.NameAscending) }
    val collator = remember { Collator.getInstance(Locale.forLanguageTag("pl-PL")) }
    val categories = remember(products) {
        products.map { it.category }.distinct().sortedWith(collator)
    }
    val selectedCategory = category?.takeIf(categories::contains)
    val filtered = remember(products, query, selectedCategory, sort) {
        val term = query.trim()
        val byName = compareBy<Product, String>(collator) { it.name }
        val comparator = when (sort) {
            ProductSort.NameAscending -> byName
            ProductSort.NameDescending -> Comparator { left, right -> byName.compare(right, left) }
            ProductSort.Newest -> compareByDescending { it.createdAt }
            ProductSort.Quantity -> compareBy<Product> { it.quantity }.then(byName)
            ProductSort.Price -> compareBy<Product> { it.priceCents }.then(byName)
        }
        products.filter {
            (selectedCategory == null || it.category == selectedCategory) &&
                (it.name.contains(term, ignoreCase = true) || it.code?.contains(term, ignoreCase = true) == true)
        }.sortedWith(comparator.thenBy { it.id })
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAdd) { Text("Dodaj produkt") }
                OutlinedButton(onClick = onScan) { Text("Skanuj kod") }
            }
            OutlinedTextField(
                query, { query = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Szukaj po nazwie lub kodzie") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
            )
            ProductChoice(
                "Kategoria", selectedCategory, listOf(null) + categories,
                { it ?: "Wszystkie kategorie" }, { category = it }
            )
            ProductChoice("Sortowanie", sort, ProductSort.entries, { it.label }, { sort = it })
        }
        if (filtered.isEmpty()) {
            item {
                Text(if (products.isEmpty()) "Brak produktów w magazynie." else "Brak produktów pasujących do wyszukiwania lub filtra.")
            }
        }
        items(filtered, key = { it.id }) { product ->
            OutlinedCard(onClick = { onOpen(product.id) }, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text(product.name) },
                    supportingContent = {
                        Column {
                            Text(product.category)
                            product.code?.let { Text(it) }
                            if (product.belowMinimum) LowStock()
                        }
                    },
                    trailingContent = { Text("${product.quantity} ${product.unit.label}") }
                )
            }
        }
    }
}

@Composable
internal fun <T> ProductChoice(
    label: String,
    value: T,
    choices: List<T>,
    display: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled) {
            Text("$label: ${display(value)}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(display(choice)) }, onClick = {
                    onSelect(choice)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun ProductDetails(
    product: Product,
    state: SaveState,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onMovement: (MovementType) -> Unit,
    onHistory: () -> Unit,
    movementOpen: Boolean
) {
    var confirmDelete by rememberSaveable(product.id) { mutableStateOf(false) }
    val busy = state == SaveState.Saving
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, enabled = !busy) { Text("Wróć do listy") }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(product.name, style = MaterialTheme.typography.headlineMedium)
                product.description?.let { Text(it, Modifier.padding(top = 8.dp)) }
                if (product.belowMinimum) LowStock()
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MovementType.entries.forEach { type ->
                        Button(onClick = { onMovement(type) }, enabled = !busy) { Text(type.action) }
                    }
                }
                TextButton(onClick = onHistory, enabled = !busy) { Text("Historia produktu") }
            }
            item { DetailRow("Kategoria", product.category) }
            item { DetailRow("Kod kreskowy / QR", product.code ?: "Brak kodu") }
            item { DetailRow("Stan magazynowy", "${product.quantity} ${product.unit.label}") }
            item { DetailRow("Stan minimalny", "${product.minimum} ${product.unit.label}") }
            item { DetailRow("Cena jednostkowa", "${priceText(product.priceCents)} PLN") }
            item { DetailRow("Utworzono", dates.format(Date(product.createdAt))) }
            item { DetailRow("Ostatnia modyfikacja", dates.format(Date(product.modifiedAt))) }
        }
        if (!movementOpen) SaveError(state, failure = "Nie udało się usunąć produktu. Spróbuj ponownie.")
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEdit, enabled = !busy) { Text("Edytuj produkt") }
            OutlinedButton(onClick = { confirmDelete = true }, enabled = !busy) { Text("Usuń produkt") }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć produkt?") },
            text = { Text("„${product.name}” zostanie usunięty z magazynu. Jego operacje pozostaną w historii.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Usuń") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } }
        )
    }
}

@Composable
internal fun DetailRow(label: String, value: String) {
    ListItem(headlineContent = { Text(value) }, overlineContent = { Text(label) })
}

@Composable
private fun LowStock() {
    Text("Poniżej minimum", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
}

@Composable
internal fun SaveError(state: SaveState, failure: String) {
    val message = when (state) {
        SaveState.DuplicateCode -> "Ten kod ma już inny produkt."
        SaveState.Missing -> "Produkt jest już niedostępny."
        SaveState.Failed -> failure
        else -> return
    }
    Text(message, color = MaterialTheme.colorScheme.error)
}
