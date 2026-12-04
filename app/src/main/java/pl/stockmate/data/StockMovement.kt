package pl.stockmate.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import pl.stockmate.domain.MeasureUnit

enum class MovementType(val action: String) {
    PZ("Przyjmij towar"), WZ("Wydaj towar")
}

@Entity(
    tableName = "stock_movements",
    foreignKeys = [ForeignKey(
        entity = Product::class,
        parentColumns = ["id"],
        childColumns = ["liveProductId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [
        Index("liveProductId"),
        Index("occurredAt", "id"),
        Index("productId", "occurredAt", "id"),
        Index("type", "occurredAt", "id"),
        Index("productId", "type", "occurredAt", "id")
    ]
)
data class StockMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val liveProductId: Long?,
    val productName: String,
    val unit: MeasureUnit,
    val type: MovementType,
    val quantity: Int,
    val beforeQuantity: Int,
    val afterQuantity: Int,
    val occurredAt: Long,
    val note: String?
)

data class HistoryProduct(val productId: Long, val productName: String)
