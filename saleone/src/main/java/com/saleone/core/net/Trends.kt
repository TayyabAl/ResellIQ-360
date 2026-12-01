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


/** Google autocomplete: what people in Pakistan type after a product word (buyer intent). Public endpoint. */
object GoogleSuggest {
    fun fetch(q: String): List<String> {
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&hl=en&gl=pk&q=" + URLEncoder.encode(q, "UTF-8")
        val r = HttpClient.fetchJson(url)
        return if (r is FetchResult.Success) runCatching { parse(r.html) }.getOrElse { emptyList() } else emptyList()
    }

    fun parse(json: String): List<String> {
        val arr = org.json.JSONArray(json).optJSONArray(1) ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }
}

/** Pakistani buying seasons (general knowledge, month 1..12) — ideas to research, not demand numbers. */
object Season {
    data class Idea(val keyword: String, val why: String)

    fun ideas(month: Int = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1): List<Idea> {
        val out = mutableListOf<Idea>()
        if (month in listOf(10, 11, 12, 1, 2)) out += listOf(
            Idea("room heater", "Winter"), Idea("gas heater", "Winter"), Idea("electric geyser", "Winter"),
            Idea("instant geyser", "Winter"), Idea("electric blanket", "Winter"), Idea("kettle", "Tea season")
        )
        if (month in listOf(11, 12, 1, 2, 3)) out += listOf(
            Idea("microwave oven", "Wedding season gifts"), Idea("air fryer", "Gifts"), Idea("LED TV", "Wedding season"), Idea("refrigerator", "Wedding season")
        )
        if (month in listOf(3, 4, 5, 6, 7, 8)) out += listOf(
            Idea("inverter AC", "Summer"), Idea("room cooler", "Summer"), Idea("pedestal fan", "Summer"),
            Idea("water dispenser", "Summer"), Idea("UPS", "Load shedding"), Idea("solar fan", "Load shedding")
        )
        if (month in listOf(2, 3, 4)) out += listOf(Idea("chopper", "Ramzan prep"), Idea("juicer blender", "Ramzan"))
        if (month in listOf(6, 7)) out += listOf(Idea("deep freezer", "Eid ul Adha"), Idea("meat mincer", "Eid ul Adha"))
        return out.distinctBy { it.keyword }
    }
}

/** Meta Ad Library page helpers: reads only the ad cards the user has loaded on screen. */
object AdLibraryPage {
    const val CAPTURE_JS = """
(function(){
  var out=[]; var seen={};
  var nodes=document.querySelectorAll('span,div');
  for (var i=0;i<nodes.length;i++){
    var n=nodes[i]; var t=n.textContent||'';
    if (t.length>90 || t.indexOf('Library ID')<0) continue;
    var m=t.match(/Library ID:?\s*(\d{6,})/i); if(!m) continue;
    var id=m[1]; if(seen[id]) continue; seen[id]=1;
    var card=n, best=n;
    for (var k=0;k<16 && card.parentElement;k++){
      card=card.parentElement;
      var cnt=((card.innerText||'').match(/Library ID/gi)||[]).length;
      if (cnt>1) break; best=card;
    }
    var text=(best.innerText||'').trim();
    var started=''; var sm=text.match(/Started running on ([^\n]+)/i); if(sm) started=sm[1].trim();
    var page=''; var a=best.querySelector('a[href*="facebook.com/"]'); if(a) page=(a.innerText||'').trim().split('\n')[0];
    var img='', area=0, imgs=best.querySelectorAll('img');
    for (var j=0;j<imgs.length;j++){
      var im=imgs[j]; var w=im.naturalWidth||im.width, h=im.naturalHeight||im.height;
      if (w<120 && im.width<90) continue;
      if (w*h>area){ area=w*h; img=im.currentSrc||im.src; }
    }
    if(!img){ var v=best.querySelector('video'); if(v && v.poster) img=v.poster; }
    out.push({id:id, text:text.substring(0,1800), img:img, started:started, page:page});
  }
  return JSON.stringify(out);
})();
"""

    fun adUrl(id: String) = "https://www.facebook.com/ads/library/?id=$id"

    fun parse(r: String?): List<com.saleone.data.CapturedAd> {
        if (r.isNullOrBlank() || r == "null") return emptyList()
        return runCatching {
            val s = org.json.JSONTokener(r).nextValue() as? String ?: r
            val arr = org.json.JSONArray(s)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                com.saleone.data.CapturedAd(o.optString("id"), clean(o.optString("text")), o.optString("img"), o.optString("started"), o.optString("page"))
            }
        }.getOrElse { emptyList() }
    }

    fun clean(text: String): String = text.lines().map { it.trim() }.filter { l ->
        l.isNotEmpty() && !l.startsWith("Library ID", true) && !l.equals("Active", true) && !l.equals("Sponsored", true) && !l.startsWith("Platforms", true) &&
            !l.startsWith("See ad details", true) && !l.startsWith("See summary details", true) && !l.startsWith("This ad has multiple versions", true) &&
            !l.equals("Open Dropdown", true) && !l.startsWith("Started running on", true)
    }.joinToString("\n")
}
