package com.saleone.ui.screens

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
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.data.AppSettings
import com.saleone.data.LeadEntity
import com.saleone.data.LeadStatus
import com.saleone.data.OrderEntity
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.domain.GoalCoach
import com.saleone.domain.GoalPlan
import com.saleone.domain.Verdict
import com.saleone.ui.Field
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.LocalLang
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.switchTab
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.tr
import kotlin.math.ceil

/** Builds the goal plan from current data. */
fun goalPlanFor(s: AppSettings, rows: List<ProductRow>, orders: List<OrderEntity>, leads: List<LeadEntity>): GoalPlan {
    val live = rows.filter { it.status != ProductStatus.ARCHIVED }.mapNotNull { Insights.profit(it, s) }.filter { it > 0 }
    val fallback = if (live.size >= 3) live.sum() / live.size else s.minProfit * 2
    return GoalCoach.plan(s.goalPaisa, s.workDays, orders, leads, fallback)
}

data class TodayAction(val icon: ImageVector, val title: String, val sub: String, val color: Color, val go: () -> Unit)

/** Today's to-do list, generated from the business data. */
@Composable
fun todayActions(nav: NavHostController, plan: GoalPlan, rows: List<ProductRow>, orders: List<OrderEntity>, leads: List<LeadEntity>): List<TodayAction> {
    val app = LocalApp.current
    val s = app.settings.current
    val ur = LocalLang.current == "UR"
    fun t(en: String, u: String) = if (ur) u else en
    val now = System.currentTimeMillis()
    val active = rows.filter { it.status != ProductStatus.ARCHIVED }
    val due = leads.count { it.status in LeadStatus.open && (it.followUpAt ?: Long.MAX_VALUE) <= now }
    val fresh = leads.count { it.status == LeadStatus.NEW }
    val cod = Insights.codPending(orders)
    val stale = active.count { Insights.isStale(it, s) }
    val drafts = active.count { stageOf(it) == Stage.DRAFT }
    val noInterest = active.filter { stageOf(it) == Stage.LIVE }.count { GoalCoach.performance(it.id, it.listedAt, orders, leads).verdict == Verdict.NO_INTEREST }
    val loss = active.count { Insights.lossRisk(it, s) }
    val primary = MaterialTheme.colorScheme.primary
    val stalePosters by remember { app.intel.stalePosters() }.collectAsState(initial = 0)
    return buildList {
        if (stalePosters > 0) add(TodayAction(Icons.Outlined.Refresh, t("Update $stalePosters poster(s) with the new price", "$stalePosters posters nayi price ke sath update karein"), t("Old prices on posters lose trust.", "Poster par purani price se bharosa kam hota hai."), Warning) { nav.navigate(Routes.POSTERS) })
        if (fresh > 0) add(TodayAction(Icons.AutoMirrored.Outlined.Chat, t("Reply to $fresh new buyer message(s)", "$fresh naye buyer messages ka jawab dein"), t("Fast replies sell. Aim for under 10 minutes.", "Jaldi jawab = zyada sale. 10 minute se kam."), Negative) { app.pendingSalesTab = 0; nav.switchTab(Routes.ORDERS) })
        if (due > 0) add(TodayAction(Icons.AutoMirrored.Outlined.Chat, t("Follow up $due buyer(s) today", "Aaj $due buyers ko follow-up"), t("They asked before — remind them politely.", "Pehle pooch chuke hain — narmi se yaad dilayein."), Warning) { app.pendingSalesTab = 0; nav.switchTab(Routes.ORDERS) })
        if (loss > 0) add(TodayAction(Icons.Outlined.TrendingDown, t("$loss listing(s) losing money", "$loss listings mein nuksan"), t("Supplier price went up — update your price.", "Supplier price barh gayi — apni price update karein."), Negative) { nav.switchTab(Routes.PRODUCTS) })
        if (plan.remaining > 0) add(TodayAction(Icons.Outlined.AddBox, t("List ${plan.listingsPerDay} new product(s) today", "Aaj ${plan.listingsPerDay} naye products list karein"),
            t("To reach your goal you need about ${"%.1f".format(plan.ordersPerDay)} order(s) a day.", "Goal ke liye rozana takreeban ${"%.1f".format(plan.ordersPerDay)} order chahiye."), primary) { nav.switchTab(Routes.DISCOVER) })
        if (noInterest > 0) add(TodayAction(Icons.Outlined.Visibility, t("Fix $noInterest listing(s) with no messages", "$noInterest listings par koi message nahi — theek karein"), t("New cover poster, better price or repost.", "Naya cover poster, behtar price ya repost."), Warning) { nav.navigate(Routes.GOAL) })
        if (stale > 0) add(TodayAction(Icons.Outlined.Refresh, t("Repost $stale old listing(s)", "$stale purani listings repost karein"), t("Fresh listings show higher on Marketplace.", "Nayi listings Marketplace par upar aati hain."), primary) { nav.switchTab(Routes.PRODUCTS) })
        if (drafts > 0) add(TodayAction(Icons.Outlined.EditNote, t("Finish $drafts draft(s)", "$drafts drafts mukammal karein"), t("A draft cannot sell.", "Draft bik nahi sakta."), primary) { nav.switchTab(Routes.PRODUCTS) })
        if (cod > 0) add(TodayAction(Icons.Outlined.Payments, t("Collect ${money(cod)} COD", "${money(cod)} COD wasool karein"), t("Check with your courier.", "Courier se check karein."), Positive) { app.pendingSalesTab = 1; nav.switchTab(Routes.ORDERS) })
        if (active.any { stageOf(it) == Stage.LIVE }) add(TodayAction(Icons.Outlined.Share, t("Share today's deals on WhatsApp status", "Aaj ki deals WhatsApp status par lagayein"), t("Free reach to people who already know you.", "Jaanne walon tak muft pohanch."), Positive) { nav.navigate(Routes.WHATSAPP) })
    }
}

@Composable
fun TodayActionRow(a: TodayAction) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = a.go).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(a.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(a.icon, null, tint = a.color, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.title, style = MaterialTheme.typography.titleSmall)
            Text(a.sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = a.go) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) }
    }
}

/** Big goal card used on Home and the Goal screen. */
@Composable
fun GoalCard(s: AppSettings, plan: GoalPlan, onClick: (() -> Unit)? = null) {
    val on = LocalSaleTheme.current.onGradient
    val usdEarned = if (s.usdRate > 0) plan.earned / s.usdRate else 0
    GradientCard(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier, padding = 18.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(tr("Monthly goal", "Mahana goal"), color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                Text("$$usdEarned / $${s.usdGoal}", color = on, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("${money(plan.earned)} / ${money(plan.goal)}", color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
            }
            Text("${(plan.progress * 100).toInt()}%", color = on, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(progress = { plan.progress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = LocalSaleTheme.current.line, trackColor = on.copy(alpha = 0.25f))
        Spacer(Modifier.height(10.dp))
        Row {
            GoalStat(tr("Orders needed", "Orders chahiye"), "${plan.ordersNeeded}", on, Modifier.weight(1f))
            GoalStat(tr("Per work day", "Har din"), "%.1f".format(plan.ordersPerDay), on, Modifier.weight(1f))
            GoalStat(tr("Days left", "Din baqi"), "${plan.daysLeft}", on, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (plan.remaining == 0L) tr("Goal reached this month!", "Is mahine ka goal poora!")
            else if (plan.onTrack) tr("On track — month-end projection ${money(plan.projected)}", "Sahi raste par — mahine ke aakhir tak ${money(plan.projected)}")
            else tr("Behind — month-end projection ${money(plan.projected)}. Follow today's plan.", "Peeche hain — andaza ${money(plan.projected)}. Aaj ka plan follow karein."),
            color = on, style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun GoalStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, color = color.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
    }
}

/** GOAL COACH — the plan to reach the monthly USD income goal. */
@Composable
fun GoalScreen(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    val plan = remember(s, rows, orders, leads) { goalPlanFor(s, rows, orders, leads) }
    val actions = todayActions(nav, plan, rows, orders, leads)
    var editing by remember { mutableStateOf(false) }
    val live = rows.filter { stageOf(it) == Stage.LIVE || stageOf(it) == Stage.SOLD }
    val perf = remember(live, orders, leads) { live.map { it to GoalCoach.performance(it.id, it.listedAt, orders, leads) }.sortedByDescending { it.second.orders * 10 + it.second.leads } }

    Screen(title = tr("Goal coach", "Goal coach"), subtitle = tr("Daily plan to reach $${s.usdGoal} a month", "$${s.usdGoal} mahana ke liye rozana plan"), onBack = { nav.popBackStack() }, actions = {
        IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Edit, "Edit goal") }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { GoalCard(s, plan) }
            item {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                SCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Morning plan notification", "Subah ka plan notification"), style = MaterialTheme.typography.titleSmall)
                            Text(if (s.dailyHour >= 0) tr("Every day at ${s.dailyHour}:00", "Roz ${s.dailyHour}:00 baje") else tr("Off", "Band"),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (s.dailyHour >= 0) {
                            TextButton(onClick = {
                                val h = if (s.dailyHour >= 11) 7 else s.dailyHour + 1
                                app.settings.update { it.copy(dailyHour = h) }
                                com.saleone.work.DailyPlanWorker.schedule(ctx, h, replace = true)
                            }) { Text(tr("Change time", "Waqt badlein")) }
                        }
                        androidx.compose.material3.Switch(checked = s.dailyHour >= 0, onCheckedChange = { on ->
                            val h = if (on) 9 else -1
                            app.settings.update { it.copy(dailyHour = h) }
                            com.saleone.work.DailyPlanWorker.schedule(ctx, h, replace = true)
                        })
                    }
                    TextButton(onClick = {
                        val lines = actions.take(5).joinToString("\n") { "• " + it.title }
                        com.saleone.work.DailyPlanWorker.show(ctx, tr0(s.uiLanguage, "Today's plan", "Aaj ka plan"), lines)
                    }) { Text(tr("Send a test notification", "Test notification bhejein")) }
                }
            }
            item {
                SCard {
                    Text(tr("The maths", "Hisaab"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    MathRow(tr("Average profit per order", "Har order ka average profit"), money(plan.avgProfitPerOrder), plan.profitIsEstimate)
                    MathRow(tr("Messages needed for 1 order", "1 order ke liye messages"), "%.1f".format(plan.leadsPerOrder), plan.conversionIsEstimate)
                    MathRow(tr("Messages needed per day", "Rozana messages chahiye"), "%.0f".format(ceil(plan.leadsPerDay)), plan.conversionIsEstimate)
                    MathRow(tr("New listings per day", "Rozana nayi listings"), "${plan.listingsPerDay}", true)
                    MathRow(tr("Orders this month", "Is mahine orders"), "${plan.ordersThisMonth}", false)
                    Spacer(Modifier.height(6.dp))
                    Text(tr("\"Estimate\" = starting assumption until you have enough of your own orders and buyer messages. Log every buyer in Sales → Leads to make this exact.",
                        "\"Andaza\" = shuruati farz, jab tak aapke apne orders aur messages kaafi na hon. Har buyer ko Sales → Leads mein darj karein taake hisaab bilkul sahi ho."),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionTitle(tr("Today's plan", "Aaj ka plan")) }
            item {
                SCard {
                    if (actions.isEmpty()) Text(tr("All done for today.", "Aaj ka sab kaam ho gaya."), style = MaterialTheme.typography.bodySmall)
                    actions.forEach { TodayActionRow(it) }
                }
            }
            item { SectionTitle(tr("Listing performance", "Listings ki performance")) }
            if (perf.isEmpty()) item {
                SCard { Text(tr("Mark listings Live and log buyer messages (Sales → Leads) to see which products sell.", "Listings Live karein aur buyer messages (Sales → Leads) darj karein taake pata chale kya bik raha hai."), style = MaterialTheme.typography.bodySmall) }
            }
            items(perf, key = { "perf${it.first.id}" }) { (p, f) ->
                val c = when (f.verdict) { Verdict.WINNER, Verdict.CONVERTING -> Positive; Verdict.HOT_NO_SALE -> Warning; Verdict.NO_INTEREST -> Negative; Verdict.NEW -> MaterialTheme.colorScheme.onSurfaceVariant }
                SCard(onClick = { nav.navigate(Routes.product(p.id)) }, padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Thumb(p.mainImage, 52.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tr("${f.leads} messages • ${f.orders} orders • ${f.conversionPct}% • profit ${money(f.profit)}", "${f.leads} messages • ${f.orders} orders • ${f.conversionPct}% • profit ${money(f.profit)}"),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(tr(f.verdict.en, f.verdict.ur), style = MaterialTheme.typography.labelSmall, color = c, fontWeight = FontWeight.SemiBold)
                        }
                        if (f.verdict == Verdict.NO_INTEREST) TextButton(onClick = { nav.navigate(Routes.poster(p.id)) }) { Text(tr("Poster", "Poster")) }
                    }
                }
            }
        }
    }

    if (editing) {
        var usd by remember { mutableStateOf(s.usdGoal.toString()) }
        var rate by remember { mutableStateOf((s.usdRate / 100).toString()) }
        var days by remember { mutableStateOf(s.workDays.toString()) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr("Income goal", "Income goal")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(usd, { usd = it.filter(Char::isDigit) }, tr("Monthly profit goal (USD)", "Mahana profit goal (USD)"), keyboard = KeyboardType.Number)
                    Field(rate, { rate = it.filter { c -> c.isDigit() || c == '.' } }, tr("Rupees per 1 USD", "1 USD = kitne rupay"), keyboard = KeyboardType.Decimal,
                        supporting = tr("Check today's rate and update it here.", "Aaj ka rate check karke yahan likhein."))
                    Field(days, { days = it.filter(Char::isDigit) }, tr("Work days per month", "Mahine mein kaam ke din"), keyboard = KeyboardType.Number)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.settings.update { st ->
                        st.copy(
                            usdGoal = usd.toIntOrNull()?.coerceIn(1, 1_000_000) ?: st.usdGoal,
                            usdRate = rate.toDoubleOrNull()?.let { (it * 100).toLong() }?.takeIf { it > 0 } ?: st.usdRate,
                            workDays = days.toIntOrNull()?.coerceIn(1, 31) ?: st.workDays
                        )
                    }
                    editing = false
                }) { Text(tr("Save", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(tr("Cancel", "Cancel")) } }
        )
    }
}

@Composable
private fun MathRow(label: String, value: String, estimate: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        if (estimate) Text(tr("estimate  ", "andaza  "), style = MaterialTheme.typography.labelSmall, color = Warning)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en
