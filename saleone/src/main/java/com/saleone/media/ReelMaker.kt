package com.saleone.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.saleone.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

/** Colour style of a reel. */
enum class ReelStyle(val label: String, val c1: Int, val c2: Int, val accent: Int, val accentText: Int) {
    BLUE("Royal Blue", Color.parseColor("#1E5BFF"), Color.parseColor("#06123A"), Color.parseColor("#FFD43B"), Color.parseColor("#0A1A4F")),
    RED("Mega Sale", Color.parseColor("#FF3D3D"), Color.parseColor("#7A0010"), Color.parseColor("#FFD43B"), Color.parseColor("#1A1A1A")),
    GOLD("Black & Gold", Color.parseColor("#2B2B2B"), Color.parseColor("#050505"), Color.parseColor("#F5C04A"), Color.parseColor("#111111")),
    GREEN("Fresh Deal", Color.parseColor("#18B47B"), Color.parseColor("#064E37"), Color.WHITE, Color.parseColor("#0B6E4F"))
}

data class ReelData(
    val headline: String,
    val title: String,
    val price: String,
    /** Real earlier / market price only, or null. */
    val was: String?,
    val cta: String,
    val contact: String,
    val features: List<String>
)

/**
 * Makes a 9:16 MP4 product reel (720x1280, 30 fps, H.264) on the phone — no internet, no extra libraries.
 * Frames are drawn with Canvas on the encoder's input surface; timestamps are set evenly when muxing.
 */
class ReelMaker(context: Context) {
    private val bold: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val medium: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.poppins_medium) }.getOrNull() ?: Typeface.DEFAULT

    companion object {
        const val W = 720
        const val H = 1280
        const val FPS = 30
        const val SLIDE_SEC = 2.4f
        const val INTRO_SEC = 1.6f
        const val OUTRO_SEC = 3.0f
        const val FADE_SEC = 0.4f
    }

    fun durationSec(slides: Int) = INTRO_SEC + slides * SLIDE_SEC + OUTRO_SEC

    suspend fun make(slides: List<Bitmap>, d: ReelData, style: ReelStyle, out: File, onProgress: (Float) -> Unit): File = withContext(Dispatchers.Default) {
        require(slides.isNotEmpty()) { "Add at least one photo" }
        val total = (durationSec(slides.size) * FPS).toInt()
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        if (out.exists()) out.delete()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxing = false
        var written = 0L
        val info = MediaCodec.BufferInfo()

        fun drain(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            var idle = 0
            while (true) {
                val idx = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!endOfStream || ++idle > 300) return }
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true
                    }
                    idx >= 0 -> {
                        val buf = codec.getOutputBuffer(idx)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && muxing && buf != null) {
                            // Even timestamps regardless of how fast frames were drawn
                            info.presentationTimeUs = written * 1_000_000L / FPS
                            written++
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        try {
            for (f in 0 until total) {
                ensureActive()
                val c = surface.lockHardwareCanvas()
                try { drawFrame(c, f / FPS.toFloat(), slides, d, style) } finally { surface.unlockCanvasAndPost(c) }
                drain(false)
                if (f % 10 == 0) onProgress(f / total.toFloat())
            }
            drain(true)
            onProgress(1f)
        } finally {
            runCatching { codec.stop() }; runCatching { codec.release() }; runCatching { surface.release() }
            runCatching { if (muxing) muxer.stop() }; runCatching { muxer.release() }
        }
        out
    }

    /** Draws one frame at time t (seconds). Also used for the still preview. */
    fun drawFrame(c: Canvas, t: Float, slides: List<Bitmap>, d: ReelData, s: ReelStyle) {
        val w = W.toFloat(); val h = H.toFloat()
        // Background
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(w / 2, h * 0.4f, h * 0.8f, s.c1, s.c2, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, bg)
        val deco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 18 }
        val drift = (t * 14f) % 200f
        c.drawCircle(w * 0.9f, h * 0.08f + drift * 0.3f, w * 0.3f, deco)
        c.drawCircle(w * 0.05f, h * 0.75f - drift * 0.2f, w * 0.22f, deco)

        val slidesEnd = INTRO_SEC + slides.size * SLIDE_SEC
        when {
            t < INTRO_SEC -> drawIntro(c, t / INTRO_SEC, slides.first(), d, s)
            t < slidesEnd -> {
                val local = t - INTRO_SEC
                val i = (local / SLIDE_SEC).toInt().coerceIn(0, slides.lastIndex)
                val p = (local - i * SLIDE_SEC) / SLIDE_SEC
                drawSlide(c, slides[i], p, 1f, d, s, i)
                // cross-fade into the next slide
                val fadeStart = 1f - FADE_SEC / SLIDE_SEC
                if (p > fadeStart && i < slides.lastIndex) drawSlide(c, slides[i + 1], 0f, (p - fadeStart) / (1f - fadeStart), d, s, i + 1)
            }
            else -> drawOutro(c, ((t - slidesEnd) / OUTRO_SEC).coerceIn(0f, 1f), slides.first(), d, s)
        }
    }

    private fun ease(x: Float): Float { val v = x.coerceIn(0f, 1f); return 1 - (1 - v) * (1 - v) * (1 - v) }

    private fun text(c: Canvas, str: String, cx: Float, cy: Float, size: Float, color: Int, face: Typeface, maxW: Float, alpha: Int = 255, strike: Boolean = false, shadow: Boolean = false) {
        if (str.isBlank()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; this.alpha = alpha; textSize = size; typeface = face; isStrikeThruText = strike
            if (shadow) setShadowLayer(size * 0.1f, 0f, size * 0.05f, Color.argb((alpha * 0.45f).toInt(), 0, 0, 0))
        }
        val width = min(maxW.toInt(), tp.measureText(str).toInt() + 4).coerceAtLeast(10)
        val lay = StaticLayout.Builder.obtain(str, 0, str.length, tp, width).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3).build()
        c.save(); c.translate(cx - width / 2f, cy - lay.height / 2f); lay.draw(c); c.restore()
    }

    private fun pill(c: Canvas, str: String, cx: Float, cy: Float, size: Float, fill: Int, textColor: Int, alpha: Int = 255) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; textSize = size; typeface = bold; textAlign = Paint.Align.CENTER; this.alpha = alpha }
        val tw = tp.measureText(str)
        val r = RectF(cx - tw / 2 - size * 0.7f, cy - size * 0.95f, cx + tw / 2 + size * 0.7f, cy + size * 0.75f)
        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill; this.alpha = alpha; setShadowLayer(size * 0.3f, 0f, size * 0.12f, Color.argb(alpha / 3, 0, 0, 0)) }
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, fp)
        c.drawText(str, cx, cy + size * 0.3f - size * 0.05f, tp)
    }

    private fun photo(c: Canvas, b: Bitmap, box: RectF, alpha: Int) {
        val scale = min(box.width() / b.width, box.height() / b.height)
        val pw = b.width * scale; val ph = b.height * scale
        val r = RectF(box.centerX() - pw / 2, box.centerY() - ph / 2, box.centerX() + pw / 2, box.centerY() + ph / 2)
        val rad = pw * 0.05f
        val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; this.alpha = alpha / 3; maskFilter = BlurMaskFilter(pw * 0.04f, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(r.left, r.top + ph * 0.02f, r.right, r.bottom + ph * 0.03f), rad, rad, sh)
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) })
        c.drawColor(Color.argb(alpha, 255, 255, 255))
        c.drawBitmap(b, null, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.alpha = alpha })
        c.restore()
    }

    private fun drawIntro(c: Canvas, p: Float, first: Bitmap, d: ReelData, s: ReelStyle) {
        val w = W.toFloat(); val h = H.toFloat()
        val a = (ease(p * 2f) * 255).toInt()
        val scale = 0.6f + 0.4f * ease(p * 1.5f)
        text(c, d.headline.uppercase(), w / 2, h * 0.42f, 96f * scale, Color.WHITE, bold, w * 0.9f, a, shadow = true)
        pill(c, d.price, w / 2, h * 0.56f, 52f, s.accent, s.accentText, (ease((p - 0.3f) * 2f) * 255).toInt())
    }

    private fun drawSlide(c: Canvas, b: Bitmap, p: Float, alpha: Float, d: ReelData, s: ReelStyle, index: Int) {
        val w = W.toFloat(); val h = H.toFloat()
        val a = (alpha * 255).toInt()
        val zoom = 1f + 0.08f * p // gentle Ken Burns zoom
        val bw = w * 0.86f * zoom; val bh = h * 0.5f * zoom
        val cy = h * 0.46f
        photo(c, b, RectF(w / 2 - bw / 2, cy - bh / 2, w / 2 + bw / 2, cy + bh / 2), a)
        text(c, d.title, w / 2, h * 0.11f, 40f, Color.WHITE, bold, w * 0.88f, a, shadow = true)
        val feature = d.features.getOrNull(index)
        if (feature != null) {
            val fa = (ease(p * 3f) * a).toInt()
            pill(c, feature, w / 2, h * 0.775f, 32f, Color.WHITE, Color.parseColor("#111111"), fa)
        }
        // Price strip slides in from the bottom
        val slide = ease(p * 2.5f)
        val py = h * 0.885f + (1 - slide) * 120f
        if (d.was != null) text(c, d.was, w / 2, py - 66f, 34f, Color.WHITE, medium, w, (a * 0.85f).toInt(), strike = true)
        pill(c, d.price, w / 2, py, 58f, s.accent, s.accentText, a)
        text(c, "Cash on Delivery", w / 2, h * 0.955f, 28f, Color.WHITE, medium, w, (a * 0.9f).toInt())
    }

    private fun drawOutro(c: Canvas, p: Float, first: Bitmap, d: ReelData, s: ReelStyle) {
        val w = W.toFloat(); val h = H.toFloat()
        val a = (ease(p * 3f) * 255).toInt()
        val bw = w * 0.6f
        photo(c, first, RectF(w / 2 - bw / 2, h * 0.12f, w / 2 + bw / 2, h * 0.12f + bw), a)
        text(c, d.cta.uppercase(), w / 2, h * 0.6f, 64f, Color.WHITE, bold, w * 0.9f, a, shadow = true)
        val pulse = 1f + 0.04f * kotlin.math.sin(p * 12f)
        pill(c, d.price, w / 2, h * 0.7f, 62f * pulse, s.accent, s.accentText, a)
        text(c, "Cash on Delivery • Delivery all over Pakistan", w / 2, h * 0.79f, 30f, Color.WHITE, medium, w * 0.9f, a)
        if (d.contact.isNotBlank()) {
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, h * 0.86f, 0f, h, Color.argb(0, 0, 0, 0), Color.argb(120, 0, 0, 0), Shader.TileMode.CLAMP) }
            c.drawRect(0f, h * 0.86f, w, h, bar)
            text(c, d.contact, w / 2, h * 0.92f, 40f, Color.WHITE, bold, w * 0.9f, a)
        }
    }

    /** A still preview frame (scaled) for the editor screen. */
    fun preview(t: Float, slides: List<Bitmap>, d: ReelData, s: ReelStyle, scale: Float = 0.4f): Bitmap {
        val b = Bitmap.createBitmap((W * scale).toInt(), (H * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(scale, scale)
        if (slides.isNotEmpty()) drawFrame(c, t, slides, d, s)
        return b
    }
}
