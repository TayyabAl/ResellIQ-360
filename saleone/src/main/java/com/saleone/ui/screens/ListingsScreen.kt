package com.saleone.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.data.AppSettings
import com.saleone.data.LeadStatus
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.ui.BrandLogo
import com.saleone.ui.EmptyState
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.Wordmark
import com.saleone.ui.money
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.tr
import java.util.Locale

enum class Stage(val en: String, val ur: String) {
    DRAFT("Draft", "Draft"), READY("Ready", "Tayyar"), LIVE("Live", "Live"), SOLD("Sold", "Bik gaya")
}

fun stageOf(p: ProductRow): Stage = when (p.status) {
    ProductStatus.LISTED -> Stage.LIVE
    ProductStatus.SOLD_OUT -> Stage.SOLD
    else -> if (p.myPrice != null && Insights.imageCount(p) > 0 && p.title.isNotBlank()) Stage.READY else Stage.DRAFT
}

@Composable
fun stageColor(s: Stage): Color = when (s) {
    Stage.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
    Stage.READY -> Warning
    Stage.LIVE -> Positive
    Stage.SOLD -> MaterialTheme.colorScheme.primary
}

/** Home: the listing board (Draft → Ready → Live → Sold), Marketplace-style grid. */
@Composable
fun ListingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    val unread by app.repo.unreadAlerts().collectAsState(initial = 0)
    var stage by rememberSaveable { mutableStateOf<String?>(null) }
    var attention by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    val active = remember(rows) { rows.filter { it.status != ProductStatus.ARCHIVED } }
    val counts = remember(active) { Stage.values().associateWith { st -> active.count { stageOf(it) == st } } }
    val stale = remember(active, s) { active.filter { Insights.isStale(it, s) } }
    val loss = remember(active, s) { active.filter { Insights.lossRisk(it, s) } }
    val now = System.currentTimeMillis()
    val dueLeads = leads.count { it.status in LeadStatus.open && (it.followUpAt ?: Long.MAX_VALUE) <= now }

    val shown = active.filter { p ->
        (stage == null || stageOf(p).name == stage) &&
            when (attention) { "stale" -> p in stale; "loss" -> p in loss; else -> true } &&
            (query.isBlank() || p.title.lowercase(Locale.ROOT).contains(query.lowercase(Locale.ROOT)) || p.sku.contains(query, true))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate(Routes.wizard()) },
                icon = { Icon(Icons.Outlined.Add, null) }, text = { Text(tr("New listing", "Nayi listing"), fontWeight = FontWeight.SemiBold) },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { pad ->
        LazyVerticalGrid(
            GridCells.Fixed(2),
            Modifier.fillMaxSize().padding(pad).statusBarsPadding(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(span = { GridItemSpan(2) }) {
                Column(Modifier.animateContentSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        BrandLogo(36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Wordmark(MaterialTheme.colorScheme.onBackground, accent = MaterialTheme.colorScheme.primary)
                            Text(s.businessName.takeIf { it != "Sale One" } ?: tr("Marketplace listings", "Marketplace listings"),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                            Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, "Search")
                        }
                        IconButton(onClick = { nav.navigate(Routes.ALERTS) }) {
                            BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                                Icon(Icons.Outlined.Notifications, "Alerts")
                            }
                        }
                    }
                    if (searching) {
                        OutlinedTextField(query, { query = it }, placeholder = { Text(tr("Search listings", "Listings search karein")) }, singleLine = true,
                            leadingIcon = { Icon(Icons.Outlined.Search, null) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                }
            }
            // Stage board
            item(span = { GridItemSpan(2) }) {
                StageBoard(counts, stage) { stage = if (stage == it) null else it }
            }
            // Attention strip
            if (stale.isNotEmpty() || loss.isNotEmpty() || dueLeads > 0) {
                item(span = { GridItemSpan(2) }) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (loss.isNotEmpty()) item {
                            AttentionChip(Icons.Outlined.TrendingDown, tr("${loss.size} losing money", "${loss.size} mein nuksan"), Negative, attention == "loss") {
                                attention = if (attention == "loss") null else "loss"
                            }
                        }
                        if (stale.isNotEmpty()) item {
                            AttentionChip(Icons.Outlined.Update, tr("${stale.size} need repost", "${stale.size} repost karein"), Warning, attention == "stale") {
                                attention = if (attention == "stale") null else "stale"
                            }
                        }
                        if (dueLeads > 0) item {
                            AttentionChip(Icons.Outlined.Schedule, tr("$dueLeads follow-ups due", "$dueLeads follow-up baqi"), MaterialTheme.colorScheme.primary, false) {
                                app.pendingSalesTab = 0; nav.navigate(Routes.ORDERS)
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    if (active.isEmpty()) EmptyState("", tr("Create your first listing", "Pehli listing banayein"),
                        tr("Paste a product link — Sale One prepares photos, price and the Facebook text for you.",
                            "Product ka link paste karein — Sale One photos, price aur Facebook text tayyar kar dega."))
                    else EmptyState("", tr("Nothing here", "Yahan kuch nahi"), tr("Try another stage or search.", "Koi aur stage ya search try karein."))
                }
            }
            items(shown, key = { it.id }) { p ->
                ListingCard(p, s) {
                    if (stageOf(p) == Stage.DRAFT) nav.navigate(Routes.wizard(p.id)) else nav.navigate(Routes.product(p.id))
                }
            }
        }
    }
}

@Composable
private fun StageBoard(counts: Map<Stage, Int>, selected: String?, onPick: (String) -> Unit) {
    val t = LocalSaleTheme.current
    Row(
        Modifier.fillMaxWidth()
            .shadow(if (t.dark) 0.dp else 6.dp, RoundedCornerShape(22.dp), ambientColor = t.primary.copy(alpha = 0.15f), spotColor = t.primary.copy(alpha = 0.2f))
            .clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Stage.values().forEach { st ->
            val sel = selected == st.name
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onPick(st.name) }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("${counts[st] ?: 0}", style = MaterialTheme.typography.headlineSmall,
                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!sel) Box(Modifier.size(6.dp).clip(CircleShape).background(stageColor(st)))
                    if (!sel) Spacer(Modifier.width(4.dp))
                    Text(tr(st.en, st.ur), style = MaterialTheme.typography.labelSmall,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AttentionChip(icon: ImageVector, text: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) color else color.copy(alpha = 0.12f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (selected) Color.White else color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (selected) Color.White else color, style = MaterialTheme.typography.labelMedium)
    }
}

/** Marketplace-style product card. */
@Composable
fun ListingCard(p: ProductRow, s: AppSettings, onClick: () -> Unit) {
    val t = LocalSaleTheme.current
    val st = stageOf(p)
    val stale = Insights.isStale(p, s)
    val loss = Insights.lossRisk(p, s)
    val days = p.listedAt?.let { ((System.currentTimeMillis() - it) / Insights.DAY).toInt() }
    Column(Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .shadow(if (t.dark) 0.dp else 4.dp, RoundedCornerShape(18.dp), ambientColor = t.primary.copy(alpha = 0.12f), spotColor = t.primary.copy(alpha = 0.18f))
                .clip(RoundedCornerShape(18.dp)).background(Color.White)
        ) {
            val img = p.mainImage
            if (img != null) AsyncImage(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Outlined.Inventory2, null, tint = Color(0xFFB0B8C6), modifier = Modifier.align(Alignment.Center).size(40.dp))
            Row(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                StageTag(tr(st.en, st.ur), stageColor(st))
            }
            if (loss) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { StageTag("Loss", Negative) }
            else if (stale) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { StageTag("Repost", Warning) }
        }
        Spacer(Modifier.height(8.dp))
        Text(p.myPrice?.let { money(it) } ?: tr("Set price", "Price lagayein"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = if (p.myPrice == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        Text(p.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Text(p.sku, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (days != null && st == Stage.LIVE) Text("${days}d", style = MaterialTheme.typography.labelSmall, color = if (stale) Warning else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StageTag(text: String, color: Color) {
    Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 3.dp))
}
