package com.saleone.core.net

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URLEncoder

/** One search that is trending now on Google in a country (from Google's public "Trending now" RSS feed). */
data class TrendItem(
    val title: String,
    /** e.g. "2000+" searches, as Google reports it */
    val traffic: String,
    val pubDate: String,
    val picture: String,
    val newsTitle: String,
    val newsUrl: String,
    val newsSource: String
) {
    /** "20K+" / "2000+" → 20000 / 2000 for sorting. */
    val trafficValue: Int get() {
        val m = Regex("([0-9.,]+)\\s*([KkMm]?)").find(traffic) ?: return 0
        val n = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return 0
        return (n * when (m.groupValues[2].lowercase()) { "k" -> 1_000; "m" -> 1_000_000; else -> 1 }).toInt()
    }
}

/**
 * Google Trends and Meta Ad Library helpers.
 * Only official public pages/feeds are used; nothing is scraped behind a login.
 */
object Trends {
    fun rssUrl(geo: String = "PK") = "https://trends.google.com/trending/rss?geo=$geo"

    private fun enc(q: String) = URLEncoder.encode(q.trim(), "UTF-8")

    /** Google Trends interest-over-time page for a keyword in Pakistan (opens in the in-app browser). */
    fun exploreUrl(q: String, geo: String = "PK", range: String = "today 3-m") =
        "https://trends.google.com/trends/explore?geo=$geo&date=${enc(range)}&q=${enc(q)}"

    /** Compare up to 5 keywords on Google Trends. */
    fun compareUrl(keywords: List<String>, geo: String = "PK") =
        "https://trends.google.com/trends/explore?geo=$geo&date=${enc("today 3-m")}&q=" + keywords.take(5).joinToString(",") { enc(it) }

    /** Google's Trending-now page for Pakistan, Shopping category (category 16 = Shopping). */
    fun trendingShoppingUrl(geo: String = "PK") = "https://trends.google.com/trending?geo=$geo&category=16&hours=168"

    /** Meta Ad Library: all active ads in Pakistan that mention the keyword (public, no login needed to view). */
    fun adLibraryUrl(q: String, country: String = "PK") =
        "https://www.facebook.com/ads/library/?active_status=active&ad_type=all&country=$country&media_type=all&search_type=keyword_unordered&q=${enc(q)}"

    /** Facebook Marketplace search near a city. */
    fun marketplaceUrl(q: String, city: String = "islamabad") =
        "https://www.facebook.com/marketplace/${city.lowercase().trim().replace(' ', '-').ifBlank { "islamabad" }}/search?query=${enc(q)}"

    fun darazUrl(q: String) = "https://www.daraz.pk/catalog/?q=${enc(q)}"

    fun fetch(geo: String = "PK"): Result<List<TrendItem>> = when (val r = HttpClient.fetchHtml(rssUrl(geo))) {
        is FetchResult.Success -> runCatching { parse(r.html) }
        is FetchResult.Failure -> Result.failure(IllegalStateException(r.message))
    }

    private fun Element.childNamed(name: String): Element? = children().firstOrNull { it.tagName().equals(name, true) }
    private fun Element.childText(name: String): String = childNamed(name)?.text()?.trim().orEmpty()

    fun parse(xml: String): List<TrendItem> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        return doc.getElementsByTag("item").map { item ->
            val news = item.childNamed("ht:news_item")
            TrendItem(
                title = item.childText("title"),
                traffic = item.childText("ht:approx_traffic"),
                pubDate = item.childText("pubDate"),
                picture = item.childText("ht:picture"),
                newsTitle = news?.childText("ht:news_item_title").orEmpty(),
                newsUrl = news?.childText("ht:news_item_url").orEmpty(),
                newsSource = news?.childText("ht:news_item_source").orEmpty()
            )
        }.filter { it.title.isNotBlank() }
    }
}
