package com.saleone.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.media.BgRemover
import com.saleone.media.BgResult
import com.saleone.ui.LocalApp
import com.saleone.ui.Screen
import com.saleone.ui.Wrap
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

data class CropRect(val l: Float, val t: Float, val r: Float, val b: Float)

private data class Backdrop(val label: String, val color: Int?, val color2: Int? = null)

private val aspects = listOf<Pair<String, Float?>>("Free" to null, "1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "16:9" to 16f / 9f)

@Composable
fun ImageEditorScreen(nav: NavHostController, pid: Long, ref: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme = LocalSaleTheme.current
    val s by app.settings.state.collectAsState()

    val backdrops = remember(theme) {
        listOf(
            Backdrop("White", android.graphics.Color.WHITE),
            Backdrop("Studio grey", android.graphics.Color.rgb(242, 244, 247), android.graphics.Color.rgb(214, 219, 226)),
            Backdrop("Brand", android.graphics.Color.rgb(232, 240, 255), theme.accentArgb),
            Backdrop("Sky", android.graphics.Color.rgb(224, 242, 254), android.graphics.Color.rgb(186, 230, 253)),
            Backdrop("Black", android.graphics.Color.rgb(17, 17, 17), android.graphics.Color.rgb(45, 45, 45)),
            Backdrop("Transparent", null)
        )
    }

    var work by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var backdrop by remember { mutableIntStateOf(0) }
    var shadow by remember { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) }
    var aspect by remember { mutableStateOf<Float?>(null) }
    var rect by remember { mutableStateOf(CropRect(0.05f, 0.05f, 0.95f, 0.95f)) }
    var busy by remember { mutableStateOf<String?>("Image load ho rahi hai…") }
    val history = remember { mutableStateListOf<Bitmap>() }

    LaunchedEffect(ref) {
        val b = withContext(Dispatchers.IO) { app.images.load(ref, 1600) }
        busy = null
        if (b == null) { ctx.toast("Image load nahi hui"); nav.popBackStack() } else work = b
    }

    // Recompose studio preview when cutout/backdrop changes
    LaunchedEffect(cutout, backdrop, shadow) {
        val c = cutout ?: run { preview = null; return@LaunchedEffect }
        val bd = backdrops[backdrop]
        preview = withContext(Dispatchers.Default) { app.images.studio(c, bd.color, bd.color2, shadow) }
    }

    fun pushWork(newBmp: Bitmap) {
        work?.let { history.add(it); if (history.size > 6) history.removeAt(0) }
        work = newBmp
        cutout = null
        rect = CropRect(0.05f, 0.05f, 0.95f, 0.95f)
    }

    fun resetRectFor(a: Float?) {
        val w = work ?: return
        if (a == null) { rect = CropRect(0.05f, 0.05f, 0.95f, 0.95f); return }
        val aNorm = a * w.height / w.width.toFloat() // width/height in normalised units
        var rw = 0.9f; var rh = rw / aNorm
        if (rh > 0.9f) { rh = 0.9f; rw = rh * aNorm }
        rect = CropRect((1 - rw) / 2, (1 - rh) / 2, (1 + rw) / 2, (1 + rh) / 2)
    }

    fun save(replace: Boolean) {
        val out = preview ?: work ?: return
        busy = "Save ho raha hai…"
        scope.launch {
            val transparent = cutout != null && backdrops[backdrop].color == null
            val newRef = withContext(Dispatchers.IO) {
                val p = app.repo.getProduct(pid)
                val sku = p?.sku ?: "IMG"
                var outBmp = out
                if (!transparent && s.watermark.isNotBlank() && preview != null) outBmp = app.images.watermark(out, s.watermark)
                val name = "${sku}_studio_${System.currentTimeMillis()}"
                val f = if (transparent) app.images.savePng(outBmp, name) else app.images.saveJpeg(outBmp, name)
                app.images.toGallery(f, "SaleOne/$sku")
                android.net.Uri.fromFile(f).toString()
            }
            val p = app.repo.getProduct(pid)
            if (p != null) {
                val list = p.imageList.toMutableList()
                val idx = list.indexOf(ref)
                if (replace && idx >= 0) list[idx] = newRef else if (idx >= 0) list.add(idx + 1, newRef) else list.add(newRef)
                app.repo.saveProduct(p.copy(images = list.distinct().joinToString("\n")))
            }
            busy = null
            ctx.toast(if (replace) "Image replace ho gayi ✓ (gallery mein bhi)" else "Nayi image add ✓ (gallery mein bhi)")
            nav.popBackStack()
        }
    }

    Screen(title = "Image Studio", subtitle = "Crop • AI background • Rotate", onBack = { nav.popBackStack() }, actions = {
        TextButton(onClick = {
            if (history.isNotEmpty()) { work = history.removeAt(history.lastIndex); cutout = null } else ctx.toast("Undo ke liye kuch nahi")
        }) { Text("Undo") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("✂ Crop", "✨ AI Background", "⟳ Adjust").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i; if (i == 0) resetRectFor(aspect) }, text = { Text(t, maxLines = 1) })
                }
            }
            // ---------- Canvas area ----------
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(20.dp)).background(Checker),
                contentAlignment = Alignment.Center
            ) {
                val w = work
                when {
                    w == null -> CircularProgressIndicator()
                    tab == 0 -> CropView(w.asImageBitmap(), aspect, rect) { rect = it }
                    tab == 1 && preview != null -> Image(preview!!.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
                    else -> Image(w.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
                }
                busy?.let {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(Modifier.height(10.dp))
                            Text(it, color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            // ---------- Tools ----------
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (tab) {
                    0 -> {
                        Wrap(gap = 8.dp) {
                            aspects.forEach { (label, a) ->
                                FilterChip(selected = aspect == a, onClick = { aspect = a; resetRectFor(a) }, label = { Text(label) })
                            }
                        }
                        Button(onClick = {
                            val b = work ?: return@Button
                            pushWork(app.images.crop(b, rect.l, rect.t, rect.r, rect.b))
                            ctx.toast("Crop ho gaya ✓")
                        }, enabled = work != null && busy == null, modifier = Modifier.fillMaxWidth()) { Text("✂ Crop apply karo") }
                    }
                    1 -> {
                        if (cutout == null) {
                            Text("AI product ko background se alag karegi — phir studio background aur shadow lagayein.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = {
                                val b = work ?: return@Button
                                busy = "AI background hata rahi hai…"
                                scope.launch {
                                    val r = BgRemover.cutout(b)
                                    when (r) {
                                        is BgResult.Ok -> { cutout = r.cutout; busy = null }
                                        is BgResult.Fail -> {
                                            // Fallback: simple plain-background cleaner
                                            val plain = withContext(Dispatchers.Default) { app.images.cleanBackground(b, android.graphics.Color.TRANSPARENT) }
                                            busy = null
                                            if (plain != null) { cutout = plain; ctx.toast("Plain background mode use hua") }
                                            else ctx.toast(r.message)
                                        }
                                    }
                                }
                            }, enabled = work != null && busy == null, modifier = Modifier.fillMaxWidth()) { Text("✨ AI Background remove karo") }
                        } else {
                            Text("Background chunein", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                                itemsIndexed(backdrops) { i, bd ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { backdrop = i }) {
                                        Box(
                                            Modifier.size(44.dp).clip(CircleShape)
                                                .background(
                                                    when {
                                                        bd.color == null -> Checker
                                                        bd.color2 != null -> Brush.verticalGradient(listOf(Color(bd.color), Color(bd.color2)))
                                                        else -> Brush.verticalGradient(listOf(Color(bd.color), Color(bd.color)))
                                                    }
                                                )
                                                .border(if (backdrop == i) 3.dp else 1.dp, if (backdrop == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                        Text(bd.label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Soft shadow", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = shadow, onCheckedChange = { shadow = it })
                            }
                            TextButton(onClick = { cutout = null }) { Text("Original par wapas", color = Negative) }
                        }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { work?.let { pushWork(app.images.rotate(it, -90f)) } }, modifier = Modifier.weight(1f)) { Text("⟲ Left") }
                            OutlinedButton(onClick = { work?.let { pushWork(app.images.rotate(it, 90f)) } }, modifier = Modifier.weight(1f)) { Text("⟳ Right") }
                        }
                        OutlinedButton(onClick = { work?.let { pushWork(app.images.square(it)) } }, modifier = Modifier.fillMaxWidth()) {
                            Text("⬜ Square 1080 (white frame)")
                        }
                        if (s.watermark.isNotBlank()) Text("Save par aap ka watermark \"${s.watermark}\" lagega (studio images par).",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    OutlinedButton(onClick = { save(replace = false) }, enabled = busy == null && work != null, modifier = Modifier.weight(1f)) { Text("+ Nayi image") }
                    Button(onClick = { save(replace = true) }, enabled = busy == null && work != null, modifier = Modifier.weight(1f)) { Text("✓ Replace") }
                }
            }
        }
    }
}

/** Light checkerboard so transparent areas are visible. */
private val Checker = Brush.linearGradient(
    0f to Color(0xFFF1F3F6), 0.5f to Color(0xFFE4E8EE), 1f to Color(0xFFF1F3F6)
)

/** Image with a draggable crop frame (corners resize, inside moves). */
@Composable
fun CropView(img: ImageBitmap, aspect: Float?, rect: CropRect, onRect: (CropRect) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val handleRadius = with(LocalDensity.current) { 28.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        val scale = min(cw / img.width, ch / img.height)
        val dw = img.width * scale
        val dh = img.height * scale
        val ox = (cw - dw) / 2f
        val oy = (ch - dh) / 2f
        val curRect by rememberUpdatedState(rect)
        val curAspect by rememberUpdatedState(aspect)
        val geo by rememberUpdatedState(floatArrayOf(dw, dh, ox, oy))
        var handle by remember { mutableIntStateOf(-1) }

        Canvas(
            Modifier.fillMaxSize().pointerInput(img) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val g = geo; val r = curRect
                        val corners = listOf(
                            Offset(g[2] + r.l * g[0], g[3] + r.t * g[1]), Offset(g[2] + r.r * g[0], g[3] + r.t * g[1]),
                            Offset(g[2] + r.l * g[0], g[3] + r.b * g[1]), Offset(g[2] + r.r * g[0], g[3] + r.b * g[1])
                        )
                        val near = corners.indexOfFirst { (it - pos).getDistance() <= handleRadius * 1.6f }
                        handle = if (near >= 0) near else 4
                    },
                    onDragEnd = { handle = -1 },
                    onDragCancel = { handle = -1 }
                ) { change, drag ->
                    change.consume()
                    val g = geo
                    val dx = drag.x / g[0]; val dy = drag.y / g[1]
                    onRect(updateRect(curRect, handle, dx, dy, curAspect?.let { it * img.height / img.width.toFloat() }))
                }
            }
        ) {
            drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
            val l = ox + rect.l * dw; val t = oy + rect.t * dh; val r = ox + rect.r * dw; val b = oy + rect.b * dh
            val dim = Color.Black.copy(alpha = 0.5f)
            drawRect(dim, Offset(ox, oy), Size(dw, t - oy))
            drawRect(dim, Offset(ox, b), Size(dw, oy + dh - b))
            drawRect(dim, Offset(ox, t), Size(l - ox, b - t))
            drawRect(dim, Offset(r, t), Size(ox + dw - r, b - t))
            drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(3f))
            for (i in 1..2) {
                val x = l + (r - l) * i / 3f; val y = t + (b - t) * i / 3f
                drawLine(Color.White.copy(alpha = 0.5f), Offset(x, t), Offset(x, b), 1.5f)
                drawLine(Color.White.copy(alpha = 0.5f), Offset(l, y), Offset(r, y), 1.5f)
            }
            val hl = 34f
            listOf(Offset(l, t) to Offset(1f, 1f), Offset(r, t) to Offset(-1f, 1f), Offset(l, b) to Offset(1f, -1f), Offset(r, b) to Offset(-1f, -1f))
                .forEach { (p, d) ->
                    drawLine(primary, p, Offset(p.x + hl * d.x, p.y), 9f)
                    drawLine(primary, p, Offset(p.x, p.y + hl * d.y), 9f)
                    drawRoundRect(Color.White, Offset(p.x - 6f, p.y - 6f), Size(12f, 12f), CornerRadius(3f))
                }
        }
    }
}

/** Pure function: moves/resizes a normalised crop rect; [aNorm] = target width/height in normalised units. */
fun updateRect(r: CropRect, handle: Int, dx: Float, dy: Float, aNorm: Float?): CropRect {
    val minSize = 0.08f
    if (handle == 4 || handle < 0) {
        val w = r.r - r.l; val h = r.b - r.t
        val nl = (r.l + dx).coerceIn(0f, 1f - w); val nt = (r.t + dy).coerceIn(0f, 1f - h)
        return CropRect(nl, nt, nl + w, nt + h)
    }
    var l = r.l; var t = r.t; var rr = r.r; var b = r.b
    when (handle) {
        0 -> { l = (l + dx).coerceIn(0f, rr - minSize); t = (t + dy).coerceIn(0f, b - minSize) }
        1 -> { rr = (rr + dx).coerceIn(l + minSize, 1f); t = (t + dy).coerceIn(0f, b - minSize) }
        2 -> { l = (l + dx).coerceIn(0f, rr - minSize); b = (b + dy).coerceIn(t + minSize, 1f) }
        3 -> { rr = (rr + dx).coerceIn(l + minSize, 1f); b = (b + dy).coerceIn(t + minSize, 1f) }
    }
    if (aNorm != null && aNorm > 0f) {
        var w = rr - l
        var h = w / aNorm
        val top = handle == 0 || handle == 1
        val maxH = if (top) b else 1f - t
        if (h > maxH) { h = maxH; w = h * aNorm }
        if (handle == 0 || handle == 2) l = rr - w else rr = l + w
        if (top) t = b - h else b = t + h
    }
    if (abs(rr - l) < minSize || abs(b - t) < minSize) return r
    return CropRect(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), rr.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}
