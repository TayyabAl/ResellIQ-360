package com.reselliq360.features.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.entities.ExpenseEntity
import com.reselliq360.data.repositories.ReportsRepository
import com.reselliq360.domain.calculators.GroupProfitRow
import com.reselliq360.domain.calculators.ReportSummary
import com.reselliq360.features.cod.DatePreset
import com.reselliq360.features.cod.range
import com.reselliq360.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ReportTab(val label: String) { SUMMARY("Summary"), DAILY("Daily"), MONTHLY("Monthly"), PRODUCT("Products"), BRAND("Brands"), SUPPLIER("Suppliers"), COURIER("Couriers"), EXPENSES("Expenses") }

class ReportsViewModel(private val c: AppContainer) : ViewModel() {
    var preset by mutableStateOf(DatePreset.MONTH)
        private set
    var tab by mutableStateOf(ReportTab.SUMMARY)
    var summary by mutableStateOf<ReportSummary?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    val expenses = c.expenses.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init { refresh() }

    private fun currentRange(): ReportsRepository.Range { val (f, t) = preset.range(); return ReportsRepository.Range(f, t) }

    fun choosePreset(p: DatePreset) { preset = p; refresh() }

    fun refresh() {
        viewModelScope.launch {
            loading = true
            summary = runCatching { c.reports.build(currentRange()) }.getOrNull()
            loading = false
        }
    }

    fun csvFor(t: ReportTab): suspend () -> String = {
        val s = summary ?: c.reports.build(currentRange())
        when (t) {
            ReportTab.SUMMARY -> c.reports.csvSummary(s, currentRange())
            ReportTab.DAILY -> c.reports.csvPeriods(s.daily, "Day")
            ReportTab.MONTHLY -> c.reports.csvPeriods(s.monthly, "Month")
            ReportTab.PRODUCT -> c.reports.csvGroups(s.byProduct, "Product")
            ReportTab.BRAND -> c.reports.csvGroups(s.byBrand, "Brand")
            ReportTab.SUPPLIER -> c.reports.csvGroups(s.bySupplier, "Supplier")
            ReportTab.COURIER -> c.reports.csvCouriers(s.byCourier)
            ReportTab.EXPENSES -> c.reports.csvOrders(currentRange())
        }
    }

    fun writeCsv(uri: Uri, t: ReportTab) {
        viewModelScope.launch {
            val csv = csvFor(t)()
            runCatching {
                withContext(Dispatchers.IO) {
                    // keep a copy in ResellIQ360/Reports as well
                    File(c.storage.reportsDir(), "${t.name.lowercase()}-${Dates.format(System.currentTimeMillis(), "yyyyMMdd-HHmm")}.csv").writeText(csv)
                    c.appContext.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } ?: error("Cannot write file")
                }
            }.onSuccess { message = "CSV exported" }.onFailure { message = it.message }
        }
    }


    fun addExpense(category: String, amount: String, note: String) {
        viewModelScope.launch {
            c.expenses.add(ExpenseEntity(category = category.ifBlank { "General" }, amountPaisa = Money.parseToPaisa(amount) ?: 0, note = note.trim()))
                .onSuccess { message = "Expense added"; refresh() }.onFailure { message = it.message }
        }
    }
    fun deleteExpense(e: ExpenseEntity) { viewModelScope.launch { c.expenses.delete(e); refresh() } }
}

@Composable
fun ReportsScreen(nav: NavController) {
    val vm = appViewModel { ReportsViewModel(it) }
    val ctx = LocalContext.current
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val s = vm.summary
    var exportTab by remember { mutableStateOf(ReportTab.SUMMARY) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> if (uri != null) vm.writeCsv(uri, exportTab) }

    ScreenColumn {
        ChipRow(DatePreset.entries, vm.preset, { it.label }) { vm.choosePreset(it) }
        ChipRow(ReportTab.entries, vm.tab, { it.label }) { vm.tab = it }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (s == null) { EmptyState("No report", "Could not build the report."); return@ScreenColumn }

        when (vm.tab) {
            ReportTab.SUMMARY -> SectionCard("Summary") {
                if (s.totalOrders == 0) Text("No orders in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                KeyValue("Orders", s.totalOrders.toString())
                KeyValue("Delivered", s.delivered.toString())
                KeyValue("Returned", s.returned.toString())
                KeyValue("Cancelled", s.cancelled.toString())
                KeyValue("Return rate", Money.formatBp(s.returnRateBp))
                KeyValue("Cancellation rate", Money.formatBp(s.cancellationRateBp))
                HorizontalDivider()
                KeyValue("Expected profit (estimate)", Money.format(s.expectedProfitPaisa), valueColor = profitColor(s.expectedProfitPaisa))
                KeyValue("Realized profit (settled COD)", Money.format(s.realizedProfitPaisa), bold = true, valueColor = profitColor(s.realizedProfitPaisa))
                KeyValue("Cash received from couriers", Money.format(s.settledCashPaisa))
                KeyValue("COD pending", Money.format(s.codPendingPaisa))
                KeyValue("Expenses", Money.format(s.expensesPaisa))
                KeyValue("Realized after expenses", Money.format(s.netRealizedAfterExpensesPaisa), bold = true, valueColor = profitColor(s.netRealizedAfterExpensesPaisa))
            }
            ReportTab.DAILY, ReportTab.MONTHLY -> SectionCard(if (vm.tab == ReportTab.DAILY) "Daily sales" else "Monthly sales") {
                val rows = if (vm.tab == ReportTab.DAILY) s.daily else s.monthly
                if (rows.isEmpty()) Text("No sales in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                rows.forEach { r ->
                    Row { Text(r.key, Modifier.weight(1f)); Text("${r.orders} orders", Modifier.weight(0.8f)); Text(Money.format(r.revenuePaisa), Modifier.weight(1f)) }
                }
            }
            ReportTab.PRODUCT -> GroupList("Product-wise profitability", s.byProduct)
            ReportTab.BRAND -> GroupList("Brand-wise profitability", s.byBrand)
            ReportTab.SUPPLIER -> GroupList("Supplier-wise sourcing", s.bySupplier)
            ReportTab.COURIER -> SectionCard("Courier costs") {
                if (s.byCourier.isEmpty()) Text("No courier data.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                s.byCourier.forEach { r ->
                    Text(r.courier, style = MaterialTheme.typography.titleSmall)
                    KeyValue("Shipments", r.shipments.toString()); KeyValue("Deductions", Money.format(r.deductionsPaisa))
                    KeyValue("COD pending", Money.format(r.pendingPaisa)); KeyValue("Returned", r.returned.toString())
                    HorizontalDivider()
                }
            }
            ReportTab.EXPENSES -> ExpensesSection(expenses, vm)
        }
        OutlinedButton(onClick = {
            exportTab = vm.tab
            val name = if (vm.tab == ReportTab.EXPENSES) "orders" else vm.tab.name.lowercase()
            exporter.launch("reselliq-$name-${Dates.format(System.currentTimeMillis(), "yyyyMMdd")}.csv")
        }, Modifier.fillMaxWidth()) { Text(if (vm.tab == ReportTab.EXPENSES) "Export orders CSV" else "Export ${vm.tab.label} CSV") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GroupList(title: String, rows: List<GroupProfitRow>) {
    SectionCard(title) {
        if (rows.isEmpty()) Text("No sold items in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text("${r.units} units · revenue ${Money.format(r.revenuePaisa)} · cost ${Money.format(r.costPaisa)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(Money.format(r.profitPaisa), color = profitColor(r.profitPaisa))
            }
        }
    }
}

@Composable
private fun ExpensesSection(expenses: List<ExpenseEntity>, vm: ReportsViewModel) {
    var category by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    SectionCard("Business expenses") {
        Text("Record expenses that are not per-order (ads budget, packaging stock, mobile data…). They reduce realized profit in reports.", style = MaterialTheme.typography.bodySmall)
        ChipRow(listOf("Advertising", "Packaging", "Transport", "Internet", "Other"), category, { it }) { category = it }
        MoneyField("Amount", amount, { amount = it })
        Field("Note", note, { note = it })
        Button(onClick = { vm.addExpense(category, amount, note); amount = ""; note = "" }, enabled = amount.isNotBlank()) { Text("Add expense") }
        expenses.forEach { e ->
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${e.category} · ${Money.format(e.amountPaisa)}")
                    Text("${Dates.format(e.date)} ${e.note}", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { vm.deleteExpense(e) }) { Text("Delete") }
            }
        }
    }
}
