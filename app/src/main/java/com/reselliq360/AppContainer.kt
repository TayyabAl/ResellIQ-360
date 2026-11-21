package com.reselliq360

import android.app.Application
import android.content.Context
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.core.storage.BackupManager
import com.reselliq360.core.storage.ImageStorage
import com.reselliq360.data.repositories.*
import com.reselliq360.data.SampleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple manual dependency container (no DI framework → smaller APK). */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val db: AppDatabase = AppDatabase.build(context)
    val storage = ImageStorage(context)
    val images = ImageRepository(context, db, storage)
    val products = ProductRepository(db, storage) { images.enqueueDownloads() }
    val pricing = PricingRepository(db)
    val listings = ListingRepository(db)
    val orders = OrderRepository(db)
    val couriers = CourierRepository(db)
    val cod = CodRepository(db)
    val expenses = ExpenseRepository(db)
    val trends = TrendRepository(db)
    val reports = ReportsRepository(db)
    val settings = SettingsRepository(db)
    val backup = BackupManager(context, db, storage)
    val sample = SampleData(db, products, orders)
}

class ResellApp : Application() {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            runCatching {
                container.storage.ensureBaseFolders()
                container.pricing.ensureDefaults()
                container.images.enqueueDownloads()
            }
        }
    }
}
