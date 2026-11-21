package com.reselliq360.features.importer

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.reselliq360.AppContainer
import com.reselliq360.core.common.UrlValidator
import com.reselliq360.core.network.FailureKind
import com.reselliq360.data.entities.ProductEntity
import com.reselliq360.data.repositories.ImportOutcome
import com.reselliq360.data.repositories.ProductDraft
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.launch

data class ImportState(
    val url: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val failureKind: FailureKind? = null,
    val draft: ProductDraft? = null,
    val duplicate: ProductEntity? = null,
    val note: String? = null,
    val saving: Boolean = false,
    val confirmDuplicate: Boolean = false
)

class ImportViewModel(private val c: AppContainer) : ViewModel() {
    var state by mutableStateOf(ImportState())
        private set

    fun setUrl(u: String) { state = state.copy(url = u, error = null) }

    fun extract() {
        if (state.loading) return
        state = state.copy(loading = true, error = null, draft = null, duplicate = null, note = null)
        viewModelScope.launch {
            when (val r = c.products.importFromUrl(state.url)) {
                is ImportOutcome.Extracted -> state = state.copy(loading = false, draft = r.draft, duplicate = r.duplicate, note = r.note)
                is ImportOutcome.Failed -> state = state.copy(loading = false, error = r.message, failureKind = r.kind,
                    draft = if (r.kind != null) null else null)
            }
        }
    }

    /** Manual fallback: keeps whatever URL was typed so the source link is not lost. */
    fun manual() {
        val url = UrlValidator.extractFirstUrl(state.url) ?: state.url.trim().takeIf { it.startsWith("http") }.orEmpty()
        state = state.copy(draft = ProductDraft(originalUrl = url, sourceWebsite = UrlValidator.host(url), supplierName = UrlValidator.host(url)), error = null)
    }

    fun update(d: ProductDraft) { state = state.copy(draft = d) }
    fun cancel() { state = ImportState(url = state.url) }

    fun save(allowDuplicate: Boolean, then: (Long) -> Unit) {
        val d = state.draft ?: return
        d.validationError()?.let { state = state.copy(error = it); return }
        viewModelScope.launch {
            state = state.copy(saving = true, error = null)
            val dup = c.products.findDuplicate(d)
            if (dup != null && !allowDuplicate) {
                state = state.copy(saving = false, duplicate = dup, confirmDuplicate = true)
                return@launch
            }
            val id = runCatching { c.products.create(d) }
            state = state.copy(saving = false, confirmDuplicate = false)
            id.onSuccess(then).onFailure { state = state.copy(error = "Could not save: ${it.message}") }
        }
    }

    fun dismissDuplicate() { state = state.copy(confirmDuplicate = false) }
}

@Composable
fun ImportScreen(nav: NavController, initialUrl: String) {
    val vm = appViewModel { ImportViewModel(it) }
    val s = vm.state
    val ctx = LocalContext.current
    LaunchedEffect(initialUrl) { if (initialUrl.isNotBlank() && s.url.isBlank()) { vm.setUrl(initialUrl); vm.extract() } }

    if (s.confirmDuplicate && s.duplicate != null) {
        ConfirmDialog(
            "Possible duplicate",
            "This looks like an existing product: ${s.duplicate.code} – ${s.duplicate.title}. Save as a new product anyway?",
            confirm = "Save anyway",
            onConfirm = { vm.save(true) { id -> nav.navigate(Routes.product(id)) { popUpTo(Routes.DASHBOARD) } } },
            onDismiss = { vm.dismissDuplicate() }
        )
    }

    val draft = s.draft
    if (draft == null) {
        ScreenColumn {
            SectionCard("Product link") {
                Field("Product website URL", s.url, vm::setUrl, keyboard = KeyboardType.Uri, supporting = "Paste any product page link, or share a link to ResellIQ from your browser.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::extract, enabled = !s.loading && s.url.isNotBlank(), modifier = Modifier.weight(1f)) {
                        if (s.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Extract")
                    }
                    OutlinedButton(onClick = vm::manual, modifier = Modifier.weight(1f)) { Text("Enter manually") }
                }
                if (s.loading) Text("Reading the page… (JSON-LD → Open Graph → HTML → site adapters)", style = MaterialTheme.typography.bodySmall)
            }
            s.error?.let { err ->
                SectionCard("Could not import automatically") {
                    Text(err, color = MaterialTheme.colorScheme.error)
                    if (s.failureKind == FailureKind.OFFLINE || s.failureKind == FailureKind.TIMEOUT || s.failureKind == FailureKind.SERVER) {
                        OutlinedButton(onClick = vm::extract) { Text("Try again") }
                    }
                    Text("You can still add this product manually — the link will be saved with it.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = vm::manual) { Text("Continue with manual entry") }
                }
            }
            SectionCard("How import works") {
                Text("• Reads public product data the page already publishes (schema, Open Graph, page metadata).\n• Never bypasses logins, CAPTCHA, paywalls or bot protection.\n• You verify every field before saving.\n• Images are downloaded only after you select them.", style = MaterialTheme.typography.bodySmall)
            }
            if (s.duplicate != null) DuplicateCard(s.duplicate) { nav.navigate(Routes.product(it)) }
        }
    } else {
        ProductReview(
            draft = draft,
            note = s.note,
            error = s.error,
            duplicate = s.duplicate,
            saving = s.saving,
            onChange = vm::update,
            onOpenDuplicate = { nav.navigate(Routes.product(it)) },
            onSave = { vm.save(false) { id -> ctx.toast("Product saved"); nav.navigate(Routes.product(id)) { popUpTo(Routes.DASHBOARD) } } },
            onCalc = { vm.save(false) { id -> nav.navigate(Routes.profit(id)) { popUpTo(Routes.DASHBOARD) } } },
            onListing = { vm.save(false) { id -> nav.navigate(Routes.listing(id)) { popUpTo(Routes.DASHBOARD) } } },
            onCancel = vm::cancel
        )
    }
}

@Composable
fun DuplicateCard(p: ProductEntity, onOpen: (Long) -> Unit) {
    SectionCard("Possible duplicate") {
        Text("${p.code} – ${p.title}")
        TextButton(onClick = { onOpen(p.id) }) { Text("Open existing product") }
    }
}

@Composable
fun ProductReview(
    draft: ProductDraft,
    note: String?,
    error: String?,
    duplicate: ProductEntity?,
    saving: Boolean,
    onChange: (ProductDraft) -> Unit,
    onOpenDuplicate: (Long) -> Unit,
    onSave: () -> Unit,
    onCalc: () -> Unit,
    onListing: () -> Unit,
    onCancel: () -> Unit
) {
    var confirmCancel by remember { mutableStateOf(false) }
    if (confirmCancel) ConfirmDialog("Cancel import?", "The extracted details will be discarded.", "Discard", true, onCancel) { confirmCancel = false }
    ScreenColumn {
        if (draft.methods.isNotBlank()) Text("Extracted with: ${draft.methods}. Please verify every field.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        note?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (duplicate != null) DuplicateCard(duplicate, onOpenDuplicate)
        ProductForm(draft, onChange)
        if (draft.imageUrls.isNotEmpty()) {
            SectionCard("Images (${draft.selectedImageUrls.size}/${draft.imageUrls.size} selected)") {
                Text("Select only images you are allowed to use. Selected images are saved to the brand folder.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.imageUrls.forEach { url ->
                        val selected = url in draft.selectedImageUrls
                        Box(
                            Modifier.size(96.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { onChange(draft.copy(selectedImageUrls = if (selected) draft.selectedImageUrls - url else draft.selectedImageUrls + url)) }
                        ) {
                            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.align(Alignment.TopEnd))
                        }
                    }
                }
                Row {
                    TextButton(onClick = { onChange(draft.copy(selectedImageUrls = draft.imageUrls.toSet())) }) { Text("Select all") }
                    TextButton(onClick = { onChange(draft.copy(selectedImageUrls = emptySet())) }) { Text("Select none") }
                }
            }
        }
        if (draft.originalUrl.isNotBlank()) {
            val ctx = LocalContext.current
            OutlinedButton(onClick = { ctx.openUrl(draft.originalUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Open original website") }
        }
        Button(onClick = onSave, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text(if (saving) "Saving…" else "Save Product") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCalc, enabled = !saving, modifier = Modifier.weight(1f)) { Text("Save & Calculate") }
            OutlinedButton(onClick = onListing, enabled = !saving, modifier = Modifier.weight(1f)) { Text("Save & Listing") }
        }
        TextButton(onClick = { confirmCancel = true }, modifier = Modifier.fillMaxWidth()) { Text("Cancel import") }
        Spacer(Modifier.height(24.dp))
    }
}

/** Shared editable product form (review + edit). */
@Composable
fun ProductForm(d: ProductDraft, onChange: (ProductDraft) -> Unit) {
    fun src(key: String) = d.fieldSources[key]?.let { "Source: " + it.replace('_', ' ').lowercase() }
    SectionCard("Product information") {
        Field("Product title *", d.title, { onChange(d.copy(title = it)) }, singleLine = false, supporting = src("title"), isError = d.title.isBlank())
        Field("Category", d.category, { onChange(d.copy(category = it)) })
        Field("Condition", d.condition, { onChange(d.copy(condition = it)) })
        Field("Availability", d.availability, { onChange(d.copy(availability = it)) })
    }
    SectionCard("Brand and model") {
        Field("Brand", d.brand, { onChange(d.copy(brand = it)) }, supporting = src("brand") ?: "Images are stored in a folder for this brand")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field("Model", d.model, { onChange(d.copy(model = it)) }, Modifier.weight(1f))
            Field("SKU", d.sku, { onChange(d.copy(sku = it)) }, Modifier.weight(1f))
        }
    }
    SectionCard("Supplier price") {
        MoneyField("Supplier price (${d.currency})", d.supplierPrice, { onChange(d.copy(supplierPrice = it)) }, supporting = src("price"))
        Field("Supplier / store name", d.supplierName, { onChange(d.copy(supplierName = it)) })
    }
    SectionCard("Description") {
        Field("Description", d.description, { onChange(d.copy(description = it)) }, singleLine = false, minLines = 3)
    }
    SectionCard("Specifications") {
        Field("One per line: Key: Value", d.specs, { onChange(d.copy(specs = it)) }, singleLine = false, minLines = 3)
    }
    SectionCard("Variants") {
        Field("One per line: Name | price (optional)", d.variants, { onChange(d.copy(variants = it)) }, singleLine = false, minLines = 2)
    }
    SectionCard("Warranty") {
        Field("Warranty (leave empty if unknown)", d.warranty, { onChange(d.copy(warranty = it)) }, supporting = "Never add warranty that the supplier does not provide.")
    }
    SectionCard("Original website link") {
        Field("Product URL", d.originalUrl, { onChange(d.copy(originalUrl = it, sourceWebsite = UrlValidator.host(it))) }, keyboard = KeyboardType.Uri)
    }
}

/** Receives links shared from Instagram, Facebook, browsers etc. */
@Composable
fun ShareTargetScreen(nav: NavController, text: String) {
    val url = UrlValidator.extractFirstUrl(text).orEmpty()
    val host = UrlValidator.host(url).lowercase()
    val isSocial = listOf("instagram.", "facebook.", "fb.", "fb.watch", "tiktok.").any { host.contains(it) }
    val keywordGuess = text.replace(url, "").lines().firstOrNull { it.isNotBlank() }?.trim()?.take(60).orEmpty()
    ScreenColumn {
        SectionCard("Shared to ResellIQ") {
            Text(text.take(400), style = MaterialTheme.typography.bodySmall)
            if (url.isBlank()) Text("No link found in the shared text.", color = MaterialTheme.colorScheme.error)
        }
        if (isSocial) {
            SectionCard("Ad / social post detected") {
                Text("Instagram and Facebook posts can't be imported as products (they require login). Save it to Trend Radar to track how often you see this product advertised.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { nav.navigate(Routes.trends(keywordGuess, url)) { popUpTo(Routes.DASHBOARD) } }, Modifier.fillMaxWidth()) { Text("Save to Trend Radar") }
                OutlinedButton(onClick = { nav.navigate(Routes.import(url)) { popUpTo(Routes.DASHBOARD) } }, Modifier.fillMaxWidth()) { Text("Try product import anyway") }
            }
        } else {
            Button(onClick = { nav.navigate(Routes.import(url.ifBlank { text })) { popUpTo(Routes.DASHBOARD) } }, Modifier.fillMaxWidth(), enabled = url.isNotBlank()) { Text("Import as product") }
            OutlinedButton(onClick = { nav.navigate(Routes.trends(keywordGuess, url)) { popUpTo(Routes.DASHBOARD) } }, Modifier.fillMaxWidth()) { Text("Save to Trend Radar") }
        }
    }
}
