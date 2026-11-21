package com.reselliq360.core.common

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

sealed class UrlCheck {
    data class Valid(val url: String) : UrlCheck()
    data class Invalid(val reason: String) : UrlCheck()
}

object UrlValidator {
    private val urlInText = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** Finds the first http(s) URL inside shared text (e.g. "Check this https://x.com/p/1 !"). */
    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return urlInText.find(text)?.value?.trimEnd('.', ',', ')', '!', '?', ';')
    }

    fun validate(input: String?): UrlCheck {
        val raw = input?.trim().orEmpty()
        if (raw.isEmpty()) return UrlCheck.Invalid("Please enter a product URL.")
        if (raw.contains(' ')) {
            val found = extractFirstUrl(raw) ?: return UrlCheck.Invalid("URL must not contain spaces.")
            return validate(found)
        }
        val withScheme = if (!raw.startsWith("http://", true) && !raw.startsWith("https://", true)) {
            if (raw.contains("://")) return UrlCheck.Invalid("Only http and https links are supported.")
            "https://$raw"
        } else raw
        return try {
            val uri = URI(withScheme)
            val host = uri.host ?: return UrlCheck.Invalid("The link has no website address.")
            if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) {
                return UrlCheck.Invalid("The website address looks incomplete.")
            }
            if (host.equals("localhost", true)) return UrlCheck.Invalid("Local addresses are not supported.")
            UrlCheck.Valid(uri.toString())
        } catch (e: Exception) {
            UrlCheck.Invalid("This is not a valid web address.")
        }
    }

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid",
        "igshid", "ref", "ref_", "spm", "scm", "from", "clickTrackInfo", "search", "mp", "_branch_match_id"
    )

    /** Normalised URL used for duplicate detection. */
    fun normalize(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try {
            val uri = URI(url.trim())
            val host = (uri.host ?: "").lowercase(Locale.ROOT).removePrefix("www.").removePrefix("m.")
            val path = (uri.path ?: "").trimEnd('/').lowercase(Locale.ROOT)
            val query = uri.rawQuery?.split('&')
                ?.filter { p -> p.isNotBlank() && p.substringBefore('=').lowercase(Locale.ROOT) !in trackingParams.map { it.lowercase(Locale.ROOT) } }
                ?.sorted()?.joinToString("&").orEmpty()
            host + path + if (query.isNotEmpty()) "?$query" else ""
        } catch (e: Exception) {
            url.trim().lowercase(Locale.ROOT)
        }
    }

    fun host(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try { (URI(url).host ?: "").removePrefix("www.") } catch (e: Exception) { "" }
    }
}

object Names {
    /** Folder-safe name: "Samsung Electronics!" -> "Samsung_Electronics" */
    fun sanitizeFolder(name: String?, fallback: String = "Other"): String {
        val cleaned = name.orEmpty().trim()
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(40)
        return cleaned.ifEmpty { fallback }
    }

    /** Title-cases the brand for display: "SAMSUNG" -> "Samsung" (keeps short acronyms like "JBL", "HP"). */
    fun brandDisplay(name: String): String {
        val t = name.trim()
        if (t.length <= 3) return t.uppercase(Locale.ROOT)
        return t.split(Regex("\\s+")).joinToString(" ") { w ->
            if (w.all { it.isUpperCase() } && w.length > 3) w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            else w.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }
}

object ProductCodes {
    /** RSQ-2026-000001 */
    fun format(year: Int, sequence: Long): String = "RSQ-$year-" + sequence.toString().padStart(6, '0')

    fun parseSequence(code: String?): Long? {
        if (code == null) return null
        val m = Regex("""RSQ-(\d{4})-(\d+)""").matchEntire(code) ?: return null
        return m.groupValues[2].toLongOrNull()
    }
}

object Dates {
    fun format(millis: Long?, pattern: String = "dd MMM yyyy"): String {
        if (millis == null || millis <= 0) return "—"
        return SimpleDateFormat(pattern, Locale.US).format(Date(millis))
    }

    fun formatDateTime(millis: Long?): String = format(millis, "dd MMM yyyy, HH:mm")

    fun startOfDay(millis: Long): Long {
        val c = Calendar.getInstance(); c.timeInMillis = millis
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun endOfDay(millis: Long): Long = startOfDay(millis) + 24L * 60 * 60 * 1000 - 1

    fun startOfMonth(millis: Long): Long {
        val c = Calendar.getInstance(); c.timeInMillis = startOfDay(millis)
        c.set(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    fun addMonths(millis: Long, months: Int): Long {
        val c = Calendar.getInstance(); c.timeInMillis = millis
        c.add(Calendar.MONTH, months)
        return c.timeInMillis
    }

    fun startOfYear(millis: Long): Long {
        val c = Calendar.getInstance(); c.timeInMillis = startOfMonth(millis)
        c.set(Calendar.MONTH, Calendar.JANUARY)
        return c.timeInMillis
    }

    fun year(millis: Long): Int {
        val c = Calendar.getInstance(); c.timeInMillis = millis
        return c.get(Calendar.YEAR)
    }

    fun monthKey(millis: Long): String = format(millis, "yyyy-MM")
    fun dayKey(millis: Long): String = format(millis, "yyyy-MM-dd")
}

object Similarity {
    private fun tokens(s: String): Set<String> =
        s.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.length > 1 }.toSet()

    fun jaccard(a: String?, b: String?): Double {
        val ta = tokens(a.orEmpty()); val tb = tokens(b.orEmpty())
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        val inter = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        return inter / union
    }
}
