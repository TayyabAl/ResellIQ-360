package com.saleone

import android.app.Application
import com.saleone.core.net.ExtractedProduct
import com.saleone.data.Repository
import com.saleone.data.SaleDb
import com.saleone.data.SettingsStore
import com.saleone.media.CatalogueBuilder
import com.saleone.media.ImageTools
import com.saleone.work.Notifier
import com.saleone.work.PriceWatchWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SaleOneApp : Application() {
    lateinit var db: SaleDb private set
    lateinit var settings: SettingsStore private set
    lateinit var repo: Repository private set
    lateinit var images: ImageTools private set
    lateinit var catalogue: CatalogueBuilder private set

    /** Hand-off between the browser / deal list and the "new product" review screen. */
    @Volatile var pendingDraft: ExtractedProduct? = null

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        db = SaleDb.build(this)
        settings = SettingsStore(this)
        repo = Repository(db, settings) { alert -> Notifier.notify(this, alert) }
        images = ImageTools(this)
        catalogue = CatalogueBuilder(images)
        Notifier.ensureChannel(this)
        PriceWatchWorker.schedule(this, settings.current.watchHours, replace = false)
        scope.launch {
            runCatching { repo.ensureDefaultSites() }
            runCatching { images.cleanupOut() }
        }
    }
}
