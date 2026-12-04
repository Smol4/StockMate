package pl.stockmate.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import pl.stockmate.domain.MovementCounts

@Dao
interface MovementDao {
    @Query("SELECT * FROM stock_movements WHERE occurredAt >= :start AND occurredAt < :end ORDER BY occurredAt DESC, id DESC")
    fun inRange(start: Long, end: Long): Flow<List<StockMovement>>

    @Query("SELECT * FROM stock_movements WHERE occurredAt >= :start AND occurredAt < :end ORDER BY occurredAt DESC, id DESC")
    suspend fun exportMovements(start: Long, end: Long): List<StockMovement>

    @Query("""
        SELECT COUNT(CASE WHEN type = 'PZ' THEN 1 END) AS receipts,
               COUNT(CASE WHEN type = 'WZ' THEN 1 END) AS issues
        FROM stock_movements WHERE occurredAt >= :start AND occurredAt < :end
    """)
    fun counts(start: Long, end: Long): Flow<MovementCounts>

    @Upsert suspend fun put(movement: StockMovement)

    @Query("DELETE FROM stock_movements WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("UPDATE stock_movements SET liveProductId = :id WHERE productId = :id AND liveProductId IS NULL")
    suspend fun relink(id: Long)

    @Insert
    suspend fun insert(movement: StockMovement)

    @RawQuery(observedEntities = [StockMovement::class])
    fun observe(query: SupportSQLiteQuery): Flow<List<StockMovement>>

    @Query("""
        SELECT movement.productId, COALESCE(products.name, movement.productName) AS productName
        FROM stock_movements AS movement
        JOIN (SELECT MAX(id) AS id FROM stock_movements GROUP BY productId) AS latest ON latest.id = movement.id
        LEFT JOIN products ON products.id = movement.liveProductId
        ORDER BY productName COLLATE NOCASE, movement.productId
    """)
    fun historyProducts(): Flow<List<HistoryProduct>>
}
