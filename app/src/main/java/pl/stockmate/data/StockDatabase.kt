package pl.stockmate.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Product::class, StockMovement::class], version = 3)
abstract class StockDatabase : RoomDatabase() {
    abstract fun products(): ProductDao
    abstract fun movements(): MovementDao
}

val migrateStock1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE products ADD COLUMN code TEXT")
        db.execSQL("ALTER TABLE products ADD COLUMN category TEXT NOT NULL DEFAULT 'Bez kategorii'")
        db.execSQL("ALTER TABLE products ADD COLUMN unit TEXT NOT NULL DEFAULT 'Pieces'")
        db.execSQL("ALTER TABLE products ADD COLUMN priceCents INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN minimum INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN modifiedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE products SET modifiedAt = createdAt")
        db.execSQL("CREATE UNIQUE INDEX index_products_code ON products(code)")
    }
}

val migrateStock2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE stock_movements (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                productId INTEGER NOT NULL, liveProductId INTEGER, productName TEXT NOT NULL,
                unit TEXT NOT NULL, type TEXT NOT NULL, quantity INTEGER NOT NULL,
                beforeQuantity INTEGER NOT NULL, afterQuantity INTEGER NOT NULL,
                occurredAt INTEGER NOT NULL, note TEXT,
                FOREIGN KEY(liveProductId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE SET NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX index_stock_movements_liveProductId ON stock_movements(liveProductId)")
        db.execSQL("CREATE INDEX index_stock_movements_occurredAt_id ON stock_movements(occurredAt, id)")
        db.execSQL("CREATE INDEX index_stock_movements_productId_occurredAt_id ON stock_movements(productId, occurredAt, id)")
        db.execSQL("CREATE INDEX index_stock_movements_type_occurredAt_id ON stock_movements(type, occurredAt, id)")
        db.execSQL("CREATE INDEX index_stock_movements_productId_type_occurredAt_id ON stock_movements(productId, type, occurredAt, id)")
    }
}
