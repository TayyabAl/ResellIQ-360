package com.reselliq360.features.brands

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Money
import com.reselliq360.core.storage.ImageKind
import com.reselliq360.data.entities.BrandEntity
import com.reselliq360.data.repositories.ReportsRepository
import com.reselliq360.domain.calculators.GroupProfitRow
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class BrandsViewModel(private val c: AppContainer) : ViewModel() {
    val stats = c.products.observeBrandStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val brands = c.products.observeBrands().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var profit by mutableStateOf<Map<String, GroupProfitRow>>(emptyMap())
        private set
    var message by mutableStateOf<String?>(null)

    init { refreshProfit() }

    fun refreshProfit() {
        viewModelScope.launch { profit = c.reports.build(ReportsRepository.Range(0, Long.MAX_VALUE)).byBrand.associateBy { it.name } }
    }

    fun add(name: String, desc: String) { viewModelScope.launch { c.products.addBrand(name, desc).onSuccess { message = "Brand added" }.onFailure { message = it.message } } }
    fun update(b: BrandEntity) { viewModelScope.launch { runCatching { c.products.updateBrand(b) }.onFailure { message = it.message } } }
    fun delete(b: BrandEntity) { viewModelScope.launch { c.products.deleteBrand(b).onSuccess { message = "Brand deleted" }.onFailure { message = it.message } } }

    /** Logo must be one the user is authorised to use; stored in the brand folder. */
    fun setLogo(b: BrandEntity, uri: Uri) {
        viewModelScope.launch {
            val f = withContext(Dispatchers.IO) { c.storage.importFromUri(uri, b.name, "logo") }
            if (f != null) { b.logoPath?.let { File(it).delete() }; c.products.updateBrand(b.copy(logoPath = f.absolutePath)) }
        }
    }

    fun folder(b: BrandEntity): String = c.storage.dir(b.name, ImageKind.ORIGINAL).parentFile?.absolutePath.orEmpty()
}

@Composable
fun BrandsScreen(nav: NavController) {
    val vm = appViewModel { BrandsViewModel(it) }
    val stats by vm.stats.collectAsStateWithLifecycle()
    val brands by vm.brands.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BrandEntity?>(null) }
    var deleting by remember { mutableStateOf<BrandEntity?>(null) }
    var logoFor by remember { mutableStateOf<BrandEntity?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> val b = logoFor; if (uri != null && b != null) vm.setLogo(b, uri); logoFor = null }

    if (adding) BrandDialog(BrandEntity(name = ""), onSave = { vm.add(it.name, it.description); adding = false }, onDismiss = { adding = false })
    editing?.let { e -> BrandDialog(e, onSave = { vm.update(it); editing = null }, onDismiss = { editing = null }) }
    deleting?.let { b -> ConfirmDialog("Delete ${b.name}?", "Brands that still have products cannot be deleted.", "Delete", true, onConfirm = { vm.delete(b) }, onDismiss = { deleting = null }) }

    ScreenColumn {
        Button(onClick = { adding = true }, Modifier.fillMaxWidth()) { Text("Add brand") }
        Text("Brands are detected automatically from imported product data; you can correct them on the product.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (stats.isEmpty()) EmptyState("No brands yet", "Import a product and its brand will appear here.")
        stats.forEach { s ->
            val b = brands.firstOrNull { it.id == s.id } ?: return@forEach
            val p = vm.profit[s.name]
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (b.logoPath != null) {
                        AsyncImage(File(b.logoPath), null, Modifier.size(40.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.titleMedium)
                        if (s.description.isNotBlank()) Text(s.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
                KeyValue("Products", s.productCount.toString())
                KeyValue("Avg supplier cost", Money.format(s.avgSupplierPaisa))
                KeyValue("Avg selling price", p?.let { if (it.units > 0) Money.format(it.revenuePaisa / it.units) else "—" } ?: "—")
                KeyValue("Total profit (orders)", p?.let { Money.format(it.profitPaisa) } ?: "—")
                Text("Folder: ${vm.folder(b)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = { nav.navigate(Routes.products(s.name)) }) { Text("Products") }
                    TextButton(onClick = { editing = b }) { Text("Edit") }
                    TextButton(onClick = { logoFor = b; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Logo") }
                    TextButton(onClick = { deleting = b }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        Text("Add a logo only if you are authorised to use it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BrandDialog(initial: BrandEntity, onSave: (BrandEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var desc by remember { mutableStateOf(initial.description) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Add brand" else "Edit brand") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Brand name *", name, { name = it }, enabled = initial.id == 0L, supporting = if (initial.id != 0L) "Rename by correcting products' brand" else null)
                Field("Description", desc, { desc = it }, singleLine = false)
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(initial.copy(name = name.trim(), description = desc.trim())) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
