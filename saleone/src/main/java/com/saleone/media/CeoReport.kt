package com.saleone.media

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.saleone.R
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.domain.GoalPlan
import com.saleone.domain.Reports
import com.saleone.domain.WeekReport
import java.io.File
import java.io.FileOutputStream

/** Weekly one-page CEO report as a PDF (A4). */
class CeoReport(private val context: Context) {
    private val bold: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT
    private val blue = Color.parseColor("#1146E0")
    private val ink = Color.parseColor("#050505")
    private val muted = Color.parseColor("#65676B")
    private val green = Color.parseColor("#16A34A")
    private val red = Color.parseColor("#E11D48")

    private fun p(size: Float, color: Int = ink, face: Typeface = medium, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = face; textAlign = align }

    fun build(r: WeekReport, plan: GoalPlan, usdGoal: Int, usdRate: Long, business: String, attention: List<String>, nextSteps: List<String>, outDir: File): File {
        val doc = PdfDocument()
        val W = 595; val H = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
        val c = page.canvas
        val m = 32f

        // Header band
        val band = Paint().apply { shader = LinearGradient(0f, 0f, W.toFloat(), 0f, Color.parseColor("#0A2C9E"), Color.parseColor("#3D7BFF"), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, W.toFloat(), 104f, band)
        c.drawText("Weekly CEO Report", m, 46f, p(24f, Color.WHITE, bold))
        c.drawText("$business  •  ${Dates.format(r.from)} – ${Dates.format(r.to)}", m, 72f, p(11f, Color.WHITE))
        c.drawText("sale one", W - m, 46f, p(18f, Color.WHITE, bold, Paint.Align.RIGHT))

        // KPI grid 4 x 2
        val n = r.now; val b = r.before
        val kpis = listOf(
            Triple("Net profit", Money.format(n.profit), Reports.change(n.profit, b.profit)),
            Triple("Revenue (delivered)", Money.format(n.revenue), Reports.change(n.revenue, b.revenue)),
            Triple("New orders", "${n.orders}", Reports.change(n.orders.toLong(), b.orders.toLong())),
            Triple("Delivered", "${n.delivered}", Reports.change(n.delivered.toLong(), b.delivered.toLong())),
            Triple("Return rate", "${n.returnRatePct}%", "was ${b.returnRatePct}%"),
            Triple("Buyer messages", "${n.leads}", Reports.change(n.leads.toLong(), b.leads.toLong())),
            Triple("Message → order", "${n.conversionPct}%", "was ${b.conversionPct}%"),
            Triple("COD pending", Money.format(r.codPending), "to collect")
        )
        val gw = (W - m * 2 - 3 * 10f) / 4f; val gh = 62f
        kpis.forEachIndexed { i, (label, value, chg) ->
            val col = i % 4; val row = i / 4
            val x = m + col * (gw + 10f); val y = 124f + row * (gh + 10f)
            val box = RectF(x, y, x + gw, y + gh)
            c.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F0F2F5") })
            c.drawText(label, x + 10f, y + 17f, p(8.5f, muted))
            c.drawText(value, x + 10f, y + 38f, p(13f, ink, bold))
            val good = !(chg.startsWith("-")) && !label.startsWith("Return")
            c.drawText(chg, x + 10f, y + 53f, p(8.5f, if (chg.startsWith("+") || chg == "new") (if (good) green else red) else if (chg.startsWith("-")) red else muted))
        }

        // Goal
        var y = 124f + 2 * (gh + 10f) + 14f
        c.drawText("Monthly goal", m, y, p(13f, ink, bold)); y += 18f
        val usdEarned = if (usdRate > 0) plan.earned / usdRate else 0
        c.drawText("$$usdEarned of $$usdGoal  (${Money.format(plan.earned)} of ${Money.format(plan.goal)})  •  ${(plan.progress * 100).toInt()}%", m, y, p(10f)); y += 10f
        val bar = RectF(m, y, W - m, y + 10f)
        c.drawRoundRect(bar, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E4E6EB") })
        c.drawRoundRect(RectF(m, y, m + (W - 2 * m) * plan.progress, y + 10f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue })
        y += 26f
        c.drawText("Still needed: ${plan.ordersNeeded} orders (${"%.1f".format(plan.ordersPerDay)} per work day) • ${plan.daysLeft} days left • projection ${Money.format(plan.projected)}", m, y, p(9.5f, muted))
        y += 28f

        // Top products
        c.drawText("Top products this week", m, y, p(13f, ink, bold)); y += 8f
        if (r.top.isEmpty()) { y += 14f; c.drawText("No delivered orders this week.", m, y, p(10f, muted)); y += 10f }
        r.top.forEachIndexed { i, t ->
            y += 18f
            c.drawText("${i + 1}. ${t.title.take(62)}", m, y, p(10f))
            c.drawText("${t.orders} orders", W - m - 110f, y, p(10f, muted, medium, Paint.Align.RIGHT))
            c.drawText(Money.format(t.profit), W - m, y, p(10f, if (t.profit >= 0) green else red, bold, Paint.Align.RIGHT))
        }
        y += 28f

        // Attention + next steps in two columns
        val colW = (W - 2 * m - 20f) / 2f
        c.drawText("Needs attention", m, y, p(13f, ink, bold))
        c.drawText("Plan for next week", m + colW + 20f, y, p(13f, ink, bold))
        var ya = y; var yb = y
        (attention.ifEmpty { listOf("Nothing urgent") }).take(8).forEach { ya += 17f; c.drawText("• " + it.take(52), m, ya, p(9.5f)) }
        nextSteps.take(8).forEach { yb += 17f; c.drawText("• " + it.take(52), m + colW + 20f, yb, p(9.5f)) }

        // Footer
        c.drawLine(m, H - 46f, W - m, H - 46f, Paint().apply { color = Color.parseColor("#E4E6EB") })
        c.drawText("Prepared by Tayyab Shoukat | Business Intelligence", m, H - 28f, p(9f, muted))
        c.drawText("New listings this week: ${r.newProducts}", W - m, H - 28f, p(9f, muted, medium, Paint.Align.RIGHT))

        doc.finishPage(page)
        val f = File(outDir, "SaleOne-CEO-report-${Dates.format(r.to, "yyyyMMdd")}.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
