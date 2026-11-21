package com.reselliq360.features.listings

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.entities.ListingEntity
import com.reselliq360.data.entities.ProductEntity
import com.reselliq360.data.repositories.SettingsRepository
import com.reselliq360.domain.usecases.ListingGenerator
import com.reselliq360.domain.usecases.ListingLanguage
import com.reselliq360.domain.usecases.ListingSource
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ListingForm(
    val id: Long = 0,
    val title: String = "",
    val shortDescription: String = "",
    val detailedDescription: String = "",
    val specs: String = "",
    val condition: String = "New",
    val category: String = "",
    val keywords: String = "",
    val price: String = "",
    val deliveryInfo: String = "",
    val warrantyInfo: String = "",
    val language: ListingLanguage = ListingLanguage.ENGLISH,
    val publishedUrl: String = "",
    val publishedAt: Long? = null
)

class ListingViewModel(private val c: AppContainer, initialProductId: Long) : ViewModel() {
    val products = c.products.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allListings = c.listings.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var product by mutableStateOf<ProductEntity?>(null)
        private set
    var form by mutableStateOf(ListingForm())
        private set
    var message by mutableStateOf<String?>(null)
    var imageCount by mutableIntStateOf(0)
        private set

    init { if (initialProductId != 0L) viewModelScope.launch { c.products.get(initialProductId)?.let { select(it) } } }

    fun select(p: ProductEntity) {
        product = p
        viewModelScope.launch {
            imageCount = c.db.imageDao().forProduct(p.id).count { it.isSelected && it.originalPath != null }
            val saved = c.listings.forProduct(p.id).firstOrNull()
            form = if (saved != null) fromEntity(saved) else ListingForm()
            if (saved == null) generate()
        }
    }

    fun load(l: ListingEntity) {
        viewModelScope.launch {
            c.products.get(l.productId)?.let { product = it; imageCount = c.db.imageDao().forProduct(it.id).count { i -> i.isSelected && i.originalPath != null } }
            form = fromEntity(l)
        }
    }

    private fun fromEntity(l: ListingEntity) = ListingForm(l.id, l.title, l.shortDescription, l.detailedDescription, l.specs, l.condition, l.category, l.keywords,
        Money.toEditText(l.askingPricePaisa), l.deliveryInfo, l.warrantyInfo, runCatching { ListingLanguage.valueOf(l.language) }.getOrDefault(ListingLanguage.ENGLISH),
        l.publishedUrl, l.publishedAt)

    fun update(f: ListingForm) { form = f }

    /** Builds text only from the verified product record + latest saved price. */
    fun generate(language: ListingLanguage = form.language) {
        val p = product ?: run { message = "Select a product first"; return }
        viewModelScope.launch {
            val brand = c.products.brandName(p.brandId)
            val variants = c.db.productDao().variants(p.id).map { it.name }
            val calc = c.pricing.latestCalc(p.id)
            val price = form.price.let { Money.parseToPaisa(it) } ?: calc?.sellingPricePaisa?.takeIf { it > 0 }
            val delivery = form.deliveryInfo.ifBlank { c.settings.get(SettingsRepository.DELIVERY_INFO) }
            val template = c.settings.get(if (language == ListingLanguage.ENGLISH) SettingsRepository.TEMPLATE_EN else SettingsRepository.TEMPLATE_UR)
            val g = ListingGenerator.generate(
                ListingSource(p.title, brand, p.model, p.description, ListingGenerator.parseSpecs(p.specs), p.warranty, p.condition, price, delivery, variants),
                language, template
            )
            form = form.copy(title = g.title, shortDescription = g.shortDescription, detailedDescription = g.detailedDescription, specs = g.specsText,
                condition = p.condition, category = p.category.ifBlank { g.category }, keywords = g.keywords, price = g.priceText,
                deliveryInfo = delivery, warrantyInfo = p.warranty, language = language)
            if (price == null) message = "No price yet — calculate profit or type an asking price."
        }
    }

    fun save(markPublished: Boolean = false) {
        val p = product ?: run { message = "Select a product first"; return }
        if (form.title.isBlank()) { message = "Title is required"; return }
        viewModelScope.launch {
            val publishedAt = if (markPublished && form.publishedUrl.isNotBlank()) (form.publishedAt ?: System.currentTimeMillis()) else form.publishedAt
            val id = c.listings.save(ListingEntity(id = form.id, productId = p.id, title = form.title, shortDescription = form.shortDescription,
                detailedDescription = form.detailedDescription, specs = form.specs, condition = form.condition, category = form.category, keywords = form.keywords,
                askingPricePaisa = Money.parseToPaisa(form.price) ?: 0, deliveryInfo = form.deliveryInfo, warrantyInfo = form.warrantyInfo,
                language = form.language.name, publishedUrl = form.publishedUrl.trim(), publishedAt = publishedAt))
            form = form.copy(id = if (form.id == 0L) id else form.id, publishedAt = publishedAt)
            message = "Listing saved"
        }
    }

    fun newListing() { form = ListingForm(); generate() }
}

@Composable
fun ListingStudioScreen(nav: NavController, productId: Long) {
    val vm = appViewModel(key = "listing$productId") { ListingViewModel(it, productId) }
    val products by vm.products.collectAsStateWithLifecycle()
    val listings by vm.allListings.collectAsStateWithLifecycle()
    val f = vm.form
    val ctx = LocalContext.current
    var preview by remember { mutableStateOf(false) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    if (preview) {
        AlertDialog(onDismissRequest = { preview = false }, title = { Text("Preview") }, text = {
            Column(Modifier.verticalScrollSafe()) {
                Text(f.title, style = MaterialTheme.typography.titleMedium)
                Text(if (f.price.isNotBlank()) Money.format(Money.parseToPaisa(f.price)) else "", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("${f.condition} · ${f.category}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Text(f.detailedDescription, style = MaterialTheme.typography.bodyMedium)
            }
        }, confirmButton = { TextButton(onClick = { preview = false }) { Text("Close") } })
    }

    ScreenColumn {
        Selector("Product", products, vm.product, { "${it.code} · ${it.title}" }, vm::select, emptyText = "Select product")
        ChipRow(ListingLanguage.entries, f.language, { if (it == ListingLanguage.ENGLISH) "English" else "Roman Urdu" }) { vm.generate(it) }
        Button(onClick = { vm.generate() }, Modifier.fillMaxWidth(), enabled = vm.product != null) { Text("Generate Listing") }

        SectionCard("Listing content") {
            Field("Title", f.title, { vm.update(f.copy(title = it)) }, singleLine = false, supporting = "${f.title.length}/100")
            Field("Short description", f.shortDescription, { vm.update(f.copy(shortDescription = it)) }, singleLine = false)
            Field("Detailed description", f.detailedDescription, { vm.update(f.copy(detailedDescription = it)) }, singleLine = false, minLines = 6)
            Field("Specifications", f.specs, { vm.update(f.copy(specs = it)) }, singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Condition", f.condition, { vm.update(f.copy(condition = it)) }, Modifier.weight(1f))
                MoneyField("Asking price", f.price, { vm.update(f.copy(price = it)) }, Modifier.weight(1f))
            }
            Field("Category suggestion", f.category, { vm.update(f.copy(category = it)) })
            Field("Search keywords", f.keywords, { vm.update(f.copy(keywords = it)) }, singleLine = false)
            Field("Delivery information", f.deliveryInfo, { vm.update(f.copy(deliveryInfo = it)) }, singleLine = false)
            Field("Warranty information", f.warrantyInfo, { vm.update(f.copy(warrantyInfo = it)) }, supporting = "Only what the supplier actually provides.")
        }

        SectionCard("Copy & publish (manual)") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { ctx.copyText("Title", f.title) }, Modifier.weight(1f)) { Text("Copy Title") }
                OutlinedButton(onClick = { ctx.copyText("Description", f.detailedDescription) }, Modifier.weight(1f)) { Text("Copy Desc") }
                OutlinedButton(onClick = { ctx.copyText("Price", f.price) }, Modifier.weight(1f)) { Text("Copy Price") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { vm.product?.let { nav.navigate(Routes.images(it.id)) } }, Modifier.weight(1f), enabled = vm.product != null) { Text("Select Images (${vm.imageCount})") }
                OutlinedButton(onClick = { preview = true }, Modifier.weight(1f)) { Text("Preview Listing") }
            }
            Button(onClick = {
                ctx.copyText("Description", f.detailedDescription)
                ctx.openUrl("https://www.facebook.com/marketplace/create/item")
            }, Modifier.fillMaxWidth()) { Text("Open Facebook Marketplace") }
            Text("Description is copied first. Paste it into Facebook, add the images you saved to your gallery, and publish yourself. ResellIQ never logs in or posts for you.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, f.detailedDescription) }
                ctx.startActivity(Intent.createChooser(send, "Share listing text"))
            }, Modifier.fillMaxWidth()) { Text("Share text (WhatsApp etc.)") }
        }

        SectionCard("After publishing") {
            Field("Published listing URL", f.publishedUrl, { vm.update(f.copy(publishedUrl = it)) })
            if (f.publishedAt != null) Text("Published: ${Dates.formatDateTime(f.publishedAt)}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.save() }, Modifier.weight(1f), enabled = vm.product != null) { Text("Save Listing") }
                OutlinedButton(onClick = { vm.save(markPublished = true) }, Modifier.weight(1f), enabled = f.publishedUrl.isNotBlank()) { Text("Mark published") }
            }
            TextButton(onClick = vm::newListing, enabled = vm.product != null) { Text("Start a new listing for this product") }
        }

        if (listings.isNotEmpty()) SectionCard("Saved listings") {
            listings.take(30).forEach { l ->
                Row(Modifier.fillMaxWidth().clickable { vm.load(l) }.padding(vertical = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(l.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${Money.format(l.askingPricePaisa)} · ${if (l.publishedUrl.isNotBlank()) "Published " + Dates.format(l.publishedAt) else "Draft"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
