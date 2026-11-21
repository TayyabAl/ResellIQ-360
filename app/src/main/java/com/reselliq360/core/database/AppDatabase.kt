package com.reselliq360.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.reselliq360.data.dao.*
import com.reselliq360.data.entities.*

@Database(
    entities = [
        BrandEntity::class, SupplierEntity::class, ProductEntity::class, ProductSourceEntity::class,
        ProductImageEntity::class, ProductVariantEntity::class, PriceHistoryEntity::class, CostProfileEntity::class,
        ProfitCalculationEntity::class, ListingEntity::class, OrderEntity::class, OrderItemEntity::class,
        OrderStatusLogEntity::class, CourierEntity::class, CourierShipmentEntity::class, CODSettlementEntity::class,
        ExpenseEntity::class, AppSettingsEntity::class, TrendSignalEntity::class
    ],
    version = AppDatabase.VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun brandDao(): BrandDao
    abstract fun supplierDao(): SupplierDao
    abstract fun productDao(): ProductDao
    abstract fun imageDao(): ImageDao
    abstract fun pricingDao(): PricingDao
    abstract fun listingDao(): ListingDao
    abstract fun orderDao(): OrderDao
    abstract fun courierDao(): CourierDao
    abstract fun codDao(): CodDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun settingsDao(): SettingsDao
    abstract fun trendDao(): TrendDao

    companion object {
        const val VERSION = 1
        const val NAME = "reselliq360.db"

        /**
         * Explicit migrations only. Destructive fallback is deliberately NOT enabled so financial
         * history is never wiped by an upgrade. Add Migration(n, n+1) objects here for every schema change.
         */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
