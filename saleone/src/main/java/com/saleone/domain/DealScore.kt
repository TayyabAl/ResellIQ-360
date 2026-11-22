package com.saleone.domain

import kotlin.math.ln

/**
 * Deal score 0–100 using configurable weights (defaults from the Sale One specification):
 * discount 30, profit margin 25, demand 20, supplier reliability 15, low competition 10.
 *
 * Demand is only counted when the website actually shows it (e.g. "1.2K sold").
 * When no demand data exists the demand part is 0 and [DealScoreResult.demandKnown] is false —
 * demand is never invented.
 */
data class DealWeights(
    val discount: Int = 30,
    val margin: Int = 25,
    val demand: Int = 20,
    val supplier: Int = 15,
    val competition: Int = 10
) {
    val total: Int get() = (discount + margin + demand + supplier + competition).coerceAtLeast(1)
}

data class DealScoreResult(val score: Int, val demandKnown: Boolean, val parts: List<Pair<String, Int>>)

object DealScore {
    /**
     * @param marginBp expected margin at the suggested selling price (basis points)
     * @param supplierRating 0–5 stars from the supplier database (0 = not rated → neutral 2.5)
     * @param sameItemOnOtherSites number of other sites selling the same item (more = more competition)
     */
    fun score(
        price: Long?, oldPrice: Long?, marginBp: Long, soldInfo: String?, supplierRating: Int,
        sameItemOnOtherSites: Int, w: DealWeights = DealWeights()
    ): DealScoreResult {
        val disc = TrendScore.discountPct(price, oldPrice).coerceAtMost(60) / 60.0
        val margin = (marginBp.coerceIn(0, 3000) / 3000.0)
        val sold = TrendScore.parseSold(soldInfo)
        val demandKnown = sold > 0
        val demand = if (!demandKnown) 0.0 else (ln(sold + 1.0) / ln(10_001.0)).coerceAtMost(1.0)
        val supplier = (if (supplierRating <= 0) 2.5 else supplierRating.toDouble().coerceAtMost(5.0)) / 5.0
        val competition = 1.0 - (sameItemOnOtherSites.coerceIn(0, 4) / 4.0)
        val parts = listOf(
            "Discount" to (disc * w.discount).toInt(),
            "Margin" to (margin * w.margin).toInt(),
            "Demand" to (demand * w.demand).toInt(),
            "Supplier" to (supplier * w.supplier).toInt(),
            "Competition" to (competition * w.competition).toInt()
        )
        val raw = parts.sumOf { it.second } * 100.0 / w.total
        return DealScoreResult(raw.toInt().coerceIn(0, 100), demandKnown, parts)
    }
}
