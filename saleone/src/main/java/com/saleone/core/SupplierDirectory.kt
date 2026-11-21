package com.saleone.core

import com.saleone.core.net.FetchResult
import com.saleone.core.net.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.Locale

data class KnownSupplier(val name: String, val url: String, val platform: String = "OTHER", val category: String = "")

/** Built-in directory of popular Pakistani online stores, used to auto-suggest a supplier's website. */
object SupplierDirectory {
    val known = listOf(
        KnownSupplier("Daraz", "https://www.daraz.pk", "DARAZ", "Wholesale"),
        KnownSupplier("Japan Electronics", "https://japanelectronics.com.pk", "SHOPIFY", "Home appliances"),
        KnownSupplier("Bismillah Electronics", "https://bismillahelectronics.pk", "SHOPIFY", "Home appliances"),
        KnownSupplier("Umar Electronics", "https://umarelectronics.pk", "OTHER", "Electronics"),
        KnownSupplier("Powerhouse Express", "https://powerhouseexpress.com.pk", "OTHER", "Home appliances"),
        KnownSupplier("W11stop", "https://w11stop.com", "OTHER", "Electronics"),
        KnownSupplier("Laptab", "https://www.laptab.com.pk", "OTHER", "Electronics"),
        KnownSupplier("Applimart", "https://applimart.pk", "OTHER", "Home appliances"),
        KnownSupplier("Lahore Centre", "https://lahorecentre.com", "OTHER", "Electronics"),
        KnownSupplier("GoShop", "https://goshop.pk", "OTHER", "Home appliances"),
        KnownSupplier("HomeShopping", "https://homeshopping.pk", "OTHER", "Electronics"),
        KnownSupplier("Shopon", "https://shopon.pk", "OTHER", "Home appliances"),
        KnownSupplier("Telemart", "https://telemart.pk", "OTHER", "Electronics"),
        KnownSupplier("PriceOye", "https://priceoye.pk", "OTHER", "Mobiles & accessories"),
        KnownSupplier("iShopping", "https://www.ishopping.pk", "OTHER", "Electronics"),
        KnownSupplier("Mega.pk", "https://www.mega.pk", "OTHER", "Electronics"),
        KnownSupplier("Metro Online", "https://metro.pk", "OTHER", "Wholesale"),
        KnownSupplier("Naheed", "https://www.naheed.pk", "OTHER", "Home & decor"),
        KnownSupplier("Alfatah", "https://alfatah.pk", "OTHER", "Home & decor"),
        KnownSupplier("Dawlance", "https://www.dawlance.com.pk", "OTHER", "Home appliances"),
        KnownSupplier("Haier Pakistan", "https://www.haier.com/pk/", "OTHER", "Home appliances"),
        KnownSupplier("Samsung Pakistan", "https://www.samsung.com/pk/", "OTHER", "Electronics")
    )

    private fun norm(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    /** Matches by name or domain; best matches first. */
    fun suggest(query: String, limit: Int = 6): List<KnownSupplier> {
        val q = norm(query)
        if (q.length < 2) return emptyList()
        return known.map { k ->
            val n = norm(k.name); val h = norm(UrlValidator.host(k.url))
            val score = when {
                n.startsWith(q) || h.startsWith(q) -> 3
                n.contains(q) || h.contains(q) -> 2
                q.length >= 4 && Similarity.jaccard(query, k.name) > 0.3 -> 1
                else -> 0
            }
            k to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(limit)
    }

    /** Website guesses from a name: "Friends Home" → friendshome.pk, friendshome.com.pk, … */
    fun candidateUrls(name: String): List<String> {
        val slug = norm(name)
        if (slug.length < 3) return emptyList()
        val dashed = name.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val bases = listOf(slug, dashed).distinct()
        return bases.flatMap { b -> listOf("https://$b.pk", "https://$b.com.pk", "https://www.$b.com", "https://$b.com") }.distinct()
    }

    /** Checks which guessed websites actually exist (parallel, best-effort). */
    suspend fun probe(name: String): List<String> = withContext(Dispatchers.IO) {
        coroutineScope {
            candidateUrls(name).map { u ->
                async {
                    when (val r = HttpClient.fetchHtml(u)) {
                        is FetchResult.Success -> if (r.html.length > 500) "https://" + UrlValidator.host(r.finalUrl).let { h -> if (r.finalUrl.contains("://www.")) "www.$h" else h } else null
                        is FetchResult.Failure -> if (r.kind == com.saleone.core.net.FailureKind.RESTRICTED) u else null
                    }
                }
            }.awaitAll().filterNotNull().distinct()
        }
    }
}
