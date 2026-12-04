package pl.stockmate.domain

class ProductInput private constructor(val name: String, val quantity: Int) {
    companion object {
        fun parse(name: String, quantity: String): ProductInput? {
            val trimmedName = name.trim()
            val count = quantity.trim().toIntOrNull() ?: return null
            if (trimmedName.isEmpty() || count < 0) return null
            return ProductInput(trimmedName, count)
        }
    }
}
