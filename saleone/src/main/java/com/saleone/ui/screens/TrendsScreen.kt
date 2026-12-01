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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.net.TrendItem
import com.saleone.core.net.Trends
import com.saleone.ui.FbTopBar
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.Wrap
import com.saleone.ui.switchTab
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object Watchlist {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("saleone_trends", Context.MODE_PRIVATE)
    fun load(ctx: Context): List<String> = prefs(ctx).getString("watch", "").orEmpty().split('\n').filter { it.isNotBlank() }
    fun save(ctx: Context, list: List<String>) = prefs(ctx).edit().putString("watch", list.distinctBy { it.lowercase() }.take(12).joinToString("\n")).apply()
}

private data class ResearchLink(val icon: ImageVector, val title: String, val sub: String, val color: Color, val open: (String) -> Unit)

/** TRENDS — Google Trends (Pakistan), Meta Ad Library and Marketplace research inside the app. */
@Composable
fun TrendsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var keyword by rememberSaveable { mutableStateOf("") }
    var watch by remember { mutableStateOf(Watchlist.load(ctx)) }
    var items by remember { mutableStateOf<List<Pair<TrendItem, String?>>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var productsOnly by rememberSaveable { mutableStateOf(false) }

    fun load() {
        loading = true; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { Trends.fetch("PK") }
            r.onSuccess { list ->
                val cats = app.repo.allCategories()
                items = list.sortedByDescending { it.trafficValue }.map { t ->
                    t to com.saleone.domain.CategoryIntelligence.detect(t.title, cats)?.let { m -> m.sub.ifBlank { m.parent } }
                }
            }.onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(Unit) { if (items.isEmpty()) load() }

    val city = app.settings.current.city
    val links = listOf(
        ResearchLink(Icons.AutoMirrored.Outlined.ShowChart, "Google Trends", tr("Search interest in Pakistan, last 3 months", "Pakistan mein search interest, 3 mahine"), Color(0xFF1A73E8)) { nav.navigate(Routes.browser(Trends.exploreUrl(it))) },
        ResearchLink(Icons.Outlined.Campaign, "FB Ads Library", tr("Who is running ads for it in Pakistan", "Pakistan mein kaun iske ads chala raha hai"), Color(0xFF1877F2)) { nav.navigate(Routes.adSpy(it)) },
        ResearchLink(Icons.Outlined.Storefront, "FB Marketplace", tr("Competitor prices near $city", "$city mein competitors ki prices"), Color(0xFF0866FF)) { nav.navigate(Routes.browser(Trends.marketplaceUrl(it, city))) },
        ResearchLink(Icons.Outlined.ShoppingBag, "Daraz", tr("Prices, reviews and sold count", "Prices, reviews aur kitne bike"), Color(0xFFF85606)) { nav.navigate(Routes.browser(Trends.darazUrl(it))) },
        ResearchLink(Icons.Outlined.TravelExplore, tr("Find suppliers", "Suppliers dhoondein"), tr("Search your supplier websites with deal score", "Apni supplier websites par deal score ke sath"), Positive) {
            app.pendingDiscover = it; nav.switchTab(Routes.DISCOVER)
        }
    )

    fun research(k: String) {
        keyword = k
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FbTopBar(title = tr("Trends", "Trends"), actions = listOf(Triple(Icons.Outlined.Refresh, "Refresh", { load() })))
        Column(Modifier.background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (keyword.isEmpty()) Text(tr("Research a product (e.g. air fryer)", "Product research karein (jaise air fryer)"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(keyword, { keyword = it }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { }),
                        modifier = Modifier.fillMaxWidth())
                }
                if (keyword.isNotEmpty()) {
                    IconButton(onClick = { watch = (watch + keyword.trim()); Watchlist.save(ctx, watch); watch = Watchlist.load(ctx) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Add, "Watch", Modifier.size(18.dp)) }
                    IconButton(onClick = { keyword = "" }, modifier = Modifier.size(32.dp)) { Icon(Icons.Outlined.Close, "Clear", Modifier.size(18.dp)) }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            if (keyword.isNotBlank()) {
                item { SectionTitle(tr("Research \"${keyword.trim()}\"", "\"${keyword.trim()}\" ki research")) }
                item {
                    SCard(padding = 0.dp) {
                        links.forEachIndexed { i, l ->
                            Row(Modifier.fillMaxWidth().clickable { l.open(keyword.trim()) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(l.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                    Icon(l.icon, null, tint = l.color, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(l.title, style = MaterialTheme.typography.titleSmall)
                                    Text(l.sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (i < links.lastIndex) androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
                item {
                    SCard {
                        Text(tr("How to read it", "Kaise samjhein"), style = MaterialTheme.typography.titleSmall)
                        Text(tr(
                            "Rising Google Trends line = more people searching. Many active ads in the Ads Library running for weeks = the product is selling for others. Few Marketplace listings + rising searches = your opportunity.",
                            "Google Trends ki line upar ja rahi ho = log zyada search kar rahe hain. Ads Library mein kai hafton se chalte ads = doosron ka ye product bik raha hai. Marketplace par kam listings + barhti search = aapka mauqa."
                        ), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { SectionTitle(tr("Season ideas to research", "Mausam ke hisab se research ideas"), action = tr("Saved FB ads", "Save kiye FB ads"), onAction = { nav.navigate(Routes.ADS) }) }
            item {
                Wrap(gap = 8.dp) {
                    com.saleone.core.net.Season.ideas().forEach { idea ->
                        androidx.compose.material3.AssistChip(onClick = { research(idea.keyword) }, label = { Text("${idea.keyword} • ${idea.why}") })
                    }
                }
            }
            item {
                SectionTitle(tr("My watchlist", "Meri watchlist"), action = if (watch.size >= 2) tr("Compare", "Compare") else null,
                    onAction = { nav.navigate(Routes.browser(Trends.compareUrl(watch))) })
            }
            item {
                if (watch.isEmpty()) Text(tr("Type a product above and tap + to watch it. Compare up to 5 on Google Trends.", "Upar product likh kar + dabayein. Google Trends par 5 tak compare karein."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Wrap(gap = 8.dp) {
                    watch.forEach { w ->
                        InputChip(selected = keyword.equals(w, true), onClick = { research(w) }, label = { Text(w) },
                            trailingIcon = { Icon(Icons.Outlined.Close, "Remove", Modifier.size(16.dp).clickable { watch = watch - w; Watchlist.save(ctx, watch) }) })
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Whatshot, null, tint = Negative, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Trending now in Pakistan", "Pakistan mein abhi trending"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { nav.navigate(Routes.browser(Trends.trendingShoppingUrl())) }) { Text(tr("Shopping 7 days", "Shopping 7 din")) }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !productsOnly, onClick = { productsOnly = false }, label = { Text(tr("All searches", "Saari searches")) })
                    FilterChip(selected = productsOnly, onClick = { productsOnly = true }, label = { Text(tr("Products only", "Sirf products")) })
                }
            }
            error?.let { e -> item { SCard { Text(tr("Could not load Google Trends: ", "Google Trends load nahi hua: ") + e, style = MaterialTheme.typography.bodySmall, color = Negative) } } }
            val shown = if (productsOnly) items.filter { it.second != null } else items
            if (!loading && error == null && shown.isEmpty()) item {
                Text(if (productsOnly) tr("No product searches are trending right now. Check the Shopping 7 days page.", "Abhi koi product search trending nahi. Shopping 7 din wala page dekhein.") else tr("Nothing loaded yet.", "Abhi kuch load nahi hua."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { "t" + it.first.title }) { (t, cat) ->
                SCard(onClick = { research(t.title) }, padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (t.picture.isNotBlank()) { Thumb(t.picture, 52.dp); Spacer(Modifier.width(10.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (t.newsTitle.isNotBlank()) Text(t.newsTitle + if (t.newsSource.isNotBlank()) " — ${t.newsSource}" else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (cat != null) { Spacer(Modifier.height(4.dp)); Pill(cat, Positive) }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(t.traffic.ifBlank { "—" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(tr("searches", "searches"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Text(tr("Source: Google Trends \"Trending now\" feed for Pakistan. Numbers are Google's own approximate search counts.", "Source: Google Trends \"Trending now\" (Pakistan). Numbers Google ke apne andaza searches hain."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

