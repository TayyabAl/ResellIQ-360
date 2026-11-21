package com.saleone.domain

import com.saleone.core.Money

data class PricingInput(
    val cost: Long,
    val delivery: Long,
    val packaging: Long,
    val other: Long = 0,
    val codFeeBp: Long,
    val returnRiskBp: Long,
    val targetMarginBp: Long,
    val minProfit: Long,
    val roundStep: Long = 10_000,
    val end99: Boolean = true,
    val marketPrice: Long? = null
)

data class PriceOption(
    val key: String,
    val label: String,
    val price: Long,
    val profit: Long,
    val marginBp: Long,
    val note: String
)

data class PricingResult(
    val fixedCost: Long,
    val returnProvision: Long,
    val breakEven: Long,
    val minimumPrice: Long,
    val options: List<PriceOption>,
    val recommended: PriceOption,
    val warning: String?
)

/**
 * COD pricing engine.
 * Profit(P) = P − codFee%·P − (cost + delivery + packaging + other + returnProvision)
 * returnProvision = returnRisk% × (2 × delivery): if a parcel comes back you pay delivery both ways.
 */
object PricingEngine {

    fun returnProvision(i: PricingInput): Long = Money.percentOf(i.delivery * 2, i.returnRiskBp)

    fun fixedCost(i: PricingInput): Long = i.cost + i.delivery + i.packaging + i.other + returnProvision(i)

    fun profitAt(price: Long, i: PricingInput): Long = price - Money.percentOf(price, i.codFeeBp) - fixedCost(i)

    fun marginBp(price: Long, profit: Long): Long = if (price <= 0) 0 else profit * 10_000 / price

    /** Smallest price that gives [profit] after fees. */
    fun priceForProfit(profit: Long, i: PricingInput): Long {
        val denom = 10_000 - i.codFeeBp
        if (denom <= 0) return Long.MAX_VALUE / 4
        val num = (fixedCost(i) + profit) * 10_000
        return ceilDiv(num, denom)
    }

    /** Smallest price that leaves [marginBp] of the price as profit. */
    fun priceForMargin(marginBp: Long, i: PricingInput): Long {
        val denom = 10_000 - i.codFeeBp - marginBp
        if (denom <= 0) return Long.MAX_VALUE / 4
        return ceilDiv(fixedCost(i) * 10_000, denom)
    }

    /** Rounds up to [step]; with end99, 25,000 becomes 24,999 when that still meets [floor]. */
    fun prettyPrice(raw: Long, step: Long, end99: Boolean, floor: Long): Long {
        var p = if (step > 0) Money.roundUp(raw, step) else raw
        if (end99 && p >= 100_000) {
            val candidate = p - 100 // minus Rs 1
            if (candidate >= floor) p = candidate
        }
        return p
    }

    private fun roundDown(v: Long, step: Long): Long = if (step <= 0) v else (v / step) * step

    fun calculate(i: PricingInput): PricingResult {
        val breakEven = priceForProfit(0, i)
        val minPrice = priceForProfit(i.minProfit, i)
        fun opt(key: String, label: String, raw: Long, note: String): PriceOption {
            val floor = maxOf(minPrice, 0L)
            val p = prettyPrice(maxOf(raw, floor), i.roundStep, i.end99, floor)
            val pr = profitAt(p, i)
            return PriceOption(key, label, p, pr, marginBp(p, pr), note)
        }

        val recommendedRaw = priceForMargin(i.targetMarginBp, i)
        val recommended = opt("REC", "Recommended", recommendedRaw, "Target margin ${Money.formatBp(i.targetMarginBp)} + minimum profit")

        var warning: String? = null
        val competitive = if (i.marketPrice != null && i.marketPrice > 0) {
            // Undercut the market by one rounding step, but never below the minimum profit price.
            val undercut = roundDown(i.marketPrice - 1, maxOf(i.roundStep, 100L))
            if (undercut < minPrice) warning = "Market price (${Money.format(i.marketPrice)}) aap ki minimum price ${Money.format(minPrice)} se kam hai — is product par munasib profit mushkil hai."
            opt("COMP", "Competitive", undercut, "Market se thora kam — jaldi bikne ke liye")
        } else {
            opt("COMP", "Competitive", priceForMargin(i.targetMarginBp / 2, i), "Kam margin, zyada sale")
        }
        val premium = opt("PREM", "Premium", priceForMargin(i.targetMarginBp * 3 / 2, i), "Zyada margin — agar demand achi ho")

        val options = listOf(competitive, recommended, premium).sortedBy { it.price }
        return PricingResult(
            fixedCost = fixedCost(i),
            returnProvision = returnProvision(i),
            breakEven = breakEven,
            minimumPrice = minPrice,
            options = options,
            recommended = recommended,
            warning = warning
        )
    }

    private fun ceilDiv(a: Long, b: Long): Long = if (a <= 0) 0 else (a + b - 1) / b
}

/** Order profit maths, shared by order screen, dashboard and tests. */
object OrderMath {
    fun expectedProfit(
        qty: Int, salePrice: Long, costPrice: Long, delivery: Long, codFee: Long, packaging: Long, other: Long
    ): Long = qty * (salePrice - costPrice) - delivery - codFee - packaging - other

    fun actualProfit(o: com.saleone.data.OrderEntity): Long = when (o.status) {
        com.saleone.data.OrderStatus.CANCELLED -> 0
        com.saleone.data.OrderStatus.RETURNED -> -o.returnLoss
        else -> expectedProfit(o.qty, o.salePrice, o.costPrice, o.deliveryCost, o.codFee, o.packaging, o.otherCost)
    }

    fun codDue(o: com.saleone.data.OrderEntity): Long = o.qty * o.salePrice
}
