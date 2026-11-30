package com.saleone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.saleone.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ============================================================ Model

enum class PosterSize(val label: String, val w: Int, val h: Int) {
    SQUARE("1:1 Post", 1080, 1080), FEED("4:5 Feed", 1080, 1350), STORY("9:16 Story", 1080, 1920)
}

enum class BgKind { SOLID, LINEAR, RADIAL, DIAGONAL }

/** Background: colours as ARGB ints. pattern: 0 none, 1 soft circles, 2 dots, 3 stripes. */
data class PosterBg(val kind: BgKind, val c1: Int, val c2: Int = c1, val pattern: Int = 0)

enum class Weight { BOLD, MEDIUM, REGULAR }
enum class BadgeShape { CIRCLE, PILL, RIBBON, BURST, BAR }

sealed class Layer {
    abstract val id: Long
    abstract val cx: Float
    abstract val cy: Float
    abstract val scale: Float
    abstract val rotation: Float
    abstract fun transformed(cx: Float, cy: Float, scale: Float, rotation: Float): Layer
    abstract fun withId(id: Long): Layer
}

data class ImageLayer(
    override val id: Long, val ref: String, override val cx: Float, override val cy: Float,
    /** Base width in poster pixels. */
    val width: Float, override val scale: Float = 1f, override val rotation: Float = 0f,
    /** Use the AI cut-out (transparent background) when available. */
    val cutout: Boolean = true, val shadow: Boolean = true, val reflection: Boolean = false
) : Layer() {
    override fun transformed(cx: Float, cy: Float, scale: Float, rotation: Float) = copy(cx = cx, cy = cy, scale = scale, rotation = rotation)
    override fun withId(id: Long) = copy(id = id)
}

data class TextLayer(
    override val id: Long, val text: String, override val cx: Float, override val cy: Float,
    val size: Float, val color: Int, val weight: Weight = Weight.BOLD, val maxWidth: Float = 900f,
    override val scale: Float = 1f, override val rotation: Float = 0f,
    val strike: Boolean = false, val bg: Int? = null, val shadow: Boolean = false, val letterSpacing: Float = 0f
) : Layer() {
    override fun transformed(cx: Float, cy: Float, scale: Float, rotation: Float) = copy(cx = cx, cy = cy, scale = scale, rotation = rotation)
    override fun withId(id: Long) = copy(id = id)
}

data class BadgeLayer(
    override val id: Long, val text: String, val sub: String = "", override val cx: Float, override val cy: Float,
    /** Width (diameter for circle/burst) in poster pixels. */
    val size: Float, val shape: BadgeShape, val color: Int, val textColor: Int = Color.WHITE,
    override val scale: Float = 1f, override val rotation: Float = 0f
) : Layer() {
    override fun transformed(cx: Float, cy: Float, scale: Float, rotation: Float) = copy(cx = cx, cy = cy, scale = scale, rotation = rotation)
    override fun withId(id: Long) = copy(id = id)
}

data class Poster(val size: PosterSize, val bg: PosterBg, val layers: List<Layer>, val template: String = "") {
    val w: Float get() = size.w.toFloat()
    val h: Float get() = size.h.toFloat()
    val nextId: Long get() = (layers.maxOfOrNull { it.id } ?: 0L) + 1
}

/** Everything a template needs from a product. WAS is only passed when it is a real earlier / market price. */
data class PosterData(
    val title: String, val price: String, val was: String?, val image: String?,
    val business: String, val phone: String, val city: String, val badge: String, val discountPct: Int = 0
)

// ============================================================ Templates

object PosterTemplates {
    data class Template(val id: String, val name: String, val build: (PosterSize, PosterData) -> Poster)

    private class B(val size: PosterSize) {
        val w = size.w.toFloat(); val h = size.h.toFloat()
        val tall = h / w
        private var id = 1L
        val list = mutableListOf<Layer>()
        fun y(f: Float) = h * f
        fun image(ref: String?, x: Float, y: Float, width: Float, reflection: Boolean = false, shadow: Boolean = true) {
            if (ref != null) list += ImageLayer(id++, ref, w * x, h * y, w * width, shadow = shadow, reflection = reflection)
        }
        fun text(t: String, x: Float, y: Float, size: Float, color: Int, weight: Weight = Weight.BOLD, maxW: Float = 0.86f,
                 strike: Boolean = false, bg: Int? = null, shadow: Boolean = false, spacing: Float = 0f) {
            if (t.isNotBlank()) list += TextLayer(id++, t, w * x, h * y, w * size, color, weight, w * maxW, strike = strike, bg = bg, shadow = shadow, letterSpacing = spacing)
        }
        fun badge(t: String, sub: String, x: Float, y: Float, size: Float, shape: BadgeShape, color: Int, textColor: Int = Color.WHITE, rot: Float = 0f) {
            if (t.isNotBlank()) list += BadgeLayer(id++, t, sub, w * x, h * y, w * size, shape, color, textColor, rotation = rot)
        }
    }

    private fun short(title: String, max: Int = 48) = if (title.length <= max) title else title.take(max).substringBeforeLast(' ') + "…"

    private fun contact(d: PosterData) = listOf(d.phone, d.city).filter { it.isNotBlank() }.joinToString("  •  ")

    val all: List<Template> = listOf(
        Template("mega_sale", "Mega Sale") { s, d ->
            val b = B(s)
            val img = if (b.tall > 1.5f) 0.47f else 0.5f
            b.text(d.badge.ifBlank { "MEGA SALE" }.uppercase(), 0.5f, if (b.tall > 1.5f) 0.11f else 0.1f, 0.115f, Color.WHITE, spacing = 0.04f, shadow = true)
            b.image(d.image, 0.5f, img, if (b.tall > 1.5f) 0.82f else 0.66f, reflection = true)
            b.text(short(d.title), 0.5f, if (b.tall > 1.5f) 0.72f else 0.77f, 0.048f, Color.WHITE, Weight.MEDIUM)
            if (d.was != null) b.text("WAS ${d.was}", 0.5f, if (b.tall > 1.5f) 0.775f else 0.835f, 0.04f, Color.argb(220, 255, 255, 255), Weight.MEDIUM, strike = true)
            b.text(d.price, 0.5f, if (b.tall > 1.5f) 0.83f else 0.905f, 0.085f, Color.parseColor("#1A1A1A"), bg = Color.parseColor("#FFD43B"))
            if (d.discountPct > 0) b.badge("-${d.discountPct}%", "OFF", 0.83f, if (b.tall > 1.5f) 0.25f else 0.24f, 0.2f, BadgeShape.BURST, Color.parseColor("#FFD43B"), Color.parseColor("#C1121F"), -12f)
            b.badge("Cash on Delivery", "", 0.5f, if (b.tall > 1.5f) 0.9f else 0.965f, 0.42f, BadgeShape.BAR, Color.argb(0, 0, 0, 0), Color.WHITE)
            if (b.tall > 1.5f) b.text(contact(d), 0.5f, 0.95f, 0.036f, Color.WHITE, Weight.MEDIUM)
            Poster(s, PosterBg(BgKind.RADIAL, Color.parseColor("#FF3D3D"), Color.parseColor("#9D0208"), 1), b.list, "mega_sale")
        },
        Template("premium_blue", "Premium Blue") { s, d ->
            val b = B(s)
            b.text(d.business.uppercase(), 0.5f, 0.07f, 0.034f, Color.argb(200, 255, 255, 255), Weight.MEDIUM, spacing = 0.2f)
            b.image(d.image, 0.5f, 0.42f, if (b.tall > 1.5f) 0.84f else 0.68f, reflection = true)
            b.text(short(d.title, 60), 0.5f, if (b.tall > 1.5f) 0.7f else 0.76f, 0.05f, Color.WHITE)
            if (d.was != null) b.text(d.was, 0.32f, if (b.tall > 1.5f) 0.785f else 0.88f, 0.042f, Color.argb(190, 255, 255, 255), Weight.MEDIUM, strike = true, maxW = 0.4f)
            b.text(d.price, if (d.was != null) 0.66f else 0.5f, if (b.tall > 1.5f) 0.785f else 0.88f, 0.07f, Color.parseColor("#0A1A4F"), bg = Color.parseColor("#F5C04A"), maxW = 0.5f)
            b.text(listOf("Cash on Delivery", contact(d)).filter { it.isNotBlank() }.joinToString("  •  "), 0.5f, if (b.tall > 1.5f) 0.88f else 0.96f, 0.032f, Color.argb(220, 255, 255, 255), Weight.MEDIUM)
            Poster(s, PosterBg(BgKind.RADIAL, Color.parseColor("#2F6BFF"), Color.parseColor("#06123A"), 1), b.list, "premium_blue")
        },
        Template("clean_white", "Clean White") { s, d ->
            val b = B(s)
            b.text(short(d.title, 60), 0.5f, 0.1f, 0.055f, Color.parseColor("#111111"))
            b.image(d.image, 0.5f, 0.47f, if (b.tall > 1.5f) 0.86f else 0.7f)
            if (d.was != null) b.text(d.was, 0.5f, if (b.tall > 1.5f) 0.76f else 0.8f, 0.04f, Color.parseColor("#8A8D91"), Weight.MEDIUM, strike = true)
            b.text(d.price, 0.5f, if (b.tall > 1.5f) 0.81f else 0.87f, 0.08f, Color.parseColor("#1146E0"))
            b.text("Cash on Delivery • Free return check", 0.5f, if (b.tall > 1.5f) 0.88f else 0.945f, 0.032f, Color.parseColor("#65676B"), Weight.MEDIUM)
            if (d.discountPct > 0) b.badge("${d.discountPct}%", "OFF", 0.84f, 0.24f, 0.17f, BadgeShape.CIRCLE, Color.parseColor("#E41E3F"))
            Poster(s, PosterBg(BgKind.LINEAR, Color.parseColor("#FFFFFF"), Color.parseColor("#E9EEF6")), b.list, "clean_white")
        },
        Template("price_drop", "Price Drop") { s, d ->
            val b = B(s)
            b.badge("PRICE DROP", "", 0.5f, 0.09f, 0.7f, BadgeShape.RIBBON, Color.parseColor("#111111"), Color.parseColor("#FFD43B"))
            b.image(d.image, 0.5f, 0.45f, if (b.tall > 1.5f) 0.84f else 0.66f)
            b.text(short(d.title), 0.5f, if (b.tall > 1.5f) 0.71f else 0.74f, 0.046f, Color.parseColor("#111111"), Weight.MEDIUM)
            if (d.was != null) b.text("WAS ${d.was}", 0.5f, if (b.tall > 1.5f) 0.765f else 0.805f, 0.042f, Color.parseColor("#5C4B00"), Weight.MEDIUM, strike = true)
            b.text("NOW ${d.price}", 0.5f, if (b.tall > 1.5f) 0.83f else 0.885f, 0.075f, Color.WHITE, bg = Color.parseColor("#E41E3F"))
            b.text(contact(d).ifBlank { "Cash on Delivery" }, 0.5f, if (b.tall > 1.5f) 0.91f else 0.96f, 0.032f, Color.parseColor("#111111"), Weight.MEDIUM)
            Poster(s, PosterBg(BgKind.LINEAR, Color.parseColor("#FFE066"), Color.parseColor("#FFC300"), 2), b.list, "price_drop")
        },
        Template("gold_luxury", "Black & Gold") { s, d ->
            val b = B(s)
            b.text("NEW ARRIVAL", 0.5f, 0.08f, 0.05f, Color.parseColor("#F5C04A"), spacing = 0.25f)
            b.image(d.image, 0.5f, 0.45f, if (b.tall > 1.5f) 0.84f else 0.66f, reflection = true)
            b.text(short(d.title, 60), 0.5f, if (b.tall > 1.5f) 0.71f else 0.76f, 0.048f, Color.WHITE, Weight.MEDIUM)
            b.text(d.price, 0.5f, if (b.tall > 1.5f) 0.79f else 0.86f, 0.08f, Color.parseColor("#F5C04A"))
            b.badge("Cash on Delivery", "", 0.5f, if (b.tall > 1.5f) 0.87f else 0.945f, 0.46f, BadgeShape.PILL, Color.parseColor("#F5C04A"), Color.parseColor("#111111"))
            Poster(s, PosterBg(BgKind.RADIAL, Color.parseColor("#2B2B2B"), Color.parseColor("#050505"), 1), b.list, "gold_luxury")
        },
        Template("fresh_green", "Fresh Deal") { s, d ->
            val b = B(s)
            b.text(d.badge.ifBlank { "Today's Deal" }, 0.5f, 0.08f, 0.07f, Color.WHITE, shadow = true)
            b.image(d.image, 0.5f, 0.45f, if (b.tall > 1.5f) 0.84f else 0.66f)
            b.text(short(d.title), 0.5f, if (b.tall > 1.5f) 0.71f else 0.75f, 0.046f, Color.WHITE, Weight.MEDIUM)
            if (d.was != null) b.text(d.was, 0.5f, if (b.tall > 1.5f) 0.765f else 0.81f, 0.04f, Color.argb(210, 255, 255, 255), Weight.MEDIUM, strike = true)
            b.text(d.price, 0.5f, if (b.tall > 1.5f) 0.83f else 0.885f, 0.08f, Color.parseColor("#0B6E4F"), bg = Color.WHITE)
            b.text("Delivery all over Pakistan • COD", 0.5f, if (b.tall > 1.5f) 0.91f else 0.96f, 0.032f, Color.WHITE, Weight.MEDIUM)
            if (d.discountPct > 0) b.badge("-${d.discountPct}%", "", 0.84f, 0.22f, 0.17f, BadgeShape.CIRCLE, Color.parseColor("#FFD43B"), Color.parseColor("#0B6E4F"))
            Poster(s, PosterBg(BgKind.DIAGONAL, Color.parseColor("#18B47B"), Color.parseColor("#0B6E4F"), 1), b.list, "fresh_green")
        },
        Template("story_flash", "Flash Story") { s, d ->
            val b = B(s)
            b.text("FLASH", 0.5f, 0.09f, 0.16f, Color.WHITE, spacing = 0.08f, shadow = true)
            b.text("SALE", 0.5f, if (b.tall > 1.5f) 0.17f else 0.22f, 0.12f, Color.parseColor("#FFD43B"), spacing = 0.2f)
            b.image(d.image, 0.5f, if (b.tall > 1.5f) 0.47f else 0.55f, if (b.tall > 1.5f) 0.86f else 0.56f, reflection = true)
            b.text(short(d.title), 0.5f, if (b.tall > 1.5f) 0.73f else 0.8f, 0.046f, Color.WHITE, Weight.MEDIUM)
            b.text(d.price, 0.5f, if (b.tall > 1.5f) 0.8f else 0.9f, 0.09f, Color.parseColor("#1A1A1A"), bg = Color.WHITE)
            b.text("DM / WhatsApp to order", 0.5f, if (b.tall > 1.5f) 0.88f else 0.965f, 0.036f, Color.WHITE, Weight.MEDIUM)
            Poster(s, PosterBg(BgKind.DIAGONAL, Color.parseColor("#7B2FF7"), Color.parseColor("#F107A3"), 3), b.list, "story_flash")
        }
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()

    /** Background presets for the Background tool. */
    val backgrounds: List<PosterBg> = listOf(
        PosterBg(BgKind.RADIAL, Color.parseColor("#2F6BFF"), Color.parseColor("#06123A"), 1),
        PosterBg(BgKind.RADIAL, Color.parseColor("#FF3D3D"), Color.parseColor("#9D0208"), 1),
        PosterBg(BgKind.LINEAR, Color.parseColor("#FFFFFF"), Color.parseColor("#E9EEF6")),
        PosterBg(BgKind.LINEAR, Color.parseColor("#FFE066"), Color.parseColor("#FFC300"), 2),
        PosterBg(BgKind.RADIAL, Color.parseColor("#2B2B2B"), Color.parseColor("#050505"), 1),
        PosterBg(BgKind.DIAGONAL, Color.parseColor("#18B47B"), Color.parseColor("#0B6E4F"), 1),
        PosterBg(BgKind.DIAGONAL, Color.parseColor("#7B2FF7"), Color.parseColor("#F107A3"), 3),
        PosterBg(BgKind.LINEAR, Color.parseColor("#FDEBD3"), Color.parseColor("#F4B183")),
        PosterBg(BgKind.RADIAL, Color.parseColor("#F8F9FB"), Color.parseColor("#C9D3E3")),
        PosterBg(BgKind.DIAGONAL, Color.parseColor("#00C6FF"), Color.parseColor("#0072FF"), 2),
        PosterBg(BgKind.LINEAR, Color.parseColor("#FF9A8B"), Color.parseColor("#FF6A88"), 1),
        PosterBg(BgKind.SOLID, Color.parseColor("#F0F2F5"))
    )

    val swatches: List<Int> = listOf(
        Color.WHITE, Color.parseColor("#111111"), Color.parseColor("#1146E0"), Color.parseColor("#E41E3F"),
        Color.parseColor("#FFD43B"), Color.parseColor("#F5C04A"), Color.parseColor("#18B47B"), Color.parseColor("#7B2FF7"),
        Color.parseColor("#FF6A00"), Color.parseColor("#65676B")
    )
}

// ============================================================ Renderer (same code draws preview and export)

class PosterRenderer(context: Context) {
    private val bold: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT
    private val regular: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_regular) }.getOrNull() ?: Typeface.DEFAULT

    private fun face(w: Weight) = when (w) { Weight.BOLD -> bold; Weight.MEDIUM -> medium; Weight.REGULAR -> regular }

    /** Renders the poster at full size (1080 wide). */
    fun render(p: Poster, images: Map<String, Bitmap>, scale: Float = 1f): Bitmap {
        val out = Bitmap.createBitmap((p.w * scale).toInt().coerceAtLeast(1), (p.h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.scale(scale, scale)
        draw(c, p, images, null)
        return out
    }

    fun draw(c: Canvas, p: Poster, images: Map<String, Bitmap>, selected: Long?) {
        drawBackground(c, p)
        p.layers.forEach { l ->
            c.save()
            c.rotate(l.rotation, l.cx, l.cy)
            when (l) {
                is ImageLayer -> drawImage(c, l, images)
                is TextLayer -> drawText(c, l)
                is BadgeLayer -> drawBadge(c, l)
            }
            if (l.id == selected) drawSelection(c, bounds(l, images), p.w)
            c.restore()
        }
    }

    // ---------------- background
    private fun drawBackground(c: Canvas, p: Poster) {
        val w = p.w; val h = p.h; val bg = p.bg
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = when (bg.kind) {
            BgKind.SOLID -> null
            BgKind.LINEAR -> LinearGradient(0f, 0f, 0f, h, bg.c1, bg.c2, Shader.TileMode.CLAMP)
            BgKind.RADIAL -> RadialGradient(w / 2, h * 0.42f, max(w, h) * 0.75f, bg.c1, bg.c2, Shader.TileMode.CLAMP)
            BgKind.DIAGONAL -> LinearGradient(0f, 0f, w, h, bg.c1, bg.c2, Shader.TileMode.CLAMP)
        }
        if (bg.kind == BgKind.SOLID) paint.color = bg.c1
        c.drawRect(0f, 0f, w, h, paint)
        val deco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        when (bg.pattern) {
            1 -> {
                deco.alpha = 22
                c.drawCircle(w * 0.92f, h * 0.06f, w * 0.32f, deco)
                c.drawCircle(w * 0.04f, h * 0.72f, w * 0.22f, deco)
                deco.alpha = 14
                c.drawCircle(w * 0.2f, h * 0.12f, w * 0.12f, deco)
                c.drawCircle(w * 0.95f, h * 0.9f, w * 0.18f, deco)
            }
            2 -> {
                deco.alpha = 34
                val step = w / 18f
                var y = step / 2
                while (y < h) { var x = step / 2; while (x < w) { c.drawCircle(x, y, w * 0.004f, deco); x += step }; y += step }
            }
            3 -> {
                deco.alpha = 20; deco.strokeWidth = w * 0.05f
                var x = -h
                while (x < w) { c.drawLine(x, h, x + h, 0f, deco); x += w * 0.14f }
            }
        }
    }

    // ---------------- image
    private fun imageRect(l: ImageLayer, bmp: Bitmap?): RectF {
        val wid = l.width * l.scale
        val ratio = if (bmp != null && bmp.width > 0) bmp.height.toFloat() / bmp.width else 1f
        val hei = wid * ratio
        return RectF(l.cx - wid / 2, l.cy - hei / 2, l.cx + wid / 2, l.cy + hei / 2)
    }

    private fun bitmapFor(l: ImageLayer, images: Map<String, Bitmap>): Pair<Bitmap?, Boolean> {
        val cut = if (l.cutout) images["cut:" + l.ref] else null
        return if (cut != null) cut to true else images[l.ref] to false
    }

    private fun drawImage(c: Canvas, l: ImageLayer, images: Map<String, Bitmap>) {
        val (bmp, isCut) = bitmapFor(l, images)
        val r = imageRect(l, bmp)
        if (bmp == null) {
            val ph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
            c.drawRoundRect(r, r.width() * 0.05f, r.width() * 0.05f, ph)
            return
        }
        if (isCut) {
            if (l.shadow) {
                val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(90, 0, 0, 0)
                    maskFilter = BlurMaskFilter(r.width() * 0.05f, BlurMaskFilter.Blur.NORMAL)
                }
                c.drawOval(RectF(r.left + r.width() * 0.15f, r.bottom - r.height() * 0.04f, r.right - r.width() * 0.15f, r.bottom + r.height() * 0.04f), sh)
            }
            c.drawBitmap(bmp, null, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            if (l.reflection) drawReflection(c, bmp, r)
        } else {
            // Photo with its own background: show it as a clean rounded card
            val rad = r.width() * 0.05f
            if (l.shadow) {
                val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(70, 0, 0, 0)
                    maskFilter = BlurMaskFilter(r.width() * 0.04f, BlurMaskFilter.Blur.NORMAL)
                }
                c.drawRoundRect(RectF(r.left, r.top + r.height() * 0.02f, r.right, r.bottom + r.height() * 0.02f), rad, rad, sh)
            }
            c.save()
            val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
            c.clipPath(path)
            c.drawColor(Color.WHITE)
            c.drawBitmap(bmp, null, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            c.restore()
        }
    }

    private fun drawReflection(c: Canvas, bmp: Bitmap, r: RectF) {
        val rh = r.height() * 0.28f
        val area = RectF(r.left, r.bottom, r.right, r.bottom + rh)
        val save = c.saveLayer(area, null)
        c.save()
        c.scale(1f, -1f, r.centerX(), r.bottom)
        c.drawBitmap(bmp, null, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 80 })
        c.restore()
        val fade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, r.bottom, 0f, r.bottom + rh, Color.argb(255, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        c.drawRect(area, fade)
        c.restoreToCount(save)
    }

    // ---------------- text
    private fun layoutFor(l: TextLayer): StaticLayout {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = l.color; textSize = l.size * l.scale; typeface = face(l.weight)
            isStrikeThruText = l.strike; letterSpacing = l.letterSpacing
            if (l.shadow) setShadowLayer(textSize * 0.08f, 0f, textSize * 0.04f, Color.argb(110, 0, 0, 0))
        }
        val maxW = (l.maxWidth * l.scale).toInt().coerceAtLeast(10)
        val natural = l.text.lines().maxOf { tp.measureText(it) }.toInt() + 2
        val width = min(maxW, natural).coerceAtLeast(10)
        return StaticLayout.Builder.obtain(l.text, 0, l.text.length, tp, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.0f).setIncludePad(false).build()
    }

    private fun textRect(l: TextLayer, lay: StaticLayout): RectF {
        val pad = if (l.bg != null) l.size * l.scale * 0.35f else 0f
        val w = lay.width + pad * 2
        val h = lay.height + pad * 1.2f
        return RectF(l.cx - w / 2, l.cy - h / 2, l.cx + w / 2, l.cy + h / 2)
    }

    private fun drawText(c: Canvas, l: TextLayer) {
        val lay = layoutFor(l)
        val r = textRect(l, lay)
        l.bg?.let { bg ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg; setShadowLayer(r.height() * 0.12f, 0f, r.height() * 0.06f, Color.argb(60, 0, 0, 0)) }
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, p)
        }
        c.save()
        c.translate(l.cx - lay.width / 2f, l.cy - lay.height / 2f)
        lay.draw(c)
        c.restore()
    }

    // ---------------- badges
    private fun badgeRect(l: BadgeLayer): RectF {
        val w = l.size * l.scale
        val h = when (l.shape) { BadgeShape.CIRCLE, BadgeShape.BURST -> w; BadgeShape.PILL -> w * 0.22f; BadgeShape.RIBBON -> w * 0.2f; BadgeShape.BAR -> w * 0.17f }
        return RectF(l.cx - w / 2, l.cy - h / 2, l.cx + w / 2, l.cy + h / 2)
    }

    private fun fitText(text: String, tp: Paint, maxW: Float, start: Float): Float {
        var s = start
        tp.textSize = s
        while (tp.measureText(text) > maxW && s > 8f) { s *= 0.92f; tp.textSize = s }
        return s
    }

    private fun drawBadge(c: Canvas, l: BadgeLayer) {
        val r = badgeRect(l)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.color }
        if (Color.alpha(l.color) > 0) fill.setShadowLayer(r.height() * 0.08f, 0f, r.height() * 0.05f, Color.argb(70, 0, 0, 0))
        when (l.shape) {
            BadgeShape.CIRCLE -> c.drawCircle(r.centerX(), r.centerY(), r.width() / 2, fill)
            BadgeShape.PILL -> c.drawRoundRect(r, r.height() / 2, r.height() / 2, fill)
            BadgeShape.BAR -> {
                if (Color.alpha(l.color) > 0) c.drawRoundRect(r, r.height() * 0.2f, r.height() * 0.2f, fill)
                else c.drawRoundRect(r, r.height() / 2, r.height() / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = r.height() * 0.07f; color = l.textColor
                })
            }
            BadgeShape.RIBBON -> {
                val notch = r.height() * 0.45f
                val path = Path().apply {
                    moveTo(r.left, r.top); lineTo(r.right, r.top); lineTo(r.right - notch, r.centerY()); lineTo(r.right, r.bottom)
                    lineTo(r.left, r.bottom); lineTo(r.left + notch, r.centerY()); close()
                }
                c.drawPath(path, fill)
            }
            BadgeShape.BURST -> {
                val path = Path()
                val points = 18
                val outer = r.width() / 2; val inner = outer * 0.84f
                for (i in 0 until points * 2) {
                    val rad = if (i % 2 == 0) outer else inner
                    val a = Math.PI * i / points - Math.PI / 2
                    val x = r.centerX() + (rad * cos(a)).toFloat(); val y = r.centerY() + (rad * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, fill)
            }
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = l.textColor; typeface = bold; textAlign = Paint.Align.CENTER }
        val round = l.shape == BadgeShape.CIRCLE || l.shape == BadgeShape.BURST
        val maxW = if (round) r.width() * 0.72f else r.width() * 0.8f
        if (round && l.sub.isNotBlank()) {
            fitText(l.text, tp, maxW, r.height() * 0.3f)
            val fm1 = tp.fontMetrics
            c.drawText(l.text, r.centerX(), r.centerY() - fm1.descent * 0.2f, tp)
            val sp = Paint(tp).apply { typeface = medium }
            fitText(l.sub, sp, maxW * 0.8f, r.height() * 0.15f)
            c.drawText(l.sub, r.centerX(), r.centerY() + sp.textSize * 1.05f, sp)
        } else {
            fitText(l.text, tp, maxW, if (round) r.height() * 0.28f else r.height() * 0.5f)
            val fm = tp.fontMetrics
            c.drawText(l.text, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2, tp)
        }
    }

    // ---------------- hit testing & selection
    fun bounds(l: Layer, images: Map<String, Bitmap>): RectF = when (l) {
        is ImageLayer -> imageRect(l, bitmapFor(l, images).first)
        is TextLayer -> textRect(l, layoutFor(l))
        is BadgeLayer -> badgeRect(l)
    }

    /** Topmost layer under the point (poster coordinates), taking rotation into account. */
    fun hit(p: Poster, x: Float, y: Float, images: Map<String, Bitmap>): Layer? {
        for (l in p.layers.asReversed()) {
            val pts = floatArrayOf(x, y)
            Matrix().apply { setRotate(-l.rotation, l.cx, l.cy) }.mapPoints(pts)
            val b = bounds(l, images)
            val slop = p.w * 0.02f
            if (pts[0] >= b.left - slop && pts[0] <= b.right + slop && pts[1] >= b.top - slop && pts[1] <= b.bottom + slop) return l
        }
        return null
    }

    private fun drawSelection(c: Canvas, b: RectF, w: Float) {
        val stroke = w * 0.004f
        val r = RectF(b.left - stroke * 3, b.top - stroke * 3, b.right + stroke * 3, b.bottom + stroke * 3)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; color = Color.parseColor("#1146E0")
            pathEffect = DashPathEffect(floatArrayOf(stroke * 4, stroke * 3), 0f)
        }
        c.drawRect(r, p)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; color = Color.parseColor("#1146E0") }
        listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom).forEach { (x, y) ->
            c.drawCircle(x, y, stroke * 4, dot); c.drawCircle(x, y, stroke * 4, ring)
        }
    }
}
