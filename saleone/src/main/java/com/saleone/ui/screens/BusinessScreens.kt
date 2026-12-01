package com.saleone.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Dates
import com.saleone.data.OrderStatus
import com.saleone.data.ProductStatus
import com.saleone.domain.Customer
import com.saleone.domain.GoalCoach
import com.saleone.domain.Reports
import com.saleone.domain.Verdict
import com.saleone.media.CeoReport
import com.saleone.ui.Field
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.money
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ Customers
@Composable
fun CustomersScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val customers = remember(orders) { Reports.customers(orders) }
    var query by rememberSaveable { mutableStateOf("") }
    var repeatOnly by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    val shown = customers.filter { c ->
        (!repeatOnly || c.repeat) && (query.isBlank() || c.name.contains(query, true) || c.phone.contains(query) || c.city.contains(query, true))
    }
    val repeatCount = customers.count { it.repeat }

    Screen(title = tr("Customers", "Customers"), subtitle = tr("Built from your orders", "Aapke orders se"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(tr("Customers", "Customers"), "${customers.size}", Modifier.weight(1f))
                    StatTile(tr("Repeat", "Dobara"), "$repeatCount", Modifier.weight(1f), color = Positive)
                    StatTile(tr("Repeat %", "Dobara %"), if (customers.isEmpty()) "0%" else "${repeatCount * 100 / customers.size}%", Modifier.weight(1f))
                }
            }
            item { Field(query, { query = it }, tr("Search name, phone or city", "Naam, phone ya sheher")) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !repeatOnly, onClick = { repeatOnly = false }, label = { Text(tr("All", "Sab")) })
                    FilterChip(selected = repeatOnly, onClick = { repeatOnly = true }, label = { Text(tr("Repeat buyers", "Dobara khareedne wale")) })
                }
            }
            if (customers.isEmpty()) item {
                SCard { Text(tr("Customers appear here automatically when you add orders with a name or phone number.", "Orders mein naam ya phone daalne par customers yahan khud aa jayenge."), style = MaterialTheme.typography.bodySmall) }
            }
            items(shown, key = { it.key }) { c -> CustomerCard(c, open == c.key, s.businessName, onToggle = { open = if (open == c.key) null else c.key }, onOrder = { nav.navigate(Routes.order(it)) }, ctx = ctx) }
        }
    }
}

@Composable
private fun CustomerCard(c: Customer, expanded: Boolean, business: String, onToggle: () -> Unit, onOrder: (Long) -> Unit, ctx: android.content.Context) {
    SCard(Modifier.animateContentSize(), onClick = onToggle, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Text(c.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (c.repeat) { Spacer(Modifier.width(6.dp)); Pill(tr("Repeat", "Dobara"), Positive) }
                }
                Text(listOf(c.city, "${c.count} orders", "spent ${money(c.spent)}").filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (c.phone.isNotBlank()) {
                IconButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.phone))) } }) { Icon(Icons.Outlined.Call, "Call") }
                IconButton(onClick = {
                    val msg = "Assalam o Alaikum ${c.name}! $business mein naye deals aaye hain — Cash on Delivery. Dekhna chahenge?"
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WhatsAppTexts.waLink(c.phone, msg)))) }.onFailure { ctx.toast("WhatsApp not found") }
                }) { Text("WA", color = Color(0xFF25D366), fontWeight = FontWeight.Bold) }
            }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (c.returns > 0) Text(tr("${c.returns} returned order(s) — confirm by call before dispatch", "${c.returns} order wapas aaye — dispatch se pehle call par confirm karein"), style = MaterialTheme.typography.labelSmall, color = Negative)
            c.orders.forEach { o ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(o.title.ifBlank { o.code }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${o.code} • ${Dates.format(o.createdAt)} • ${OrderStatus.label(o.status)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(money(o.salePrice * o.qty), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
                    androidx.compose.material3.TextButton(onClick = { onOrder(o.id) }) { Text(tr("Open", "Kholein")) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Weekly CEO report
@Composable
fun ReportScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    val report = remember(orders, leads, rows) { Reports.week(orders, leads, rows.map { it.createdAt }) }
    val plan = remember(s, rows, orders, leads) { goalPlanFor(s, rows, orders, leads) }
    val actions = todayActions(nav, plan, rows, orders, leads)
    var busy by remember { mutableStateOf(false) }

    val active = rows.filter { it.status != ProductStatus.ARCHIVED }
    val loss = active.count { Insights.lossRisk(it, s) }
    val stale = active.count { Insights.isStale(it, s) }
    val noInterest = active.filter { stageOf(it) == Stage.LIVE }.count { GoalCoach.performance(it.id, it.listedAt, orders, leads).verdict == Verdict.NO_INTEREST }
    val attention = buildList {
        if (loss > 0) add("$loss listing(s) below cost — update prices")
        if (noInterest > 0) add("$noInterest live listing(s) with no messages")
        if (stale > 0) add("$stale old listing(s) to repost")
        if (report.now.returnRatePct >= 20) add("Return rate ${report.now.returnRatePct}% — confirm orders by call")
        if (report.codPending > 0) add("COD pending ${money(report.codPending)}")
    }
    val nextSteps = buildList {
        if (plan.remaining > 0) add("List ${plan.listingsPerDay} new products every day")
        if (plan.remaining > 0) add("Close ${"%.1f".format(plan.ordersPerDay)} orders per work day")
        add("Reply to every message within 10 minutes")
        add("Post 1 reel + WhatsApp status daily")
        report.top.firstOrNull()?.let { add("Source more like: ${it.title.take(30)}") }
        if (noInterest > 0) add("New posters for slow listings")
    }

    Screen(title = tr("Weekly CEO report", "Haftawar CEO report"), subtitle = "${Dates.format(report.from)} – ${Dates.format(report.to)}", onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { GoalCard(s, plan) }
            item {
                val n = report.now; val b = report.before
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(tr("Net profit", "Net profit") + " " + Reports.change(n.profit, b.profit), money(n.profit), Modifier.weight(1f), color = if (n.profit >= 0) Positive else Negative)
                        StatTile(tr("Revenue", "Revenue") + " " + Reports.change(n.revenue, b.revenue), money(n.revenue), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(tr("Orders", "Orders"), "${n.orders}", Modifier.weight(1f))
                        StatTile(tr("Delivered", "Delivered"), "${n.delivered}", Modifier.weight(1f), color = Positive)
                        StatTile(tr("Return rate", "Return rate"), "${n.returnRatePct}%", Modifier.weight(1f), color = if (n.returnRatePct >= 20) Negative else MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(tr("Messages", "Messages"), "${n.leads}", Modifier.weight(1f))
                        StatTile(tr("Msg → order", "Msg → order"), "${n.conversionPct}%", Modifier.weight(1f))
                        StatTile(tr("Avg order", "Avg order"), money(n.avgOrder), Modifier.weight(1f))
                    }
                }
            }
            item { SectionTitle(tr("Top products", "Behtareen products")) }
            item {
                SCard {
                    if (report.top.isEmpty()) Text(tr("No delivered orders in the last 7 days.", "Pichle 7 din mein koi delivered order nahi."), style = MaterialTheme.typography.bodySmall)
                    report.top.forEachIndexed { i, t ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text("${i + 1}. ${t.title}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${t.orders} • ${money(t.profit)}", style = MaterialTheme.typography.labelLarge, color = if (t.profit >= 0) Positive else Negative)
                        }
                    }
                }
            }
            item { SectionTitle(tr("Needs attention", "Tawajjoh chahiye")) }
            item { SCard { (attention.ifEmpty { listOf(tr("Nothing urgent", "Kuch urgent nahi")) }).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } } }
            item { SectionTitle(tr("Plan for next week", "Agle hafte ka plan")) }
            item { SCard { nextSteps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } } }
            item {
                Button(onClick = {
                    busy = true
                    scope.launch {
                        val f = withContext(Dispatchers.Default) {
                            CeoReport(ctx).build(report, plan, s.usdGoal, s.usdRate, s.businessName, attention, nextSteps, app.images.outDir)
                        }
                        busy = false
                        ctx.startActivity(app.images.shareIntent(listOf(f), "application/pdf"))
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Outlined.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text(if (busy) tr("Creating…", "Ban raha hai…") else tr("Create PDF report & share", "PDF report banayein aur share karein"))
                }
            }
            if (actions.isNotEmpty()) item { Text(tr("Today: ", "Aaj: ") + actions.first().title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
