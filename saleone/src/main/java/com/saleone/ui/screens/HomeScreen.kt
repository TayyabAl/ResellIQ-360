package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.saleone.domain.OrderMath
import com.saleone.domain.PricingEngine
import com.saleone.domain.PricingInput
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.QuickAction
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.Thumb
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

    val listed = remember(rows) { rows.count { it.status == ProductStatus.LISTED } }
    val stale = remember(rows, s) { rows.filter { Insights.isStale(it, s) } }
    val loss = remember(rows, s) { rows.filter { Insights.lossRisk(it, s) } }
    val openOrders = remember(orders) { orders.count { Insights.isOpen(it) } }
    val codPending = remember(orders) { Insights.codPending(orders) }
    val monthProfit = remember(orders) { Insights.monthProfit(orders) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Assalam o Alaikum 👋", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(s.businessName, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { nav.navigate(Routes.ALERTS) }) {
                    BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Alerts")
                    }
                }
            }
        }
        item {
            val onHero = theme.onGradient
            GradientCard {
                Text("Is mahine ka profit", color = onHero.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                Text(money(monthProfit), color = onHero, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row {
                    HeroStat("Products", "${rows.size}", onHero, Modifier.weight(1f))
                    HeroStat("Listed", "$listed", onHero, Modifier.weight(1f))
                    HeroStat("Open orders", "$openOrders", onHero, Modifier.weight(1f))
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                QuickAction(Icons.Filled.Add, "Link se", Modifier.weight(1f)) { nav.navigate(Routes.edit()) }
                QuickAction(Icons.Filled.Search, "Browser", Modifier.weight(1f)) { nav.navigate(Routes.browser("https://www.google.com")) }
                QuickAction(Icons.Filled.Send, "Catalogue", Modifier.weight(1f)) { nav.navigate(Routes.CATALOGUE) }
                QuickAction(Icons.Filled.Refresh, "Price check", Modifier.weight(1f)) {
                    PriceWatchWorker.runNow(ctx); ctx.toast("Price check shuru — alerts mein results aayenge")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("COD pending", money(codPending), Modifier.weight(1f), color = Warning) { nav.switchTab(Routes.ORDERS) }
                StatTile("Loss risk", "${loss.size}", Modifier.weight(1f), color = if (loss.isEmpty()) Positive else Negative) { nav.switchTab(Routes.PRODUCTS) }
                StatTile("Old listings", "${stale.size}", Modifier.weight(1f), color = if (stale.isEmpty()) Positive else Warning) { nav.switchTab(Routes.PRODUCTS) }
            }
        }
        if (loss.isNotEmpty()) {
            item { SectionTitle("⚠ Price update karein") }
            items(loss.take(5).size) { i ->
                val p = loss[i]
                ProductMini(p, "Profit: ${money(Insights.profit(p, s))}", Negative) { nav.navigate(Routes.product(p.id)) }
            }
        }
        item { SectionTitle("Latest alerts", action = "Sab dekho", onAction = { nav.navigate(Routes.ALERTS) }) }
        if (alerts.isEmpty()) {
            item {
                SCard {
                    Text("Abhi koi alert nahi.", style = MaterialTheme.typography.bodyMedium)
                    Text("Product ke saath source link add karein — app khud price check karegi aur price upar/neeche hone par notification degi.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(alerts.take(5).size) { i -> AlertRow(alerts[i]) { nav.navigate(Routes.product(alerts[i].productId)) } }
        }
        if (stale.isNotEmpty()) {
            item { SectionTitle("Purani listings (renew karein)") }
            items(stale.take(5).size) { i ->
                val p = stale[i]
                val days = ((System.currentTimeMillis() - (p.listedAt ?: 0L)) / Insights.DAY)
                ProductMini(p, "$days din purani", Warning) { nav.navigate(Routes.product(p.id)) }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, color = color.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ProductMini(p: ProductRow, note: String, noteColor: Color, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p.mainImage, 48.dp)
            Spacer(Modifier.padding(5.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.sku} • ${money(p.myPrice)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, color = color, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.padding(5.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (a.read) FontWeight.Normal else FontWeight.Bold)
                Text(a.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                Text(Dates.formatDateTime(a.at), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
