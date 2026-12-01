package com.saleone.data

import androidx.room.withTransaction
import com.saleone.core.Codes
import com.saleone.core.Money
import com.saleone.core.Similarity
import com.saleone.core.UrlValidator
import com.saleone.core.net.Deal
import com.saleone.core.net.PriceChecker
import com.saleone.domain.PricingEngine
import com.saleone.domain.PricingInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Everything needed to create a product from a link, the browser, a deal or manual entry. */
data class ProductDraft(
    val title: String = "",
    val brand: String = "",
    val model: String = "",
    val category: String = "Electronics & computers",
    val condition: String = "New",
    val description: String = "",
    val specs: List<Pair<String, String>> = emptyList(),
    val images: List<String> = emptyList(),
    val sourceSite: String = "",
    val sourceUrl: String = "",
    val sourcePrice: Long? = null,
    val sourceOldPrice: Long? = null,
    val myPrice: Long? = null,
    val notes: String = ""
)

data class CheckSummary(val checked: Int, val changed: Int, val errors: Int, val alerts: Int)

/** How an imported product relates to what is already in the database. */
enum class DupType(val label: String) { EXACT("Exact match"), PROBABLE("Probable match"), VARIANT("Different variant") }
data class DupMatch(val productId: Long, val sku: String, val title: String, val type: DupType)

class Repository(
    val db: SaleDb,
    val settings: SettingsStore,
    private val notifier: (AlertEntity) -> Unit,
    private val leadNotifier: (LeadEntity) -> Unit = {}
) {

    // ---------- Flows ----------
    fun productRows(): Flow<List<ProductRow>> = db.products().observeRows()
    fun product(id: Long): Flow<ProductEntity?> = db.products().observe(id)
    fun sources(productId: Long): Flow<List<SourceEntity>> = db.sources().observeFor(productId)
    fun history(productId: Long): Flow<List<PriceHistoryEntity>> = db.history().observeFor(productId)
    fun alerts(): Flow<List<AlertEntity>> = db.alerts().observeAll()
    fun productAlerts(productId: Long): Flow<List<AlertEntity>> = db.alerts().observeFor(productId)
    fun unreadAlerts(): Flow<Int> = db.alerts().unreadCount()
    fun ideas(): Flow<List<IdeaEntity>> = db.ideas().observeAll()
    fun sites(): Flow<List<SiteEntity>> = db.sites().observeAll()
    fun orders(): Flow<List<OrderEntity>> = db.orders().observeAll()
    fun productOrders(productId: Long): Flow<List<OrderEntity>> = db.orders().observeFor(productId)

    // ---------- Activity log ----------
    fun activity(limit: Int = 50): Flow<List<ActivityEntity>> = db.activity().observeRecent(limit)
    suspend fun log(kind: String, message: String, productId: Long? = null) {
        runCatching { db.activity().insert(ActivityEntity(kind = kind, message = message, productId = productId)) }
    }

    // ---------- Categories ----------
    fun categories(): Flow<List<CategoryEntity>> = db.categories().observeAll()
    suspend fun allCategories() = db.categories().all()
    suspend fun ensureDefaultCategories() {
        if (db.categories().count() > 0) return
        db.withTransaction {
            com.saleone.domain.DefaultCategories.tree.forEachIndexed { pi, (parent, subs) ->
                val pid = db.categories().insert(CategoryEntity(name = parent.first, keywords = parent.second, sort = pi))
                subs.forEachIndexed { si, (name, kw) -> db.categories().insert(CategoryEntity(name = name, parentId = pid, keywords = kw, sort = si)) }
            }
        }
    }
    suspend fun saveCategory(c: CategoryEntity) { if (c.id == 0L) db.categories().insert(c) else db.categories().update(c) }
    suspend fun deleteCategory(c: CategoryEntity) = db.withTransaction { db.categories().deleteChildren(c.id); db.categories().delete(c) }
    suspend fun detectCategory(text: String) = com.saleone.domain.CategoryIntelligence.detect(text, db.categories().all())

    // ---------- Duplicate intelligence ----------
    suspend fun findDuplicates(url: String, title: String, brand: String = "", model: String = ""): List<DupMatch> {
        val norm = UrlValidator.normalize(url)
        val out = mutableListOf<DupMatch>()
        val sources = db.sources().all()
        val products = db.products().all().filter { it.status != ProductStatus.ARCHIVED }
        for (p in products) {
            val sameUrl = norm.isNotEmpty() && sources.any { it.productId == p.id && UrlValidator.normalize(it.url) == norm }
            val sameModel = model.isNotBlank() && p.model.isNotBlank() && p.model.equals(model, true) &&
                (brand.isBlank() || p.brand.isBlank() || p.brand.equals(brand, true))
            val sim = Similarity.jaccard(p.title, title)
            val type = when {
                sameUrl || sameModel -> DupType.EXACT
                sim >= 0.7 -> DupType.PROBABLE
                sim >= 0.45 && (brand.isBlank() || p.brand.equals(brand, true)) -> DupType.VARIANT
                else -> null
            }
            if (type != null) out += DupMatch(p.id, p.sku, p.title, type)
        }
        return out.sortedBy { it.type.ordinal }.take(5)
    }

    // ---------- Products ----------
    suspend fun createProduct(d: ProductDraft): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val sku = Codes.sku(settings.nextSeq("sku_seq"))
        val id = db.products().insert(
            ProductEntity(
                sku = sku,
                title = d.title.ifBlank { "Untitled product" }.trim(),
                brand = d.brand.trim(),
                model = d.model.trim(),
                category = d.category,
                condition = d.condition,
                description = d.description.trim(),
                specs = d.specs.joinToString("\n") { "${it.first}: ${it.second}" },
                images = d.images.distinct().joinToString("\n"),
                myPrice = d.myPrice,
                costBasis = if (d.myPrice != null) d.sourcePrice else null,
                notes = d.notes,
                createdAt = now,
                updatedAt = now
            )
        )
        if (d.sourceUrl.isNotBlank() || d.sourcePrice != null) {
            val sid = db.sources().insert(
                SourceEntity(
                    productId = id,
                    site = d.sourceSite.ifBlank { UrlValidator.host(d.sourceUrl).ifBlank { "Source" } },
                    url = d.sourceUrl,
                    price = d.sourcePrice,
                    oldPrice = d.sourceOldPrice,
                    lastChecked = if (d.sourcePrice != null) now else null
                )
            )
            if (d.sourcePrice != null) db.history().insert(PriceHistoryEntity(productId = id, sourceId = sid, price = d.sourcePrice, at = now))
        }
        // Category Intelligence
        runCatching {
            com.saleone.domain.CategoryIntelligence.detect(d.title + " " + d.brand, db.categories().all())?.let { m ->
                db.products().get(id)?.let { p -> db.products().update(p.copy(bizCategory = m.parent, subcategory = m.sub)) }
            }
        }
        db.activity().insert(ActivityEntity(kind = "PRODUCT", message = "$sku added: ${d.title.take(60)}", productId = id))
        id
    }

    suspend fun getProduct(id: Long) = db.products().get(id)

    suspend fun saveProduct(p: ProductEntity) = db.products().update(p.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteProduct(p: ProductEntity) = db.products().delete(p)

    suspend fun duplicateProduct(p: ProductEntity): Long {
        val src = db.sources().forProduct(p.id).firstOrNull()
        return createProduct(
            ProductDraft(
                title = p.title + " (copy)", brand = p.brand, model = p.model, category = p.category, condition = p.condition,
                description = p.description, specs = p.specList, images = p.imageList,
                sourceSite = src?.site.orEmpty(), sourceUrl = src?.url.orEmpty(), sourcePrice = src?.price, myPrice = p.myPrice
            )
        )
    }

    suspend fun applyPrice(productId: Long, price: Long) {
        val p = db.products().get(productId) ?: return
        val cost = bestCost(productId)
        saveProduct(p.copy(myPrice = price, costBasis = cost))
        log("PRICE", "${p.sku} price set to ${Money.format(price)}", productId)
        // Posters showing the old price need an update
        val stale = runCatching { db.posters().markStale(productId, price) }.getOrDefault(0)
        if (stale > 0) emit(AlertEntity(productId = productId, kind = AlertKind.POSTER, title = "Poster update: ${p.title.take(40)}",
            message = "$stale poster(s) show the old price. Manage → My posters → Update.", oldPrice = p.myPrice, newPrice = price), true)
    }

    suspend fun setStatus(productId: Long, status: String, fbUrl: String? = null) {
        val p = db.products().get(productId) ?: return
        val listedAt = when {
            status == ProductStatus.LISTED && p.status != ProductStatus.LISTED -> System.currentTimeMillis()
            status == ProductStatus.LISTED -> p.listedAt ?: System.currentTimeMillis()
            else -> p.listedAt
        }
        if (status != p.status) log("STATUS", "${p.sku} → ${ProductStatus.label(status)}", productId)
        saveProduct(p.copy(status = status, listedAt = listedAt, fbUrl = fbUrl ?: p.fbUrl, lastStaleAlertAt = if (status == ProductStatus.LISTED && p.status != ProductStatus.LISTED) null else p.lastStaleAlertAt))
    }

    /** "Renew" a listing after re-posting on Marketplace: resets its age. */
    suspend fun renewListing(productId: Long) {
        val p = db.products().get(productId) ?: return
        saveProduct(p.copy(status = ProductStatus.LISTED, listedAt = System.currentTimeMillis(), lastStaleAlertAt = null))
    }

    suspend fun bestCost(productId: Long): Long? =
        db.sources().forProduct(productId).filter { it.available && it.price != null }.minOfOrNull { it.price!! }

    fun pricingInput(cost: Long, s: AppSettings = settings.current, market: Long? = null): PricingInput = PricingInput(
        cost = cost, delivery = s.deliveryCost, packaging = s.packaging, codFeeBp = s.codFeeBp,
        returnRiskBp = s.returnRiskBp, targetMarginBp = s.targetMarginBp, minProfit = s.minProfit,
        roundStep = s.roundStep, end99 = s.end99, marketPrice = market
    )

    // ---------- Sources & price watch ----------
    suspend fun addSource(productId: Long, site: String, url: String, price: Long?, oldPrice: Long? = null): Long {
        val now = System.currentTimeMillis()
        val sid = db.sources().insert(
            SourceEntity(productId = productId, site = site.ifBlank { UrlValidator.host(url).ifBlank { "Source" } }, url = url.trim(),
                price = price, oldPrice = oldPrice, lastChecked = if (price != null) now else null)
        )
        if (price != null) db.history().insert(PriceHistoryEntity(productId = productId, sourceId = sid, price = price, at = now))
        return sid
    }

    suspend fun updateSource(s: SourceEntity) {
        val old = db.sources().get(s.id)
        db.sources().update(s)
        if (s.price != null && old?.price != s.price) {
            db.history().insert(PriceHistoryEntity(productId = s.productId, sourceId = s.id, price = s.price))
        }
    }

    suspend fun deleteSource(s: SourceEntity) = db.sources().delete(s)

    /** Checks one source online and records changes/alerts. Returns true if the price changed. */
    suspend fun refreshSource(s: SourceEntity, notify: Boolean = true): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        if (s.url.isBlank()) return@withContext false to 0
        val r = PriceChecker.check(s.url)
        val now = System.currentTimeMillis()
        var alerts = 0
        val product = db.products().get(s.productId) ?: return@withContext false to 0
        val newPrice = r.price
        if (newPrice == null) {
            val nowUnavailable = r.available == false
            db.sources().update(s.copy(lastChecked = now, lastError = r.error ?: "", available = if (nowUnavailable) false else s.available))
            if (nowUnavailable && s.available) {
                alerts++
                emit(AlertEntity(productId = s.productId, sourceId = s.id, kind = AlertKind.UNAVAILABLE,
                    title = "${product.sku}: stock khatam", message = "${s.site} par \"${product.title.take(60)}\" ab available nahi."), notify)
            }
            return@withContext false to alerts
        }
        val old = s.price
        val changed = old != null && old != newPrice
        val available = r.available ?: true
        db.sources().update(
            s.copy(price = newPrice, oldPrice = r.oldPrice, available = available, lastChecked = now,
                lastChanged = if (changed) now else s.lastChanged, lastError = "")
        )
        if (old == null || changed) db.history().insert(PriceHistoryEntity(productId = s.productId, sourceId = s.id, price = newPrice, at = now))
        if (!available && s.available) {
            alerts++
            emit(AlertEntity(productId = s.productId, sourceId = s.id, kind = AlertKind.UNAVAILABLE,
                title = "${product.sku}: stock khatam", message = "${s.site} par \"${product.title.take(60)}\" ab available nahi."), notify)
        }
        if (changed && old != null) {
            val diffBp = abs(newPrice - old) * 10_000 / maxOf(old, 1L)
            if (diffBp >= settings.current.alertThresholdBp) {
                val up = newPrice > old
                alerts++
                emit(AlertEntity(productId = s.productId, sourceId = s.id, kind = if (up) AlertKind.PRICE_UP else AlertKind.PRICE_DOWN,
                    title = "${product.sku}: price ${if (up) "barh gayi " else "kam ho gayi "}",
                    message = "${s.site}: ${Money.format(old)} → ${Money.format(newPrice)} (${product.title.take(50)})",
                    oldPrice = old, newPrice = newPrice), notify)
            }
            alerts += evaluateLoss(s.productId, notify)
        }
        changed to alerts
    }

    /** If my listed price no longer covers the cheapest cost + minimum profit, raise a LOSS alert. */
    private suspend fun evaluateLoss(productId: Long, notify: Boolean): Int {
        val p = db.products().get(productId) ?: return 0
        val myPrice = p.myPrice ?: return 0
        if (p.status != ProductStatus.LISTED && p.status != ProductStatus.DRAFT) return 0
        val cost = bestCost(productId) ?: return 0
        val input = pricingInput(cost)
        val profit = PricingEngine.profitAt(myPrice, input)
        if (profit >= settings.current.minProfit) return 0
        val rec = PricingEngine.calculate(input).recommended
        emit(AlertEntity(productId = productId, kind = AlertKind.LOSS,
            title = "${p.sku}: price update karein ",
            message = "Cost ab ${Money.format(cost)} hai. Aap ki price ${Money.format(myPrice)} par profit ${Money.format(profit)}. Suggested: ${Money.format(rec.price)}",
            oldPrice = myPrice, newPrice = rec.price), notify)
        return 1
    }

    private suspend fun emit(a: AlertEntity, notify: Boolean) {
        val id = db.alerts().insert(a)
        log("ALERT", a.title, a.productId)
        if (notify) runCatching { notifier(a.copy(id = id)) }
    }

    suspend fun checkAll(notify: Boolean = true): CheckSummary {
        val list = db.sources().watched()
        var changed = 0; var errors = 0; var alerts = 0
        for (s in list) {
            val (c, a) = runCatching { refreshSource(s, notify) }.getOrElse { errors++; false to 0 }
            if (c) changed++
            alerts += a
            if (db.sources().get(s.id)?.lastError?.isNotBlank() == true) errors++
        }
        alerts += checkStale(notify)
        alerts += checkFollowUps(notify)
        return CheckSummary(list.size, changed, errors, alerts)
    }

    suspend fun checkProduct(productId: Long): CheckSummary {
        val list = db.sources().forProduct(productId).filter { it.url.isNotBlank() }
        var changed = 0; var errors = 0; var alerts = 0
        for (s in list) {
            val (c, a) = runCatching { refreshSource(s, notify = false) }.getOrElse { errors++; false to 0 }
            if (c) changed++
            alerts += a
        }
        return CheckSummary(list.size, changed, errors, alerts)
    }

    private suspend fun checkStale(notify: Boolean): Int {
        val s = settings.current
        val dayMs = 24L * 60 * 60 * 1000
        val now = System.currentTimeMillis()
        var n = 0
        for (p in db.products().listed()) {
            val listedAt = p.listedAt ?: continue
            val age = now - listedAt
            if (age < s.staleDays * dayMs) continue
            val last = p.lastStaleAlertAt
            if (last != null && now - last < s.staleDays * dayMs) continue
            emit(AlertEntity(productId = p.id, kind = AlertKind.STALE, title = "${p.sku}: listing purani ho gayi",
                message = "${age / dayMs} din purani listing. Price check karke Marketplace par renew/repost karein."), notify)
            db.products().update(p.copy(lastStaleAlertAt = now))
            n++
        }
        return n
    }

    suspend fun markAlertsRead() = db.alerts().markAllRead()
    suspend fun markAlertRead(id: Long) = db.alerts().markRead(id)
    suspend fun clearAlerts() = db.alerts().clear()

    // ---------- Ideas & deals ----------
    suspend fun saveIdea(d: Deal): Long = db.ideas().insert(
        IdeaEntity(title = d.title, site = d.site, url = d.url, price = d.price, oldPrice = d.oldPrice, imageUrl = d.imageUrl, soldInfo = d.soldInfo)
    )

    suspend fun saveIdea(i: IdeaEntity): Long = if (i.id == 0L) db.ideas().insert(i) else { db.ideas().update(i); i.id }
    suspend fun deleteIdea(i: IdeaEntity) = db.ideas().delete(i)

    /** How many other ideas look like the same item on a different site. */
    fun crossSiteMatches(idea: IdeaEntity, all: List<IdeaEntity>): Int =
        all.count { it.id != idea.id && !it.site.equals(idea.site, true) && Similarity.jaccard(it.title, idea.title) >= 0.5 }

    // ---------- Sites ----------
    suspend fun ensureDefaultSites() {
        if (db.sites().count() > 0) return
        val defaults = listOf(
            SiteEntity(name = "Japan Electronics", homeUrl = "https://japanelectronics.com.pk", saleUrl = "https://japanelectronics.com.pk/collections/all",
                searchUrl = "https://japanelectronics.com.pk/search?q={q}", platform = Platform.SHOPIFY, sort = 1, role = SiteRole.BOTH),
            SiteEntity(name = "Bismillah Electronics", homeUrl = "https://bismillahelectronics.pk", saleUrl = "https://bismillahelectronics.pk/collections/all",
                searchUrl = "https://bismillahelectronics.pk/search?q={q}", platform = Platform.SHOPIFY, sort = 2, role = SiteRole.BOTH),
            SiteEntity(name = "Umar Electronics", homeUrl = "https://umarelectronics.pk", saleUrl = "https://umarelectronics.pk",
                searchUrl = "https://www.google.com/search?q=site%3Aumarelectronics.pk+{q}", platform = Platform.OTHER, sort = 3, role = SiteRole.BOTH),
            SiteEntity(name = "Daraz", homeUrl = "https://www.daraz.pk", saleUrl = "https://www.daraz.pk",
                searchUrl = "https://www.daraz.pk/catalog/?q={q}", platform = Platform.DARAZ, sort = 4),
            SiteEntity(name = "Friends Home", homeUrl = "https://www.google.com/search?q=Friends+Home+online+store+Pakistan", saleUrl = "",
                searchUrl = "https://www.google.com/search?q=Friends+Home+{q}", platform = Platform.OTHER, sort = 5)
        )
        defaults.forEach { db.sites().upsert(it) }
    }

    suspend fun saveSite(s: SiteEntity) = db.sites().upsert(s)
    suspend fun deleteSite(s: SiteEntity) = db.sites().delete(s)
    suspend fun site(id: Long) = db.sites().get(id)

    // ---------- Leads (sales pipeline) ----------
    fun leads(): Flow<List<LeadEntity>> = db.leads().observeAll()
    suspend fun getLead(id: Long) = db.leads().get(id)
    suspend fun saveLead(l: LeadEntity): Long {
        val now = System.currentTimeMillis()
        return if (l.id == 0L) db.leads().insert(l.copy(createdAt = now, updatedAt = now)) else { db.leads().update(l.copy(updatedAt = now)); l.id }
    }
    suspend fun deleteLead(l: LeadEntity) = db.leads().delete(l)

    /** Turns a lead into an order (prefilled with product price & best cost) and marks the lead Ordered. */
    suspend fun leadToOrder(l: LeadEntity): Long {
        val p = l.productId?.let { db.products().get(it) }
        val s = settings.current
        val sale = l.offer ?: p?.myPrice ?: 0L
        val cost = l.productId?.let { bestCost(it) } ?: 0L
        val oid = saveOrder(
            OrderEntity(
                code = "", productId = p?.id, sku = p?.sku.orEmpty(), title = p?.title ?: l.productTitle,
                qty = 1, salePrice = sale, costPrice = cost, deliveryCost = s.deliveryCost, packaging = s.packaging,
                codFee = Money.percentOf(sale, s.codFeeBp), customerName = l.name, phone = l.phone, notes = "Lead: ${l.channel}"
            )
        )
        saveLead(l.copy(status = LeadStatus.ORDERED, followUpAt = null))
        return oid
    }

    private suspend fun checkFollowUps(notify: Boolean): Int {
        val due = db.leads().dueFollowUps(System.currentTimeMillis())
        for (l in due) {
            if (notify) runCatching { leadNotifier(l) }
            db.leads().update(l.copy(followUpAt = null, notes = (l.notes + "\nFollow-up reminder bheja ${com.saleone.core.Dates.formatDateTime(System.currentTimeMillis())}").trim()))
        }
        return due.size
    }

    // ---------- Orders ----------
    suspend fun saveOrder(o: OrderEntity): Long {
        val now = System.currentTimeMillis()
        return if (o.id == 0L) {
            val code = o.code.ifBlank { Codes.order(settings.nextSeq("order_seq")) }
            val id = db.orders().insert(o.copy(code = code, createdAt = now, updatedAt = now))
            log("ORDER", "$code created: ${o.title.take(50)} — ${Money.format(o.salePrice * o.qty)}", o.productId)
            id
        } else {
            val old = db.orders().get(o.id)
            db.orders().update(o.copy(updatedAt = now))
            if (old != null && old.status != o.status) log("ORDER", "${o.code} → ${OrderStatus.label(o.status)}", o.productId)
            if (old != null && old.codStatus != o.codStatus && o.codStatus == CodStatus.RECEIVED) log("COD", "${o.code} COD received ${Money.format(o.codReceived ?: OrderMath0.due(o))}", o.productId)
            o.id
        }
    }

    suspend fun getOrder(id: Long) = db.orders().get(id)
    suspend fun deleteOrder(o: OrderEntity) = db.orders().delete(o)
}

private object OrderMath0 { fun due(o: OrderEntity) = o.qty * o.salePrice }
