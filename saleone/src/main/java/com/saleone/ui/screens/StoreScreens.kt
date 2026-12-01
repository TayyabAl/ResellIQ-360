package com.saleone.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.SaleOneApp
import com.saleone.core.Dates
import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.PosterRecord
import com.saleone.data.ProductEntity
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.domain.TrendScore
import com.saleone.media.BgKind
import com.saleone.media.BgRemover
import com.saleone.media.BgResult
import com.saleone.media.ImageLayer
import com.saleone.media.Poster
import com.saleone.media.PosterBg
import com.saleone.media.PosterData
import com.saleone.media.PosterRenderer
import com.saleone.media.PosterSize
import com.saleone.media.PosterTemplates
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ------------------------------------------------------------------ shared poster helpers

/** Poster data for a product. WAS only from a real earlier / market price on a supplier site. */
suspend fun posterDataFor(app: SaleOneApp, p: ProductEntity, s: AppSettings): PosterData {
    val price = p.myPrice
    val was = app.db.sources().forProduct(p.id).mapNotNull { it.oldPrice }.filter { price != null && it > price }.maxOrNull()
    return PosterData(
        title = p.title, price = price?.let { Money.format(it) } ?: "Rs —", was = was?.let { Money.format(it) },
        image = p.imageList.firstOrNull { !it.contains("poster_") } ?: p.imageList.firstOrNull(),
        business = s.businessName, phone = s.phone, city = s.city, badge = s.posterBadge, discountPct = TrendScore.discountPct(price, was)
    )
}

fun bgToString(b: PosterBg) = "${b.kind.name}|${b.c1}|${b.c2}|${b.pattern}"
fun bgFromString(v: String): PosterBg? = runCatching {
    val p = v.split('|'); PosterBg(BgKind.valueOf(p[0]), p[1].toInt(), p[2].toInt(), p[3].toInt())
}.getOrNull()

/** Re-makes a saved poster with the product's current price (auto poster update). */
suspend fun remakePoster(app: SaleOneApp, rec: PosterRecord, renderer: PosterRenderer): File? {
    val p = app.repo.getProduct(rec.productId) ?: return null
    val s = app.settings.current
    val size = runCatching { PosterSize.valueOf(rec.size) }.getOrDefault(PosterSize.SQUARE)
    var poster: Poster = PosterTemplates.byId(rec.template).build(size, posterDataFor(app, p, s))
    bgFromString(rec.bg)?.let { poster = poster.copy(bg = it) }
    val images = HashMap<String, Bitmap>()
    for (l in poster.layers.filterIsInstance<ImageLayer>()) {
        val b = withContext(Dispatchers.IO) { app.images.load(l.ref, 1280) } ?: continue
        images[l.ref] = b
        if (l.cutout) (BgRemover.cutout(b) as? BgResult.Ok)?.let { images["cut:" + l.ref] = it.cutout }
    }
    val file = withContext(Dispatchers.Default) { app.images.saveJpeg(renderer.render(poster, images), "poster_${System.currentTimeMillis()}") }
    withContext(Dispatchers.IO) { app.images.toGallery(file) }
    // Replace the old poster in the listing photos
    val oldRef = android.net.Uri.fromFile(File(rec.file)).toString()
    val newRef = android.net.Uri.fromFile(file).toString()
    val list = p.imageList.map { if (it == oldRef) newRef else it }.let { if (newRef in it) it else listOf(newRef) + it }
    app.repo.saveProduct(p.copy(images = list.distinct().joinToString("\n")))
    app.intel.updatePoster(rec.copy(file = file.path, price = p.myPrice, stale = false, createdAt = System.currentTimeMillis()))
    return file
}

// ------------------------------------------------------------------ My posters
@Composable
fun PostersScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val renderer = remember { PosterRenderer(ctx) }
    val list by app.intel.posters().collectAsState(initial = emptyList())
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val titles = rows.associate { it.id to it.title }
    var busy by remember { mutableStateOf<String?>(null) }
    val stale = list.filter { it.stale }

    Screen(title = tr("My posters", "Mere posters"), subtitle = tr("Price changed? Update posters in one tap", "Price badli? Ek tap mein posters update"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (stale.isNotEmpty()) item {
                Button(onClick = {
                    busy = tr0c(app, "Updating ${stale.size} poster(s)…", "${stale.size} posters update ho rahe hain…")
                    scope.launch {
                        var n = 0
                        stale.forEach { r -> if (runCatching { remakePoster(app, r, renderer) }.getOrNull() != null) n++ }
                        busy = null; ctx.toast("$n poster(s) updated")
                    }
                }, enabled = busy == null, modifier = Modifier.fillMaxWidth()) { Text(tr("Update all ${stale.size} with new prices", "Saare ${stale.size} nayi price ke sath update")) }
            }
            busy?.let { b -> item { Text(b, style = MaterialTheme.typography.labelMedium) } }
            if (list.isEmpty()) item {
                SCard { Text(tr("Posters you save in Poster Studio appear here. When you change a product's price, they are marked for update.", "Poster Studio mein save kiye posters yahan aayenge. Product ki price badalne par update ka nishan lag jayega."), style = MaterialTheme.typography.bodySmall) }
            }
            items(list, key = { it.id }) { r ->
                SCard(padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val bmp = remember(r.file) { runCatching { BitmapFactory.decodeFile(r.file, BitmapFactory.Options().apply { inSampleSize = 8 }) }.getOrNull() }
                        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))) else Thumb(null, 72.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(titles[r.productId] ?: "#${r.productId}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${PosterTemplates.byId(r.template).name} • ${r.size.lowercase()} • ${money(r.price)} • ${Dates.format(r.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (r.stale) Pill(tr("Old price — update", "Purani price — update karein"), Warning) else Pill(tr("Up to date", "Theek hai"), Positive)
                        }
                        Column {
                            if (r.stale) TextButton(onClick = {
                                busy = tr0c(app, "Updating…", "Update ho raha hai…")
                                scope.launch { runCatching { remakePoster(app, r, renderer) }; busy = null }
                            }, enabled = busy == null) { Text(tr("Update", "Update")) }
                            IconButton(onClick = { if (File(r.file).exists()) ctx.startActivity(app.images.shareIntent(listOf(File(r.file)), "image/jpeg")) }) { Icon(Icons.Outlined.Share, "Share") }
                            IconButton(onClick = { scope.launch { app.intel.deletePoster(r) } }) { Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
}

private fun tr0c(app: SaleOneApp, en: String, ur: String) = if (app.settings.current.uiLanguage == "UR") ur else en

// ------------------------------------------------------------------ Mini store
/** 1080×1350 store card with up to 6 products — premium white, blue and gold. */
fun storeCard(app: SaleOneApp, list: List<ProductRow>, s: AppSettings): File? {
    if (list.isEmpty()) return null
    val w = 1080; val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val blue = 0xFF1146E0.toInt(); val navy = 0xFF071F73.toInt(); val gold = 0xFFC9A227.toInt(); val ink = 0xFF0B1324.toInt()
    c.drawColor(0xFFF6F7FB.toInt())
    val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, w.toFloat(), 0f, navy, blue, Shader.TileMode.CLAMP) }
    c.drawRect(0f, 0f, w.toFloat(), 190f, head)
    c.drawRect(0f, 190f, w.toFloat(), 196f, Paint().apply { color = gold })
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 60f; isFakeBoldText = true }
    c.drawText(s.businessName.take(26), 60f, 100f, tp)
    tp.textSize = 32f; tp.isFakeBoldText = false; tp.color = 0xFFF5D77A.toInt()
    c.drawText("Today's deals • Cash on Delivery".take(52), 60f, 152f, tp)
    val cols = 2; val cellW = (w - 60 * 2 - 30) / cols; val cellH = 335
    list.take(6).forEachIndexed { i, p ->
        val x = 60f + (i % cols) * (cellW + 30); val y = 226f + (i / cols) * (cellH + 20)
        val r = RectF(x, y, x + cellW, y + cellH)
        c.drawRoundRect(r, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        c.drawRoundRect(r, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFFE7E9F0.toInt() })
        val img = p.mainImage?.let { app.images.load(it, 400) }
        if (img != null) {
            val box = RectF(x + 18, y + 18, x + cellW - 18, y + 218)
            val sc = minOf(box.width() / img.width, box.height() / img.height)
            val iw = img.width * sc; val ih = img.height * sc
            c.drawBitmap(img, null, RectF(box.centerX() - iw / 2, box.centerY() - ih / 2, box.centerX() + iw / 2, box.centerY() + ih / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 26f }
        val title = p.title.let { if (t.measureText(it) > cellW - 36) it.take(28) + "…" else it }
        c.drawText(title, x + 18, y + 258, t)
        val pr = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue; textSize = 38f; isFakeBoldText = true }
        c.drawText(Money.format(p.myPrice), x + 18, y + 306, pr)
        c.drawRect(x + 18, y + 318, x + 78, y + 322, Paint().apply { color = gold })
    }
    c.drawRect(0f, h - 110f, w.toFloat(), h - 106f, Paint().apply { color = gold })
    val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy; textSize = 40f; isFakeBoldText = true }
    val cta = if (s.phone.isNotBlank()) "Order on WhatsApp: ${s.phone}" else "Message us to order"
    c.drawText(cta, (w - f.measureText(cta)) / 2, h - 46f, f)
    return app.images.saveJpeg(bmp, "store_card_${System.currentTimeMillis()}").also { bmp.recycle() }
}

@Composable
fun MiniStoreScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val candidates = rows.filter { it.status != ProductStatus.ARCHIVED && it.myPrice != null }
    val picked = remember { mutableStateListOf<Long>() }
    var card by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }

    Screen(title = tr("Mini store", "Mini store"), subtitle = tr("A shop card for WhatsApp status and groups", "WhatsApp status aur groups ke liye shop card"), onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            card?.let { f ->
                item {
                    val bmp = remember(f) { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 }) }
                    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)))
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { ctx.startActivity(app.images.shareIntent(listOf(f), "image/jpeg", WhatsAppTexts.deals(candidates.filter { it.id in picked }, s))) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(6.dp)); Text(tr("Share", "Share"))
                        }
                        OutlinedButton(onClick = { scope.launch { withContext(Dispatchers.IO) { app.images.toGallery(f) }; ctx.toast("Saved") } }, modifier = Modifier.weight(1f)) { Text(tr("Save", "Save")) }
                    }
                }
            }
            item { SectionTitle(tr("Choose up to 6 products", "6 tak products chunein")) }
            items(candidates, key = { it.id }) { p ->
                val on = p.id in picked
                SCard(onClick = { if (on) picked.remove(p.id) else if (picked.size < 6) picked.add(p.id) }, padding = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = { if (on) picked.remove(p.id) else if (picked.size < 6) picked.add(p.id) })
                        Thumb(p.mainImage, 44.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(money(p.myPrice), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                val pr = app.repo.getProduct(p.id) ?: return@launch
                                val n = withContext(Dispatchers.IO) {
                                    var k = 0
                                    pr.imageList.take(9).forEachIndexed { i, ref ->
                                        runCatching {
                                            val b = app.images.load(ref, 1080) ?: return@runCatching
                                            val f = app.images.saveJpeg(app.images.square(b), "${pr.sku}_mp_$i")
                                            if (app.images.toGallery(f, "SaleOne/${pr.sku}") != null) k++
                                        }
                                    }
                                    k
                                }
                                ctx.toast(tr0c(app, "$n photos in Pictures/SaleOne/${pr.sku} — pick them in Marketplace", "$n photos Pictures/SaleOne/${pr.sku} mein — Marketplace mein chunein"))
                            }
                        }) { Text(tr("Photo pack", "Photo pack")) }
                    }
                }
            }
            item {
                Button(onClick = {
                    val list = candidates.filter { it.id in picked }.ifEmpty { candidates.take(6) }
                    busy = true
                    scope.launch { card = withContext(Dispatchers.IO) { storeCard(app, list, s) }; busy = false }
                }, enabled = !busy && candidates.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (busy) tr("Making…", "Ban raha hai…") else tr("Make shop card", "Shop card banayein"))
                }
            }
        }
    }
}
