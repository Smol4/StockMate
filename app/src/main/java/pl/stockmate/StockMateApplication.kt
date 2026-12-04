package pl.stockmate

import android.app.Application
import androidx.room.Room
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase

class StockMateApplication : Application() {
    val repository by lazy {
        val database = Room.databaseBuilder(this, StockDatabase::class.java, "stockmate.db").build()
        ProductRepository(database.products())
    }
}
