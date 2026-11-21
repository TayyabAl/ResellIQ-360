package com.reselliq360.core.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.reselliq360.core.common.Names
import com.reselliq360.domain.calculators.ImageHash
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ImageKind(val folder: String) { ORIGINAL("Original"), EDITED("Edited"), MARKETPLACE("Marketplace"), THUMB("Thumbs") }

enum class OutputFormat(val ext: String, val mime: String, val compress: Bitmap.CompressFormat) {
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG),
    PNG("png", "image/png", Bitmap.CompressFormat.PNG),
    @Suppress("DEPRECATION")
    WEBP("webp", "image/webp", Bitmap.CompressFormat.WEBP)
}

data class ImageInfo(val width: Int, val height: Int, val sizeBytes: Long, val mime: String, val dHash: Long)

/**
 * App-specific storage (no storage permission needed):
 *   Android/data/com.reselliq360/files/ResellIQ360/Products/<Brand>/<Original|Edited|Marketplace>/<productCode>_<n>.jpg
 * Full-resolution images are files; the database only keeps paths + metadata.
 */
class ImageStorage(private val context: Context) {

    val root: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "ResellIQ360").also { it.mkdirs() }

    fun ensureBaseFolders() {
        listOf("Products/Generic", "Products/Other", "Listings", "Reports", "Backups").forEach { File(root, it).mkdirs() }
    }

    fun brandDir(brand: String?): File = File(root, "Products/" + Names.sanitizeFolder(brand, "Other"))

    fun dir(brand: String?, kind: ImageKind): File = File(brandDir(brand), kind.folder).also { it.mkdirs() }

    fun reportsDir(): File = File(root, "Reports").also { it.mkdirs() }
    fun backupsDir(): File = File(root, "Backups").also { it.mkdirs() }

    fun newFile(brand: String?, kind: ImageKind, productCode: String, ext: String = "jpg"): File {
        val d = dir(brand, kind)
        val base = Names.sanitizeFolder(productCode, "product")
        var n = 1
        var f: File
        do {
            f = File(d, "${base}_${n}.$ext"); n++
        } while (f.exists() || File(d, f.name + ".part").exists())
        return f
    }

    /** Moves all files of a product to a new brand folder (after brand correction). Returns old->new path map. */
    fun relocate(paths: List<String>, newBrand: String?): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (p in paths) {
            val f = File(p)
            if (!f.exists()) continue
            val kindFolder = f.parentFile?.name ?: continue
            val kind = ImageKind.entries.firstOrNull { it.folder == kindFolder } ?: continue
            val target = File(dir(newBrand, kind), f.name)
            if (target.absolutePath == f.absolutePath) continue
            if (f.renameTo(target) || (runCatching { f.copyTo(target, overwrite = true); f.delete() }.isSuccess)) {
                result[p] = target.absolutePath
            }
        }
        return result
    }

    fun folderSize(dir: File = root): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun sizeByBrand(): List<Pair<String, Long>> =
        File(root, "Products").listFiles()?.filter { it.isDirectory }?.map { it.name to folderSize(it) }?.sortedByDescending { it.second }.orEmpty()

    fun allFiles(): List<File> = File(root, "Products").walkTopDown().filter { it.isFile }.toList()

    // ---------- Bitmap helpers (memory-safe for 3GB devices) ----------

    fun readInfo(file: File): ImageInfo {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val hash = runCatching { computeDHash(file) }.getOrDefault(0L)
        return ImageInfo(opts.outWidth.coerceAtLeast(0), opts.outHeight.coerceAtLeast(0), file.length(), opts.outMimeType ?: "", hash)
    }

    /** Decodes with inSampleSize so the longest side is <= maxSide, and applies EXIF rotation. */
    fun decode(file: File, maxSide: Int = 2048): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val longest = max(bmp.width, bmp.height)
        if (longest > maxSide) {
            val scale = maxSide.toFloat() / longest
            val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).roundToInt(), (bmp.height * scale).roundToInt(), true)
            if (scaled != bmp) bmp.recycle()
            bmp = scaled
        }
        val rotation = runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        return if (rotation != 0f) rotate(bmp, rotation) else bmp
    }

    fun save(bmp: Bitmap, file: File, format: OutputFormat = OutputFormat.JPEG, quality: Int = 90): File {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            val toWrite = if (format == OutputFormat.JPEG && bmp.hasAlpha()) flattenOnColor(bmp, Color.WHITE) else bmp
            toWrite.compress(format.compress, quality.coerceIn(10, 100), out)
            if (toWrite !== bmp) toWrite.recycle()
        }
        if (file.exists()) file.delete()
        tmp.renameTo(file)
        return file
    }

    fun rotate(src: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out != src) src.recycle()
        return out
    }

    /** Center-crop to aspect ratio w:h. [offsetX]/[offsetY] in -1..1 move the crop window. */
    fun cropToAspect(src: Bitmap, aw: Int, ah: Int, offsetX: Float = 0f, offsetY: Float = 0f): Bitmap {
        val targetRatio = aw.toFloat() / ah
        val srcRatio = src.width.toFloat() / src.height
        val (cw, ch) = if (srcRatio > targetRatio) ((src.height * targetRatio).roundToInt() to src.height) else (src.width to (src.width / targetRatio).roundToInt())
        val maxX = src.width - cw; val maxY = src.height - ch
        val x = ((maxX / 2f) * (1 + offsetX.coerceIn(-1f, 1f))).roundToInt().coerceIn(0, maxX)
        val y = ((maxY / 2f) * (1 + offsetY.coerceIn(-1f, 1f))).roundToInt().coerceIn(0, maxY)
        val out = Bitmap.createBitmap(src, x, y, cw.coerceAtLeast(1), ch.coerceAtLeast(1))
        if (out != src) src.recycle()
        return out
    }

    /** Crop by insets as fractions (0..0.45) of each side. */
    fun cropInsets(src: Bitmap, left: Float, top: Float, right: Float, bottom: Float): Bitmap {
        val l = (src.width * left.coerceIn(0f, 0.45f)).roundToInt()
        val t = (src.height * top.coerceIn(0f, 0.45f)).roundToInt()
        val r = (src.width * right.coerceIn(0f, 0.45f)).roundToInt()
        val b = (src.height * bottom.coerceIn(0f, 0.45f)).roundToInt()
        val w = (src.width - l - r).coerceAtLeast(1); val h = (src.height - t - b).coerceAtLeast(1)
        val out = Bitmap.createBitmap(src, l, t, w, h)
        if (out != src) src.recycle()
        return out
    }

    fun resizeLongest(src: Bitmap, maxSide: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxSide) return src
        val s = maxSide.toFloat() / longest
        val out = Bitmap.createScaledBitmap(src, (src.width * s).roundToInt().coerceAtLeast(1), (src.height * s).roundToInt().coerceAtLeast(1), true)
        if (out != src) src.recycle()
        return out
    }

    /** Places the image centred on a square canvas of [bgColor] with padding — a new product composition. */
    fun composeOnBackground(src: Bitmap, bgColor: Int, size: Int = 1080, paddingFraction: Float = 0.08f): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bgColor)
        val avail = size * (1 - 2 * paddingFraction)
        val scale = min(avail / src.width, avail / src.height)
        val w = src.width * scale; val h = src.height * scale
        val left = (size - w) / 2f; val top = (size - h) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(src, null, android.graphics.RectF(left, top, left + w, top + h), paint)
        src.recycle()
        return out
    }

    /**
     * Simple background removal for product photos on a plain (near-uniform) background:
     * flood-fills from the borders over pixels close to the corner colour and makes them transparent
     * (or [replaceWith] colour). Returns null when the background is not uniform enough — in that case
     * the feature is reported as "not supported for this image" rather than producing a bad result.
     * It never touches the product itself, logos or brand marks.
     */
    fun removeUniformBackground(src: Bitmap, tolerance: Int = 38, replaceWith: Int? = null): Bitmap? {
        val w = src.width; val h = src.height
        if (w < 8 || h < 8) return null
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[h * w - 1])
        val ref = corners[0]
        if (corners.any { colorDistance(it, ref) > tolerance }) return null
        val visited = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        fun push(i: Int) { if (!visited[i] && colorDistance(px[i], ref) <= tolerance) { visited[i] = true; stack[sp++] = i } }
        for (x in 0 until w) { push(x); push((h - 1) * w + x) }
        for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
        var cleared = 0
        while (sp > 0) {
            val i = stack[--sp]
            px[i] = replaceWith ?: Color.TRANSPARENT
            cleared++
            val x = i % w; val y = i / w
            if (x > 0) push(i - 1)
            if (x < w - 1) push(i + 1)
            if (y > 0) push(i - w)
            if (y < h - 1) push(i + w)
        }
        val ratio = cleared.toFloat() / (w * h)
        if (ratio < 0.05f || ratio > 0.95f) return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun colorDistance(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    private fun flattenOnColor(src: Bitmap, color: Int): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(color); c.drawBitmap(src, 0f, 0f, null)
        return out
    }

    fun makeThumbnail(source: File, target: File, size: Int = 320): File? {
        val bmp = decode(source, size) ?: return null
        save(bmp, target, OutputFormat.JPEG, 80)
        bmp.recycle()
        return target
    }

    fun computeDHash(file: File): Long {
        val bmp = decode(file, 256) ?: return 0L
        val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
        val gray = IntArray(72)
        for (y in 0 until 8) for (x in 0 until 9) {
            val c = small.getPixel(x, y)
            gray[y * 9 + x] = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        }
        if (small != bmp) small.recycle()
        bmp.recycle()
        return ImageHash.dHash(gray)
    }

    /** Copies a file into the shared Pictures/ResellIQ360/<Brand> gallery (so Facebook's picker can see it). */
    fun exportToGallery(file: File, brand: String?): Uri? {
        val resolver = context.contentResolver
        val mime = when (file.extension.lowercase()) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ResellIQ360/" + Names.sanitizeFolder(brand, "Other"))
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    /** Imports an image the user picked from their gallery into the product's Original folder. */
    fun importFromUri(uri: Uri, brand: String?, productCode: String): File? {
        val target = newFile(brand, ImageKind.ORIGINAL, productCode, "jpg")
        context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } ?: return null
        return target
    }
}
