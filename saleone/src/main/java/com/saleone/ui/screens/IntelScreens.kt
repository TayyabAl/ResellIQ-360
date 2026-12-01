package com.saleone.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Dates
import com.saleone.data.IntelEvent
import com.saleone.data.IntelItem
import com.saleone.data.IntelKind
import com.saleone.data.Platform
import com.saleone.data.SiteEntity
import com.saleone.data.SiteRole
import com.saleone.domain.Library
import com.saleone.domain.LibraryGroup
import com.saleone.domain.PricingEngine
import com.saleone.ui.LocalApp
import com.saleone.ui.LocalLang
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.launch

/** Global, survives leaving the screen: store id → sync status text. */
private val syncStatus = mutableStateMapOf<Long, String>()

@Composable
fun IntelScreen(nav: NavHostController) {
    val app = LocalApp.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    var open by remember { mutableStateOf<IntelItem?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tab) { if (tab == 0) app.intel.markRead() }

    Screen(title = tr("Competitor intel", "Competitor intel"), subtitle = tr("Prices, stock and new products of tracked stores", "Track kiye stores ki prices, stock aur naye products"), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                listOf(tr("Radar", "Radar"), tr("Price matrix", "Price matrix"), tr("Watchlist", "Watchlist"), tr("Stores", "Stores")).forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            when (tab) {
                0 -> RadarTab(names) { id -> scope.launch { open = app.db.intel().get(id) } }
                1 -> MatrixTab(nav, names) { open = it }
                2 -> WatchTab(names) { open = it }
                else -> StoresTab(sites)
            }
        }
    }
    open?.let { item -> ItemDialog(nav, item, names[item.siteId].orEmpty()) { open = null } }
}

@Composable
private fun RadarTab(names: Map<Long, String>, onOpen: (Long) -> Unit) {
    val app = LocalApp.current
    val events by app.intel.events(300).collectAsState(initial = emptyList())
    var kindF by rememberSaveable { mutableStateOf("ALL") }
    val ur = LocalLang.current == "UR"
    val shown = events.filter { kindF == "ALL" || it.kind == kindF || (kindF == "STOCK" && (it.kind == IntelKind.OUT || it.kind == IntelKind.BACK)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            com.saleone.ui.Wrap(gap = 8.dp) {
                listOf("ALL" to tr("All", "Sab"), IntelKind.PRICE_DOWN to tr("Price down", "Price kam"), IntelKind.PRICE_UP to tr("Price up", "Price zyada"),
                    IntelKind.NEW to tr("New", "Naye"), IntelKind.SALE to tr("Sale", "Sale"), "STOCK" to tr("Stock", "Stock")).forEach { (k, l) ->
                    FilterChip(selected = kindF == k, onClick = { kindF = k }, label = { Text(l) })
                }
            }
        }
        if (events.isEmpty()) item {
            SCard {
                Text(tr("No changes yet", "Abhi koi tabdeeli nahi"), style = MaterialTheme.typography.titleSmall)
                Text(tr("Open the Stores tab and tap Sync. After the first sync, every price change, new product, sale and stock change shows here and on your phone (for watched items).",
                    "Stores tab kholein aur Sync dabayein. Pehli sync ke baad har price ki tabdeeli, naya product, sale aur stock yahan aayega (watch kiye items ka notification bhi)."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(shown, key = { it.id }) { e -> EventRow(e, names[e.siteId].orEmpty(), ur) { onOpen(e.itemId) } }
    }
}

@Composable
private fun EventRow(e: IntelEvent, store: String, ur: Boolean, onClick: () -> Unit) {
    val color = when (e.kind) { IntelKind.PRICE_DOWN, IntelKind.SALE, IntelKind.BACK -> Positive; IntelKind.PRICE_UP, IntelKind.OUT, IntelKind.REMOVED -> Negative; else -> MaterialTheme.colorScheme.primary }
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$store • ${if (ur) IntelKind.labelUr(e.kind) else IntelKind.label(e.kind)} • ${Dates.formatDateTime(e.at)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (e.oldValue != null && (e.kind == IntelKind.PRICE_DOWN || e.kind == IntelKind.PRICE_UP || e.kind == IntelKind.SALE))
                    Text(money(e.oldValue), style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (e.newValue != null) Text(money(e.newValue), style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MatrixTab(nav: NavHostController, names: Map<Long, String>, onOpen: (IntelItem) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var groups by remember { mutableStateOf<List<LibraryGroup>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    fun run() { scope.launch { val ads = app.db.ads().all(); groups = Library.build(app.intel.search(q), ads); searched = true } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text(tr("Model number or product (e.g. WF-2542, air fryer)", "Model number ya product (jaise WF-2542, air fryer)")) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { run() }))
        }
        if (searched && groups.isEmpty()) item { Text(tr("Nothing found in synced stores. Sync stores first (Stores tab).", "Sync kiye stores mein kuch nahi mila. Pehle Stores tab se sync karein."), style = MaterialTheme.typography.bodySmall) }
        items(groups.take(40), key = { it.key }) { g -> MatrixCard(g, names, s, onOpen) { nav.navigate(Routes.wizard(0, it)) } }
    }
}

@Composable
fun MatrixCard(g: LibraryGroup, names: Map<Long, String>, s: com.saleone.data.AppSettings, onOpen: (IntelItem) -> Unit, onList: (String) -> Unit) {
    val app = LocalApp.current
    val low = g.low
    SCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(g.image.ifBlank { null }, 56.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(g.brand.ifBlank { null }, g.model.ifBlank { null }, "${g.stores} store(s)").joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        g.offers.take(6).forEach { o ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(names[o.siteId].orEmpty(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
                if (!o.available) Pill(tr("Out", "Khatam"), Negative)
                if (o.discountPct > 0) { Spacer(Modifier.width(4.dp)); Pill("-${o.discountPct}%", Positive) }
                Spacer(Modifier.width(6.dp))
                Text(money(o.price), style = MaterialTheme.typography.labelLarge, fontWeight = if (o.id == low?.id) FontWeight.Bold else FontWeight.Normal,
                    color = if (o.id == low?.id) Positive else MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = { onOpen(o) }, modifier = Modifier.size(32.dp)) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp)) }
            }
        }
        if (low?.price != null) {
            val res = PricingEngine.calculate(app.repo.pricingInput(low.price, s, market = g.high?.price))
            Box(Modifier.fillMaxWidth().padding(top = 6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(LocalSaleTheme.current.line.copy(alpha = 0.10f)).padding(8.dp)) {
                Text(tr("Buy at ${money(low.price)} → sell at ${money(res.recommended.price)} = profit ${money(res.recommended.profit)}",
                    "${money(low.price)} mein lein → ${money(res.recommended.price)} mein bechein = profit ${money(res.recommended.profit)}"),
                    style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = { onList(low.url) }) { Text(tr("List this product", "Ye product list karein")) }
        }
    }
}

@Composable
private fun WatchTab(names: Map<Long, String>, onOpen: (IntelItem) -> Unit) {
    val app = LocalApp.current
    val list by app.intel.watchlist().collectAsState(initial = emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.isEmpty()) item { SCard { Text(tr("Tap the bell on any competitor product to get a notification when its price or stock changes.", "Kisi bhi competitor product par bell dabayein — price ya stock badalte hi notification aayega."), style = MaterialTheme.typography.bodySmall) } }
        items(list, key = { it.id }) { i -> ItemRow(i, names[i.siteId].orEmpty()) { onOpen(i) } }
    }
}

@Composable
fun ItemRow(i: IntelItem, store: String, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(i.imageUrl.ifBlank { null }, 48.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(i.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(store + (if (!i.available) " • out of stock" else ""), style = MaterialTheme.typography.labelSmall, color = if (i.available) MaterialTheme.colorScheme.onSurfaceVariant else Negative)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (i.prevPrice != null && i.price != null && i.prevPrice != i.price) Text(money(i.prevPrice), style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(i.price), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StoresTab(sites: List<SiteEntity>) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    val counts by app.intel.counts().collectAsState(initial = emptyList())
    val byId = counts.associate { it.siteId to it.n }
    val list = sites.filter { it.platform != Platform.DARAZ && it.homeUrl.startsWith("http") && !it.homeUrl.contains("google.com") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            SCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Auto sync in background", "Background mein khud sync"), style = MaterialTheme.typography.titleSmall)
                        Text(tr("With price watch, every ${s.watchHours} hours. Uses internet data.", "Price watch ke sath, har ${s.watchHours} ghante. Internet data lagta hai."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = s.intelAuto, onCheckedChange = { v -> app.settings.update { it.copy(intelAuto = v) } })
                }
            }
        }
        item {
            Button(onClick = {
                list.filter { SiteRole.tracked(it.role) }.forEach { syncStatus[it.id] = "…" }
                app.scope.launch {
                    list.filter { SiteRole.tracked(it.role) }.forEach { site ->
                        syncStatus[site.id] = "Syncing…"
                        val r = app.intel.sync(site, notifyChanges = false) { page, n -> syncStatus[site.id] = "Page $page • $n products" }
                        syncStatus[site.id] = if (r.ok) "${r.items} products • ${r.events} changes" else r.message.take(120)
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Sync, null); Spacer(Modifier.width(8.dp)); Text(tr("Sync all tracked stores", "Sab track kiye stores sync karein")) }
        }
        item {
            Text(tr("Only public product feeds are read (Shopify / WooCommerce). No login, captcha or protection is bypassed. Add more stores in Suppliers & websites.",
                "Sirf public product feeds parhi jati hain (Shopify / WooCommerce). Koi login, captcha ya protection bypass nahi. Mazeed stores Suppliers & websites mein add karein."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list, key = { it.id }) { site ->
            val tracked = SiteRole.tracked(site.role)
            SCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(site.name, style = MaterialTheme.typography.titleSmall)
                        Text("${byId[site.id] ?: 0} products • ${SiteRole.label(site.role)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = tracked, onCheckedChange = { v ->
                        app.scope.launch { app.repo.saveSite(site.copy(role = if (v) SiteRole.BOTH else SiteRole.SUPPLIER)) }
                    })
                }
                syncStatus[site.id]?.let { st ->
                    if (st == "Syncing…" || st == "…" || st.startsWith("Page")) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                    Text(st, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (tracked) TextButton(onClick = {
                    syncStatus[site.id] = "Syncing…"
                    app.scope.launch {
                        val r = app.intel.sync(site, notifyChanges = false) { page, n -> syncStatus[site.id] = "Page $page • $n products" }
                        syncStatus[site.id] = if (r.ok) "${r.items} products • ${r.events} changes" else r.message.take(120)
                    }
                }) { Text(tr("Sync now", "Abhi sync")) }
            }
        }
        item { OutlinedButton(onClick = { ctx.toast("Manage → Suppliers & websites") }, modifier = Modifier.fillMaxWidth()) { Text(tr("Add a store", "Store add karein")) } }
    }
}

@Composable
fun ItemDialog(nav: NavHostController, i: IntelItem, store: String, onClose: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val live by app.intel.item(i.id).collectAsState(initial = i)
    val item = live ?: i
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(item.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Thumb(item.imageUrl.ifBlank { null }, 72.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(store, style = MaterialTheme.typography.labelMedium)
                        Text(money(item.price), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (item.oldPrice != null) Text(money(item.oldPrice), style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough)
                        Text(if (item.available) tr("In stock", "Stock mein") else tr("Out of stock", "Stock khatam"), color = if (item.available) Positive else Negative, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (item.modelKey.isNotBlank()) Text("Model: ${item.modelKey}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.prevPrice != null) Text(tr("Previous price ${money(item.prevPrice)} • changed ${Dates.formatDateTime(item.lastChangedAt)}", "Pichli price ${money(item.prevPrice)} • ${Dates.formatDateTime(item.lastChangedAt)}"), style = MaterialTheme.typography.labelSmall)
                Row {
                    TextButton(onClick = { app.scope.launch { app.intel.setWatch(item.id, !item.watch) } }) {
                        Icon(if (item.watch) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                        Text(if (item.watch) tr("Watching", "Watch on") else tr("Watch", "Watch"))
                    }
                    TextButton(onClick = { ctx.openExternal(item.url) }) { Text(tr("Website", "Website")) }
                }
            }
        },
        confirmButton = { Button(onClick = { onClose(); nav.navigate(Routes.wizard(0, item.url)) }) { Text(tr("List this", "List karein")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Close", "Band")) } }
    )
}

/** On a product page: the same product at tracked stores, with link + suggested price. */
@Composable
fun MarketPricesCard(p: com.saleone.data.ProductEntity) {
    val app = LocalApp.current
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    var matches by remember(p.id) { mutableStateOf<List<IntelItem>?>(null) }
    LaunchedEffect(p.id, p.title) { matches = app.intel.matchesFor(p.title, p.brand, p.model) }
    val m = matches ?: return
    if (m.isEmpty()) return
    SCard {
        SectionTitle(tr("Market prices (tracked stores)", "Market prices (track kiye stores)"))
        m.take(6).forEach { o ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(names[o.siteId].orEmpty(), style = MaterialTheme.typography.labelLarge)
                    Text(o.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!o.available) Pill(tr("Out", "Khatam"), Negative)
                Spacer(Modifier.width(6.dp))
                Text(money(o.price), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        val lowest = m.filter { it.available && it.price != null }.minByOrNull { it.price!! }
        val mine = p.myPrice
        if (lowest?.price != null && mine != null) {
            val diff = mine - lowest.price
            Text(
                if (diff > 0) tr("You are ${money(diff)} above the cheapest store (${names[lowest.siteId]}).", "Aap sab se saste store (${names[lowest.siteId]}) se ${money(diff)} mehnge hain.")
                else tr("You are the cheapest — ${money(-diff)} below ${names[lowest.siteId]}.", "Aap sab se saste hain — ${names[lowest.siteId]} se ${money(-diff)} kam."),
                style = MaterialTheme.typography.labelMedium, color = if (diff > 0) Warning else Positive, modifier = Modifier.padding(top = 6.dp)
            )
        }
        Text(tr("Watch these in Competitor intel to get price-change alerts.", "Price alerts ke liye Competitor intel mein watch karein."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
