package com.saleone.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.saleone.core.net.HttpClient
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Image helpers sized for low-RAM phones (Redmi 9C): everything is decoded down-sampled. */
const val CANVA_PACKAGE = "com.canva.editor"

class ImageTools(private val context: Context) {

    private val cacheDir: File get() = File(context.cacheDir, "img").apply { mkdirs() }
    val outDir: File get() = File(context.filesDir, "out").apply { mkdirs() }
    private val picksDir: File get() = File(context.filesDir, "picked").apply { mkdirs() }

    private fun hash(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Returns a local file for an image reference (http URL, file:// URI or absolute path). Blocking. */
    fun localFile(ref: String): File? {
        val r = ref.trim()
        if (r.startsWith("file://")) return File(Uri.parse(r).path ?: return null).takeIf { it.exists() }
        if (r.startsWith("/")) return File(r).takeIf { it.exists() }
        if (!r.startsWith("http")) return null
        val f = File(cacheDir, hash(r) + ".img")
        if (f.exists() && f.length() > 0) return f
        return try { HttpClient.downloadTo(r, f); f } catch (e: Exception) { null }
    }

    fun decode(file: File, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (o.outWidth / (sample * 2) >= maxSide || o.outHeight / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val b = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val longest = maxOf(b.width, b.height)
        if (longest <= maxSide) return b
        val s = maxSide.toFloat() / longest
        val out = Bitmap.createScaledBitmap(b, (b.width * s).roundToInt().coerceAtLeast(1), (b.height * s).roundToInt().coerceAtLeast(1), true)
        if (out != b) b.recycle()
        return out
    }

    fun load(ref: String, maxSide: Int): Bitmap? = localFile(ref)?.let { decode(it, maxSide) }

    /** Copies a picked gallery image into app storage; returns a file:// reference. */
    fun importPicked(uri: Uri): String? {
        val f = File(picksDir, UUID.randomUUID().toString() + ".jpg")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(f).use { input.copyTo(it) } } ?: return null
            Uri.fromFile(f).toString()
        } catch (e: Exception) { null }
    }

    // ---------- compositions ----------

    /** Product centred on a square canvas (Marketplace-friendly 1080×1080). */
    fun square(src: Bitmap, bg: Int = Color.WHITE, size: Int = 1080, padding: Float = 0.07f): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bg)
        drawFit(c, src, RectF(size * padding, size * padding, size * (1 - padding), size * (1 - padding)))
        return out
    }

    private fun drawFit(c: Canvas, src: Bitmap, box: RectF) {
        val scale = min(box.width() / src.width, box.height() / src.height)
        val w = src.width * scale; val h = src.height * scale
        val left = box.left + (box.width() - w) / 2f; val top = box.top + (box.height() - h) / 2f
        c.drawBitmap(src, null, RectF(left, top, left + w, top + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    /** Your own small watermark (business name / phone) in the bottom-right corner. */
    fun watermark(src: Bitmap, text: String): Bitmap {
        if (text.isBlank()) return src
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 0, 0, 0); textSize = out.width * 0.032f; typeface = Typeface.DEFAULT_BOLD
        }
        val pad = out.width * 0.025f
        val tw = p.measureText(text)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255) }
        val r = RectF(out.width - tw - pad * 3, out.height - p.textSize - pad * 3, out.width - pad, out.height - pad)
        c.drawRoundRect(r, pad, pad, bg)
        c.drawText(text, r.left + pad, r.bottom - pad * 1.2f, p)
        return out
    }

    /** Sales card: product image + title + price band + contact. */
    fun priceCard(src: Bitmap, title: String, price: String, contact: String, business: String, accent: Int, size: Int = 1080): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val bandH = size * 0.26f
        drawFit(c, src, RectF(size * 0.06f, size * 0.10f, size * 0.94f, size - bandH - size * 0.03f))
        // top business label
        val top = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; textSize = size * 0.04f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(business.take(32), size * 0.06f, size * 0.07f, top)
        // bottom band
        val band = Paint().apply {
            shader = LinearGradient(0f, size - bandH, size.toFloat(), size.toFloat(), darken(accent, 0.35f), accent, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, size - bandH, size.toFloat(), size.toFloat(), band)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size * 0.042f; typeface = Typeface.DEFAULT_BOLD }
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, tp, (size * 0.88f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        c.save(); c.translate(size * 0.06f, size - bandH + size * 0.025f); layout.draw(c); c.restore()
        val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size * 0.075f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText(price, size * 0.06f, size - size * 0.04f, pp)
        if (contact.isNotBlank()) {
            val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size * 0.034f; textAlign = Paint.Align.RIGHT }
            c.drawText(contact, size * 0.94f, size - size * 0.05f, cp)
        }
        return out
    }

    /** 2×2 (or 1×2) collage of up to 4 images on white. */
    fun collage(images: List<Bitmap>, size: Int = 1080): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val gap = size * 0.015f
        val n = images.size.coerceAtMost(4)
        val cells: List<RectF> = when (n) {
            1 -> listOf(RectF(gap, gap, size - gap, size - gap))
            2 -> listOf(RectF(gap, gap, size / 2f - gap / 2, size - gap), RectF(size / 2f + gap / 2, gap, size - gap, size - gap))
            3 -> listOf(
                RectF(gap, gap, size / 2f - gap / 2, size - gap),
                RectF(size / 2f + gap / 2, gap, size - gap, size / 2f - gap / 2),
                RectF(size / 2f + gap / 2, size / 2f + gap / 2, size - gap, size - gap)
            )
            else -> listOf(
                RectF(gap, gap, size / 2f - gap / 2, size / 2f - gap / 2),
                RectF(size / 2f + gap / 2, gap, size - gap, size / 2f - gap / 2),
                RectF(gap, size / 2f + gap / 2, size / 2f - gap / 2, size - gap),
                RectF(size / 2f + gap / 2, size / 2f + gap / 2, size - gap, size - gap)
            )
        }
        val frame = Paint().apply { color = Color.rgb(246, 247, 249) }
        for (i in 0 until n) {
            c.drawRect(cells[i], frame)
            val inner = RectF(cells[i]).apply { inset(size * 0.02f, size * 0.02f) }
            drawFit(c, images[i], inner)
        }
        return out
    }

    /**
     * Cleans a plain / near-uniform photo background (e.g. your own photo on a white sheet) and puts the
     * product on [replaceWith]. Returns null when the background is not uniform enough.
     */
    fun cleanBackground(src: Bitmap, replaceWith: Int = Color.WHITE, tolerance: Int = 40): Bitmap? {
        val w = src.width; val h = src.height
        if (w < 8 || h < 8) return null
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val ref = px[0]
        val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[h * w - 1])
        if (corners.any { dist(it, ref) > tolerance }) return null
        val visited = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        fun push(i: Int) { if (!visited[i] && dist(px[i], ref) <= tolerance) { visited[i] = true; stack[sp++] = i } }
        for (x in 0 until w) { push(x); push((h - 1) * w + x) }
        for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
        var cleared = 0
        while (sp > 0) {
            val i = stack[--sp]
            px[i] = replaceWith
            cleared++
            val x = i % w
            if (x > 0) push(i - 1)
            if (x < w - 1) push(i + 1)
            if (i >= w) push(i - w)
            if (i + w < w * h) push(i + w)
        }
        val ratio = cleared.toFloat() / (w * h)
        if (ratio < 0.05f || ratio > 0.95f) return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun dist(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    private fun darken(color: Int, f: Float): Int =
        Color.rgb((Color.red(color) * (1 - f)).toInt(), (Color.green(color) * (1 - f)).toInt(), (Color.blue(color) * (1 - f)).toInt())

    // ---------- studio helpers ----------

    fun rotate(src: Bitmap, degrees: Float): Bitmap {
        val m = android.graphics.Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun flip(src: Bitmap): Bitmap {
        val m = android.graphics.Matrix().apply { postScale(-1f, 1f, src.width / 2f, src.height / 2f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Crop with a rectangle in 0..1 fractions of the image. */
    fun crop(src: Bitmap, l: Float, t: Float, r: Float, b: Float): Bitmap {
        val x = (l.coerceIn(0f, 1f) * src.width).toInt()
        val y = (t.coerceIn(0f, 1f) * src.height).toInt()
        val w = ((r - l).coerceIn(0.02f, 1f) * src.width).toInt().coerceAtMost(src.width - x).coerceAtLeast(1)
        val h = ((b - t).coerceIn(0.02f, 1f) * src.height).toInt().coerceAtMost(src.height - y).coerceAtLeast(1)
        return Bitmap.createBitmap(src, x, y, w, h)
    }

    /**
     * Places a transparent cut-out product on a studio background (square 1080) with a soft floor
     * shadow. [bg] null = keep transparent; [bg2] non-null = vertical gradient bg → bg2.
     */
    fun studio(cutout: Bitmap, bg: Int?, bg2: Int? = null, shadow: Boolean = true, size: Int = 1080): Bitmap {
        // trim transparent borders so the product is centred
        val trimmed = trimTransparent(cutout)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (bg != null) {
            if (bg2 != null) {
                val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, size.toFloat(), bg, bg2, Shader.TileMode.CLAMP) }
                c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
            } else c.drawColor(bg)
        }
        val box = RectF(size * 0.1f, size * 0.08f, size * 0.9f, size * 0.86f)
        val scale = min(box.width() / trimmed.width, box.height() / trimmed.height)
        val w = trimmed.width * scale; val h = trimmed.height * scale
        val left = box.left + (box.width() - w) / 2f
        val top = box.bottom - h
        if (shadow && bg != null) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(70, 0, 0, 0)
                maskFilter = android.graphics.BlurMaskFilter(size * 0.03f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            c.drawOval(RectF(left + w * 0.12f, box.bottom - size * 0.025f, left + w * 0.88f, box.bottom + size * 0.03f), sp)
        }
        c.drawBitmap(trimmed, null, RectF(left, top, left + w, top + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (trimmed !== cutout) trimmed.recycle()
        return out
    }

    private fun trimTransparent(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) > 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return b
        return Bitmap.createBitmap(b, minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    fun savePng(bmp: Bitmap, name: String): File {
        val f = File(outDir, name.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    // ---------- saving & sharing ----------

    fun saveJpeg(bmp: Bitmap, name: String): File {
        val f = File(outDir, name.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f
    }

    /** Saves into Pictures/SaleOne so the Facebook / WhatsApp photo picker can see it. */
    fun toGallery(file: File, folder: String = "SaleOne"): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, if (file.extension.equals("png", true)) "image/png" else "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + folder)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    fun shareUri(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)

    fun shareIntent(files: List<File>, mime: String, text: String? = null): Intent {
        val uris = ArrayList(files.map { shareUri(it) })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
        else Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
        i.type = mime
        if (text != null) i.putExtra(Intent.EXTRA_TEXT, text)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Opens an image directly in the Canva app for further editing.
     * Returns false when Canva is not installed (caller can open the Play Store).
     */
    fun openInCanva(file: File): Boolean {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (file.extension.equals("png", true)) "image/png" else "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, shareUri(file))
            setPackage(CANVA_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try { context.startActivity(send); true } catch (e: android.content.ActivityNotFoundException) { false }
    }

    fun canvaStoreIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$CANVA_PACKAGE"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Saves a video into Movies/SaleOne so Facebook / WhatsApp can pick it. */
    fun videoToGallery(file: File, folder: String = "SaleOne"): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/" + folder)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear(); values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    /** Only old catalogue PDFs are temporary — studio images are product images and must stay. */
    fun cleanupTemp() {
        outDir.listFiles()?.forEach { f ->
            if (f.extension.equals("pdf", true) && System.currentTimeMillis() - f.lastModified() > 7L * 24 * 3600 * 1000) f.delete()
        }
    }

    /** All images the app created or imported (studio, posters, cards, collages, gallery picks), newest first. */
    fun allSavedImages(): List<File> =
        ((outDir.listFiles()?.toList() ?: emptyList()) + (picksDir.listFiles()?.toList() ?: emptyList()))
            .filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
            .sortedByDescending { it.lastModified() }
}
