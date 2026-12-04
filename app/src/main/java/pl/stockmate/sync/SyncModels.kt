package pl.stockmate.sync

import org.json.JSONArray
import org.json.JSONObject
import pl.stockmate.data.MovementType
import pl.stockmate.data.Product
import pl.stockmate.data.StockMovement
import pl.stockmate.domain.MeasureUnit
import java.security.SecureRandom
import java.util.UUID

internal enum class ChangeKind { Create, Edit, Archive, Move, Import }

internal data class StockChange(
    val kind: ChangeKind,
    val id: String = UUID.randomUUID().toString(),
    val productId: Long = 0,
    val product: Product? = null,
    val expected: Product? = null,
    val movement: StockMovement? = null,
    val products: List<Product> = emptyList(),
    val operations: List<StockMovement> = emptyList()
)

internal data class AppliedChange(
    val id: String,
    val sequence: Long,
    val kind: ChangeKind,
    val productId: Long,
    val product: Product?,
    val movement: StockMovement?,
    val products: List<Product> = emptyList(),
    val operations: List<StockMovement> = emptyList()
)

internal class SyncConflict(message: String) : Exception(message)

private val random = SecureRandom()
internal fun stableNumber(): Long = (random.nextLong() and ((1L shl 52) - 1)) or (1L shl 52)

internal fun StockChange.applyTo(current: Product?): Pair<Product?, StockMovement?> = when (kind) {
    ChangeKind.Create -> {
        if (current != null) throw SyncConflict("Identyfikator produktu jest już zajęty.")
        val created = requireNotNull(product)
        created to movement
    }
    ChangeKind.Edit, ChangeKind.Archive -> {
        val active = current ?: throw SyncConflict("Produkt został zarchiwizowany na innym urządzeniu.")
        if (active.metadata() != expected?.metadata()) throw SyncConflict("Dane produktu zmieniły się na innym urządzeniu.")
        if (kind == ChangeKind.Archive && active.quantity != expected?.quantity) {
            throw SyncConflict("Stan produktu zmienił się przed archiwizacją.")
        }
        if (kind == ChangeKind.Archive) null to null
        else requireNotNull(product).copy(quantity = active.quantity, unit = active.unit,
            modifiedAt = maxOf(product.modifiedAt, active.modifiedAt)) to null
    }
    ChangeKind.Move -> {
        val active = current ?: throw SyncConflict("Produkt został zarchiwizowany na innym urządzeniu.")
        val row = requireNotNull(movement)
        val delta = if (row.type == MovementType.PZ) row.quantity.toLong() else -row.quantity.toLong()
        val state = active.quantity + delta
        if (row.quantity <= 0 || state < 0) throw SyncConflict("Na koncie brakuje towaru do wydania.")
        if (state > Int.MAX_VALUE) throw SyncConflict("Przyjęcie przekracza maksymalny stan produktu.")
        active.copy(quantity = state.toInt(), modifiedAt = maxOf(active.modifiedAt, row.occurredAt)) to
            row.copy(productName = active.name, unit = active.unit, beforeQuantity = active.quantity, afterQuantity = state.toInt())
    }
    ChangeKind.Import -> error("Import is applied as a snapshot.")
}

private fun Product.metadata() = copy(quantity = 0, modifiedAt = 0)

internal fun Product.fields(): Map<String, Any?> = mapOf(
    "id" to id, "name" to name, "quantity" to quantity, "createdAt" to createdAt,
    "description" to description, "code" to code, "category" to category, "unit" to unit.name,
    "priceCents" to priceCents, "minimum" to minimum, "modifiedAt" to modifiedAt
)

internal fun StockMovement.fields(): Map<String, Any?> = mapOf(
    "id" to id, "productId" to productId, "productName" to productName, "unit" to unit.name,
    "type" to type.name, "quantity" to quantity, "beforeQuantity" to beforeQuantity,
    "afterQuantity" to afterQuantity, "occurredAt" to occurredAt, "note" to note
)

internal fun readProduct(row: JSONObject) = Product(
    id = row.getLong("id"), name = row.getString("name"), quantity = row.count("quantity"),
    createdAt = row.getLong("createdAt"), description = row.stringOrNull("description"), code = row.stringOrNull("code"),
    category = row.getString("category"), unit = MeasureUnit.valueOf(row.getString("unit")),
    priceCents = row.getLong("priceCents"), minimum = row.count("minimum"), modifiedAt = row.getLong("modifiedAt")
)

internal fun readMovement(row: JSONObject) = StockMovement(
    id = row.getLong("id"), productId = row.getLong("productId"), liveProductId = null,
    productName = row.getString("productName"), unit = MeasureUnit.valueOf(row.getString("unit")),
    type = MovementType.valueOf(row.getString("type")), quantity = row.count("quantity"),
    beforeQuantity = row.count("beforeQuantity"), afterQuantity = row.count("afterQuantity"),
    occurredAt = row.getLong("occurredAt"), note = row.stringOrNull("note")
)

internal fun StockChange.encode(): String = JSONObject(mapOf(
    "kind" to kind.name, "id" to id, "productId" to productId, "product" to product?.fields(),
    "expected" to expected?.fields(), "movement" to movement?.fields(),
    "products" to products.map { it.fields() }, "operations" to operations.map { it.fields() }
)).toString()

internal fun decodeChange(payload: String): StockChange {
    val row = JSONObject(payload)
    return StockChange(ChangeKind.valueOf(row.getString("kind")), row.getString("id"), row.getLong("productId"),
        row.optJSONObject("product")?.let(::readProduct), row.optJSONObject("expected")?.let(::readProduct),
        row.optJSONObject("movement")?.let(::readMovement), row.rows("products", ::readProduct),
        row.rows("operations", ::readMovement))
}

internal fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
internal fun JSONObject.count(key: String): Int = getLong(key).also { require(it in 0..Int.MAX_VALUE.toLong()) }.toInt()
internal fun <T> JSONObject.rows(key: String, read: (JSONObject) -> T): List<T> =
    (optJSONArray(key) ?: JSONArray()).let { array -> List(array.length()) { read(array.getJSONObject(it)) } }
