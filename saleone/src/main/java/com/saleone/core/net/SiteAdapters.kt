package com.saleone.core.net

import com.saleone.core.Money
import org.json.JSONObject
import org.jsoup.nodes.Document

/** Website-specific extraction adapters (method D). They only read data already present in the page. */
interface SiteAdapter {
    val name: String
    fun matches(url: String, doc: Document): Boolean
    fun extract(doc: Document, url: String): ExtractedProduct
}

object SiteAdapters {
    val all: List<SiteAdapter> = listOf(ShopifyAdapter, WooCommerceAdapter, DarazAdapter)
}

/** Shopify stores embed product JSON in the page (used by many Pakistani stores). */
object ShopifyAdapter : SiteAdapter {
    override val name = "Shopify adapter"
    override fun matches(url: String, doc: Document): Boolean =
        url.contains("/products/") && (doc.html().contains("cdn.shopify.com") || doc.select("script[type=application/json][data-product-json]").isNotEmpty())

    override fun extract(doc: Document, url: String): ExtractedProduct {
        val script = doc.select("script[type=application/json][data-product-json], script#ProductJson-product-template, script[type=application/json][id^=ProductJson]").firstOrNull()
            ?: return ExtractedProduct()
        return try {
            parseShopifyJson(JSONObject(script.data()))
        } catch (e: Exception) { ExtractedProduct() }
    }

    /** Shopify product JSON (.js format: prices in cents/paisa). */
    fun parseShopifyJson(p: JSONObject): ExtractedProduct {
        val variants = mutableListOf<Pair<String, Long?>>()
        p.optJSONArray("variants")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val title = v.optString("title")
                val price = v.opt("price")
                val paisa = when (price) {
                    is Number -> price.toLong()
                    is String -> if (price.contains('.')) Money.parseToPaisa(price) else price.toLongOrNull()
                    else -> null
                }
                if (title.isNotBlank() && !title.equals("Default Title", true)) variants += title to paisa
            }
        }
        val images = mutableListOf<String>()
        p.optJSONArray("images")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) images += if (s.startsWith("//")) "https:$s" else s
            }
        }
        val firstVariantPrice = p.optJSONArray("variants")?.optJSONObject(0)?.opt("price")
        val price = when (val pr = p.opt("price") ?: firstVariantPrice) {
            is Number -> pr.toLong()
            is String -> if (pr.contains('.')) Money.parseToPaisa(pr) else pr.toLongOrNull()
            else -> null
        }
        return ExtractedProduct(
            title = p.optString("title").ifBlank { null },
            brand = p.optString("vendor").ifBlank { null },
            pricePaisa = price,
            description = p.optString("description").ifBlank { p.optString("body_html") }.ifBlank { null },
            images = images,
            variants = variants,
            availability = if (p.has("available")) (if (p.optBoolean("available")) "InStock" else "OutOfStock") else null
        )
    }
}

object WooCommerceAdapter : SiteAdapter {
    override val name = "WooCommerce adapter"
    override fun matches(url: String, doc: Document): Boolean = doc.select("body.woocommerce, body.single-product, .woocommerce-product-gallery").isNotEmpty()

    override fun extract(doc: Document, url: String): ExtractedProduct {
        val title = doc.select("h1.product_title").firstOrNull()?.text()
        val price = doc.select("p.price ins .woocommerce-Price-amount, p.price .woocommerce-Price-amount, .summary .price .amount").firstOrNull()?.text()
        val images = doc.select(".woocommerce-product-gallery__image a, .woocommerce-product-gallery__image img").mapNotNull {
            it.attr("abs:href").ifBlank { it.attr("abs:data-large_image") }.ifBlank { it.attr("abs:src") }.ifBlank { null }
        }
        val specs = doc.select("table.woocommerce-product-attributes tr").mapNotNull { tr ->
            val k = tr.select("th").text(); val v = tr.select("td").text()
            if (k.isBlank() || v.isBlank()) null else k to v
        }
        val desc = doc.select("#tab-description, .woocommerce-product-details__short-description").firstOrNull()?.text()
        return ExtractedProduct(title = title, pricePaisa = Money.parseToPaisa(price), images = images, specs = specs, description = desc)
    }
}

/**
 * Daraz pages are mostly rendered by JavaScript. We only read the server-rendered metadata that is
 * present; if nothing is present the user gets the manual entry fallback. No anti-bot bypass.
 */
object DarazAdapter : SiteAdapter {
    override val name = "Daraz adapter"
    override fun matches(url: String, doc: Document): Boolean = url.contains("daraz.pk") || url.contains("daraz.com")

    override fun extract(doc: Document, url: String): ExtractedProduct {
        val title = doc.select(".pdp-mod-product-badge-title, h1.pdp-mod-product-badge-title").firstOrNull()?.text()
        val price = doc.select(".pdp-price_type_normal, .pdp-price").firstOrNull()?.text()
        val brand = doc.select(".pdp-product-brand__brand-link").firstOrNull()?.text()
        val specs = doc.select(".pdp-mod-specification .key-li").mapNotNull { li ->
            val k = li.select(".key-title").text(); val v = li.select(".key-value").text()
            if (k.isBlank() || v.isBlank()) null else k to v
        }
        val images = doc.select(".pdp-mod-common-image.gallery-preview-panel__image, .item-gallery__thumbnail-image").mapNotNull {
            it.attr("abs:src").ifBlank { null }?.replace(Regex("_\\d+x\\d+q\\d+\\.jpg.*$"), "")
        }
        var paisa = Money.parseToPaisa(price)
        if (paisa == null || paisa <= 0) {
            // Server-rendered page data sometimes carries "salePrice":{"text":"Rs. 1,299","value":1299}
            val m = Regex("\"salePrice\"\\s*:\\s*\\{[^}]*?\"value\"\\s*:\\s*\"?([0-9.]+)").find(doc.html())
            paisa = m?.groupValues?.get(1)?.let { Money.parseToPaisa(it) }
        }
        return ExtractedProduct(title = title, brand = brand, pricePaisa = paisa, specs = specs, images = images)
    }
}
