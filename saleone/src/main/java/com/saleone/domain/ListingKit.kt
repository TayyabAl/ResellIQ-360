package com.saleone.domain

import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.ProductEntity
import java.util.Locale
import kotlin.math.ln

object FbOptions {
    /** Facebook Marketplace categories, grouped exactly like the FB app. */
    val groups: List<Pair<String, List<String>>> = listOf(
        "Electronics" to listOf("Electronics & computers", "Mobile phones"),
        "Home & Garden" to listOf("Furniture", "Household", "Appliances", "Tools", "Garden"),
        "Family" to listOf("Baby & kids", "Health & beauty", "Toys & Games", "Pet Supplies"),
        "Clothing & Accessories" to listOf("Women's clothing & shoes", "Men's clothing & shoes", "Jewelry & Accessories", "Bags & Luggage"),
        "Hobbies" to listOf("Sports & Outdoors", "Antiques & Collectibles", "Musical Instruments", "Arts & Crafts", "Auto parts", "Bicycles"),
        "Entertainment" to listOf("Video Games", "Books, Movies & Music"),
        "Classifieds" to listOf("Garage Sale", "Miscellaneous"),
        "Vehicles" to listOf("Vehicles"),
        "Housing" to listOf("Home sales", "Rentals")
    )
    val categories: List<String> = groups.flatMap { it.second }
    val conditions = listOf("New", "Used - Like New", "Used - Good", "Used - Fair")
    val availability = listOf("List as In Stock", "List as Single Item")
    val couriers = listOf("Leopards", "TCS", "PostEx", "Trax", "M&P", "BlueEx", "Call Courier", "Rider", "Khud delivery", "Other")
    val channels = listOf("FB Marketplace", "WhatsApp", "Instagram", "Phone call", "Walk-in", "Other")

    private val rules: List<Pair<String, List<String>>> = listOf(
        "Mobile phones" to listOf("mobile", "smartphone", "iphone", "galaxy", "redmi", "infinix", "tecno", "oppo", "vivo", "realme", "pixel"),
        "Appliances" to listOf("oven", "toaster", "microwave", "fridge", "refrigerator", "freezer", "washing", "washer", "air conditioner", " ac ", "inverter ac",
            "geyser", "water heater", "dispenser", "iron", "vacuum", "blender", "juicer", "kettle", "fryer", "cooker", "chopper", "grinder", "mixer",
            "fan", "cooler", "dryer", "steamer", "dishwasher", "hob", "hood", "sandwich", "coffee", "purifier", "heater"),
        "Health & beauty" to listOf("trimmer", "shaver", "hair", "straightener", "epilator", "curler", "weight scale", "massager", "beard"),
        "Electronics & computers" to listOf("led", " tv", "television", "laptop", "speaker", "headphone", "earbuds", "airpods", "smart watch", "camera",
            "monitor", "router", "power bank", "charger", "tablet", "printer", "soundbar", "keyboard", "mouse"),
        "Furniture" to listOf("sofa", "table", "chair", "bed", "wardrobe", "cupboard", "rack"),
        "Toys & Games" to listOf("toy", "lego", "doll"),
        "Video Games" to listOf("playstation", "ps5", "ps4", "xbox", "nintendo", "controller")
    )

    /** Best-guess FB category from the product title / specs. */
    fun suggestCategory(title: String, specs: String = ""): String {
        val t = " " + (title + " " + specs).lowercase() + " "
        return rules.firstOrNull { (_, keys) -> keys.any { t.contains(it) } }?.first ?: "Household"
    }

    /** Normalises older condition labels to FB's exact wording. */
    fun normalizeCondition(c: String): String = conditions.firstOrNull { it.replace("-", "").replace(" ", "").equals(c.replace("–", "").replace("-", "").replace(" ", ""), true) } ?: "New"
}

data class ListingKit(
    val title: String,
    val price: String,
    val category: String,
    val condition: String,
    val brand: String,
    val size: String,
    val description: String,
    val location: String,
    val tags: String
) {
    fun allText(): String = buildString {
        appendLine("What are you selling? $title"); appendLine("Price (Rs): $price"); appendLine("Category: $category")
        appendLine("Condition: $condition")
        if (brand.isNotBlank()) appendLine("Brand: $brand")
        if (size.isNotBlank()) appendLine("Size: $size")
        appendLine("Location: $location")
        appendLine(); append(description)
    }
}

/** Builds FB Marketplace copy. Never invents warranty, stock or authenticity claims. */
object ListingKitBuilder {
    const val TITLE_MAX = 99

    fun title(p: ProductEntity): String {
        var t = p.title.trim()
        if (p.brand.isNotBlank() && !t.lowercase(Locale.ROOT).contains(p.brand.lowercase(Locale.ROOT))) t = "${p.brand} $t"
        if (p.condition == "New" && !t.contains("new", true)) {
            val withNew = "$t – Brand New"
            if (withNew.length <= TITLE_MAX) t = withNew
        }
        return t.take(TITLE_MAX).trim()
    }

    fun tags(p: ProductEntity, s: AppSettings): String {
        val words = mutableListOf<String>()
        if (p.brand.isNotBlank()) words += p.brand
        if (p.model.isNotBlank()) words += p.model
        words += p.title.split(Regex("[^A-Za-z0-9]+")).filter { it.length > 3 }.take(4)
        if (s.city.isNotBlank()) words += s.city
        words += "COD"
        return words.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }.take(10).joinToString(", ")
    }

    /** Three content styles from the spec. */
    enum class Style(val label: String) { PROFESSIONAL("Professional"), SALES("Sales-focused"), SHORT("Short & attractive") }

    fun description(p: ProductEntity, s: AppSettings, language: String, style: Style): String {
        if (style == Style.PROFESSIONAL) return description(p, s, language)
        val price = p.myPrice?.let { Money.format(it) } ?: "Message"
        val specs = p.specList.filterNot { it.first.contains("warranty", true) }
        val ur = language == "UR"
        return buildString {
            if (style == Style.SHORT) {
                appendLine(title(p))
                appendLine("$price  |  ${p.condition}")
                specs.take(3).forEach { appendLine("• ${it.second}") }
                appendLine(if (ur) "Cash on Delivery • ${s.city}" else "Cash on Delivery • ${s.city}")
                append(if (ur) "Order ke liye message karein" else "Message to order")
            } else {
                appendLine(if (ur) "SALE PRICE — ${title(p)}" else "SALE PRICE — ${title(p)}")
                appendLine(if (ur) "Sirf $price mein" else "Only $price")
                appendLine()
                if (specs.isNotEmpty()) { appendLine(if (ur) "Kyun lein:" else "Why you'll love it:"); specs.take(5).forEach { appendLine("• ${it.first}: ${it.second}") }; appendLine() }
                appendLine(if (ur) "• ${p.condition}, original packing" else "• ${p.condition}, original packing")
                appendLine(if (ur) "• Cash on Delivery — parcel milne par payment" else "• Cash on Delivery — pay when you receive")
                appendLine("• ${s.deliveryText}")
                appendLine()
                appendLine(if (ur) "Stock limited hai — aaj hi order karein." else "Limited stock — order today.")
                if (s.phone.isNotBlank()) append(if (ur) "WhatsApp / message: ${s.phone}" else "WhatsApp / message: ${s.phone}")
                else append(if (ur) "Order ke liye inbox karein" else "Send a message to order")
            }
        }.trim()
    }

    fun description(p: ProductEntity, s: AppSettings, language: String): String {
        val price = p.myPrice?.let { Money.format(it) } ?: "Message karein"
        val specs = p.specList.filterNot { it.first.contains("warranty", true) }.take(8)
        val warranty = p.specList.firstOrNull { it.first.contains("warranty", true) }?.second
        val cond = if (p.condition == "New") (if (language == "UR") "Brand new, box packed" else "Brand new, box packed") else p.condition
        return buildString {
            if (language == "UR") {
                appendLine(title(p))
                appendLine("Price: $price")
                appendLine("Condition: $cond")
                if (p.model.isNotBlank()) appendLine("Model: ${p.model}")
                if (specs.isNotEmpty()) { appendLine(); appendLine("Features:"); specs.forEach { appendLine("• ${it.first}: ${it.second}") } }
                if (warranty != null) appendLine("Warranty: $warranty")
                appendLine()
                appendLine("Delivery: ${s.deliveryText}")
                appendLine("Cash on Delivery available")
                if (s.city.isNotBlank()) appendLine("Location: ${s.city}")
                if (s.phone.isNotBlank()) appendLine("Order ke liye message / WhatsApp: ${s.phone}")
                else appendLine("Order ke liye inbox karein")
            } else {
                appendLine(title(p))
                appendLine("Price: $price")
                appendLine("Condition: $cond")
                if (p.model.isNotBlank()) appendLine("Model: ${p.model}")
                if (specs.isNotEmpty()) { appendLine(); appendLine("Key features:"); specs.forEach { appendLine("• ${it.first}: ${it.second}") } }
                if (warranty != null) appendLine("Warranty: $warranty")
                appendLine()
                appendLine("Delivery: ${s.deliveryText}")
                appendLine("Cash on Delivery available")
                if (s.city.isNotBlank()) appendLine("Location: ${s.city}")
                if (s.phone.isNotBlank()) appendLine("Message / WhatsApp to order: ${s.phone}")
                else appendLine("Send a message to order")
            }
            if (p.description.isNotBlank() && specs.isEmpty()) { appendLine(); append(p.description.take(600)) }
        }.trim()
    }

    /** Size for FB's "Size" field: capacity / size / litre / inch from specs, if any. */
    fun size(p: ProductEntity): String =
        p.specList.firstOrNull { (k, _) -> listOf("size", "capacity", "screen", "volume", "litre", "liter", "dimension").any { k.contains(it, true) } }?.second?.take(40)
            ?: Regex("(\\d+(\\.\\d+)?\\s?(L|Litre|Liter|inch|\"|Ton|kg|Kg))").find(p.title)?.value.orEmpty()

    fun build(p: ProductEntity, s: AppSettings, language: String = s.listingLanguage): ListingKit = ListingKit(
        title = title(p),
        price = p.myPrice?.let { Money.toEditText(it) } ?: "",
        category = p.category,
        condition = FbOptions.normalizeCondition(p.condition),
        brand = p.brand,
        size = size(p),
        description = description(p, s, language),
        location = s.city,
        tags = tags(p, s)
    )
}

/** Simple, explainable trend score for ideas and deals (0–100). */
object TrendScore {
    /** "1.2K sold" -> 1200, "35 sold" -> 35 */
    fun parseSold(text: String?): Int {
        if (text.isNullOrBlank()) return 0
        val m = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([kKmM]?)").find(text) ?: return 0
        val n = m.groupValues[1].toDoubleOrNull() ?: return 0
        val mult = when (m.groupValues[2].lowercase(Locale.ROOT)) { "k" -> 1_000.0; "m" -> 1_000_000.0; else -> 1.0 }
        return (n * mult).toInt()
    }

    fun discountPct(price: Long?, oldPrice: Long?): Int {
        if (price == null || oldPrice == null || oldPrice <= 0 || price >= oldPrice) return 0
        return (((oldPrice - price) * 100) / oldPrice).toInt()
    }

    fun score(price: Long?, oldPrice: Long?, soldInfo: String?, sameItemOnOtherSites: Int, starred: Boolean): Int {
        val disc = discountPct(price, oldPrice).coerceAtMost(70)
        val sold = parseSold(soldInfo)
        val soldPts = if (sold <= 0) 0.0 else (ln(sold.toDouble() + 1) * 6).coerceAtMost(35.0)
        val cross = (sameItemOnOtherSites * 8).coerceAtMost(16)
        val star = if (starred) 10 else 0
        return (disc * 0.55 + soldPts + cross + star).toInt().coerceIn(0, 100)
    }
}
