package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.net.Deal
import com.saleone.core.net.DealResult
import com.saleone.core.net.DealScanner
import com.saleone.core.net.ExtractedProduct
import com.saleone.data.IdeaEntity
import com.saleone.data.Platform
import com.saleone.domain.TrendScore
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

@Composable
fun RadarScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val ideas by app.repo.ideas().collectAsState(initial = emptyList())
    var keyword by rememberSaveable { mutableStateOf("") }
    val enc = { s: String -> URLEncoder.encode(s.trim(), "UTF-8") }

    Screen(title = "Trend Radar", subtitle = "Sale, deals aur trending products", actions = {
        TextButton(onClick = { nav.navigate(Routes.SITES) }) { Text("Sites") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SCard {
                    Text("🔥 Deal Scanner", style = MaterialTheme.typography.titleMedium)
                    Text("Shopify stores (Japan Electronics, Bismillah…) ke saare products scan karke sab se zyada discount wale dikhata hai. Daraz par keyword se best-selling deals.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Gap(8.dp)
                    Field(keyword, { keyword = it }, "Keyword (optional, Daraz ke liye zaroori) — jaise: air fryer")
                    Gap(8.dp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sites.filter { it.enabled && it.platform != Platform.OTHER }) { s ->
                            Button(onClick = {
                                if (s.platform == Platform.DARAZ && keyword.isBlank()) ctx.toast("Daraz ke liye keyword likhein")
                                else nav.navigate(Routes.deals(s.id, keyword))
                            }) { Text(s.name) }
                        }
                    }
                }
            }
            item {
                SCard {
                    Text("🔎 Har jagah dekho", style = MaterialTheme.typography.titleMedium)
                    Text("Keyword likh kar har site / FB Marketplace par ek tap mein search karein — kya bik raha hai aur kis rate par.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Gap(8.dp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sites.filter { it.enabled && it.searchUrl.isNotBlank() }) { s ->
                            AssistChip(onClick = {
                                if (keyword.isBlank()) nav.navigate(Routes.browser(s.saleUrl.ifBlank { s.homeUrl }))
                                else nav.navigate(Routes.browser(s.searchUrl.replace("{q}", enc(keyword))))
                            }, label = { Text(s.name) })
                        }
                        item {
                            AssistChip(onClick = {
                                ctx.openExternal(if (keyword.isBlank()) "https://www.facebook.com/marketplace/" else "https://www.facebook.com/marketplace/search/?query=" + enc(keyword))
                            }, label = { Text("FB Marketplace ↗") })
                        }
                        item {
                            AssistChip(onClick = {
                                ctx.openExternal("https://www.facebook.com/ads/library/?active_status=active&ad_type=all&country=PK&q=" + enc(keyword.ifBlank { "sale" }))
                            }, label = { Text("FB Ad Library ↗") })
                        }
                    }
                }
            }
            item {
                SectionTitle("Sale pages")
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sites.filter { it.enabled }) { s ->
                        OutlinedButton(onClick = { nav.navigate(Routes.browser(s.saleUrl.ifBlank { s.homeUrl })) }) { Text(s.name) }
                    }
                }
            }
            item { SectionTitle("⭐ Idea board (${ideas.size})") }
            if (ideas.isEmpty()) {
                item {
                    SCard {
                        Text("Koi idea nahi.", style = MaterialTheme.typography.bodyMedium)
                        Text("Browser mein kisi product par \"⭐ Idea\" dabayein ya Deal Scanner se save karein. Score: discount + kitna bika + kitni sites par hai.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val scored = ideas.map { it to TrendScore.score(it.price, it.oldPrice, it.soldInfo, app.repo.crossSiteMatches(it, ideas), it.starred) }
                .sortedByDescending { it.second }
            items(scored, key = { it.first.id }) { (idea, score) ->
                IdeaCard(idea, score,
                    onOpen = { if (idea.url.isNotBlank()) nav.navigate(Routes.browser(idea.url)) },
                    onStar = { scope.launch { app.repo.saveIdea(idea.copy(starred = !idea.starred)) } },
                    onMake = {
                        if (idea.productId != null) nav.navigate(Routes.product(idea.productId))
                        else {
                            app.pendingDraft = ExtractedProduct(title = idea.title, pricePaisa = idea.price, images = listOfNotNull(idea.imageUrl.ifBlank { null }),
                                sourceWebsite = idea.site, originalUrl = idea.url)
                            nav.navigate(Routes.edit(draft = true))
                        }
                    },
                    onDelete = { scope.launch { app.repo.deleteIdea(idea) } })
            }
        }
    }
}

@Composable
private fun IdeaCard(i: IdeaEntity, score: Int, onOpen: () -> Unit, onStar: () -> Unit, onMake: () -> Unit, onDelete: () -> Unit) {
    SCard(onClick = onOpen, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(i.imageUrl.ifBlank { null }, 64.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(money(i.price), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    val d = TrendScore.discountPct(i.price, i.oldPrice)
                    if (d > 0) Pill("-$d%", Warning)
                    if (i.soldInfo.isNotBlank()) Pill(i.soldInfo, Positive)
                }
                Text(i.site, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("🔥 $score", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = if (score >= 50) Negative else if (score >= 25) Warning else MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onStar) { Text(if (i.starred) "★" else "☆") }
            }
        }
        Row {
            TextButton(onClick = onMake) { Text(if (i.productId != null) "Product kholo" else "Product banao") }
            TextButton(onClick = onDelete) { Text("Delete", color = Negative) }
        }
    }
}

@Composable
fun DealsScreen(nav: NavHostController, siteId: Long, query: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("Deals") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var deals by remember { mutableStateOf<List<Deal>>(emptyList()) }
    var minDisc by rememberSaveable { mutableStateOf(0) }
    var page by remember { mutableStateOf(1) }

    fun load(p: Int) {
        loading = true; error = null
        scope.launch {
            val site = app.repo.site(siteId)
            if (site == null) { loading = false; error = "Site nahi mili"; return@launch }
            title = site.name
            val r = withContext(Dispatchers.IO) {
                when (site.platform) {
                    Platform.SHOPIFY -> DealScanner.scanShopify(site.homeUrl, site.name, query = query)
                    Platform.DARAZ -> DealScanner.scanDaraz(query, p)
                    else -> DealResult.Error("Is site ka scanner nahi — browser mein kholein.")
                }
            }
            loading = false
            when (r) {
                is DealResult.Ok -> { deals = if (p > 1) deals + r.deals else r.deals; note = r.note }
                is DealResult.Error -> error = r.message
            }
        }
    }
    LaunchedEffect(siteId, query) { load(1) }

    val shown = deals.filter { it.discountPct >= minDisc }
    Screen(title = title, subtitle = if (query.isNotBlank()) "\"$query\"" else note, onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0, 10, 20, 30, 40)) { d ->
                        FilterChip(selected = minDisc == d, onClick = { minDisc = d }, label = { Text(if (d == 0) "Sab" else "$d%+ off") })
                    }
                }
            }
            if (loading && deals.isEmpty()) item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                    CircularProgressIndicator(); Text("  Products scan ho rahe hain…")
                }
            }
            error?.let { msg ->
                item {
                    SCard {
                        Text(msg, color = Negative)
                        TextButton(onClick = {
                            scope.launch {
                                val site = app.repo.site(siteId) ?: return@launch
                                val u = if (query.isNotBlank() && site.searchUrl.isNotBlank()) site.searchUrl.replace("{q}", URLEncoder.encode(query, "UTF-8")) else site.saleUrl.ifBlank { site.homeUrl }
                                nav.navigate(Routes.browser(u))
                            }
                        }) { Text("Browser mein kholo →") }
                    }
                }
            }
            if (!loading && error == null) item {
                Text("${shown.size} deals • sab se zyada discount upar", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown.distinctBy { it.url }.take(300), key = { it.url }) { d ->
                DealCard(d,
                    onOpen = { nav.navigate(Routes.browser(d.url)) },
                    onIdea = { scope.launch { app.repo.saveIdea(d); ctx.toast("Idea save ⭐") } },
                    onProduct = {
                        app.pendingDraft = ExtractedProduct(title = d.title, brand = d.brand.ifBlank { null }, pricePaisa = d.price,
                            images = listOfNotNull(d.imageUrl.ifBlank { null }), sourceWebsite = d.site, originalUrl = d.url)
                        nav.navigate(Routes.edit(draft = true))
                    })
            }
            if (!loading && deals.isNotEmpty() && query.isNotBlank() && error == null) item {
                OutlinedButton(onClick = { page += 1; load(page) }, modifier = Modifier.fillMaxWidth()) { Text("Aur load karo") }
            }
        }
    }
}

@Composable
private fun DealCard(d: Deal, onOpen: () -> Unit, onIdea: () -> Unit, onProduct: () -> Unit) {
    SCard(onClick = onOpen, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(d.imageUrl.ifBlank { null }, 72.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(money(d.price), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    if (d.oldPrice != null) Text(money(d.oldPrice), style = MaterialTheme.typography.bodySmall, textDecoration = TextDecoration.LineThrough,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.discountPct > 0) Pill("-${d.discountPct}%", Warning)
                    if (d.soldInfo.isNotBlank()) Pill(d.soldInfo, Positive)
                    if (d.brand.isNotBlank()) Pill(d.brand, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row {
            TextButton(onClick = onIdea) { Text("⭐ Idea") }
            TextButton(onClick = onProduct) { Text("📥 Product banao") }
        }
    }
}
