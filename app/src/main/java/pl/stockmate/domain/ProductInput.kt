package pl.stockmate.domain

import java.math.BigDecimal

enum class MeasureUnit(val label: String) {
    Pieces("szt."), Kilograms("kg"), Liters("l"), Meters("m")
}

const val DEFAULT_CATEGORY = "Bez kategorii"

data class ProductDraft(
    val name: String = "",
    val description: String = "",
    val code: String = "",
    val category: String = "",
    val quantity: String = "0",
    val unit: MeasureUnit = MeasureUnit.Pieces,
    val price: String = "0,00",
    val minimum: String = "0"
) {
    fun parse(): ProductInput? {
        val count = parseCount(quantity) ?: return null
        val threshold = parseCount(minimum) ?: return null
        val priceCents = parsePrice(price) ?: return null
        val trimmedName = name.trim().takeIf { it.isNotEmpty() } ?: return null
        val identifier = if (code.isBlank()) null else normalizeProductCode(code) ?: return null
        return ProductInput(
            trimmedName, count, description.trim().ifEmpty { null }, identifier,
            category.trim().ifEmpty { DEFAULT_CATEGORY }, unit, priceCents, threshold
        )
    }
}

class ProductInput internal constructor(
    val name: String,
    val quantity: Int,
    val description: String?,
    val code: String?,
    val category: String,
    val unit: MeasureUnit,
    val priceCents: Long,
    val minimum: Int
) {
    companion object {
        fun parse(name: String, quantity: String): ProductInput? =
            ProductDraft(name = name, quantity = quantity).parse()
    }
}

private val countPattern = Regex("[0-9]+")
private val pricePattern = Regex("[0-9]+([,.][0-9]{1,2})?")

fun parseCount(text: String): Int? =
    text.trim().takeIf(countPattern::matches)?.toIntOrNull()

fun parsePrice(text: String): Long? {
    val value = text.trim().takeIf(pricePattern::matches) ?: return null
    return try {
        BigDecimal(value.replace(',', '.')).movePointRight(2).longValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}

fun priceText(cents: Long): String =
    BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')
