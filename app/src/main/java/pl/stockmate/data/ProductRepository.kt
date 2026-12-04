package pl.stockmate.data

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import pl.stockmate.domain.ProductInput
import pl.stockmate.domain.ReportRange
import pl.stockmate.sync.ChangeKind
import pl.stockmate.sync.StockChange
import pl.stockmate.sync.SyncStore
import pl.stockmate.sync.stableNumber

enum class MovementResult { Saved, InvalidQuantity, InsufficientStock, Overflow, Missing }

class ProductRepository(private val database: StockDatabase, account: Boolean = false) {
    internal val sync = if (account) SyncStore(database) else null
    private val dao = database.products()
    private val movements = database.movements()
    val products = dao.observeAll()
    val historyProducts = movements.historyProducts()

    fun history(productId: Long?, type: MovementType?, newestFirst: Boolean, limit: Long) =
        movements.observe(SimpleSQLiteQuery(
            buildString {
                append("SELECT * FROM stock_movements")
                val filters = listOfNotNull(
                    "productId = ?".takeIf { productId != null },
                    "type = ?".takeIf { type != null }
                )
                if (filters.isNotEmpty()) append(filters.joinToString(" AND ", prefix = " WHERE "))
                append(if (newestFirst) " ORDER BY occurredAt DESC, id DESC" else " ORDER BY occurredAt, id")
                append(" LIMIT ?")
            },
            listOfNotNull<Any>(productId, type?.name, limit).toTypedArray()
        ))

    fun movementCounts(range: ReportRange) = movements.counts(range.start, range.endExclusive)

    fun movementsInRange(range: ReportRange) = movements.inRange(range.start, range.endExclusive)

    suspend fun exportProducts() = dao.exportProducts()

    suspend fun exportMovements(range: ReportRange) = movements.exportMovements(range.start, range.endExclusive)

    internal suspend fun snapshot(): Pair<List<Product>, List<StockMovement>> = database.withTransaction {
        exportProducts() to exportMovements(ReportRange(0, Long.MAX_VALUE))
    }

    suspend fun findProductIdByCode(code: String): Long? = dao.findIdByCode(code)

    suspend fun save(input: ProductInput, existing: Product?): Boolean = database.withTransaction {
        val current = existing?.let { dao.find(it.id) }
        if (existing != null && current == null) return@withTransaction false
        val now = System.currentTimeMillis()
        val product = Product(
            id = current?.id ?: if (sync == null) 0 else stableNumber(),
            name = input.name,
            quantity = current?.quantity ?: 0,
            createdAt = current?.createdAt ?: now,
            description = input.description,
            code = input.code,
            category = input.category,
            unit = current?.unit ?: input.unit,
            priceCents = input.priceCents,
            minimum = input.minimum,
            modifiedAt = now
        )
        if (current != null) {
            if (dao.update(product) == 0) return@withTransaction false
            sync?.record(StockChange(ChangeKind.Edit, productId = product.id, product = product, expected = current))
            return@withTransaction true
        }
        val id = dao.insert(product)
        val registered = product.copy(id = id, quantity = input.quantity)
        val initial = if (input.quantity > 0) {
            record(product.copy(id = id), MovementType.PZ, input.quantity, input.quantity, now, "Stan początkowy nowego produktu")
        } else null
        sync?.record(StockChange(ChangeKind.Create, productId = id, product = registered, movement = initial))
        true
    }

    suspend fun delete(id: Long): Boolean = database.withTransaction {
        val product = dao.find(id) ?: return@withTransaction false
        if (dao.delete(id) == 0) return@withTransaction false
        sync?.record(StockChange(ChangeKind.Archive, productId = id, expected = product))
        true
    }

    suspend fun move(productId: Long, type: MovementType, quantity: Int, note: String?): MovementResult {
        if (quantity <= 0) return MovementResult.InvalidQuantity
        return database.withTransaction {
            val product = dao.find(productId) ?: return@withTransaction MovementResult.Missing
            val delta = if (type == MovementType.PZ) quantity.toLong() else -quantity.toLong()
            val after = product.quantity.toLong() + delta
            if (after < 0) return@withTransaction MovementResult.InsufficientStock
            if (after > Int.MAX_VALUE) return@withTransaction MovementResult.Overflow
            val operation = record(product, type, quantity, after.toInt(), System.currentTimeMillis(), note?.trim()?.ifEmpty { null })
            sync?.record(StockChange(ChangeKind.Move, productId = product.id, movement = operation))
            MovementResult.Saved
        }
    }

    private suspend fun record(
        product: Product, type: MovementType, quantity: Int, after: Int, now: Long, note: String?
    ): StockMovement {
        check(dao.updateQuantity(product.id, after, now) == 1)
        val operation = StockMovement(
            id = if (sync == null) 0 else stableNumber(),
            productId = product.id,
            liveProductId = product.id,
            productName = product.name,
            unit = product.unit,
            type = type,
            quantity = quantity,
            beforeQuantity = product.quantity,
            afterQuantity = after,
            occurredAt = now,
            note = note
        )
        movements.insert(operation)
        return operation
    }
}
