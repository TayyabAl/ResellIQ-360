package com.saleone.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavHostController
import com.saleone.core.Money
import com.saleone.data.ProductEntity
import com.saleone.media.ReelData
import com.saleone.media.ReelMaker
import com.saleone.media.ReelStyle
import com.saleone.ui.Field
import com.saleone.ui.LocalApp
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.Thumb
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** REEL MAKER — turns product photos into a 9:16 video for FB / Instagram reels and WhatsApp status. */
@Composable
fun ReelScreen(nav: NavHostController, pid: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val maker = remember { ReelMaker(ctx) }
    var product by remember { mutableStateOf<ProductEntity?>(null) }
    val chosen = remember { mutableStateListOf<String>() }
    val bitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    var style by remember { mutableStateOf(ReelStyle.BLUE) }
    var headline by remember { mutableStateOf(s.posterBadge.ifBlank { "Mega Sale" }) }
    var cta by remember { mutableStateOf("Order now on WhatsApp") }
    var features by remember { mutableStateOf("") }
    var was by remember { mutableStateOf<String?>(null) }
    var t by remember { mutableFloatStateOf(2.5f) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var video by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(pid) {
        val p = app.repo.getProduct(pid) ?: return@LaunchedEffect
        product = p
        chosen.addAll(p.imageList.take(4))
        features = p.specList.filterNot { it.first.isBlank() }.take(4).joinToString("\n") { "${it.first}: ${it.second}".take(34) }
        val price = p.myPrice
        // WAS only from a real earlier / market price on a supplier site
        was = app.db.sources().forProduct(pid).mapNotNull { it.oldPrice }.filter { price != null && it > price }.maxOrNull()?.let { Money.format(it) }
    }
    LaunchedEffect(chosen.toList()) {
        chosen.filterNot { bitmaps.containsKey(it) }.forEach { ref ->
            withContext(Dispatchers.IO) { app.images.load(ref, 1080) }?.let { bitmaps[ref] = it }
        }
    }

    fun data(): ReelData {
        val p = product
        return ReelData(
            headline = headline, title = p?.title?.take(70) ?: "",
            price = p?.myPrice?.let { Money.format(it) } ?: "",
            was = was, cta = cta,
            contact = listOf(s.phone, s.city).filter { it.isNotBlank() }.joinToString("  •  "),
            features = features.lines().map { it.trim() }.filter { it.isNotEmpty() }
        )
    }
    val slides = chosen.mapNotNull { bitmaps[it] }
    LaunchedEffect(slides.size, style, headline, cta, features, t, was) {
        if (slides.isEmpty()) return@LaunchedEffect
        val d = data()
        preview = withContext(Dispatchers.Default) { maker.preview(t, slides, d, style) }
    }

    Screen(title = tr("Reel maker", "Reel maker"), subtitle = tr("9:16 video for Reels, Stories & WhatsApp status", "Reels, Stories aur WhatsApp status ki video"), onBack = { job?.cancel(); nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Preview or finished video
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.width(210.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
                    val v = video
                    if (v != null) AndroidView(factory = { c ->
                        VideoView(c).apply {
                            setVideoURI(Uri.fromFile(v))
                            setOnPreparedListener { mp -> mp.isLooping = true; start() }
                        }
                    }, update = { vv -> if (vv.tag != v.path) { vv.tag = v.path; vv.setVideoURI(Uri.fromFile(v)); vv.start() } }, modifier = Modifier.fillMaxSize())
                    else preview?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                }
            }
            if (video == null && slides.isNotEmpty()) {
                val total = maker.durationSec(slides.size)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Scrub", "Dekhein"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(52.dp))
                    Slider(value = t.coerceAtMost(total), onValueChange = { t = it }, valueRange = 0f..total, modifier = Modifier.weight(1f))
                    Text("%.0fs".format(total), style = MaterialTheme.typography.labelMedium)
                }
            }
            progress?.let { pr ->
                Column {
                    LinearProgressIndicator(progress = { pr }, modifier = Modifier.fillMaxWidth())
                    Text(tr("Making video… ${(pr * 100).toInt()}%", "Video ban rahi hai… ${(pr * 100).toInt()}%"), style = MaterialTheme.typography.labelMedium)
                }
            }
            val v = video
            if (v != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { ctx.startActivity(app.images.shareIntent(listOf(v), "video/mp4")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(6.dp)); Text(tr("Share", "Share"))
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { app.images.videoToGallery(v) } != null
                            ctx.toast(if (ok) tr0(s.uiLanguage, "Saved to Movies/SaleOne", "Movies/SaleOne mein save") else "Could not save")
                        }
                    }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Download, null); Spacer(Modifier.width(6.dp)); Text(tr("Save", "Save")) }
                }
                OutlinedButton(onClick = { video = null }, modifier = Modifier.fillMaxWidth()) { Text(tr("Edit again", "Dobara edit")) }
            }

            if (video == null) {
                SCard {
                    Text(tr("Photos (tap to choose, up to 6)", "Photos (tap karke chunein, 6 tak)"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        product?.imageList?.forEach { ref ->
                            val on = ref in chosen
                            Box(Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                .clickable { if (on) chosen.remove(ref) else if (chosen.size < 6) chosen.add(ref) }) {
                                Thumb(ref, 72.dp)
                                if (on) Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).background(Color.White, RoundedCornerShape(50)))
                            }
                        }
                    }
                    if (product?.imageList.isNullOrEmpty()) Text(tr("This product has no photos yet.", "Is product ki abhi koi photo nahi."), style = MaterialTheme.typography.bodySmall)
                }
                SCard {
                    Text(tr("Style", "Style"), style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReelStyle.entries.forEach { st -> FilterChip(selected = style == st, onClick = { style = st }, label = { Text(st.label) }) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Field(headline, { headline = it.take(24) }, tr("Opening headline", "Shuru ki heading"))
                    Spacer(Modifier.height(6.dp))
                    Field(features, { features = it }, tr("Feature per photo (one per line)", "Har photo ki khoobi (har line alag)"), singleLine = false, minLines = 3)
                    Spacer(Modifier.height(6.dp))
                    Field(cta, { cta = it.take(32) }, tr("Ending call to action", "Aakhir mein call to action"))
                    if (was != null) Text(tr("Old price $was is shown crossed out (from the supplier website).", "Purani price $was kati hui dikhegi (supplier website se)."),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                Button(
                    onClick = {
                        val sl = slides
                        if (sl.isEmpty()) { ctx.toast(tr0(s.uiLanguage, "Choose at least one photo", "Kam az kam ek photo chunein")); return@Button }
                        val out = File(app.images.outDir, "reel_${product?.sku ?: "saleone"}_${System.currentTimeMillis()}.mp4")
                        val d = data()
                        progress = 0f
                        job = scope.launch {
                            val r = runCatching { maker.make(sl, d, style, out) { p -> progress = p } }
                            progress = null
                            r.onSuccess { video = it; product?.let { p -> app.repo.log("IMAGE", "Reel video created for ${p.title}", p.id) } }
                                .onFailure { e -> ctx.toast("Video error: ${e.message?.take(120)}") }
                        }
                    },
                    enabled = progress == null && slides.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Icon(Icons.Outlined.Movie, null); Spacer(Modifier.width(8.dp)); Text(tr("Make video", "Video banayein")) }
                Text(tr("Tip: post the reel on your Facebook page and Instagram, and as WhatsApp status. Add music inside the Facebook / Instagram app when posting.",
                    "Tip: reel ko Facebook page, Instagram aur WhatsApp status par lagayein. Music post karte waqt Facebook / Instagram app ke andar add karein."),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en
