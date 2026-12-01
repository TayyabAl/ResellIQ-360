package com.saleone.data

import androidx.room.withTransaction
import com.saleone.core.Money
import com.saleone.core.net.CatalogReader
import com.saleone.core.net.CatalogResult
import com.saleone.domain.ModelCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

data class SyncResult(val site: String, val ok: Boolean, val items: Int, val events: Int, val message: String)

/** An ad as read from the Ad Library page. */
data class CapturedAd(val libraryId: String, val text: String, val imageUrl: String, val started: String, val page: String)

/**
 * Competitor Intel: reads tracked stores' public catalogues, records price history and a change radar,
 * keeps saved Meta Ad Library ads and the poster records used for auto poster updates.
 */
class IntelRepository(
    private val db: SaleDb,
    /** (title, text, productId) for watched / linked item changes. */
    private val notify: (String, String, Long?) -> Unit
) {
    private val dao get() = db.intel()

    /** Second network path (invisible WebView) for phones / networks where plain HTTP cannot connect. */
    @Volatile var webFallback: (suspend (String) -> String?)? = null

    /** Normal HTTP first; on a connection problem, try the same URL through the browser engine. */
    fun robustJson(url: String): com.saleone.core.net.FetchResult {
        val r = com.saleone.core.net.HttpClient.fetchJson(url)
        if (r is com.saleone.core.net.FetchResult.Failure && r.kind in setOf(com.saleone.core.net.FailureKind.OFFLINE, com.saleone.core.net.FailureKind.TIMEOUT, com.saleone.core.net.FailureKind.OTHER)) {
            val fb = webFallback ?: return r
            val txt = runCatching { kotlinx.coroutines.runBlocking { fb(url) } }.getOrNull()?.trim()
            if (txt != null && (txt.startsWith("{") || txt.startsWith("["))) return com.saleone.core.net.FetchResult.Success(txt, url)
            return r.copy(message = r.message + " (browser se bhi nahi khula — internet / data permission check karein)")
        }
        return r
    }

    fun events(limit: Int = 100): Flow<List<IntelEvent>> = dao.observeEvents(limit)
    fun unread(): Flow<Int> = dao.unreadEvents()
    fun watchlist(): Flow<List<IntelItem>> = dao.observeWatch()
    fun counts(): Flow<List<SiteCount>> = dao.observeCounts()
    fun item(id: Long): Flow<IntelItem?> = dao.observe(id)
    fun linked(productId: Long): Flow<List<IntelItem>> = dao.observeLinked(productId)
    suspend fun markRead() = dao.markEventsRead()
    suspend fun setWatch(id: Long, watch: Boolean) = dao.setWatch(id, watch)
    suspend fun link(id: Long, productId: Long?) = dao.link(id, productId)
    suspend fun search(q: String): List<IntelItem> = if (q.isBlank()) emptyList() else dao.search("%${q.trim()}%")
    suspend fun allActive(): List<IntelItem> = dao.allActive()
    suspend fun prices(ids: List<Long>): List<IntelPrice> = if (ids.isEmpty()) emptyList() else dao.pricesFor(ids)

    /** Items in other stores that are the same product (model code match, else close title). */
    suspend fun matchesFor(title: String, brand: String = "", model: String = ""): List<IntelItem> {
        val codes = ModelCodes.strong(ModelCodes.extract("$title $model"))
        val found = LinkedHashMap<Long, IntelItem>()
        codes.take(3).forEach { c -> dao.search("%$c%").forEach { found[it.id] = it } }
        if (found.isEmpty()) {
            val words = title.split(' ').filter { it.length > 3 }.take(3)
            if (words.size >= 2) dao.search("%${words[0]}%${words[1]}%").forEach { found[it.id] = it }
        }
        val key = ModelCodes.key("$title $model")
        return found.values.map { it to ModelCodes.score(title, key, brand, it.title, it.modelKey, it.brand) }
            .filter { it.second >= 60 }.sortedByDescending { it.second }.map { it.first }.take(20)
    }

    // ------------------------------------------------------------ catalogue sync
    suspend fun syncAll(notifyChanges: Boolean, progress: (String) -> Unit = {}): List<SyncResult> {
        val sites = db.sites().all().filter { it.enabled && SiteRole.tracked(it.role) && it.platform != Platform.DARAZ }
        val out = sites.map { s -> progress(s.name); sync(s, notifyChanges) }
        dao.pruneEvents(System.currentTimeMillis() - 60L * 86_400_000)
        return out
    }

    suspend fun sync(site: SiteEntity, notifyChanges: Boolean, progress: (Int, Int) -> Unit = { _, _ -> }): SyncResult = withContext(Dispatchers.IO) {
        val r = CatalogReader.read(site.homeUrl, site.platform, maxPages = 24, progress = progress, fetch = { robustJson(it) })
        if (r is CatalogResult.Error) return@withContext SyncResult(site.name, false, 0, 0, r.message)
        r as CatalogResult.Ok
        // Remember the detected platform so next time it goes straight there
        if (site.platform == Platform.OTHER && r.items.isNotEmpty()) db.sites().upsert(site.copy(platform = r.platform))
        val now = System.currentTimeMillis()
        val existing = dao.forSite(site.id).associateBy { it.extKey }
        val firstSync = existing.isEmpty()
        val inserts = ArrayList<IntelItem>()
        val updates = ArrayList<IntelItem>()
        val events = ArrayList<IntelEvent>()
        val prices = ArrayList<IntelPrice>()
        val watchedChanges = ArrayList<Pair<IntelItem, String>>()

        for (c in r.items) {
            val old = existing[c.key]
            val modelKey = ModelCodes.key(c.title + " " + c.sku)
            if (old == null) {
                inserts += IntelItem(
                    siteId = site.id, extKey = c.key, title = c.title, brand = c.brand, category = c.category, url = c.url, imageUrl = c.imageUrl,
                    sku = c.sku, modelKey = modelKey, price = c.price, oldPrice = c.oldPrice, prevPrice = null, available = c.available,
                    firstSeen = now, lastSeen = now, lastChangedAt = null, watch = false, productId = null, removed = false
                )
                continue
            }
            var u = old.copy(title = c.title, brand = c.brand, category = c.category, url = c.url, imageUrl = c.imageUrl.ifBlank { old.imageUrl },
                sku = c.sku, modelKey = modelKey, oldPrice = c.oldPrice, available = c.available, lastSeen = now, removed = false)
            fun ev(kind: String, o: Long?, n: Long?) { events += IntelEvent(at = now, siteId = site.id, itemId = old.id, kind = kind, title = c.title, oldValue = o, newValue = n, read = false) }
            if (c.price != null && old.price != null && c.price != old.price) {
                u = u.copy(price = c.price, prevPrice = old.price, lastChangedAt = now)
                prices += IntelPrice(itemId = old.id, at = now, price = c.price)
                ev(if (c.price < old.price) IntelKind.PRICE_DOWN else IntelKind.PRICE_UP, old.price, c.price)
                if (old.watch || old.productId != null) watchedChanges += u to "${Money.format(old.price)} → ${Money.format(c.price)}"
            } else if (c.price != null && old.price == null) {
                u = u.copy(price = c.price, lastChangedAt = now); prices += IntelPrice(itemId = old.id, at = now, price = c.price)
            }
            if (c.oldPrice != null && old.oldPrice == null) ev(IntelKind.SALE, c.oldPrice, c.price)
            if (old.available && !c.available) { ev(IntelKind.OUT, null, null); if (old.watch) watchedChanges += u to "Out of stock" }
            if (!old.available && c.available) { ev(IntelKind.BACK, null, c.price); if (old.watch) watchedChanges += u to "Back in stock" }
            if (old.removed) ev(IntelKind.BACK, null, c.price)
            updates += u
        }
        if (!r.partial) {
            val seen = r.items.map { it.key }.toSet()
            existing.values.filter { !it.removed && it.extKey !in seen }.forEach { gone ->
                updates += gone.copy(removed = true, lastChangedAt = now)
                events += IntelEvent(at = now, siteId = site.id, itemId = gone.id, kind = IntelKind.REMOVED, title = gone.title, oldValue = gone.price, newValue = null, read = false)
            }
        }
        db.withTransaction {
            val ids = dao.insertAll(inserts)
            inserts.forEachIndexed { i, it ->
                val id = ids.getOrNull(i) ?: -1L
                if (id > 0 && it.price != null) prices += IntelPrice(itemId = id, at = now, price = it.price)
                if (id > 0 && !firstSync) events += IntelEvent(at = now, siteId = site.id, itemId = id, kind = IntelKind.NEW, title = it.title, oldValue = null, newValue = it.price, read = false)
            }
            if (updates.isNotEmpty()) dao.updateAll(updates)
            if (prices.isNotEmpty()) dao.insertPrices(prices)
            if (events.isNotEmpty()) dao.insertEvents(events)
        }
        if (notifyChanges) {
            watchedChanges.take(5).forEach { (item, what) -> notify("${site.name}: ${item.title.take(50)}", what, item.productId) }
            val drops = events.count { it.kind == IntelKind.PRICE_DOWN }
            if (watchedChanges.isEmpty() && drops >= 3) notify("${site.name}: $drops price drops", "Competitor radar mein dekhein", null)
        }
        SyncResult(site.name, true, r.items.size, events.size, if (r.partial) "partial" else "")
    }

    // ------------------------------------------------------------ Ad Spy
    fun ads(): Flow<List<AdEntity>> = db.ads().observeAll()
    suspend fun updateAd(a: AdEntity) = db.ads().update(a)
    suspend fun deleteAd(a: AdEntity) = db.ads().delete(a)

    /** Saves ads read from the page; returns how many were new. */
    suspend fun saveAds(query: String, list: List<CapturedAd>): Int {
        var n = 0
        val now = System.currentTimeMillis()
        list.filter { it.libraryId.isNotBlank() }.forEach { c ->
            val key = ModelCodes.key(c.text)
            val match = ModelCodes.strong(key.split(' ').filter { it.isNotBlank() }).firstNotNullOfOrNull { code -> dao.search("%$code%").firstOrNull() }
            val id = db.ads().insert(
                AdEntity(libraryId = c.libraryId, query = query, page = c.page, text = c.text, imageUrl = c.imageUrl, started = c.started,
                    startedAt = parseStarted(c.started), capturedAt = now, modelKey = key, matchedItemId = match?.id, starred = false)
            )
            if (id > 0) n++
        }
        return n
    }

    private val dateFormats = listOf("d MMM yyyy", "MMM d, yyyy", "d MMMM yyyy", "MMMM d, yyyy", "dd MMM yyyy")

    fun parseStarted(s: String): Long? {
        val t = s.trim().substringBefore("·").trim()
        if (t.isBlank()) return null
        for (f in dateFormats) {
            val v = runCatching { SimpleDateFormat(f, Locale.ENGLISH).apply { isLenient = false }.parse(t)?.time }.getOrNull()
            if (v != null) return v
        }
        return null
    }

    // ------------------------------------------------------------ posters (auto update)
    fun posters(): Flow<List<PosterRecord>> = db.posters().observeAll()
    fun stalePosters(): Flow<Int> = db.posters().staleCount()
    suspend fun savePoster(p: PosterRecord): Long = db.posters().insert(p)
    suspend fun updatePoster(p: PosterRecord) = db.posters().update(p)
    suspend fun deletePoster(p: PosterRecord) = db.posters().delete(p)
    /** Called when a product's selling price changes. Returns how many posters became out of date. */
    suspend fun onPriceChanged(productId: Long, price: Long): Int = db.posters().markStale(productId, price)
}
