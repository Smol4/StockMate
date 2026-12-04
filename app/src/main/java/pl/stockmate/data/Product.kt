package pl.stockmate.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import pl.stockmate.domain.MeasureUnit

@Entity(tableName = "products", indices = [Index(value = ["code"], unique = true)])
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val quantity: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val description: String? = null,
    val code: String? = null,
    @ColumnInfo(defaultValue = "'Bez kategorii'") val category: String = "Bez kategorii",
    @ColumnInfo(defaultValue = "'Pieces'") val unit: MeasureUnit = MeasureUnit.Pieces,
    @ColumnInfo(defaultValue = "0") val priceCents: Long = 0,
    @ColumnInfo(defaultValue = "0") val minimum: Int = 0,
    @ColumnInfo(defaultValue = "0") val modifiedAt: Long = createdAt
) {
    val belowMinimum: Boolean get() = minimum > 0 && quantity <= minimum
}
