package com.reselliq360.features.orders

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.dao.OrderRow
import com.reselliq360.data.entities.CourierEntity
import com.reselliq360.data.entities.ProductEntity
import com.reselliq360.data.repositories.CourierRepository
import com.reselliq360.data.repositories.OrderDraft
import com.reselliq360.data.repositories.OrderItemDraft
import com.reselliq360.domain.calculators.OrderStatus
import com.reselliq360.domain.calculators.OrderStatusMachine
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private data class OrderQuery(val q: String, val status: String, val limit: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModel(c: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val status = MutableStateFlow("")
    val limit = MutableStateFlow(50)
    val rows: StateFlow<List<OrderRow>> = combine(query, status, limit) { q, s, l -> OrderQuery(q, s, l) }
        .flatMapLatest { c.orders.observeRows(it.q, it.status, it.limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun OrdersScreen(nav: NavController) {
    val vm = appViewModel { OrdersViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val limit by vm.limit.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val reachedEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index == listState.layoutInfo.totalItemsCount - 1 } }
    LaunchedEffect(reachedEnd, rows.size) { if (reachedEnd && rows.size >= limit) vm.limit.value += 50 }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            OutlinedTextField(q, { vm.query.value = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Customer, phone, order or tracking no.") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            Spacer(Modifier.height(8.dp))
            ChipRow(listOf("") + OrderStatus.entries.map { it.name }, status, { if (it.isEmpty()) "All" else OrderStatus.from(it).label }) { vm.status.value = it }
            Spacer(Modifier.height(8.dp))
            if (rows.isEmpty()) EmptyState("No orders", "Create an order when a customer confirms on Facebook/WhatsApp.", "New order") { nav.navigate(Routes.order(0)) }
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(rows, key = { it.id }) { o ->
                    SectionCard(modifier = Modifier.clickable { nav.navigate(Routes.order(o.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${o.orderCode} · ${o.customerName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${Dates.format(o.orderDate)} · ${o.city.ifBlank { "—" }} · ${o.courierName ?: "No courier"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusPill(OrderStatus.from(o.status).label)
                                Text(Money.format(o.codAmountPaisa), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(onClick = { nav.navigate(Routes.order(0)) }, Modifier.align(Alignment.BottomEnd).padding(16.dp), containerColor = MaterialTheme.colorScheme.primary) { Icon(Icons.Default.Add, "New order") }
    }
}

// ------------------------------------------------------------------ Edit
class OrderEditViewModel(private val c: AppContainer, val orderId: Long, preProductId: Long) : ViewModel() {
    val products = c.products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val couriers = c.couriers.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val log = c.orders.observeLog(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shipments = c.orders.observeShipments(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val order = c.orders.observe(orderId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var draft by mutableStateOf(OrderDraft())
        private set
    var message by mutableStateOf<String?>(null)
    var savedId by mutableLongStateOf(orderId)
        private set

    init {
        viewModelScope.launch {
            if (orderId != 0L) c.orders.toDraft(orderId)?.let { draft = it }
            else {
                draft = draft.copy(orderCode = c.orders.nextOrderCode())
                if (preProductId != 0L) c.products.get(preProductId)?.let { addProduct(it) }
            }
        }
    }

    fun update(d: OrderDraft) { draft = d }

    fun addProduct(p: ProductEntity) {
        viewModelScope.launch {
            val calc = c.pricing.latestCalc(p.id)
            val price = calc?.sellingPricePaisa?.takeIf { it > 0 } ?: 0L
            // Unit cost = landed cost excluding per-order delivery fees (supplier + inbound + packaging + ads)
            val cost = if (calc != null) calc.supplierPricePaisa + calc.inboundShippingPaisa + calc.packagingPaisa + calc.advertisingPaisa + calc.otherPaisa else p.supplierPricePaisa
            draft = draft.copy(items = draft.items + OrderItemDraft(p.id, p.title, "", 1, price, cost))
        }
    }

    fun updateItem(index: Int, item: OrderItemDraft) { draft = draft.copy(items = draft.items.toMutableList().also { it[index] = item }) }
    fun removeItem(index: Int) { draft = draft.copy(items = draft.items.filterIndexed { i, _ -> i != index }) }

    fun save(onSaved: (Long) -> Unit) {
        viewModelScope.launch {
            c.orders.save(draft).onSuccess { id ->
                message = "Order saved"; savedId = id
                c.orders.toDraft(id)?.let { draft = it }
                onSaved(id)
            }.onFailure { message = it.message }
        }
    }

    fun move(to: OrderStatus) {
        val id = savedId
        if (id == 0L) { message = "Save the order first"; return }
        viewModelScope.launch {
            c.orders.changeStatus(id, to).onSuccess {
                message = "Status: ${to.label}" + if (to == OrderStatus.DELIVERED && draft.codAmount > 0) " — COD settlement created as Pending" else ""
                c.orders.toDraft(id)?.let { draft = it }
            }.onFailure { message = it.message }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch { c.orders.delete(savedId).onSuccess { onDone() }.onFailure { message = it.message } }
    }
}

@Composable
fun OrderEditScreen(nav: NavController, orderId: Long, productId: Long) {
    val vm = appViewModel(key = "order$orderId-$productId") { OrderEditViewModel(it, orderId, productId) }
    val d = vm.draft
    val products by vm.products.collectAsStateWithLifecycle()
    val couriers by vm.couriers.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val shipments by vm.shipments.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var confirmStatus by remember { mutableStateOf<OrderStatus?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    confirmStatus?.let { s ->
        ConfirmDialog("Change status to ${s.label}?", if (s == OrderStatus.CANCELLED || s == OrderStatus.RETURNED) "This cannot be reversed." else "The change is recorded in the order history.",
            destructive = s == OrderStatus.CANCELLED || s == OrderStatus.RETURNED, onConfirm = { vm.move(s) }, onDismiss = { confirmStatus = null })
    }
    if (confirmDelete) ConfirmDialog("Delete order?", "Only orders without shipments or COD records can be deleted.", "Delete", true, onConfirm = { vm.delete { nav.popBackStack() } }, onDismiss = { confirmDelete = false })

    ScreenColumn {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.orderCode.ifBlank { "New order" }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                StatusPill(d.status.label)
            }
            if (vm.savedId != 0L) {
                val next = OrderStatusMachine.next(d.status)
                if (next.isEmpty()) Text("Final status — no further changes.", style = MaterialTheme.typography.bodySmall)
                else {
                    Text("Move to:", style = MaterialTheme.typography.labelLarge)
                    ChipRow(next, null, { it.label }) { confirmStatus = it }
                }
            }
        }

        SectionCard("Customer") {
            Field("Customer name *", d.customerName, { vm.update(d.copy(customerName = it)) })
            Field("Phone", d.customerPhone, { vm.update(d.copy(customerPhone = it)) }, keyboard = KeyboardType.Phone)
            Field("Delivery address", d.address, { vm.update(d.copy(address = it)) }, singleLine = false)
            Field("City", d.city, { vm.update(d.copy(city = it)) })
            if (d.customerPhone.isNotBlank()) Row {
                TextButton(onClick = { ctx.openUrl("tel:" + d.customerPhone) }) { Text("Call") }
                TextButton(onClick = {
                    val phone = d.customerPhone.filter { it.isDigit() }.let { if (it.startsWith("0")) "92" + it.drop(1) else it }
                    ctx.openUrl("https://wa.me/$phone")
                }) { Text("WhatsApp") }
            }
        }

        SectionCard("Products") {
            d.items.forEachIndexed { i, item ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { vm.removeItem(i) }) { Text("Remove") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Field("Qty", item.quantity.toString(), { v -> vm.updateItem(i, item.copy(quantity = v.filter { it.isDigit() }.toIntOrNull() ?: 0)) }, Modifier.weight(0.6f), keyboard = KeyboardType.Number)
                        MoneyField("Unit price", Money.toEditText(item.unitPricePaisa), { vm.updateItem(i, item.copy(unitPricePaisa = Money.parseToPaisa(it) ?: 0)) }, Modifier.weight(1f))
                        MoneyField("Unit cost", Money.toEditText(item.unitCostPaisa), { vm.updateItem(i, item.copy(unitCostPaisa = Money.parseToPaisa(it) ?: 0)) }, Modifier.weight(1f))
                    }
                    Field("Variant", item.variant, { vm.updateItem(i, item.copy(variant = it)) })
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
            }
            Selector("Add product", products, null, { "${it.code} · ${it.title}" }, vm::addProduct, emptyText = "Choose product to add")
        }

        SectionCard("Payment & delivery") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Delivery charges (customer)", d.deliveryCharges, { vm.update(d.copy(deliveryCharges = it)) }, Modifier.weight(1f))
                MoneyField("Discount", d.discount, { vm.update(d.copy(discount = it)) }, Modifier.weight(1f))
            }
            KeyValue("Items total", Money.format(d.itemsTotal))
            KeyValue("COD to collect", Money.format(d.computedCod), bold = true)
            MoneyField("COD amount override (optional)", d.codOverride, { vm.update(d.copy(codOverride = it)) }, supporting = "Leave empty to use the calculated amount; 0 for prepaid.")
            Selector("Courier", couriers.filter { it.isActive }, couriers.firstOrNull { it.id == d.courierId }, { c: CourierEntity -> c.name + " · " + c.serviceName }, { vm.update(d.copy(courierId = it.id)) }, emptyText = "No courier yet")
            Field("Tracking number", d.trackingNumber, { vm.update(d.copy(trackingNumber = it)) })
            val courier = couriers.firstOrNull { it.id == d.courierId }
            val trackUrl = courier?.let { CourierRepository.trackingUrl(it.trackingUrlTemplate, d.trackingNumber) }
            if (trackUrl != null) TextButton(onClick = { ctx.openUrl(trackUrl) }) { Text("Track shipment") }
            Field("Notes", d.notes, { vm.update(d.copy(notes = it)) }, singleLine = false)
            Text("Order date: ${Dates.format(d.orderDate)}", style = MaterialTheme.typography.bodySmall)
        }

        Button(onClick = { vm.save { } }, Modifier.fillMaxWidth()) { Text("Save order") }

        if (shipments.isNotEmpty()) SectionCard("Shipments") {
            shipments.forEach { s -> KeyValue("${s.courierName} · ${s.shipmentNumber.ifBlank { "no CN" }}", "${s.status.lowercase()} · ${Dates.format(s.bookedAt)}") }
        }
        if (log.isNotEmpty()) SectionCard("Order history") {
            log.forEach { l -> KeyValue(Dates.formatDateTime(l.changedAt), (if (l.fromStatus.isBlank()) "" else OrderStatus.from(l.fromStatus).label + " → ") + OrderStatus.from(l.toStatus).label) }
        }
        if (vm.savedId != 0L) TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) { Text("Delete order", color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(24.dp))
    }
}
