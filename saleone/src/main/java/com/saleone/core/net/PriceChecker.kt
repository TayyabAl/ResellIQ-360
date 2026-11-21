package com.saleone.core.net

import com.saleone.core.Money
import com.saleone.core.UrlValidator
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class PriceCheck(
    val price: Long? = null,
    val oldPrice: Long? = null,
    val available: Boolean? = null,
    val title: String? = null,
    val error: String? = null
)

/**
 * Reads the current price of a product page. Shopify stores (Japan Electronics, Bismillah Electronics
 * and many others) expose a public product JSON at "<product url>.js" which is fast and reliable.
 * Other sites fall back to reading the page metadata. No bot-protection bypass is attempted.
 */
object PriceChecker {

    fun isShopifyProductUrl(url: String): Boolean = url.contains("/products/")

    fun shopifyJsUrl(url: String): String {
        val base = url.substringBefore('#').substringBefore('?').trimEnd('/')
        return if (base.endsWith(".js")) base else "$base.js"
    }

    fun variantId(url: String): String? = Regex("[?&]variant=(\\d+)").find(url)?.groupValues?.get(1)

    /** Parses Shopify "/products/handle.js" JSON (prices in paisa). */
    fun parseShopifyJs(json: String, variant: String?): PriceCheck {
        val p = JSONObject(json)
        val variants = p.optJSONArray("variants") ?: JSONArray()
        var chosen: JSONObject? = null
        for (i in 0 until variants.length()) {
            val v = variants.optJSONObject(i) ?: continue
            if (variant != null && v.optString("id") == variant) { chosen = v; break }
        }
        if (chosen == null) {
            // Cheapest available variant, else first
            for (i in 0 until variants.length()) {
                val v = variants.optJSONObject(i) ?: continue
                if (!v.optBoolean("available", true)) continue
                if (chosen == null || v.optLong("price") < chosen.optLong("price")) chosen = v
            }
        }
        if (chosen == null) chosen = variants.optJSONObject(0)
        val price = chosen?.let { numToPaisa(it.opt("price")) } ?: numToPaisa(p.opt("price"))
        val compare = chosen?.let { numToPaisa(it.opt("compare_at_price")) } ?: numToPaisa(p.opt("compare_at_price"))
        val available = chosen?.optBoolean("available", p.optBoolean("available", true)) ?: p.optBoolean("available", true)
        return PriceCheck(
            price = price?.takeIf { it > 0 },
            oldPrice = compare?.takeIf { price != null && it > price },
            available = available,
            title = p.optString("title").ifBlank { null }
        )
    }

    /** Shopify .js uses integer paisa; tolerate strings too. */
    private fun numToPaisa(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> v.toLong()
        is String -> if (v.contains('.')) Money.parseToPaisa(v) else v.toLongOrNull()
        else -> null
    }

    fun check(url: String): PriceCheck {
        if (isShopifyProductUrl(url)) {
            when (val r = HttpClient.fetchJson(shopifyJsUrl(url))) {
                is FetchResult.Success -> {
                    val parsed = runCatching { parseShopifyJs(r.html, variantId(url)) }.getOrNull()
                    if (parsed?.price != null) return parsed
                }
                is FetchResult.Failure -> { /* fall back to page */ }
            }
        }
        return when (val r = HttpClient.fetchHtml(url)) {
            is FetchResult.Failure -> PriceCheck(error = r.message)
            is FetchResult.Success -> {
                val e = ProductExtractor.parse(r.html, r.finalUrl)
                val avail = e.availability?.let { !it.contains("OutOfStock", true) && !it.contains("SoldOut", true) }
                if (e.pricePaisa == null) PriceCheck(title = e.title, available = avail, error = "Is page se price nahi mili — browser mein khol kar check karein.")
                else PriceCheck(price = e.pricePaisa, available = avail, title = e.title)
            }
        }
    }
}

data class Deal(
    val title: String,
    val url: String,
    val site: String,
    val price: Long?,
    val oldPrice: Long?,
    val imageUrl: String,
    val soldInfo: String = "",
    val brand: String = "",
    val available: Boolean = true
) {
    val discountPct: Int get() = if (price == null || oldPrice == null || oldPrice <= 0 || price >= oldPrice) 0 else (((oldPrice - price) * 100) / oldPrice).toInt()
}

sealed class DealResult {
    data class Ok(val deals: List<Deal>, val note: String? = null) : DealResult()
    data class Error(val message: String) : DealResult()
}

/** Finds discounted products: Shopify stores via public products.json, Daraz via its search JSON. */
object DealScanner {

    fun scanShopify(homeUrl: String, siteName: String, maxPages: Int = 4, query: String = ""): DealResult {
        val base = homeUrl.substringBefore('?').trimEnd('/').let { u ->
            val host = UrlValidator.host(u)
            if (host.isEmpty()) u else "https://" + (if (u.contains("://www.")) "www." else "") + host
        }
        val deals = mutableListOf<Deal>()
        var lastError: String? = null
        for (page in 1..maxPages) {
            when (val r = HttpClient.fetchJson("$base/products.json?limit=250&page=$page")) {
                is FetchResult.Failure -> { lastError = r.message; break }
                is FetchResult.Success -> {
                    val list = runCatching { parseShopifyProducts(r.html, base, siteName) }.getOrElse { emptyList() }
                    if (list.isEmpty()) break
                    deals += list
                    if (list.size < 250) break
                }
            }
        }
        if (deals.isEmpty()) return DealResult.Error(lastError ?: "Is website se products nahi mile.")
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) deals else deals.filter { d -> q.split(' ').filter { it.isNotBlank() }.all { d.title.lowercase().contains(it) || d.brand.lowercase().contains(it) } }
        return DealResult.Ok(filtered.filter { it.available }.sortedWith(compareByDescending<Deal> { it.discountPct }.thenBy { it.price ?: Long.MAX_VALUE }),
            note = "${deals.size} products check kiye")
    }

    /** products.json gives decimal rupee strings. */
    fun parseShopifyProducts(json: String, base: String, siteName: String): List<Deal> {
        val arr = JSONObject(json).optJSONArray("products") ?: return emptyList()
        val out = mutableListOf<Deal>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val variants = p.optJSONArray("variants") ?: continue
            var best: JSONObject? = null
            for (j in 0 until variants.length()) {
                val v = variants.optJSONObject(j) ?: continue
                val pr = Money.parseToPaisa(v.optString("price")) ?: continue
                if (pr <= 0) continue
                val bp = best?.let { Money.parseToPaisa(it.optString("price")) }
                if (best == null || (bp != null && pr < bp)) best = v
            }
            val v = best ?: continue
            val price = Money.parseToPaisa(v.optString("price"))
            val compareRaw = v.opt("compare_at_price")
            val compare = if (compareRaw == null || compareRaw == JSONObject.NULL) null else Money.parseToPaisa(compareRaw.toString())
            val img = p.optJSONArray("images")?.optJSONObject(0)?.optString("src").orEmpty()
            out += Deal(
                title = p.optString("title"),
                url = "$base/products/" + p.optString("handle"),
                site = siteName,
                price = price,
                oldPrice = compare?.takeIf { price != null && it > price },
                imageUrl = if (img.startsWith("//")) "https:$img" else img,
                brand = p.optString("vendor"),
                available = v.optBoolean("available", true)
            )
        }
        return out
    }

    fun scanDaraz(query: String, page: Int = 1): DealResult {
        if (query.isBlank()) return DealResult.Error("Daraz ke liye koi keyword likhein (jaise: air fryer).")
        val url = "https://www.daraz.pk/catalog/?ajax=true&page=$page&q=" + URLEncoder.encode(query.trim(), "UTF-8")
        return when (val r = HttpClient.fetchJson(url)) {
            is FetchResult.Failure -> DealResult.Error(r.message + " Daraz ko browser mein khol kar dekh sakte hain.")
            is FetchResult.Success -> {
                val list = runCatching { parseDaraz(r.html) }.getOrElse { emptyList() }
                if (list.isEmpty()) DealResult.Error("Daraz se result nahi aaye (shayad security check). Browser mein kholein.")
                else DealResult.Ok(list, note = "Daraz: \"$query\"")
            }
        }
    }

    fun parseDaraz(json: String): List<Deal> {
        val items = JSONObject(json).optJSONObject("mods")?.optJSONArray("listItems") ?: return emptyList()
        val out = mutableListOf<Deal>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val price = Money.parseToPaisa(item.optString("price"))
            val old = Money.parseToPaisa(item.optString("originalPrice"))
            var link = item.optString("itemUrl").ifBlank { item.optString("productUrl") }
            if (link.startsWith("//")) link = "https:$link"
            var img = item.optString("image")
            if (img.startsWith("//")) img = "https:$img"
            out += Deal(
                title = item.optString("name"),
                url = link,
                site = "Daraz",
                price = price,
                oldPrice = old?.takeIf { o -> price != null && o > price },
                imageUrl = img,
                soldInfo = item.optString("itemSoldCntShow"),
                brand = item.optString("brandName")
            )
        }
        return out
    }
}
