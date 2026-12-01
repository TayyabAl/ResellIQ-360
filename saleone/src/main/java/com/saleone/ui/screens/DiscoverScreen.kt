package com.saleone.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.UrlValidator
import com.saleone.core.net.Deal
import com.saleone.core.net.DealResult
import com.saleone.core.net.DealScanner
import com.saleone.data.IdeaEntity
import com.saleone.data.Platform
import com.saleone.data.SiteEntity
import com.saleone.domain.DealScore
import com.saleone.domain.PricingEngine
import com.saleone.ui.FbTopBar
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.Wrap
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/** A found deal with its calculated selling price, profit and deal score. */
private data class Found(val deal: Deal, val sell: Long?, val profit: Long?, val score: Int, val demandKnown: Boolean, val others: Int)

private enum class Mode { WEB, DATABASE }

/** Sites that serve a detected category (blank / general sites always included). */
private fun siteMatches(site: SiteEntity, parent: String?): Boolean {
    if (parent.isNullOrBlank() || site.category.isBlank() || site.category in listOf("Other", "Wholesale")) return true
    val c = site.category.lowercase()
    return when (parent.lowercase()) {
        "electronics" -> c.contains("electronic") || c.contains("appliance") || c.contains("mobile") || c.contains("kitchen")
        "home" -> c.contains("home") || c.contains("kitchen") || c.contains("appliance")
        "kids" -> c.contains("kids") || c.contains("toy")
        "accessories" -> c.contains("accessor") || c.contains("mobile") || c.contains("fashion")
        "footwear", "fashion" -> c.contains("fashion")
        "beauty" -> c.contains("beauty")
        else -> c.contains(parent.lowercase())
    }
}

private object Recent {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("saleone_discover", Context.MODE_PRIVATE)
    fun load(ctx: Context): List<String> = prefs(ctx).getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }
    fun add(ctx: Context, q: String) {
        val list = (listOf(q.trim()) + load(ctx).filterNot { it.equals(q.trim(), true) }).take(8)
        prefs(ctx).edit().putString("recent", list.joinToString("\n")).apply()
    }
    fun clear(ctx: Context) = prefs(ctx).edit().remove("recent").apply()
}

/** DISCOVER — automatic, manual and database discovery with category intelligence and deal scores. */
@Composable
fun DiscoverScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val ideas by app.repo.ideas().collectAsState(initial = emptyList())
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(Mode.WEB) }
    var busy by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    val results = remember { mutableStateListOf<Found>() }
    var recent by remember { mutableStateOf(Recent.load(ctx)) }
    var searched by remember { mutableStateOf(false) }

    fun runSearch(q0: String) {
        val q = q0.trim()
        if (q.isBlank()) return
        // Manual discovery: a link opens the listing wizard with the link already filled in
        val url = UrlValidator.extractFirstUrl(q)
        if (url != null) { nav.navigate(Routes.wizard(0, url)); return }
        Recent.add(ctx, q); recent = Recent.load(ctx)
        if (mode == Mode.DATABASE) { searched = true; return }
        busy = true; searched = true; results.clear(); notes = emptyList()
        scope.launch {
            val match = app.repo.detectCategory(q)
            detected = match?.let { listOfNotNull(it.parent.ifBlank { null }, it.sub.ifBlank { null }).joinToString(" › ") }
            val targets = sites.filter { it.enabled && (it.platform == Platform.SHOPIFY || it.platform == Platform.DARAZ) && siteMatches(it, match?.parent) }.take(8)
            val found = withContext(Dispatchers.IO) {
                targets.map { site ->
                    async {
                        val r = if (site.platform == Platform.DARAZ) DealScanner.scanDaraz(q) else DealScanner.scanShopify(site.homeUrl, site.name, maxPages = 1, query = q)
                        site to r
                    }
                }.awaitAll()
            }
            val all = mutableListOf<Pair<Deal, SiteEntity>>()
            val errs = mutableListOf<String>()
            found.forEach { (site, r) ->
                when (r) {
                    is DealResult.Ok -> r.deals.filter { it.available && it.price != null }.take(15).forEach { all += it to site }
                    is DealResult.Error -> errs += "${site.name}: ${r.message.take(80)}"
                }
            }
            val words = q.lowercase().split(' ').filter { it.length > 2 }
            val relevant = all.filter { (d, _) -> words.isEmpty() || words.any { d.title.lowercase().contains(it) } }
            val scored = relevant.map { (d, site) ->
                val others = relevant.count { (o, os) -> os.id != site.id && com.saleone.core.Similarity.jaccard(o.title, d.title) >= 0.6 }
                val cost = d.price ?: 0L
                val res = PricingEngine.calculate(app.repo.pricingInput(cost, s, market = d.oldPrice))
                val sell = res.recommended.price
                val ds = DealScore.score(d.price, d.oldPrice, res.recommended.marginBp, d.soldInfo, site.rating, others)
                Found(d, sell, res.recommended.profit, ds.score, ds.demandKnown, others)
            }.distinctBy { it.deal.url }.sortedByDescending { it.score }.take(60)
            results.addAll(scored)
            notes = errs
            busy = false
        }
    }

    LaunchedEffect(sites.size) {
        val k = app.pendingDiscover
        if (k != null && sites.isNotEmpty()) { app.pendingDiscover = null; query = k; mode = Mode.WEB; runSearch(k) }
    }

    val otherSites = sites.filter { it.enabled && it.platform == Platform.OTHER && it.searchUrl.contains("{q}") }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FbTopBar(title = tr("Discover", "Discover"), actions = listOf(
            Triple(Icons.Outlined.Whatshot, "Trends", { nav.navigate(Routes.TRENDS) }),
            Triple(Icons.Outlined.Storefront, "Websites", { nav.navigate(Routes.SITES) }),
            Triple(Icons.Outlined.Language, "Browser", { nav.navigate(Routes.browser("https://www.google.com")) })
        ))
        // Search box (FB style pill)
        Column(Modifier.background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(tr("Search product or paste a link", "Product likhein ya link paste karein"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(
                        query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) IconButton(onClick = { query = ""; results.clear(); searched = false; detected = null }, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, "Clear", Modifier.size(18.dp)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == Mode.WEB, onClick = { mode = Mode.WEB }, label = { Text(tr("Websites", "Websites")) })
                FilterChip(selected = mode == Mode.DATABASE, onClick = { mode = Mode.DATABASE }, label = { Text(tr("My database", "Mera database")) })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { runSearch(query) }, enabled = query.isNotBlank() && !busy) { Text(tr("Search", "Search")) }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            if (!searched) {
                if (recent.isNotEmpty()) {
                    item { SectionTitle(tr("Recent searches", "Haal ki searches"), action = tr("Clear", "Saaf"), onAction = { Recent.clear(ctx); recent = emptyList() }) }
                    item {
                        Wrap(gap = 8.dp) {
                            recent.forEach { r ->
                                Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface).clickable { query = r; runSearch(r) }.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.History, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(6.dp)); Text(r, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                item {
                    SCard {
                        Text(tr("How discovery works", "Discovery kaise kaam karti hai"), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(tr(
                            "Type a product (e.g. air fryer). Sale One detects the category, searches matching supplier websites, and ranks results by deal score: discount 30, margin 25, demand 20, supplier 15, competition 10. Demand is counted only when the website shows sold numbers. Paste a product link to start a listing directly.",
                            "Product likhein (jaise air fryer). Sale One category pehchanta hai, matching supplier websites search karta hai aur deal score se rank karta hai: discount 30, margin 25, demand 20, supplier 15, competition 10. Demand sirf tab ginti hoti hai jab website sold numbers dikhaye. Product link paste karein to seedha listing shuru hogi."
                        ), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item { SectionTitle(tr("Hunt", "Hunt")) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.saleone.ui.ActionTile(Icons.Outlined.Radar, tr("Competitors", "Competitors"), Modifier.weight(1f)) { nav.navigate(Routes.INTEL) }
                        com.saleone.ui.ActionTile(Icons.Outlined.LibraryBooks, tr("Product library", "Product library"), Modifier.weight(1f)) { nav.navigate(Routes.LIBRARY) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.saleone.ui.ActionTile(Icons.Outlined.Campaign, tr("FB Ads Library", "FB Ads Library"), Modifier.weight(1f)) { nav.navigate(Routes.adSpy(query.ifBlank { "air fryer" })) }
                        com.saleone.ui.ActionTile(Icons.Outlined.Bookmarks, tr("Saved FB ads", "Save kiye ads"), Modifier.weight(1f)) { nav.navigate(Routes.ADS) }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.saleone.ui.ActionTile(Icons.Outlined.Whatshot, tr("Trends & ads", "Trends & ads"), Modifier.weight(1f)) { nav.navigate(Routes.TRENDS) }
                        com.saleone.ui.ActionTile(Icons.Outlined.Storefront, tr("Sale pages", "Sale pages"), Modifier.weight(1f)) { nav.navigate(Routes.RADAR) }
                        com.saleone.ui.ActionTile(Icons.Outlined.Language, tr("Website manager", "Website manager"), Modifier.weight(1f)) { nav.navigate(Routes.SITES) }
                    }
                }
                if (ideas.isNotEmpty()) {
                    item { SectionTitle(tr("Saved deals", "Save ki hui deals"), action = tr("All", "Sab"), onAction = { nav.navigate(Routes.RADAR) }) }
                    items(ideas.take(6), key = { "i${it.id}" }) { i -> IdeaRow(i) { if (i.url.isNotBlank()) nav.navigate(Routes.wizard(0, i.url)) } }
                }
            } else if (mode == Mode.DATABASE) {
                val q = query.trim().lowercase()
                val hits = rows.filter { it.title.lowercase().contains(q) || it.sku.lowercase().contains(q) || it.brand.lowercase().contains(q) || it.bizCategory.lowercase().contains(q) }
                val ideaHits = ideas.filter { it.title.lowercase().contains(q) }
                item { SectionTitle(tr("${hits.size} products • ${ideaHits.size} saved deals", "${hits.size} products • ${ideaHits.size} saved deals")) }
                items(hits, key = { "p${it.id}" }) { p ->
                    ProductMini(p, p.sku + (if (p.bizCategory.isNotBlank()) " • ${p.bizCategory}" else ""), MaterialTheme.colorScheme.onSurfaceVariant) { nav.navigate(Routes.product(p.id)) }
                }
                items(ideaHits, key = { "ih${it.id}" }) { i -> IdeaRow(i) { if (i.url.isNotBlank()) nav.navigate(Routes.wizard(0, i.url)) } }
            } else {
                detected?.let { d -> item { Row(verticalAlignment = Alignment.CenterVertically) { Text(tr("Category: ", "Category: "), style = MaterialTheme.typography.labelLarge); Pill(d) } } }
                if (!busy && results.isEmpty()) item {
                    SCard { Text(tr("No matching products found on the scanned websites. Try a simpler word or open a website below.", "Scan ki gayi websites par matching product nahi mila. Asaan lafz try karein ya neeche website kholein."), style = MaterialTheme.typography.bodySmall) }
                }
                if (results.isNotEmpty()) item { Text(tr("${results.size} results • sorted by deal score", "${results.size} results • deal score ke hisab se"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(results, key = { "f${it.deal.url}" }) { f ->
                    FoundCard(f,
                        onList = { nav.navigate(Routes.wizard(0, f.deal.url)) },
                        onSave = { scope.launch { app.repo.saveIdea(f.deal); ctx.toast(tr0(s.uiLanguage, "Saved to deals", "Deals mein save ho gaya")) } },
                        onOpen = { ctx.openExternal(f.deal.url) })
                }
                if (otherSites.isNotEmpty() && !busy) {
                    item { SectionTitle(tr("Search on other websites", "Doosri websites par search")) }
                    item {
                        Wrap(gap = 8.dp) {
                            otherSites.forEach { site ->
                                OutlinedButton(onClick = { nav.navigate(Routes.browser(site.searchUrl.replace("{q}", URLEncoder.encode(query.trim(), "UTF-8")))) }) {
                                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(site.name)
                                }
                            }
                        }
                    }
                }
                if (notes.isNotEmpty()) item {
                    Text(tr("Some websites did not respond:", "Kuch websites ne jawab nahi diya:") + "\n" + notes.joinToString("\n"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun IdeaRow(i: IdeaEntity, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(i.imageUrl.ifBlank { null }, 52.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${money(i.price)} • ${i.site}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FoundCard(f: Found, onList: () -> Unit, onSave: () -> Unit, onOpen: () -> Unit) {
    val d = f.deal
    val scoreColor = when { f.score >= 60 -> Positive; f.score >= 35 -> Warning; else -> Negative }
    SCard(padding = 10.dp) {
        Row {
            Thumb(d.imageUrl.ifBlank { null }, 84.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(money(d.price), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (d.oldPrice != null && d.discountPct > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(money(d.oldPrice), style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp)); Text("-${d.discountPct}%", style = MaterialTheme.typography.labelSmall, color = Negative)
                    }
                }
                Text(d.site + (if (d.soldInfo.isNotBlank()) " • ${d.soldInfo}" else ""), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(scoreColor.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Text("${f.score}", color = scoreColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                Text(tr("score", "score"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(tr("Sell at", "Bechein"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(f.sell), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("Profit", "Profit"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(f.profit), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if ((f.profit ?: 0) > 0) Positive else Negative)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("Demand", "Demand"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (f.demandKnown) d.soldInfo else tr("No data", "Data nahi"), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onOpen) { Icon(Icons.Outlined.OpenInNew, "Open") }
            IconButton(onClick = onSave) { Icon(Icons.Outlined.BookmarkAdd, "Save") }
            TextButton(onClick = onList) { Text(tr("List this", "Listing banayein")) }
        }
    }
}

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en
