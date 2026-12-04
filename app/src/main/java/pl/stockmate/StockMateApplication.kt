package pl.stockmate

import android.app.Application
import androidx.room.Room
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockDatabase
import pl.stockmate.data.migrateStock1To2
import pl.stockmate.data.migrateStock2To3

class StockMateApplication : Application() {
    val repository by lazy {
        val database = Room.databaseBuilder(this, StockDatabase::class.java, "stockmate.db")
            .addMigrations(migrateStock1To2, migrateStock2To3)
            .build()
        ProductRepository(database)
    }
}
