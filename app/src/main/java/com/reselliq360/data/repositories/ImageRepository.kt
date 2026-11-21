package com.reselliq360.data.repositories

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.reselliq360.ResellApp
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.core.network.HttpClient
import com.reselliq360.core.storage.ImageKind
import com.reselliq360.core.storage.ImageStorage
import com.reselliq360.core.storage.OutputFormat
import com.reselliq360.data.entities.ProductImageEntity
import com.reselliq360.domain.calculators.ImageHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

sealed class ImageEdit {
    data class Rotate(val degrees: Float) : ImageEdit()
    data class CropAspect(val w: Int, val h: Int, val offsetX: Float = 0f, val offsetY: Float = 0f) : ImageEdit()
    data class CropInsets(val left: Float, val top: Float, val right: Float, val bottom: Float) : ImageEdit()
    data class Resize(val maxSide: Int) : ImageEdit()
    data class Compress(val quality: Int) : ImageEdit()
    data class Convert(val format: OutputFormat) : ImageEdit()
    /** Uniform background -> white/transparent. Only where technically supported. */
    data class RemoveBackground(val transparent: Boolean) : ImageEdit()
    /** New independent composition: product centred on a fresh background colour. */
    data class NewBackground(val color: Int) : ImageEdit()
}

class ImageRepository(
    private val context: Context,
    private val db: AppDatabase,
    val storage: ImageStorage
) {
    private val images = db.imageDao()
    private val products = db.productDao()
    private val brands = db.brandDao()

    fun observe(productId: Long) = images.observeForProduct(productId)

    private suspend fun brandFor(productId: Long): Pair<String?, String> {
        val p = products.get(productId)
        val brand = p?.brandId?.let { brands.get(it)?.name }
        return brand to (p?.code ?: "product_$productId")
    }

    fun enqueueDownloads() {
        val req = OneTimeWorkRequestBuilder<ImageDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("image-downloads", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    /** Downloads selected pending images. Returns number still failing (worker retries those). */
    suspend fun downloadPending(): Int = withContext(Dispatchers.IO) {
        var failures = 0
        for (img in images.pendingDownloads()) {
            val (brand, code) = brandFor(img.productId)
            val ext = img.sourceUrl.substringAfterLast('.', "jpg").substringBefore('?').lowercase().let { if (it in setOf("jpg", "jpeg", "png", "webp")) it else "jpg" }
            val target = storage.newFile(brand, ImageKind.ORIGINAL, code, ext)
            try {
                HttpClient.downloadTo(img.sourceUrl, target)
                val info = storage.readInfo(target)
                if (info.width <= 0) { target.delete(); throw java.io.IOException("Downloaded file is not a valid image") }
                val thumb = storage.makeThumbnail(target, storage.newFile(brand, ImageKind.THUMB, code, "jpg"))
                images.update(img.copy(originalPath = target.absolutePath, thumbPath = thumb?.absolutePath, width = info.width, height = info.height,
                    sizeBytes = info.sizeBytes, mime = info.mime, dHash = info.dHash, downloadState = "DOWNLOADED", error = ""))
            } catch (e: Exception) {
                failures++
                images.update(img.copy(downloadState = "FAILED", error = e.message ?: "Download failed"))
            }
        }
        failures
    }

    suspend fun addFromUri(productId: Long, uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val (brand, code) = brandFor(productId)
            val f = storage.importFromUri(uri, brand, code) ?: error("Could not read the selected image")
            val info = storage.readInfo(f)
            if (info.width <= 0) { f.delete(); error("The selected file is not a supported image") }
            val thumb = storage.makeThumbnail(f, storage.newFile(brand, ImageKind.THUMB, code, "jpg"))
            images.insert(ProductImageEntity(productId = productId, originalPath = f.absolutePath, thumbPath = thumb?.absolutePath,
                width = info.width, height = info.height, sizeBytes = info.sizeBytes, mime = info.mime, dHash = info.dHash,
                downloadState = "LOCAL", sortOrder = images.maxSort(productId) + 1))
        }
    }

    suspend fun addUrls(productId: Long, urls: List<String>) {
        var order = images.maxSort(productId) + 1
        for (u in urls) {
            if (images.countByUrl(productId, u) == 0) images.insert(ProductImageEntity(productId = productId, sourceUrl = u, sortOrder = order++))
        }
        enqueueDownloads()
    }

    suspend fun retryFailed(img: ProductImageEntity) { images.update(img.copy(downloadState = "PENDING", error = "")); enqueueDownloads() }

    suspend fun setSelected(img: ProductImageEntity, selected: Boolean) = images.update(img.copy(isSelected = selected))
    suspend fun setWatermark(img: ProductImageEntity, flag: Boolean) = images.update(img.copy(hasWatermark = flag))
    suspend fun moveFirst(img: ProductImageEntity) {
        val all = images.forProduct(img.productId)
        all.forEachIndexed { i, it -> images.update(it.copy(sortOrder = if (it.id == img.id) 0 else i + 1)) }
    }

    /** Applies an edit to the current working version (edited if present, else original). Original is never modified. */
    suspend fun applyEdit(imageId: Long, edit: ImageEdit): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val img = images.get(imageId) ?: error("Image not found")
            val srcPath = img.editedPath ?: img.originalPath ?: error("Image is not downloaded yet")
            val (brand, code) = brandFor(img.productId)
            var bmp: Bitmap = storage.decode(File(srcPath)) ?: error("Could not open image")
            var format = when (File(srcPath).extension.lowercase()) { "png" -> OutputFormat.PNG; "webp" -> OutputFormat.WEBP; else -> OutputFormat.JPEG }
            var quality = 92
            var message = "Saved edited version"
            when (edit) {
                is ImageEdit.Rotate -> bmp = storage.rotate(bmp, edit.degrees)
                is ImageEdit.CropAspect -> bmp = storage.cropToAspect(bmp, edit.w, edit.h, edit.offsetX, edit.offsetY)
                is ImageEdit.CropInsets -> bmp = storage.cropInsets(bmp, edit.left, edit.top, edit.right, edit.bottom)
                is ImageEdit.Resize -> bmp = storage.resizeLongest(bmp, edit.maxSide)
                is ImageEdit.Compress -> { quality = edit.quality; if (format == OutputFormat.PNG) format = OutputFormat.JPEG }
                is ImageEdit.Convert -> format = edit.format
                is ImageEdit.RemoveBackground -> {
                    val out = storage.removeUniformBackground(bmp, replaceWith = if (edit.transparent) null else Color.WHITE)
                    if (out == null) { bmp.recycle(); error("Background removal is not supported for this image (background is not plain enough). Try 'New background' instead.") }
                    bmp.recycle(); bmp = out
                    if (edit.transparent) format = OutputFormat.PNG
                    message = "Background cleaned"
                }
                is ImageEdit.NewBackground -> { bmp = storage.composeOnBackground(bmp, edit.color); message = "New composition created" }
            }
            val target = storage.newFile(brand, ImageKind.EDITED, code, format.ext)
            storage.save(bmp, target, format, quality)
            bmp.recycle()
            // Keep only one edited working copy per image (original stays untouched).
            img.editedPath?.let { old -> if (old != target.absolutePath) File(old).delete() }
            val info = storage.readInfo(target)
            images.update(img.copy(editedPath = target.absolutePath, width = info.width, height = info.height, sizeBytes = info.sizeBytes, mime = info.mime))
            "$message (${info.width}×${info.height}, ${info.sizeBytes / 1024} KB)"
        }
    }

    suspend fun resetEdits(imageId: Long) {
        val img = images.get(imageId) ?: return
        img.editedPath?.let { File(it).delete() }
        val info = img.originalPath?.let { storage.readInfo(File(it)) }
        images.update(img.copy(editedPath = null, width = info?.width ?: img.width, height = info?.height ?: img.height, sizeBytes = info?.sizeBytes ?: img.sizeBytes))
    }

    /** Marketplace version: longest side 1080px, JPEG ~85% — good for Facebook and light on data. */
    suspend fun makeMarketplace(imageId: Long): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val img = images.get(imageId) ?: error("Image not found")
            val src = img.editedPath ?: img.originalPath ?: error("Image is not downloaded yet")
            val (brand, code) = brandFor(img.productId)
            var bmp = storage.decode(File(src), 1080) ?: error("Could not open image")
            bmp = storage.resizeLongest(bmp, 1080)
            val target = storage.newFile(brand, ImageKind.MARKETPLACE, code, "jpg")
            storage.save(bmp, target, OutputFormat.JPEG, 85)
            bmp.recycle()
            img.marketplacePath?.let { if (it != target.absolutePath) File(it).delete() }
            images.update(img.copy(marketplacePath = target.absolutePath))
            target
        }
    }

    suspend fun prepareMarketplaceForProduct(productId: Long): List<File> {
        val out = mutableListOf<File>()
        for (img in images.forProduct(productId).filter { it.isSelected && (it.originalPath != null) }) {
            val existing = img.marketplacePath?.let { File(it) }?.takeIf { it.exists() }
            if (existing != null) out += existing else makeMarketplace(img.id).getOrNull()?.let { out += it }
        }
        return out
    }

    suspend fun exportToGallery(productId: Long): Int = withContext(Dispatchers.IO) {
        val (brand, _) = brandFor(productId)
        prepareMarketplaceForProduct(productId).count { storage.exportToGallery(it, brand) != null }
    }

    /** Deletes the record and its files. UI must confirm first (originals are never deleted silently). */
    suspend fun delete(img: ProductImageEntity) {
        listOfNotNull(img.originalPath, img.editedPath, img.marketplacePath, img.thumbPath).forEach { File(it).delete() }
        images.delete(img)
    }

    /** Returns groups of duplicate image ids (by perceptual hash) for a product. */
    suspend fun findDuplicates(productId: Long): List<List<ProductImageEntity>> {
        val list = images.forProduct(productId).filter { it.dHash != 0L }
        val used = mutableSetOf<Long>()
        val groups = mutableListOf<List<ProductImageEntity>>()
        for (a in list) {
            if (a.id in used) continue
            val g = list.filter { b -> b.id !in used && ImageHash.isDuplicate(a.dHash, b.dHash) }
            if (g.size > 1) { groups += g; used += g.map { it.id } }
        }
        return groups
    }

    // ---------------- Storage cleanup ----------------
    data class StorageReport(val totalBytes: Long, val byBrand: List<Pair<String, Long>>, val cacheBytes: Long, val orphanFiles: List<File>)

    suspend fun storageReport(): StorageReport = withContext(Dispatchers.IO) {
        val known = images.all().flatMap { listOfNotNull(it.originalPath, it.editedPath, it.marketplacePath, it.thumbPath) }.toSet()
        val files = storage.allFiles()
        val orphans = files.filter { it.absolutePath !in known && !it.name.endsWith(".part") }
        val cache = files.filter { it.parentFile?.name == ImageKind.MARKETPLACE.folder || it.parentFile?.name == ImageKind.THUMB.folder }.sumOf { it.length() }
        StorageReport(storage.folderSize(), storage.sizeByBrand(), cache, orphans)
    }

    /** Removes regenerable files only (marketplace copies). Thumbnails are regenerated lazily. */
    suspend fun clearMarketplaceCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        for (img in images.all()) {
            img.marketplacePath?.let { p -> val f = File(p); freed += f.length(); f.delete(); images.update(img.copy(marketplacePath = null)) }
        }
        freed
    }

    suspend fun deleteOrphans(files: List<File>): Long = withContext(Dispatchers.IO) {
        files.sumOf { f -> val l = f.length(); if (f.delete()) l else 0L }
    }
}

class ImageDownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ResellApp
        val failures = app.container.images.downloadPending()
        return if (failures > 0 && runAttemptCount < 3) Result.retry() else Result.success()
    }
}
