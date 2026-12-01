package com.saleone.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Money
import com.saleone.data.ProductEntity
import com.saleone.domain.TrendScore
import com.saleone.media.BadgeLayer
import com.saleone.media.BadgeShape
import com.saleone.media.BgRemover
import com.saleone.media.BgResult
import com.saleone.media.ImageLayer
import com.saleone.media.Layer
import com.saleone.media.Poster
import com.saleone.media.PosterData
import com.saleone.media.PosterRenderer
import com.saleone.media.PosterSize
import com.saleone.media.PosterTemplates
import com.saleone.media.TextLayer
import com.saleone.media.Weight
import com.saleone.ui.LocalApp
import com.saleone.ui.Thumb
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Color as AColor

private enum class Tool(val en: String, val ur: String) {
    TEMPLATES("Templates", "Templates"), TEXT("Text", "Text"), ELEMENTS("Elements", "Elements"), PHOTOS("Photos", "Photos"), BACKGROUND("Background", "Background"), SIZE("Size", "Size")
}

/** POSTER STUDIO — Canva-style layered editor for Marketplace / WhatsApp / Story posters. */
@Composable
fun PosterStudioScreen(nav: NavHostController, pid: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val renderer = remember { PosterRenderer(ctx) }
    val images = remember { mutableStateMapOf<String, Bitmap>() }
    val loadingRefs = remember { mutableStateListOf<String>() }
    var product by remember { mutableStateOf<ProductEntity?>(null) }
    var data by remember { mutableStateOf<PosterData?>(null) }
    var poster by remember { mutableStateOf<Poster?>(null) }
    var selected by remember { mutableStateOf<Long?>(null) }
    var tool by remember { mutableStateOf(Tool.TEMPLATES) }
    val undo = remember { mutableStateListOf<Poster>() }
    var busy by remember { mutableStateOf<String?>(null) }
    var thumbs by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var redraw by remember { mutableIntStateOf(0) }

    fun snapshot() { poster?.let { undo.add(it); if (undo.size > 30) undo.removeAt(0) } }
    fun edit(change: (Poster) -> Poster) { val p = poster ?: return; snapshot(); poster = change(p) }
    fun updateLayer(id: Long, change: (Layer) -> Layer) = edit { p -> p.copy(layers = p.layers.map { if (it.id == id) change(it) else it }) }

    /** Loads an image (and its AI cut-out) for a layer reference. */
    fun ensureImage(ref: String, cutout: Boolean) {
        if (ref in loadingRefs) return
        if (images.containsKey(ref) && (!cutout || images.containsKey("cut:$ref"))) return
        loadingRefs.add(ref)
        scope.launch {
            val bmp = images[ref] ?: withContext(Dispatchers.IO) { app.images.load(ref, 1280) }
            if (bmp != null) {
                images[ref] = bmp
                if (cutout && !images.containsKey("cut:$ref")) {
                    when (val r = BgRemover.cutout(bmp)) {
                        is BgResult.Ok -> images["cut:$ref"] = r.cutout
                        is BgResult.Fail -> ctx.toast(r.message)
                    }
                }
            }
            loadingRefs.remove(ref)
            redraw++
        }
    }

    // Load product and build the first poster
    LaunchedEffect(pid) {
        val p = if (pid > 0) app.repo.getProduct(pid) else null
        product = p
        val srcs = if (pid > 0) app.db.sources().forProduct(pid) else emptyList()
        val price = p?.myPrice
        // WAS only from a real earlier / market price found on a supplier website
        val was = srcs.mapNotNull { it.oldPrice }.filter { price != null && it > price }.maxOrNull()
        val d = PosterData(
            title = p?.title ?: "Your product",
            price = price?.let { Money.format(it) } ?: "Rs —",
            was = was?.let { Money.format(it) },
            image = p?.imageList?.firstOrNull(),
            business = s.businessName, phone = s.phone, city = s.city, badge = s.posterBadge,
            discountPct = TrendScore.discountPct(price, was)
        )
        data = d
        poster = PosterTemplates.all.first().build(PosterSize.SQUARE, d)
    }
    // Load every image used by layers
    LaunchedEffect(poster?.layers?.filterIsInstance<ImageLayer>()?.map { it.ref to it.cutout }) {
        poster?.layers?.filterIsInstance<ImageLayer>()?.forEach { ensureImage(it.ref, it.cutout) }
    }
    // Template thumbnails (small renders with the real product image)
    LaunchedEffect(data, images.size, poster?.size) {
        val d = data ?: return@LaunchedEffect
        val size = poster?.size ?: PosterSize.SQUARE
        thumbs = withContext(Dispatchers.Default) {
            PosterTemplates.all.associate { t -> t.id to renderer.render(t.build(size, d), images.toMap(), 0.16f) }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ref = withContext(Dispatchers.IO) { app.images.importPicked(uri) } ?: return@launch
            val p = poster ?: return@launch
            edit { it.copy(layers = it.layers + ImageLayer(p.nextId, ref, p.w / 2, p.h / 2, p.w * 0.5f)) }
            selected = p.nextId
        }
    }

    suspend fun export(): java.io.File? {
        val p = poster ?: return null
        busy = tr0(s.uiLanguage, "Creating poster…", "Poster ban raha hai…")
        val file = withContext(Dispatchers.Default) {
            val bmp = renderer.render(p, images.toMap())
            app.images.saveJpeg(bmp, "poster_${System.currentTimeMillis()}")
        }
        busy = null
        return file
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF1C1E21))) {
        // ---------- top bar
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
            Text(tr("Poster Studio", "Poster Studio"), color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { if (undo.isNotEmpty()) { poster = undo.removeAt(undo.lastIndex); selected = null } }, enabled = undo.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Outlined.Undo, "Undo", tint = if (undo.isNotEmpty()) Color.White else Color.Gray)
            }
            IconButton(onClick = {
                scope.launch {
                    val f = export() ?: return@launch
                    ctx.startActivity(app.images.shareIntent(listOf(f), "image/jpeg"))
                }
            }) { Icon(Icons.Outlined.Share, "Share", tint = Color.White) }
            TextButton(onClick = {
                scope.launch {
                    val f = export() ?: return@launch
                    if (!app.images.openInCanva(f)) {
                        ctx.toast(tr0(s.uiLanguage, "Canva is not installed — opening Play Store", "Canva install nahi — Play Store khul raha hai"))
                        ctx.startActivity(app.images.canvaStoreIntent())
                    }
                }
            }) { Text("Canva", color = Color(0xFF00C4CC), fontWeight = FontWeight.Bold) }
            Button(onClick = {
                scope.launch {
                    val f = export() ?: return@launch
                    withContext(Dispatchers.IO) { app.images.toGallery(f) }
                    product?.let { pr ->
                        val cur = app.repo.getProduct(pr.id)
                        if (cur != null) app.repo.saveProduct(cur.copy(images = (listOf(android.net.Uri.fromFile(f).toString()) + cur.imageList).distinct().joinToString("\n")))
                        app.repo.log("IMAGE", "Poster created for ${pr.title}", pr.id)
                        poster?.let { pp ->
                            app.intel.savePoster(com.saleone.data.PosterRecord(productId = pr.id, template = pp.template.ifBlank { "mega_sale" }, size = pp.size.name,
                                bg = bgToString(pp.bg), file = f.path, price = cur?.myPrice ?: pr.myPrice, createdAt = System.currentTimeMillis(), stale = false))
                        }
                    }
                    ctx.toast(tr0(s.uiLanguage, "Saved to gallery and listing photos", "Gallery aur listing photos mein save ho gaya"))
                }
            }, modifier = Modifier.padding(end = 6.dp)) { Text(tr("Save", "Save")) }
        }

        // ---------- canvas
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            val p = poster
            if (p == null) CircularProgressIndicator(color = Color.White)
            else {
                Canvas(
                    Modifier.aspectRatio(p.w / p.h)
                        .pointerInput(p.size) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val cur = poster ?: return@awaitEachGesture
                                val k = cur.w / size.width
                                val hitLayer = renderer.hit(cur, down.position.x * k, down.position.y * k, images)
                                var target = hitLayer?.id ?: selected
                                if (hitLayer != null) selected = hitLayer.id
                                var moved = 0f
                                var snapped = false
                                do {
                                    val ev = awaitPointerEvent()
                                    val pan = ev.calculatePan(); val zoom = ev.calculateZoom(); val rot = ev.calculateRotation()
                                    moved += pan.getDistance()
                                    val t = target
                                    if (t != null && (pan != Offset.Zero || zoom != 1f || rot != 0f) && (hitLayer != null || ev.changes.size > 1)) {
                                        if (!snapped) { snapshot(); snapped = true }
                                        val pp = poster ?: break
                                        poster = pp.copy(layers = pp.layers.map { l ->
                                            if (l.id != t) l else l.transformed(
                                                (l.cx + pan.x * k).coerceIn(0f, pp.w), (l.cy + pan.y * k).coerceIn(0f, pp.h),
                                                (l.scale * zoom).coerceIn(0.15f, 6f), l.rotation + rot
                                            )
                                        })
                                        ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } while (ev.changes.any { it.pressed })
                                if (hitLayer == null && moved < 12f) { selected = null; target = null }
                            }
                        }
                ) {
                    if (redraw < 0) return@Canvas
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        nc.save()
                        nc.scale(size.width / p.w, size.height / p.h)
                        renderer.draw(nc, p, images, selected)
                        nc.restore()
                    }
                }
            }
            if (busy != null || loadingRefs.isNotEmpty()) Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopCenter)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(busy ?: tr("AI is cutting out the product…", "AI product alag kar raha hai…"), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // ---------- panel
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
            Column(Modifier.navigationBarsPadding()) {
                val p = poster
                val sel = p?.layers?.firstOrNull { it.id == selected }
                if (p != null && sel != null) LayerBar(sel,
                    onDelete = { edit { it.copy(layers = it.layers.filterNot { l -> l.id == sel.id }) }; selected = null },
                    onDuplicate = { val nid = p.nextId; edit { it.copy(layers = it.layers + sel.withId(nid).transformed(sel.cx + p.w * 0.04f, sel.cy + p.w * 0.04f, sel.scale, sel.rotation)) }; selected = nid },
                    onFront = { edit { it.copy(layers = it.layers.filterNot { l -> l.id == sel.id } + sel) } },
                    onBack = { edit { it.copy(layers = listOf(sel) + it.layers.filterNot { l -> l.id == sel.id }) } },
                    onCutout = if (sel is ImageLayer) ({ updateLayer(sel.id) { (it as ImageLayer).copy(cutout = !sel.cutout) } }) else null,
                    cutoutOn = (sel as? ImageLayer)?.cutout == true
                )
                if (p != null && sel is TextLayer) TextEditor(sel) { change -> updateLayer(sel.id) { change(it as TextLayer) } }
                else if (p != null && sel is BadgeLayer) BadgeEditor(sel) { change -> updateLayer(sel.id) { change(it as BadgeLayer) } }
                else {
                    TabRow(selectedTabIndex = tool.ordinal, containerColor = MaterialTheme.colorScheme.surface) {
                        Tool.entries.forEach { t -> Tab(selected = tool == t, onClick = { tool = t }, text = { Text(tr(t.en, t.ur), style = MaterialTheme.typography.labelSmall, maxLines = 1) }) }
                    }
                    Box(Modifier.height(132.dp).fillMaxWidth()) {
                        if (p != null) when (tool) {
                            Tool.TEMPLATES -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PosterTemplates.all.forEach { t ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                                        val d = data ?: return@clickable
                                        snapshot(); poster = t.build(p.size, d); selected = null
                                    }) {
                                        val th = thumbs[t.id]
                                        Box(Modifier.size(86.dp).clip(RoundedCornerShape(10.dp)).border(if (p.template == t.id) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)).background(Color(0xFFE4E6EB))) {
                                            if (th != null) Image(th.asImageBitmap(), null, Modifier.fillMaxSize())
                                        }
                                        Text(t.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                            Tool.TEXT -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val d = data
                                listOf(
                                    Triple(tr("Heading", "Heading"), 0.09f, Weight.BOLD) to "SALE",
                                    Triple(tr("Price", "Price"), 0.08f, Weight.BOLD) to (d?.price ?: "Rs 0"),
                                    Triple(tr("Old price (WAS)", "Purani price"), 0.045f, Weight.MEDIUM) to (d?.was ?: ""),
                                    Triple(tr("Body text", "Body text"), 0.045f, Weight.MEDIUM) to (d?.title ?: "Text"),
                                    Triple(tr("Contact", "Contact"), 0.036f, Weight.MEDIUM) to listOf(s.phone, s.city).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "WhatsApp" }
                                ).forEach { (spec, text) ->
                                    val (label, size, weight) = spec
                                    val isWas = label.contains("WAS") || label.contains("Purani")
                                    PresetChip(label, enabled = !(isWas && text.isBlank())) {
                                        val nid = p.nextId
                                        edit { it.copy(layers = it.layers + TextLayer(nid, text.ifBlank { "Text" }, p.w / 2, p.h / 2, p.w * size,
                                            if (p.bg.c1 == AColor.WHITE || p.bg.c1 == AColor.parseColor("#F0F2F5") || p.bg.c1 == AColor.parseColor("#FFE066")) AColor.parseColor("#111111") else AColor.WHITE,
                                            weight, p.w * 0.86f, strike = isWas)) }
                                        selected = nid
                                    }
                                }
                            }
                            Tool.ELEMENTS -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                val d = data
                                val list = buildList {
                                    if ((d?.discountPct ?: 0) > 0) add(BadgeSpec("-${d!!.discountPct}%", "OFF", BadgeShape.BURST, AColor.parseColor("#FFD43B"), AColor.parseColor("#C1121F"), 0.2f))
                                    add(BadgeSpec("SALE", "", BadgeShape.CIRCLE, AColor.parseColor("#E41E3F"), AColor.WHITE, 0.18f))
                                    add(BadgeSpec("Cash on Delivery", "", BadgeShape.PILL, AColor.parseColor("#18B47B"), AColor.WHITE, 0.5f))
                                    add(BadgeSpec("Free Delivery", "", BadgeShape.RIBBON, AColor.parseColor("#1146E0"), AColor.WHITE, 0.5f))
                                    add(BadgeSpec("Limited Stock", "", BadgeShape.PILL, AColor.parseColor("#111111"), AColor.parseColor("#FFD43B"), 0.44f))
                                    add(BadgeSpec("NEW", "", BadgeShape.BURST, AColor.parseColor("#7B2FF7"), AColor.WHITE, 0.17f))
                                    add(BadgeSpec("Warranty", "", BadgeShape.PILL, AColor.WHITE, AColor.parseColor("#1146E0"), 0.36f))
                                    add(BadgeSpec("Original", "100%", BadgeShape.CIRCLE, AColor.parseColor("#F5C04A"), AColor.parseColor("#111111"), 0.18f))
                                }
                                list.forEach { b ->
                                    PresetChip(b.text + if (b.sub.isNotBlank()) " ${b.sub}" else "") {
                                        val nid = p.nextId
                                        edit { it.copy(layers = it.layers + BadgeLayer(nid, b.text, b.sub, p.w * 0.5f, p.h * 0.5f, p.w * b.size, b.shape, b.color, b.textColor)) }
                                        selected = nid
                                    }
                                }
                            }
                            Tool.PHOTOS -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.size(86.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(Icons.Outlined.AddPhotoAlternate, null)
                                    Text(tr("Gallery", "Gallery"), style = MaterialTheme.typography.labelSmall)
                                }
                                product?.imageList?.take(10)?.forEach { ref ->
                                    Box(Modifier.size(86.dp).clip(RoundedCornerShape(10.dp)).clickable {
                                        val nid = p.nextId
                                        edit { it.copy(layers = it.layers + ImageLayer(nid, ref, p.w / 2, p.h / 2, p.w * 0.5f)) }
                                        selected = nid
                                    }) { Thumb(ref, 86.dp) }
                                }
                            }
                            Tool.BACKGROUND -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PosterTemplates.backgrounds.forEach { bg ->
                                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))
                                        .border(if (p.bg == bg) 3.dp else 1.dp, if (p.bg == bg) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(bg.c1), Color(bg.c2))))
                                        .clickable { edit { it.copy(bg = bg) } })
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(0 to tr("Plain", "Saada"), 1 to tr("Circles", "Circles"), 2 to tr("Dots", "Dots"), 3 to tr("Stripes", "Stripes")).forEach { (pat, label) ->
                                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (p.bg.pattern == pat) FontWeight.Bold else FontWeight.Normal,
                                            color = if (p.bg.pattern == pat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.clickable { edit { it.copy(bg = it.bg.copy(pattern = pat)) } })
                                    }
                                }
                            }
                            Tool.SIZE -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PosterSize.entries.forEach { sz ->
                                        FilterChip(selected = p.size == sz, onClick = {
                                            val d = data ?: return@FilterChip
                                            snapshot(); poster = PosterTemplates.byId(p.template).build(sz, d).copy(bg = p.bg); selected = null
                                        }, label = { Text(sz.label) })
                                    }
                                }
                                Text(tr("1:1 for Marketplace, 4:5 for Facebook feed, 9:16 for WhatsApp / FB stories. Changing size rebuilds the template.",
                                    "1:1 Marketplace ke liye, 4:5 Facebook feed, 9:16 WhatsApp / FB story. Size badalne se template dobara banta hai."),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BadgeSpec(val text: String, val sub: String, val shape: BadgeShape, val color: Int, val textColor: Int, val size: Float)

@Composable
private fun PresetChip(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)) }
}

@Composable
private fun LayerBar(l: Layer, onDelete: () -> Unit, onDuplicate: () -> Unit, onFront: () -> Unit, onBack: () -> Unit, onCutout: (() -> Unit)?, cutoutOn: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(when (l) { is ImageLayer -> tr("Photo", "Photo"); is TextLayer -> tr("Text", "Text"); is BadgeLayer -> tr("Badge", "Badge") },
            style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp).weight(1f))
        if (onCutout != null) TextButton(onClick = onCutout) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
            Text(if (cutoutOn) tr("Cut-out on", "Cut-out on") else tr("Cut-out off", "Cut-out off"))
        }
        IconButton(onClick = onFront) { Icon(Icons.Outlined.FlipToFront, "Bring to front") }
        IconButton(onClick = onBack) { Icon(Icons.Outlined.FlipToBack, "Send to back") }
        IconButton(onClick = onDuplicate) { Icon(Icons.Outlined.ContentCopy, "Duplicate") }
        IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Swatches(current: Int, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PosterTemplates.swatches.forEach { c ->
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                .border(if (c == current) 3.dp else 1.dp, if (c == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { onPick(c) })
        }
    }
}

@Composable
private fun TextEditor(l: TextLayer, change: ((TextLayer) -> TextLayer) -> Unit) {
    var text by remember(l.id) { mutableStateOf(l.text) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(text, { text = it; change { t -> t.copy(text = it.ifBlank { " " }) } }, modifier = Modifier.fillMaxWidth(), maxLines = 3,
            textStyle = MaterialTheme.typography.bodyMedium)
        Swatches(l.color) { c -> change { it.copy(color = c) } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Weight.entries.forEach { w -> FilterChip(selected = l.weight == w, onClick = { change { it.copy(weight = w) } }, label = { Text(w.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }) }
            FilterChip(selected = l.bg != null, onClick = { change { it.copy(bg = if (it.bg == null) AColor.parseColor("#FFD43B") else null) } }, label = { Text(tr("Highlight", "Highlight")) })
            FilterChip(selected = l.strike, onClick = { change { it.copy(strike = !it.strike) } }, label = { Text(tr("Strike", "Strike")) })
            FilterChip(selected = l.shadow, onClick = { change { it.copy(shadow = !it.shadow) } }, label = { Text(tr("Shadow", "Shadow")) })
        }
        if (l.bg != null) Swatches(l.bg) { c -> change { it.copy(bg = c) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Size", "Size"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(44.dp))
            Slider(value = l.scale, onValueChange = { v -> change { it.copy(scale = v) } }, valueRange = 0.3f..3f, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun BadgeEditor(l: BadgeLayer, change: ((BadgeLayer) -> BadgeLayer) -> Unit) {
    var text by remember(l.id) { mutableStateOf(l.text) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(text, { text = it; change { b -> b.copy(text = it) } }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Text(tr("Badge colour", "Badge ka rang"), style = MaterialTheme.typography.labelMedium)
        Swatches(l.color) { c -> change { it.copy(color = c) } }
        Text(tr("Text colour", "Text ka rang"), style = MaterialTheme.typography.labelMedium)
        Swatches(l.textColor) { c -> change { it.copy(textColor = c) } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            BadgeShape.entries.forEach { sh -> FilterChip(selected = l.shape == sh, onClick = { change { it.copy(shape = sh) } }, label = { Text(sh.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }) }
        }
    }
}

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en
