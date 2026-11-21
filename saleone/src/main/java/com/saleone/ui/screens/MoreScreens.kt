package com.saleone.ui.screens

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Done
import androidx.navigation.NavHostController
import com.saleone.BuildConfig
import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.Platform
import com.saleone.data.ProductStatus
import com.saleone.data.SiteEntity
import com.saleone.media.CatalogueStyle
import com.saleone.ui.Dropdown
import com.saleone.ui.EmptyState
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Themes
import com.saleone.ui.toast
import com.saleone.work.PriceWatchWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ More
@Composable
fun MoreScreen(nav: NavHostController) {
    val app = LocalApp.current
    val unread by app.repo.unreadAlerts().collectAsState(initial = 0)
    Screen(title = "More") { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            com.saleone.ui.GradientCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.saleone.ui.BrandLogo(52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        com.saleone.ui.Wordmark(androidx.compose.ui.graphics.Color.White, size = 22.sp)
                        Text("Tayyab Business Intelligence", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = { nav.navigate(Routes.ABOUT) }) { Text("About", color = androidx.compose.ui.graphics.Color.White) }
                }
            }
            SectionTitle("Tools")
            MoreRow("🔔", "Price alerts", if (unread > 0) "$unread naye alerts" else "Price up/down, loss risk, purani listings") { nav.navigate(Routes.ALERTS) }
            MoreRow("📒", "Customer catalogue", "PDF & image cards — sirf aap ki price") { nav.navigate(Routes.CATALOGUE) }
            MoreRow("🌐", "Websites / suppliers", "Japan Electronics, Bismillah, Umar, Daraz…") { nav.navigate(Routes.SITES) }
            MoreRow("🔎", "Browser", "Kisi bhi site se product import") { nav.navigate(Routes.browser("https://www.google.com")) }
            SectionTitle("App")
            MoreRow("🎨", "Themes & settings", "Blue/white, premium themes, pricing defaults") { nav.navigate(Routes.SETTINGS) }
            MoreRow("📘", "Help & Guide", "Step-by-step framework, MIUI tips") { nav.navigate(Routes.HELP) }
            MoreRow("ℹ", "About", "Tayyab Business Intelligence") { nav.navigate(Routes.ABOUT) }
            Gap(12.dp)
            Text("Sale One v${BuildConfig.VERSION_NAME} • Prepared by Tayyab Shoukat", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Gap(20.dp)
        }
    }
}

@Composable
private fun MoreRow(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                Text(emoji, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ------------------------------------------------------------------ Alerts
@Composable
fun AlertsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val alerts by app.repo.alerts().collectAsState(initial = emptyList())
    Screen(title = "Alerts", onBack = { nav.popBackStack() }, actions = {
        androidx.compose.material3.IconButton(onClick = { PriceWatchWorker.runNow(ctx); ctx.toast("Price check shuru…") }) {
            Icon(androidx.compose.material.icons.Icons.Filled.Refresh, contentDescription = "Check now")
        }
        androidx.compose.material3.IconButton(onClick = { scope.launch { app.repo.markAlertsRead() } }) {
            Icon(androidx.compose.material.icons.Icons.Filled.Done, contentDescription = "Mark read")
        }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (alerts.isEmpty()) item { EmptyState("🔔", "Koi alert nahi", "Sources par price change, loss risk ya purani listing hone par yahan alert aayega.") }
            items(alerts, key = { it.id }) { a ->
                AlertRow(a) { scope.launch { app.repo.markAlertRead(a.id) }; nav.navigate(Routes.product(a.productId)) }
            }
            if (alerts.isNotEmpty()) item {
                TextButton(onClick = { scope.launch { app.repo.clearAlerts() } }) { Text("Sab alerts clear karo", color = Negative) }
            }
        }
    }
}

// ------------------------------------------------------------------ Settings
@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    var biz by remember { mutableStateOf(s.businessName) }
    var phone by remember { mutableStateOf(s.phone) }
    var city by remember { mutableStateOf(s.city) }
    var deliveryText by remember { mutableStateOf(s.deliveryText) }
    var watermark by remember { mutableStateOf(s.watermark) }
    var delivery by remember { mutableStateOf(Money.toEditText(s.deliveryCost)) }
    var packaging by remember { mutableStateOf(Money.toEditText(s.packaging)) }
    var cod by remember { mutableStateOf(Money.bpToEditText(s.codFeeBp)) }
    var margin by remember { mutableStateOf(Money.bpToEditText(s.targetMarginBp)) }
    var minProfit by remember { mutableStateOf(Money.toEditText(s.minProfit)) }
    var risk by remember { mutableStateOf(Money.bpToEditText(s.returnRiskBp)) }
    var round by remember { mutableStateOf(Money.toEditText(s.roundStep)) }
    var threshold by remember { mutableStateOf(Money.bpToEditText(s.alertThresholdBp)) }
    var staleDays by remember { mutableStateOf(s.staleDays.toString()) }
    var catTitle by remember { mutableStateOf(s.catalogueTitle) }
    var catFooter by remember { mutableStateOf(s.catalogueFooter) }

    fun save() {
        val oldHours = s.watchHours
        app.settings.update {
            it.copy(
                businessName = biz.trim().ifBlank { "Sale One" }, phone = phone.trim(), city = city.trim(), deliveryText = deliveryText.trim(),
                watermark = watermark.trim(),
                deliveryCost = parseMoney(delivery) ?: it.deliveryCost, packaging = parseMoney(packaging) ?: it.packaging,
                codFeeBp = Money.parsePercentToBp(cod) ?: it.codFeeBp, targetMarginBp = Money.parsePercentToBp(margin) ?: it.targetMarginBp,
                minProfit = parseMoney(minProfit) ?: it.minProfit, returnRiskBp = Money.parsePercentToBp(risk) ?: it.returnRiskBp,
                roundStep = parseMoney(round) ?: it.roundStep, alertThresholdBp = Money.parsePercentToBp(threshold) ?: it.alertThresholdBp,
                staleDays = staleDays.toIntOrNull()?.coerceIn(1, 120) ?: it.staleDays,
                catalogueTitle = catTitle.trim(), catalogueFooter = catFooter.trim()
            )
        }
        if (app.settings.current.watchHours != oldHours) PriceWatchWorker.schedule(ctx, app.settings.current.watchHours, replace = true)
        ctx.toast("Settings save ✓")
    }

    Screen(title = "Settings", onBack = { nav.popBackStack() }, actions = { TextButton(onClick = { save() }) { Text("Save") } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("🎨 Theme")
            ThemePicker(s.theme) { id -> app.settings.update { it.copy(theme = id) } }

            SectionTitle("🏪 Business")
            Field(biz, { biz = it }, "Business / page name")
            Field(phone, { phone = it }, "WhatsApp / phone", keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
            Field(city, { city = it }, "City (Marketplace location)")
            Field(deliveryText, { deliveryText = it }, "Delivery line (listing mein)")
            Field(watermark, { watermark = it }, "Mera watermark text (optional)", placeholder = "e.g. Sale One • 03xx")
            Text("Listing language", style = MaterialTheme.typography.labelLarge)
            com.saleone.ui.Wrap(gap = 8.dp) {
                FilterChip(selected = s.listingLanguage == "UR", onClick = { app.settings.update { it.copy(listingLanguage = "UR") } }, label = { Text("Roman Urdu") })
                FilterChip(selected = s.listingLanguage == "EN", onClick = { app.settings.update { it.copy(listingLanguage = "EN") } }, label = { Text("English") })
            }

            SectionTitle("💰 Pricing defaults")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(delivery, { delivery = it }, "Delivery cost", Modifier.weight(1f))
                MoneyField(packaging, { packaging = it }, "Packing", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(cod, { cod = it }, "COD/courier fee %", Modifier.weight(1f))
                MoneyField(margin, { margin = it }, "Target margin %", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(minProfit, { minProfit = it }, "Min profit / order", Modifier.weight(1f))
                MoneyField(risk, { risk = it }, "Return risk %", Modifier.weight(1f))
            }
            MoneyField(round, { round = it }, "Round to (Rs)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("…999 ending (jaise 24,999)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = s.end99, onCheckedChange = { v -> app.settings.update { it.copy(end99 = v) } })
            }

            SectionTitle("🔔 Price watch")
            Text("Kitni der baad sources check hon:", style = MaterialTheme.typography.bodySmall)
            com.saleone.ui.Wrap(gap = 8.dp) {
                listOf(3, 6, 12, 24).forEach { h ->
                    FilterChip(selected = s.watchHours == h, onClick = {
                        app.settings.update { it.copy(watchHours = h) }
                        PriceWatchWorker.schedule(ctx, h, replace = true)
                    }, label = { Text("${h}h") })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(threshold, { threshold = it }, "Alert on change ≥ %", Modifier.weight(1f))
                Field(staleDays, { staleDays = it.filter { c -> c.isDigit() } }, "Listing purani (din)", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            }
            SCard {
                Text("Redmi / MIUI par zaroori", style = MaterialTheme.typography.titleSmall)
                Text("MIUI background apps band kar deta hai. Alerts time par aane ke liye: 1) Battery → No restrictions, 2) Autostart ON.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { ctx.toast("Settings nahi khuli") }
                    }, modifier = Modifier.weight(1f)) { Text("Battery") }
                    OutlinedButton(onClick = {
                        val miui = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { ctx.startActivity(miui) }.onFailure {
                            runCatching {
                                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Autostart") }
                }
            }

            SectionTitle("📒 Catalogue")
            Field(catTitle, { catTitle = it }, "Catalogue title")
            Field(catFooter, { catFooter = it }, "Footer line")

            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
            Gap(8.dp)
            Text("Sale One v${BuildConfig.VERSION_NAME} • Prepared by Tayyab Shoukat", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(24.dp)
        }
    }
}

// ------------------------------------------------------------------ Sites
@Composable
fun SitesScreen(nav: NavHostController) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<SiteEntity?>(null) }

    Screen(title = "Websites", subtitle = "Sources, sale pages, search", onBack = { nav.popBackStack() }, actions = {
        TextButton(onClick = { editing = SiteEntity(name = "", homeUrl = "https://", sort = sites.size + 1) }) { Text("+ Add") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Shopify = Deal Scanner + exact price alerts. Daraz = keyword deals. Other = browser + page reading.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(sites, key = { it.id }) { site ->
                SCard(onClick = { editing = site }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(site.name, style = MaterialTheme.typography.titleSmall)
                                Pill(site.platform)
                            }
                            Text(site.homeUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(checked = site.enabled, onCheckedChange = { v -> scope.launch { app.repo.saveSite(site.copy(enabled = v)) } })
                    }
                }
            }
        }
    }

    editing?.let { site ->
        var name by remember(site.id) { mutableStateOf(site.name) }
        var home by remember(site.id) { mutableStateOf(site.homeUrl) }
        var sale by remember(site.id) { mutableStateOf(site.saleUrl) }
        var search by remember(site.id) { mutableStateOf(site.searchUrl) }
        var platform by remember(site.id) { mutableStateOf(site.platform) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (site.id == 0L) "Nayi website" else "Website edit") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(name, { name = it }, "Name")
                    Field(home, { home = it }, "Home URL")
                    Field(sale, { sale = it }, "Sale page URL")
                    Field(search, { search = it }, "Search URL ({q} = keyword)")
                    Dropdown("Type", Platform.all, platform, { platform = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { app.repo.saveSite(site.copy(name = name.trim(), homeUrl = home.trim(), saleUrl = sale.trim(), searchUrl = search.trim(), platform = platform)) }
                    editing = null
                }, enabled = name.isNotBlank() && home.startsWith("http")) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (site.id != 0L) TextButton(onClick = { scope.launch { app.repo.deleteSite(site) }; editing = null }) { Text("Delete", color = Negative) }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            }
        )
    }
}

// ------------------------------------------------------------------ Catalogue
@Composable
fun CatalogueScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val theme = LocalSaleTheme.current
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val selected = remember { mutableStateListOf<Long>() }
    var style by remember { mutableStateOf(CatalogueStyle.CLASSIC) }
    var showSpecs by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val candidates = rows.filter { it.status != ProductStatus.ARCHIVED && it.myPrice != null }

    fun buildPdf() {
        if (selected.isEmpty()) { ctx.toast("Products select karein"); return }
        progress = 0 to selected.size
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val products = app.db.products().byIds(selected.toList()).sortedBy { selected.indexOf(it.id) }
                runCatching {
                    app.catalogue.build(products, s, style, theme.accentArgb, showSpecs) { a, b -> progress = a to b }
                }.getOrNull()
            }
            progress = null
            if (file == null) ctx.toast("PDF nahi ban saka")
            else ctx.startActivity(app.images.shareIntent(listOf(file), "application/pdf", "${s.businessName} — ${s.catalogueTitle}"))
        }
    }

    fun buildCards() {
        if (selected.isEmpty()) { ctx.toast("Products select karein"); return }
        progress = 0 to selected.size
        scope.launch {
            val files = withContext(Dispatchers.IO) {
                val products = app.db.products().byIds(selected.toList())
                products.mapIndexedNotNull { i, p ->
                    val bmp = p.imageList.firstOrNull()?.let { app.images.load(it, 1200) }
                    val out = bmp?.let {
                        val card = app.images.priceCard(it, p.title, money(p.myPrice), s.phone, s.businessName, theme.accentArgb)
                        val f = app.images.saveJpeg(card, "${p.sku}_card")
                        app.images.toGallery(f, "SaleOne/Cards")
                        card.recycle(); it.recycle(); f
                    }
                    withContext(Dispatchers.Main) { progress = (i + 1) to products.size }
                    out
                }
            }
            progress = null
            if (files.isEmpty()) ctx.toast("Cards nahi bane (images load nahi huin)")
            else ctx.startActivity(app.images.shareIntent(files, "image/jpeg"))
        }
    }

    Screen(title = "Catalogue", subtitle = "Customer ke liye — source/cost kabhi nahi dikhega", onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                SCard {
                    Text("Style", style = MaterialTheme.typography.titleSmall)
                    com.saleone.ui.Wrap {
                        CatalogueStyle.values().forEach { st -> FilterChip(selected = style == st, onClick = { style = st }, label = { Text(st.label) }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Specs dikhao", modifier = Modifier.weight(1f)); Switch(checked = showSpecs, onCheckedChange = { showSpecs = it })
                    }
                    Text("Rang: current theme (${theme.name}). Header: ${s.businessName} • ${s.phone.ifBlank { "phone Settings mein likhein" }}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { buildPdf() }, enabled = progress == null, modifier = Modifier.weight(1f)) { Text("📄 PDF (${selected.size})") }
                    OutlinedButton(onClick = { buildCards() }, enabled = progress == null, modifier = Modifier.weight(1f)) { Text("🖼 Image cards") }
                }
                progress?.let { (a, b) -> LinearProgressIndicator(progress = { if (b == 0) 0f else a.toFloat() / b }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) }
            } }
            item { Column {
                Text("${candidates.size} products (price wale) • ${selected.size} selected", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected.clear(); selected.addAll(candidates.filter { it.status == ProductStatus.LISTED }.map { it.id }) }) { Text("Listed") }
                    TextButton(onClick = { selected.clear(); selected.addAll(candidates.map { it.id }) }) { Text("All") }
                    TextButton(onClick = { selected.clear() }) { Text("None") }
                }
            } }
            if (candidates.isEmpty()) item { EmptyState("📒", "Koi product nahi", "Catalogue ke liye products par selling price lagayein.") }
            items(candidates, key = { it.id }) { p ->
                val sel = p.id in selected
                SCard(onClick = { if (sel) selected.remove(p.id) else selected.add(p.id) }, padding = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = sel, onCheckedChange = { if (it) selected.add(p.id) else selected.remove(p.id) })
                        Thumb(p.mainImage, 48.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.sku} • ${money(p.myPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private fun keep(a: AppSettings) = a
