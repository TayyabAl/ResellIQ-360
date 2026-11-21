package com.reselliq360.features.products

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.dao.ProductRow
import com.reselliq360.data.entities.BrandEntity
import com.reselliq360.data.entities.ProductSourceEntity
import com.reselliq360.data.repositories.ProductDraft
import com.reselliq360.data.repositories.ProductRepository
import com.reselliq360.domain.calculators.LandedCost
import com.reselliq360.features.importer.ProductForm
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(c: AppContainer, initialQuery: String) : ViewModel() {
    val query = MutableStateFlow(initialQuery)
    val brandId = MutableStateFlow(0L)
    val status = MutableStateFlow("ACTIVE")
    val limit = MutableStateFlow(50)
    val brands = c.products.observeBrands().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rows: StateFlow<List<ProductRow>> = combine(query, brandId, status, limit) { q, b, s, l -> listOf<Any>(q, b, s, l) }
        .flatMapLatest { (q, b, s, l) -> c.products.observeRows(q as String, b as Long, s as String, l as Int) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun loadMore() { limit.value += 50 }
}

@Composable
fun ProductLibraryScreen(nav: NavController, initialQuery: String) {
    val vm = appViewModel(key = "library") { LibraryViewModel(it, initialQuery) }
    val rows by vm.rows.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val brandId by vm.brandId.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val brands by vm.brands.collectAsStateWithLifecycle()
    val limit by vm.limit.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val reachedEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index == listState.layoutInfo.totalItemsCount - 1 } }
    LaunchedEffect(reachedEnd, rows.size) { if (reachedEnd && rows.size >= limit) vm.loadMore() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            OutlinedTextField(q, { vm.query.value = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search title, code, model, brand") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            Spacer(Modifier.height(8.dp))
            ChipRow(listOf("ACTIVE", "ARCHIVED", ""), status, { if (it.isEmpty()) "All" else it.lowercase().replaceFirstChar { c -> c.uppercase() } }) { vm.status.value = it }
            Spacer(Modifier.height(6.dp))
            ChipRow(listOf(BrandEntity(id = 0, name = "All brands")) + brands, brands.firstOrNull { it.id == brandId } ?: BrandEntity(id = 0, name = "All brands"), { it.name }) { vm.brandId.value = it.id }
            Spacer(Modifier.height(8.dp))
            if (rows.isEmpty()) {
                EmptyState("No products", if (q.isBlank()) "Import a product from a link or add one manually." else "Nothing matches \"$q\".", "Import product") { nav.navigate(Routes.import()) }
            }
            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(rows, key = { it.id }) { p -> ProductRowItem(p) { nav.navigate(Routes.product(p.id)) } }
            }
        }
        FloatingActionButton(onClick = { nav.navigate(Routes.import()) }, Modifier.align(Alignment.BottomEnd).padding(16.dp), containerColor = MaterialTheme.colorScheme.primary) { Icon(Icons.Default.Add, "Import") }
    }
}

@Composable
private fun ProductRowItem(p: ProductRow, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.thumbPath != null) {
                AsyncImage(File(p.thumbPath), null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text("${p.code} · ${p.brandName ?: "No brand"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(p.supplierPricePaisa))
                if (p.status == "ARCHIVED") StatusPill("Archived", MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ------------------------------------------------------------------ Detail
class ProductDetailViewModel(private val c: AppContainer, val id: Long) : ViewModel() {
    val product = c.products.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sources = c.products.observeSources(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history = c.products.observePriceHistory(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val images = c.images.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val listings = c.listings.observeForProduct(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val brandName = product.map { p -> p?.brandId?.let { c.products.brandName(it) } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var draft by mutableStateOf<ProductDraft?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    fun startEdit() { viewModelScope.launch { draft = c.products.toDraft(id) } }
    fun change(d: ProductDraft) { draft = d }
    fun cancelEdit() { draft = null }
    fun saveEdit() {
        val d = draft ?: return
        d.validationError()?.let { message = it; return }
        viewModelScope.launch {
            runCatching { c.products.update(d) }.onSuccess { draft = null; message = "Saved" }.onFailure { message = it.message }
        }
    }
    fun delete(onDone: (ProductRepository.DeleteResult) -> Unit) {
        viewModelScope.launch { onDone(c.products.deleteOrArchive(id, deleteFiles = true)) }
    }
    fun setStatus(s: String) { viewModelScope.launch { c.products.setStatus(id, s) } }
    fun addSource(s: ProductSourceEntity) { viewModelScope.launch { runCatching { c.products.addSource(s) }.onFailure { message = it.message } } }
    fun verifySource(s: ProductSourceEntity) { viewModelScope.launch { c.products.updateSource(s.copy(lastVerifiedAt = System.currentTimeMillis())) } }
    fun toggleAvailable(s: ProductSourceEntity) { viewModelScope.launch { c.products.updateSource(s.copy(available = !s.available)) } }
    fun deleteSource(s: ProductSourceEntity) { viewModelScope.launch { c.products.deleteSource(s) } }
}

@Composable
fun ProductDetailScreen(nav: NavController, id: Long) {
    val vm = appViewModel(key = "product$id") { ProductDetailViewModel(it, id) }
    val p by vm.product.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val images by vm.images.collectAsStateWithLifecycle()
    val listings by vm.listings.collectAsStateWithLifecycle()
    val brand by vm.brandName.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var addSource by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    val product = p
    if (product == null) { EmptyState("Product not found", "It may have been deleted."); return }

    if (confirmDelete) ConfirmDialog(
        "Delete product?",
        "Products with orders are archived instead of deleted, so your sales history stays intact. Otherwise the product and its image files are deleted.",
        "Delete", true,
        onConfirm = { vm.delete { r -> ctx.toast(if (r is ProductRepository.DeleteResult.Archived) "Product has orders — archived instead" else "Product deleted"); if (r is ProductRepository.DeleteResult.Deleted) nav.popBackStack() } },
        onDismiss = { confirmDelete = false }
    )
    if (addSource) SourceDialog(product.id, onSave = { vm.addSource(it); addSource = false }, onDismiss = { addSource = false })

    val draft = vm.draft
    if (draft != null) {
        ScreenColumn {
            ProductForm(draft, vm::change)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::saveEdit, Modifier.weight(1f)) { Text("Save changes") }
                OutlinedButton(onClick = vm::cancelEdit, Modifier.weight(1f)) { Text("Cancel") }
            }
            Spacer(Modifier.height(24.dp))
        }
        return
    }

    ScreenColumn {
        SectionCard {
            Text(product.title, style = MaterialTheme.typography.titleLarge)
            Text("${product.code} · ${brand ?: "No brand"}${if (product.model.isNotBlank()) " · " + product.model else ""}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            KeyValue("Supplier price", Money.format(product.supplierPricePaisa), bold = true)
            if (product.warranty.isNotBlank()) KeyValue("Warranty", product.warranty)
            if (product.availability.isNotBlank()) KeyValue("Availability", product.availability)
            KeyValue("Condition", product.condition)
            if (product.category.isNotBlank()) KeyValue("Category", product.category)
            KeyValue("Status", product.status.lowercase())
            KeyValue("Added", Dates.format(product.createdAt))
            if (product.extractionMethods.isNotBlank()) KeyValue("Imported via", product.extractionMethods)
            if (product.originalUrl.isNotBlank()) TextButton(onClick = { ctx.openUrl(product.originalUrl) }) { Text("Open original website") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { nav.navigate(Routes.profit(id)) }, Modifier.weight(1f)) { Text("Calculate profit") }
            Button(onClick = { nav.navigate(Routes.listing(id)) }, Modifier.weight(1f)) { Text("Listing") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { nav.navigate(Routes.images(id)) }, Modifier.weight(1f)) { Text("Images (${images.size})") }
            OutlinedButton(onClick = { nav.navigate(Routes.order(0, id)) }, Modifier.weight(1f)) { Text("New order") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::startEdit, Modifier.weight(1f)) { Text("Edit details") }
            OutlinedButton(onClick = { vm.setStatus(if (product.status == "ACTIVE") "ARCHIVED" else "ACTIVE") }, Modifier.weight(1f)) {
                Text(if (product.status == "ACTIVE") "Archive" else "Reactivate")
            }
        }
        if (product.description.isNotBlank()) SectionCard("Description") { Text(product.description, style = MaterialTheme.typography.bodyMedium) }
        if (product.specs.isNotBlank()) SectionCard("Specifications") { Text(product.specs, style = MaterialTheme.typography.bodyMedium) }

        SectionCard("Price intelligence – supplier comparison", action = { TextButton(onClick = { addSource = true }) { Text("Add source") } }) {
            if (sources.isEmpty()) Text("No sources yet. Add other suppliers to compare total landed cost.", style = MaterialTheme.typography.bodySmall)
            val now = System.currentTimeMillis()
            val offers = sources.map { LandedCost.Offer(it.variant, LandedCost.total(it.pricePaisa, it.deliveryPaisa), it.available, it.lastVerifiedAt) }
            val variants = sources.map { it.variant.trim() }.distinct()
            val bestIdx = variants.mapNotNull { v -> LandedCost.lowestVerified(offers, v, now) }.toSet()
            sources.forEachIndexed { idx, s ->
                val stale = LandedCost.isStale(s.lastVerifiedAt, now)
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.supplierName + if (s.variant.isNotBlank()) " · ${s.variant}" else "", style = MaterialTheme.typography.titleSmall)
                        Text("Price ${Money.format(s.pricePaisa)} + delivery ${Money.format(s.deliveryPaisa)}", style = MaterialTheme.typography.bodySmall)
                        Text("Landed: ${Money.format(s.pricePaisa + s.deliveryPaisa)}" + if (s.warranty.isNotBlank()) " · Warranty: ${s.warranty}" else "", style = MaterialTheme.typography.bodySmall)
                        Text("Verified: ${Dates.format(s.lastVerifiedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (idx in bestIdx) StatusPill("Lowest verified")
                        if (!s.available) StatusPill("Unavailable", MaterialTheme.colorScheme.error)
                        else if (stale) StatusPill("Outdated", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row {
                    TextButton(onClick = { vm.verifySource(s) }) { Text("Mark verified") }
                    TextButton(onClick = { vm.toggleAvailable(s) }) { Text(if (s.available) "Unavailable" else "Available") }
                    if (s.url.isNotBlank()) TextButton(onClick = { ctx.openUrl(s.url) }) { Text("Open") }
                    TextButton(onClick = { vm.deleteSource(s) }) { Text("Remove") }
                }
            }
            if (sources.map { it.variant.trim().lowercase() }.distinct().size > 1)
                Text("Different variants are compared separately.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Prices are what you recorded — not live monitoring. Sources older than ${LandedCost.STALE_AFTER_DAYS} days are marked outdated.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (history.isNotEmpty()) SectionCard("Price history") {
            history.take(10).forEach { h -> KeyValue(Dates.format(h.recordedAt) + if (h.note.isNotBlank()) " · ${h.note}" else "", Money.format(h.pricePaisa)) }
        }
        if (listings.isNotEmpty()) SectionCard("Listings") {
            listings.forEach { l -> KeyValue(l.title.take(40), if (l.publishedUrl.isNotBlank()) "Published ${Dates.format(l.publishedAt)}" else "Draft") }
        }
        TextButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth()) { Text("Delete product", color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SourceDialog(productId: Long, onSave: (ProductSourceEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var delivery by remember { mutableStateOf("") }
    var variant by remember { mutableStateOf("") }
    var warranty by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add supplier source") },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Supplier name *", name, { name = it })
                MoneyField("Product price", price, { price = it })
                MoneyField("Delivery charges", delivery, { delivery = it })
                Field("Variant (same model only)", variant, { variant = it })
                Field("Warranty", warranty, { warranty = it })
                Field("Link", url, { url = it })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(ProductSourceEntity(productId = productId, supplierName = name.trim(), url = url.trim(), pricePaisa = Money.parseToPaisa(price) ?: 0,
                    deliveryPaisa = Money.parseToPaisa(delivery) ?: 0, warranty = warranty.trim(), variant = variant.trim(), lastVerifiedAt = System.currentTimeMillis()))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
