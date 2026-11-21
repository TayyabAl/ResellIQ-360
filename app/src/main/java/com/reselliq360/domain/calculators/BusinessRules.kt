package com.reselliq360.domain.calculators

import kotlin.math.ln
import kotlin.math.min

enum class OrderStatus(val label: String) {
    NEW_INQUIRY("New Inquiry"),
    CONFIRMED("Confirmed"),
    PROCESSING("Processing"),
    DISPATCHED("Dispatched"),
    IN_TRANSIT("In Transit"),
    DELIVERED("Delivered"),
    RETURNED("Returned"),
    CANCELLED("Cancelled");

    val isOpen: Boolean get() = this !in setOf(DELIVERED, RETURNED, CANCELLED)

    companion object {
        fun from(name: String?): OrderStatus = entries.firstOrNull { it.name == name } ?: NEW_INQUIRY
    }
}

object OrderStatusMachine {
    private val allowed: Map<OrderStatus, Set<OrderStatus>> = mapOf(
        OrderStatus.NEW_INQUIRY to setOf(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
        OrderStatus.CONFIRMED to setOf(OrderStatus.PROCESSING, OrderStatus.DISPATCHED, OrderStatus.CANCELLED),
        OrderStatus.PROCESSING to setOf(OrderStatus.DISPATCHED, OrderStatus.CANCELLED),
        OrderStatus.DISPATCHED to setOf(OrderStatus.IN_TRANSIT, OrderStatus.DELIVERED, OrderStatus.RETURNED),
        OrderStatus.IN_TRANSIT to setOf(OrderStatus.DELIVERED, OrderStatus.RETURNED),
        OrderStatus.DELIVERED to setOf(OrderStatus.RETURNED),
        OrderStatus.RETURNED to emptySet(),
        OrderStatus.CANCELLED to emptySet()
    )

    fun next(from: OrderStatus): List<OrderStatus> = allowed[from].orEmpty().sortedBy { it.ordinal }

    fun canMove(from: OrderStatus, to: OrderStatus): Boolean = from == to || to in allowed[from].orEmpty()

    /** A COD settlement record should exist once a COD order is delivered or returned. */
    fun needsSettlement(status: OrderStatus, codAmountPaisa: Long): Boolean =
        (status == OrderStatus.DELIVERED && codAmountPaisa > 0) || status == OrderStatus.RETURNED
}

enum class SettlementStatus(val label: String) { PENDING("Pending"), SETTLED("Settled"), DISPUTED("Disputed") ;
    companion object { fun from(n: String?) = entries.firstOrNull { it.name == n } ?: PENDING }
}

data class CodSettlementResult(
    val expectedDeductionsPaisa: Long,
    val expectedSettlementPaisa: Long,
    /** null until an actual remittance is recorded */
    val actualDifferencePaisa: Long?,
    val pendingPaisa: Long,
    val status: SettlementStatus
)

object CodReconciler {
    /**
     * Expected Settlement = COD Amount − Expected Deductions
     * Actual Settlement Difference = Actual Remittance − Expected Settlement
     * Delivered COD is never treated as cash until an actual remittance is recorded.
     */
    fun reconcile(
        codAmountPaisa: Long,
        courierDeductionPaisa: Long,
        returnDeductionPaisa: Long,
        otherDeductionPaisa: Long,
        actualRemittedPaisa: Long?,
        disputed: Boolean = false
    ): CodSettlementResult {
        val deductions = courierDeductionPaisa + returnDeductionPaisa + otherDeductionPaisa
        val expected = codAmountPaisa - deductions
        val diff = actualRemittedPaisa?.let { it - expected }
        val status = when {
            actualRemittedPaisa == null -> SettlementStatus.PENDING
            disputed -> SettlementStatus.DISPUTED
            else -> SettlementStatus.SETTLED
        }
        val pending = if (actualRemittedPaisa == null) expected else 0L
        return CodSettlementResult(deductions, expected, diff, pending, status)
    }
}

enum class TrendPlatform(val label: String) {
    FB_AD_LIBRARY("Facebook Ad Library"),
    INSTAGRAM_AD("Instagram ad"),
    FACEBOOK_AD("Facebook feed ad"),
    FB_MARKETPLACE("FB Marketplace"),
    TIKTOK("TikTok"),
    DARAZ("Daraz"),
    OTHER("Other");
    companion object { fun from(n: String?) = entries.firstOrNull { it.name == n } ?: OTHER }
}

/**
 * Trend score 0..100 from signals the USER recorded (no hidden data source):
 *  - sightings: how often you saw ads for it (log-scaled, max 30)
 *  - active ads count seen in Ad Library (log-scaled, max 25)
 *  - longest days running — ads that run long are usually profitable (max 25, 30+ days = full)
 *  - distinct advertisers (max 10, 5+ = full)
 *  - recency: last seen within 3 days = 10, decays to 0 at 30 days
 */
object TrendScorer {
    data class Signal(
        val sightings: Int,
        val activeAds: Int,
        val daysRunning: Int,
        val advertisers: Int,
        val lastSeenAt: Long,
        val now: Long
    )

    fun score(s: Signal): Int {
        val sight = min(30.0, 30.0 * ln(1.0 + s.sightings.coerceAtLeast(0)) / ln(11.0))
        val ads = min(25.0, 25.0 * ln(1.0 + s.activeAds.coerceAtLeast(0)) / ln(51.0))
        val days = min(25.0, 25.0 * s.daysRunning.coerceAtLeast(0) / 30.0)
        val adv = min(10.0, 2.0 * s.advertisers.coerceAtLeast(0))
        val ageDays = ((s.now - s.lastSeenAt).coerceAtLeast(0)) / (24.0 * 60 * 60 * 1000)
        val recency = when {
            ageDays <= 3 -> 10.0
            ageDays >= 30 -> 0.0
            else -> 10.0 * (30 - ageDays) / 27.0
        }
        return (sight + ads + days + adv + recency).toInt().coerceIn(0, 100)
    }

    fun label(score: Int): String = when {
        score >= 70 -> "Hot"
        score >= 45 -> "Rising"
        score >= 20 -> "Watch"
        else -> "Weak signal"
    }
}

/** Duplicate image detection by 64-bit difference hash. */
object ImageHash {
    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
    fun isDuplicate(a: Long?, b: Long?, threshold: Int = 6): Boolean =
        a != null && b != null && a != 0L && b != 0L && hamming(a, b) <= threshold

    /** dHash from a 9x8 grayscale grid (row-major, 72 values). */
    fun dHash(gray9x8: IntArray): Long {
        require(gray9x8.size == 72)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) for (x in 0 until 8) {
            val left = gray9x8[y * 9 + x]; val right = gray9x8[y * 9 + x + 1]
            if (left > right) hash = hash or (1L shl bit)
            bit++
        }
        return hash
    }
}
