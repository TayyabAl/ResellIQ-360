package com.reselliq360.core.common

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * All money is stored as Long paisa (1 PKR = 100 paisa) to avoid floating point errors.
 * Percentages are stored as basis points (1% = 100 bp).
 */
object Money {
    const val PAISA_PER_RUPEE = 100L

    fun rupees(r: Long): Long = r * PAISA_PER_RUPEE

    /** Parses user text like "Rs. 12,999.50", "12999", "PKR 1,200" into paisa. Returns null if no number. */
    fun parseToPaisa(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        // Start at the first digit so prefixes like "Rs." / "PKR." don't leak a dot into the number.
        val firstDigit = text.indexOfFirst { it.isDigit() }
        if (firstDigit < 0) return null
        val negative = firstDigit > 0 && text[firstDigit - 1] == '-'
        val body = text.substring(firstDigit).takeWhile { it.isDigit() || it == '.' || it == ',' || it == ' ' }
        val cleaned = (if (negative) "-" else "") + body.replace(" ", "").trimEnd('.', ',')
        if (cleaned.isEmpty() || cleaned == "-") return null
        // Decide decimal separator: if both present, last one is decimal. A comma followed by exactly
        // 3 digits is a thousands separator.
        var normalized = cleaned
        val lastDot = normalized.lastIndexOf('.')
        val lastComma = normalized.lastIndexOf(',')
        normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) normalized.replace(",", "")
                else normalized.replace(".", "").replace(',', '.')
            }
            lastComma >= 0 -> {
                val after = normalized.length - lastComma - 1
                if (after == 3 || normalized.count { it == ',' } > 1) normalized.replace(",", "")
                else normalized.replace(',', '.')
            }
            else -> {
                // Multiple dots => thousands separators
                if (normalized.count { it == '.' } > 1) normalized.replace(".", "") else normalized
            }
        }
        return try {
            BigDecimal(normalized).multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
        } catch (e: NumberFormatException) {
            null
        }
    }

    /** "Rs 12,999" or "Rs 12,999.50" */
    fun format(paisa: Long?, withSymbol: Boolean = true): String {
        if (paisa == null) return "—"
        val negative = paisa < 0
        val abs = kotlin.math.abs(paisa)
        val rupees = abs / 100
        val rem = abs % 100
        val grouped = rupees.toString().reversed().chunked(3).joinToString(",").reversed()
        val body = if (rem == 0L) grouped else grouped + "." + rem.toString().padStart(2, '0')
        val sign = if (negative) "-" else ""
        return if (withSymbol) "${sign}Rs $body" else sign + body
    }

    /** Plain number for edit fields: 12999.5 -> "12999.50", 12999 -> "12999" */
    fun toEditText(paisa: Long?): String {
        if (paisa == null) return ""
        val rem = kotlin.math.abs(paisa % 100)
        val rupees = paisa / 100
        return if (rem == 0L) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }

    /** amount * bp / 10000 rounded half-up. */
    fun percentOf(amountPaisa: Long, basisPoints: Long): Long {
        return BigDecimal(amountPaisa).multiply(BigDecimal(basisPoints))
            .divide(BigDecimal(10_000), 0, RoundingMode.HALF_UP).toLong()
    }

    fun parsePercentToBp(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        return try {
            BigDecimal(text.trim().removeSuffix("%").trim()).multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP).toLong()
        } catch (e: NumberFormatException) { null }
    }

    fun formatBp(bp: Long?): String {
        if (bp == null) return "—"
        val v = BigDecimal(bp).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return v.toPlainString() + "%"
    }

    fun bpToEditText(bp: Long?): String {
        if (bp == null) return ""
        return BigDecimal(bp).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    /** Rounds up to the next multiple of [stepPaisa] (e.g. Rs 10). */
    fun roundUp(paisa: Long, stepPaisa: Long = 1000): Long {
        if (stepPaisa <= 0) return paisa
        if (paisa <= 0) return paisa
        val r = paisa % stepPaisa
        return if (r == 0L) paisa else paisa + (stepPaisa - r)
    }
}
