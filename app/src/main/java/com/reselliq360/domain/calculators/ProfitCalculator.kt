package com.reselliq360.domain.calculators

import com.reselliq360.core.common.Money
import java.math.BigDecimal
import java.math.RoundingMode

/** Who pays the courier delivery charge. Prevents double counting of delivery. */
enum class DeliveryMode(val label: String) {
    INCLUDED_IN_PRICE("Delivery included in price (free delivery)"),
    CUSTOMER_PAYS_SEPARATELY("Customer pays delivery separately")
}

/**
 * All amounts in paisa, all percentages in basis points.
 *
 * - courierCostPaisa: what the courier charges YOU for forward delivery (always a cost).
 * - customerDeliveryChargePaisa: what the CUSTOMER pays you for delivery. Only counted as revenue
 *   when [deliveryMode] = CUSTOMER_PAYS_SEPARATELY. In INCLUDED mode it is ignored, so delivery is
 *   never counted twice.
 * - codFee = codFeeBp% of collected COD amount + codFeeFixedPaisa
 * - paymentFee = paymentFeeBp% of net revenue + paymentFeeFixedPaisa
 * - returnProvision = returnRateBp% x (courier + return charge + packaging) — the expected cost of
 *   failed deliveries spread over every order, plus any fixed provision.
 */
data class ProfitInput(
    val supplierPricePaisa: Long = 0,
    val inboundShippingPaisa: Long = 0,
    val courierCostPaisa: Long = 0,
    val codFeeBp: Long = 0,
    val codFeeFixedPaisa: Long = 0,
    val packagingPaisa: Long = 0,
    val advertisingPaisa: Long = 0,
    val paymentFeeBp: Long = 0,
    val paymentFeeFixedPaisa: Long = 0,
    val returnRateBp: Long = 0,
    val returnChargePaisa: Long = 0,
    val returnProvisionFixedPaisa: Long = 0,
    val otherExpensesPaisa: Long = 0,
    val sellingPricePaisa: Long = 0,
    val discountPaisa: Long = 0,
    val deliveryMode: DeliveryMode = DeliveryMode.INCLUDED_IN_PRICE,
    val customerDeliveryChargePaisa: Long = 0,
    val isCod: Boolean = true
)

data class CostLine(val label: String, val amountPaisa: Long)

data class ProfitResult(
    val grossSalesPaisa: Long,
    val customerDeliveryRevenuePaisa: Long,
    val netRevenuePaisa: Long,
    val codCollectedPaisa: Long,
    val codFeePaisa: Long,
    val paymentFeePaisa: Long,
    val returnProvisionPaisa: Long,
    val totalCostPaisa: Long,
    val netProfitPaisa: Long,
    /** basis points, null when revenue is zero */
    val netMarginBp: Long?,
    /** basis points, null when cost is zero */
    val markupBp: Long?,
    /** Selling price (before discount, excluding separately-charged delivery) at which profit = 0. */
    val breakEvenPricePaisa: Long?,
    val lines: List<CostLine>,
    val warnings: List<String>
)

object ProfitCalculator {

    fun calculate(i: ProfitInput): ProfitResult {
        val warnings = mutableListOf<String>()
        val grossSales = (i.sellingPricePaisa - i.discountPaisa).coerceAtLeast(0)
        if (i.discountPaisa > i.sellingPricePaisa) warnings += "Discount is larger than the selling price."
        val deliveryRevenue = if (i.deliveryMode == DeliveryMode.CUSTOMER_PAYS_SEPARATELY) i.customerDeliveryChargePaisa else 0L
        val netRevenue = grossSales + deliveryRevenue
        val codCollected = if (i.isCod) netRevenue else 0L

        val codFee = if (i.isCod) Money.percentOf(codCollected, i.codFeeBp) + i.codFeeFixedPaisa else 0L
        val paymentFee = Money.percentOf(netRevenue, i.paymentFeeBp) + i.paymentFeeFixedPaisa
        val returnBase = i.courierCostPaisa + i.returnChargePaisa + i.packagingPaisa
        val returnProvision = Money.percentOf(returnBase, i.returnRateBp) + i.returnProvisionFixedPaisa

        val lines = listOf(
            CostLine("Supplier price", i.supplierPricePaisa),
            CostLine("Inbound shipping", i.inboundShippingPaisa),
            CostLine("Courier delivery", i.courierCostPaisa),
            CostLine("COD fee", codFee),
            CostLine("Packaging", i.packagingPaisa),
            CostLine("Advertising", i.advertisingPaisa),
            CostLine("Payment fees", paymentFee),
            CostLine("Return / RTO provision", returnProvision),
            CostLine("Other expenses", i.otherExpensesPaisa)
        )
        val totalCost = lines.sumOf { it.amountPaisa }
        val netProfit = netRevenue - totalCost

        val margin = if (netRevenue > 0) ratioBp(netProfit, netRevenue) else null
        val markup = if (totalCost > 0) ratioBp(netProfit, totalCost) else null

        val breakEven = priceForProfit(i, 0)

        if (i.sellingPricePaisa <= 0) warnings += "Enter a selling price to see profit."
        if (netProfit < 0 && i.sellingPricePaisa > 0) warnings += "This price makes a loss."
        if (i.deliveryMode == DeliveryMode.CUSTOMER_PAYS_SEPARATELY && i.customerDeliveryChargePaisa == 0L)
            warnings += "Customer pays delivery, but the delivery charge is 0."

        return ProfitResult(
            grossSalesPaisa = grossSales,
            customerDeliveryRevenuePaisa = deliveryRevenue,
            netRevenuePaisa = netRevenue,
            codCollectedPaisa = codCollected,
            codFeePaisa = codFee,
            paymentFeePaisa = paymentFee,
            returnProvisionPaisa = returnProvision,
            totalCostPaisa = totalCost,
            netProfitPaisa = netProfit,
            netMarginBp = margin,
            markupBp = markup,
            breakEvenPricePaisa = breakEven,
            lines = lines,
            warnings = warnings
        )
    }

    private fun ratioBp(num: Long, den: Long): Long =
        BigDecimal(num).multiply(BigDecimal(10_000)).divide(BigDecimal(den), 0, RoundingMode.HALF_UP).toLong()

    /** Costs that do not depend on the selling price. */
    fun fixedCosts(i: ProfitInput): Long {
        val returnBase = i.courierCostPaisa + i.returnChargePaisa + i.packagingPaisa
        return i.supplierPricePaisa + i.inboundShippingPaisa + i.courierCostPaisa +
            (if (i.isCod) i.codFeeFixedPaisa else 0L) + i.packagingPaisa + i.advertisingPaisa +
            i.paymentFeeFixedPaisa + Money.percentOf(returnBase, i.returnRateBp) +
            i.returnProvisionFixedPaisa + i.otherExpensesPaisa
    }

    /** Percent of net revenue that goes to fees (bp). */
    fun variableRateBp(i: ProfitInput): Long = (if (i.isCod) i.codFeeBp else 0L) + i.paymentFeeBp

    /**
     * Listed selling price (before discount) needed to earn [targetProfitPaisa].
     * netRevenue * (1 - rate) - fixed = target  =>  netRevenue = (fixed + target) / (1 - rate)
     */
    fun priceForProfit(i: ProfitInput, targetProfitPaisa: Long): Long? {
        val rate = variableRateBp(i)
        if (rate >= 10_000) return null
        val needed = BigDecimal(fixedCosts(i) + targetProfitPaisa).multiply(BigDecimal(10_000))
            .divide(BigDecimal(10_000 - rate), 0, RoundingMode.CEILING).toLong()
        val deliveryRevenue = if (i.deliveryMode == DeliveryMode.CUSTOMER_PAYS_SEPARATELY) i.customerDeliveryChargePaisa else 0L
        return (needed - deliveryRevenue + i.discountPaisa).coerceAtLeast(0)
    }

    /**
     * Listed price giving a net margin of [marginBp] on net revenue.
     * netRevenue * (1 - rate - margin) = fixed
     */
    fun priceForMargin(i: ProfitInput, marginBp: Long): Long? {
        val rate = variableRateBp(i)
        val denom = 10_000 - rate - marginBp
        if (denom <= 0) return null
        val needed = BigDecimal(fixedCosts(i)).multiply(BigDecimal(10_000))
            .divide(BigDecimal(denom), 0, RoundingMode.CEILING).toLong()
        val deliveryRevenue = if (i.deliveryMode == DeliveryMode.CUSTOMER_PAYS_SEPARATELY) i.customerDeliveryChargePaisa else 0L
        return (needed - deliveryRevenue + i.discountPaisa).coerceAtLeast(0)
    }
}

data class PriceSuggestion(val label: String, val pricePaisa: Long, val profitPaisa: Long, val marginBp: Long?, val basis: String)

/**
 * Generates Competitive / Recommended / Premium prices. These are suggestions from the user's own
 * costs (and optional manually entered competitor prices), never claims about verified market prices.
 */
object PriceRecommender {
    fun suggest(
        input: ProfitInput,
        competitorPricesPaisa: List<Long> = emptyList(),
        minMarginBp: Long = 1000,
        targetMarginBp: Long = 2000,
        premiumMarginBp: Long = 3000,
        roundStepPaisa: Long = 1000
    ): List<PriceSuggestion> {
        val comps = competitorPricesPaisa.filter { it > 0 }.sorted()
        val floor = ProfitCalculator.priceForMargin(input, minMarginBp) ?: return emptyList()
        val target = ProfitCalculator.priceForMargin(input, targetMarginBp) ?: floor
        val premium = ProfitCalculator.priceForMargin(input, premiumMarginBp) ?: target

        val competitive: Long
        val competitiveBasis: String
        val recommended: Long
        val recommendedBasis: String
        val premiumPrice: Long
        val premiumBasis: String

        if (comps.isNotEmpty()) {
            val lowest = comps.first()
            val median = comps[comps.size / 2]
            val highest = comps.last()
            val undercut = lowest - lowest / 50 // 2% under lowest competitor
            competitive = maxOf(floor, undercut)
            competitiveBasis = if (competitive == floor) "Your minimum margin (${minMarginBp / 100}%) — competitors are cheaper than your floor" else "2% below lowest competitor price you entered"
            recommended = maxOf(floor, minOf(target, median))
            recommendedBasis = if (recommended == target) "Target margin ${targetMarginBp / 100}%" else "Median of competitor prices you entered"
            premiumPrice = maxOf(recommended, minOf(premium, highest).coerceAtLeast(target))
            premiumBasis = "Up to highest competitor price / ${premiumMarginBp / 100}% margin"
        } else {
            competitive = floor; competitiveBasis = "Minimum margin ${minMarginBp / 100}%"
            recommended = target; recommendedBasis = "Target margin ${targetMarginBp / 100}%"
            premiumPrice = premium; premiumBasis = "Premium margin ${premiumMarginBp / 100}%"
        }

        return listOf(
            Triple("Competitive", competitive, competitiveBasis),
            Triple("Recommended", recommended, recommendedBasis),
            Triple("Premium", premiumPrice, premiumBasis)
        ).map { (label, raw, basis) ->
            val price = Money.roundUp(raw, roundStepPaisa)
            val r = ProfitCalculator.calculate(input.copy(sellingPricePaisa = price))
            PriceSuggestion(label, price, r.netProfitPaisa, r.netMarginBp, basis)
        }
    }
}

/** Landed cost used by Price Intelligence (supplier comparison). */
object LandedCost {
    fun total(pricePaisa: Long, deliveryPaisa: Long, inboundExtraPaisa: Long = 0): Long = pricePaisa + deliveryPaisa + inboundExtraPaisa

    const val STALE_AFTER_DAYS = 14L

    fun isStale(lastVerifiedAt: Long?, now: Long): Boolean {
        if (lastVerifiedAt == null || lastVerifiedAt <= 0) return true
        return now - lastVerifiedAt > STALE_AFTER_DAYS * 24 * 60 * 60 * 1000
    }

    /** Index of lowest landed cost among available, non-stale sources of the SAME variant. */
    data class Offer(val variant: String, val landedPaisa: Long, val available: Boolean, val lastVerifiedAt: Long?)

    fun lowestVerified(offers: List<Offer>, variant: String, now: Long): Int? {
        var best: Int? = null
        offers.forEachIndexed { idx, o ->
            if (!o.available) return@forEachIndexed
            if (isStale(o.lastVerifiedAt, now)) return@forEachIndexed
            if (!o.variant.trim().equals(variant.trim(), ignoreCase = true)) return@forEachIndexed
            if (best == null || o.landedPaisa < offers[best!!].landedPaisa) best = idx
        }
        return best
    }
}
