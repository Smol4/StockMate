package pl.stockmate.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface MovementDao {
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
