package com.reselliq360.data.repositories

import androidx.room.withTransaction
import com.reselliq360.core.common.CsvWriter
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.data.entities.*
import com.reselliq360.domain.calculators.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

// ------------------------------------------------------------------ Pricing
class PricingRepository(private val db: AppDatabase) {
    private val dao = db.pricingDao()
    fun observeProfiles() = dao.observeProfiles()
    suspend fun profiles() = dao.profiles()
    fun observeCalcs(productId: Long) = dao.observeCalcs(productId)
    suspend fun latestCalc(productId: Long) = dao.latestCalc(productId)

    suspend fun saveProfile(p: CostProfileEntity): Result<Long> = runCatching {
        require(p.name.isNotBlank()) { "Profile name is required" }
        db.withTransaction {
            if (p.isDefault) dao.clearDefault()
            dao.upsertProfile(p)
        }
    }
    suspend fun deleteProfile(p: CostProfileEntity) = dao.deleteProfile(p)

    suspend fun saveCalculation(productId: Long, input: ProfitInput, result: ProfitResult, competitors: List<Long>): Long =
        dao.insertCalc(
            ProfitCalculationEntity(
                productId = productId, supplierPricePaisa = input.supplierPricePaisa, inboundShippingPaisa = input.inboundShippingPaisa,
                courierPaisa = input.courierCostPaisa, codFeeBp = input.codFeeBp, codFeeFixedPaisa = input.codFeeFixedPaisa,
                packagingPaisa = input.packagingPaisa, advertisingPaisa = input.advertisingPaisa, paymentFeeBp = input.paymentFeeBp,
                returnRateBp = input.returnRateBp, returnChargePaisa = input.returnChargePaisa, otherPaisa = input.otherExpensesPaisa,
                sellingPricePaisa = input.sellingPricePaisa, discountPaisa = input.discountPaisa, deliveryMode = input.deliveryMode.name,
                customerDeliveryChargePaisa = input.customerDeliveryChargePaisa, competitorPrices = competitors.joinToString(",") { Money.toEditText(it) },
                totalCostPaisa = result.totalCostPaisa, netProfitPaisa = result.netProfitPaisa, netMarginBp = result.netMarginBp
            )
        )

    suspend fun ensureDefaults() {
        if (dao.profiles().isEmpty()) {
            // Editable starting points — the user must adjust these to their real courier rates.
            dao.upsertProfile(CostProfileEntity(name = "COD – delivery included", courierPaisa = Money.rupees(250), codFeeBp = 400, packagingPaisa = Money.rupees(50), returnRateBp = 1500, returnChargePaisa = Money.rupees(200), isDefault = true))
            dao.upsertProfile(CostProfileEntity(name = "COD – customer pays delivery", courierPaisa = Money.rupees(250), codFeeBp = 400, packagingPaisa = Money.rupees(50), returnRateBp = 1500, returnChargePaisa = Money.rupees(200), deliveryMode = DeliveryMode.CUSTOMER_PAYS_SEPARATELY.name, customerDeliveryChargePaisa = Money.rupees(250)))
        }
    }
}

fun CostProfileEntity.applyTo(base: ProfitInput): ProfitInput = base.copy(
    inboundShippingPaisa = inboundShippingPaisa, courierCostPaisa = courierPaisa, codFeeBp = codFeeBp, codFeeFixedPaisa = codFeeFixedPaisa,
    packagingPaisa = packagingPaisa, advertisingPaisa = advertisingPaisa, paymentFeeBp = paymentFeeBp, returnRateBp = returnRateBp,
    returnChargePaisa = returnChargePaisa, otherExpensesPaisa = otherPaisa,
    deliveryMode = runCatching { DeliveryMode.valueOf(deliveryMode) }.getOrDefault(DeliveryMode.INCLUDED_IN_PRICE),
    customerDeliveryChargePaisa = customerDeliveryChargePaisa
)

// ------------------------------------------------------------------ Listings
class ListingRepository(private val db: AppDatabase) {
    private val dao = db.listingDao()
    fun observeAll() = dao.observeAll()
    fun observeForProduct(id: Long) = dao.observeForProduct(id)
    fun observeCount() = dao.observeCount()
    suspend fun get(id: Long) = dao.get(id)
    suspend fun forProduct(productId: Long) = dao.forProduct(productId)
    suspend fun save(l: ListingEntity): Long = dao.upsert(l.copy(updatedAt = System.currentTimeMillis()))
    suspend fun delete(l: ListingEntity) = dao.delete(l)
}

// ------------------------------------------------------------------ Orders
data class OrderItemDraft(val productId: Long?, val title: String, val variant: String, val quantity: Int, val unitPricePaisa: Long, val unitCostPaisa: Long)

data class OrderDraft(
    val id: Long = 0,
    val orderCode: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val address: String = "",
    val city: String = "",
    val deliveryCharges: String = "",
    val discount: String = "",
    val courierId: Long? = null,
    val trackingNumber: String = "",
    val orderDate: Long = System.currentTimeMillis(),
    val status: OrderStatus = OrderStatus.NEW_INQUIRY,
    val notes: String = "",
    val items: List<OrderItemDraft> = emptyList(),
    val codOverride: String = ""
) {
    val itemsTotal: Long get() = items.sumOf { it.unitPricePaisa * it.quantity }
    val deliveryPaisa: Long get() = Money.parseToPaisa(deliveryCharges) ?: 0L
    val discountPaisa: Long get() = Money.parseToPaisa(discount) ?: 0L
    val computedCod: Long get() = (itemsTotal - discountPaisa + deliveryPaisa).coerceAtLeast(0)
    val codAmount: Long get() = Money.parseToPaisa(codOverride) ?: computedCod

    fun validationError(): String? = when {
        customerName.isBlank() -> "Customer name is required."
        items.isEmpty() -> "Add at least one product."
        items.any { it.quantity <= 0 } -> "Quantity must be at least 1."
        customerPhone.isNotBlank() && customerPhone.filter { it.isDigit() }.length !in 10..13 -> "Phone number looks incomplete."
        deliveryCharges.isNotBlank() && Money.parseToPaisa(deliveryCharges) == null -> "Delivery charges must be a number."
        else -> null
    }
}

class OrderRepository(private val db: AppDatabase) {
    private val orders = db.orderDao()
    private val couriers = db.courierDao()
    private val cod = db.codDao()

    fun observeRows(query: String, status: String, limit: Int) = orders.observeRows(query.trim(), status, limit)
    fun observe(id: Long) = orders.observe(id)
    fun observeItems(id: Long) = orders.observeItems(id)
    fun observeLog(id: Long) = orders.observeLog(id)
    fun observeRecent() = orders.observeRecent()
    fun observeShipments(orderId: Long) = couriers.observeShipmentsForOrder(orderId)

    suspend fun nextOrderCode(now: Long = System.currentTimeMillis()): String {
        val prefix = "ORD-" + Dates.format(now, "yyMMdd") + "-"
        val n = orders.countWithPrefix(prefix) + 1
        return prefix + n.toString().padStart(3, '0')
    }

    suspend fun toDraft(id: Long): OrderDraft? {
        val o = orders.get(id) ?: return null
        val items = orders.items(id).map { OrderItemDraft(it.productId, it.productTitle, it.variant, it.quantity, it.unitPricePaisa, it.unitCostPaisa) }
        val computed = items.sumOf { it.unitPricePaisa * it.quantity } - o.discountPaisa + o.deliveryChargesPaisa
        return OrderDraft(o.id, o.orderCode, o.customerName, o.customerPhone, o.address, o.city, Money.toEditText(o.deliveryChargesPaisa),
            Money.toEditText(o.discountPaisa), o.courierId, o.trackingNumber, o.orderDate, OrderStatus.from(o.status), o.notes, items,
            if (o.codAmountPaisa != computed) Money.toEditText(o.codAmountPaisa) else "")
    }

    suspend fun save(d: OrderDraft): Result<Long> = runCatching {
        d.validationError()?.let { error(it) }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val id = if (d.id == 0L) {
                val code = d.orderCode.ifBlank { nextOrderCode(now) }
                val newId = orders.insert(OrderEntity(orderCode = code, customerName = d.customerName.trim(), customerPhone = d.customerPhone.trim(),
                    address = d.address.trim(), city = d.city.trim(), deliveryChargesPaisa = d.deliveryPaisa, discountPaisa = d.discountPaisa,
                    codAmountPaisa = d.codAmount, courierId = d.courierId, trackingNumber = d.trackingNumber.trim(), orderDate = d.orderDate,
                    status = d.status.name, notes = d.notes))
                orders.insertLog(OrderStatusLogEntity(orderId = newId, fromStatus = "", toStatus = d.status.name, note = "Order created"))
                newId
            } else {
                val existing = orders.get(d.id) ?: error("Order not found")
                orders.update(existing.copy(customerName = d.customerName.trim(), customerPhone = d.customerPhone.trim(), address = d.address.trim(),
                    city = d.city.trim(), deliveryChargesPaisa = d.deliveryPaisa, discountPaisa = d.discountPaisa, codAmountPaisa = d.codAmount,
                    courierId = d.courierId, trackingNumber = d.trackingNumber.trim(), orderDate = d.orderDate, notes = d.notes, updatedAt = now))
                orders.deleteItems(d.id)
                d.id
            }
            orders.insertItems(d.items.map { OrderItemEntity(orderId = id, productId = it.productId, productTitle = it.title, variant = it.variant,
                quantity = it.quantity, unitPricePaisa = it.unitPricePaisa, unitCostPaisa = it.unitCostPaisa) })
            // keep pending settlement amount in sync with edited COD
            cod.forOrder(id)?.let { s -> if (s.status == SettlementStatus.PENDING.name) cod.update(s.copy(expectedCodPaisa = d.codAmount, updatedAt = now)) }
            id
        }
    }

    /** Validated status change with history log, shipment sync and automatic COD settlement record. */
    suspend fun changeStatus(orderId: Long, to: OrderStatus, note: String = ""): Result<Unit> = runCatching {
        db.withTransaction {
            val o = orders.get(orderId) ?: error("Order not found")
            val from = OrderStatus.from(o.status)
            if (!OrderStatusMachine.canMove(from, to)) error("Cannot move from ${from.label} to ${to.label}.")
            if (from == to) return@withTransaction
            val now = System.currentTimeMillis()
            orders.update(o.copy(status = to.name, updatedAt = now))
            orders.insertLog(OrderStatusLogEntity(orderId = orderId, fromStatus = from.name, toStatus = to.name, note = note))
            val courier = o.courierId?.let { couriers.get(it) }
            couriers.latestShipment(orderId)?.let { sh ->
                val shipStatus = when (to) {
                    OrderStatus.IN_TRANSIT -> "IN_TRANSIT"; OrderStatus.DELIVERED -> "DELIVERED"; OrderStatus.RETURNED -> "RETURNED"
                    OrderStatus.CANCELLED -> "CANCELLED"; else -> sh.status
                }
                couriers.updateShipment(sh.copy(status = shipStatus, deliveredAt = if (to == OrderStatus.DELIVERED) now else sh.deliveredAt, updatedAt = now))
            }
            if (to == OrderStatus.DISPATCHED && couriers.latestShipment(orderId) == null && (o.trackingNumber.isNotBlank() || courier != null)) {
                couriers.insertShipment(CourierShipmentEntity(orderId = orderId, courierId = o.courierId, courierName = courier?.name ?: "Manual",
                    shipmentNumber = o.trackingNumber, codAmountPaisa = o.codAmountPaisa,
                    chargesPaisa = courier?.let { it.deliveryPaisa + Money.percentOf(o.codAmountPaisa, it.codFeeBp) + it.codFeeFixedPaisa } ?: 0L))
            }
            if (OrderStatusMachine.needsSettlement(to, o.codAmountPaisa)) {
                val existing = cod.forOrder(orderId)
                val expectedCourierDed = courier?.let { it.deliveryPaisa + Money.percentOf(o.codAmountPaisa, it.codFeeBp) + it.codFeeFixedPaisa } ?: 0L
                if (existing == null) {
                    if (to == OrderStatus.RETURNED) {
                        cod.insert(CODSettlementEntity(orderId = orderId, courierId = o.courierId, courierName = courier?.name.orEmpty(), expectedCodPaisa = 0,
                            courierDeductionPaisa = courier?.deliveryPaisa ?: 0L, returnDeductionPaisa = courier?.returnPaisa ?: 0L, notes = "Returned shipment"))
                    } else {
                        cod.insert(CODSettlementEntity(orderId = orderId, courierId = o.courierId, courierName = courier?.name.orEmpty(),
                            expectedCodPaisa = o.codAmountPaisa, courierDeductionPaisa = expectedCourierDed))
                    }
                } else if (to == OrderStatus.RETURNED && existing.status == SettlementStatus.PENDING.name) {
                    cod.update(existing.copy(expectedCodPaisa = 0, courierDeductionPaisa = courier?.deliveryPaisa ?: existing.courierDeductionPaisa,
                        returnDeductionPaisa = courier?.returnPaisa ?: 0L, notes = "Returned after delivery", updatedAt = now))
                }
            }
        }
    }

    /** Cancelled/new orders without settlement history can be deleted; others must be kept. */
    suspend fun delete(orderId: Long): Result<Unit> = runCatching {
        val o = orders.get(orderId) ?: return@runCatching
        require(cod.forOrder(orderId) == null && couriers.latestShipment(orderId) == null) { "This order has shipment/COD history and cannot be deleted. Cancel it instead." }
        orders.delete(o)
    }
}

// ------------------------------------------------------------------ Courier
interface CourierApiClient {
    /** Implement with an official courier API later. Credentials must come from user input stored encrypted, never hard-coded. */
    val courierName: String
    suspend fun bookShipment(order: OrderEntity): Result<String>
    suspend fun trackingStatus(shipmentNumber: String): Result<String>
}

/** Default: manual booking — the user books on the courier portal and types the tracking number. */
class ManualCourierClient(override val courierName: String) : CourierApiClient {
    override suspend fun bookShipment(order: OrderEntity): Result<String> = Result.failure(UnsupportedOperationException("Manual courier: book on the courier website and enter the tracking number."))
    override suspend fun trackingStatus(shipmentNumber: String): Result<String> = Result.failure(UnsupportedOperationException("Open the tracking link to check status."))
}

class CourierRepository(private val db: AppDatabase) {
    private val dao = db.courierDao()
    fun observeAll() = dao.observeAll()
    fun observeShipments(limit: Int) = dao.observeShipments(limit)
    suspend fun all() = dao.all()
    suspend fun save(c: CourierEntity): Result<Long> = runCatching {
        require(c.name.isNotBlank()) { "Courier name is required" }
        require(c.trackingUrlTemplate.isBlank() || c.trackingUrlTemplate.startsWith("http")) { "Tracking URL must start with http" }
        if (c.id == 0L) dao.insert(c) else { dao.update(c); c.id }
    }
    suspend fun deactivate(c: CourierEntity) = dao.update(c.copy(isActive = false))
    suspend fun addShipment(s: CourierShipmentEntity): Result<Long> = runCatching {
        require(s.shipmentNumber.isNotBlank()) { "Shipment / tracking number is required" }
        val id = dao.insertShipment(s)
        db.orderDao().get(s.orderId)?.let { o ->
            if (o.trackingNumber.isBlank()) db.orderDao().update(o.copy(trackingNumber = s.shipmentNumber, courierId = o.courierId ?: s.courierId))
        }
        id
    }
    suspend fun updateShipment(s: CourierShipmentEntity) = dao.updateShipment(s.copy(updatedAt = System.currentTimeMillis()))
    fun client(c: CourierEntity): CourierApiClient = ManualCourierClient(c.name)

    companion object {
        fun trackingUrl(template: String, tracking: String): String? =
            if (template.isBlank() || tracking.isBlank()) null
            else if (template.contains("{tracking}")) template.replace("{tracking}", java.net.URLEncoder.encode(tracking.trim(), "UTF-8"))
            else template + java.net.URLEncoder.encode(tracking.trim(), "UTF-8")
    }
}

// ------------------------------------------------------------------ COD
class CodRepository(private val db: AppDatabase) {
    private val dao = db.codDao()
    fun observeRows(status: String, courierId: Long, from: Long, to: Long, query: String) = dao.observeRows(status, courierId, from, to, query.trim())
    suspend fun get(id: Long) = dao.get(id)

    suspend fun record(id: Long, courierDed: Long, returnDed: Long, otherDed: Long, actual: Long?, date: Long?, reference: String, notes: String, disputed: Boolean): Result<CodSettlementResult> = runCatching {
        val s = dao.get(id) ?: error("Settlement not found")
        val r = CodReconciler.reconcile(s.expectedCodPaisa, courierDed, returnDed, otherDed, actual, disputed)
        dao.update(s.copy(courierDeductionPaisa = courierDed, returnDeductionPaisa = returnDed, otherDeductionPaisa = otherDed,
            actualRemittedPaisa = actual, settlementDate = if (actual != null) (date ?: System.currentTimeMillis()) else null,
            status = r.status.name, reference = reference.trim(), notes = notes.trim(), updatedAt = System.currentTimeMillis()))
        r
    }
}

// ------------------------------------------------------------------ Expenses
class ExpenseRepository(private val db: AppDatabase) {
    private val dao = db.expenseDao()
    fun observeAll() = dao.observeAll()
    suspend fun add(e: ExpenseEntity): Result<Long> = runCatching { require(e.amountPaisa > 0) { "Amount must be greater than 0" }; dao.insert(e) }
    suspend fun delete(e: ExpenseEntity) = dao.delete(e)
}

// ------------------------------------------------------------------ Trends
class TrendRepository(private val db: AppDatabase) {
    private val dao = db.trendDao()
    fun observeAll() = dao.observeAll()
    suspend fun get(id: Long) = dao.get(id)

    /** Saving the same keyword again counts as another sighting instead of a duplicate row. */
    suspend fun recordSighting(keyword: String, platform: TrendPlatform, url: String, advertiser: String, priceSeen: Long?, notes: String): Long {
        val k = keyword.trim()
        require(k.isNotEmpty()) { "Product keyword is required" }
        val existing = dao.findByKeyword(k)
        val now = System.currentTimeMillis()
        return if (existing != null) {
            val advertisers = (existing.advertisers.split(',').map { it.trim() } + advertiser.trim()).filter { it.isNotEmpty() }.distinct().joinToString(", ")
            dao.update(existing.copy(sightings = existing.sightings + 1, lastSeenAt = now, advertisers = advertisers,
                adUrl = url.ifBlank { existing.adUrl }, priceSeenPaisa = priceSeen ?: existing.priceSeenPaisa,
                notes = listOf(existing.notes, notes).filter { it.isNotBlank() }.joinToString("\n")))
            existing.id
        } else {
            dao.insert(TrendSignalEntity(keyword = k, platform = platform.name, advertisers = advertiser.trim(), adUrl = url.trim(), priceSeenPaisa = priceSeen, notes = notes.trim()))
        }
    }

    suspend fun update(t: TrendSignalEntity) = dao.update(t)
    suspend fun delete(t: TrendSignalEntity) = dao.delete(t)

    fun score(t: TrendSignalEntity, now: Long = System.currentTimeMillis()): Int = TrendScorer.score(
        TrendScorer.Signal(t.sightings, t.activeAdsCount, t.daysRunning, t.advertisers.split(',').count { it.isNotBlank() }, t.lastSeenAt, now)
    )

    companion object {
        fun adLibraryUrl(keyword: String, country: String = "PK"): String =
            "https://www.facebook.com/ads/library/?active_status=active&ad_type=all&country=$country&q=" +
                java.net.URLEncoder.encode(keyword.trim(), "UTF-8") + "&search_type=keyword_unordered&media_type=all"
        fun darazSearchUrl(keyword: String) = "https://www.daraz.pk/catalog/?q=" + java.net.URLEncoder.encode(keyword.trim(), "UTF-8")
        fun marketplaceSearchUrl(keyword: String) = "https://www.facebook.com/marketplace/search/?query=" + java.net.URLEncoder.encode(keyword.trim(), "UTF-8")
        fun tiktokCreativeCenterUrl() = "https://ads.tiktok.com/business/creativecenter/inspiration/topads/pc/en"
    }
}

// ------------------------------------------------------------------ Reports
class ReportsRepository(private val db: AppDatabase) {

    data class Range(val from: Long, val to: Long)

    suspend fun build(range: Range): ReportSummary {
        val orders = db.orderDao().inRange(range.from, range.to)
        val reportOrders = toReportOrders(orders)
        val settlementsAll = db.codDao().all()
        val ids = orders.map { it.id }.toSet()
        val settlements = settlementsAll.filter { it.orderId in ids }.map { toReportSettlement(it) }
        val expenses = db.expenseDao().total(range.from, range.to)
        return ReportsCalculator.build(reportOrders, settlements, expenses)
    }

    private suspend fun toReportOrders(orders: List<OrderEntity>): List<ReportOrder> {
        if (orders.isEmpty()) return emptyList()
        val items = orders.map { it.id }.chunked(500).flatMap { db.orderDao().itemsFor(it) }.groupBy { it.orderId }
        val products = db.productDao().all().associateBy { it.id }
        val brands = db.brandDao().all().associateBy { it.id }
        val suppliers = db.supplierDao().all().associateBy { it.id }
        val couriers = db.courierDao().all().associateBy { it.id }
        return orders.map { o ->
            ReportOrder(o.id, o.orderCode, o.orderDate, OrderStatus.from(o.status), o.courierId?.let { couriers[it]?.name }.orEmpty(),
                o.deliveryChargesPaisa, o.discountPaisa, o.codAmountPaisa,
                items[o.id].orEmpty().map { i ->
                    val p = i.productId?.let { products[it] }
                    ReportItem(i.productId, i.productTitle, p?.brandId?.let { brands[it]?.name }.orEmpty(), p?.supplierId?.let { suppliers[it]?.name }.orEmpty(),
                        i.quantity, i.unitPricePaisa, i.unitCostPaisa)
                })
        }
    }

    private fun toReportSettlement(s: CODSettlementEntity) = ReportSettlement(
        s.orderId, s.courierName, s.expectedCodPaisa, s.courierDeductionPaisa + s.returnDeductionPaisa + s.otherDeductionPaisa,
        s.actualRemittedPaisa, s.settlementDate, SettlementStatus.from(s.status)
    )

    /** Live dashboard numbers straight from the database. */
    fun observeDashboard(): Flow<DashboardNumbers> = combine(
        db.orderDao().observeAllOrders(), db.orderDao().observeAllItems(), db.codDao().observeAll(), db.expenseDao().observeEvery()
    ) { orders, items, settlements, expenses ->
        val itemsByOrder = items.groupBy { it.orderId }
        val ro = orders.map { o ->
            ReportOrder(o.id, o.orderCode, o.orderDate, OrderStatus.from(o.status), "", o.deliveryChargesPaisa, o.discountPaisa, o.codAmountPaisa,
                itemsByOrder[o.id].orEmpty().map { ReportItem(it.productId, it.productTitle, "", "", it.quantity, it.unitPricePaisa, it.unitCostPaisa) })
        }
        val byId = ro.associateBy { it.id }
        val rs = settlements.map { toReportSettlement(it) }
        val now = System.currentTimeMillis()
        val monthStart = Dates.startOfMonth(now)
        val months = (5 downTo 0).map { Dates.startOfMonth(Dates.addMonths(monthStart, -it)) }
        val chart = months.map { start ->
            val end = Dates.addMonths(start, 1) - 1
            val exp = ro.filter { it.date in start..end }.sumOf { ReportsCalculator.expectedProfit(it) }
            val real = ReportsCalculator.realizedProfit(byId, rs.filter { (it.settlementDate ?: 0L) in start..end })
            MonthPoint(Dates.format(start, "MMM"), exp, real)
        }
        DashboardNumbers(
            totalOrders = orders.size,
            pendingOrders = ro.count { it.status.isOpen },
            delivered = ro.count { it.status == OrderStatus.DELIVERED },
            returned = ro.count { it.status == OrderStatus.RETURNED },
            expectedProfitPaisa = ro.sumOf { ReportsCalculator.expectedProfit(it) },
            realizedProfitPaisa = ReportsCalculator.realizedProfit(byId, rs),
            pendingCodPaisa = rs.filter { it.status != SettlementStatus.SETTLED }.sumOf { it.expectedCodPaisa - it.deductionsPaisa },
            monthlyRevenuePaisa = rs.filter { it.status == SettlementStatus.SETTLED && (it.settlementDate ?: 0L) >= monthStart }.sumOf { it.actualRemittedPaisa ?: 0L },
            monthlyExpensesPaisa = expenses.filter { it.date >= monthStart }.sumOf { it.amountPaisa },
            chart = chart
        )
    }

    // ---------- CSV ----------
    fun csvSummary(s: ReportSummary, range: Range): String = CsvWriter()
        .row("ResellIQ 360 report", Dates.format(range.from) + " to " + Dates.format(range.to))
        .row("Metric", "Value")
        .row("Total orders", s.totalOrders).row("Delivered", s.delivered).row("Returned", s.returned).row("Cancelled", s.cancelled)
        .row("Return rate", Money.formatBp(s.returnRateBp)).row("Cancellation rate", Money.formatBp(s.cancellationRateBp))
        .row("Expected profit (PKR)", Money.toEditText(s.expectedProfitPaisa)).row("Realized profit (PKR)", Money.toEditText(s.realizedProfitPaisa))
        .row("Settled cash (PKR)", Money.toEditText(s.settledCashPaisa)).row("COD pending (PKR)", Money.toEditText(s.codPendingPaisa))
        .row("Expenses (PKR)", Money.toEditText(s.expensesPaisa)).row("Realized after expenses (PKR)", Money.toEditText(s.netRealizedAfterExpensesPaisa))
        .toString()

    fun csvPeriods(rows: List<PeriodRow>, label: String): String {
        val w = CsvWriter().row(label, "Orders", "Revenue (PKR)", "Expected profit (PKR)")
        rows.forEach { w.row(it.key, it.orders, Money.toEditText(it.revenuePaisa), Money.toEditText(it.expectedProfitPaisa)) }
        return w.toString()
    }

    fun csvGroups(rows: List<GroupProfitRow>, label: String): String {
        val w = CsvWriter().row(label, "Units", "Revenue (PKR)", "Cost (PKR)", "Profit (PKR)")
        rows.forEach { w.row(it.name, it.units, Money.toEditText(it.revenuePaisa), Money.toEditText(it.costPaisa), Money.toEditText(it.profitPaisa)) }
        return w.toString()
    }

    fun csvCouriers(rows: List<CourierRow>): String {
        val w = CsvWriter().row("Courier", "Shipments", "Deductions (PKR)", "COD pending (PKR)", "Returned")
        rows.forEach { w.row(it.courier, it.shipments, Money.toEditText(it.deductionsPaisa), Money.toEditText(it.pendingPaisa), it.returned) }
        return w.toString()
    }

    suspend fun csvOrders(range: Range): String {
        val orders = toReportOrders(db.orderDao().inRange(range.from, range.to))
        val w = CsvWriter().row("Order", "Date", "Status", "Courier", "Items", "Revenue (PKR)", "Cost (PKR)", "COD (PKR)")
        orders.sortedBy { it.date }.forEach { o ->
            w.row(o.code, Dates.format(o.date, "yyyy-MM-dd"), o.status.label, o.courier, o.items.joinToString("; ") { "${it.quantity}x ${it.productTitle}" },
                Money.toEditText(o.revenue), Money.toEditText(o.itemsCost), Money.toEditText(o.codAmountPaisa))
        }
        return w.toString()
    }
}

data class MonthPoint(val label: String, val expectedPaisa: Long, val realizedPaisa: Long)

data class DashboardNumbers(
    val totalOrders: Int = 0,
    val pendingOrders: Int = 0,
    val delivered: Int = 0,
    val returned: Int = 0,
    val expectedProfitPaisa: Long = 0,
    val realizedProfitPaisa: Long = 0,
    val pendingCodPaisa: Long = 0,
    val monthlyRevenuePaisa: Long = 0,
    val monthlyExpensesPaisa: Long = 0,
    val chart: List<MonthPoint> = emptyList()
)

// ------------------------------------------------------------------ Settings (key/value in Room)
class SettingsRepository(private val db: AppDatabase) {
    private val dao = db.settingsDao()
    fun observe(key: String) = dao.observe(key)
    suspend fun get(key: String, default: String = ""): String = dao.get(key) ?: default
    suspend fun put(key: String, value: String) = dao.put(AppSettingsEntity(key, value))

    companion object {
        const val THEME = "theme"            // DARK / LIGHT / SYSTEM
        const val TEMPLATE_EN = "template_en"
        const val TEMPLATE_UR = "template_ur"
        const val DELIVERY_INFO = "delivery_info"
        const val MIN_MARGIN = "min_margin_bp"
        const val TARGET_MARGIN = "target_margin_bp"
        const val PREMIUM_MARGIN = "premium_margin_bp"
        const val BUSINESS_NAME = "business_name"
    }
}
