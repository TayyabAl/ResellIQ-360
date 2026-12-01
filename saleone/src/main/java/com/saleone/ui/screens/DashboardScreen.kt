package com.saleone.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PublishedWithChanges
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Dates
import com.saleone.data.CodStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductStatus
import com.saleone.domain.OrderMath
import com.saleone.domain.TrendScore
import com.saleone.ui.AnimatedMoney
import com.saleone.ui.FbTopBar
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.switchTab
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.tr
import java.util.Calendar

private data class Kpi(val label: String, val value: String, val icon: ImageVector, val color: Color, val onClick: () -> Unit)

/** HOME — business dashboard. Every figure is calculated from the local database. */
@Composable
fun DashboardScreen(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val ideas by app.repo.ideas().collectAsState(initial = emptyList())
    val activity by remember { app.repo.activity(8) }.collectAsState(initial = emptyList())
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    val unread by app.repo.unreadAlerts().collectAsState(initial = 0)
    val sitesList by app.repo.sites().collectAsState(initial = emptyList())
    val theme = LocalSaleTheme.current
    val primary = MaterialTheme.colorScheme.primary

    val active = rows.filter { it.status != ProductStatus.ARCHIVED }
    val drafts = active.count { stageOf(it) == Stage.DRAFT }
    val ready = active.count { stageOf(it) == Stage.READY }
    val live = active.count { stageOf(it) == Stage.LIVE }
    val delivered = orders.count { it.status == OrderStatus.DELIVERED }
    val returned = orders.count { it.status == OrderStatus.RETURNED }
    val codPending = Insights.codPending(orders)
    val estProfit = orders.filter { Insights.isOpen(it) || (it.status == OrderStatus.DISPATCHED) }.sumOf { OrderMath.actualProfit(it) }
    val plan = remember(s, rows, orders, leads) { goalPlanFor(s, rows, orders, leads) }
    val actions = todayActions(nav, plan, rows, orders, leads)
    val netAll = orders.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }.sumOf { OrderMath.actualProfit(it) }
    val attention = active.filter { Insights.lossRisk(it, s) || Insights.isStale(it, s) || stageOf(it) == Stage.DRAFT }.take(4)
    val bestDeals = ideas.map { it to TrendScore.score(it.price, it.oldPrice, it.soldInfo, 0, it.starred) }.sortedByDescending { it.second }.take(5)
    val recent = rows.sortedByDescending { it.createdAt }.take(6)

    val kpis = listOf(
        Kpi(tr("Products", "Products"), "${active.size}", Icons.Outlined.Inventory2, primary) { nav.switchTab(Routes.PRODUCTS) },
        Kpi(tr("Need approval", "Approval baqi"), "$drafts", Icons.Outlined.PublishedWithChanges, Warning) { nav.switchTab(Routes.PRODUCTS) },
        Kpi(tr("Ready to publish", "Publish ke liye"), "$ready", Icons.Outlined.TaskAlt, primary) { nav.switchTab(Routes.PRODUCTS) },
        Kpi(tr("Active listings", "Active listings"), "$live", Icons.Outlined.Storefront, Positive) { nav.switchTab(Routes.PRODUCTS) },
        Kpi(tr("Total orders", "Total orders"), "${orders.size}", Icons.Outlined.LocalShipping, primary) { nav.switchTab(Routes.ORDERS) },
        Kpi(tr("Pending COD", "COD baqi"), money(codPending), Icons.Outlined.Payments, Warning) { app.pendingSalesTab = 1; nav.switchTab(Routes.ORDERS) },
        Kpi(tr("Delivered", "Delivered"), "$delivered", Icons.Outlined.TaskAlt, Positive) { app.pendingSalesTab = 1; nav.switchTab(Routes.ORDERS) },
        Kpi(tr("Returned", "Returned"), "$returned", Icons.Outlined.Undo, Negative) { app.pendingSalesTab = 1; nav.switchTab(Routes.ORDERS) },
        Kpi(tr("Estimated profit", "Andaza profit"), money(estProfit), Icons.Outlined.TrendingUp, primary) { nav.navigate(Routes.PROFIT) },
        Kpi(tr("Actual net profit", "Asal net profit"), money(netAll), Icons.Outlined.Payments, if (netAll >= 0) Positive else Negative) { nav.navigate(Routes.PROFIT) }
    )

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FbTopBar(
            actions = listOf(
                Triple(Icons.Outlined.AddBox, "New", { nav.navigate(Routes.wizard()) }),
                Triple(Icons.Outlined.Search, "Search", { nav.switchTab(Routes.DISCOVER) }),
                Triple(Icons.Outlined.Whatshot, "Trends", { nav.navigate(Routes.TRENDS) }),
                Triple(Icons.Outlined.Notifications, "Alerts", { nav.navigate(Routes.ALERTS) })
            ),
            badgeOn = "Alerts", badge = unread
        )
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { GoalCard(s, plan) { nav.navigate(Routes.GOAL) } }
            if (actions.isNotEmpty()) {
                item { SectionTitle(tr("Today's plan", "Aaj ka plan"), action = tr("Goal coach", "Goal coach"), onAction = { nav.navigate(Routes.GOAL) }) }
                item { SCard { actions.take(4).forEach { TodayActionRow(it) } } }
            }
            item { RadarCard(nav) }
            // KPI grid (2 columns)
            items(kpis.chunked(2)) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k -> KpiCard(k, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (attention.isNotEmpty()) {
                item { SectionTitle(tr("Products requiring attention", "Tawajjoh talab products")) }
                items(attention, key = { "att${it.id}" }) { p ->
                    val reason = when {
                        Insights.lossRisk(p, s) -> tr("Losing money — update price", "Nuksan — price update karein") to Negative
                        Insights.isStale(p, s) -> tr("Old listing — repost", "Purani listing — repost karein") to Warning
                        else -> tr("Draft — finish & approve", "Draft — mukammal karke approve karein") to primary
                    }
                    SCard(onClick = { if (stageOf(p) == Stage.DRAFT) nav.navigate(Routes.wizard(p.id)) else nav.navigate(Routes.product(p.id)) }, padding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumb(p.mainImage, 44.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(reason.first, style = MaterialTheme.typography.labelSmall, color = reason.second)
                            }
                            Icon(Icons.Outlined.WarningAmber, null, tint = reason.second, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            if (bestDeals.isNotEmpty()) {
                item { SectionTitle(tr("Today's best deals", "Aaj ki behtareen deals"), action = tr("All", "Sab"), onAction = { nav.navigate(Routes.RADAR) }) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(bestDeals) { (idea, score) ->
                            SCard(Modifier.width(160.dp), onClick = { if (idea.url.isNotBlank()) nav.navigate(Routes.wizard(0, idea.url)) }, padding = 10.dp) {
                                Thumb(idea.imageUrl.ifBlank { null }, 140.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(money(idea.price), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(idea.title, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
                                Text("Score $score/100 • ${idea.site}", style = MaterialTheme.typography.labelSmall, color = primary, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle(tr("Recent discoveries", "Naye products"), action = tr("All", "Sab"), onAction = { nav.switchTab(Routes.PRODUCTS) }) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recent, key = { "r${it.id}" }) { p ->
                            Column(Modifier.width(120.dp).clickable { nav.navigate(Routes.product(p.id)) }) {
                                Thumb(p.mainImage, 120.dp)
                                Text(p.title, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            item {
                SCard {
                    Text(tr("Monthly revenue", "Mahana revenue"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(10.dp))
                    RevenueChart(monthlyRevenue(orders, 6))
                }
            }
            item {
                val byCat = remember(orders, rows) {
                    val cat = rows.associate { it.id to it.bizCategory.ifBlank { "Uncategorised" } }
                    orders.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }
                        .groupBy { cat[it.productId] ?: "Other" }
                        .map { (k, v) -> k to v.sumOf { OrderMath.actualProfit(it) } }.sortedByDescending { it.second }.take(5)
                }
                val catCounts = remember(rows) { rows.groupBy { it.bizCategory.ifBlank { "Uncategorised" } }.mapValues { it.value.size }.toList().sortedByDescending { it.second }.take(5) }
                SCard {
                    Text(tr("Category performance", "Category performance"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    if (byCat.isEmpty()) {
                        if (catCounts.isEmpty()) Text(tr("No data yet", "Abhi data nahi"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        catCounts.forEach { (c, n) -> BarRow(c, "$n products", n.toFloat() / (catCounts.maxOf { it.second }).coerceAtLeast(1)) }
                    } else {
                        val max = byCat.maxOf { kotlin.math.abs(it.second) }.coerceAtLeast(1)
                        byCat.forEach { (c, v) -> BarRow(c, money(v), kotlin.math.abs(v).toFloat() / max) }
                    }
                }
            }
            item {
                val suppliers = remember(rows, sitesList) {
                    // products per supplier (cheapest source site) — from the database
                    rows.filter { it.sourceCount > 0 }.size to sitesList.size
                }
                SCard(onClick = { nav.navigate(Routes.SITES) }) {
                    Text(tr("Supplier performance", "Supplier performance"), style = MaterialTheme.typography.titleSmall)
                    SupplierPerformance()
                    Text(tr("${suppliers.second} suppliers • ${suppliers.first} products sourced", "${suppliers.second} suppliers • ${suppliers.first} products sourced"),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionTitle(tr("Recent activity", "Haal hi ki activity"), action = tr("All", "Sab"), onAction = { nav.navigate(Routes.ACTIVITY) }) }
            if (activity.isEmpty()) item {
                SCard { Text(tr("Activity appears here as you add products, set prices and take orders.", "Products, prices aur orders ke sath activity yahan nazar aayegi."), style = MaterialTheme.typography.bodySmall) }
            }
            items(activity, key = { "a${it.id}" }) { a -> ActivityRow(a) }
            item {
                Text("Prepared by Tayyab Shoukat | Business Intelligence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun KpiCard(k: Kpi, modifier: Modifier) {
    SCard(modifier, onClick = k.onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(k.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(k.icon, null, tint = k.color, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(k.value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(k.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun BarRow(label: String, value: String, fraction: Float) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.labelMedium)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
private fun SupplierPerformance() {
    val app = LocalApp.current
    val data by remember {
        kotlinx.coroutines.flow.flow {
            val sources = app.db.sources().all()
            val rows = sources.groupBy { it.site }.map { (site, list) ->
                val products = list.map { it.productId }.distinct().size
                val avg = list.mapNotNull { it.price }.takeIf { it.isNotEmpty() }?.average()?.toLong()
                Triple(site, products, avg)
            }.sortedByDescending { it.second }.take(5)
            emit(rows)
        }
    }.collectAsState(initial = emptyList())
    if (data.isEmpty()) Text(tr("Add supplier prices to see this.", "Supplier prices add karein."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val max = (data.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    data.forEach { (site, n, avg) -> BarRow(site, "$n • avg ${money(avg)}", n.toFloat() / max) }
}

@Composable
fun ActivityRow(a: com.saleone.data.ActivityEntity) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(a.message, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${a.kind.lowercase().replaceFirstChar { it.uppercase() }} • ${Dates.formatDateTime(a.at)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Revenue (delivered orders) for the last [n] months, oldest first. */
fun monthlyRevenue(orders: List<OrderEntity>, n: Int): List<Pair<String, Long>> {
    val cal = Calendar.getInstance()
    return (n - 1 downTo 0).map { i ->
        val c = cal.clone() as Calendar
        c.add(Calendar.MONTH, -i)
        val start = Dates.startOfMonth(c.timeInMillis)
        val end = Dates.addMonths(start, 1)
        Dates.format(start, "MMM") to orders.filter { it.status == OrderStatus.DELIVERED && it.updatedAt in start until end }.sumOf { OrderMath.codDue(it) }
    }
}

@Composable
private fun RevenueChart(data: List<Pair<String, Long>>) {
    val primary = MaterialTheme.colorScheme.primary
    val accent = LocalSaleTheme.current.accent
    val max = (data.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
        val slot = size.width / data.size
        val bw = slot * 0.5f
        data.forEachIndexed { i, (_, v) ->
            val h = (v.toFloat() / max) * size.height * 0.92f
            drawRoundRect(Brush.verticalGradient(listOf(accent, primary)), Offset(i * slot + (slot - bw) / 2, size.height - h), Size(bw, h.coerceAtLeast(3f)), CornerRadius(8f))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        data.forEach { (m, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(m, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (v > 0) Text(compact(v), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun compact(paisa: Long): String {
    val r = paisa / 100
    return when { r >= 1_000_000 -> "%.1fM".format(r / 1_000_000.0); r >= 1_000 -> "%.0fK".format(r / 1_000.0); else -> "$r" }
}

@Suppress("unused")
private fun keepCod() = CodStatus.RECEIVED


@Composable
private fun RadarCard(nav: NavHostController) {
    val app = LocalApp.current
    val events by remember { app.intel.events(3) }.collectAsState(initial = emptyList())
    val unread by remember { app.intel.unread() }.collectAsState(initial = 0)
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val names = sites.associate { it.id to it.name }
    val ur = com.saleone.ui.LocalLang.current == "UR"
    SCard(onClick = { nav.navigate(Routes.INTEL) }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.TrendingUp, null, tint = LocalSaleTheme.current.line, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Competitor radar", "Competitor radar"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (unread > 0) Text(tr("$unread new", "$unread naye"), style = MaterialTheme.typography.labelMedium, color = Negative)
        }
        if (events.isEmpty()) Text(tr("Track Japan, Umar, Bismillah: prices, sales, stock and new products. Tap to sync.", "Japan, Umar, Bismillah track karein: prices, sale, stock aur naye products. Sync ke liye tap karein."),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        events.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${names[e.siteId].orEmpty()} • ${if (ur) com.saleone.data.IntelKind.labelUr(e.kind) else com.saleone.data.IntelKind.label(e.kind)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                e.newValue?.let { Text(money(it), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
