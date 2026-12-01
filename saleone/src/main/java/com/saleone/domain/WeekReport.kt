package com.saleone.domain

import com.saleone.data.LeadEntity
import com.saleone.data.LeadStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus

/** Numbers for one period (default: last 7 days) and the period before it, for comparison. */
data class PeriodStats(
    val revenue: Long, val profit: Long, val orders: Int, val delivered: Int, val returned: Int, val cancelled: Int,
    val leads: Int, val leadsOrdered: Int
) {
    val returnRatePct: Int get() = if (delivered + returned == 0) 0 else returned * 100 / (delivered + returned)
    val conversionPct: Int get() = if (leads == 0) 0 else leadsOrdered * 100 / leads
    val avgOrder: Long get() = if (delivered == 0) 0 else revenue / delivered
}

data class TopProduct(val title: String, val orders: Int, val profit: Long)

data class WeekReport(
    val from: Long, val to: Long,
    val now: PeriodStats, val before: PeriodStats,
    val codPending: Long,
    val top: List<TopProduct>,
    val newProducts: Int
)

/** A customer built from orders (grouped by phone number, or by name when no phone). */
data class Customer(
    val key: String, val name: String, val phone: String, val city: String,
    val orders: List<OrderEntity>
) {
    val count: Int get() = orders.count { it.status != OrderStatus.CANCELLED }
    val spent: Long get() = orders.filter { it.status == OrderStatus.DELIVERED }.sumOf { OrderMath.codDue(it) }
    val profit: Long get() = orders.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }.sumOf { OrderMath.actualProfit(it) }
    val returns: Int get() = orders.count { it.status == OrderStatus.RETURNED }
    val last: Long get() = orders.maxOfOrNull { it.createdAt } ?: 0
    val repeat: Boolean get() = count >= 2
}

object Reports {
    private const val DAY = 24L * 60 * 60 * 1000

    /** [from]..[to] inclusive. */
    fun stats(orders: List<OrderEntity>, leads: List<LeadEntity>, from: Long, to: Long): PeriodStats {
        val created = orders.filter { it.createdAt in from..to }
        val closed = orders.filter { it.updatedAt in from..to }
        val delivered = closed.filter { it.status == OrderStatus.DELIVERED }
        val l = leads.filter { it.createdAt in from..to }
        return PeriodStats(
            revenue = delivered.sumOf { OrderMath.codDue(it) },
            profit = closed.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }.sumOf { OrderMath.actualProfit(it) },
            orders = created.count { it.status != OrderStatus.CANCELLED },
            delivered = delivered.size,
            returned = closed.count { it.status == OrderStatus.RETURNED },
            cancelled = created.count { it.status == OrderStatus.CANCELLED },
            leads = l.size,
            leadsOrdered = l.count { it.status == LeadStatus.ORDERED }
        )
    }

    fun week(orders: List<OrderEntity>, leads: List<LeadEntity>, productCreated: List<Long>, now: Long = System.currentTimeMillis(), days: Int = 7): WeekReport {
        val from = now - days * DAY
        val prevFrom = from - days * DAY
        val closed = orders.filter { it.updatedAt in from..now && (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED) }
        val top = closed.groupBy { it.title.ifBlank { it.sku } }
            .map { (t, list) -> TopProduct(t, list.size, list.sumOf { OrderMath.actualProfit(it) }) }
            .sortedByDescending { it.profit }.take(5)
        val codPending = orders.filter { (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.DISPATCHED) && it.codStatus != com.saleone.data.CodStatus.RECEIVED }
            .sumOf { OrderMath.codDue(it) }
        return WeekReport(from, now, stats(orders, leads, from, now), stats(orders, leads, prevFrom, from - 1), codPending, top,
            productCreated.count { it in from..now })
    }

    private fun phoneKey(p: String): String = p.filter { it.isDigit() }.let { if (it.startsWith("92")) "0" + it.drop(2) else it }

    fun customers(orders: List<OrderEntity>): List<Customer> =
        orders.filter { it.phone.isNotBlank() || it.customerName.isNotBlank() }
            .groupBy { o -> phoneKey(o.phone).ifBlank { "name:" + o.customerName.trim().lowercase() } }
            .map { (k, list) ->
                val latest = list.maxBy { it.createdAt }
                Customer(k, list.map { it.customerName }.firstOrNull { it.isNotBlank() } ?: latest.phone, latest.phone, list.map { it.city }.firstOrNull { it.isNotBlank() }.orEmpty(), list.sortedByDescending { it.createdAt })
            }
            .sortedWith(compareByDescending<Customer> { it.spent }.thenByDescending { it.last })

    /** Percentage change text, e.g. "+25%" / "-10%" / "new". */
    fun change(now: Long, before: Long): String = when {
        before == 0L && now == 0L -> "0%"
        before == 0L -> "new"
        else -> { val p = ((now - before) * 100 / kotlin.math.abs(before)).toInt(); (if (p > 0) "+" else "") + "$p%" }
    }
}
