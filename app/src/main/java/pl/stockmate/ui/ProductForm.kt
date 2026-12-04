package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pl.stockmate.data.Product
import pl.stockmate.domain.MeasureUnit
import pl.stockmate.domain.ProductDraft
import pl.stockmate.domain.ProductInput
import pl.stockmate.domain.normalizeProductCode
import pl.stockmate.domain.parseCount
import pl.stockmate.domain.parsePrice
import pl.stockmate.domain.priceText

@Composable
internal fun ProductForm(
    product: Product?,
    state: SaveState,
    onSave: (ProductInput) -> Unit,
    onClose: () -> Unit,
    scannedCode: String?,
    onCodeUsed: () -> Unit,
    onScan: () -> Unit
) {
    var name by rememberSaveable(product?.id) { mutableStateOf(product?.name.orEmpty()) }
    var description by rememberSaveable(product?.id) { mutableStateOf(product?.description.orEmpty()) }
    var code by rememberSaveable(product?.id) { mutableStateOf(product?.code.orEmpty()) }
    var category by rememberSaveable(product?.id) { mutableStateOf(product?.category.orEmpty()) }
    var unit by rememberSaveable(product?.id) { mutableStateOf(product?.unit ?: MeasureUnit.Pieces) }
    var quantity by rememberSaveable(product?.id) { mutableStateOf("0") }
    var price by rememberSaveable(product?.id) { mutableStateOf(priceText(product?.priceCents ?: 0)) }
    var minimum by rememberSaveable(product?.id) { mutableStateOf((product?.minimum ?: 0).toString()) }
    LaunchedEffect(scannedCode) {
        if (scannedCode != null) {
            code = scannedCode
            onCodeUsed()
        }
    }
    val input = ProductDraft(name, description, code, category, quantity, unit, price, minimum).parse()
    val enabled = state != SaveState.Saving && state != SaveState.Saved
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(if (product == null) "Nowy produkt" else "Edycja produktu", style = MaterialTheme.typography.headlineSmall)
            ProductField("Nazwa", name, { name = it }, enabled, if (name.isNotEmpty() && name.isBlank()) "Podaj nazwę." else null)
            if (product == null) {
                ProductField(
                    if (unit == MeasureUnit.Pieces) "Liczba sztuk" else "Stan początkowy (${unit.label})",
                    quantity, { quantity = it }, enabled,
                    if (parseCount(quantity) == null) "Podaj nieujemną liczbę całkowitą." else null,
                    KeyboardType.Number
                )
                ProductChoice("Jednostka", unit, MeasureUnit.entries, { it.label }, { unit = it }, enabled)
            } else {
                Text("Stan: ${product.quantity} ${product.unit.label}. Zmienisz go przez przyjęcie lub wydanie.")
            }
            ProductField(
                "Kod kreskowy / QR", code, { code = it }, enabled,
                if (code.isNotBlank() && normalizeProductCode(code) == null) "Podaj kod do 512 znaków bez znaków sterujących." else null
            )
            OutlinedButton(onClick = onScan, enabled = enabled) { Text("Skanuj kod do formularza") }
            ProductField("Kategoria", category, { category = it }, enabled)
            ProductField("Opis (opcjonalnie)", description, { description = it }, enabled, singleLine = false)
            ProductField(
                "Cena jednostkowa (PLN)", price, { price = it }, enabled,
                if (parsePrice(price) == null) "Podaj nieujemną cenę z maksymalnie dwoma miejscami po przecinku." else null,
                KeyboardType.Decimal
            )
            ProductField(
                "Stan minimalny", minimum, { minimum = it }, enabled,
                if (parseCount(minimum) == null) "Podaj nieujemną liczbę całkowitą." else null,
                KeyboardType.Number
            )
        }
        SaveError(state, failure = "Nie udało się zapisać produktu. Spróbuj ponownie.")
        if (state == SaveState.Saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)
        ) {
            TextButton(onClick = onClose, enabled = enabled) { Text("Anuluj") }
            Button(onClick = { input?.let(onSave) }, enabled = enabled && input != null) { Text("Zapisz") }
        }
    }
}

@Composable
private fun ProductField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value, onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = singleLine, maxLines = if (singleLine) 1 else 4, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        isError = error != null, supportingText = error?.let { { Text(it) } }
    )
}
