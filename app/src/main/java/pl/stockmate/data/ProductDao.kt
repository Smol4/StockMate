package pl.stockmate.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE, id")
    fun observeAll(): Flow<List<Product>>

    @Query("SELECT id FROM products WHERE code = :code LIMIT 1")
    suspend fun findIdByCode(code: String): Long?

    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE, id")
    suspend fun exportProducts(): List<Product>

    @Insert
    suspend fun insert(product: Product): Long

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun find(id: Long): Product?

    @Query("UPDATE products SET quantity = :quantity, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updateQuantity(id: Long, quantity: Int, modifiedAt: Long): Int

    @Update
    suspend fun update(product: Product): Int

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun delete(id: Long): Int
}
