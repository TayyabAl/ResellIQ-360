package com.reselliq360.features.images

import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.reselliq360.AppContainer
import com.reselliq360.core.storage.OutputFormat
import com.reselliq360.data.entities.ProductImageEntity
import com.reselliq360.data.repositories.ImageEdit
import com.reselliq360.data.repositories.ImageRepository
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ImageStudioViewModel(private val c: AppContainer, val productId: Long) : ViewModel() {
    val images = c.images.observe(productId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products = c.products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var selectedId by mutableStateOf<Long?>(null)
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var duplicates by mutableStateOf<List<List<ProductImageEntity>>>(emptyList())
        private set
    var storage by mutableStateOf<ImageRepository.StorageReport?>(null)
        private set
    /** Bumped after every edit so Coil reloads the same path. */
    var version by mutableIntStateOf(0)
        private set

    private fun run(block: suspend () -> String?) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            message = runCatching { block() }.getOrElse { it.message }
            busy = false; version++
        }
    }

    fun edit(e: ImageEdit) { val id = selectedId ?: return; run { c.images.applyEdit(id, e).getOrElse { throw it } } }
    fun reset() { val id = selectedId ?: return; run { c.images.resetEdits(id); "Restored original" } }
    fun marketplace() { val id = selectedId ?: return; run { c.images.makeMarketplace(id).getOrElse { throw it }; "Marketplace version saved (1080px)" } }
    fun addFromUri(uris: List<Uri>) = run { uris.forEach { u -> c.images.addFromUri(productId, u).getOrElse { throw it } }; "${uris.size} image(s) added" }
    fun toggleSelected(i: ProductImageEntity) { viewModelScope.launch { c.images.setSelected(i, !i.isSelected) } }
    fun toggleWatermark(i: ProductImageEntity) { viewModelScope.launch { c.images.setWatermark(i, !i.hasWatermark) } }
    fun cover(i: ProductImageEntity) { viewModelScope.launch { c.images.moveFirst(i) } }
    fun retry(i: ProductImageEntity) { viewModelScope.launch { c.images.retryFailed(i); message = "Download queued" } }
    fun delete(i: ProductImageEntity) { viewModelScope.launch { c.images.delete(i); if (selectedId == i.id) selectedId = null } }
    fun findDuplicates() = run { duplicates = c.images.findDuplicates(productId); if (duplicates.isEmpty()) "No duplicate images found" else "${duplicates.size} duplicate group(s) found" }
    fun exportGallery() = run { val n = c.images.exportToGallery(productId); "$n image(s) saved to Pictures/ResellIQ360" }
    fun loadStorage() { viewModelScope.launch { storage = c.images.storageReport() } }
    fun clearCache() = run { val f = c.images.clearMarketplaceCache(); storage = c.images.storageReport(); "Freed ${f / 1024} KB" }
    fun deleteOrphans() = run { val r = storage ?: c.images.storageReport(); val f = c.images.deleteOrphans(r.orphanFiles); storage = c.images.storageReport(); "Freed ${f / 1024} KB" }
    suspend fun marketplaceFiles(): List<File> = c.images.prepareMarketplaceForProduct(productId)
}

@Composable
fun ImageStudioScreen(nav: NavController, productId: Long) {
    if (productId == 0L) { ProductPicker(nav); return }
    val vm = appViewModel(key = "images$productId") { ImageStudioViewModel(it, productId) }
    val images by vm.images.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<ProductImageEntity?>(null) }
    var showStorage by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> if (uris.isNotEmpty()) vm.addFromUri(uris) }

    confirmDelete?.let { img ->
        ConfirmDialog("Delete image?", "This deletes the original, edited and marketplace files of this image. This cannot be undone.", "Delete", true,
            onConfirm = { vm.delete(img) }, onDismiss = { confirmDelete = null })
    }

    val selected = images.firstOrNull { it.id == vm.selectedId }

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text("Add from gallery") }
            OutlinedButton(onClick = vm::findDuplicates, Modifier.weight(1f)) { Text("Find duplicates") }
        }
        if (images.isEmpty()) EmptyState("No images", "Select images during import, or add your own photos from the gallery.")

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            images.forEach { img ->
                val path = img.editedPath ?: img.thumbPath ?: img.originalPath
                val isSel = img.id == vm.selectedId
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(92.dp)) {
                    Box(
                        Modifier.size(88.dp).clip(RoundedCornerShape(10.dp))
                            .border(BorderStroke(if (isSel) 3.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                            .clickable { vm.selectedId = img.id }
                    ) {
                        when {
                            path != null -> AsyncImage(ImageRequest.Builder(ctx).data(File(path)).memoryCacheKey(path + vm.version).build(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            img.downloadState == "FAILED" -> Text("Failed", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.error)
                            else -> CircularProgressIndicator(Modifier.size(24.dp).align(Alignment.Center), strokeWidth = 2.dp)
                        }
                        if (!img.isSelected) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
                        if (img.hasWatermark) Text("WM", Modifier.align(Alignment.TopStart).background(MaterialTheme.colorScheme.error).padding(2.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Text(if (img.isSelected) "Selected" else "Excluded", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (vm.duplicates.isNotEmpty()) SectionCard("Duplicates") {
            vm.duplicates.forEachIndexed { i, g -> Text("Group ${i + 1}: ${g.size} similar images (keep one, delete others manually)", style = MaterialTheme.typography.bodySmall) }
        }

        if (selected != null) {
            SectionCard("Selected image") {
                val path = selected.editedPath ?: selected.originalPath
                if (path != null) {
                    AsyncImage(ImageRequest.Builder(ctx).data(File(path)).memoryCacheKey(path + vm.version).build(), null,
                        Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Fit)
                    Text("${selected.width}×${selected.height} · ${selected.sizeBytes / 1024} KB · ${if (selected.editedPath != null) "edited" else "original"}", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(if (selected.downloadState == "FAILED") "Download failed: ${selected.error}" else "Downloading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (selected.downloadState == "FAILED") OutlinedButton(onClick = { vm.retry(selected) }) { Text("Retry download") }
                    Text(selected.sourceUrl, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row {
                    TextButton(onClick = { vm.toggleSelected(selected) }) { Text(if (selected.isSelected) "Exclude" else "Include") }
                    TextButton(onClick = { vm.cover(selected) }) { Text("Make cover") }
                    TextButton(onClick = { confirmDelete = selected }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = selected.hasWatermark, onCheckedChange = { vm.toggleWatermark(selected) })
                    Text("This image has a supplier watermark")
                }
            }
            if (selected.hasWatermark) WatermarkPolicy(onNewBackground = { vm.edit(ImageEdit.NewBackground(AColor.WHITE)) }, onOtherImage = { vm.selectedId = null }, ctx = ctx)

            if (path(selected) != null) {
                SectionCard("Edit (original is always kept)") {
                    if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Rotate", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Rotate(-90f)) }) { Text("⟲ 90°") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Rotate(90f)) }) { Text("⟳ 90°") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Rotate(180f)) }) { Text("180°") }
                    }
                    Text("Crop", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.edit(ImageEdit.CropAspect(1, 1)) }) { Text("1:1") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.CropAspect(4, 5)) }) { Text("4:5") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.CropAspect(16, 9)) }) { Text("16:9") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.CropInsets(0.05f, 0.05f, 0.05f, 0.05f)) }) { Text("Trim 5%") }
                    }
                    InsetCrop { l, t, r, b -> vm.edit(ImageEdit.CropInsets(l, t, r, b)) }
                    Text("Resize & compress", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Resize(1080)) }) { Text("1080px") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Resize(800)) }) { Text("800px") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Compress(75)) }) { Text("Compress 75%") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.Compress(60)) }) { Text("Compress 60%") }
                    }
                    Text("Convert format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutputFormat.entries.forEach { f -> OutlinedButton(onClick = { vm.edit(ImageEdit.Convert(f)) }) { Text(f.ext.uppercase()) } }
                    }
                    Text("Background", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { vm.edit(ImageEdit.RemoveBackground(false)) }) { Text("Clean → white") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.RemoveBackground(true)) }) { Text("Transparent PNG") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.NewBackground(AColor.WHITE)) }) { Text("On white") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.NewBackground(AColor.rgb(240, 240, 240))) }) { Text("On light grey") }
                        OutlinedButton(onClick = { vm.edit(ImageEdit.NewBackground(AColor.rgb(30, 32, 36))) }) { Text("On charcoal") }
                    }
                    Text("Background removal works on plain-background photos only. Brand logos and product markings are never removed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = vm::marketplace, Modifier.weight(1f)) { Text("Make marketplace copy") }
                        OutlinedButton(onClick = vm::reset, Modifier.weight(1f)) { Text("Reset to original") }
                    }
                }
            }
        }

        SectionCard("Use for Facebook Marketplace") {
            Text("Creates 1080px copies of selected images. Save them to your gallery, then pick them in Facebook's listing form.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::exportGallery, Modifier.weight(1f)) { Text("Save to gallery") }
                OutlinedButton(onClick = {
                    scope.launch {
                        val files = vm.marketplaceFiles()
                        if (files.isEmpty()) { ctx.toast("No downloaded images selected"); return@launch }
                        val uris = ArrayList(files.map { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", it) })
                        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                            type = "image/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(send, "Share images"))
                    }
                }, Modifier.weight(1f)) { Text("Share images") }
            }
            TextButton(onClick = { nav.navigate(Routes.listing(productId)) }) { Text("Go to Listing Studio") }
        }

        SectionCard("Storage", action = { TextButton(onClick = { showStorage = !showStorage; if (showStorage) vm.loadStorage() }) { Text(if (showStorage) "Hide" else "Show") } }) {
            val r = vm.storage
            if (showStorage && r != null) {
                KeyValue("Total used", "${r.totalBytes / 1024 / 1024} MB")
                r.byBrand.take(8).forEach { (b, size) -> KeyValue(b, "${size / 1024} KB") }
                KeyValue("Regenerable copies", "${r.cacheBytes / 1024} KB")
                KeyValue("Untracked files", r.orphanFiles.size.toString())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::clearCache, Modifier.weight(1f)) { Text("Clear copies") }
                    OutlinedButton(onClick = vm::deleteOrphans, Modifier.weight(1f), enabled = r.orphanFiles.isNotEmpty()) { Text("Delete untracked") }
                }
                Text("Originals are never deleted by cleanup.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun path(i: ProductImageEntity) = i.editedPath ?: i.originalPath

@Composable
private fun InsetCrop(onApply: (Float, Float, Float, Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var l by remember { mutableFloatStateOf(0f) }
    var t by remember { mutableFloatStateOf(0f) }
    var r by remember { mutableFloatStateOf(0f) }
    var b by remember { mutableFloatStateOf(0f) }
    TextButton(onClick = { open = !open }) { Text(if (open) "Hide custom crop" else "Custom crop…") }
    if (open) {
        listOf("Left" to l, "Top" to t, "Right" to r, "Bottom" to b).forEachIndexed { idx, (label, v) ->
            Text("$label: ${(v * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
            Slider(value = v, onValueChange = { nv -> when (idx) { 0 -> { l = nv }; 1 -> { t = nv }; 2 -> { r = nv }; else -> { b = nv } } }, valueRange = 0f..0.45f)
        }
        Button(onClick = { onApply(l, t, r, b); l = 0f; t = 0f; r = 0f; b = 0f }) { Text("Apply crop") }
    }
}

@Composable
private fun WatermarkPolicy(onNewBackground: () -> Unit, onOtherImage: () -> Unit, ctx: android.content.Context) {
    SectionCard("Watermarked image") {
        Text("ResellIQ does not remove watermarks or trademarks. Choose one of these instead:", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_SUBJECT, "Request: clean product images")
                .putExtra(Intent.EXTRA_TEXT, "Hello, could you please share clean product images (without watermark) that I am authorised to use for reselling? Thank you.")
            runCatching { ctx.startActivity(i) }.onFailure { ctx.toast("No email app found") }
        }) { Text("1. Request a clean authorised image from supplier") }
        TextButton(onClick = onOtherImage) { Text("2. Use another authorised image") }
        TextButton(onClick = onNewBackground) { Text("3. Create a new composition on a fresh background") }
        Text("4. Take your own photo of the genuine product and add it from the gallery.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProductPicker(nav: NavController) {
    val vm = appViewModel(key = "imagesPicker") { ImageStudioViewModel(it, 0) }
    val products by vm.products.collectAsStateWithLifecycle()
    ScreenColumn {
        Text("Choose a product to manage its images", style = MaterialTheme.typography.titleMedium)
        if (products.isEmpty()) EmptyState("No products", "Import a product first.", "Import") { nav.navigate(Routes.import()) }
        products.forEach { p ->
            SectionCard(modifier = Modifier.clickable { nav.navigate(Routes.images(p.id)) }) {
                Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.code, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
