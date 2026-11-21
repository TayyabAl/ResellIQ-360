package com.saleone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.core.Dates
import com.saleone.ui.EmptyState
import com.saleone.ui.LocalApp
import com.saleone.ui.Screen
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val galleryFilters = listOf("All", "Posters", "Studio", "Cards", "Collage", "Picked")

/** Everything the app created: posters, studio shots, price cards, collages and imported photos. */
@Composable
fun GalleryScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("All") }
    val selected = remember { mutableStateListOf<File>() }
    var preview by remember { mutableStateOf<File?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(reload) { files = withContext(Dispatchers.IO) { app.images.allSavedImages() } }

    val shown = files.filter { f ->
        val n = f.name.lowercase()
        when (filter) {
            "Posters" -> n.contains("poster")
            "Studio" -> n.contains("studio") || n.contains("clean") || n.contains("wm")
            "Cards" -> n.contains("card")
            "Collage" -> n.contains("collage")
            "Picked" -> f.parentFile?.name == "picked"
            else -> true
        }
    }

    Screen(
        title = tr("Gallery", "Gallery"),
        subtitle = "${files.size} images" + if (selected.isNotEmpty()) " • ${selected.size} selected" else "",
        onBack = { nav.popBackStack() },
        actions = {
            if (selected.isNotEmpty()) {
                TextButton(onClick = { ctx.startActivity(app.images.shareIntent(selected.toList(), "image/*")) }) { Text("Share") }
                TextButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { selected.count { app.images.toGallery(it) != null } }
                        ctx.toast("$n → phone gallery (Pictures/SaleOne)")
                    }
                }) { Text("Save") }
                TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = com.saleone.ui.theme.Negative) }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(galleryFilters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
            }
            if (shown.isEmpty()) {
                EmptyState("", tr("No images yet", "Abhi koi image nahi"),
                    tr("Posters, studio shots and price cards you create will appear here.", "Jo posters, studio shots aur price cards banayenge wo yahan nazar aayenge."))
            } else {
                Text(tr("Tap = preview • long-press = select", "Tap = dekhein • lamba dabayein = select"),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp))
                LazyVerticalGrid(
                    GridCells.Fixed(3), contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shown, key = { it.absolutePath }) { f ->
                        val sel = f in selected
                        Box(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color.White)
                                .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (selected.isNotEmpty()) { if (sel) selected.remove(f) else selected.add(f) }
                                        else {
                                            app.viewerRefs = shown.map { android.net.Uri.fromFile(it).toString() }
                                            app.viewerIndex = shown.indexOf(f).coerceAtLeast(0); app.viewerPid = 0
                                            nav.navigate(com.saleone.ui.Routes.VIEWER)
                                        }
                                    },
                                    onLongClick = { if (sel) selected.remove(f) else selected.add(f) }
                                )
                        ) {
                            AsyncImage(model = f, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (sel) Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) { Text("", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
    }

    preview?.let { f ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(f.name, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
            text = {
                Column {
                    AsyncImage(model = f, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color.White))
                    Text(Dates.formatDateTime(f.lastModified()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { ctx.startActivity(app.images.shareIntent(listOf(f), "image/*")); preview = null }) { Text("Share") }
                    TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { app.images.toGallery(f) }; ctx.toast("Saved to phone gallery ") }; preview = null }) { Text("Save") }
                }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Close") } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete ${selected.size} images?", "${selected.size} images delete karein?")) },
            text = { Text(tr("They will also be removed from any product that uses them.", "Jis product mein lagi hain wahan se bhi hat jayengi.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val toDelete = selected.toList()
                    scope.launch {
                        val uris = toDelete.map { android.net.Uri.fromFile(it).toString() }.toSet()
                        for (p in app.db.products().all()) {
                            val left = p.imageList.filterNot { it in uris }
                            if (left.size != p.imageList.size) app.repo.saveProduct(p.copy(images = left.joinToString("\n")))
                        }
                        withContext(Dispatchers.IO) { toDelete.forEach { it.delete() } }
                        selected.clear(); reload++
                        ctx.toast("Deleted")
                    }
                }) { Text("Delete", color = com.saleone.ui.theme.Negative) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}
