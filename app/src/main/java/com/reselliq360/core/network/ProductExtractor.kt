package com.reselliq360.core.network

import com.reselliq360.core.common.Money
import com.reselliq360.core.common.UrlValidator
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

/** Where a field came from — shown to the user on the review screen. */
enum class FieldSource { JSON_LD, OPEN_GRAPH, HTML_META, ADAPTER, NONE }

data class ExtractedProduct(
    val title: String? = null,
    val brand: String? = null,
    val model: String? = null,
    val sku: String? = null,
    val pricePaisa: Long? = null,
    val currency: String? = null,
    val description: String? = null,
    val specs: List<Pair<String, String>> = emptyList(),
    val images: List<String> = emptyList(),
    val variants: List<Pair<String, Long?>> = emptyList(),
    val availability: String? = null,
    val warranty: String? = null,
    val sourceWebsite: String? = null,
    val originalUrl: String = "",
    val sources: Map<String, FieldSource> = emptyMap(),
    val methodsUsed: List<String> = emptyList()
) {
    val hasUsefulData: Boolean get() = !title.isNullOrBlank() || pricePaisa != null || images.isNotEmpty()

    /** Fill blank fields of this from [other] without overwriting existing values. */
    fun mergeMissing(other: ExtractedProduct, src: FieldSource, method: String): ExtractedProduct {
        val s = sources.toMutableMap()
        fun <T> pick(key: String, mine: T?, theirs: T?, isBlank: (T?) -> Boolean): T? {
            return if (isBlank(mine) && !isBlank(theirs)) { s[key] = src; theirs } else mine
        }
        val strBlank: (String?) -> Boolean = { it.isNullOrBlank() }
        val merged = copy(
            title = pick("title", title, other.title, strBlank),
            brand = pick("brand", brand, other.brand, strBlank),
            model = pick("model", model, other.model, strBlank),
            sku = pick("sku", sku, other.sku, strBlank),
            pricePaisa = pick("price", pricePaisa, other.pricePaisa) { it == null || it <= 0L },
            currency = pick("currency", currency, other.currency, strBlank),
            description = pick("description", description, other.description, strBlank),
            availability = pick("availability", availability, other.availability, strBlank),
            warranty = pick("warranty", warranty, other.warranty, strBlank),
            sourceWebsite = pick("site", sourceWebsite, other.sourceWebsite, strBlank),
            specs = if (specs.isEmpty() && other.specs.isNotEmpty()) { s["specs"] = src; other.specs } else specs,
            variants = if (variants.isEmpty() && other.variants.isNotEmpty()) { s["variants"] = src; other.variants } else variants,
            images = (images + other.images).distinct(),
            sources = s
        )
        val used = if (other.hasUsefulData || other.specs.isNotEmpty()) methodsUsed + method else methodsUsed
        return merged.copy(sources = s, methodsUsed = used.distinct())
    }
}

/**
 * Parses product information from already-downloaded HTML. Order of priority:
 * A. JSON-LD Product schema, B. Open Graph, C. standard HTML metadata, D. site adapters.
 * No CAPTCHA/anti-bot/paywall bypassing is attempted anywhere.
 */
object ProductExtractor {

    fun parse(html: String, url: String): ExtractedProduct {
        val doc = Jsoup.parse(html, url)
        var result = ExtractedProduct(originalUrl = url, sourceWebsite = UrlValidator.host(url))
        result = result.mergeMissing(fromJsonLd(doc), FieldSource.JSON_LD, "JSON-LD")
        result = result.mergeMissing(fromOpenGraph(doc), FieldSource.OPEN_GRAPH, "Open Graph")
        result = result.mergeMissing(fromHtml(doc), FieldSource.HTML_META, "HTML metadata")
        for (adapter in SiteAdapters.all) {
            if (adapter.matches(url, doc)) {
                result = result.mergeMissing(adapter.extract(doc, url), FieldSource.ADAPTER, adapter.name)
            }
        }
        if (result.brand.isNullOrBlank()) {
            BrandDetector.detect(result.title)?.let { result = result.copy(brand = it, sources = result.sources + ("brand" to FieldSource.HTML_META)) }
        }
        return result.copy(
            title = result.title?.let { cleanTitle(it, result.sourceWebsite) },
            description = result.description?.let { cleanText(it) }?.take(5000),
            images = result.images.map { absolutize(it, url) }.filter { isLikelyProductImage(it) }.distinct().take(30),
            currency = result.currency ?: if (result.pricePaisa != null) "PKR" else null
        )
    }

    // ---------- A. JSON-LD ----------
    fun fromJsonLd(doc: Document): ExtractedProduct {
        val products = mutableListOf<JSONObject>()
        for (el in doc.select("script[type=application/ld+json]")) {
            val raw = el.data().trim().ifEmpty { el.html().trim() }
            if (raw.isEmpty()) continue
            try {
                val parsed: Any = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)
                collectProducts(parsed, products)
            } catch (e: Exception) {
                // Malformed JSON-LD: ignore, other methods will try
            }
        }
        val p = products.firstOrNull() ?: return ExtractedProduct()
        val offers = p.opt("offers")
        var price: Long? = null
        var currency: String? = null
        var availability: String? = null
        val offerList = mutableListOf<JSONObject>()
        when (offers) {
            is JSONObject -> offerList += offers
            is JSONArray -> for (i in 0 until offers.length()) offers.optJSONObject(i)?.let { offerList += it }
        }
        for (o in offerList) {
            val pr = o.optString("price").ifBlank { o.optString("lowPrice") }.ifBlank {
                o.optJSONObject("priceSpecification")?.optString("price").orEmpty()
            }
            val parsed = Money.parseToPaisa(pr)
            if (parsed != null && parsed > 0 && (price == null || parsed < price)) {
                price = parsed
                currency = o.optString("priceCurrency").ifBlank { null }
            }
            if (availability == null) availability = o.optString("availability").ifBlank { null }?.substringAfterLast('/')
        }
        val specs = mutableListOf<Pair<String, String>>()
        p.optJSONArray("additionalProperty")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val n = o.optString("name"); val v = o.optString("value")
                if (n.isNotBlank() && v.isNotBlank()) specs += n to v
            }
        }
        listOf("color", "material", "weight", "size", "gtin13", "mpn").forEach { k ->
            val v = p.optString(k)
            if (v.isNotBlank() && specs.none { it.first.equals(k, true) }) specs += k.replaceFirstChar { it.uppercase() } to v
        }
        val variants = mutableListOf<Pair<String, Long?>>()
        p.optJSONArray("hasVariant")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val name = v.optString("name").ifBlank { v.optString("sku") }
                val vo = v.optJSONObject("offers")
                val vp = Money.parseToPaisa(vo?.optString("price"))
                if (name.isNotBlank()) variants += name to vp
            }
        }
        val brand = when (val b = p.opt("brand")) {
            is JSONObject -> b.optString("name")
            is JSONArray -> b.optJSONObject(0)?.optString("name") ?: b.optString(0)
            is String -> b
            else -> null
        }?.ifBlank { null }
        return ExtractedProduct(
            title = p.optString("name").ifBlank { null },
            brand = brand,
            model = p.optString("model").let { if (it.startsWith("{")) null else it.ifBlank { null } },
            sku = p.optString("sku").ifBlank { null },
            pricePaisa = price,
            currency = currency,
            description = p.optString("description").ifBlank { null },
            specs = specs,
            images = jsonImages(p.opt("image")),
            variants = variants,
            availability = availability,
            warranty = p.optString("warranty").let { if (it.startsWith("{")) null else it.ifBlank { null } }
        )
    }

    private fun isProductType(t: Any?): Boolean = when (t) {
        is String -> t.equals("Product", true) || t.endsWith("/Product", true) || t.equals("ProductGroup", true)
        is JSONArray -> (0 until t.length()).any { isProductType(t.opt(it)) }
        else -> false
    }

    private fun collectProducts(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (isProductType(node.opt("@type"))) out += node
                node.opt("@graph")?.let { collectProducts(it, out) }
                node.optJSONObject("mainEntity")?.let { collectProducts(it, out) }
                node.optJSONObject("itemOffered")?.let { collectProducts(it, out) }
            }
            is JSONArray -> for (i in 0 until node.length()) collectProducts(node.opt(i), out)
        }
    }

    private fun jsonImages(img: Any?): List<String> = when (img) {
        is String -> listOf(img)
        is JSONArray -> (0 until img.length()).flatMap { jsonImages(img.opt(it)) }
        is JSONObject -> listOfNotNull(img.optString("url").ifBlank { img.optString("contentUrl") }.ifBlank { null })
        else -> emptyList()
    }

    // ---------- B. Open Graph ----------
    fun fromOpenGraph(doc: Document): ExtractedProduct {
        fun meta(vararg names: String): String? {
            for (n in names) {
                val v = doc.select("meta[property=$n], meta[name=$n]").firstOrNull()?.attr("content")
                if (!v.isNullOrBlank()) return v
            }
            return null
        }
        val images = doc.select("meta[property=og:image], meta[property=og:image:url], meta[property=og:image:secure_url], meta[name=twitter:image]")
            .map { it.attr("content") }.filter { it.isNotBlank() }
        return ExtractedProduct(
            title = meta("og:title", "twitter:title"),
            brand = meta("product:brand", "og:brand"),
            pricePaisa = Money.parseToPaisa(meta("product:price:amount", "og:price:amount", "product:sale_price:amount")),
            currency = meta("product:price:currency", "og:price:currency"),
            description = meta("og:description", "twitter:description"),
            images = images,
            availability = meta("product:availability", "og:availability"),
            sourceWebsite = meta("og:site_name")
        )
    }

    // ---------- C. Standard HTML metadata ----------
    fun fromHtml(doc: Document): ExtractedProduct {
        val title = doc.select("h1").firstOrNull()?.text()?.ifBlank { null } ?: doc.title().ifBlank { null }
        val description = doc.select("meta[name=description]").attr("content").ifBlank { null }
        val priceText = doc.select("[itemprop=price]").firstOrNull()?.let { it.attr("content").ifBlank { it.text() } }
            ?: doc.select(".price, .product-price, [class*=price] .amount, .woocommerce-Price-amount, [data-price]").firstOrNull()?.let { it.attr("data-price").ifBlank { it.text() } }
        val brand = doc.select("[itemprop=brand]").firstOrNull()?.let { it.attr("content").ifBlank { it.text() } }?.ifBlank { null }
        val sku = doc.select("[itemprop=sku]").firstOrNull()?.let { it.attr("content").ifBlank { it.text() } }?.ifBlank { null }
        val specs = mutableListOf<Pair<String, String>>()
        for (row in doc.select("table tr")) {
            val cells = row.select("th, td")
            if (cells.size == 2) {
                val k = cells[0].text().trim(); val v = cells[1].text().trim()
                if (k.isNotEmpty() && v.isNotEmpty() && k.length < 60 && v.length < 300) specs += k to v
            }
            if (specs.size >= 40) break
        }
        if (specs.isEmpty()) {
            for (dl in doc.select("dl")) {
                val dts = dl.select("dt"); val dds = dl.select("dd")
                for (i in 0 until minOf(dts.size, dds.size)) {
                    val k = dts[i].text().trim(); val v = dds[i].text().trim()
                    if (k.isNotEmpty() && v.isNotEmpty() && k.length < 60) specs += k to v
                }
            }
        }
        val warranty = specs.firstOrNull { it.first.contains("warranty", true) }?.second
        val imgs = doc.select("[itemprop=image]").map { it.attr("abs:src").ifBlank { it.attr("abs:content") } } +
            doc.select("img").mapNotNull { img ->
                val src = img.attr("abs:data-src").ifBlank { img.attr("abs:data-zoom-image") }.ifBlank { img.attr("abs:src") }
                val w = img.attr("width").toIntOrNull() ?: 0
                if (src.isBlank() || (w in 1..149)) null else src
            }.take(40)
        return ExtractedProduct(
            title = title,
            brand = brand,
            sku = sku,
            pricePaisa = Money.parseToPaisa(priceText)?.takeIf { it > 0 },
            description = description,
            specs = specs,
            images = imgs.filter { it.isNotBlank() },
            warranty = warranty
        )
    }

    // ---------- helpers ----------
    fun cleanTitle(t: String, site: String?): String {
        var s = cleanText(t)
        // Strip " | Site name" / " - Buy online" suffixes
        val seps = listOf(" | ", " – ", " — ", " - ")
        for (sep in seps) {
            val idx = s.lastIndexOf(sep)
            if (idx > 10) {
                val tail = s.substring(idx + sep.length).lowercase(Locale.ROOT)
                val siteBase = site.orEmpty().lowercase(Locale.ROOT).substringBefore('.')
                if ((siteBase.isNotEmpty() && tail.contains(siteBase)) || tail.contains("buy") || tail.contains("online") || tail.contains("price in pakistan") || tail.contains("shop")) {
                    s = s.substring(0, idx).trim()
                }
            }
        }
        return s.take(200)
    }

    fun cleanText(t: String): String = Jsoup.parse(t).text().replace(Regex("\\s+"), " ").trim()

    private fun absolutize(src: String, base: String): String = try {
        val s = if (src.startsWith("//")) "https:$src" else src
        java.net.URI(base).resolve(s.replace(" ", "%20")).toString()
    } catch (e: Exception) { src }

    fun isLikelyProductImage(url: String): Boolean {
        val u = url.lowercase(Locale.ROOT)
        if (!u.startsWith("http")) return false
        if (u.startsWith("data:")) return false
        val bad = listOf("logo", "icon", "sprite", "favicon", "avatar", "placeholder", "loader", "spinner", "badge", "payment", "flag", ".svg", ".gif", "pixel", "facebook.com/tr", "banner")
        return bad.none { u.contains(it) }
    }
}

object BrandDetector {
    val knownBrands = listOf(
        "Samsung", "Xiaomi", "Redmi", "Apple", "Audionic", "Anker", "Realme", "Oppo", "Vivo", "Infinix", "Tecno",
        "Huawei", "Honor", "OnePlus", "Nokia", "Motorola", "Lenovo", "HP", "Dell", "Asus", "Acer", "Sony", "JBL",
        "Haier", "Dawlance", "PEL", "Orient", "Gree", "Kenwood", "Philips", "Panasonic", "Ronin", "Faster", "Baseus",
        "Ugreen", "Remax", "Joyroom", "Soundpeats", "QCY", "Lenovo", "Logitech", "TP-Link", "Tenda", "Mi", "Amazfit",
        "Zero", "Dany", "Space", "Boat", "Kingston", "SanDisk", "Westpoint", "Anex", "Black+Decker", "Braun", "Remington"
    )

    fun detect(title: String?, extra: List<String> = emptyList()): String? {
        if (title.isNullOrBlank()) return null
        val words = title.split(Regex("[^A-Za-z0-9+\\-]+")).filter { it.isNotBlank() }
        val candidates = (extra + knownBrands).distinctBy { it.lowercase(Locale.ROOT) }
        // Prefer a brand at the start of the title
        for (w in words.take(3)) {
            candidates.firstOrNull { it.equals(w, true) }?.let { return if (it.equals("Redmi", true) || it.equals("Mi", true)) "Xiaomi" else it }
        }
        for (c in candidates.sortedByDescending { it.length }) {
            if (c.length >= 3 && Regex("(?i)\\b" + Regex.escape(c) + "\\b").containsMatchIn(title)) {
                return if (c.equals("Redmi", true)) "Xiaomi" else c
            }
        }
        return null
    }
}
