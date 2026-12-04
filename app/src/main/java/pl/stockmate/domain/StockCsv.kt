package pl.stockmate.domain

import pl.stockmate.data.Product
import pl.stockmate.data.StockMovement
import java.io.File
import java.io.OutputStream
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class StockCsv(private val writer: Writer, zone: TimeZone = TimeZone.getDefault()) {
    private val dates = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).apply { timeZone = zone }

    fun products(rows: List<Product>) {
        start("ID produktu", "Nazwa", "Kod", "Kategoria", "Opis", "Ilość", "Jednostka",
            "Cena jednostkowa (PLN)", "Wartość (PLN)", "Stan minimalny", "Utworzono", "Zmieniono")
        for (product in rows) {
            record(
                product.id.toString(), safe(product.name), safe(product.code.orEmpty()), safe(product.category),
                safe(product.description.orEmpty()), product.quantity.toString(), product.unit.label,
                pln(product.priceCents.toBigInteger()), pln(product.stockValue()), product.minimum.toString(),
                date(product.createdAt), date(product.modifiedAt)
            )
        }
    }

    fun history(rows: List<StockMovement>) {
        start("ID operacji", "Nazwa produktu", "Typ", "Ilość", "Jednostka", "Stan przed",
            "Stan po", "Data i godzina", "Notatka")
        for (movement in rows) {
            record(movement.id.toString(), safe(movement.productName), movement.type.name,
                movement.quantity.toString(), movement.unit.label, movement.beforeQuantity.toString(),
                movement.afterQuantity.toString(), date(movement.occurredAt), safe(movement.note.orEmpty()))
        }
    }

    private fun start(vararg header: String) {
        writer.write("\uFEFF")
        record(*header)
    }

    private fun record(vararg fields: String) {
        writer.write(fields.joinToString(";") { "\"${it.replace("\"", "\"\"")}\"" })
        writer.write("\r\n")
    }

    private fun date(timestamp: Long) = dates.format(Date(timestamp))

    private fun safe(text: String): String {
        val first = text.firstOrNull {
            !it.isWhitespace() && !it.isISOControl() && Character.getType(it) != Character.FORMAT.toInt()
        }
        return if (first != null && first in "=+-@＝＋－＠" || text.firstOrNull() in listOf('\t', '\r', '\n')) "'$text"
        else text
    }
}

internal suspend fun writeStagedCsv(
    directory: File,
    destination: () -> OutputStream,
    generate: suspend (StockCsv) -> Unit
) {
    val temporary = File.createTempFile("stockmate-", ".csv", directory)
    try {
        temporary.bufferedWriter(Charsets.UTF_8).use { generate(StockCsv(it)) }
        temporary.inputStream().use { source ->
            destination().buffered().use { target -> source.copyTo(target) }
        }
    } finally {
        temporary.delete()
    }
}
