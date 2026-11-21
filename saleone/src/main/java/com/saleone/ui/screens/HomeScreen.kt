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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Dates
import com.saleone.data.AlertKind
import com.saleone.data.AppSettings
import com.saleone.data.CodStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.domain.FlowEngine
import com.saleone.domain.FlowStep
import com.saleone.domain.OrderMath
import com.saleone.domain.PricingEngine
import com.saleone.domain.PricingInput
import com.saleone.ui.ActionTile
import com.saleone.ui.AnimatedMoney
import com.saleone.ui.BrandLogo
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.Thumb
import com.saleone.ui.Wordmark
import com.saleone.ui.money
import com.saleone.ui.switchTab
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.work.PriceWatchWorker

object Insights {
    const val DAY = 24L * 60 * 60 * 1000

    fun isStale(p: ProductRow, s: AppSettings, now: Long = System.currentTimeMillis()): Boolean =
        p.status == ProductStatus.LISTED && p.listedAt != null && now - p.listedAt >= s.staleDays * DAY

    fun input(cost: Long, s: AppSettings) = PricingInput(
        cost = cost, delivery = s.deliveryCost, packaging = s.packaging, codFeeBp = s.codFeeBp, returnRiskBp = s.returnRiskBp,
        targetMarginBp = s.targetMarginBp, minProfit = s.minProfit, roundStep = s.roundStep, end99 = s.end99
    )

    fun profit(p: ProductRow, s: AppSettings): Long? {
        val price = p.myPrice ?: return null
        val cost = p.bestCost ?: return null
        return PricingEngine.profitAt(price, input(cost, s))
    }

    fun lossRisk(p: ProductRow, s: AppSettings): Boolean {
        if (p.status == ProductStatus.ARCHIVED || p.status == ProductStatus.SOLD_OUT) return false
        val pr = profit(p, s) ?: return false
        return pr < s.minProfit
    }

    fun isOpen(o: OrderEntity) = o.status !in listOf(OrderStatus.DELIVERED, OrderStatus.RETURNED, OrderStatus.CANCELLED)

    fun codPending(orders: List<OrderEntity>): Long = orders
        .filter { (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.DISPATCHED) && it.codStatus != CodStatus.RECEIVED }
        .sumOf { OrderMath.codDue(it) }

    fun monthProfit(orders: List<OrderEntity>, now: Long = System.currentTimeMillis()): Long {
        val start = Dates.startOfMonth(now)
        return orders.filter { it.updatedAt >= start && (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED) }
            .sumOf { OrderMath.actualProfit(it) }
    }

    fun imageCount(p: ProductRow) = p.images.lineSequence().count { it.isNotBlank() }

    fun flow(p: ProductRow, orders: List<OrderEntity>) =
        FlowEngine.state(p.sourceCount, p.myPrice, imageCount(p), p.status, orders.filter { it.productId == p.id })
}

@Composable
fun HomeScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val alerts by app.repo.alerts().collectAsState(initial = emptyList())
    val unread by app.repo.unreadAlerts().collectAsState(initial = 0)
    val theme = LocalSaleTheme.current

    val active = remember(rows) { rows.filter { it.status != ProductStatus.ARCHIVED } }
    val listed = remember(rows) { rows.count { it.status == ProductStatus.LISTED } }
    val stale = remember(rows, s) { rows.filter { Insights.isStale(it, s) } }
    val loss = remember(rows, s) { rows.filter { Insights.lossRisk(it, s) } }
    val openOrders = remember(orders) { orders.count { Insights.isOpen(it) } }
    val codPending = remember(orders) { Insights.codPending(orders) }
    val monthProfit = remember(orders) { Insights.monthProfit(orders) }
    val nextTasks = remember(active, orders) {
        active.mapNotNull { p -> Insights.flow(p, orders).next?.takeIf { it.no <= 4 }?.let { p to it } }.take(3)
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- Brand header ----------
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(42.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Wordmark(MaterialTheme.colorScheme.onBackground, accent = MaterialTheme.colorScheme.primary)
                    Text("by Tayyab Business Intelligence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { nav.navigate(Routes.ALERTS) }) {
                    BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Alerts")
                    }
                }
            }
        }
        // ---------- Hero ----------
        item {
            val on = theme.onGradient
            GradientCard {
                Text("Assalam o Alaikum, ${s.businessName} 👋", color = on.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Text(com.saleone.ui.tr("Profit this month", "Is mahine ka profit"), color = on.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                AnimatedMoney(monthProfit, MaterialTheme.typography.displaySmall, on)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroChip("Products", "${active.size}", on, Modifier.weight(1f))
                    HeroChip("Listed", "$listed", on, Modifier.weight(1f))
                    HeroChip("Orders", "$openOrders", on, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                val target = s.monthlyTarget.coerceAtLeast(1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(com.saleone.ui.tr("Goal", "Target") + " ${((monthProfit * 100) / target).coerceIn(0L, 999L)}%", color = on, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    LinearProgressIndicator(progress = { (monthProfit.toFloat() / target).coerceIn(0f, 1f) },
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)), color = on, trackColor = on.copy(alpha = 0.25f))
                    Spacer(Modifier.width(8.dp))
                    Text(money(target), color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("COD pending: ${money(codPending)} • ${Dates.format(System.currentTimeMillis(), "EEE, dd MMM")}",
                    color = on.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
            }
        }
        // ---------- Quick actions ----------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(Icons.Filled.Add, "Link se", Modifier.weight(1f)) { nav.navigate(Routes.edit()) }
                    ActionTile(Icons.Filled.Search, "Browser", Modifier.weight(1f)) { nav.navigate(Routes.browser("https://www.google.com")) }
                    ActionTile(Icons.Filled.Star, "Deals", Modifier.weight(1f)) { nav.switchTab(Routes.RADAR) }
                    ActionTile(Icons.AutoMirrored.Filled.Send, "Catalogue", Modifier.weight(1f)) { nav.navigate(Routes.CATALOGUE) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(Icons.Filled.Refresh, "Price check", Modifier.weight(1f)) {
                        PriceWatchWorker.runNow(ctx); ctx.toast("Price check started — see Alerts")
                    }
                    ActionTile(Icons.Filled.ShoppingCart, "New order", Modifier.weight(1f)) { nav.navigate(Routes.order()) }
                    ActionTile(Icons.Filled.Info, "Guide", Modifier.weight(1f)) { nav.navigate(Routes.HELP) }
                    ActionTile(Icons.Filled.Settings, "Gallery", Modifier.weight(1f)) { nav.navigate(Routes.GALLERY) }
                }
            }
        }
        // ---------- Framework pipeline ----------
        item {
            Column {
                SectionTitle(com.saleone.ui.tr("Business framework", "Business framework"), action = "Guide", onAction = { nav.navigate(Routes.HELP) })
                Text(com.saleone.ui.tr("Every product moves through 6 steps. Tap a step to work on it.", "Har product in 6 steps se guzarta hai. Tap karke us step par jayein."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            val total = active.size.coerceAtLeast(1)
            val counts = listOf(
                FlowStep.SOURCE to active.count { it.sourceCount > 0 },
                FlowStep.PRICE to active.count { it.myPrice != null },
                FlowStep.MEDIA to active.count { Insights.imageCount(it) > 0 },
                FlowStep.LIST to listed,
                FlowStep.SELL to openOrders,
                FlowStep.CASH to orders.count { it.codStatus == CodStatus.RECEIVED }
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                counts.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (step, n) ->
                            PipelineCard(step, n, if (step.no <= 4) n / total.toFloat() else null, Modifier.weight(1f)) {
                                when (step) {
                                    FlowStep.SOURCE -> nav.navigate(Routes.edit())
                                    FlowStep.PRICE, FlowStep.MEDIA, FlowStep.LIST -> nav.switchTab(Routes.PRODUCTS)
                                    FlowStep.SELL, FlowStep.CASH -> { app.pendingSalesTab = 1; nav.switchTab(Routes.ORDERS) }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (nextTasks.isNotEmpty()) {
            item { SectionTitle(com.saleone.ui.tr("Today's next actions", "Aaj ke next kaam")) }
            nextTasks.forEach { (p, step) ->
                item(key = "task${p.id}") {
                    SCard(onClick = { nav.navigate(Routes.product(p.id)) }, padding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Thumb(p.mainImage, 46.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Step ${step.no}: ${com.saleone.ui.stepHint(step)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(step.emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
        // ---------- Health ----------
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Loss risk", "${loss.size}", Modifier.weight(1f), emoji = "⚠", color = if (loss.isEmpty()) Positive else Negative) { nav.switchTab(Routes.PRODUCTS) }
                StatTile("Old listing", "${stale.size}", Modifier.weight(1f), emoji = "⏳", color = if (stale.isEmpty()) Positive else Warning) { nav.switchTab(Routes.PRODUCTS) }
                StatTile("Alerts", "$unread", Modifier.weight(1f), emoji = "🔔", color = MaterialTheme.colorScheme.primary) { nav.navigate(Routes.ALERTS) }
            }
        }
        if (loss.isNotEmpty()) {
            item { SectionTitle(com.saleone.ui.tr("⚠ Update these prices", "⚠ Price update karein")) }
            loss.take(3).forEach { p ->
                item(key = "loss${p.id}") { ProductMini(p, money(Insights.profit(p, s)), Negative) { nav.navigate(Routes.product(p.id)) } }
            }
        }
        item { SectionTitle("Latest alerts", action = "Sab", onAction = { nav.navigate(Routes.ALERTS) }) }
        if (alerts.isEmpty()) {
            item {
                SCard {
                    Text(com.saleone.ui.tr("No alerts yet ✨", "Abhi koi alert nahi ✨"), style = MaterialTheme.typography.titleSmall)
                    Text(com.saleone.ui.tr("Add a source link to a product — the app checks prices and notifies you on changes.", "Product ke sath source link add karein — app khud price check karegi aur badalne par notification degi."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            alerts.take(3).forEach { a -> item(key = "al${a.id}") { AlertRow(a) { nav.navigate(Routes.product(a.productId)) } } }
        }
        item {
            Text("Prepared by Tayyab Shoukat • Tayyab Business Intelligence", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

@Composable
private fun HeroChip(label: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = color.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun PipelineCard(step: FlowStep, count: Int, fraction: Float?, modifier: Modifier, onClick: () -> Unit) {
    SCard(modifier, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text("${step.no}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(step.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
            Text(step.emoji)
        }
        Spacer(Modifier.height(6.dp))
        Text("$count", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(com.saleone.ui.stepHint(step), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        if (fraction != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
        } else {
            Spacer(Modifier.height(11.dp))
        }
    }
}

@Composable
fun ProductMini(p: ProductRow, note: String, noteColor: Color, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p.mainImage, 46.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.sku} • ${money(p.myPrice)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(note, color = noteColor, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun AlertRow(a: com.saleone.data.AlertEntity, onClick: () -> Unit) {
    val (emoji, color) = when (a.kind) {
        AlertKind.PRICE_UP -> "⬆" to Negative
        AlertKind.PRICE_DOWN -> "⬇" to Positive
        AlertKind.LOSS -> "⚠" to Negative
        AlertKind.UNAVAILABLE -> "⛔" to Warning
        else -> "⏳" to Warning
    }
    SCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(emoji, color = color, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (a.read) FontWeight.Medium else FontWeight.Bold)
                Text(a.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(Dates.formatDateTime(a.at), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!a.read) Box(Modifier.padding(top = 4.dp).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}
