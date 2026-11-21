package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.data.CodStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.domain.FbOptions
import com.saleone.domain.OrderMath
import com.saleone.ui.Dropdown
import com.saleone.ui.EmptyState
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.KeyValue
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import kotlinx.coroutines.launch

private val orderFilters = listOf("Open", "Delivered", "COD pending", "Returned", "All")

@Composable
fun OrdersScreen(nav: NavHostController) {
    val app = LocalApp.current
    val orders by app.repo.orders().collectAsState(initial = emptyList())
    var filter by rememberSaveable { mutableStateOf("Open") }

    val shown = remember(orders, filter) {
        when (filter) {
            "Open" -> orders.filter { Insights.isOpen(it) }
            "Delivered" -> orders.filter { it.status == OrderStatus.DELIVERED }
            "COD pending" -> orders.filter { (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.DISPATCHED) && it.codStatus != CodStatus.RECEIVED }
            "Returned" -> orders.filter { it.status == OrderStatus.RETURNED }
            else -> orders
        }
    }
    Screen(
        title = "Orders & COD",
        subtitle = "${orders.size} orders",
        floating = {
            ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.order()) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Order") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Open", "${orders.count { Insights.isOpen(it) }}", Modifier.weight(1f))
                    StatTile("COD pending", money(Insights.codPending(orders)), Modifier.weight(1f), color = Warning)
                    StatTile("Is mahine", money(Insights.monthProfit(orders)), Modifier.weight(1f), color = Positive)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(orderFilters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
                }
            }
            if (shown.isEmpty()) item { EmptyState("📦", "Koi order nahi", "Customer ka order aaye to + Order dabayein.") }
            items(shown, key = { it.id }) { o -> OrderCard(o) { nav.navigate(Routes.order(o.id)) } }
        }
    }
}

@Composable
fun orderStatusColor(s: String) = when (s) {
    OrderStatus.DELIVERED -> Positive
    OrderStatus.RETURNED, OrderStatus.CANCELLED -> Negative
    OrderStatus.DISPATCHED -> MaterialTheme.colorScheme.primary
    else -> Warning
}

@Composable
fun OrderCard(o: OrderEntity, onClick: () -> Unit) {
    val profit = OrderMath.actualProfit(o)
    SCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(o.code, style = MaterialTheme.typography.titleSmall)
                    Pill(OrderStatus.label(o.status), orderStatusColor(o.status))
                    if (o.status == OrderStatus.DELIVERED || o.status == OrderStatus.DISPATCHED)
                        Pill("COD: " + CodStatus.label(o.codStatus), if (o.codStatus == CodStatus.RECEIVED) Positive else Warning)
                }
                Text(o.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${o.customerName.ifBlank { "Customer" }} • ${o.city} • ${Dates.format(o.createdAt)}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(OrderMath.codDue(o)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text((if (profit >= 0) "+" else "") + money(profit), color = if (profit >= 0) Positive else Negative, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun OrderEditScreen(nav: NavHostController, orderId: Long, productId: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    var existing by remember { mutableStateOf<OrderEntity?>(null) }
    var loaded by rememberSaveable { mutableStateOf(false) }

    var pid by rememberSaveable { mutableStateOf(productId) }
    var title by rememberSaveable { mutableStateOf("") }
    var sku by rememberSaveable { mutableStateOf("") }
    var qty by rememberSaveable { mutableStateOf("1") }
    var sale by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    var delivery by rememberSaveable { mutableStateOf(Money.toEditText(s.deliveryCost)) }
    var codFee by rememberSaveable { mutableStateOf("") }
    var packaging by rememberSaveable { mutableStateOf(Money.toEditText(s.packaging)) }
    var other by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var courier by rememberSaveable { mutableStateOf(FbOptions.couriers.first()) }
    var tracking by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(OrderStatus.PENDING) }
    var codStatus by rememberSaveable { mutableStateOf(CodStatus.NOT_DUE) }
    var codReceived by rememberSaveable { mutableStateOf("") }
    var returnLoss by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    suspend fun pickProduct(id: Long) {
        val p = app.repo.getProduct(id) ?: return
        pid = id; title = p.title; sku = p.sku
        sale = Money.toEditText(p.myPrice)
        cost = Money.toEditText(app.repo.bestCost(id))
    }

    LaunchedEffect(Unit) {
        if (loaded) return@LaunchedEffect
        loaded = true
        if (orderId > 0) {
            val o = app.repo.getOrder(orderId) ?: return@LaunchedEffect
            existing = o
            pid = o.productId ?: 0; title = o.title; sku = o.sku; qty = o.qty.toString()
            sale = Money.toEditText(o.salePrice); cost = Money.toEditText(o.costPrice); delivery = Money.toEditText(o.deliveryCost)
            codFee = Money.toEditText(o.codFee); packaging = Money.toEditText(o.packaging); other = Money.toEditText(o.otherCost)
            name = o.customerName; phone = o.phone; city = o.city; address = o.address; courier = o.courier.ifBlank { courier }
            tracking = o.tracking; status = o.status; codStatus = o.codStatus; codReceived = Money.toEditText(o.codReceived)
            returnLoss = Money.toEditText(o.returnLoss.takeIf { it != 0L }); notes = o.notes
        } else if (productId > 0) pickProduct(productId)
    }
    if (orderId == 0L && existing == null) {
        LaunchedEffect(sale, qty) {
            val total = (parseMoney(sale) ?: 0L) * (qty.toIntOrNull() ?: 1)
            if (total > 0) codFee = Money.toEditText(Money.percentOf(total, s.codFeeBp))
        }
    }

    val q = qty.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val expected = OrderMath.expectedProfit(q, parseMoney(sale) ?: 0, parseMoney(cost) ?: 0, parseMoney(delivery) ?: 0,
        parseMoney(codFee) ?: 0, parseMoney(packaging) ?: 0, parseMoney(other) ?: 0)

    fun save() {
        if (title.isBlank()) { ctx.toast("Product chunein ya naam likhein"); return }
        scope.launch {
            val base = existing ?: OrderEntity(code = "")
            val newStatus = status
            val autoCod = when {
                newStatus == OrderStatus.DISPATCHED && codStatus == CodStatus.NOT_DUE -> CodStatus.PENDING
                newStatus == OrderStatus.DELIVERED && codStatus == CodStatus.NOT_DUE -> CodStatus.PENDING
                else -> codStatus
            }
            app.repo.saveOrder(
                base.copy(
                    productId = pid.takeIf { it > 0 }, sku = sku, title = title.trim(), qty = q,
                    salePrice = parseMoney(sale) ?: 0, costPrice = parseMoney(cost) ?: 0, deliveryCost = parseMoney(delivery) ?: 0,
                    codFee = parseMoney(codFee) ?: 0, packaging = parseMoney(packaging) ?: 0, otherCost = parseMoney(other) ?: 0,
                    customerName = name.trim(), phone = phone.trim(), city = city.trim(), address = address.trim(),
                    courier = courier, tracking = tracking.trim(), status = newStatus, codStatus = autoCod,
                    codReceived = parseMoney(codReceived), returnLoss = parseMoney(returnLoss) ?: 0, notes = notes
                )
            )
            ctx.toast("Order save ✓")
            nav.popBackStack()
        }
    }

    Screen(
        title = existing?.code ?: "Naya order",
        onBack = { nav.popBackStack() },
        actions = {
            if (existing != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = Negative) }
            TextButton(onClick = { save() }) { Text("Save") }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Product")
            val options = rows.map { it.id }
            Dropdown("Product chunein", listOf(0L).plus(options).map { it.toString() }, pid.toString(), { v ->
                val id = v.toLongOrNull() ?: 0L
                if (id > 0) scope.launch { pickProduct(id) }
            }, display = { v -> if (v == "0") "— Manual —" else rows.firstOrNull { it.id.toString() == v }?.let { "${it.sku} • ${it.title.take(40)}" } ?: v })
            Field(title, { title = it }, "Product name")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(qty, { qty = it.filter { c -> c.isDigit() } }, "Qty", Modifier.weight(0.6f), keyboard = KeyboardType.Number)
                MoneyField(sale, { sale = it }, "Sale price (each)", Modifier.weight(1f))
                MoneyField(cost, { cost = it }, "Cost (each)", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(delivery, { delivery = it }, "Delivery", Modifier.weight(1f))
                MoneyField(codFee, { codFee = it }, "COD fee", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(packaging, { packaging = it }, "Packing", Modifier.weight(1f))
                MoneyField(other, { other = it }, "Other", Modifier.weight(1f))
            }
            SCard {
                KeyValue("Customer se COD", money(q * (parseMoney(sale) ?: 0L)), bold = true)
                KeyValue("Expected profit", money(expected), if (expected >= 0) Positive else Negative, bold = true)
            }

            SectionTitle("Customer")
            Field(name, { name = it }, "Naam")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(phone, { phone = it }, "Phone", Modifier.weight(1f), keyboard = KeyboardType.Phone)
                if (phone.isNotBlank()) OutlinedButton(onClick = {
                    val digits = phone.filter { it.isDigit() }.let { if (it.startsWith("0")) "92" + it.drop(1) else it }
                    ctx.openExternal("https://wa.me/$digits")
                }) { Text("WhatsApp") }
            }
            Field(city, { city = it }, "City")
            Field(address, { address = it }, "Address", singleLine = false, minLines = 2)

            SectionTitle("Delivery & status")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dropdown("Courier", FbOptions.couriers, courier, { courier = it }, Modifier.weight(1f))
                Field(tracking, { tracking = it }, "Tracking #", Modifier.weight(1f))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OrderStatus.all) { st -> FilterChip(selected = status == st, onClick = { status = st }, label = { Text(OrderStatus.label(st)) }) }
            }
            if (status == OrderStatus.DISPATCHED || status == OrderStatus.DELIVERED) {
                Text("COD paisa", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(CodStatus.PENDING, CodStatus.RECEIVED).forEach { c ->
                        FilterChip(selected = codStatus == c, onClick = { codStatus = c }, label = { Text(CodStatus.label(c)) })
                    }
                }
                if (codStatus == CodStatus.RECEIVED) MoneyField(codReceived, { codReceived = it }, "Courier se kitna mila")
            }
            if (status == OrderStatus.RETURNED) {
                MoneyField(returnLoss, { returnLoss = it }, "Return par total nuksan", supporting = "Dono taraf delivery + packing + koi damage")
            }
            Field(notes, { notes = it }, "Notes", singleLine = false, minLines = 2)
            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Order save karo") }
            Gap(24.dp)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Order delete karein?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    existing?.let { o -> scope.launch { app.repo.deleteOrder(o); nav.popBackStack() } }
                }) { Text("Delete", color = Negative) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
