package com.saleone.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.core.Dates
import com.saleone.core.net.AdLibraryPage
import com.saleone.core.net.Trends
import com.saleone.data.AdEntity
import com.saleone.data.IntelItem
import com.saleone.domain.Library
import com.saleone.domain.LibraryGroup
import com.saleone.domain.PriceTrend
import com.saleone.domain.SeoReport
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.Wrap
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

// ------------------------------------------------------------------ Product library
@Composable
fun LibraryScreen(nav: NavHostController) {
    val app = LocalApp.current
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    var groups by remember { mutableStateOf<List<LibraryGroup>?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("signal") }
    var cat by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        groups = withContext(Dispatchers.Default) { Library.build(app.intel.allActive(), app.db.ads().all()) }
    }
    val all = groups
    val cats = remember(all) { all.orEmpty().map { it.category }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(10).map { it.key } }
    val shown = remember(all, q, sort, cat) {
        all.orEmpty().filter { g -> (cat.isBlank() || g.category == cat) && (q.isBlank() || g.title.contains(q, true) || g.model.contains(q, true) || g.brand.contains(q, true)) }
            .let { l ->
                when (sort) {
                    "drop" -> l.filter { it.changeBp < 0 }.sortedBy { it.changeBp }
                    "discount" -> l.sortedByDescending { it.maxDiscount }
                    "stores" -> l.sortedByDescending { it.stores }
                    "cheap" -> l.sortedBy { it.low?.price ?: Long.MAX_VALUE }
                    else -> l
                }
            }.take(300)
    }

    Screen(title = tr("Product library", "Product library"), subtitle = tr("Every product from tracked stores, grouped by model", "Track kiye stores ke saare products, model ke hisab se"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text(tr("Search product, brand or model", "Product, brand ya model")) })
            }
            item {
                Wrap(gap = 8.dp) {
                    listOf("signal" to tr("Top signals", "Top signals"), "drop" to tr("Price drops", "Price kam hui"), "discount" to tr("Biggest discount", "Sab se zyada discount"),
                        "stores" to tr("Most stores", "Zyada stores"), "cheap" to tr("Cheapest", "Sab se sasta")).forEach { (k, l) ->
                        FilterChip(selected = sort == k, onClick = { sort = k }, label = { Text(l) })
                    }
                }
            }
            if (cats.isNotEmpty()) item {
                Wrap(gap = 6.dp) {
                    FilterChip(selected = cat.isBlank(), onClick = { cat = "" }, label = { Text(tr("All", "Sab")) })
                    cats.forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, maxLines = 1) }) }
                }
            }
            if (all == null) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Text("  " + tr("Building library…", "Library ban rahi hai…")) } }
            else if (all.isEmpty()) item {
                SCard {
                    Text(tr("Library is empty", "Library khali hai"), style = MaterialTheme.typography.titleSmall)
                    Text(tr("Sync competitor stores first (Competitor intel → Stores). Their whole public catalogue comes into the library.", "Pehle competitor stores sync karein (Competitor intel → Stores). Un ka poora public catalogue library mein aa jayega."), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { nav.navigate(Routes.INTEL) }) { Text(tr("Open Competitor intel", "Competitor intel kholein")) }
                }
            } else item { Text(tr("${all.size} products • showing ${shown.size}", "${all.size} products • ${shown.size} dikh rahe"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(shown, key = { it.key }) { g -> LibraryRow(g, names) { nav.navigate(Routes.libraryItem(g.key)) } }
        }
    }
}

@Composable
private fun LibraryRow(g: LibraryGroup, names: Map<Long, String>, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(g.image.ifBlank { null }, 60.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(g.model.ifBlank { null }, "${g.stores} store(s)", "${g.inStock} in stock").joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (g.why.isNotEmpty()) Text(g.why.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = LocalSaleTheme.current.line)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(g.low?.price), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                g.low?.let { Text(names[it.siteId].orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                if (g.changeBp != 0L) Text((if (g.changeBp < 0) "▼ " else "▲ ") + "%.1f%%".format(kotlin.math.abs(g.changeBp) / 100.0),
                    style = MaterialTheme.typography.labelSmall, color = if (g.changeBp < 0) Positive else Negative)
            }
        }
    }
}

@Composable
fun LibraryItemScreen(nav: NavHostController, key: String) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    var group by remember { mutableStateOf<LibraryGroup?>(null) }
    var trend by remember { mutableStateOf<PriceTrend?>(null) }
    var seo by remember { mutableStateOf<SeoReport?>(null) }
    var seoBusy by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<IntelItem?>(null) }
    LaunchedEffect(key) {
        val items = if (key.startsWith("id")) listOfNotNull(app.db.intel().get(key.drop(2).toLongOrNull() ?: -1)) else app.intel.search(key).filter { it.modelKey.split(' ').contains(key) }
        if (items.isEmpty()) return@LaunchedEffect
        val g = Library.group(key, items, app.db.ads().all())
        group = g
        trend = Library.trend(app.intel.prices(g.offers.map { it.id }))
    }
    val g = group
    Screen(title = g?.brand?.ifBlank { null } ?: tr("Product", "Product"), subtitle = g?.model, onBack = { nav.popBackStack() }) { pad ->
        if (g == null) { Column(Modifier.padding(pad).padding(24.dp)) { CircularProgressIndicator() }; return@Screen }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SCard {
                    Row {
                        Thumb(g.image.ifBlank { null }, 96.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.title, style = MaterialTheme.typography.titleMedium)
                            if (g.sku.isNotBlank()) Text("SKU ${g.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(g.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Row { Pill("${g.stores} stores"); Spacer(Modifier.width(4.dp)); Pill("${g.inStock} in stock", Positive) }
                        }
                    }
                    if (g.why.isNotEmpty()) Text(g.why.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = LocalSaleTheme.current.line, modifier = Modifier.padding(top = 6.dp))
                }
            }
            item { MatrixCard(g, names, s, onOpen = { open = it }) { nav.navigate(Routes.wizard(0, it)) } }
            item {
                val t = trend
                SCard {
                    SectionTitle(tr("Price history (cheapest store)", "Price history (sab se sasta store)"))
                    if (t == null || t.points.size < 2) Text(tr("History builds up with every sync.", "Har sync ke sath history banti hai."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        PriceChart(t)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Column(Modifier.weight(1f)) { Text(tr("High", "Sab se zyada"), style = MaterialTheme.typography.labelSmall); Text(money(t.high?.price), color = Negative, fontWeight = FontWeight.Bold); Text(Dates.format(t.high?.at), style = MaterialTheme.typography.labelSmall) }
                            Column(Modifier.weight(1f)) { Text(tr("Low", "Sab se kam"), style = MaterialTheme.typography.labelSmall); Text(money(t.low?.price), color = Positive, fontWeight = FontWeight.Bold); Text(Dates.format(t.low?.at), style = MaterialTheme.typography.labelSmall) }
                            Column(Modifier.weight(1f)) { Text("30 " + tr("days", "din"), style = MaterialTheme.typography.labelSmall); Text(t.change30Bp?.let { "%+.1f%%".format(it / 100.0) } ?: "—", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            item {
                SCard {
                    SectionTitle(tr("Research", "Research"))
                    Wrap(gap = 8.dp) {
                        OutlinedButton(onClick = { nav.navigate(Routes.browser(Trends.exploreUrl(g.keyword))) }) { Text("Google Trends") }
                        OutlinedButton(onClick = { nav.navigate(Routes.adSpy(g.keyword)) }) { Text("FB Ads Library") }
                        OutlinedButton(onClick = { nav.navigate(Routes.browser(Trends.marketplaceUrl(g.keyword, s.city))) }) { Text("FB Marketplace") }
                    }
                    Spacer(Modifier.height(6.dp))
                    val r = seo
                    if (r == null) Button(onClick = {
                        seoBusy = true
                        scope.launch { seo = withContext(Dispatchers.IO) { Library.seo(g.keyword, g.brand) }; seoBusy = false }
                    }, enabled = !seoBusy) { Text(if (seoBusy) tr("Checking Google…", "Google check ho raha hai…") else tr("SEO: what people search", "SEO: log kya search karte hain")) }
                    else SeoBlock(r)
                }
            }
        }
    }
    open?.let { ItemDialog(nav, it, names[it.siteId].orEmpty()) { open = null } }
}

@Composable
private fun SeoBlock(r: SeoReport) {
    val ctx = LocalContext.current
    Text(tr("Keyword: ", "Keyword: ") + r.keyword, style = MaterialTheme.typography.titleSmall)
    Text(tr("Title idea: ", "Title idea: ") + r.titleIdea, style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(4.dp))
    Text(tr("Shows in Google while typing:", "Typing ke dauran Google mein:"), style = MaterialTheme.typography.labelMedium)
    r.visibility.forEach { (typed, pos) -> Text("\"$typed\" → " + if (pos > 0) "#$pos" else tr("not shown", "nahi dikha"), style = MaterialTheme.typography.labelSmall, color = if (pos > 0) Positive else MaterialTheme.colorScheme.onSurfaceVariant) }
    if (r.related.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(tr("People also search:", "Log ye bhi search karte hain:"), style = MaterialTheme.typography.labelMedium)
        Wrap(gap = 6.dp) { r.related.forEach { Pill(it) } }
    }
    Spacer(Modifier.height(4.dp))
    Wrap(gap = 6.dp) { r.links.forEach { (n, u) -> TextButton(onClick = { ctx.openExternal(u) }) { Text(n) } } }
}

@Composable
private fun PriceChart(t: PriceTrend) {
    val line = MaterialTheme.colorScheme.primary
    val gold = LocalSaleTheme.current.line
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val pts = t.points
        val min = pts.minOf { it.price }.toFloat(); val max = pts.maxOf { it.price }.toFloat()
        val span = (max - min).coerceAtLeast(1f)
        val t0 = pts.first().at.toFloat(); val t1 = pts.last().at.toFloat(); val ts = (t1 - t0).coerceAtLeast(1f)
        fun pos(i: Int) = Offset((pts[i].at - t0) / ts * size.width, size.height - ((pts[i].price - min) / span) * size.height * 0.85f - size.height * 0.07f)
        val path = Path().apply { moveTo(pos(0).x, pos(0).y); for (i in 1 until pts.size) lineTo(pos(i).x, pos(i).y) }
        drawPath(path, line, style = Stroke(width = 5f))
        pts.indices.forEach { i -> drawCircle(if (pts[i] == t.low || pts[i] == t.high) gold else line, 6f, pos(i)) }
    }
}

// ------------------------------------------------------------------ Ad Spy
private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { c -> evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) } }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdSpyScreen(nav: NavHostController, query: String) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    val ur = com.saleone.ui.LocalLang.current == "UR"
    fun t(en: String, u: String) = if (ur) u else en
    var status by remember { mutableStateOf(t("Scroll through the ads, then tap Save ads. The first time Facebook may ask you to log in.", "Ads scroll karein phir Save ads dabayein. Pehli dafa Facebook login maang sakta hai.")) }
    var busy by remember { mutableStateOf(false) }
    val saved by app.intel.ads().collectAsState(initial = emptyList())
    BackHandler(enabled = web?.canGoBack() == true) { web?.goBack() }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }

    Screen(title = "FB Ads: $query", subtitle = tr("Meta Ad Library • Pakistan • active ads", "Meta Ad Library • Pakistan • active ads"), onBack = { nav.popBackStack() }, actions = {
        TextButton(onClick = { nav.navigate(Routes.ADS) }) { Icon(Icons.Outlined.Bookmarks, null, Modifier.size(18.dp)); Text(" ${saved.size}") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            AndroidView(factory = { c ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(c).apply {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true; settings.useWideViewPort = true
                    webChromeClient = object : WebChromeClient() { override fun onProgressChanged(v: WebView?, p: Int) { progress = p } }
                    webViewClient = WebViewClient()
                    loadUrl(Trends.adLibraryUrl(query.ifBlank { "air fryer" }))
                    web = this
                }
            }, modifier = Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                Button(onClick = {
                    val w = web ?: return@Button
                    busy = true
                    scope.launch {
                        val list = AdLibraryPage.parse(w.eval(AdLibraryPage.CAPTURE_JS))
                        val n = if (list.isEmpty()) -1 else app.intel.saveAds(query, list)
                        status = when {
                            n < 0 -> t("No ads found on screen yet — let the page load and scroll a little.", "Screen par ads nahi mile — page load hone dein aur thora scroll karein.")
                            n == 0 -> t("These ads are already saved. Scroll down for more.", "Ye ads pehle se save hain. Mazeed ke liye neeche scroll karein.")
                            else -> t("$n new ad(s) saved. Older-running ads = products that sell.", "$n naye ads save. Zyada din chalne wale ads = bikne wale products.")
                        }
                        delay(300); busy = false
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CenterFocusStrong, null); Spacer(Modifier.width(8.dp)); Text(tr("Save ads on screen", "Screen ke ads save karein"))
                }
            }
        }
    }
}

@Composable
fun SavedAdsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val ads by app.intel.ads().collectAsState(initial = emptyList())
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    var sort by rememberSaveable { mutableStateOf("days") }
    val shown = when (sort) { "new" -> ads.sortedByDescending { it.capturedAt }; "match" -> ads.sortedByDescending { if (it.matchedItemId != null) 1 else 0 }; "star" -> ads.filter { it.starred }; else -> ads.sortedByDescending { it.daysRunning } }
    Screen(title = tr("Saved FB ads", "Save kiye FB ads"), subtitle = tr("${ads.size} ads • long-running = winning product", "${ads.size} ads • zyada din = bikne wala product"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Wrap(gap = 8.dp) {
                    listOf("days" to tr("Running longest", "Sab se purane"), "match" to tr("Matched to a store", "Store se match"), "star" to tr("Starred", "Star"), "new" to tr("Newest", "Naye")).forEach { (k, l) ->
                        FilterChip(selected = sort == k, onClick = { sort = k }, label = { Text(l) })
                    }
                }
            }
            if (ads.isEmpty()) item {
                SCard {
                    Text(tr("No saved ads", "Koi ad save nahi"), style = MaterialTheme.typography.titleSmall)
                    Text(tr("Trends → type a product → FB Ads Library → scroll → Save ads.", "Trends → product likhein → FB Ads Library → scroll → Save ads."), style = MaterialTheme.typography.bodySmall)
                }
            }
            items(shown, key = { it.id }) { a -> AdCard(nav, a, names) { ctx.openExternal(AdLibraryPage.adUrl(a.libraryId)) } }
        }
    }
}

@Composable
private fun AdCard(nav: NavHostController, a: AdEntity, names: Map<Long, String>, onOpen: () -> Unit) {
    val app = LocalApp.current
    var more by remember { mutableStateOf(false) }
    var match by remember(a.matchedItemId) { mutableStateOf<IntelItem?>(null) }
    LaunchedEffect(a.matchedItemId) { match = a.matchedItemId?.let { app.db.intel().get(it) } }
    SCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.page.ifBlank { a.query }, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(if (a.started.isNotBlank()) tr("Started ${a.started}", "Shuru ${a.started}") else "ID ${a.libraryId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Pill(tr("${a.daysRunning} days", "${a.daysRunning} din"), when { a.daysRunning >= 14 -> Positive; a.daysRunning >= 7 -> LocalSaleTheme.current.line; else -> MaterialTheme.colorScheme.onSurfaceVariant })
            IconButton(onClick = { app.scope.launch { app.intel.updateAd(a.copy(starred = !a.starred)) } }) {
                Icon(if (a.starred) Icons.Outlined.Star else Icons.Outlined.StarBorder, null, tint = if (a.starred) LocalSaleTheme.current.line else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (a.imageUrl.isNotBlank()) {
            AsyncImage(a.imageUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp)).background(Color.White))
            Spacer(Modifier.height(6.dp))
        }
        Text(a.text, style = MaterialTheme.typography.bodySmall, maxLines = if (more) 30 else 4, overflow = TextOverflow.Ellipsis)
        TextButton(onClick = { more = !more }) { Text(if (more) tr("Less", "Kam") else tr("More", "Mazeed")) }
        match?.let { m ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Positive.copy(alpha = 0.08f)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Same model at ${names[m.siteId].orEmpty()}", "Yahi model ${names[m.siteId].orEmpty()} par"), style = MaterialTheme.typography.labelMedium)
                    Text(money(m.price), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { nav.navigate(Routes.wizard(0, m.url)) }) { Text(tr("List this", "List karein")) }
            }
        }
        Row {
            TextButton(onClick = onOpen) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp)); Text(" " + tr("Open ad", "Ad kholein")) }
            TextButton(onClick = { nav.navigate(Routes.TRENDS) }) { Text(tr("Research", "Research")) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { app.scope.launch { app.intel.deleteAd(a) } }) { Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

