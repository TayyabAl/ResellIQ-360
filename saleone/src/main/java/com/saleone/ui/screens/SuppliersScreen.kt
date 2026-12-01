package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Storefront
import com.saleone.core.UrlCheck
import com.saleone.core.UrlValidator
import com.saleone.core.net.FetchResult
import com.saleone.core.net.HttpClient
import com.saleone.data.Platform
import com.saleone.data.SiteEntity
import com.saleone.ui.Dropdown
import com.saleone.ui.EmptyState
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.Wrap
import com.saleone.ui.openExternal
import com.saleone.ui.theme.Gold
import com.saleone.ui.theme.Negative
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

val supplierCategories = listOf("Electronics", "Home appliances", "Mobiles & accessories", "Kitchen", "Home & decor", "Fashion", "Beauty", "Kids & toys", "Wholesale", "Other")

/** Detects platform from a site URL (Daraz by host, Shopify by its public products.json). */
suspend fun detectPlatform(url: String): String = withContext(Dispatchers.IO) {
    val host = UrlValidator.host(url)
    if (host.contains("daraz.")) return@withContext Platform.DARAZ
    val base = "https://" + (if (url.contains("://www.")) "www." else "") + host
    when (val r = HttpClient.fetchJson("$base/products.json?limit=1")) {
        is FetchResult.Success -> if (r.html.contains("\"products\"")) Platform.SHOPIFY else Platform.OTHER
        is FetchResult.Failure -> Platform.OTHER
    }
}

@Composable
fun SitesScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<SiteEntity?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("All") }
    var productCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    LaunchedEffect(sites) {
        productCounts = withContext(Dispatchers.IO) {
            app.db.sources().all().groupBy { UrlValidator.host(it.url) }.mapValues { e -> e.value.map { it.productId }.distinct().size }
        }
    }

    val shown = sites.filter { s ->
        (query.isBlank() || s.name.contains(query, true) || s.homeUrl.contains(query, true) || s.city.contains(query, true) || s.notes.contains(query, true)) &&
            (cat == "All" || s.category == cat)
    }

    editing?.let { site ->
        SupplierEditor(site, onClose = { editing = null }, onSave = { scope.launch { app.repo.saveSite(it); ctx.toast("Saved ") }; editing = null },
            onDelete = { scope.launch { app.repo.deleteSite(site) }; editing = null })
        return
    }

    Screen(
        title = tr("Supplier database", "Supplier database"),
        subtitle = "${sites.size} suppliers / websites",
        onBack = { nav.popBackStack() },
        floating = {
            ExtendedFloatingActionButton(onClick = { editing = SiteEntity(name = "", homeUrl = "https://", sort = sites.size + 1) },
                icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Supplier") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Suppliers", "${sites.size}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.Storefront)
                    StatTile("Auto price", "${sites.count { it.platform == Platform.SHOPIFY }}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.Bolt)
                    StatTile("Products", "${productCounts.values.sum()}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.Inventory2)
                }
            }
            item {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search name, URL, city, notes") }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
            }
            item {
                Wrap(gap = 6.dp) {
                    (listOf("All") + supplierCategories).forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) }) }
                }
            }
            if (shown.isEmpty()) item { EmptyState("", "No suppliers", tr("Save every website / wholesaler you buy from — URL, contact, notes.", "Har website / wholesaler save karein — URL, contact, notes.")) }
            items(shown, key = { it.id }) { site ->
                val count = productCounts[UrlValidator.host(site.homeUrl)] ?: 0
                SCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Wrap {
                                Text(site.name, style = MaterialTheme.typography.titleSmall)
                                Pill(when (site.platform) { Platform.SHOPIFY -> "Auto price"; Platform.DARAZ -> "Daraz"; else -> "Website" })
                                if (site.category.isNotBlank()) Pill(site.category, MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(site.homeUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val meta = listOfNotNull(site.city.ifBlank { null }, site.phone.ifBlank { null }, if (count > 0) "$count products" else null).joinToString(" • ")
                            if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (site.rating > 0) Text("★".repeat(site.rating) + "☆".repeat(5 - site.rating), color = Gold, style = MaterialTheme.typography.labelMedium)
                            if (site.notes.isNotBlank()) Text(site.notes, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(checked = site.enabled, onCheckedChange = { v -> scope.launch { app.repo.saveSite(site.copy(enabled = v)) } })
                    }
                    Wrap(gap = 2.dp) {
                        TextButton(onClick = { nav.navigate(Routes.browser(site.saleUrl.ifBlank { site.homeUrl })) }) { Text("Open") }
                        if (site.platform != Platform.OTHER) TextButton(onClick = { nav.navigate(Routes.deals(site.id, "")) }) { Text("Deals") }
                        if (site.phone.isNotBlank()) TextButton(onClick = {
                            val d = site.phone.filter { it.isDigit() }.let { if (it.startsWith("0")) "92" + it.drop(1) else it }
                            ctx.openExternal("https://wa.me/$d")
                        }) { Text("WhatsApp") }
                        TextButton(onClick = { editing = site }) { Text("Edit") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SupplierEditor(site: SiteEntity, onClose: () -> Unit, onSave: (SiteEntity) -> Unit, onDelete: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var name by remember(site.id) { mutableStateOf(site.name) }
    var home by remember(site.id) { mutableStateOf(site.homeUrl) }
    var sale by remember(site.id) { mutableStateOf(site.saleUrl) }
    var search by remember(site.id) { mutableStateOf(site.searchUrl) }
    var platform by remember(site.id) { mutableStateOf(site.platform) }
    var role by remember(site.id) { mutableStateOf(site.role) }
    var category by remember(site.id) { mutableStateOf(site.category.ifBlank { supplierCategories.first() }) }
    var city by remember(site.id) { mutableStateOf(site.city) }
    var phone by remember(site.id) { mutableStateOf(site.phone) }
    var notes by remember(site.id) { mutableStateOf(site.notes) }
    var rating by remember(site.id) { mutableIntStateOf(site.rating) }
    var detecting by remember { mutableStateOf(false) }

    fun autoFill() {
        val c = UrlValidator.validate(home)
        if (c !is UrlCheck.Valid) { ctx.toast("URL?"); return }
        val host = UrlValidator.host(c.url)
        val base = "https://" + (if (c.url.contains("://www.")) "www." else "") + host
        home = base
        if (name.isBlank()) name = host.substringBefore('.').replaceFirstChar { it.uppercase() }
        detecting = true
        scope.launch {
            platform = detectPlatform(base)
            detecting = false
            when (platform) {
                Platform.SHOPIFY -> {
                    if (sale.isBlank()) sale = "$base/collections/all"
                    if (search.isBlank()) search = "$base/search?q={q}"
                    ctx.toast("Shopify store — automatic price alerts + Deal Scanner ON")
                }
                Platform.DARAZ -> if (search.isBlank()) search = "https://www.daraz.pk/catalog/?q={q}"
                else -> if (search.isBlank()) search = "https://www.google.com/search?q=site%3A" + URLEncoder.encode(host, "UTF-8") + "+{q}"
            }
        }
    }

    Screen(title = if (site.id == 0L) "New supplier" else "Edit supplier", onBack = onClose, actions = {
        TextButton(onClick = {
            if (name.isBlank() || !home.startsWith("http")) ctx.toast("Name + URL")
            else onSave(site.copy(name = name.trim(), homeUrl = home.trim(), saleUrl = sale.trim(), searchUrl = search.trim(), platform = platform,
                category = category, city = city.trim(), phone = phone.trim(), notes = notes.trim(), rating = rating, role = role))
        }) { Text("Save") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Website")
            Text(tr("Type the supplier name — the website is suggested automatically.", "Supplier ka naam likhein — website khud suggest hogi."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.saleone.ui.SupplierField(name, { name = it }, { pick -> home = pick.url; platform = pick.platform; if (sale.isBlank()) sale = pick.url },
                label = "Supplier name *", autoSave = false)
            Field(home, { home = it }, "Website URL *", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            OutlinedButton(onClick = { autoFill() }, enabled = !detecting, modifier = Modifier.fillMaxWidth()) {
                Text(if (detecting) "Checking…" else "Auto-detect (Shopify / Daraz / other)")
            }
            Field(sale, { sale = it }, "Sale / deals page URL", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            Field(search, { search = it }, "Search URL ({q} = keyword)", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
            Dropdown("Type", Platform.all, platform, { platform = it }, display = { when (it) { Platform.SHOPIFY -> "Shopify (auto price)"; Platform.WOO -> "WooCommerce"; Platform.DARAZ -> "Daraz"; else -> "Other website" } })
            Dropdown("Role", com.saleone.data.SiteRole.all, role, { role = it }, display = { com.saleone.data.SiteRole.label(it) + if (com.saleone.data.SiteRole.tracked(it)) " — tracked in Competitor intel" else "" })
            SectionTitle("Business details")
            Dropdown("Category", supplierCategories, category, { category = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(city, { city = it }, "City", Modifier.weight(1f))
                Field(phone, { phone = it }, "Phone / WhatsApp", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
            }
            Text("Rating", style = MaterialTheme.typography.labelLarge)
            Row {
                (1..5).forEach { i ->
                    TextButton(onClick = { rating = if (rating == i) 0 else i }) { Text(if (i <= rating) "★" else "☆", color = Gold, style = MaterialTheme.typography.headlineSmall) }
                }
            }
            Field(notes, { notes = it }, "Notes (delivery time, payment terms, contact person…)", singleLine = false, minLines = 3)
            Button(onClick = {
                if (name.isBlank() || !home.startsWith("http")) ctx.toast("Name + URL")
                else onSave(site.copy(name = name.trim(), homeUrl = home.trim(), saleUrl = sale.trim(), searchUrl = search.trim(), platform = platform,
                    category = category, city = city.trim(), phone = phone.trim(), notes = notes.trim(), rating = rating, role = role))
            }, modifier = Modifier.fillMaxWidth()) { Text("Save supplier", fontWeight = FontWeight.Bold) }
            if (site.id != 0L) TextButton(onClick = onDelete) { Text("Delete supplier", color = Negative) }
            Gap(24.dp)
            Spacer(Modifier.width(1.dp))
        }
    }
}
