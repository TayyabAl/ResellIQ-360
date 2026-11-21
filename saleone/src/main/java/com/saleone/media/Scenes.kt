package com.saleone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.saleone.R
import kotlin.math.min

/** Premium studio scenes (like professional e-commerce ads): spotlight, floor horizon, glow and reflection. */
enum class Scene(
    val label: String,
    val light: Int, val mid: Int, val edge: Int,
    val floorTop: Int, val floorBottom: Int, val glow: Int,
    val accent: Int, val darkText: Boolean = false
) {
    RED_STUDIO("Red Studio", 0xFFFF3B3B.toInt(), 0xFFD90A1E.toInt(), 0xFF6B0010.toInt(), 0xFF8A0A12.toInt(), 0xFF240006.toInt(), 0xFFFF7A45.toInt(), 0xFF1E2A8A.toInt()),
    ROYAL_BLUE("Royal Blue", 0xFF4F8BFF.toInt(), 0xFF1D3FB8.toInt(), 0xFF06103A.toInt(), 0xFF14307E.toInt(), 0xFF030924.toInt(), 0xFF5CC8FF.toInt(), 0xFFE11D48.toInt()),
    BLACK_GOLD("Black Gold", 0xFF4A3A12.toInt(), 0xFF1A1407.toInt(), 0xFF000000.toInt(), 0xFF2A210B.toInt(), 0xFF000000.toInt(), 0xFFF5C04A.toInt(), 0xFFB8860B.toInt()),
    EMERALD("Emerald", 0xFF34D399.toInt(), 0xFF047857.toInt(), 0xFF022C22.toInt(), 0xFF065F46.toInt(), 0xFF01140F.toInt(), 0xFFA7F3D0.toInt(), 0xFF0F172A.toInt()),
    SUNSET("Sunset", 0xFFFFB347.toInt(), 0xFFF0435A.toInt(), 0xFF4C0519.toInt(), 0xFF9F1239.toInt(), 0xFF2A030E.toInt(), 0xFFFFD580.toInt(), 0xFF111827.toInt()),
    NEON_PURPLE("Neon Purple", 0xFFC084FC.toInt(), 0xFF6D28D9.toInt(), 0xFF1E0B3D.toInt(), 0xFF4C1D95.toInt(), 0xFF0E0520.toInt(), 0xFFF0ABFC.toInt(), 0xFFEC4899.toInt()),
    MIDNIGHT("Midnight", 0xFF3A4A6B.toInt(), 0xFF141B2D.toInt(), 0xFF05070D.toInt(), 0xFF1A2236.toInt(), 0xFF020306.toInt(), 0xFF93C5FD.toInt(), 0xFF2563EB.toInt()),
    CLEAN_WHITE("Clean White", 0xFFFFFFFF.toInt(), 0xFFF4F6FA.toInt(), 0xFFDDE3EC.toInt(), 0xFFE9EDF3.toInt(), 0xFFC9D1DD.toInt(), 0xFFFFFFFF.toInt(), 0xFF1D4ED8.toInt(), darkText = true),
    SOFT_SKY("Soft Sky", 0xFFFFFFFF.toInt(), 0xFFE0F2FE.toInt(), 0xFFA5D8F7.toInt(), 0xFFCDE9FB.toInt(), 0xFF8CC8EE.toInt(), 0xFFFFFFFF.toInt(), 0xFF1D4ED8.toInt(), darkText = true),
    BLUSH("Blush", 0xFFFFFFFF.toInt(), 0xFFFFE4E6.toInt(), 0xFFFDA4AF.toInt(), 0xFFFECDD3.toInt(), 0xFFF9A8B4.toInt(), 0xFFFFFFFF.toInt(), 0xFFE11D48.toInt(), darkText = true)
}

data class PosterText(
    val business: String,
    val badgeTop: String,
    val badgeBottom: String,
    val brand: String,
    val title: String,
    val wasPrice: String?,
    val nowPrice: String,
    val footer: String
)

class SceneRenderer(context: Context) {
    private val bold: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT

    /** Background only. floorY = fraction of height where the floor starts. */
    fun background(c: Canvas, size: Int, s: Scene, floorY: Float) {
        val w = size.toFloat(); val h = size.toFloat()
        // Spotlight
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w * 0.5f, h * 0.32f, w * 0.95f, intArrayOf(s.light, s.mid, s.edge), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, bg)
        // Floor
        val fy = h * floorY
        val floor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, fy, 0f, h, s.floorTop, s.floorBottom, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, fy, w, h, floor)
        // Floor spotlight pool
        val pool = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w * 0.5f, fy + (h - fy) * 0.15f, w * 0.55f, intArrayOf(withAlpha(s.glow, 110), withAlpha(s.glow, 0)), null, Shader.TileMode.CLAMP)
        }
        c.save(); c.scale(1f, 0.32f, w / 2, fy); c.drawCircle(w * 0.5f, fy, w * 0.6f, pool); c.restore()
        // Horizon glow line
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(withAlpha(s.glow, 0), withAlpha(s.glow, 230), withAlpha(s.glow, 0)), null, Shader.TileMode.CLAMP)
            strokeWidth = h * 0.004f
            maskFilter = BlurMaskFilter(h * 0.006f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawLine(0f, fy, w, fy, line)
        // Vignette
        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w / 2, h / 2, w * 0.8f, intArrayOf(Color.TRANSPARENT, withAlpha(Color.BLACK, if (s.darkText) 18 else 70)), floatArrayOf(0.6f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, vig)
    }

    /** Draws [product] standing on the floor inside [box] with contact shadow + reflection. */
    fun placeProduct(c: Canvas, product: Bitmap, box: RectF, floorY: Float, reflection: Boolean, s: Scene) {
        val scale = min(box.width() / product.width, box.height() / product.height)
        val pw = product.width * scale; val ph = product.height * scale
        val left = box.centerX() - pw / 2
        val top = floorY - ph
        // contact shadow
        val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.BLACK, if (s.darkText) 60 else 120)
            maskFilter = BlurMaskFilter(pw * 0.04f + 4f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawOval(RectF(left + pw * 0.08f, floorY - ph * 0.025f, left + pw * 0.92f, floorY + ph * 0.035f), sh)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (reflection) {
            val rh = (ph * 0.35f).toInt().coerceAtLeast(1)
            val refl = Bitmap.createBitmap(pw.toInt().coerceAtLeast(1), rh, Bitmap.Config.ARGB_8888)
            val rc = Canvas(refl)
            val m = Matrix().apply { postScale(scale, -scale); postTranslate(0f, ph) }
            rc.drawBitmap(product, m, paint)
            val fade = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, rh.toFloat(), withAlpha(Color.BLACK, if (s.darkText) 70 else 95), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            rc.drawRect(0f, 0f, refl.width.toFloat(), rh.toFloat(), fade)
            c.drawBitmap(refl, left, floorY + 2f, null)
            refl.recycle()
        }
        c.drawBitmap(product, null, RectF(left, top, left + pw, floorY), paint)
    }

    /** Clean studio shot (used after AI background removal). Transparent cut-out recommended. */
    fun studio(product: Bitmap, s: Scene, reflection: Boolean = true, size: Int = 1080): Bitmap {
        val p = trim(product)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val floor = 0.78f
        background(c, size, s, floor)
        placeProduct(c, p, RectF(size * 0.1f, size * 0.1f, size * 0.9f, size * floor), size * floor, reflection, s)
        if (p !== product) p.recycle()
        return out
    }

    /** Sale poster with your own WAS / NOW prices (like big-store 11.11 creatives). */
    fun poster(product: Bitmap, s: Scene, t: PosterText, reflection: Boolean = true, size: Int = 1080): Bitmap {
        val p = trim(product)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val w = size.toFloat()
        val floor = 0.86f
        background(c, size, s, floor)
        val ink = if (s.darkText) Color.rgb(15, 23, 42) else Color.WHITE
        val sub = if (s.darkText) Color.rgb(71, 85, 105) else withAlpha(Color.WHITE, 220)

        // Business name (top-left) with accent bar
        val biz = text(bold, w * 0.042f, ink)
        fit(biz, t.business.uppercase(), w * 0.48f)
        c.drawRect(w * 0.06f, w * 0.06f, w * 0.068f, w * 0.112f, Paint().apply { color = s.glow })
        c.drawText(t.business.uppercase(), w * 0.085f, w * 0.1f, biz)

        // Badge (top-right)
        if (t.badgeTop.isNotBlank()) {
            val bt = text(bold, w * 0.085f, ink).apply { textAlign = Paint.Align.RIGHT }
            fit(bt, t.badgeTop, w * 0.36f)
            c.drawText(t.badgeTop, w * 0.94f, w * 0.13f, bt)
        }
        if (t.badgeBottom.isNotBlank()) {
            val bb = text(bold, w * 0.04f, ink).apply { textAlign = Paint.Align.RIGHT }
            fit(bb, t.badgeBottom, w * 0.36f)
            c.drawText(t.badgeBottom, w * 0.94f, w * 0.18f, bb)
        }

        // Brand + title (centre)
        var y = w * 0.29f
        if (t.brand.isNotBlank()) {
            val br = text(bold, w * 0.1f, ink).apply { textAlign = Paint.Align.CENTER }
            fit(br, t.brand, w * 0.8f)
            c.drawText(t.brand, w / 2, y, br)
            y += w * 0.075f
        }
        if (t.title.isNotBlank()) {
            val ti = text(medium, w * 0.058f, sub).apply { textAlign = Paint.Align.CENTER }
            fit(ti, t.title.uppercase(), w * 0.86f)
            c.drawText(t.title.uppercase(), w / 2, y, ti)
            y += w * 0.03f
        }

        // WAS / NOW price box
        val boxTop = y + w * 0.01f
        val boxH = w * 0.13f
        val hasWas = !t.wasPrice.isNullOrBlank()
        val boxW = if (hasWas) w * 0.6f else w * 0.36f
        val bl = (w - boxW) / 2
        val card = RectF(bl, boxTop, bl + boxW, boxTop + boxH)
        val cardShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(Color.BLACK, 60); maskFilter = BlurMaskFilter(w * 0.015f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(card.left, card.top + w * 0.008f, card.right, card.bottom + w * 0.008f), w * 0.02f, w * 0.02f, cardShadow)
        c.drawRoundRect(card, w * 0.02f, w * 0.02f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val label = text(bold, w * 0.032f, Color.rgb(17, 17, 17)).apply { textAlign = Paint.Align.CENTER }
        if (hasWas) {
            val half = boxW / 2
            val wasCx = bl + half / 2
            c.drawText("WAS", wasCx, boxTop + boxH * 0.34f, label)
            val wp = text(bold, w * 0.05f, Color.rgb(120, 120, 120)).apply { textAlign = Paint.Align.CENTER }
            fit(wp, t.wasPrice!!, half * 0.86f)
            val wy = boxTop + boxH * 0.82f
            c.drawText(t.wasPrice, wasCx, wy, wp)
            val tw = wp.measureText(t.wasPrice)
            c.drawLine(wasCx - tw / 2 - 4, wy - wp.textSize * 0.32f, wasCx + tw / 2 + 4, wy - wp.textSize * 0.32f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 38, 38); strokeWidth = w * 0.005f })
            drawNow(c, RectF(bl + half, boxTop, bl + boxW, boxTop + boxH), t.nowPrice, s, w, label)
        } else {
            drawNow(c, card, t.nowPrice, s, w, label)
        }

        // Product on the floor
        val prodTop = boxTop + boxH + w * 0.04f
        placeProduct(c, p, RectF(w * 0.14f, prodTop, w * 0.86f, w * floor), w * floor, reflection, s)

        // Footer
        if (t.footer.isNotBlank()) {
            val ft = text(medium, w * 0.03f, if (s.darkText) Color.rgb(30, 41, 59) else withAlpha(Color.WHITE, 235)).apply { textAlign = Paint.Align.CENTER }
            fit(ft, t.footer, w * 0.9f)
            c.drawText(t.footer, w / 2, w * 0.965f, ft)
        }
        if (p !== product) p.recycle()
        return out
    }

    private fun drawNow(c: Canvas, r: RectF, price: String, s: Scene, w: Float, label: Paint) {
        c.drawText("NOW", r.centerX(), r.top + r.height() * 0.34f, label)
        val box = RectF(r.left + r.width() * 0.07f, r.top + r.height() * 0.42f, r.right - r.width() * 0.07f, r.bottom - r.height() * 0.1f)
        c.drawRect(box, Paint().apply { color = s.accent })
        val np = text(bold, w * 0.056f, Color.WHITE).apply { textAlign = Paint.Align.CENTER }
        fit(np, price, box.width() * 0.9f)
        val fm = np.fontMetrics
        c.drawText(price, box.centerX(), box.centerY() - (fm.ascent + fm.descent) / 2, np)
    }

    private fun text(tf: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf; textSize = size; this.color = color
    }

    private fun fit(p: Paint, s: String, maxW: Float) {
        var tries = 0
        while (p.measureText(s) > maxW && p.textSize > 10f && tries < 60) { p.textSize *= 0.94f; tries++ }
    }

    private fun withAlpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    /** Removes empty transparent / uniform borders around the product. */
    fun trim(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val ref = px[0]
        val refTransparent = (ref ushr 24) < 16
        fun empty(c: Int): Boolean =
            if (refTransparent) (c ushr 24) < 16
            else kotlin.math.abs(Color.red(c) - Color.red(ref)) + kotlin.math.abs(Color.green(c) - Color.green(ref)) + kotlin.math.abs(Color.blue(c) - Color.blue(ref)) < 30
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (!empty(px[row + x])) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return b
        if (minX == 0 && minY == 0 && maxX == w - 1 && maxY == h - 1) return b
        return Bitmap.createBitmap(b, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }
}
