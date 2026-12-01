package com.saleone.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.BuildConfig
import com.saleone.core.BackupManager
import com.saleone.core.Dates
import com.saleone.data.CategoryEntity
import com.saleone.ui.BrandLogo
import com.saleone.ui.FbTopBar
import com.saleone.ui.Field
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.theme.Negative
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class MenuItem(val icon: ImageVector, val title: String, val sub: String, val route: String)

/** MANAGE — Facebook "Menu" style hub for every business module. */
@Composable
fun ManageScreen(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val unread by app.repo.unreadAlerts().collectAsState(initial = 0)
    val shortcuts = listOf(
        MenuItem(Icons.Outlined.AddBox, tr("New listing", "Nayi listing"), "", Routes.wizard()),
        MenuItem(Icons.Outlined.Brush, tr("Posters", "Posters"), "", Routes.poster(0)),
        MenuItem(Icons.Outlined.Insights, tr("Profit", "Profit"), "", Routes.PROFIT),
        MenuItem(Icons.Outlined.NotificationsNone, tr("Alerts", "Alerts") + if (unread > 0) " ($unread)" else "", "", Routes.ALERTS)
    )
    val groups = listOf(
        tr("Business", "Business") to listOf(
            MenuItem(Icons.Outlined.TrackChanges, tr("Goal coach (\$${s.usdGoal}/month)", "Goal coach (\$${s.usdGoal}/mahina)"), tr("Daily plan to hit your income goal", "Income goal ke liye rozana plan"), Routes.GOAL),
            MenuItem(Icons.Outlined.Radar, tr("Competitor intel", "Competitor intel"), tr("Japan, Umar, Bismillah prices, stock, new products", "Japan, Umar, Bismillah ki prices, stock, naye products"), Routes.INTEL),
            MenuItem(Icons.Outlined.LibraryBooks, tr("Product library", "Product library"), tr("All tracked products, high/low prices, SEO", "Saare products, high/low prices, SEO"), Routes.LIBRARY),
            MenuItem(Icons.Outlined.Bookmarks, tr("Saved FB ads", "Save kiye FB ads"), tr("Ads from the Ads Library with days running", "Ads Library ke ads, kitne din se chal rahe"), Routes.ADS),
            MenuItem(Icons.Outlined.Storefront, tr("Mini store", "Mini store"), tr("Shop card for WhatsApp + Marketplace photo packs", "WhatsApp shop card + Marketplace photo pack"), Routes.STORE),
            MenuItem(Icons.Outlined.Brush, tr("My posters", "Mere posters"), tr("Update posters when prices change", "Price badle to posters update"), Routes.POSTERS),
            MenuItem(Icons.Outlined.Assessment, tr("Weekly CEO report", "Haftawar CEO report"), tr("Profit, orders, top products — PDF", "Profit, orders, behtareen products — PDF"), Routes.REPORT),
            MenuItem(Icons.Outlined.Groups, tr("Customers", "Customers"), tr("Repeat buyers, call or WhatsApp", "Dobara khareedne wale, call ya WhatsApp"), Routes.CUSTOMERS),
            MenuItem(Icons.Outlined.Forum, tr("WhatsApp sales kit", "WhatsApp sales kit"), tr("Deals broadcast and ready replies", "Deals bhejein aur tayyar jawab"), Routes.WHATSAPP),
            MenuItem(Icons.Outlined.Whatshot, tr("Trends & Ads Library", "Trends & Ads Library"), tr("Google Trends Pakistan, FB Ads Library", "Google Trends Pakistan, FB Ads Library"), Routes.TRENDS),
            MenuItem(Icons.Outlined.PhotoLibrary, tr("Gallery", "Gallery"), tr("All edited photos and posters", "Saari edit ki hui photos aur posters"), Routes.GALLERY),
            MenuItem(Icons.Outlined.MenuBook, tr("Catalogue Studio", "Catalogue Studio"), tr("PDF catalogue for customers", "Customers ke liye PDF catalogue"), Routes.CATALOGUE),
            MenuItem(Icons.Outlined.Storefront, tr("Suppliers & websites", "Suppliers & websites"), tr("Supplier database, sale pages, adapters", "Supplier database, sale pages"), Routes.SITES),
            MenuItem(Icons.Outlined.Category, tr("Category manager", "Category manager"), tr("Categories, subcategories and keywords", "Categories, subcategories aur keywords"), Routes.CATEGORIES),
            MenuItem(Icons.Outlined.ViewList, tr("All products", "Saare products"), tr("Full product list and search", "Mukammal list aur search"), Routes.PRODUCTS_ALL),
            MenuItem(Icons.Outlined.LocalOffer, tr("Deals & sale pages", "Deals & sale pages"), tr("Saved deals and trending sales", "Save deals aur trending sales"), Routes.RADAR)
        ),
        tr("Settings", "Settings") to listOf(
            MenuItem(Icons.Outlined.Calculate, tr("Pricing settings", "Pricing settings"), tr("Delivery, COD fee, margin, rounding", "Delivery, COD fee, margin, rounding"), Routes.SETTINGS),
            MenuItem(Icons.Outlined.Business, tr("Business profile & courier", "Business profile & courier"), s.businessName.ifBlank { tr("Name, phone, city, delivery text", "Naam, phone, sheher, delivery") }, Routes.SETTINGS),
            MenuItem(Icons.Outlined.Palette, tr("Themes & language", "Themes & zubaan"), tr("Blue, white and premium themes", "Blue, white aur premium themes"), Routes.SETTINGS)
        ),
        tr("Data", "Data") to listOf(
            MenuItem(Icons.Outlined.Backup, tr("Backup & restore", "Backup & restore"), tr("Save everything to one file", "Sab kuch ek file mein"), Routes.BACKUP),
            MenuItem(Icons.Outlined.FileDownload, tr("Data export", "Data export"), tr("Products and orders as CSV", "Products aur orders CSV"), Routes.BACKUP),
            MenuItem(Icons.AutoMirrored.Outlined.ReceiptLong, tr("Activity log", "Activity log"), tr("Everything that changed", "Jo kuch badla"), Routes.ACTIVITY)
        ),
        tr("Help", "Madad") to listOf(
            MenuItem(Icons.AutoMirrored.Outlined.HelpOutline, tr("Help & guide", "Help & guide"), tr("English and Roman Urdu", "English aur Roman Urdu"), Routes.HELP),
            MenuItem(Icons.Outlined.Settings, tr("All settings", "Saari settings"), "", Routes.SETTINGS),
            MenuItem(Icons.Outlined.Info, tr("About", "About"), "Tayyab Business Intelligence", Routes.ABOUT)
        )
    )
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FbTopBar(title = tr("Manage", "Manage"), actions = listOf(Triple(Icons.Outlined.Settings, "Settings", { nav.navigate(Routes.SETTINGS) })))
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SCard(onClick = { nav.navigate(Routes.SETTINGS) }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandLogo(48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.businessName.ifBlank { "Sale One" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(listOf(s.city, s.phone).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { tr("Set up your business profile", "Apna business profile banayein") },
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    shortcuts.forEach { m ->
                        SCard(Modifier.weight(1f), onClick = { nav.navigate(m.route) }, padding = 10.dp) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                                Icon(m.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(m.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            groups.forEach { (title, list) ->
                item { Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 6.dp)) }
                item {
                    SCard(padding = 0.dp) {
                        list.forEachIndexed { i, m ->
                            MenuRow(m) { nav.navigate(m.route) }
                            if (i < list.lastIndex) HorizontalDivider(Modifier.padding(start = 62.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
            item {
                Text("Sale One v${BuildConfig.VERSION_NAME}\nPrepared by Tayyab Shoukat | Business Intelligence", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun MenuRow(m: MenuItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            Icon(m.icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, style = MaterialTheme.typography.titleSmall)
            if (m.sub.isNotBlank()) Text(m.sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ Category manager
@Composable
fun CategoryManagerScreen(nav: NavHostController) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val all by app.repo.categories().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    val parents = all.filter { it.parentId == null }.sortedWith(compareBy({ it.sort }, { it.name }))

    Screen(title = tr("Category manager", "Category manager"), subtitle = tr("Used for auto-detecting product categories", "Product category khud pehchanne ke liye"), onBack = { nav.popBackStack() }, actions = {
        IconButton(onClick = { editing = CategoryEntity(name = "") }) { Icon(Icons.Outlined.Add, "Add category") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(parents, key = { it.id }) { p ->
                val subs = all.filter { it.parentId == p.id }.sortedWith(compareBy({ it.sort }, { it.name }))
                SCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { editing = CategoryEntity(name = "", parentId = p.id) }) { Icon(Icons.Outlined.Add, "Add subcategory") }
                        IconButton(onClick = { editing = p }) { Icon(Icons.Outlined.Edit, "Edit") }
                        IconButton(onClick = { deleting = p }) { Icon(Icons.Outlined.Delete, "Delete", tint = Negative) }
                    }
                    subs.forEach { c ->
                        Row(Modifier.fillMaxWidth().clickable { editing = c }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.bodyMedium)
                                if (c.keywords.isNotBlank()) Text(c.keywords, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { deleting = c }) { Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
    editing?.let { c ->
        var name by remember(c) { mutableStateOf(c.name) }
        var keywords by remember(c) { mutableStateOf(c.keywords) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (c.id == 0L) (if (c.parentId == null) tr("New category", "Nayi category") else tr("New subcategory", "Nayi subcategory")) else tr("Edit", "Edit")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(name, { name = it }, tr("Name", "Naam"))
                    Field(keywords, { keywords = it }, tr("Keywords (comma separated)", "Keywords (comma se alag)"), singleLine = false, minLines = 2)
                }
            },
            confirmButton = { Button(onClick = { if (name.isNotBlank()) scope.launch { app.repo.saveCategory(c.copy(name = name.trim(), keywords = keywords.trim())); editing = null } }) { Text(tr("Save", "Save")) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Cancel", "Cancel")) } }
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("Delete ${c.name}?", "${c.name} delete karein?")) },
            text = { Text(if (c.parentId == null) tr("Its subcategories will also be deleted. Products keep their saved category text.", "Iski subcategories bhi delete hongi. Products ka category text rahega.") else tr("Products keep their saved category text.", "Products ka category text rahega.")) },
            confirmButton = { TextButton(onClick = { scope.launch { app.repo.deleteCategory(c); deleting = null } }) { Text(tr("Delete", "Delete"), color = Negative) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("Cancel", "Cancel")) } }
        )
    }
}

// ------------------------------------------------------------------ Backup, restore & export
@Composable
fun BackupScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    val stamp = remember { Dates.format(System.currentTimeMillis(), "yyyyMMdd-HHmm") }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val r = runCatching { withContext(Dispatchers.IO) { BackupManager.export(ctx, app.db, uri) } }
            busy = false
            ctx.toast(r.fold({ "Backup saved ($it files)" }, { "Backup failed: ${it.message}" }))
            if (r.isSuccess) app.repo.log("BACKUP", "Backup saved")
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmRestore = uri }
    val productsCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val r = runCatching { BackupManager.exportCsv(ctx, app.db, uri, "products") }
            ctx.toast(r.fold({ "$it products exported" }, { "Export failed: ${it.message}" }))
        }
    }
    val ordersCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val r = runCatching { BackupManager.exportCsv(ctx, app.db, uri, "orders") }
            ctx.toast(r.fold({ "$it orders exported" }, { "Export failed: ${it.message}" }))
        }
    }

    Screen(title = tr("Backup & export", "Backup & export"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SCard {
                    Text(tr("Full backup", "Mukammal backup"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Products, suppliers, prices, orders, leads, settings and your edited images in one .zip file. Keep it in Google Drive or WhatsApp to yourself.",
                        "Products, suppliers, prices, orders, leads, settings aur edit ki hui images ek .zip file mein. Google Drive ya WhatsApp par khud ko bhej dein."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { backupLauncher.launch("SaleOne-backup-$stamp.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Backup, null); Spacer(Modifier.width(8.dp)); Text(if (busy) tr("Working…", "Ho raha hai…") else tr("Create backup", "Backup banayein"))
                    }
                }
            }
            item {
                SCard {
                    Text(tr("Restore", "Restore"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Replaces all current data with the backup file. The app restarts after restoring.", "Mojooda sara data backup file se badal jayega. Restore ke baad app dobara khulegi."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Restore, null); Spacer(Modifier.width(8.dp)); Text(tr("Restore from file", "File se restore"))
                    }
                }
            }
            item {
                SCard {
                    Text(tr("Data export (CSV)", "Data export (CSV)"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Opens in Excel or Google Sheets.", "Excel ya Google Sheets mein khulti hai."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { productsCsv.launch("SaleOne-products-$stamp.csv") }, modifier = Modifier.weight(1f)) { Text(tr("Products", "Products")) }
                        OutlinedButton(onClick = { ordersCsv.launch("SaleOne-orders-$stamp.csv") }, modifier = Modifier.weight(1f)) { Text(tr("Orders", "Orders")) }
                    }
                }
            }
        }
    }
    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(tr("Restore this backup?", "Ye backup restore karein?")) },
            text = { Text(tr("All current data will be replaced. Make a backup first if you are not sure.", "Mojooda sara data badal jayega. Yaqeen na ho to pehle backup bana lein.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    scope.launch {
                        val r = runCatching { withContext(Dispatchers.IO) { BackupManager.restore(ctx, uri) } }
                        r.exceptionOrNull()?.let { ctx.toast("Restore failed: ${it.message}") }
                    }
                }) { Text(tr("Restore", "Restore"), color = Negative) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(tr("Cancel", "Cancel")) } }
        )
    }
}

// ------------------------------------------------------------------ Activity log
@Composable
fun ActivityScreen(nav: NavHostController) {
    val app = LocalApp.current
    val list by remember { app.repo.activity(300) }.collectAsState(initial = emptyList())
    Screen(title = tr("Activity log", "Activity log"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty()) item { SCard { Text(tr("No activity yet.", "Abhi koi activity nahi."), style = MaterialTheme.typography.bodySmall) } }
            val byDay = list.groupBy { Dates.format(it.at) }
            byDay.forEach { (day, entries) ->
                item(key = "d$day") { SectionTitle(day) }
                item(key = "c$day") {
                    SCard(padding = 10.dp) {
                        entries.forEach { a ->
                            Row(Modifier.fillMaxWidth().clickable(enabled = a.productId != null) { a.productId?.let { nav.navigate(Routes.product(it)) } }.padding(vertical = 6.dp)) {
                                Text(Dates.format(a.at, "HH:mm"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(44.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.message, style = MaterialTheme.typography.bodySmall)
                                    Text(a.kind.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
