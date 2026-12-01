package com.saleone.core.net

import com.saleone.core.Money
import com.saleone.data.Platform
import org.json.JSONArray
import org.json.JSONObject

/** One product as read from a competitor's public catalogue. Money in paisa. */
data class CatalogItem(
    val key: String,
    val title: String,
    val brand: String,
    val category: String,
    val url: String,
    val imageUrl: String,
    val price: Long?,
    val oldPrice: Long?,
    val available: Boolean,
    val sku: String = ""
)

sealed class CatalogResult {
    data class Ok(val platform: String, val items: List<CatalogItem>, val partial: Boolean = false) : CatalogResult()
    data class Error(val message: String) : CatalogResult()
}

/**
 * Reads a whole store catalogue from the public product feeds that shop platforms publish:
 *  - Shopify: /products.json (Japan Electronics, Bismillah Electronics and many Pakistani stores)
 *  - WooCommerce: /wp-json/wc/store/v1/products
 * Only public data is read; no login, captcha or bot protection is bypassed.
 */
object CatalogReader {

    fun baseOf(homeUrl: String): String {
        val t = homeUrl.trim()
        val u = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
        val host = runCatching { java.net.URI(u).host }.getOrNull().orEmpty().lowercase()
        if (host.isEmpty()) return u.trimEnd('/')
        return "https://$host"
    }

    /** [progress] is called with (page, itemsSoFar). */
    fun read(homeUrl: String, platform: String, maxPages: Int = 40, progress: (Int, Int) -> Unit = { _, _ -> },
             fetch: (String) -> FetchResult = { HttpClient.fetchJson(it) }): CatalogResult {
        val base = baseOf(homeUrl)
        return when (platform) {
            Platform.SHOPIFY -> readShopify(base, maxPages, progress, fetch)
            Platform.WOO -> readWoo(base, maxPages, progress, fetch)
            Platform.DARAZ -> CatalogResult.Error("Daraz ka poora catalogue nahi parha jata — Discover se keyword search karein.")
            else -> {
                val s = readShopify(base, maxPages, progress, fetch)
                if (s is CatalogResult.Ok && s.items.isNotEmpty()) return s
                val w = readWoo(base, maxPages, progress, fetch)
                if (w is CatalogResult.Ok && w.items.isNotEmpty()) return w
                CatalogResult.Error(
                    "Is website ka public catalogue nahi mila (na Shopify, na WooCommerce). " +
                        "Ad Spy aur in-app browser se products track karein." +
                        ((s as? CatalogResult.Error)?.message?.let { "\n($it)" } ?: "")
                )
            }
        }
    }

    fun readShopify(base: String, maxPages: Int, progress: (Int, Int) -> Unit, fetch: (String) -> FetchResult = { HttpClient.fetchJson(it) }): CatalogResult {
        val all = LinkedHashMap<String, CatalogItem>()
        var partial = false
        for (page in 1..maxPages) {
            when (val r = fetch("$base/products.json?limit=250&page=$page")) {
                is FetchResult.Failure -> {
                    if (page == 1) return CatalogResult.Error(r.message)
                    partial = true; break
                }
                is FetchResult.Success -> {
                    val list = runCatching { parseShopify(r.html, base) }.getOrNull()
                    if (list == null) { if (page == 1) return CatalogResult.Error("Shopify catalogue parhne mein masla."); partial = true; break }
                    if (list.isEmpty()) break
                    list.forEach { all[it.key] = it }
                    progress(page, all.size)
                    if (list.size < 250) break
                }
            }
            if (page == maxPages) partial = true
        }
        return CatalogResult.Ok(Platform.SHOPIFY, all.values.toList(), partial)
    }

    fun parseShopify(json: String, base: String): List<CatalogItem> {
        val products = JSONObject(json).optJSONArray("products") ?: return emptyList()
        val out = ArrayList<CatalogItem>(products.length())
        for (i in 0 until products.length()) {
            val p = products.optJSONObject(i) ?: continue
            val handle = p.optString("handle")
            if (handle.isBlank()) continue
            val variants = p.optJSONArray("variants") ?: JSONArray()
            var best: JSONObject? = null
            var anyAvailable = false
            for (j in 0 until variants.length()) {
                val v = variants.optJSONObject(j) ?: continue
                val avail = v.optBoolean("available", true)
                if (avail) anyAvailable = true
                val pr = Money.parseToPaisa(v.optString("price")) ?: continue
                if (pr <= 0) continue
                val bp = best?.let { Money.parseToPaisa(it.optString("price")) }
                val bestAvail = best?.optBoolean("available", true) ?: false
                if (best == null || (avail && !bestAvail) || (avail == bestAvail && bp != null && pr < bp)) best = v
            }
            val price = best?.let { Money.parseToPaisa(it.optString("price")) }?.takeIf { it > 0 }
            val cmpRaw = best?.opt("compare_at_price")
            val compare = if (cmpRaw == null || cmpRaw == JSONObject.NULL) null else Money.parseToPaisa(cmpRaw.toString())
            var img = p.optJSONArray("images")?.optJSONObject(0)?.optString("src").orEmpty()
            if (img.startsWith("//")) img = "https:$img"
            out += CatalogItem(
                key = handle,
                title = p.optString("title").trim(),
                brand = p.optString("vendor").trim(),
                category = p.optString("product_type").trim(),
                url = "$base/products/$handle",
                imageUrl = img,
                price = price,
                oldPrice = compare?.takeIf { price != null && it > price },
                available = if (variants.length() == 0) true else anyAvailable,
                sku = best?.optString("sku").orEmpty().ifBlank { variants.optJSONObject(0)?.optString("sku").orEmpty() }.trim()
            )
        }
        return out
    }

    fun readWoo(base: String, maxPages: Int, progress: (Int, Int) -> Unit, fetch: (String) -> FetchResult = { HttpClient.fetchJson(it) }): CatalogResult {
        val all = LinkedHashMap<String, CatalogItem>()
        var partial = false
        var endpoint = "$base/wp-json/wc/store/v1/products"
        for (page in 1..maxPages) {
            var r = fetch("$endpoint?per_page=100&page=$page")
            if (page == 1 && r is FetchResult.Failure) {
                endpoint = "$base/wp-json/wc/store/products"
                r = fetch("$endpoint?per_page=100&page=$page")
            }
            when (r) {
                is FetchResult.Failure -> { if (page == 1) return CatalogResult.Error(r.message); partial = true; break }
                is FetchResult.Success -> {
                    val list = runCatching { parseWoo(r.html) }.getOrNull()
                    if (list == null) { if (page == 1) return CatalogResult.Error("WooCommerce catalogue parhne mein masla."); partial = true; break }
                    if (list.isEmpty()) break
                    list.forEach { all[it.key] = it }
                    progress(page, all.size)
                    if (list.size < 100) break
                }
            }
            if (page == maxPages) partial = true
        }
        return CatalogResult.Ok(Platform.WOO, all.values.toList(), partial)
    }

    /** WooCommerce Store API: prices are strings in minor units with "currency_minor_unit". */
    fun parseWoo(json: String): List<CatalogItem> {
        val arr = JSONArray(json)
        val out = ArrayList<CatalogItem>(arr.length())
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            if (id.isBlank()) continue
            val prices = p.optJSONObject("prices")
            val minor = prices?.optInt("currency_minor_unit", 2) ?: 2
            fun conv(s: String?): Long? {
                val v = s?.trim()?.toLongOrNull() ?: return null
                if (v <= 0) return null
                // to paisa (2 decimals)
                return when {
                    minor == 2 -> v
                    minor < 2 -> v * pow10(2 - minor)
                    else -> v / pow10(minor - 2)
                }
            }
            val price = conv(prices?.optString("price"))
            val regular = conv(prices?.optString("regular_price"))
            var img = p.optJSONArray("images")?.optJSONObject(0)?.optString("src").orEmpty()
            if (img.startsWith("//")) img = "https:$img"
            val brand = p.optJSONArray("brands")?.optJSONObject(0)?.optString("name").orEmpty()
            val cat = p.optJSONArray("categories")?.optJSONObject(0)?.optString("name").orEmpty()
            out += CatalogItem(
                key = id,
                title = htmlDecode(p.optString("name")).trim(),
                brand = htmlDecode(brand),
                category = htmlDecode(cat),
                url = p.optString("permalink"),
                imageUrl = img,
                price = price,
                oldPrice = regular?.takeIf { price != null && it > price },
                available = p.optBoolean("is_in_stock", true),
                sku = p.optString("sku").trim()
            )
        }
        return out
    }

    private fun pow10(n: Int): Long { var r = 1L; repeat(n) { r *= 10 }; return r }

    private fun htmlDecode(s: String): String =
        s.replace("&amp;", "&").replace("&#8211;", "–").replace("&#8220;", "\"").replace("&#8221;", "\"")
            .replace("&#8243;", "\"").replace("&quot;", "\"").replace("&#039;", "'").replace("&#8217;", "'")
}
