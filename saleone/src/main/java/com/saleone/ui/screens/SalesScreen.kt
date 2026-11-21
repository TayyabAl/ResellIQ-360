package com.saleone.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Undo
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.LeadEntity
import com.saleone.data.LeadStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductRow
import com.saleone.domain.FbOptions
import com.saleone.domain.OrderMath
import com.saleone.ui.Dropdown
import com.saleone.ui.EmptyState
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.GradientCard
import com.saleone.ui.KeyValue
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.Wrap
import com.saleone.ui.copy
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.launch
import java.util.Calendar

private const val HOUR = 60L * 60 * 1000

/** Sales hub: Leads pipeline → Orders → Quick replies → Profit insights. */
@Composable
fun SalesScreen(nav: NavHostController) {
    val app = LocalApp.current
    var tab by rememberSaveable { mutableIntStateOf(app.pendingSalesTab ?: 0) }
    LaunchedEffect(Unit) { app.pendingSalesTab = null }
    var editLead by remember { mutableStateOf<LeadEntity?>(null) }

    editLead?.let { l -> LeadEditor(nav, l) { editLead = null }; return }

    Screen(
        title = tr("Sales", "Sales"),
        subtitle = tr("Buyers → orders → cash", "Buyers → orders → cash"),
        floating = {
            when (tab) {
                0 -> ExtendedFloatingActionButton(onClick = { editLead = LeadEntity(name = "") }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Lead") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                1 -> ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.order()) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Order") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                else -> {}
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background) {
                listOf(tr("Leads", "Leads"), tr("Orders", "Orders"), tr("Quick replies", "Quick replies")).forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> LeadsContent(nav) { editLead = it }
                1 -> OrdersContent(nav)
                else -> RepliesContent()
            }
        }
    }
}

// ======================================================================= Leads
@Composable
private fun LeadsContent(nav: NavHostController, onEdit: (LeadEntity) -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    var filter by rememberSaveable { mutableStateOf("Open") }
    val now = System.currentTimeMillis()
    val open = leads.filter { it.status in LeadStatus.open }
    val shown = when (filter) {
        "Open" -> open
        "Follow-up" -> open.filter { it.followUpAt != null }
        "Ordered" -> leads.filter { it.status == LeadStatus.ORDERED }
        "Lost" -> leads.filter { it.status == LeadStatus.LOST }
        else -> leads
    }
    val conv = if (leads.isEmpty()) 0 else leads.count { it.status == LeadStatus.ORDERED } * 100 / leads.size

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Open leads", "${open.size}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.PersonSearch)
                StatTile("Follow-up due", "${open.count { (it.followUpAt ?: Long.MAX_VALUE) <= now }}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.Schedule, color = Warning)
                StatTile("Conversion", "$conv%", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.TaskAlt, color = Positive)
            }
        }
        item {
            Text(tr("Every buyer who messages you is a lead. Track them, follow up on time, convert to orders.",
                "Jo bhi buyer message kare wo lead hai. Track karein, waqt par follow-up karein, order mein badlein."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Wrap(gap = 8.dp) {
                listOf("Open", "Follow-up", "Ordered", "Lost", "All").forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
            }
        }
        if (shown.isEmpty()) item { EmptyState("", tr("No leads here", "Yahan koi lead nahi"), tr("Tap + Lead when someone messages on Marketplace or WhatsApp.", "Marketplace ya WhatsApp par koi message kare to + Lead dabayein.")) }
        items(shown, key = { it.id }) { l ->
            val overdue = l.followUpAt != null && l.followUpAt <= now && l.status in LeadStatus.open
            SCard(onClick = { onEdit(l) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Wrap {
                            Text(l.name.ifBlank { "Buyer" }, style = MaterialTheme.typography.titleSmall)
                            Pill(LeadStatus.label(l.status), leadColor(l.status))
                            Pill(l.channel, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (l.productTitle.isNotBlank()) Text(l.productTitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val meta = listOfNotNull(
                            l.offer?.let { "Offer ${money(it)}" },
                            l.followUpAt?.let { (if (overdue) "DUE " else "") + Dates.format(it, "dd MMM, HH:mm") }
                        ).joinToString(" • ")
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = if (overdue) Negative else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Wrap(gap = 2.dp) {
                    if (l.phone.isNotBlank()) TextButton(onClick = { ctx.openExternal("https://wa.me/" + waNumber(l.phone)) }) { Text("WhatsApp") }
                    if (l.status in LeadStatus.open) TextButton(onClick = {
                        scope.launch { val oid = app.repo.leadToOrder(l); ctx.toast("Order created "); nav.navigate(Routes.order(oid)) }
                    }) { Text("→ Order", fontWeight = FontWeight.Bold) }
                    if (l.status in LeadStatus.open) TextButton(onClick = {
                        scope.launch { app.repo.saveLead(l.copy(followUpAt = System.currentTimeMillis() + 24 * HOUR)); ctx.toast("Follow-up: tomorrow") }
                    }) { Text("+1 day") }
                }
            }
        }
    }
}

@Composable
private fun leadColor(s: String) = when (s) {
    LeadStatus.ORDERED -> Positive
    LeadStatus.LOST -> Negative
    LeadStatus.OFFER -> Warning
    else -> MaterialTheme.colorScheme.primary
}

fun waNumber(phone: String) = phone.filter { it.isDigit() }.let { if (it.startsWith("0")) "92" + it.drop(1) else it }

private fun at(hourOfDay: Int, plusDays: Int): Long {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_YEAR, plusDays)
    c.set(Calendar.HOUR_OF_DAY, hourOfDay); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0)
    return c.timeInMillis
}

@Composable
private fun LeadEditor(nav: NavHostController, lead: LeadEntity, onClose: () -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf(lead.name) }
    var phone by remember { mutableStateOf(lead.phone) }
    var channel by remember { mutableStateOf(lead.channel) }
    var pid by remember { mutableStateOf(lead.productId ?: 0L) }
    var status by remember { mutableStateOf(lead.status) }
    var offer by remember { mutableStateOf(Money.toEditText(lead.offer)) }
    var follow by remember { mutableStateOf(lead.followUpAt) }
    var notes by remember { mutableStateOf(lead.notes) }

    fun build(): LeadEntity {
        val p = rows.firstOrNull { it.id == pid }
        return lead.copy(name = name.trim(), phone = phone.trim(), channel = channel, productId = p?.id, productTitle = p?.title ?: lead.productTitle,
            status = status, offer = parseMoney(offer), followUpAt = follow, notes = notes.trim())
    }

    Screen(title = if (lead.id == 0L) "New lead" else lead.name.ifBlank { "Lead" }, onBack = onClose, actions = {
        TextButton(onClick = { scope.launch { app.repo.saveLead(build()); ctx.toast("Saved "); onClose() } }) { Text("Save") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(name, { name = it }, tr("Buyer name", "Buyer ka naam"))
            Field(phone, { phone = it }, "Phone / WhatsApp", keyboard = androidx.compose.ui.text.input.KeyboardType.Phone)
            Dropdown("Channel", FbOptions.channels, channel, { channel = it })
            Dropdown("Product", listOf(0L).plus(rows.map { it.id }).map { it.toString() }, pid.toString(), { pid = it.toLongOrNull() ?: 0L },
                display = { v -> if (v == "0") "—" else rows.firstOrNull { it.id.toString() == v }?.let { "${it.sku} • ${it.title.take(36)}" } ?: v })
            Text("Status", style = MaterialTheme.typography.labelLarge)
            Wrap(gap = 8.dp) { LeadStatus.all.forEach { st -> FilterChip(selected = status == st, onClick = { status = st }, label = { Text(LeadStatus.label(st)) }) } }
            MoneyField(offer, { offer = it }, tr("Buyer's offer (Rs)", "Buyer ki offer (Rs)"))
            Text(tr("Follow-up reminder", "Follow-up reminder"), style = MaterialTheme.typography.labelLarge)
            Wrap(gap = 8.dp) {
                listOf(
                    "In 2 hours" to System.currentTimeMillis() + 2 * HOUR,
                    "Tonight 8pm" to at(20, 0),
                    "Tomorrow 11am" to at(11, 1),
                    "In 3 days" to at(11, 3)
                ).forEach { (label, t) -> FilterChip(selected = follow == t, onClick = { follow = t }, label = { Text(label) }) }
                FilterChip(selected = follow == null, onClick = { follow = null }, label = { Text("None") })
            }
            follow?.let { Text("" + Dates.formatDateTime(it), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
            Field(notes, { notes = it }, "Notes", singleLine = false, minLines = 3)
            Button(onClick = { scope.launch { app.repo.saveLead(build()); ctx.toast("Saved "); onClose() } }, modifier = Modifier.fillMaxWidth()) { Text("Save lead") }
            if (lead.id != 0L && lead.status in LeadStatus.open) OutlinedButton(onClick = {
                scope.launch { val l = build(); app.repo.saveLead(l); val oid = app.repo.leadToOrder(l); onClose(); nav.navigate(Routes.order(oid)) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Convert to order") }
            if (lead.id != 0L) TextButton(onClick = { scope.launch { app.repo.deleteLead(lead); onClose() } }) { Text("Delete lead", color = Negative) }
            Gap(24.dp)
        }
    }
}

// ======================================================================= Quick replies
private data class Reply(val title: String, val ur: String, val en: String)

private val replies = listOf(
    Reply("Available?",
        "Jee haan, {product} available hai \nPrice: {price}\nCash on Delivery — poore Pakistan mein.\nOrder ke liye apna naam, number aur poora address bhej dein.",
        "Yes, {product} is available \nPrice: {price}\nCash on Delivery all over Pakistan.\nTo order, please send your name, number and full address."),
    Reply("Price kam?",
        "Ye pehle se sale price hai Aap ke liye final {price} — packing free. Aaj confirm karein to jaldi dispatch.",
        "This is already a sale price Final for you: {price} with free packing. Confirm today for quick dispatch."),
    Reply("Delivery & COD",
        "{delivery}. Payment cash on delivery — parcel milne par. Delivery aam tor par 2-4 working days.",
        "{delivery}. Payment is cash on delivery — pay when you receive. Delivery usually takes 2-4 working days."),
    Reply("Order confirm",
        "Shukriya! Aap ka order confirm \n{product} — {price}\nDispatch hote hi tracking number bhej denge.",
        "Thank you! Your order is confirmed \n{product} — {price}\nWe will share the tracking number once dispatched."),
    Reply("Dispatched",
        "Aap ka parcel dispatch ho gaya \nCourier: ____\nTracking: ____\nCOD amount: {price}",
        "Your parcel has been dispatched \nCourier: ____\nTracking: ____\nCOD amount: {price}"),
    Reply("Follow-up",
        "Assalam o Alaikum! Aap ne {product} ke baare mein poocha tha. Stock limited hai — kya order confirm kar dein?",
        "Hi! You asked about {product}. Stock is limited — shall I confirm your order?"),
    Reply("Review",
        "Parcel mil gaya? Umeed hai pasand aaya Apna feedback zaroor dein — aur dosto ko bhi batayein!",
        "Did you receive your parcel? Hope you love it Please share your feedback — and tell your friends!")
)

@Composable
private fun RepliesContent() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    var pid by rememberSaveable { mutableStateOf(0L) }
    var lang by rememberSaveable { mutableStateOf(if (s.listingLanguage == "EN") "EN" else "UR") }
    val p = rows.firstOrNull { it.id == pid }

    fun fill(t: String) = t.replace("{product}", p?.title?.take(60) ?: "ye product")
        .replace("{price}", p?.myPrice?.let { Money.format(it) } ?: "Rs ____")
        .replace("{delivery}", s.deliveryText)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            val choose = tr("— choose product —", "— product chunein —")
            Dropdown("Product", listOf(0L).plus(rows.map { it.id }).map { it.toString() }, pid.toString(), { pid = it.toLongOrNull() ?: 0L },
                display = { v -> if (v == "0") choose else rows.firstOrNull { it.id.toString() == v }?.let { "${it.sku} • ${it.title.take(36)}" } ?: v })
        }
        item {
            Wrap(gap = 8.dp) {
                FilterChip(selected = lang == "UR", onClick = { lang = "UR" }, label = { Text("Roman Urdu") })
                FilterChip(selected = lang == "EN", onClick = { lang = "EN" }, label = { Text("English") })
            }
        }
        items(replies) { r ->
            val text = fill(if (lang == "UR") r.ur else r.en)
            SCard(padding = 12.dp) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                Gap(4.dp)
                Text(text, style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = { ctx.copy("Reply", text) }) { Text("Copy") }
                    TextButton(onClick = { ctx.openExternal("https://wa.me/?text=" + java.net.URLEncoder.encode(text, "UTF-8")) }) { Text("WhatsApp") }
                }
            }
        }
    }
}

// ======================================================================= Profit insights
@Composable
fun ProfitScreen(nav: NavHostController) {
    Screen(title = tr("Profit", "Profit"), subtitle = tr("Goal, trend and best sellers", "Target, trend aur best sellers")) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) { InsightsContent(nav) }
    }
}

@Composable
fun InsightsContent(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val leads by app.repo.leads().collectAsState(initial = emptyList())
    val theme = LocalSaleTheme.current

    val month = Insights.monthProfit(orders)
    val target = s.monthlyTarget.coerceAtLeast(1)
    val cal = Calendar.getInstance()
    val daysLeft = (cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
    val perDay = ((target - month).coerceAtLeast(0)) / daysLeft
    val closed = orders.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }
    val weeks = weeklyProfit(closed, 8)
    val top = closed.filter { it.productId != null }.groupBy { it.productId!! }
        .map { (id, os) -> id to os.sumOf { OrderMath.actualProfit(it) } }.sortedByDescending { it.second }.take(5)
    val delivered = orders.filter { it.status == OrderStatus.DELIVERED }
    val aov = if (delivered.isEmpty()) 0L else delivered.sumOf { OrderMath.codDue(it) } / delivered.size
    val returnRate = if (closed.isEmpty()) 0 else closed.count { it.status == OrderStatus.RETURNED } * 100 / closed.size

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val on = theme.onGradient
            GradientCard {
                Text(tr("Monthly profit goal", "Mahana profit target"), color = on.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                Text("${money(month)} / ${money(target)}", color = on, style = MaterialTheme.typography.headlineSmall)
                Gap(8.dp)
                LinearProgressIndicator(progress = { (month.toFloat() / target).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = on, trackColor = on.copy(alpha = 0.25f))
                Gap(8.dp)
                Text(if (month >= target) tr("Target achieved!", "Target poora!") else
                    tr("Need ${money(perDay)}/day for $daysLeft days", "$daysLeft din mein roz ${money(perDay)} chahiye"),
                    color = on.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Avg order", money(aov), Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.ReceiptLong)
                StatTile("Return rate", "$returnRate%", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.Undo, color = if (returnRate > 10) Negative else Positive)
                StatTile("Leads", "${leads.size}", Modifier.weight(1f), icon = androidx.compose.material.icons.Icons.Outlined.PersonSearch)
            }
        }
        item {
            SCard {
                Text(tr("Profit — last 8 weeks", "Profit — pichle 8 hafte"), style = MaterialTheme.typography.titleSmall)
                Gap(10.dp)
                BarChart(weeks)
            }
        }
        item { SectionTitle(tr("Top earning products", "Sab se zyada kamane wale products")) }
        if (top.isEmpty()) item {
            SCard { Text(tr("Deliver your first orders to see winners here.", "Pehle orders deliver karein — yahan winners nazar aayenge."), style = MaterialTheme.typography.bodySmall) }
        }
        items(top) { (id, profit) ->
            val p = rows.firstOrNull { it.id == id }
            SCard(onClick = { nav.navigate(Routes.product(id)) }, padding = 12.dp) {
                KeyValue(p?.title?.take(40) ?: "Product #$id", money(profit), Positive, bold = true)
            }
        }
        item {
            SCard {
                Text(tr("Profit tips", "Profit tips"), style = MaterialTheme.typography.titleSmall)
                listOf(
                    tr("Repeat what wins: list more variants of your top product.", "Jo bik raha hai wahi aur lagayein: top product ke variants list karein."),
                    tr("Renew listings older than ${s.staleDays} days — fresh listings get more views.", "${s.staleDays} din purani listings renew karein — nayi listing ko zyada views milte hain."),
                    tr("Reply within 5 minutes — fast replies close more sales.", "5 minute mein reply karein — jaldi jawab se sale zyada close hoti hai."),
                    tr("Follow up every lead once — many buyers decide the next day.", "Har lead ko ek dafa follow-up — bohat buyer agle din faisla karte hain."),
                    tr("High return rate? Confirm address & phone on call before dispatch.", "Returns zyada? Dispatch se pehle call par address confirm karein.")
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

/** Profit per week for the last [n] weeks (oldest first). */
fun weeklyProfit(orders: List<OrderEntity>, n: Int): List<Pair<String, Long>> {
    val weekMs = 7L * 24 * HOUR
    val now = System.currentTimeMillis()
    return (n - 1 downTo 0).map { i ->
        val end = now - i * weekMs
        val start = end - weekMs
        Dates.format(start, "dd/MM") to orders.filter { it.updatedAt in start until end }.sumOf { OrderMath.actualProfit(it) }
    }
}

@Composable
private fun BarChart(data: List<Pair<String, Long>>) {
    val primary = MaterialTheme.colorScheme.primary
    val accent = LocalSaleTheme.current.accent
    val neg = Negative
    val max = (data.maxOfOrNull { kotlin.math.abs(it.second) } ?: 1L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val n = data.size
        val slot = size.width / n
        val bw = slot * 0.55f
        data.forEachIndexed { i, (_, v) ->
            val h = (kotlin.math.abs(v).toFloat() / max) * size.height * 0.92f
            val x = i * slot + (slot - bw) / 2
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(if (v >= 0) listOf(accent, primary) else listOf(neg, neg)),
                topLeft = Offset(x, size.height - h), size = Size(bw, h.coerceAtLeast(3f)), cornerRadius = CornerRadius(8f)
            )
        }
    }
    Row(Modifier.fillMaxWidth()) {
        data.forEach { (label, _) ->
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
        }
    }
}

