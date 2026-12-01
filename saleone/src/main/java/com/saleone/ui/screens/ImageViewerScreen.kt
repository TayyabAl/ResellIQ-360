package com.saleone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Full-screen, swipeable, pinch-to-zoom image viewer (double-tap to zoom). */
@Composable
fun ImageViewerScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refs by remember { mutableStateOf(app.viewerRefs) }
    val pid = app.viewerPid
    if (refs.isEmpty()) { nav.popBackStack(); return }
    val pager = rememberPagerState(initialPage = app.viewerIndex.coerceIn(0, refs.size - 1)) { refs.size }
    var zoomed by remember { mutableStateOf(false) }

    fun localFile(ref: String): File? = app.images.localFile(ref)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize(), key = { refs.getOrElse(it) { "" } }) { page ->
            ZoomImage(refs[page]) { zoomed = it }
        }
        // Top bar
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.35f)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
            Text("${pager.currentPage + 1} / ${refs.size}", color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        }
        // Bottom actions
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).navigationBarsPadding().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val ref = refs.getOrNull(pager.currentPage).orEmpty()
            if (pid > 0) ViewerAction(Icons.Outlined.Edit, "Edit") { nav.navigate(Routes.editor(pid, ref)) }
            ViewerAction(Icons.Outlined.Share, "Share") {
                scope.launch {
                    val f = withContext(Dispatchers.IO) { localFile(ref) }
                    if (f == null) ctx.toast("Image not available offline")
                    else {
                        val out = withContext(Dispatchers.IO) { File(app.images.outDir, "share_" + f.name.substringBefore('.') + ".jpg").also { f.copyTo(it, overwrite = true) } }
                        ctx.startActivity(app.images.shareIntent(listOf(out), "image/*"))
                    }
                }
            }
            ViewerAction(Icons.Outlined.Palette, "Canva") {
                scope.launch {
                    val f = withContext(Dispatchers.IO) { localFile(ref) }
                    if (f == null) ctx.toast("Image not available offline")
                    else {
                        val out = withContext(Dispatchers.IO) { File(app.images.outDir, "canva_" + f.name.substringBefore('.') + ".jpg").also { f.copyTo(it, overwrite = true) } }
                        if (!app.images.openInCanva(out)) { ctx.toast("Canva install nahi — Play Store"); ctx.startActivity(app.images.canvaStoreIntent()) }
                    }
                }
            }
            ViewerAction(Icons.Outlined.Download, "Save") {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val f = localFile(ref) ?: return@withContext false
                        val jpg = if (f.extension.lowercase() in setOf("jpg", "jpeg", "png")) f else File(app.images.outDir, "save_" + f.name + ".jpg").also { f.copyTo(it, overwrite = true) }
                        app.images.toGallery(jpg) != null
                    }
                    ctx.toast(if (ok) "Saved to phone gallery" else "Could not save")
                }
            }
            if (pid > 0) ViewerAction(Icons.Outlined.StarOutline, "Cover") {
                scope.launch {
                    val p = app.repo.getProduct(pid) ?: return@launch
                    val list = listOf(ref) + p.imageList.filter { it != ref }
                    app.repo.saveProduct(p.copy(images = list.joinToString("\n")))
                    refs = list; app.viewerRefs = list
                    pager.scrollToPage(0)
                    ctx.toast("Set as cover photo")
                }
            }
            if (pid > 0) ViewerAction(Icons.Outlined.Delete, "Remove") {
                scope.launch {
                    val p = app.repo.getProduct(pid) ?: return@launch
                    val list = p.imageList.filter { it != ref }
                    app.repo.saveProduct(p.copy(images = list.joinToString("\n")))
                    if (list.isEmpty()) nav.popBackStack() else { refs = list; app.viewerRefs = list }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = Color.White) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ZoomImage(ref: String, onZoom: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(ref) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero; onZoom(false) } else { scale = 2.5f; onZoom(true) }
                })
            }
            .pointerInput(ref) {
                // Pinch / pan only when 2 fingers or already zoomed, so normal swipes still change page.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (scale > 1f) offset + pan else Offset.Zero
                            onZoom(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ref, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
            }
        )
    }
}
