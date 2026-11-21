package com.reselliq360.features.pricing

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
import com.reselliq360.core.common.Money
import com.reselliq360.data.entities.CostProfileEntity
import com.reselliq360.data.entities.ProductEntity
import com.reselliq360.data.repositories.SettingsRepository
import com.reselliq360.data.repositories.applyTo
import com.reselliq360.domain.calculators.*
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Text form state; converted to paisa/bp only in the ViewModel. */
data class ProfitForm(
    val supplier: String = "",
    val inbound: String = "",
    val courier: String = "",
    val codPct: String = "",
    val codFixed: String = "",
    val packaging: String = "",
    val advertising: String = "",
    val paymentPct: String = "",
    val returnRatePct: String = "",
    val returnCharge: String = "",
    val other: String = "",
    val selling: String = "",
    val discount: String = "",
    val deliveryMode: DeliveryMode = DeliveryMode.INCLUDED_IN_PRICE,
    val customerDelivery: String = "",
    val isCod: Boolean = true,
    val desiredProfit: String = "",
    val desiredMarginPct: String = "",
    val competitors: String = ""
) {
    fun toInput(): ProfitInput = ProfitInput(
        supplierPricePaisa = Money.parseToPaisa(supplier) ?: 0, inboundShippingPaisa = Money.parseToPaisa(inbound) ?: 0,
        courierCostPaisa = Money.parseToPaisa(courier) ?: 0, codFeeBp = Money.parsePercentToBp(codPct) ?: 0,
        codFeeFixedPaisa = Money.parseToPaisa(codFixed) ?: 0, packagingPaisa = Money.parseToPaisa(packaging) ?: 0,
        advertisingPaisa = Money.parseToPaisa(advertising) ?: 0, paymentFeeBp = Money.parsePercentToBp(paymentPct) ?: 0,
        returnRateBp = Money.parsePercentToBp(returnRatePct) ?: 0, returnChargePaisa = Money.parseToPaisa(returnCharge) ?: 0,
        otherExpensesPaisa = Money.parseToPaisa(other) ?: 0, sellingPricePaisa = Money.parseToPaisa(selling) ?: 0,
        discountPaisa = Money.parseToPaisa(discount) ?: 0, deliveryMode = deliveryMode,
        customerDeliveryChargePaisa = Money.parseToPaisa(customerDelivery) ?: 0, isCod = isCod
    )

    fun competitorPrices(): List<Long> = competitors.split(',', '\n', ';').mapNotNull { Money.parseToPaisa(it) }.filter { it > 0 }

    companion object {
        fun from(i: ProfitInput, keep: ProfitForm) = keep.copy(
            inbound = Money.toEditText(i.inboundShippingPaisa), courier = Money.toEditText(i.courierCostPaisa), codPct = Money.bpToEditText(i.codFeeBp),
            codFixed = Money.toEditText(i.codFeeFixedPaisa), packaging = Money.toEditText(i.packagingPaisa), advertising = Money.toEditText(i.advertisingPaisa),
            paymentPct = Money.bpToEditText(i.paymentFeeBp), returnRatePct = Money.bpToEditText(i.returnRateBp), returnCharge = Money.toEditText(i.returnChargePaisa),
            other = Money.toEditText(i.otherExpensesPaisa), deliveryMode = i.deliveryMode, customerDelivery = Money.toEditText(i.customerDeliveryChargePaisa)
        )
    }
}

class ProfitViewModel(private val c: AppContainer, initialProductId: Long) : ViewModel() {
    val products = c.products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val profiles = c.pricing.observeProfiles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var product by mutableStateOf<ProductEntity?>(null)
        private set
    var form by mutableStateOf(ProfitForm())
        private set
    var result by mutableStateOf<ProfitResult?>(null)
        private set
    var suggestions by mutableStateOf<List<PriceSuggestion>>(emptyList())
        private set
    var targetPrices by mutableStateOf<Pair<Long?, Long?>>(null to null)
        private set
    var message by mutableStateOf<String?>(null)
    private var margins = Triple(1000L, 2000L, 3000L)

    init {
        viewModelScope.launch {
            margins = Triple(
                c.settings.get(SettingsRepository.MIN_MARGIN, "1000").toLongOrNull() ?: 1000L,
                c.settings.get(SettingsRepository.TARGET_MARGIN, "2000").toLongOrNull() ?: 2000L,
                c.settings.get(SettingsRepository.PREMIUM_MARGIN, "3000").toLongOrNull() ?: 3000L
            )
            c.pricing.ensureDefaults()
            val def = c.pricing.profiles().firstOrNull { it.isDefault }
            if (def != null) form = ProfitForm.from(def.applyTo(form.toInput()), form)
            if (initialProductId != 0L) c.products.get(initialProductId)?.let { selectProduct(it) }
            recompute()
        }
    }

    fun selectProduct(p: ProductEntity) {
        product = p
        viewModelScope.launch {
            val last = c.pricing.latestCalc(p.id)
            form = if (last != null) form.copy(
                supplier = Money.toEditText(p.supplierPricePaisa), inbound = Money.toEditText(last.inboundShippingPaisa), courier = Money.toEditText(last.courierPaisa),
                codPct = Money.bpToEditText(last.codFeeBp), codFixed = Money.toEditText(last.codFeeFixedPaisa), packaging = Money.toEditText(last.packagingPaisa),
                advertising = Money.toEditText(last.advertisingPaisa), paymentPct = Money.bpToEditText(last.paymentFeeBp), returnRatePct = Money.bpToEditText(last.returnRateBp),
                returnCharge = Money.toEditText(last.returnChargePaisa), other = Money.toEditText(last.otherPaisa), selling = Money.toEditText(last.sellingPricePaisa),
                discount = Money.toEditText(last.discountPaisa), deliveryMode = runCatching { DeliveryMode.valueOf(last.deliveryMode) }.getOrDefault(DeliveryMode.INCLUDED_IN_PRICE),
                customerDelivery = Money.toEditText(last.customerDeliveryChargePaisa), competitors = last.competitorPrices
            ) else form.copy(supplier = Money.toEditText(p.supplierPricePaisa))
            recompute()
        }
    }

    fun update(f: ProfitForm) { form = f; recompute() }

    fun applyProfile(p: CostProfileEntity) { form = ProfitForm.from(p.applyTo(form.toInput()), form); recompute() }

    private fun recompute() {
        val input = form.toInput()
        result = ProfitCalculator.calculate(input)
        suggestions = if (input.supplierPricePaisa > 0) PriceRecommender.suggest(input, form.competitorPrices(), margins.first, margins.second, margins.third) else emptyList()
        val byProfit = Money.parseToPaisa(form.desiredProfit)?.let { ProfitCalculator.priceForProfit(input, it) }
        val byMargin = Money.parsePercentToBp(form.desiredMarginPct)?.let { ProfitCalculator.priceForMargin(input, it) }
        targetPrices = byProfit to byMargin
    }

    fun usePrice(p: Long) = update(form.copy(selling = Money.toEditText(p)))

    fun save() {
        val p = product ?: run { message = "Select a product to save this calculation"; return }
        val r = result ?: return
        viewModelScope.launch {
            c.pricing.saveCalculation(p.id, form.toInput(), r, form.competitorPrices())
            message = "Calculation saved for ${p.code}"
        }
    }

    fun saveAsProfile(name: String) {
        val i = form.toInput()
        viewModelScope.launch {
            c.pricing.saveProfile(CostProfileEntity(name = name, inboundShippingPaisa = i.inboundShippingPaisa, courierPaisa = i.courierCostPaisa, codFeeBp = i.codFeeBp,
                codFeeFixedPaisa = i.codFeeFixedPaisa, packagingPaisa = i.packagingPaisa, advertisingPaisa = i.advertisingPaisa, paymentFeeBp = i.paymentFeeBp,
                returnRateBp = i.returnRateBp, returnChargePaisa = i.returnChargePaisa, otherPaisa = i.otherExpensesPaisa, deliveryMode = i.deliveryMode.name,
                customerDeliveryChargePaisa = i.customerDeliveryChargePaisa))
                .onSuccess { message = "Cost profile saved" }.onFailure { message = it.message }
        }
    }
}

@Composable
fun ProfitScreen(nav: NavController, productId: Long) {
    val vm = appViewModel(key = "profit$productId") { ProfitViewModel(it, productId) }
    val products by vm.products.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val f = vm.form
    val r = vm.result
    val ctx = LocalContext.current
    var profileName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    profileName?.let { name ->
        AlertDialog(onDismissRequest = { profileName = null }, title = { Text("Save cost profile") },
            text = { Field("Profile name (e.g. TCS COD)", name, { profileName = it }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.saveAsProfile(name); profileName = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { profileName = null }) { Text("Cancel") } })
    }

    ScreenColumn {
        Selector("Product (optional)", products, vm.product, { "${it.code} · ${it.title}" }, vm::selectProduct, emptyText = "Quick calculation (no product)")
        Selector("Apply courier / cost profile", profiles, null, { it.name + if (it.isDefault) " (default)" else "" }, vm::applyProfile, emptyText = "Choose profile")

        SectionCard("Costs") {
            MoneyField("Supplier product price", f.supplier, { vm.update(f.copy(supplier = it)) })
            MoneyField("Inbound shipping (supplier → you)", f.inbound, { vm.update(f.copy(inbound = it)) })
            MoneyField("Courier delivery cost (you pay)", f.courier, { vm.update(f.copy(courier = it)) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(f.isCod, { vm.update(f.copy(isCod = it)) }); Text("Cash on Delivery order")
            }
            if (f.isCod) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PercentField("COD fee %", f.codPct, { vm.update(f.copy(codPct = it)) }, Modifier.weight(1f))
                MoneyField("COD fixed", f.codFixed, { vm.update(f.copy(codFixed = it)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Packaging", f.packaging, { vm.update(f.copy(packaging = it)) }, Modifier.weight(1f))
                MoneyField("Advertising / order", f.advertising, { vm.update(f.copy(advertising = it)) }, Modifier.weight(1f))
            }
            PercentField("Payment processing fee %", f.paymentPct, { vm.update(f.copy(paymentPct = it)) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PercentField("Return/RTO rate %", f.returnRatePct, { vm.update(f.copy(returnRatePct = it)) }, Modifier.weight(1f))
                MoneyField("Return charge", f.returnCharge, { vm.update(f.copy(returnCharge = it)) }, Modifier.weight(1f))
            }
            MoneyField("Other expenses", f.other, { vm.update(f.copy(other = it)) })
            TextButton(onClick = { profileName = "" }) { Text("Save these costs as a profile") }
        }

        SectionCard("Selling") {
            MoneyField("Selling price", f.selling, { vm.update(f.copy(selling = it)) })
            MoneyField("Discount", f.discount, { vm.update(f.copy(discount = it)) })
            Text("Delivery", style = MaterialTheme.typography.labelLarge)
            DeliveryMode.entries.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(f.deliveryMode == m, { vm.update(f.copy(deliveryMode = m)) }); Text(m.label, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (f.deliveryMode == DeliveryMode.CUSTOMER_PAYS_SEPARATELY)
                MoneyField("Delivery charge customer pays", f.customerDelivery, { vm.update(f.copy(customerDelivery = it)) }, supporting = "Counted once as revenue; your courier cost stays a cost.")
        }

        if (r != null) SectionCard("Result") {
            r.lines.filter { it.amountPaisa != 0L }.forEach { KeyValue(it.label, Money.format(it.amountPaisa)) }
            HorizontalDivider()
            KeyValue("Total cost", Money.format(r.totalCostPaisa), bold = true)
            KeyValue("Net revenue", Money.format(r.netRevenuePaisa), bold = true)
            if (r.customerDeliveryRevenuePaisa > 0) KeyValue("  incl. delivery charged", Money.format(r.customerDeliveryRevenuePaisa))
            KeyValue("Net profit (estimated)", Money.format(r.netProfitPaisa), bold = true, valueColor = profitColor(r.netProfitPaisa))
            KeyValue("Net margin", Money.formatBp(r.netMarginBp))
            KeyValue("Markup", Money.formatBp(r.markupBp))
            KeyValue("Break-even selling price", Money.format(r.breakEvenPricePaisa))
            r.warnings.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text("Estimated profit only. Actual profit is recorded after COD settlement.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Target pricing") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Desired profit", f.desiredProfit, { vm.update(f.copy(desiredProfit = it)) }, Modifier.weight(1f))
                PercentField("Desired margin %", f.desiredMarginPct, { vm.update(f.copy(desiredMarginPct = it)) }, Modifier.weight(1f))
            }
            vm.targetPrices.first?.let { p -> Row(verticalAlignment = Alignment.CenterVertically) { Text("Price for profit: ${Money.format(p)}", Modifier.weight(1f)); TextButton(onClick = { vm.usePrice(p) }) { Text("Use") } } }
            vm.targetPrices.second?.let { p -> Row(verticalAlignment = Alignment.CenterVertically) { Text("Price for margin: ${Money.format(p)}", Modifier.weight(1f)); TextButton(onClick = { vm.usePrice(p) }) { Text("Use") } } }
            Field("Competitor prices you saw (comma separated)", f.competitors, { vm.update(f.copy(competitors = it)) }, supporting = "Optional, entered manually.")
        }

        if (vm.suggestions.isNotEmpty()) SectionCard("Suggested prices") {
            Text("Suggestions from your costs and the competitor prices you entered — not verified market prices.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            vm.suggestions.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.label}: ${Money.format(s.pricePaisa)}", style = MaterialTheme.typography.titleSmall)
                        Text("Profit ${Money.format(s.profitPaisa)} · margin ${Money.formatBp(s.marginBp)}", style = MaterialTheme.typography.bodySmall)
                        Text(s.basis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { vm.usePrice(s.pricePaisa) }) { Text("Use") }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::save, Modifier.weight(1f), enabled = vm.product != null) { Text("Save calculation") }
            OutlinedButton(onClick = { vm.product?.let { nav.navigate(Routes.listing(it.id)) } }, Modifier.weight(1f), enabled = vm.product != null) { Text("Generate listing") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
