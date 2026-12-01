package com.saleone

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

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
    lateinit var scenes: com.saleone.media.SceneRenderer private set
    lateinit var intel: com.saleone.data.IntelRepository private set

    /** Hand-off between the browser / deal list and the "new product" review screen. */
    @Volatile var pendingDraft: ExtractedProduct? = null

    /** Images to show in the full-screen viewer (product images when pid > 0, gallery files otherwise). */
    @Volatile var viewerRefs: List<String> = emptyList()
    @Volatile var viewerIndex: Int = 0
    @Volatile var viewerPid: Long = 0

    /** Which Sales sub-tab to open next (e.g. Leads from a follow-up notification). */
    @Volatile var pendingSalesTab: Int? = null
    /** Keyword handed from Trends to Discover. */
    @Volatile var pendingDiscover: String? = null
    /** Screen to open from a notification (observed by the navigation). */
    var pendingRoute by androidx.compose.runtime.mutableStateOf<String?>(null)

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        db = SaleDb.build(this)
        settings = SettingsStore(this)
        repo = Repository(db, settings, { alert -> Notifier.notify(this, alert) }, { lead -> com.saleone.work.LeadNotifier.notify(this, lead) })
        images = ImageTools(this)
        intel = com.saleone.data.IntelRepository(db) { title, text, pid -> com.saleone.work.IntelNotifier.show(this, title, text, pid) }
        intel.webFallback = { url -> com.saleone.core.net.WebFetcher.text(this, url) }
        catalogue = CatalogueBuilder(images)
        scenes = com.saleone.media.SceneRenderer(this)
        Notifier.ensureChannel(this)
        PriceWatchWorker.schedule(this, settings.current.watchHours, replace = false)
        com.saleone.work.DailyPlanWorker.schedule(this, settings.current.dailyHour, replace = false)
        scope.launch {
            runCatching { repo.ensureDefaultSites() }
            runCatching { repo.ensureDefaultCategories() }
            runCatching { images.cleanupTemp() }
        }
    }
}
