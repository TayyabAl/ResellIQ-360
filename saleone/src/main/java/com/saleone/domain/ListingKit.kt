package com.saleone.domain

import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.ProductEntity
import java.util.Locale
import kotlin.math.ln

object FbOptions {
    val categories = listOf(
        "Electronics & computers", "Mobile phones", "Appliances", "Household", "Furniture", "Tools",
        "Garden", "Video games", "Health & beauty", "Baby & children", "Toys & games", "Sport & outdoors",
        "Bags & luggage", "Women's clothing & shoes", "Men's clothing & shoes", "Jewellery & accessories",
        "Musical instruments", "Car parts", "Bicycles", "Pet supplies", "Arts & crafts", "Miscellaneous"
    )
    val conditions = listOf("New", "Used – like new", "Used – good", "Used – fair")
    val couriers = listOf("Leopards", "TCS", "PostEx", "Trax", "M&P", "BlueEx", "Call Courier", "Rider", "Khud delivery", "Other")
}

data class ListingKit(
    val title: String,
    val price: String,
    val category: String,
    val condition: String,
    val description: String,
    val location: String,
    val tags: String
) {
    fun allText(): String = buildString {
        appendLine("Title: $title"); appendLine("Price: $price"); appendLine("Category: $category")
        appendLine("Condition: $condition"); appendLine("Location: $location"); appendLine("Tags: $tags")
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

    fun description(p: ProductEntity, s: AppSettings, language: String): String {
        val price = p.myPrice?.let { Money.format(it) } ?: "Message karein"
        val specs = p.specList.filterNot { it.first.contains("warranty", true) }.take(8)
        val warranty = p.specList.firstOrNull { it.first.contains("warranty", true) }?.second
        val cond = if (p.condition == "New") (if (language == "UR") "Brand new, box packed" else "Brand new, box packed") else p.condition
        return buildString {
            if (language == "UR") {
                appendLine("✅ ${title(p)}")
                appendLine("💰 Price: $price")
                appendLine("📦 Condition: $cond")
                if (p.model.isNotBlank()) appendLine("🔖 Model: ${p.model}")
                if (specs.isNotEmpty()) { appendLine(); appendLine("⭐ Features:"); specs.forEach { appendLine("• ${it.first}: ${it.second}") } }
                if (warranty != null) appendLine("🛡 Warranty: $warranty")
                appendLine()
                appendLine("🚚 ${s.deliveryText}")
                appendLine("💵 Cash on Delivery available")
                if (s.city.isNotBlank()) appendLine("📍 ${s.city}")
                if (s.phone.isNotBlank()) appendLine("📞 Order ke liye message / WhatsApp: ${s.phone}")
                else appendLine("📩 Order ke liye inbox karein")
            } else {
                appendLine("✅ ${title(p)}")
                appendLine("💰 Price: $price")
                appendLine("📦 Condition: $cond")
                if (p.model.isNotBlank()) appendLine("🔖 Model: ${p.model}")
                if (specs.isNotEmpty()) { appendLine(); appendLine("⭐ Key features:"); specs.forEach { appendLine("• ${it.first}: ${it.second}") } }
                if (warranty != null) appendLine("🛡 Warranty: $warranty")
                appendLine()
                appendLine("🚚 ${s.deliveryText}")
                appendLine("💵 Cash on Delivery available")
                if (s.city.isNotBlank()) appendLine("📍 ${s.city}")
                if (s.phone.isNotBlank()) appendLine("📞 Message / WhatsApp to order: ${s.phone}")
                else appendLine("📩 Send a message to order")
            }
            if (p.description.isNotBlank() && specs.isEmpty()) { appendLine(); append(p.description.take(600)) }
        }.trim()
    }

    fun build(p: ProductEntity, s: AppSettings, language: String = s.listingLanguage): ListingKit = ListingKit(
        title = title(p),
        price = p.myPrice?.let { Money.toEditText(it) } ?: "",
        category = p.category,
        condition = p.condition,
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
