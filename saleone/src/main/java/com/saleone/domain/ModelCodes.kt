package com.saleone.domain

import java.util.Locale

/**
 * Finds model numbers in product titles / ad text so the same item can be matched across stores:
 * "Westpoint Toaster WF - 2542" and "Westpoint Toaster WF-2542" both give "WF2542".
 */
object ModelCodes {

    private val unit = Regex(
        "^\\d+(\\.\\d+)?(W|KW|L|LTR|LITRE|LITER|LITERS|KG|G|MM|CM|M|GB|TB|MB|MAH|INCH|INCHES|IN|TON|TONS|HZ|V|PCS|PC|SLICE|SPEED|YEARS|YEAR|YR|MONTHS|X|CFT|CUFT|P|K|MP|FT)$"
    )
    private val stop = setOf("WIFI", "USB2", "USB3", "HDMI2", "MP3", "MP4", "R410A", "R32", "R22", "R600A", "COVID19", "A2DP", "4KUHD", "UHD4K", "FHD1080")

    /** Normalised model codes found in [text], longest first. */
    fun extract(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val t = text.uppercase(Locale.ROOT)
            .replace(Regex("\\s*[-–]\\s*"), "-")      // "WF - 2542" → "WF-2542"
            .replace(Regex("[()\\[\\],|+]"), " ")
        val out = LinkedHashSet<String>()
        for (raw in t.split(Regex("[\\s/]+"))) {
            val token = raw.trim('.', ':', ';', '"', '\'', '#', '*', '!')
            if (token.isEmpty()) continue
            // Hyphenated codes: keep the joined form ("HMW-20MPB" → "HMW20MPB")
            val joined = token.replace("-", "").replace(".", "")
            if (isCode(joined, token)) out += joined
            // Also each hyphen part that is itself a code ("ACSON-A5WMY20JR")
            if (token.contains('-')) token.split('-').forEach { p -> val c = p.replace(".", ""); if (isCode(c, p)) out += c }
        }
        return out.sortedByDescending { it.length }
    }

    private fun isCode(c: String, original: String): Boolean {
        if (c.length < 4 || c.length > 20) return false
        if (!c.all { it.isLetterOrDigit() }) return false
        if (c.none { it.isDigit() } || c.none { it.isLetter() }) return false
        if (stop.contains(c)) return false
        if (unit.matches(original.replace("-", "")) || unit.matches(c)) return false
        // Years glued to words like "2026MODEL" are not codes
        if (Regex("^(19|20)\\d\\d[A-Z]{3,}$").matches(c)) return false
        return true
    }

    fun key(text: String?): String = extract(text).joinToString(" ")

    /** Strong codes are long enough to identify a product on their own. */
    fun strong(codes: Collection<String>): List<String> = codes.filter { it.length >= 5 }

    /**
     * Match score 0..100 between two products. Same strong model code → 90+, same short code and
     * same brand → 75, otherwise title word similarity.
     */
    fun score(aTitle: String, aKey: String, aBrand: String, bTitle: String, bKey: String, bBrand: String): Int {
        val a = aKey.split(' ').filter { it.isNotBlank() }.toSet()
        val b = bKey.split(' ').filter { it.isNotBlank() }.toSet()
        val common = a intersect b
        val sameBrand = aBrand.isNotBlank() && aBrand.equals(bBrand, true) ||
            (aBrand.isBlank() || bBrand.isBlank()) && firstWord(aTitle) == firstWord(bTitle)
        if (common.any { it.length >= 6 }) return 96
        if (common.any { it.length >= 5 }) return if (sameBrand) 94 else 85
        if (common.isNotEmpty() && sameBrand) return 75
        val sim = jaccard(aTitle, bTitle)
        return (sim * 70).toInt()
    }

    private fun firstWord(s: String) = s.trim().substringBefore(' ').lowercase(Locale.ROOT)

    fun jaccard(a: String, b: String): Double {
        fun tok(s: String) = s.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.length > 1 }.toSet()
        val x = tok(a); val y = tok(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        return (x intersect y).size.toDouble() / (x union y).size
    }
}
