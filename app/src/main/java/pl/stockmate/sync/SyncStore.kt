package pl.stockmate.sync

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import pl.stockmate.data.Product
import pl.stockmate.data.StockDatabase
import pl.stockmate.data.StockMovement

@Entity(tableName = "sync_queue", indices = [Index(value = ["eventId"], unique = true)])
data class PendingChange(
    @PrimaryKey(autoGenerate = true) val orderId: Long = 0,
    val eventId: String,
    val payload: String,
    val conflict: String? = null
)

@Entity(tableName = "sync_products")
data class ConfirmedProduct(@PrimaryKey val id: Long, val payload: String)

@Entity(tableName = "sync_state")
data class SyncCursor(@PrimaryKey val key: Int = 0, val sequence: Long)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_queue ORDER BY orderId")
    fun observe(): Flow<List<PendingChange>>

    @Query("SELECT * FROM sync_queue ORDER BY orderId")
    suspend fun queue(): List<PendingChange>

    @Insert suspend fun add(change: PendingChange)
    @Upsert suspend fun save(change: PendingChange)
    @Query("DELETE FROM sync_queue WHERE eventId = :id")
    suspend fun remove(id: String)

    @Query("SELECT * FROM sync_products")
    suspend fun confirmed(): List<ConfirmedProduct>

    @Upsert suspend fun put(product: ConfirmedProduct)
    @Query("DELETE FROM sync_products WHERE id = :id")
    suspend fun removeProduct(id: Long)

    @Query("SELECT sequence FROM sync_state WHERE `key` = 0")
    suspend fun sequence(): Long?
    @Upsert suspend fun advance(cursor: SyncCursor)
}

internal class SyncStore(private val database: StockDatabase) {
    private val journal = database.sync()
    private val products = database.products()
    private val operations = database.movements()
    val queue = journal.observe()

    suspend fun next() = journal.queue().firstOrNull { it.conflict == null }
    suspend fun sequence() = journal.sequence() ?: 0L

    suspend fun record(change: StockChange) {
        journal.add(PendingChange(eventId = change.id, payload = change.encode()))
    }

    suspend fun accept(events: List<AppliedChange>) {
        if (events.isEmpty()) return
        database.withTransaction {
            val records = journal.queue()
            removeOptimisticOperations(records)
            var cursor = sequence()
            val confirmedOperations = mutableListOf<StockMovement>()
            for (event in events) {
                if (event.sequence <= cursor) continue
                check(event.sequence == cursor + 1) { "Missing cloud event" }
                if (event.kind == ChangeKind.Import) {
                    event.products.forEach { confirm(it) }
                    confirmedOperations.addAll(event.operations)
                } else {
                    if (event.product == null) journal.removeProduct(event.productId) else confirm(event.product)
                    event.movement?.let(confirmedOperations::add)
                }
                cursor = event.sequence
                journal.remove(event.id)
            }
            journal.advance(SyncCursor(sequence = cursor))
            rebuild()
            confirmedOperations.forEach { saveMovement(it) }
        }
    }

    suspend fun flag(entry: PendingChange, reason: String) = database.withTransaction {
        val records = journal.queue()
        if (records.none { it.eventId == entry.eventId }) return@withTransaction
        removeOptimisticOperations(records)
        journal.save(entry.copy(conflict = reason))
        rebuild()
    }

    suspend fun resolve(id: String, retry: Boolean) = database.withTransaction {
        val records = journal.queue()
        val entry = records.firstOrNull { it.eventId == id && it.conflict != null } ?: return@withTransaction
        removeOptimisticOperations(records)
        val change = decodeChange(entry.payload)
        val updated = if (retry && change.kind in setOf(ChangeKind.Edit, ChangeKind.Archive))
            change.copy(expected = products.find(change.productId)) else change
        journal.remove(id)
        if (retry) record(updated)
        rebuild()
    }

    suspend fun prepareImport(snapshot: Pair<List<Product>, List<StockMovement>>) = database.withTransaction {
        check(sequence() == 0L && journal.queue().isEmpty() && products.exportProducts().isEmpty()) {
            "Import wymaga pustego magazynu konta."
        }
        val change = StockChange(ChangeKind.Import,
            products = snapshot.first, operations = snapshot.second)
        check(change.products.size <= 100 && change.operations.size <= 2_000 && change.encode().toByteArray(Charsets.UTF_8).size <= 450_000) {
            "Kopia przekracza limit importu: 100 produktów, 2000 operacji lub 450 kB."
        }
        check(change.products.isNotEmpty() || change.operations.isNotEmpty()) { "Magazyn lokalny jest pusty." }
        record(change)
    }

    private suspend fun removeOptimisticOperations(records: List<PendingChange>) {
        records.forEach { entry -> decodeChange(entry.payload).movement?.let { operations.remove(it.id) } }
    }

    private suspend fun rebuild() {
        val base = journal.confirmed().map { readProduct(JSONObject(it.payload)) }
        val pending = journal.queue().filter { it.conflict == null }.toMutableList()
        val remoteIds = base.map { it.id }.toSet()
        products.clearCodes()
        products.exportProducts().forEach { if (it.id !in remoteIds) products.delete(it.id) }
        base.forEach {
            products.put(it)
            operations.relink(it.id)
        }
        for (entry in pending) {
            val change = decodeChange(entry.payload)
            if (change.kind == ChangeKind.Import) continue
            try {
                val (product, movement) = change.applyTo(products.find(change.productId))
                val duplicate = product?.code?.let { products.findIdByCode(it) }
                if (duplicate != null && duplicate != product?.id) throw SyncConflict("Kod produktu jest już przypisany.")
                if (product == null) products.delete(change.productId)
                else {
                    products.put(product)
                    operations.relink(product.id)
                }
                movement?.let { saveMovement(it) }
            } catch (conflict: SyncConflict) {
                journal.save(entry.copy(conflict = conflict.message))
            }
        }
    }

    private suspend fun confirm(product: Product) {
        journal.put(ConfirmedProduct(product.id, JSONObject(product.fields()).toString()))
    }

    private suspend fun saveMovement(movement: StockMovement) {
        operations.put(movement.copy(liveProductId = products.find(movement.productId)?.id))
    }
}
