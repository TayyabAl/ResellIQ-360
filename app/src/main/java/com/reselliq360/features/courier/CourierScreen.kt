package com.reselliq360.features.courier

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.entities.CourierEntity
import com.reselliq360.data.entities.CourierShipmentEntity
import com.reselliq360.data.repositories.CourierRepository
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CourierViewModel(private val c: AppContainer) : ViewModel() {
    val couriers = c.couriers.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shipments = c.couriers.observeShipments(100).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var message by mutableStateOf<String?>(null)
    fun save(x: CourierEntity, done: () -> Unit) { viewModelScope.launch { c.couriers.save(x).onSuccess { message = "Courier saved"; done() }.onFailure { message = it.message } } }
    fun toggleActive(x: CourierEntity) { viewModelScope.launch { c.couriers.save(x.copy(isActive = !x.isActive)) } }
    fun setShipmentStatus(s: CourierShipmentEntity, status: String) {
        viewModelScope.launch {
            c.couriers.updateShipment(s.copy(status = status, deliveredAt = if (status == "DELIVERED") System.currentTimeMillis() else s.deliveredAt))
            message = "Shipment updated. Update the order status too so COD is tracked."
        }
    }
}

@Composable
fun CourierScreen(nav: NavController) {
    val vm = appViewModel { CourierViewModel(it) }
    val couriers by vm.couriers.collectAsStateWithLifecycle()
    val shipments by vm.shipments.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<CourierEntity?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    editing?.let { e -> CourierDialog(e, onSave = { vm.save(it) { editing = null } }, onDismiss = { editing = null }) }

    ScreenColumn {
        SectionCard("Courier profiles", action = { TextButton(onClick = { editing = CourierEntity(name = "") }) { Text("Add") } }) {
            if (couriers.isEmpty()) Text("Add the couriers you use (e.g. TCS, Leopards, M&P, Trax, PostEx) with your own rates.", style = MaterialTheme.typography.bodySmall)
            couriers.forEach { x ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${x.name} · ${x.serviceName}", style = MaterialTheme.typography.titleSmall)
                        Text("Delivery ${Money.format(x.deliveryPaisa)} · COD ${Money.formatBp(x.codFeeBp)}${if (x.codFeeFixedPaisa > 0) " + " + Money.format(x.codFeeFixedPaisa) else ""} · Return ${Money.format(x.returnPaisa)}", style = MaterialTheme.typography.bodySmall)
                        if (x.accountReference.isNotBlank()) Text("Account ref: ${x.accountReference}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!x.isActive) StatusPill("Inactive", MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row {
                    TextButton(onClick = { editing = x }) { Text("Edit") }
                    TextButton(onClick = { vm.toggleActive(x) }) { Text(if (x.isActive) "Deactivate" else "Activate") }
                }
            }
            Text("Integration: manual booking. Book on the courier's portal/app and enter the tracking number on the order. Official courier APIs can be plugged in later; passwords are never stored.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Shipments") {
            if (shipments.isEmpty()) Text("Shipments are created when an order with a courier/tracking number is marked Dispatched.", style = MaterialTheme.typography.bodySmall)
            shipments.forEach { s ->
                HorizontalDivider()
                Text("${s.courierName} · ${s.shipmentNumber.ifBlank { "No CN" }}", style = MaterialTheme.typography.titleSmall)
                Text("COD ${Money.format(s.codAmountPaisa)} · est. charges ${Money.format(s.chargesPaisa)} · booked ${Dates.format(s.bookedAt)}", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(s.status.lowercase().replace('_', ' '))
                    TextButton(onClick = { nav.navigate(Routes.order(s.orderId)) }) { Text("Order") }
                    val tpl = couriers.firstOrNull { it.id == s.courierId }?.trackingUrlTemplate.orEmpty()
                    CourierRepository.trackingUrl(tpl, s.shipmentNumber)?.let { url -> TextButton(onClick = { ctx.openUrl(url) }) { Text("Track") } }
                }
                if (s.status in setOf("BOOKED", "IN_TRANSIT")) Row {
                    TextButton(onClick = { vm.setShipmentStatus(s, "IN_TRANSIT") }) { Text("In transit") }
                    TextButton(onClick = { vm.setShipmentStatus(s, "DELIVERED") }) { Text("Delivered") }
                    TextButton(onClick = { vm.setShipmentStatus(s, "RETURNED") }) { Text("Returned") }
                }
            }
        }
    }
}

@Composable
private fun CourierDialog(initial: CourierEntity, onSave: (CourierEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var service by remember { mutableStateOf(initial.serviceName) }
    var account by remember { mutableStateOf(initial.accountReference) }
    var delivery by remember { mutableStateOf(Money.toEditText(initial.deliveryPaisa)) }
    var codPct by remember { mutableStateOf(Money.bpToEditText(initial.codFeeBp)) }
    var codFixed by remember { mutableStateOf(Money.toEditText(initial.codFeeFixedPaisa)) }
    var ret by remember { mutableStateOf(Money.toEditText(initial.returnPaisa)) }
    var tracking by remember { mutableStateOf(initial.trackingUrlTemplate) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Add courier" else "Edit courier") },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Courier company *", name, { name = it })
                Field("Service name", service, { service = it })
                Field("Account reference (no passwords)", account, { account = it })
                MoneyField("Delivery charge", delivery, { delivery = it })
                PercentField("COD charge %", codPct, { codPct = it })
                MoneyField("COD fixed charge", codFixed, { codFixed = it })
                MoneyField("Return charge", ret, { ret = it })
                Field("Tracking URL template", tracking, { tracking = it }, keyboard = KeyboardType.Uri, supporting = "Use {tracking} where the number goes")
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(initial.copy(name = name.trim(), serviceName = service.trim().ifBlank { "Standard" }, accountReference = account.trim(),
                    deliveryPaisa = Money.parseToPaisa(delivery) ?: 0, codFeeBp = Money.parsePercentToBp(codPct) ?: 0, codFeeFixedPaisa = Money.parseToPaisa(codFixed) ?: 0,
                    returnPaisa = Money.parseToPaisa(ret) ?: 0, trackingUrlTemplate = tracking.trim()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
