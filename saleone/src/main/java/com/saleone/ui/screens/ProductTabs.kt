package com.saleone.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.SaleOneApp
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.core.UrlCheck
import com.saleone.core.UrlValidator
import com.saleone.core.net.PriceChecker
import com.saleone.data.OrderStatus
import com.saleone.data.ProductEntity
import com.saleone.data.ProductStatus
import com.saleone.data.SourceEntity
import com.saleone.domain.FbOptions
import com.saleone.domain.ListingKitBuilder
import com.saleone.domain.OrderMath
import com.saleone.domain.PricingEngine
import com.saleone.domain.TrendScore
import com.saleone.ui.CopyRow
import com.saleone.ui.Dropdown
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.KeyValue
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.copy
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.parseMoney
import com.saleone.ui.shareText
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

// ====================================================================================
// Compare
// ====================================================================================

@Composable
fun CompareTab(nav: NavHostController, p: ProductEntity, sources: List<SourceEntity>) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val history by app.repo.history(p.id).collectAsState(initial = emptyList())
    var checking by remember { mutableStateOf(false) }
    var newUrl by remember { mutableStateOf("") }
    var newSite by remember { mutableStateOf("") }
    var newPrice by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var market by remember(p.id) { mutableStateOf(Money.toEditText(p.marketPrice)) }
    var editSource by remember { mutableStateOf<SourceEntity?>(null) }

    val cheapest = sources.filter { it.available && it.price != null }.minByOrNull { it.price!! }
    val query = listOf(p.brand, p.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { p.title.take(50) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${sources.size} sources", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Button(onClick = {
                checking = true
                scope.launch {
                    val r = app.repo.checkProduct(p.id)
                    checking = false
                    ctx.toast("${r.checked} check • ${r.changed} change • ${r.errors} error")
                }
            }, enabled = !checking && sources.any { it.url.isNotBlank() }) { Text(if (checking) "Checking…" else "Price check") }
        }
        if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
        MarketPricesCard(p)

        sources.forEach { src ->
            SourceCard(src, cheapest, onOpen = { if (src.url.isNotBlank()) nav.navigate(Routes.browser(src.url, "source", p.id)) },
                onToggleWatch = { scope.launch { app.repo.updateSource(src.copy(watch = !src.watch)) } },
                onEdit = { editSource = src },
                onDelete = { scope.launch { app.repo.deleteSource(src) } })
        }

        if (history.size >= 2) {
            SectionTitle("Price history")
            SCard { PriceChart(history.map { it.sourceId to (it.at to it.price) }, sources) }
        }

        SectionTitle("Source add karo")
        SCard {
            Field(newUrl, { newUrl = it }, "Product link (optional)", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            Gap(6.dp)
            com.saleone.ui.SupplierField(newSite, { newSite = it }, { pick -> if (newUrl.isBlank()) newUrl = pick.url })
            Gap(6.dp)
            MoneyField(newPrice, { newPrice = it }, "Price")
            Gap(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val c = UrlValidator.validate(newUrl)
                    if (c !is UrlCheck.Valid) { ctx.toast("Link sahi nahi"); return@OutlinedButton }
                    adding = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { PriceChecker.check(c.url) }
                        adding = false
                        newUrl = c.url
                        if (newSite.isBlank()) newSite = siteNameFor(c.url, sites)
                        if (r.price != null) newPrice = Money.toEditText(r.price) else ctx.toast(r.error ?: "Price nahi mili — khud likhein")
                    }
                }, enabled = !adding && newUrl.isNotBlank(), modifier = Modifier.weight(1f)) { Text(if (adding) "…" else "Price lao") }
                Button(onClick = {
                    val price = parseMoney(newPrice)
                    if (price == null && newUrl.isBlank()) { ctx.toast("Price ya link likhein"); return@Button }
                    scope.launch {
                        app.repo.addSource(p.id, newSite.ifBlank { siteNameFor(newUrl, sites) }, newUrl, price)
                        newUrl = ""; newSite = ""; newPrice = ""
                        ctx.toast("Source add ho gaya")
                    }
                }, modifier = Modifier.weight(1f)) { Text("Add") }
            }
        }

        SectionTitle("Doosri sites par dhoondo")
        Text("\"$query\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sites.filter { it.enabled && it.searchUrl.isNotBlank() }) { site ->
                AssistChip(onClick = {
                    nav.navigate(Routes.browser(site.searchUrl.replace("{q}", URLEncoder.encode(query, "UTF-8")), "source", p.id))
                }, label = { Text(site.name) })
            }
            item {
                AssistChip(onClick = {
                    nav.navigate(Routes.browser("https://www.google.com/search?q=" + URLEncoder.encode("$query price in Pakistan", "UTF-8"), "source", p.id))
                }, label = { Text("Google") })
            }
        }

        SectionTitle("Market / FB Marketplace price")
        SCard {
            Text("Doosre sellers is product ko kitne mein bech rahe hain? Ye pricing mein competitive price ke liye use hota hai.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Gap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(market, { market = it }, "Market price", Modifier.weight(1f))
                Button(onClick = { scope.launch { app.repo.saveProduct(p.copy(marketPrice = parseMoney(market))); ctx.toast("Save") } }) { Text("Save") }
            }
            TextButton(onClick = { ctx.openExternal("https://www.facebook.com/marketplace/search/?query=" + URLEncoder.encode(query, "UTF-8")) }) {
                Text("FB Marketplace par competitors dekho ↗")
            }
        }
        Gap(20.dp)
    }

    editSource?.let { src ->
        var price by remember(src.id) { mutableStateOf(Money.toEditText(src.price)) }
        var site by remember(src.id) { mutableStateOf(src.site) }
        var available by remember(src.id) { mutableStateOf(src.available) }
        AlertDialog(
            onDismissRequest = { editSource = null },
            title = { Text("Source edit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(site, { site = it }, "Site")
                    MoneyField(price, { price = it }, "Price")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Available", modifier = Modifier.weight(1f)); Switch(checked = available, onCheckedChange = { available = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { app.repo.updateSource(src.copy(site = site, price = parseMoney(price), available = available, lastChecked = System.currentTimeMillis())) }
                    editSource = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editSource = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SourceCard(src: SourceEntity, cheapest: SourceEntity?, onOpen: () -> Unit, onToggleWatch: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val isBest = cheapest?.id == src.id
    val diff = if (cheapest?.price != null && src.price != null && !isBest) src.price - cheapest.price else null
    SCard(onClick = onOpen, padding = 12.dp) {
        com.saleone.ui.Wrap {
            Text(src.site, style = MaterialTheme.typography.titleSmall)
            if (isBest) Pill("Sab se sasta", Positive)
            if (!src.available) Pill("Out of stock", Negative)
            if (src.oldPrice != null) Pill("-${TrendScore.discountPct(src.price, src.oldPrice)}% sale", Warning)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            Text(money(src.price), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = if (isBest) Positive else MaterialTheme.colorScheme.onSurface)
            if (src.oldPrice != null) {
                Spacer(Modifier.width(8.dp))
                Text(money(src.oldPrice), style = MaterialTheme.typography.bodySmall, textDecoration = TextDecoration.LineThrough,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            if (diff != null) Text("+${money(diff)}", style = MaterialTheme.typography.labelMedium, color = Negative)
        }
        Text("Last check: ${Dates.formatDateTime(src.lastChecked)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (src.lastError.isNotBlank()) Text(src.lastError, style = MaterialTheme.typography.labelSmall, color = Warning, maxLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = src.watch, onCheckedChange = { onToggleWatch() }, enabled = src.url.isNotBlank())
            Spacer(Modifier.width(6.dp))
            Text(if (src.watch && src.url.isNotBlank()) "Price watch ON" else "Watch off", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("Edit") }
            TextButton(onClick = onDelete) { Text("Delete", color = Negative) }
        }
    }
}

private val chartColors = listOf(Color(0xFF22D3EE), Color(0xFFF5C04A), Color(0xFFF472B6), Color(0xFF34D399), Color(0xFFA78BFA))

@Composable
private fun PriceChart(points: List<Pair<Long, Pair<Long, Long>>>, sources: List<SourceEntity>) {
    val bySource = points.groupBy { it.first }
    val all = points.map { it.second }
    val minT = all.minOf { it.first }; val maxT = maxOf(all.maxOf { it.first }, minT + 1)
    val minP = all.minOf { it.second }; val maxP = maxOf(all.maxOf { it.second }, minP + 1)
    val grid = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val w = size.width; val h = size.height
        for (i in 0..3) { val y = h * i / 3f; drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f) }
        bySource.entries.forEachIndexed { idx, (_, pts) ->
            val color = chartColors[idx % chartColors.size]
            val sorted = pts.map { it.second }.sortedBy { it.first }
            val path = Path()
            sorted.forEachIndexed { i, (t, pr) ->
                val x = (t - minT).toFloat() / (maxT - minT) * w
                val y = h - (pr - minP).toFloat() / (maxP - minP) * (h * 0.85f) - h * 0.075f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                drawCircle(color, 4f, Offset(x, y))
            }
            drawPath(path, color, style = Stroke(width = 3f))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        bySource.keys.forEachIndexed { idx, sid ->
            val name = sources.firstOrNull { it.id == sid }?.site ?: "Source"
            Text("● $name", color = chartColors[idx % chartColors.size], style = MaterialTheme.typography.labelSmall)
        }
    }
    Text("${money(minP)} – ${money(maxP)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ====================================================================================
// Pricing
// ====================================================================================

@Composable
fun PricingTab(p: ProductEntity, sources: List<SourceEntity>) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val best = sources.filter { it.available && it.price != null }.minOfOrNull { it.price!! }

    var cost by remember(p.id, best) { mutableStateOf(Money.toEditText(best)) }
    var delivery by remember(s) { mutableStateOf(Money.toEditText(s.deliveryCost)) }
    var packaging by remember(s) { mutableStateOf(Money.toEditText(s.packaging)) }
    var other by remember { mutableStateOf("") }
    var cod by remember(s) { mutableStateOf(Money.bpToEditText(s.codFeeBp)) }
    var margin by remember(s) { mutableStateOf(Money.bpToEditText(s.targetMarginBp)) }
    var minProfit by remember(s) { mutableStateOf(Money.toEditText(s.minProfit)) }
    var risk by remember(s) { mutableStateOf(Money.bpToEditText(s.returnRiskBp)) }
    var market by remember(p.id) { mutableStateOf(Money.toEditText(p.marketPrice)) }
    var manual by remember(p.id) { mutableStateOf(Money.toEditText(p.myPrice)) }

    val c = parseMoney(cost)
    val input = c?.let {
        app.repo.pricingInput(it, s, parseMoney(market)).copy(
            delivery = parseMoney(delivery) ?: 0, packaging = parseMoney(packaging) ?: 0, other = parseMoney(other) ?: 0,
            codFeeBp = Money.parsePercentToBp(cod) ?: 0, targetMarginBp = Money.parsePercentToBp(margin) ?: 0,
            minProfit = parseMoney(minProfit) ?: 0, returnRiskBp = Money.parsePercentToBp(risk) ?: 0
        )
    }
    val result = input?.let { PricingEngine.calculate(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (result != null && input != null) {
            Text("Suggested prices", style = MaterialTheme.typography.titleMedium)
            result.warning?.let { SCard { Text("$it", color = Negative, style = MaterialTheme.typography.bodyMedium) } }
            result.options.forEach { o ->
                val rec = o.key == "REC"
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape)
                        .background(if (rec) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .border(if (rec) 2.dp else 1.dp, if (rec) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(o.label, style = MaterialTheme.typography.titleSmall)
                                if (rec) Pill("Best", MaterialTheme.colorScheme.primary)
                            }
                            Text(money(o.price), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Profit ${money(o.profit)} • Margin ${Money.formatBp(o.marginBp)}", style = MaterialTheme.typography.bodySmall,
                                color = if (o.profit >= input.minProfit) Positive else Negative)
                            Text(o.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = {
                            scope.launch { app.repo.applyPrice(p.id, o.price); manual = Money.toEditText(o.price); ctx.toast("Price set: ${money(o.price)}") }
                        }) { Text(if (p.myPrice == o.price) "Set" else "Lagao") }
                    }
                }
            }
            SCard {
                Text("Hisaab", style = MaterialTheme.typography.titleSmall)
                KeyValue("Source cost", money(input.cost))
                KeyValue("Delivery + packing + other", money(input.delivery + input.packaging + input.other))
                KeyValue("Return risk provision", money(result.returnProvision))
                KeyValue("COD / courier fee", Money.formatBp(input.codFeeBp) + " of price")
                KeyValue("Break-even price", money(result.breakEven), bold = true)
                KeyValue("Minimum price (min profit ke sath)", money(result.minimumPrice), bold = true)
            }
            SCard {
                Text("Apni price try karo", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyField(manual, { manual = it }, "Price", Modifier.weight(1f))
                    Button(onClick = {
                        val m = parseMoney(manual) ?: return@Button
                        scope.launch { app.repo.applyPrice(p.id, m); ctx.toast("Price set") }
                    }) { Text("Lagao") }
                }
                parseMoney(manual)?.let { m ->
                    val pr = PricingEngine.profitAt(m, input)
                    Text("Profit: ${money(pr)} • Margin ${Money.formatBp(PricingEngine.marginBp(m, pr))}",
                        color = if (pr >= input.minProfit) Positive else Negative, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            SCard { Text("Source price nahi hai. Neeche cost likhein ya Compare tab mein source add karein.") }
        }

        SectionTitle("Inputs (sirf is calculation ke liye)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(cost, { cost = it }, "Source cost", Modifier.weight(1f))
            MoneyField(market, { market = it }, "Market price", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(delivery, { delivery = it }, "Delivery", Modifier.weight(1f))
            MoneyField(packaging, { packaging = it }, "Packing", Modifier.weight(1f))
        }
        MoneyField(other, { other = it }, "Other cost (optional)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(cod, { cod = it }, "COD fee %", Modifier.weight(1f))
            MoneyField(margin, { margin = it }, "Margin %", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField(minProfit, { minProfit = it }, "Min profit", Modifier.weight(1f))
            MoneyField(risk, { risk = it }, "Return risk %", Modifier.weight(1f))
        }
        Text("Defaults Settings → Pricing mein badlein.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Gap(20.dp)
    }
}

// ====================================================================================
// FB Kit
// ====================================================================================

/** Downloads, squares, watermarks and saves all product images into Pictures/SaleOne/<SKU>. */
suspend fun exportForMarketplace(app: SaleOneApp, p: ProductEntity, onProgress: (Int, Int) -> Unit): Int = withContext(Dispatchers.IO) {
    val s = app.settings.current
    val list = p.imageList
    var ok = 0
    list.forEachIndexed { i, ref ->
        val bmp = app.images.load(ref, 1400)
        if (bmp != null) {
            val sq = app.images.square(bmp)
            val wm = if (s.watermark.isNotBlank()) app.images.watermark(sq, s.watermark) else sq
            val f = app.images.saveJpeg(wm, "${p.sku}_${i + 1}")
            if (app.images.toGallery(f, "SaleOne/${p.sku}") != null) ok++
            if (wm !== sq) wm.recycle()
            sq.recycle(); bmp.recycle()
        }
        withContext(Dispatchers.Main) { onProgress(i + 1, list.size) }
    }
    ok
}

@Composable
fun FbKitTab(p: ProductEntity) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    var lang by remember { mutableStateOf(s.listingLanguage) }
    var fbUrl by remember(p.id) { mutableStateOf(p.fbUrl) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val kit = remember(p, s, lang) { ListingKitBuilder.build(p, s, lang) }
    val suggested = remember(p.title, p.specs) { FbOptions.suggestCategory(p.title, p.specs) }
    val fbBlue = androidx.compose.ui.graphics.Color(0xFF1877F2)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header mimicking FB "New listing"
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(fbBlue, androidx.compose.ui.graphics.Color(0xFF0A4FC4))))
                .padding(16.dp)
        ) {
            Text("Facebook Marketplace • New listing", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium)
            Text(com.saleone.ui.tr("Same order as the FB form — copy each field and paste. 2 minutes per listing.",
                "FB form wali tarteeb — har field copy karke paste karein. 2 minute mein listing."),
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { ctx.copy("Listing", kit.allText()) }, modifier = Modifier.weight(1f),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color.White, contentColor = fbBlue)) { Text("Copy all") }
                OutlinedButton(onClick = { ctx.openExternal("https://www.facebook.com/marketplace/create/item") }, modifier = Modifier.weight(1f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White)) {
                    Text("Open FB ↗", color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        if (p.myPrice == null) SCard { Text(com.saleone.ui.tr("Set a selling price in the Pricing tab first.", "Pehle Pricing tab mein selling price lagayein."), color = Warning) }

        FbStep(1, "Photos")
        Button(onClick = {
            if (p.imageList.isEmpty()) { ctx.toast("No images"); return@Button }
            progress = 0 to p.imageList.size
            scope.launch {
                val n = exportForMarketplace(app, p) { a, b -> progress = a to b }
                progress = null
                ctx.toast("$n images → Pictures/SaleOne/${p.sku}")
            }
        }, enabled = progress == null, modifier = Modifier.fillMaxWidth()) { Text("Save ${p.imageList.size} photos to gallery (1080×1080)", maxLines = 1) }
        progress?.let { (a, b) -> LinearProgressIndicator(progress = { if (b == 0) 0f else a.toFloat() / b }, modifier = Modifier.fillMaxWidth()) }
        Text(com.saleone.ui.tr("Tip: put the poster / studio shot first — the first photo sells.", "Tip: poster ya studio shot pehle lagayein — pehli photo hi bechti hai."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        FbStep(2, "Category")
        Dropdown("Category", FbOptions.categories, if (p.category in FbOptions.categories) p.category else suggested,
            { c -> scope.launch { app.repo.saveProduct(p.copy(category = c)) } },
            display = { c -> (FbOptions.groups.firstOrNull { c in it.second }?.first?.let { "$it › " } ?: "") + c })
        if (p.category != suggested) TextButton(onClick = { scope.launch { app.repo.saveProduct(p.copy(category = suggested)) } }) {
            Text("Suggested: $suggested")
        }

        FbStep(3, "Condition")
        com.saleone.ui.Wrap(gap = 8.dp) {
            FbOptions.conditions.forEach { c ->
                FilterChip(selected = kit.condition == c, onClick = { scope.launch { app.repo.saveProduct(p.copy(condition = c)) } }, label = { Text(c) })
            }
        }

        FbStep(4, "Brand • Size")
        CopyRow("Brand", kit.brand)
        if (kit.size.isNotBlank()) CopyRow("Size", kit.size)

        FbStep(5, "What are you selling?")
        CopyRow("Title", kit.title)

        FbStep(6, "Price (Rs)")
        CopyRow("Price", kit.price)

        FbStep(7, "Location")
        CopyRow("Location", kit.location)

        FbStep(8, "Description")
        com.saleone.ui.Wrap(gap = 8.dp) {
            FilterChip(selected = lang == "UR", onClick = { lang = "UR" }, label = { Text("Roman Urdu") })
            FilterChip(selected = lang == "EN", onClick = { lang = "EN" }, label = { Text("English") })
        }
        CopyRow("Description", kit.description, multiline = true)

        FbStep(9, "Availability & settings")
        SCard {
            KeyValue("Availability", "List as In Stock")
            Text(com.saleone.ui.tr("Use \"In Stock\" — you can sell the same item many times from your supplier.",
                "\"In Stock\" rakhein — supplier se same item baar baar bech sakte hain."), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            KeyValue("Hide from friends", com.saleone.ui.tr("Your choice", "Aap ki marzi"))
            KeyValue("Commenting", "On")
            Text(com.saleone.ui.tr("Comments build trust and bring more buyers.", "Comments se trust aur buyers barhte hain."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = { ctx.shareText(kit.description) }, modifier = Modifier.fillMaxWidth()) { Text("Share text (WhatsApp / groups)") }

        SectionTitle(com.saleone.ui.tr("Published?", "Listing lag gayi?"))
        SCard {
            Field(fbUrl, { fbUrl = it }, "FB listing link (optional)", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            Gap(8.dp)
            Button(onClick = {
                scope.launch { app.repo.setStatus(p.id, ProductStatus.LISTED, fbUrl.trim()); ctx.toast("Listed ") }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (p.status == ProductStatus.LISTED) "Listed (update)" else com.saleone.ui.tr("Mark as listed", "Listed mark karo")) }
            if (p.fbUrl.isNotBlank()) TextButton(onClick = { ctx.openExternal(p.fbUrl) }) { Text("Open my listing ↗") }
        }
        Gap(20.dp)
    }
}

@Composable
private fun FbStep(n: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(0xFF1877F2)), contentAlignment = Alignment.Center) {
            Text("$n", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall)
    }
}

// ====================================================================================
// Images
// ====================================================================================

@Composable
fun ImagesTab(nav: NavHostController, p: ProductEntity) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val theme = LocalSaleTheme.current
    val selected = remember(p.id) { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf<String?>(null) }
    val images = p.imageList

    LaunchedEffect(images) { selected.retainAll(images) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val refs = withContext(Dispatchers.IO) { uris.mapNotNull { app.images.importPicked(it) } }
            val cur = app.repo.getProduct(p.id) ?: return@launch
            app.repo.saveProduct(cur.copy(images = (cur.imageList + refs).distinct().joinToString("\n")))
            ctx.toast("${refs.size} image add")
        }
    }

    fun saveImages(list: List<String>) = scope.launch {
        val cur = app.repo.getProduct(p.id) ?: return@launch
        app.repo.saveProduct(cur.copy(images = list.distinct().joinToString("\n")))
    }

    /** Runs a bitmap job on one image, stores result as a new image of the product + gallery. */
    fun process(label: String, job: suspend (Bitmap) -> Bitmap?) {
        val ref = selected.firstOrNull() ?: images.firstOrNull() ?: return
        busy = label
        scope.launch {
            val newRef = withContext(Dispatchers.IO) {
                val src = app.images.load(ref, 1400) ?: return@withContext null
                val out = job(src) ?: return@withContext null
                val f = app.images.saveJpeg(out, "${p.sku}_${label}_${System.currentTimeMillis()}")
                app.images.toGallery(f, "SaleOne/${p.sku}")
                android.net.Uri.fromFile(f).toString()
            }
            busy = null
            if (newRef == null) ctx.toast("Ye image process nahi ho saki (background plain nahi ya image load nahi hui)")
            else {
                val cur = app.repo.getProduct(p.id) ?: return@launch
                app.repo.saveProduct(cur.copy(images = (cur.imageList + newRef).joinToString("\n")))
                ctx.toast("Nayi image ban gayi + gallery mein save")
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Gap(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(contentPadding = PaddingValues(horizontal = 8.dp), onClick = {
                val q = listOf(p.brand, p.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { p.title.take(60) }
                nav.navigate(Routes.browser("https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode("$q official product image", "UTF-8"), "image", p.id))
            }, modifier = Modifier.weight(1f)) { Text("Clean image", maxLines = 1) }
            OutlinedButton(contentPadding = PaddingValues(horizontal = 8.dp), onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) { Text("Gallery se", maxLines = 1) }
        }
        Text(com.saleone.ui.tr("Tap a photo to view full size • long-press to select. Brand websites usually have clean official photos.", "Photo par tap = full size • lamba dabayein = select. Brand ki official site ki photos aksar saaf hoti hain."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
        busy?.let { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("  $it…") } }
        if (images.isNotEmpty()) {
            Button(onClick = {
                val ref = selected.firstOrNull() ?: images.first()
                nav.navigate(Routes.editor(p.id, ref))
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (selected.isEmpty()) "Edit studio — crop • AI background (main image)" else "Edit studio — selected image", maxLines = 1)
            }
            androidx.compose.material3.FilledTonalButton(onClick = { nav.navigate(Routes.poster(p.id)) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(com.saleone.ui.tr("Poster Studio — premium sale posters", "Poster Studio — premium sale posters"), maxLines = 1)
            }
            androidx.compose.material3.FilledTonalButton(onClick = { nav.navigate(Routes.reel(p.id)) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(com.saleone.ui.tr("Reel maker — video for Reels & WhatsApp status", "Reel maker — Reels aur WhatsApp status ki video"), maxLines = 1)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                item {
                    AssistChip(enabled = busy == null, onClick = {
                        process("card") { b ->
                            app.images.priceCard(b, ListingKitBuilder.title(p), p.myPrice?.let { Money.format(it) } ?: "", s.phone, s.businessName, theme.accentArgb)
                        }
                    }, label = { Text("Price card") })
                }
                item {
                    AssistChip(enabled = busy == null, onClick = { process("clean") { b -> app.images.cleanBackground(b)?.let { app.images.square(it) } } },
                        label = { Text("Quick clean (plain bg)") })
                }
                item {
                    AssistChip(enabled = busy == null, onClick = {
                        val refs = (if (selected.size >= 2) selected.toList() else images).take(4)
                        if (refs.size < 2) { ctx.toast("Collage ke liye 2+ images chahiye"); return@AssistChip }
                        busy = "collage"
                        scope.launch {
                            val newRef = withContext(Dispatchers.IO) {
                                val bmps = refs.mapNotNull { app.images.load(it, 800) }
                                if (bmps.size < 2) return@withContext null
                                val out = app.images.collage(bmps)
                                bmps.forEach { it.recycle() }
                                val f = app.images.saveJpeg(out, "${p.sku}_collage_${System.currentTimeMillis()}")
                                app.images.toGallery(f, "SaleOne/${p.sku}")
                                android.net.Uri.fromFile(f).toString()
                            }
                            busy = null
                            if (newRef != null) saveImages(images + newRef) else ctx.toast("Collage nahi ban saka")
                        }
                    }, label = { Text("Collage") })
                }
                item {
                    AssistChip(enabled = busy == null && s.watermark.isNotBlank(), onClick = {
                        process("wm") { b -> app.images.watermark(app.images.square(b), s.watermark) }
                    }, label = { Text("© Mera watermark") })
                }
            }
            if (selected.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selected.size} selected", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { saveImages(selected.toList() + images.filterNot { it in selected }); selected.clear() }) { Text("Main banao") }
                    TextButton(onClick = { saveImages(images.filterNot { it in selected }); selected.clear() }) { Text("Remove", color = Negative) }
                }
            }
            LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(images) { i, img ->
                    val sel = img in selected
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color.White)
                            .border(if (sel) 3.dp else 0.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    if (selected.isNotEmpty()) { if (sel) selected.remove(img) else selected.add(img) }
                                    else { app.viewerRefs = images; app.viewerIndex = i; app.viewerPid = p.id; nav.navigate(Routes.VIEWER) }
                                },
                                onLongClick = { if (sel) selected.remove(img) else selected.add(img) }
                            )
                    ) {
                        AsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                        if (i == 0) Box(Modifier.align(Alignment.BottomStart).padding(4.dp)) { Pill("Main", MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        } else {
            com.saleone.ui.EmptyState("", "Koi image nahi", "Clean image dhoondein ya gallery se add karein.")
        }
    }
}

// ====================================================================================
// Orders of this product
// ====================================================================================

@Composable
fun ProductOrdersTab(nav: NavHostController, p: ProductEntity) {
    val app = LocalApp.current
    val orders by app.repo.productOrders(p.id).collectAsState(initial = emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(onClick = { nav.navigate(Routes.order(pid = p.id)) }, modifier = Modifier.fillMaxWidth()) { Text("+ Naya order") }
        }
        item {
            val delivered = orders.filter { it.status == OrderStatus.DELIVERED }
            SCard {
                KeyValue("Total orders", "${orders.size}")
                KeyValue("Delivered", "${delivered.size}")
                KeyValue("Profit (delivered/returned)", money(orders.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }.sumOf { OrderMath.actualProfit(it) }), bold = true)
            }
        }
        items(orders, key = { it.id }) { o -> OrderCard(o) { nav.navigate(Routes.order(o.id)) } }
    }
}
