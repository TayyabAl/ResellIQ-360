package com.saleone.domain

import com.saleone.data.LeadEntity
import com.saleone.data.LeadStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.max

/**
 * Turns a monthly income goal into a daily plan, using the business's own history.
 * Where there is no history yet, it uses clearly-labelled starting assumptions (estimate = true).
 */
data class GoalPlan(
    val goal: Long,
    val earned: Long,
    val remaining: Long,
    val daysLeft: Int,
    val workDaysLeft: Int,
    val avgProfitPerOrder: Long,
    val profitIsEstimate: Boolean,
    /** Messages (leads) needed for one order. */
    val leadsPerOrder: Double,
    val conversionIsEstimate: Boolean,
    val ordersNeeded: Int,
    val ordersPerDay: Double,
    val leadsPerDay: Double,
    val listingsPerDay: Int,
    val projected: Long,
    val onTrack: Boolean,
    val ordersThisMonth: Int
) {
    val progress: Float get() = if (goal <= 0) 0f else (earned.toFloat() / goal).coerceIn(0f, 1f)
}

/** Performance of one listing from its leads and orders. */
data class ListingPerf(val productId: Long, val leads: Int, val orders: Int, val delivered: Int, val profit: Long, val verdict: Verdict) {
    val conversionPct: Int get() = if (leads == 0) 0 else (orders * 100 / leads)
}

enum class Verdict(val en: String, val ur: String) {
    WINNER("Winner — list more like this", "Winner — aise aur products lagayein"),
    CONVERTING("Selling", "Bik raha hai"),
    HOT_NO_SALE("Messages but no sale — check price / reply faster", "Messages aa rahe, sale nahi — price check karein / jaldi reply"),
    NO_INTEREST("No messages — change cover photo, price or repost", "Koi message nahi — cover photo, price badlein ya repost"),
    NEW("New listing", "Nayi listing")
}

object GoalCoach {
    /** Starting assumptions when there is no history (shown as estimates in the app). */
    const val DEFAULT_LEADS_PER_ORDER = 5.0
    const val DEFAULT_LISTINGS_PER_ORDER_DAY = 4

    private fun completed(o: OrderEntity) = o.status == OrderStatus.DELIVERED

    fun plan(
        goal: Long, workDays: Int, orders: List<OrderEntity>, leads: List<LeadEntity>,
        fallbackProfit: Long, now: Long = System.currentTimeMillis()
    ): GoalPlan {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val daysLeft = dim - today + 1
        val workDaysLeft = max(1, ceil(daysLeft * workDays.coerceIn(1, dim) / dim.toDouble()).toInt())
        val monthStart = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

        val monthClosed = orders.filter { it.updatedAt >= monthStart && (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED) }
        val earned = monthClosed.sumOf { OrderMath.actualProfit(it) }
        val ordersThisMonth = orders.count { it.createdAt >= monthStart && it.status != OrderStatus.CANCELLED }

        val ninety = now - 90L * 24 * 60 * 60 * 1000
        val history = orders.filter { completed(it) && it.updatedAt >= ninety }
        val avg = if (history.size >= 3) history.sumOf { OrderMath.actualProfit(it) } / history.size else fallbackProfit
        val profitIsEstimate = history.size < 3
        val avgSafe = avg.coerceAtLeast(1)

        val recentLeads = leads.filter { it.createdAt >= ninety }
        val ordered = recentLeads.count { it.status == LeadStatus.ORDERED }
        val lpo = if (recentLeads.size >= 10 && ordered >= 2) recentLeads.size.toDouble() / ordered else DEFAULT_LEADS_PER_ORDER
        val convEstimate = !(recentLeads.size >= 10 && ordered >= 2)

        val remaining = (goal - earned).coerceAtLeast(0)
        val ordersNeeded = ceil(remaining / avgSafe.toDouble()).toInt()
        val perDay = ordersNeeded / workDaysLeft.toDouble()
        val leadsPerDay = perDay * lpo
        val listingsPerDay = if (ordersNeeded == 0) 1 else max(2, ceil(perDay * DEFAULT_LISTINGS_PER_ORDER_DAY).toInt())

        val daysPassed = (today - 1).coerceAtLeast(0) + 0.5
        val projected: Long = if (earned <= 0) 0L else (earned / daysPassed * dim).toLong()
        return GoalPlan(
            goal, earned, remaining, daysLeft, workDaysLeft, avg, profitIsEstimate, lpo, convEstimate,
            ordersNeeded, perDay, leadsPerDay, listingsPerDay, projected, projected >= goal || remaining == 0L, ordersThisMonth
        )
    }

    fun performance(productId: Long, listedAt: Long?, orders: List<OrderEntity>, leads: List<LeadEntity>, now: Long = System.currentTimeMillis()): ListingPerf {
        val o = orders.filter { it.productId == productId && it.status != OrderStatus.CANCELLED }
        val l = leads.count { it.productId == productId }
        val delivered = o.count { it.status == OrderStatus.DELIVERED }
        val profit = o.filter { it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED }.sumOf { OrderMath.actualProfit(it) }
        val ageDays = listedAt?.let { (now - it) / (24L * 60 * 60 * 1000) } ?: 0
        val verdict = when {
            o.size >= 2 -> Verdict.WINNER
            o.isNotEmpty() -> Verdict.CONVERTING
            l >= 3 -> Verdict.HOT_NO_SALE
            ageDays >= 5 -> Verdict.NO_INTEREST
            else -> Verdict.NEW
        }
        return ListingPerf(productId, l, o.size, delivered, profit, verdict)
    }
}
