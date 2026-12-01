package com.saleone.domain

import com.saleone.data.AdEntity
import com.saleone.data.IntelItem
import com.saleone.data.IntelPrice
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/** One product as seen across every tracked store — the unit of the Product Library. */
data class LibraryGroup(
    val key: String,
    val title: String,
    val brand: String,
    val category: String,
    val image: String,
    val sku: String,
    val model: String,
    /** Every store selling it; in-stock cheapest first. */
    val offers: List<IntelItem>,
    val adCount: Int,
    val maxAdDays: Int,
    /** Real signals only (ads seen, stores selling, discount). */
    val why: List<String>
) {
    private val live get() = offers.filter { it.available && it.price != null }
    val low: IntelItem? get() = live.minByOrNull { it.price!! }
    val high: IntelItem? get() = live.maxByOrNull { it.price!! }
    val inStock: Int get() = live.size
    val stores: Int get() = offers.map { it.siteId }.distinct().size
    val maxDiscount: Int get() = offers.maxOfOrNull { it.discountPct } ?: 0
    /** Cheapest offer moved since its previous price: negative = cheaper (basis points). */
    val changeBp: Long get() {
        val l = low ?: return 0
        val prev = l.prevPrice ?: return 0
        return if (prev <= 0) 0 else (l.price!! - prev) * 10_000 / prev
    }
    val keyword: String get() = Library.keywordOf(title, brand)
    /** Ordering weight from real signals only. */
    val signal: Int get() = adCount * 10 + minOf(maxAdDays, 30) + (stores - 1) * 8 + maxDiscount / 3
}

data class PricePoint(val at: Long, val price: Long)
data class PriceTrend(val points: List<PricePoint>, val high: PricePoint?, val low: PricePoint?, val now: Long?, val change30Bp: Long?)

data class SeoReport(
    val keyword: String,
    val suggestions: List<String>,
    /** typed text → position (1-based) in Google suggestions, 0 = not shown. */
    val visibility: List<Pair<String, Int>>,
    val related: List<String>,
    val titleIdea: String,
    val links: List<Pair<String, String>>
)

object Library {
    fun build(items: List<IntelItem>, ads: List<AdEntity>, siteName: (Long) -> String = { "" }): List<LibraryGroup> {
        val groups = LinkedHashMap<String, MutableList<IntelItem>>()
        items.forEach { r ->
            val code = ModelCodes.strong(r.modelKey.split(' ').filter { it.isNotBlank() }).firstOrNull()
            groups.getOrPut(code ?: "id${r.id}") { ArrayList() } += r
        }
        return groups.map { (k, list) -> group(k, list, ads) }
            .sortedWith(compareByDescending<LibraryGroup> { it.signal }.thenByDescending { it.stores })
    }

    fun group(key: String, list: List<IntelItem>, ads: List<AdEntity>): LibraryGroup {
        val offers = list.sortedWith(compareBy<IntelItem> { if (it.available && it.price != null) 0 else 1 }.thenBy { it.price ?: Long.MAX_VALUE })
        val main = offers.first()
        val codes = if (key.startsWith("id")) emptyList() else listOf(key)
        val myAds = ads.filter { a -> codes.any { a.modelKey.contains(it) } || list.any { it.id == a.matchedItemId } }
        val maxDays = myAds.maxOfOrNull { it.daysRunning } ?: 0
        val stores = list.map { it.siteId }.distinct().size
        val why = buildList {
            if (myAds.isNotEmpty()) add("${myAds.size} FB ad(s), up to $maxDays days")
            if (stores >= 2) add("$stores stores selling")
            val d = offers.maxOfOrNull { it.discountPct } ?: 0
            if (d > 0) add("$d% off somewhere")
        }
        return LibraryGroup(
            key = key, title = main.title, brand = list.firstOrNull { it.brand.isNotBlank() }?.brand.orEmpty(),
            category = list.firstOrNull { it.category.isNotBlank() }?.category.orEmpty(),
            image = list.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty(),
            sku = list.firstOrNull { it.sku.isNotBlank() }?.sku.orEmpty(),
            model = if (key.startsWith("id")) ModelCodes.extract(main.title).firstOrNull().orEmpty() else key,
            offers = offers, adCount = myAds.size, maxAdDays = maxDays, why = why
        )
    }

    /** Daily lowest price across all stores + all-time high/low with their dates. */
    fun trend(prices: List<IntelPrice>, now: Long = System.currentTimeMillis()): PriceTrend {
        if (prices.isEmpty()) return PriceTrend(emptyList(), null, null, null, null)
        val cal = Calendar.getInstance()
        val byDay = prices.groupBy { p ->
            cal.timeInMillis = p.at; cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0); cal.timeInMillis
        }
        val pts = byDay.map { (day, list) -> PricePoint(day, list.minOf { it.price }) }.sortedBy { it.at }
        val last = pts.last().price
        val monthAgo = now - 30L * 86_400_000
        val base = pts.lastOrNull { it.at <= monthAgo } ?: pts.first()
        val ch = if (base.price > 0 && pts.size > 1) (last - base.price) * 10_000 / base.price else null
        return PriceTrend(pts, pts.maxByOrNull { it.price }, pts.minByOrNull { it.price }, last, ch)
    }

    private val stopWords = setOf("with", "and", "the", "for", "new", "original", "best", "price", "in", "pakistan", "official", "warranty", "inch", "ltr", "liter")

    fun keywordOf(title: String, brand: String): String {
        val codes = ModelCodes.extract(title).toSet()
        val words = title.replace(Regex("[()\\[\\],|/+\"-]"), " ").split(Regex("\\s+"))
            .filter { w ->
                val u = w.uppercase(Locale.ROOT).replace(".", "")
                w.length > 1 && u !in codes && w.any { it.isLetter() } && w.lowercase(Locale.ROOT) !in stopWords &&
                    !(codes.any { it.contains(u) } && (u.length <= 4 || u.any { it.isDigit() }))
            }
            .map { it.lowercase(Locale.ROOT) }
        val b = brand.lowercase(Locale.ROOT)
        val product = words.filter { it != b }.take(2)
        return (listOfNotNull(b.ifBlank { null }) + product).joinToString(" ").ifBlank { title.lowercase(Locale.ROOT).take(30) }
    }

    /** Blocking (network). Where does this keyword show up while people type in Google? */
    fun seo(keyword: String, brand: String): SeoReport {
        val kw = keyword.trim().lowercase(Locale.ROOT)
        val prefixes = buildList {
            val firstWord = kw.substringBefore(' ')
            if (firstWord.length >= 3) add(firstWord.take(3))
            add(firstWord)
            if (kw.contains(' ')) { val second = kw.substringAfter(' '); add(firstWord + " " + second.take(2)); add(kw) }
        }.distinct()
        val visibility = prefixes.map { p ->
            val sug = com.saleone.core.net.GoogleSuggest.fetch(p)
            val pos = sug.indexOfFirst { it.lowercase(Locale.ROOT).contains(kw) }
            p to (pos + 1)
        }
        val main = com.saleone.core.net.GoogleSuggest.fetch(kw)
        val related = (com.saleone.core.net.GoogleSuggest.fetch("$kw price") + com.saleone.core.net.GoogleSuggest.fetch("best $kw") + main)
            .map { it.trim() }.distinct().filter { it != kw }.take(15)
        val title = listOfNotNull(brand.takeIf { it.isNotBlank() && !kw.contains(it.lowercase(Locale.ROOT)) },
            kw.split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }, "– Best Price in Pakistan | COD").joinToString(" ")
        val q = URLEncoder.encode(kw, "UTF-8")
        val links = listOf(
            "Google" to "https://www.google.com/search?q=$q+price+in+pakistan",
            "Google Shopping" to "https://www.google.com/search?tbm=shop&q=$q",
            "Daraz" to "https://www.daraz.pk/catalog/?q=$q",
            "OLX" to "https://www.olx.com.pk/items/q-" + kw.replace(' ', '-'),
            "FB Marketplace" to "https://www.facebook.com/marketplace/search/?query=$q",
            "Etsy" to "https://www.etsy.com/search?q=$q",
            "Amazon" to "https://www.amazon.com/s?k=$q"
        )
        return SeoReport(kw, main, visibility, related, title, links)
    }
}
