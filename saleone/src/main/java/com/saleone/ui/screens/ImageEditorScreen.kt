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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Money
import com.saleone.media.BgRemover
import com.saleone.media.BgResult
import com.saleone.media.PosterText
import com.saleone.media.Scene
import com.saleone.ui.Field
import com.saleone.ui.LocalApp
import com.saleone.ui.Screen
import com.saleone.ui.Wrap
import com.saleone.ui.theme.Negative
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

data class CropRect(val l: Float, val t: Float, val r: Float, val b: Float)

private val aspects = listOf<Pair<String, Float?>>("Free" to null, "1:1" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)

/** Backdrop after AI cut-out: a premium scene, plain white, or transparent. */
private sealed class Backdrop(val label: String) {
    class Studio(val scene: Scene) : Backdrop(scene.label)
    object White : Backdrop("Plain white")
    object Transparent : Backdrop("Transparent")
}

private val backdrops: List<Backdrop> = Scene.values().map { Backdrop.Studio(it) } + listOf(Backdrop.White, Backdrop.Transparent)

private fun sceneBrush(s: Scene) = Brush.radialGradient(listOf(Color(s.light), Color(s.mid), Color(s.edge)))

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en

/** Light backdrop so transparent areas are visible. */
private val Checker = Brush.linearGradient(0f to Color(0xFFF1F3F6), 0.5f to Color(0xFFE4E8EE), 1f to Color(0xFFF1F3F6))

@Composable
fun ImageEditorScreen(nav: NavHostController, pid: Long, ref: String) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val lang = s.uiLanguage

    var work by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var resultTransparent by remember { mutableStateOf(false) }
    var backdrop by remember { mutableIntStateOf(0) }
    var reflection by remember { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) }
    var aspect by remember { mutableStateOf<Float?>(null) }
    var rect by remember { mutableStateOf(CropRect(0.04f, 0.04f, 0.96f, 0.96f)) }
    var busy by remember { mutableStateOf<String?>("Loading…") }
    val history = remember { mutableStateListOf<Bitmap>() }

    // Poster fields
    var pScene by remember { mutableIntStateOf(0) }
    var pBiz by remember { mutableStateOf(s.businessName) }
    var pBadgeTop by remember { mutableStateOf("SALE") }
    var pBadgeBottom by remember { mutableStateOf(s.posterBadge) }
    var pBrand by remember { mutableStateOf("") }
    var pTitle by remember { mutableStateOf("") }
    var pWas by remember { mutableStateOf("") }
    var pNow by remember { mutableStateOf("") }
    var pFooter by remember { mutableStateOf(if (s.phone.isNotBlank()) "Order: ${s.phone}  •  Cash on Delivery" else "Cash on Delivery • All Pakistan") }

    LaunchedEffect(ref) {
        val b = withContext(Dispatchers.IO) { app.images.load(ref, 1600) }
        val p = app.repo.getProduct(pid)
        if (p != null) {
            pBrand = p.brand
            pTitle = p.title.replace(p.brand, "", ignoreCase = true).trim().split(" ").filter { it.isNotBlank() }.take(4).joinToString(" ")
            pNow = p.myPrice?.let { Money.format(it, withSymbol = false) } ?: ""
            val old = app.db.sources().forProduct(pid).mapNotNull { it.oldPrice }.maxOrNull() ?: p.marketPrice
            pWas = old?.let { Money.format(it, withSymbol = false) } ?: ""
        }
        busy = null
        if (b == null) { ctx.toast("Image load nahi hui"); nav.popBackStack() } else work = b
    }

    fun renderStudio() {
        val c = cutout ?: return
        busy = tr0(lang, "Creating studio shot…", "Studio shot ban raha hai…")
        scope.launch {
            val bd = backdrops[backdrop]
            val out = withContext(Dispatchers.Default) {
                when (bd) {
                    is Backdrop.Studio -> app.scenes.studio(c, bd.scene, reflection)
                    Backdrop.White -> app.images.studio(c, android.graphics.Color.WHITE, null, true)
                    Backdrop.Transparent -> app.images.studio(c, null, null, false)
                }
            }
            result = out; resultTransparent = bd is Backdrop.Transparent; busy = null
        }
    }

    fun renderPoster() {
        val prod = cutout ?: work ?: return
        busy = tr0(lang, "Designing poster…", "Poster design ho raha hai…")
        scope.launch {
            val t = PosterText(
                business = pBiz.trim(), badgeTop = pBadgeTop.trim(), badgeBottom = pBadgeBottom.trim(),
                brand = pBrand.trim(), title = pTitle.trim(),
                wasPrice = pWas.trim().takeIf { it.isNotBlank() }?.let { if (it.startsWith("Rs")) it else "Rs $it" },
                nowPrice = pNow.trim().let { if (it.startsWith("Rs")) it else "Rs $it" },
                footer = pFooter.trim()
            )
            val out = withContext(Dispatchers.Default) { app.scenes.poster(prod, Scene.values()[pScene], t, reflection) }
            result = out; resultTransparent = false; busy = null
        }
    }

    fun pushWork(newBmp: Bitmap) {
        work?.let { history.add(it); if (history.size > 6) history.removeAt(0) }
        work = newBmp; cutout = null; result = null
        rect = CropRect(0.04f, 0.04f, 0.96f, 0.96f)
    }

    fun resetRectFor(a: Float?) {
        val w = work ?: return
        if (a == null) { rect = CropRect(0.04f, 0.04f, 0.96f, 0.96f); return }
        val aNorm = a * w.height / w.width.toFloat()
        var rw = 0.92f; var rh = rw / aNorm
        if (rh > 0.92f) { rh = 0.92f; rw = rh * aNorm }
        rect = CropRect((1 - rw) / 2, (1 - rh) / 2, (1 + rw) / 2, (1 + rh) / 2)
    }

    fun save(replace: Boolean) {
        val out = (if (tab == 1 || tab == 2) result else null) ?: work ?: return
        busy = "Saving…"
        scope.launch {
            val newRef = withContext(Dispatchers.IO) {
                val sku = app.repo.getProduct(pid)?.sku ?: "IMG"
                var outBmp = out
                if (!resultTransparent && tab == 1 && s.watermark.isNotBlank() && result != null) outBmp = app.images.watermark(out, s.watermark)
                val name = "${sku}_${if (tab == 2) "poster" else "studio"}_${System.currentTimeMillis()}"
                val f = if (resultTransparent && tab == 1) app.images.savePng(outBmp, name) else app.images.saveJpeg(outBmp, name)
                app.images.toGallery(f, "SaleOne/$sku")
                android.net.Uri.fromFile(f).toString()
            }
            val p = app.repo.getProduct(pid)
            if (p != null) {
                val list = p.imageList.toMutableList()
                val idx = list.indexOf(ref)
                when {
                    replace && idx >= 0 -> list[idx] = newRef
                    tab == 2 -> list.add(0, newRef)
                    idx >= 0 -> list.add(idx + 1, newRef)
                    else -> list.add(newRef)
                }
                app.repo.saveProduct(p.copy(images = list.distinct().joinToString("\n")))
            }
            busy = null
            ctx.toast(tr0(lang, "Saved to product + phone gallery ✓", "Product aur gallery mein save ✓"))
            nav.popBackStack()
        }
    }

    Screen(title = "Image Studio", subtitle = "Crop • AI background • Sale poster", onBack = { nav.popBackStack() }, actions = {
        TextButton(onClick = {
            if (history.isNotEmpty()) { work = history.removeAt(history.lastIndex); cutout = null; result = null } else ctx.toast("Nothing to undo")
        }) { Text("Undo") }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.background) {
                listOf("✂ Crop", "✨ AI Background", "🏷 Sale Poster", "⟳ Adjust").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = {
                        tab = i
                        if (i == 0) resetRectFor(aspect)
                        if (i == 1) { result = null; if (cutout != null) renderStudio() }
                        if (i == 2) result = null
                    }, text = { Text(t, maxLines = 1) })
                }
            }
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(12.dp).clip(RoundedCornerShape(20.dp)).background(Checker),
                contentAlignment = Alignment.Center
            ) {
                val w = work
                val r = result
                val c = cutout
                when {
                    w == null -> CircularProgressIndicator()
                    tab == 0 -> CropView(w.asImageBitmap(), aspect, rect) { rect = it }
                    (tab == 1 || tab == 2) && r != null -> Image(r.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                    tab == 2 && c != null -> Image(c.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                    else -> Image(w.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(6.dp))
                }
                if (tab == 0 && w != null) {
                    val pxW = ((rect.r - rect.l) * w.width).toInt(); val pxH = ((rect.b - rect.t) * w.height).toInt()
                    Text("$pxW × $pxH px", color = Color.White, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp))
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
            Column(
                Modifier.fillMaxWidth().then(if (tab == 2) Modifier.height(300.dp).verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    0 -> {
                        Wrap(gap = 8.dp) {
                            aspects.forEach { (label, a) -> FilterChip(selected = aspect == a, onClick = { aspect = a; resetRectFor(a) }, label = { Text(label) }) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val b = work ?: return@OutlinedButton
                                val t = app.scenes.trim(b)
                                if (t === b) ctx.toast(tr0(lang, "No empty border found", "Khali kinara nahi mila")) else { pushWork(t); ctx.toast("Auto-trim ✓") }
                            }, modifier = Modifier.weight(1f)) { Text("✨ Auto-trim") }
                            Button(onClick = {
                                val b = work ?: return@Button
                                pushWork(app.images.crop(b, rect.l, rect.t, rect.r, rect.b))
                                ctx.toast("Crop ✓")
                            }, enabled = work != null && busy == null, modifier = Modifier.weight(1f)) { Text("✂ Apply crop") }
                        }
                        Text(tr("Drag corners or edges to resize • drag inside to move", "Kone ya kinare kheench kar size badlein • andar se kheench kar move karein"),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    1 -> {
                        if (cutout == null) {
                            Text(tr("AI separates the product from its background, then places it in a professional studio scene with floor shadow and reflection.",
                                "AI product ko background se alag karke professional studio scene mein rakhegi — floor shadow aur reflection ke sath."),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = {
                                val b = work ?: return@Button
                                busy = tr0(lang, "AI is removing the background…", "AI background hata rahi hai…")
                                scope.launch {
                                    when (val r = BgRemover.cutout(b)) {
                                        is BgResult.Ok -> { cutout = r.cutout; busy = null; renderStudio() }
                                        is BgResult.Fail -> {
                                            val plain = withContext(Dispatchers.Default) { app.images.cleanBackground(b, android.graphics.Color.TRANSPARENT) }
                                            busy = null
                                            if (plain != null) { cutout = plain; renderStudio(); ctx.toast("Plain-background mode used") }
                                            else ctx.toast(r.message)
                                        }
                                    }
                                }
                            }, enabled = work != null && busy == null, modifier = Modifier.fillMaxWidth()) { Text("✨ Remove background (AI)") }
                        } else {
                            Text(tr("Choose a scene", "Scene chunein"), style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                                items(backdrops.size) { i ->
                                    val bd = backdrops[i]
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(70.dp).clickable { backdrop = i; renderStudio() }) {
                                        Box(
                                            Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    when (bd) {
                                                        is Backdrop.Studio -> sceneBrush(bd.scene)
                                                        Backdrop.White -> Brush.linearGradient(listOf(Color.White, Color.White))
                                                        Backdrop.Transparent -> Checker
                                                    }
                                                )
                                                .border(if (backdrop == i) 3.dp else 1.dp, if (backdrop == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                        )
                                        Text(bd.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Floor reflection", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = reflection, onCheckedChange = { reflection = it; renderStudio() })
                            }
                            TextButton(onClick = { cutout = null; result = null }) { Text(tr("Back to original", "Original par wapas"), color = Negative) }
                        }
                    }
                    2 -> {
                        Text(tr("Your own sale poster — your name, your WAS / NOW price.", "Aap ka apna sale poster — aap ka naam, aap ki WAS / NOW price."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (cutout == null) Text(tr("Tip: run AI Background first for the cleanest poster.", "Tip: behtareen poster ke liye pehle AI Background chalayein."),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(Scene.values().size) { i ->
                                val sc = Scene.values()[i]
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp).clickable { pScene = i }) {
                                    Box(Modifier.size(46.dp).clip(CircleShape).background(sceneBrush(sc))
                                        .border(if (pScene == i) 3.dp else 1.dp, if (pScene == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
                                    Text(sc.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(pWas, { pWas = it }, "WAS (Rs)", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                            Field(pNow, { pNow = it }, "NOW (Rs)", Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                        }
                        Text(tr("Use the real earlier / market price for WAS — leave empty to show only NOW.", "WAS mein asal pehle wali ya market price likhein — khali chhorein to sirf NOW dikhega."),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(pBrand, { pBrand = it }, "Brand", Modifier.weight(1f))
                            Field(pTitle, { pTitle = it }, "Product line", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(pBadgeTop, { pBadgeTop = it }, tr("Badge (big)", "Badge (bara)"), Modifier.weight(1f))
                            Field(pBadgeBottom, { pBadgeBottom = it }, tr("Badge (small)", "Badge (chhota)"), Modifier.weight(1f))
                        }
                        Wrap(gap = 6.dp) {
                            listOf("SALE" to "Mega Sale", "11.11" to "Mega Deals", "12.12" to "Year End Sale", "HOT" to "Limited Stock", "NEW" to "Just Arrived").forEach { (a, b) ->
                                FilterChip(selected = pBadgeTop == a && pBadgeBottom == b, onClick = { pBadgeTop = a; pBadgeBottom = b }, label = { Text("$a • $b") })
                            }
                        }
                        Field(pBiz, { pBiz = it }, tr("Business name (top-left)", "Business ka naam (upar left)"))
                        Field(pFooter, { pFooter = it }, tr("Footer line", "Neeche wali line"))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Floor reflection", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = reflection, onCheckedChange = { reflection = it })
                        }
                        Button(onClick = { if (pNow.isBlank()) ctx.toast("NOW price?") else renderPoster() }, enabled = busy == null && work != null, modifier = Modifier.fillMaxWidth()) {
                            Text(if (result == null) "🏷 Create poster" else "🔄 Update poster", fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { work?.let { pushWork(app.images.rotate(it, -90f)) } }, modifier = Modifier.weight(1f)) { Text("⟲ Left") }
                            OutlinedButton(onClick = { work?.let { pushWork(app.images.rotate(it, 90f)) } }, modifier = Modifier.weight(1f)) { Text("⟳ Right") }
                            OutlinedButton(onClick = { work?.let { pushWork(app.images.flip(it)) } }, modifier = Modifier.weight(1f)) { Text("⇋ Flip") }
                        }
                        OutlinedButton(onClick = { work?.let { pushWork(app.images.square(it)) } }, modifier = Modifier.fillMaxWidth()) { Text("⬜ Square 1080 (white frame)") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    OutlinedButton(onClick = { save(replace = false) }, enabled = busy == null && work != null, modifier = Modifier.weight(1f)) { Text(tr("+ Add as new", "+ Nayi image")) }
                    Button(onClick = { save(replace = true) }, enabled = busy == null && work != null, modifier = Modifier.weight(1f)) { Text("✓ Replace") }
                }
            }
        }
    }
}

/**
 * Image with a draggable crop frame. 8 handles: corners (0 TL, 1 TR, 2 BL, 3 BR) and edges
 * (5 top, 6 right, 7 bottom, 8 left); dragging inside (4) moves the frame.
 */
@Composable
fun CropView(img: ImageBitmap, aspect: Float?, rect: CropRect, onRect: (CropRect) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val touch = with(LocalDensity.current) { 36.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(14.dp)) {
        val cw = constraints.maxWidth.toFloat()
        val ch = constraints.maxHeight.toFloat()
        val scale = min(cw / img.width, ch / img.height)
        val dw = img.width * scale
        val dh = img.height * scale
        val ox = (cw - dw) / 2f
        val oy = (ch - dh) / 2f
        val curRect by rememberUpdatedState(rect)
        val curAspect by rememberUpdatedState(aspect)
        val curOnRect by rememberUpdatedState(onRect)
        val geo by rememberUpdatedState(floatArrayOf(dw, dh, ox, oy))
        var handle by remember { mutableIntStateOf(-1) }

        Canvas(
            Modifier.fillMaxSize().pointerInput(img) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val g = geo; val r = curRect
                        val l = g[2] + r.l * g[0]; val t = g[3] + r.t * g[1]; val rr = g[2] + r.r * g[0]; val b = g[3] + r.b * g[1]
                        val points = listOf(
                            Offset(l, t), Offset(rr, t), Offset(l, b), Offset(rr, b), Offset.Unspecified,
                            Offset((l + rr) / 2, t), Offset(rr, (t + b) / 2), Offset((l + rr) / 2, b), Offset(l, (t + b) / 2)
                        )
                        var best = -1; var bestD = Float.MAX_VALUE
                        points.forEachIndexed { i, p ->
                            if (i != 4) {
                                val d = (p - pos).getDistance()
                                if (d < bestD) { bestD = d; best = i }
                            }
                        }
                        handle = if (bestD <= touch) best else if (pos.x in l..rr && pos.y in t..b) 4 else -1
                    },
                    onDragEnd = { handle = -1 },
                    onDragCancel = { handle = -1 }
                ) { change, drag ->
                    if (handle >= 0) {
                        change.consume()
                        val g = geo
                        curOnRect(updateRect(curRect, handle, drag.x / g[0], drag.y / g[1], curAspect?.let { it * img.height / img.width.toFloat() }))
                    }
                }
            }
        ) {
            drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
            val l = ox + rect.l * dw; val t = oy + rect.t * dh; val r = ox + rect.r * dw; val b = oy + rect.b * dh
            val dim = Color.Black.copy(alpha = 0.55f)
            drawRect(dim, Offset(ox, oy), Size(dw, t - oy))
            drawRect(dim, Offset(ox, b), Size(dw, oy + dh - b))
            drawRect(dim, Offset(ox, t), Size(l - ox, b - t))
            drawRect(dim, Offset(r, t), Size(ox + dw - r, b - t))
            drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.5f))
            for (i in 1..2) {
                val x = l + (r - l) * i / 3f; val y = t + (b - t) * i / 3f
                drawLine(Color.White.copy(alpha = 0.45f), Offset(x, t), Offset(x, b), 1.5f)
                drawLine(Color.White.copy(alpha = 0.45f), Offset(l, y), Offset(r, y), 1.5f)
            }
            val hl = 40f; val sw = 10f
            listOf(Offset(l, t) to Offset(1f, 1f), Offset(r, t) to Offset(-1f, 1f), Offset(l, b) to Offset(1f, -1f), Offset(r, b) to Offset(-1f, -1f))
                .forEach { (p, d) ->
                    drawLine(primary, p, Offset(p.x + hl * d.x, p.y), sw)
                    drawLine(primary, p, Offset(p.x, p.y + hl * d.y), sw)
                }
            val e = 26f
            drawRoundRect(Color.White, Offset((l + r) / 2 - e, t - 5f), Size(e * 2, 10f), CornerRadius(5f))
            drawRoundRect(Color.White, Offset((l + r) / 2 - e, b - 5f), Size(e * 2, 10f), CornerRadius(5f))
            drawRoundRect(Color.White, Offset(l - 5f, (t + b) / 2 - e), Size(10f, e * 2), CornerRadius(5f))
            drawRoundRect(Color.White, Offset(r - 5f, (t + b) / 2 - e), Size(10f, e * 2), CornerRadius(5f))
        }
    }
}

/** Pure function: moves/resizes a normalised crop rect; [aNorm] = target width/height in normalised units. */
fun updateRect(r: CropRect, handle: Int, dx: Float, dy: Float, aNorm: Float?): CropRect {
    val minSize = 0.08f
    if (handle == 4) {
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
        5 -> t = (t + dy).coerceIn(0f, b - minSize)
        6 -> rr = (rr + dx).coerceIn(l + minSize, 1f)
        7 -> b = (b + dy).coerceIn(t + minSize, 1f)
        8 -> l = (l + dx).coerceIn(0f, rr - minSize)
        else -> return r
    }
    if (aNorm != null && aNorm > 0f) {
        if (handle == 5 || handle == 7) {
            var h = b - t
            var w = h * aNorm
            if (w > 1f) { w = 1f; h = w / aNorm; if (handle == 5) t = b - h else b = t + h }
            val cx = (r.l + r.r) / 2
            l = (cx - w / 2).coerceIn(0f, 1f - w); rr = l + w
        } else {
            var w = rr - l
            var h = w / aNorm
            val maxH = when (handle) { 0, 1 -> b; 2, 3 -> 1f - t; else -> 1f }
            if (h > maxH) { h = maxH; w = h * aNorm }
            if (handle == 0 || handle == 2 || handle == 8) l = rr - w else rr = l + w
            when (handle) {
                0, 1 -> t = b - h
                2, 3 -> b = t + h
                else -> {
                    val cy = (r.t + r.b) / 2
                    t = (cy - h / 2).coerceIn(0f, 1f - h); b = t + h
                }
            }
        }
    }
    if (abs(rr - l) < minSize || abs(b - t) < minSize) return r
    return CropRect(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), rr.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}
