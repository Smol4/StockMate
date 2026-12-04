package pl.stockmate.sync

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import pl.stockmate.data.Product
import java.security.MessageDigest
import java.util.Locale

internal interface WarehouseRemote {
    suspend fun pull(after: Long): List<AppliedChange>
    suspend fun commit(change: StockChange)
}

internal class CloudWarehouse(private val firestore: FirebaseFirestore, uid: String) : WarehouseRemote {
    private val user = firestore.collection("users").document(uid)
    private val state = user.collection("warehouse").document("state")
    private val events = user.collection("events")
    private val products = user.collection("products")
    private val codes = user.collection("codes")

    val changes = callbackFlow {
        val listener = state.addSnapshotListener { snapshot, _ ->
            if (snapshot != null && !snapshot.metadata.isFromCache) trySend(Unit)
        }
        awaitClose { listener.remove() }
    }

    suspend fun isEmpty(): Boolean = !state.get(Source.SERVER).await().exists()

    override suspend fun pull(after: Long): List<AppliedChange> =
        events.whereGreaterThan("sequence", after).orderBy("sequence").limit(100)
            .get(Source.SERVER).await().documents.map { doc ->
                val item = JSONObject(requireNotNull(doc.data))
                AppliedChange(
                    doc.id, item.getLong("sequence"), ChangeKind.valueOf(item.getString("kind")),
                    item.getLong("productId"), item.optJSONObject("product")?.let(::readProduct),
                    item.optJSONObject("movement")?.let(::readMovement), item.rows("products", ::readProduct),
                    item.rows("operations", ::readMovement)
                )
            }

    override suspend fun commit(change: StockChange) {
        try {
            firestore.runTransaction { transaction ->
                val event = events.document(change.id)
                if (transaction.get(event).exists()) return@runTransaction Unit
                val previous = transaction.get(state).getLong("sequence") ?: 0L
                val sequence = previous + 1
                if (change.kind == ChangeKind.Import) {
                    if (previous != 0L) throw SyncConflict("Magazyn w chmurze zawiera już dane. Import pozostaje w kolejce konfliktów.")
                    change.products.forEach { product ->
                        transaction.set(products.document(key(product.id)), productDocument(product, change.id))
                        product.code?.let { transaction.set(codes.document(hash(it)), codeDocument(product, change.id)) }
                    }
                    transaction.set(event, mapOf(
                        "sequence" to sequence, "kind" to change.kind.name, "productId" to 0,
                        "productKey" to "", "product" to null, "movement" to null,
                        "products" to change.products.map { it.fields() },
                        "productKeys" to change.products.map { key(it.id) },
                        "operations" to change.operations.map { it.fields() }
                    ))
                } else {
                    val productKey = key(change.productId)
                    val reference = products.document(productKey)
                    val snapshot = transaction.get(reference)
                    val current = (snapshot.get("data") as? Map<*, *>)?.let { readProduct(JSONObject(it)) }
                    if (change.kind == ChangeKind.Create && snapshot.exists()) {
                        throw SyncConflict("Identyfikator produktu jest już zajęty.")
                    }
                    val (updated, operation) = change.applyTo(current)
                    val oldCode = current?.code
                    val newCode = updated?.code
                    val claim = newCode?.let { codes.document(hash(it)) }
                    if (newCode != oldCode && claim != null) {
                        val holder = transaction.get(claim).getString("productKey")
                        if (holder != null && holder != productKey) throw SyncConflict("Kod produktu jest zajęty na koncie.")
                    }
                    if (oldCode != null && newCode != oldCode) transaction.delete(codes.document(hash(oldCode)))
                    if (newCode != oldCode && claim != null && updated != null) {
                        transaction.set(claim, codeDocument(updated, change.id))
                    }
                    transaction.set(reference, productDocument(updated, change.id))
                    transaction.set(event, mapOf(
                        "sequence" to sequence, "kind" to change.kind.name, "productId" to change.productId,
                        "productKey" to productKey, "product" to updated?.fields(), "movement" to operation?.fields(),
                        "products" to emptyList<Any>(), "productKeys" to emptyList<Any>(), "operations" to emptyList<Any>()
                    ))
                }
                transaction.set(state, mapOf("sequence" to sequence, "lastEvent" to change.id))
                Unit
            }.await()
        } catch (error: Exception) {
            val conflict = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<SyncConflict>().firstOrNull()
            throw conflict ?: error
        }
    }
}

private fun key(id: Long) = "p$id"
private fun productDocument(product: Product?, event: String) = mapOf("data" to product?.fields(), "event" to event)
private fun codeDocument(product: Product, event: String) =
    mapOf("productKey" to key(product.id), "code" to product.code, "event" to event)

private fun hash(code: String): String =
    MessageDigest.getInstance("SHA-256").digest(code.toByteArray(Charsets.UTF_8))
        .joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 255) }
