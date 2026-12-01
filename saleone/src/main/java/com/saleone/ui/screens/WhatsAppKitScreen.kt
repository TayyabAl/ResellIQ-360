package com.saleone.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Money
import com.saleone.data.AppSettings
import com.saleone.data.ProductEntity
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.ui.Dropdown
import com.saleone.ui.Field
import com.saleone.ui.LocalApp
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.Thumb
import com.saleone.ui.copy
import com.saleone.ui.money
import com.saleone.ui.toast
import com.saleone.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/** Builds WhatsApp texts. Uses WhatsApp *bold* formatting. */
object WhatsAppTexts {
    fun deals(rows: List<ProductRow>, s: AppSettings): String = buildString {
        appendLine("*${s.businessName} — Today's deals*")
        appendLine()
        rows.forEachIndexed { i, p ->
            appendLine("${i + 1}. *${p.title.take(60)}*")
            appendLine("   Price: ${p.myPrice?.let { Money.format(it) } ?: "Message for price"}")
        }
        appendLine()
        appendLine("Cash on Delivery • ${s.deliveryText}")
        if (s.phone.isNotBlank()) appendLine("Order / WhatsApp: ${s.phone}")
        if (s.city.isNotBlank()) append("Location: ${s.city}")
    }.trim()

    fun replies(p: ProductEntity, s: AppSettings, ur: Boolean): List<Pair<String, String>> {
        val price = p.myPrice?.let { Money.format(it) } ?: "—"
        val title = p.title.take(70)
        val warranty = p.specList.firstOrNull { it.first.contains("warranty", true) }?.second
        val del = Money.format(s.deliveryCost)
        return if (ur) listOfNotNull(
            "Price" to "Ji, $title ki price $price hai. Cash on Delivery available hai — parcel milne par payment.",
            "Available" to "Ji bilkul available hai. Order ke liye apna naam, poora address aur phone number bhej dein.",
            "Delivery" to "Delivery poore Pakistan mein 2-4 din mein hoti hai. ${s.deliveryText}.",
            "COD" to "Ji Cash on Delivery hai. Parcel aap ke haath mein aane par payment karein.",
            warranty?.let { "Warranty" to "Is par $it warranty hai." },
            "Location" to "Hum ${s.city.ifBlank { "Pakistan" }} se hain aur poore Pakistan mein delivery karte hain.",
            "Best price" to "Ye is product ki best price hai. Aaj order karein to kal tak dispatch ho jayega.",
            "Confirm order" to "Order confirm karne ke liye: \n1) Naam \n2) Poora address \n3) Phone number \nProduct: $title — $price (COD)",
            "Follow-up" to "Assalam o Alaikum! Aap ne $title ke baare mein poocha tha. Stock limited hai — kya order confirm kar doon?",
            "Thank you" to "Order ka shukriya! Aap ka parcel dispatch ho gaya hai. Tracking number jaldi bhej doonga."
        ) else listOfNotNull(
            "Price" to "Hi! The price of $title is $price. Cash on Delivery is available — pay when you receive it.",
            "Available" to "Yes, it is available. To order, please send your name, full address and phone number.",
            "Delivery" to "We deliver all over Pakistan in 2-4 days. Delivery charges about $del.",
            "COD" to "Yes, Cash on Delivery. You pay when the parcel is in your hands.",
            warranty?.let { "Warranty" to "It comes with $it warranty." },
            "Location" to "We are based in ${s.city.ifBlank { "Pakistan" }} and deliver all over Pakistan.",
            "Best price" to "This is our best price. Order today and it will be dispatched by tomorrow.",
            "Confirm order" to "To confirm your order please send:\n1) Name\n2) Full address\n3) Phone number\nProduct: $title — $price (COD)",
            "Follow-up" to "Hi! You asked about $title. Stock is limited — shall I confirm your order?",
            "Thank you" to "Thank you for your order! Your parcel has been dispatched. I will send the tracking number shortly."
        )
    }

    fun waLink(phone: String, text: String): String {
        val n = waNumber(phone)
        val t = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        return if (n.isBlank()) "https://wa.me/?text=$t" else "https://wa.me/$n?text=$t"
    }
}

/** WHATSAPP SALES KIT — deals broadcast with photos, and ready replies per product. */
@Composable
fun WhatsAppKitScreen(nav: NavHostController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Screen(title = tr("WhatsApp sales kit", "WhatsApp sales kit"), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(tr("Deals broadcast", "Deals bhejein")) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(tr("Ready replies", "Tayyar jawab")) })
            }
            if (tab == 0) DealsBroadcast() else ProductReplies()
        }
    }
}

@Composable
private fun DealsBroadcast() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val candidates = rows.filter { it.status != ProductStatus.ARCHIVED && it.myPrice != null && (stageOf(it) == Stage.LIVE || stageOf(it) == Stage.READY) }
    val picked = remember { mutableStateListOf<Long>() }
    var busy by remember { mutableStateOf(false) }
    val chosen = candidates.filter { it.id in picked }
    val text = WhatsAppTexts.deals(chosen.ifEmpty { candidates.take(5) }, s)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(tr("Pick up to 10 products. Photos and the message go together — choose \"My status\" in WhatsApp for status, or a broadcast list / group.",
                "10 tak products chunein. Photos aur message sath jayenge — status ke liye WhatsApp mein \"My status\" chunein, ya broadcast list / group."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (candidates.isEmpty()) item { SCard { Text(tr("No ready or live listings with a price yet.", "Abhi koi tayyar ya live listing price ke sath nahi."), style = MaterialTheme.typography.bodySmall) } }
        items(candidates, key = { it.id }) { p ->
            val on = p.id in picked
            SCard(onClick = { if (on) picked.remove(p.id) else if (picked.size < 10) picked.add(p.id) }, padding = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = on, onCheckedChange = { if (on) picked.remove(p.id) else if (picked.size < 10) picked.add(p.id) })
                    Thumb(p.mainImage, 44.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(money(p.myPrice), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            SCard {
                Text(tr("Message preview", "Message preview"), style = MaterialTheme.typography.titleSmall)
                Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    val list = chosen.ifEmpty { candidates.take(5) }
                    busy = true
                    scope.launch {
                        val files = withContext(Dispatchers.IO) { list.mapNotNull { r -> r.mainImage?.let { app.images.localFile(it) } } }
                        busy = false
                        val i = if (files.isEmpty()) Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Share")
                            else app.images.shareIntent(files, "image/*", text)
                        ctx.startActivity(i)
                    }
                }, enabled = !busy && candidates.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(6.dp)); Text(if (busy) tr("Preparing…", "Tayyar…") else tr("Send with photos", "Photos ke sath bhejein"))
                }
                OutlinedButton(onClick = { ctx.copy("Deals", text); ctx.toast("Copied") }) { Icon(Icons.Outlined.ContentCopy, null) }
            }
        }
    }
}

@Composable
private fun ProductReplies() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    val options = rows.filter { it.status != ProductStatus.ARCHIVED }
    var selectedId by rememberSaveable { mutableStateOf(0L) }
    var phone by rememberSaveable { mutableStateOf("") }
    var ur by rememberSaveable { mutableStateOf(s.listingLanguage == "UR") }
    var product by remember { mutableStateOf<ProductEntity?>(null) }
    val pid = if (selectedId == 0L) options.firstOrNull()?.id ?: 0L else selectedId
    androidx.compose.runtime.LaunchedEffect(pid) { product = if (pid > 0) app.repo.getProduct(pid) else null }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (options.isEmpty()) { item { SCard { Text(tr("Add a product first.", "Pehle product add karein."), style = MaterialTheme.typography.bodySmall) } }; return@LazyColumn }
        item {
            Dropdown(tr("Product", "Product"), options.map { it.id.toString() }, pid.toString(), { selectedId = it.toLong() },
                display = { id -> options.firstOrNull { it.id.toString() == id }?.title?.take(50) ?: id })
        }
        item { Field(phone, { phone = it }, tr("Buyer's WhatsApp number (optional)", "Buyer ka WhatsApp number (optional)"), keyboard = androidx.compose.ui.text.input.KeyboardType.Phone) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(selected = ur, onClick = { ur = true }, label = { Text("Roman Urdu") })
                androidx.compose.material3.FilterChip(selected = !ur, onClick = { ur = false }, label = { Text("English") })
            }
        }
        val p = product
        if (p != null) items(WhatsAppTexts.replies(p, s, ur)) { (label, msg) ->
            SCard(padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { ctx.copy(label, msg); ctx.toast("Copied") }) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(msg, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { ctx.copy(label, msg); ctx.toast("Copied") }) { Icon(Icons.Outlined.ContentCopy, "Copy", Modifier.size(20.dp)) }
                    IconButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WhatsAppTexts.waLink(phone, msg)))) }
                            .onFailure { ctx.toast("WhatsApp not found") }
                    }) { Icon(Icons.AutoMirrored.Outlined.Send, "Send on WhatsApp", tint = androidx.compose.ui.graphics.Color(0xFF25D366)) }
                }
            }
        }
    }
}

