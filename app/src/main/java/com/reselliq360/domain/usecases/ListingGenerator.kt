package com.reselliq360.domain.usecases

import com.reselliq360.core.common.Money
import java.util.Locale

data class ListingSource(
    val title: String,
    val brand: String?,
    val model: String?,
    val description: String?,
    val specs: List<Pair<String, String>>,
    val warranty: String?,
    val condition: String,
    val askingPricePaisa: Long?,
    val deliveryInfo: String?,
    val variants: List<String> = emptyList()
)

data class GeneratedListing(
    val title: String,
    val shortDescription: String,
    val detailedDescription: String,
    val specsText: String,
    val category: String,
    val keywords: String,
    val priceText: String
)

enum class ListingLanguage { ENGLISH, ROMAN_URDU }

/**
 * Builds marketplace text ONLY from fields the user verified. It never adds warranty, authenticity,
 * stock or features that are not in the product record.
 */
object ListingGenerator {

    const val DEFAULT_EN_TEMPLATE = "{title}\n\n{short}\n\n{specs}\n{variants}{warranty}{delivery}Price: {price}\n\nMessage to order."
    const val DEFAULT_UR_TEMPLATE = "{title}\n\n{short}\n\n{specs}\n{variants}{warranty}{delivery}Qeemat: {price}\n\nOrder ke liye message karein."

    private val categoryRules: List<Pair<List<String>, String>> = listOf(
        listOf("earbuds", "earphone", "headphone", "headset", "airpods", "buds", "speaker", "soundbar") to "Electronics > Audio",
        listOf("charger", "cable", "adapter", "power bank", "powerbank", "type-c", "usb") to "Electronics > Mobile Accessories",
        listOf("phone", "smartphone", "mobile", "galaxy", "redmi", "iphone") to "Electronics > Mobile Phones",
        listOf("watch", "smartwatch", "band", "fitness tracker") to "Electronics > Wearables",
        listOf("laptop", "notebook", "macbook", "keyboard", "mouse", "monitor") to "Electronics > Computers",
        listOf("tablet", "ipad", "tab ") to "Electronics > Tablets",
        listOf("trimmer", "shaver", "hair dryer", "straightener", "epilator") to "Health & Beauty > Personal Care",
        listOf("blender", "juicer", "air fryer", "kettle", "iron", "microwave", "cooker", "toaster") to "Home > Kitchen Appliances",
        listOf("led", "tv", "television", "android box") to "Electronics > TV & Video",
        listOf("camera", "tripod", "ring light", "gimbal") to "Electronics > Cameras",
        listOf("fan", "air cooler", "heater", "vacuum") to "Home > Appliances"
    )

    fun suggestCategory(text: String): String {
        val t = " " + text.lowercase(Locale.ROOT) + " "
        return categoryRules.firstOrNull { (keys, _) -> keys.any { t.contains(it) } }?.second ?: "Electronics"
    }

    private val stopWords = setOf("the", "and", "for", "with", "new", "of", "in", "a", "an", "to", "by", "on", "pk", "pakistan", "original")

    fun keywords(src: ListingSource, max: Int = 12): String {
        val words = (listOfNotNull(src.brand, src.model, src.title) + src.specs.take(4).map { it.second })
            .joinToString(" ")
            .lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9+]+"))
            .filter { it.length > 1 && it !in stopWords }
        return words.distinct().take(max).joinToString(", ")
    }

    fun title(src: ListingSource, maxLen: Int = 100): String {
        val parts = mutableListOf<String>()
        val t = src.title.trim()
        if (!src.brand.isNullOrBlank() && !t.contains(src.brand, ignoreCase = true)) parts += src.brand.trim()
        parts += t
        if (!src.model.isNullOrBlank() && !t.contains(src.model, ignoreCase = true)) parts += src.model.trim()
        val full = parts.joinToString(" ").replace(Regex("\\s+"), " ")
        return if (full.length <= maxLen) full else full.take(maxLen - 1).trimEnd() + "…"
    }

    fun shortDescription(src: ListingSource, lang: ListingLanguage): String {
        val desc = src.description?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val firstSentence = desc.split(Regex("(?<=[.!?])\\s")).firstOrNull().orEmpty().take(160)
        val cond = src.condition.ifBlank { "New" }
        return when (lang) {
            ListingLanguage.ENGLISH -> listOf("Condition: $cond.", firstSentence).filter { it.isNotBlank() }.joinToString(" ")
            ListingLanguage.ROMAN_URDU -> listOf("Condition: $cond.", firstSentence).filter { it.isNotBlank() }.joinToString(" ")
        }
    }

    fun specsText(src: ListingSource, maxItems: Int = 12): String =
        src.specs.filter { it.first.isNotBlank() && it.second.isNotBlank() }.take(maxItems)
            .joinToString("\n") { "• ${it.first.trim()}: ${it.second.trim()}" }

    fun generate(src: ListingSource, lang: ListingLanguage = ListingLanguage.ENGLISH, template: String? = null): GeneratedListing {
        val t = title(src)
        val short = shortDescription(src, lang)
        val specs = specsText(src)
        val price = src.askingPricePaisa?.let { Money.format(it) } ?: ""
        val warrantyLine = if (!src.warranty.isNullOrBlank()) {
            when (lang) {
                ListingLanguage.ENGLISH -> "Warranty: ${src.warranty.trim()}\n"
                ListingLanguage.ROMAN_URDU -> "Warranty: ${src.warranty.trim()}\n"
            }
        } else ""
        val deliveryLine = if (!src.deliveryInfo.isNullOrBlank()) {
            when (lang) {
                ListingLanguage.ENGLISH -> "Delivery: ${src.deliveryInfo.trim()}\n"
                ListingLanguage.ROMAN_URDU -> "Delivery: ${src.deliveryInfo.trim()}\n"
            }
        } else ""
        val variantsLine = if (src.variants.isNotEmpty()) {
            when (lang) {
                ListingLanguage.ENGLISH -> "Available options: ${src.variants.joinToString(", ")}\n"
                ListingLanguage.ROMAN_URDU -> "Options: ${src.variants.joinToString(", ")}\n"
            }
        } else ""
        val tpl = template?.takeIf { it.isNotBlank() } ?: if (lang == ListingLanguage.ENGLISH) DEFAULT_EN_TEMPLATE else DEFAULT_UR_TEMPLATE
        val specsBlock = if (specs.isNotBlank()) (if (lang == ListingLanguage.ENGLISH) "Specifications:\n" else "Features:\n") + specs + "\n" else ""
        val detailed = tpl
            .replace("{title}", t)
            .replace("{short}", short)
            .replace("{description}", src.description?.trim().orEmpty())
            .replace("{specs}", specsBlock)
            .replace("{variants}", variantsLine)
            .replace("{warranty}", warrantyLine)
            .replace("{delivery}", deliveryLine)
            .replace("{price}", price.ifBlank { "Ask for price" })
            .replace("{brand}", src.brand.orEmpty())
            .replace("{model}", src.model.orEmpty())
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return GeneratedListing(
            title = t,
            shortDescription = short,
            detailedDescription = detailed,
            specsText = specs,
            category = suggestCategory(listOfNotNull(src.title, src.description).joinToString(" ")),
            keywords = keywords(src),
            priceText = src.askingPricePaisa?.let { Money.toEditText(it) } ?: ""
        )
    }

    /** "Key: Value" per line <-> pairs */
    fun parseSpecs(text: String?): List<Pair<String, String>> =
        text.orEmpty().lines().mapNotNull { line ->
            val l = line.trim().removePrefix("•").trim()
            if (l.isEmpty()) return@mapNotNull null
            val idx = l.indexOf(':')
            if (idx <= 0) "Feature" to l else l.substring(0, idx).trim() to l.substring(idx + 1).trim()
        }

    fun specsToText(specs: List<Pair<String, String>>): String = specs.joinToString("\n") { "${it.first}: ${it.second}" }
}
