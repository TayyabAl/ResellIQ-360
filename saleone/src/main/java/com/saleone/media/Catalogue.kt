package com.saleone.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.ProductEntity
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class CatalogueStyle(val label: String) { CLASSIC("Classic white"), PREMIUM("Dark premium"), COMPACT("Compact list") }

/** Customer catalogue as an A4 PDF: shows only your price — never the source store or cost. */
class CatalogueBuilder(private val tools: ImageTools) {

    private val pageW = 595
    private val pageH = 842

    fun build(
        products: List<ProductEntity>, s: AppSettings, style: CatalogueStyle, accent: Int, showSpecs: Boolean,
        progress: (Int, Int) -> Unit = { _, _ -> }
    ): File {
        val doc = PdfDocument()
        val dark = style == CatalogueStyle.PREMIUM
        val bg = if (dark) Color.rgb(17, 19, 24) else Color.WHITE
        val fg = if (dark) Color.WHITE else Color.rgb(20, 22, 26)
        val sub = if (dark) Color.rgb(170, 176, 186) else Color.rgb(95, 101, 110)
        val card = if (dark) Color.rgb(30, 33, 40) else Color.rgb(246, 247, 249)

        val cols = if (style == CatalogueStyle.COMPACT) 1 else 2
        val rows = if (style == CatalogueStyle.COMPACT) 6 else 3
        val perPage = cols * rows
        val header = 92f
        val footer = 40f
        val margin = 24f
        val gap = 12f
        val cellW = (pageW - margin * 2 - gap * (cols - 1)) / cols
        val cellH = (pageH - header - footer - margin - gap * (rows - 1)) / rows

        val pages = if (products.isEmpty()) 1 else (products.size + perPage - 1) / perPage
        for (pi in 0 until pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pi + 1).create())
            val c = page.canvas
            c.drawColor(bg)
            drawHeader(c, s, accent, header)
            val slice = products.drop(pi * perPage).take(perPage)
            slice.forEachIndexed { idx, p ->
                val col = idx % cols; val row = idx / cols
                val x = margin + col * (cellW + gap)
                val y = header + margin / 2 + row * (cellH + gap)
                val rect = RectF(x, y, x + cellW, y + cellH)
                val bmp = p.imageList.firstOrNull()?.let { tools.load(it, 420) }
                if (style == CatalogueStyle.COMPACT) drawRow(c, rect, p, bmp, accent, fg, sub, card, showSpecs)
                else drawCard(c, rect, p, bmp, accent, fg, sub, card, showSpecs)
                bmp?.recycle()
                progress(pi * perPage + idx + 1, products.size)
            }
            drawFooter(c, s, sub, pi + 1, pages)
            doc.finishPage(page)
        }
        val out = File(tools.outDir, "Catalogue_" + Dates.format(System.currentTimeMillis(), "yyyyMMdd_HHmm") + ".pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        return out
    }

    private fun drawHeader(c: Canvas, s: AppSettings, accent: Int, h: Float) {
        val p = Paint().apply { shader = LinearGradient(0f, 0f, pageW.toFloat(), h, accent, darken(accent), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, pageW.toFloat(), h, p)
        val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 24f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(s.businessName.take(40), 24f, 40f, name)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13f }
        c.drawText(s.catalogueTitle.take(60), 24f, 62f, t)
        val r = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f; textAlign = Paint.Align.RIGHT }
        if (s.phone.isNotBlank()) c.drawText("Tel: " + s.phone, pageW - 24f, 40f, r)
        if (s.city.isNotBlank()) c.drawText(s.city, pageW - 24f, 58f, r)
        c.drawText(Dates.format(System.currentTimeMillis()), pageW - 24f, 76f, r)
    }

    private fun drawFooter(c: Canvas, s: AppSettings, sub: Int, page: Int, pages: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sub; textSize = 10f }
        c.drawText(s.catalogueFooter.take(90), 24f, pageH - 18f, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText("$page / $pages", pageW - 24f, pageH - 18f, p)
    }

    private fun drawCard(c: Canvas, r: RectF, p: ProductEntity, bmp: Bitmap?, accent: Int, fg: Int, sub: Int, card: Int, showSpecs: Boolean) {
        c.drawRoundRect(r, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = card })
        val imgBox = RectF(r.left + 8, r.top + 8, r.right - 8, r.top + r.height() * 0.55f)
        c.drawRoundRect(imgBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        bmp?.let { drawFit(c, it, RectF(imgBox).apply { inset(6f, 6f) }) }
        var y = imgBox.bottom + 6
        y = text(c, p.title, r.left + 10, y, r.width() - 20, 11.5f, fg, true, 2)
        c.drawText(p.sku, r.left + 10, y + 10, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sub; textSize = 8.5f })
        y += 14
        if (showSpecs) {
            val specs = p.specList.filterNot { it.first.contains("warranty", true) }.take(2).joinToString("  •  ") { "${it.first}: ${it.second}" }
            if (specs.isNotBlank()) y = text(c, specs, r.left + 10, y, r.width() - 20, 8.5f, sub, false, 2)
        }
        priceTag(c, p, r.left + 10, r.bottom - 12, accent)
    }

    private fun drawRow(c: Canvas, r: RectF, p: ProductEntity, bmp: Bitmap?, accent: Int, fg: Int, sub: Int, card: Int, showSpecs: Boolean) {
        c.drawRoundRect(r, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = card })
        val imgBox = RectF(r.left + 8, r.top + 8, r.left + r.height() - 8, r.bottom - 8)
        c.drawRoundRect(imgBox, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        bmp?.let { drawFit(c, it, RectF(imgBox).apply { inset(5f, 5f) }) }
        val x = imgBox.right + 12
        val w = r.right - x - 12
        var y = r.top + 10
        y = text(c, p.title, x, y, w, 12f, fg, true, 2)
        c.drawText(p.sku, x, y + 10, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sub; textSize = 8.5f })
        y += 14
        if (showSpecs) {
            val specs = p.specList.filterNot { it.first.contains("warranty", true) }.take(3).joinToString("  •  ") { "${it.first}: ${it.second}" }
            if (specs.isNotBlank()) text(c, specs, x, y, w, 9f, sub, false, 2)
        }
        priceTag(c, p, x, r.bottom - 12, accent)
    }

    private fun priceTag(c: Canvas, p: ProductEntity, x: Float, baseline: Float, accent: Int) {
        val price = p.myPrice?.let { Money.format(it) } ?: "Price on request"
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13f; typeface = Typeface.DEFAULT_BOLD }
        val w = tp.measureText(price)
        c.drawRoundRect(RectF(x - 2, baseline - 16, x + w + 14, baseline + 5), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        c.drawText(price, x + 6, baseline, tp)
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, w: Float, size: Float, color: Int, bold: Boolean, maxLines: Int): Float {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = size; if (bold) typeface = Typeface.DEFAULT_BOLD }
        val l = StaticLayout.Builder.obtain(s, 0, s.length, tp, w.toInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
        c.save(); c.translate(x, y); l.draw(c); c.restore()
        return y + l.height + 2
    }

    private fun drawFit(c: Canvas, src: Bitmap, box: RectF) {
        val scale = min(box.width() / src.width, box.height() / src.height)
        val w = src.width * scale; val h = src.height * scale
        val left = box.left + (box.width() - w) / 2f; val top = box.top + (box.height() - h) / 2f
        c.drawBitmap(src, null, RectF(left, top, left + w, top + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun darken(color: Int): Int =
        Color.rgb((Color.red(color) * 0.6f).toInt(), (Color.green(color) * 0.6f).toInt(), (Color.blue(color) * 0.6f).toInt())
}
