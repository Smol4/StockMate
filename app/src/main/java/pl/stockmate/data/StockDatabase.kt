package pl.stockmate.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Product::class], version = 1)
abstract class StockDatabase : RoomDatabase() {
    abstract fun products(): ProductDao
}
