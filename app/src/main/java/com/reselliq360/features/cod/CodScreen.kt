package com.reselliq360.features.cod

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.dao.SettlementRow
import com.reselliq360.data.entities.CourierEntity
import com.reselliq360.domain.calculators.CodReconciler
import com.reselliq360.domain.calculators.CodSettlementResult
import com.reselliq360.domain.calculators.SettlementStatus
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class DatePreset(val label: String) { ALL("All time"), MONTH("This month"), LAST30("Last 30 days"), YEAR("This year") }

fun DatePreset.range(now: Long = System.currentTimeMillis()): Pair<Long, Long> = when (this) {
    DatePreset.ALL -> 0L to Long.MAX_VALUE
    DatePreset.MONTH -> Dates.startOfMonth(now) to Dates.endOfDay(now)
    DatePreset.LAST30 -> Dates.startOfDay(now - 29L * 24 * 60 * 60 * 1000) to Dates.endOfDay(now)
    DatePreset.YEAR -> Dates.startOfYear(now) to Dates.endOfDay(now)
}

private data class CodFilter(val status: String, val courierId: Long, val preset: DatePreset, val q: String)

@OptIn(ExperimentalCoroutinesApi::class)
class CodViewModel(private val c: AppContainer) : ViewModel() {
    val status = MutableStateFlow("PENDING")
    val courierId = MutableStateFlow(0L)
    val preset = MutableStateFlow(DatePreset.ALL)
    val query = MutableStateFlow("")
    val couriers = c.couriers.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rows: StateFlow<List<SettlementRow>> = combine(status, courierId, preset, query) { s, cId, p, q -> CodFilter(s, cId, p, q) }
        .flatMapLatest { f -> val (from, to) = f.preset.range(); c.cod.observeRows(f.status, f.courierId, from, to, f.q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var message by mutableStateOf<String?>(null)

    fun preview(r: SettlementRow, courierDed: String, returnDed: String, otherDed: String, actual: String): CodSettlementResult =
        CodReconciler.reconcile(r.expectedCodPaisa, Money.parseToPaisa(courierDed) ?: 0, Money.parseToPaisa(returnDed) ?: 0, Money.parseToPaisa(otherDed) ?: 0, Money.parseToPaisa(actual))

    fun record(r: SettlementRow, courierDed: String, returnDed: String, otherDed: String, actual: String, reference: String, notes: String, disputed: Boolean) {
        viewModelScope.launch {
            c.cod.record(r.id, Money.parseToPaisa(courierDed) ?: 0, Money.parseToPaisa(returnDed) ?: 0, Money.parseToPaisa(otherDed) ?: 0,
                Money.parseToPaisa(actual), System.currentTimeMillis(), reference, notes, disputed)
                .onSuccess { message = if (it.status == SettlementStatus.PENDING) "Deductions saved — still pending" else "Settlement recorded" }
                .onFailure { message = it.message }
        }
    }
}

@Composable
fun CodScreen(nav: NavController) {
    val vm = appViewModel { CodViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val courierId by vm.courierId.collectAsStateWithLifecycle()
    val preset by vm.preset.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val couriers by vm.couriers.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<SettlementRow?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    editing?.let { r -> SettlementDialog(r, vm, onDismiss = { editing = null }) }

    val pending = rows.filter { it.status != SettlementStatus.SETTLED.name }
    val expectedTotal = pending.sumOf { it.expectedCodPaisa - it.courierDeductionPaisa - it.returnDeductionPaisa - it.otherDeductionPaisa }
    val remitted = rows.sumOf { it.actualRemittedPaisa ?: 0L }

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Pending settlement", Money.format(expectedTotal), Modifier.weight(1f))
            StatCard("Remitted (filtered)", Money.format(remitted), Modifier.weight(1f))
        }
        ChipRow(listOf("PENDING", "SETTLED", "DISPUTED", ""), status, { if (it.isEmpty()) "All" else SettlementStatus.from(it).label }) { vm.status.value = it }
        ChipRow(DatePreset.entries, preset, { it.label }) { vm.preset.value = it }
        Selector("Courier", listOf(CourierEntity(id = 0, name = "All couriers")) + couriers, couriers.firstOrNull { it.id == courierId } ?: CourierEntity(id = 0, name = "All couriers"), { it.name }, { vm.courierId.value = it.id })
        OutlinedTextField(q, { vm.query.value = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Order code or customer") })
        Text("Delivered COD is not counted as cash until you record the actual remittance from the courier.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (rows.isEmpty()) EmptyState("No settlements", "Settlement records appear automatically when a COD order is marked Delivered or Returned.")
        rows.forEach { r ->
            val res = CodReconciler.reconcile(r.expectedCodPaisa, r.courierDeductionPaisa, r.returnDeductionPaisa, r.otherDeductionPaisa, r.actualRemittedPaisa, r.status == SettlementStatus.DISPUTED.name)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${r.orderCode} · ${r.customerName}", style = MaterialTheme.typography.titleSmall)
                        Text("${r.courierName.ifBlank { "No courier" }} · ${Dates.format(r.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(SettlementStatus.from(r.status).label, if (r.status == "SETTLED") com.reselliq360.ui.theme.Positive else MaterialTheme.colorScheme.primary)
                }
                KeyValue("COD amount", Money.format(r.expectedCodPaisa))
                KeyValue("Expected deductions", Money.format(res.expectedDeductionsPaisa))
                KeyValue("Expected settlement", Money.format(res.expectedSettlementPaisa), bold = true)
                if (r.actualRemittedPaisa != null) {
                    KeyValue("Actual remitted", Money.format(r.actualRemittedPaisa), bold = true)
                    KeyValue("Difference", Money.format(res.actualDifferencePaisa), valueColor = profitColor(res.actualDifferencePaisa ?: 0))
                    KeyValue("Settled on", Dates.format(r.settlementDate))
                }
                Row {
                    TextButton(onClick = { editing = r }) { Text(if (r.actualRemittedPaisa == null) "Record settlement" else "Edit") }
                    TextButton(onClick = { nav.navigate(Routes.order(r.orderId)) }) { Text("Open order") }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettlementDialog(r: SettlementRow, vm: CodViewModel, onDismiss: () -> Unit) {
    var courierDed by remember { mutableStateOf(Money.toEditText(r.courierDeductionPaisa)) }
    var returnDed by remember { mutableStateOf(Money.toEditText(r.returnDeductionPaisa)) }
    var otherDed by remember { mutableStateOf(Money.toEditText(r.otherDeductionPaisa)) }
    var actual by remember { mutableStateOf(r.actualRemittedPaisa?.let { Money.toEditText(it) }.orEmpty()) }
    var reference by remember { mutableStateOf(r.reference) }
    var notes by remember { mutableStateOf(r.notes) }
    var disputed by remember { mutableStateOf(r.status == SettlementStatus.DISPUTED.name) }
    val preview = vm.preview(r, courierDed, returnDed, otherDed, actual)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settlement · ${r.orderCode}") },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyValue("COD amount", Money.format(r.expectedCodPaisa))
                MoneyField("Courier deductions", courierDed, { courierDed = it })
                MoneyField("Return deductions", returnDed, { returnDed = it })
                MoneyField("Other deductions", otherDed, { otherDed = it })
                KeyValue("Expected settlement", Money.format(preview.expectedSettlementPaisa), bold = true)
                MoneyField("Actual amount remitted", actual, { actual = it }, supporting = "Leave empty if not received yet")
                preview.actualDifferencePaisa?.let { KeyValue("Difference", Money.format(it), valueColor = profitColor(it)) }
                Field("Payment reference / CPR no.", reference, { reference = it })
                Field("Notes", notes, { notes = it }, singleLine = false)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(disputed, { disputed = it }); Text("Mark as disputed") }
            }
        },
        confirmButton = { TextButton(onClick = { vm.record(r, courierDed, returnDed, otherDed, actual, reference, notes, disputed); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
