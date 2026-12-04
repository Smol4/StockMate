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
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.domain.parseCount

@Composable
internal fun MovementDialog(
    product: Product,
    type: MovementType,
    state: SaveState,
    onConfirm: (Int, String) -> Unit,
    onClose: () -> Unit
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val quantity = parseCount(amount)?.takeIf { it > 0 }
    val busy = state in setOf(SaveState.Saving, SaveState.Received, SaveState.Issued)
    val error = when {
        amount.isNotEmpty() && quantity == null -> "Podaj dodatnią liczbę całkowitą."
        state == SaveState.InsufficientStock -> "Brak wystarczającej ilości. Dostępne: ${product.quantity} ${product.unit.label}"
        state == SaveState.Overflow -> "Przyjęcie przekroczyłoby maksymalny stan produktu."
        state == SaveState.Missing -> "Produkt jest już niedostępny."
        state == SaveState.Failed -> "Nie udało się zapisać operacji. Spróbuj ponownie."
        else -> null
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("${type.action} (${type.name})") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(product.name)
                Text("Dostępny stan: ${product.quantity} ${product.unit.label}")
                OutlinedTextField(
                    amount, { amount = it }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    label = { Text("Ilość (${product.unit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = amount.isNotEmpty() && quantity == null
                )
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), enabled = !busy,
                    label = { Text("Notatka (opcjonalnie)") }, maxLines = 4)
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                if (state == SaveState.Saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = { quantity?.let { onConfirm(it, note) } },
                enabled = !busy && quantity != null
            ) { Text("Potwierdź") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Anuluj") } }
    )
}
