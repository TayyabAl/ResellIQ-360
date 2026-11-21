package com.reselliq360.domain.calculators

import com.reselliq360.core.common.Dates

/** Lightweight rows the reports engine works on (decoupled from Room entities). */
data class ReportOrder(
    val id: Long,
    val code: String,
    val date: Long,
    val status: OrderStatus,
    val courier: String,
    val deliveryChargePaisa: Long,
    val discountPaisa: Long,
    val codAmountPaisa: Long,
    val items: List<ReportItem>
) {
    val itemsRevenue: Long get() = items.sumOf { it.unitPricePaisa * it.quantity }
    val itemsCost: Long get() = items.sumOf { it.unitCostPaisa * it.quantity }
    val revenue: Long get() = itemsRevenue - discountPaisa + deliveryChargePaisa
}

data class ReportItem(
    val productId: Long?,
    val productTitle: String,
    val brand: String,
    val supplier: String,
    val quantity: Int,
    val unitPricePaisa: Long,
    val unitCostPaisa: Long
)

data class ReportSettlement(
    val orderId: Long?,
    val courier: String,
    val expectedCodPaisa: Long,
    val deductionsPaisa: Long,
    val actualRemittedPaisa: Long?,
    val settlementDate: Long?,
    val status: SettlementStatus
)

data class PeriodRow(val key: String, val orders: Int, val revenuePaisa: Long, val expectedProfitPaisa: Long)
data class GroupProfitRow(val name: String, val units: Int, val revenuePaisa: Long, val costPaisa: Long) {
    val profitPaisa: Long get() = revenuePaisa - costPaisa
}
data class CourierRow(val courier: String, val shipments: Int, val deductionsPaisa: Long, val pendingPaisa: Long, val returned: Int)

data class ReportSummary(
    val totalOrders: Int,
    val delivered: Int,
    val returned: Int,
    val cancelled: Int,
    val returnRateBp: Long?,
    val cancellationRateBp: Long?,
    val expectedProfitPaisa: Long,
    val realizedProfitPaisa: Long,
    val settledCashPaisa: Long,
    val codPendingPaisa: Long,
    val expensesPaisa: Long,
    val netRealizedAfterExpensesPaisa: Long,
    val daily: List<PeriodRow>,
    val monthly: List<PeriodRow>,
    val byProduct: List<GroupProfitRow>,
    val byBrand: List<GroupProfitRow>,
    val bySupplier: List<GroupProfitRow>,
    val byCourier: List<CourierRow>
)

object ReportsCalculator {

    /** Estimated profit of a single order (not yet realised). */
    fun expectedProfit(o: ReportOrder): Long = when (o.status) {
        OrderStatus.CANCELLED, OrderStatus.RETURNED -> 0L
        else -> o.itemsRevenue - o.discountPaisa - o.itemsCost
    }

    /**
     * Realised profit = actual remittance received − cost of goods for orders whose settlement is SETTLED.
     * For returned orders the remittance is usually 0 or negative (deductions) and cost of goods is assumed
     * recovered (item comes back), so only the remittance counts.
     */
    fun realizedProfit(orders: Map<Long, ReportOrder>, settlements: List<ReportSettlement>): Long =
        settlements.filter { it.status == SettlementStatus.SETTLED && it.actualRemittedPaisa != null }.sumOf { s ->
            val o = s.orderId?.let { orders[it] }
            val cogs = if (o != null && o.status != OrderStatus.RETURNED) o.itemsCost else 0L
            s.actualRemittedPaisa!! - cogs
        }

    private fun rate(part: Int, total: Int): Long? = if (total == 0) null else part * 10_000L / total

    fun build(
        orders: List<ReportOrder>,
        settlements: List<ReportSettlement>,
        expensesPaisa: Long
    ): ReportSummary {
        val byId = orders.associateBy { it.id }
        val delivered = orders.count { it.status == OrderStatus.DELIVERED }
        val returned = orders.count { it.status == OrderStatus.RETURNED }
        val cancelled = orders.count { it.status == OrderStatus.CANCELLED }
        val shippedOutcomes = delivered + returned
        val expected = orders.sumOf { expectedProfit(it) }
        val realized = realizedProfit(byId, settlements)
        val settledCash = settlements.filter { it.status == SettlementStatus.SETTLED }.sumOf { it.actualRemittedPaisa ?: 0L }
        val pending = settlements.filter { it.status != SettlementStatus.SETTLED }.sumOf { it.expectedCodPaisa - it.deductionsPaisa }

        val valid = orders.filter { it.status != OrderStatus.CANCELLED }
        fun periodRows(keyOf: (Long) -> String) = valid.groupBy { keyOf(it.date) }.map { (k, list) ->
            PeriodRow(k, list.size, list.sumOf { it.revenue }, list.sumOf { expectedProfit(it) })
        }.sortedByDescending { it.key }

        val soldItems = valid.filter { it.status != OrderStatus.RETURNED }.flatMap { it.items }
        fun group(keyOf: (ReportItem) -> String) = soldItems.groupBy(keyOf).map { (k, list) ->
            GroupProfitRow(k.ifBlank { "Unknown" }, list.sumOf { it.quantity },
                list.sumOf { it.unitPricePaisa * it.quantity }, list.sumOf { it.unitCostPaisa * it.quantity })
        }.sortedByDescending { it.profitPaisa }

        val courierRows = (orders.map { it.courier } + settlements.map { it.courier }).filter { it.isNotBlank() }.distinct().map { c ->
            val sets = settlements.filter { it.courier == c }
            CourierRow(
                courier = c,
                shipments = orders.count { it.courier == c && it.status !in setOf(OrderStatus.NEW_INQUIRY, OrderStatus.CONFIRMED, OrderStatus.CANCELLED) },
                deductionsPaisa = sets.sumOf { it.deductionsPaisa },
                pendingPaisa = sets.filter { it.status != SettlementStatus.SETTLED }.sumOf { it.expectedCodPaisa - it.deductionsPaisa },
                returned = orders.count { it.courier == c && it.status == OrderStatus.RETURNED }
            )
        }.sortedByDescending { it.shipments }

        return ReportSummary(
            totalOrders = orders.size,
            delivered = delivered,
            returned = returned,
            cancelled = cancelled,
            returnRateBp = rate(returned, shippedOutcomes),
            cancellationRateBp = rate(cancelled, orders.size),
            expectedProfitPaisa = expected,
            realizedProfitPaisa = realized,
            settledCashPaisa = settledCash,
            codPendingPaisa = pending,
            expensesPaisa = expensesPaisa,
            netRealizedAfterExpensesPaisa = realized - expensesPaisa,
            daily = periodRows { Dates.dayKey(it) },
            monthly = periodRows { Dates.monthKey(it) },
            byProduct = group { it.productTitle },
            byBrand = group { it.brand },
            bySupplier = group { it.supplier },
            byCourier = courierRows
        )
    }
}
