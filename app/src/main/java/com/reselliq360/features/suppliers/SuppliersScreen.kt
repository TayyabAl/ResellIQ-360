package com.reselliq360.features.suppliers

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.data.entities.SupplierEntity
import com.reselliq360.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SuppliersViewModel(private val c: AppContainer) : ViewModel() {
    val suppliers = c.products.observeSuppliers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var message by mutableStateOf<String?>(null)
    fun save(s: SupplierEntity, done: () -> Unit) { viewModelScope.launch { c.products.saveSupplier(s).onSuccess { message = "Supplier saved"; done() }.onFailure { message = it.message } } }
    fun delete(s: SupplierEntity) { viewModelScope.launch { c.products.deleteSupplier(s).onSuccess { message = "Supplier deleted" }.onFailure { message = it.message } } }
}

@Composable
fun SuppliersScreen(nav: NavController) {
    val vm = appViewModel { SuppliersViewModel(it) }
    val list by vm.suppliers.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<SupplierEntity?>(null) }
    var deleting by remember { mutableStateOf<SupplierEntity?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    editing?.let { SupplierDialog(it, onSave = { s -> vm.save(s) { editing = null } }, onDismiss = { editing = null }) }
    deleting?.let { s -> ConfirmDialog("Delete ${s.name}?", "Suppliers linked to products cannot be deleted.", "Delete", true, onConfirm = { vm.delete(s) }, onDismiss = { deleting = null }) }

    ScreenColumn {
        Button(onClick = { editing = SupplierEntity(name = "") }, Modifier.fillMaxWidth()) { Text("Add supplier") }
        if (list.isEmpty()) EmptyState("No suppliers", "Suppliers are created automatically from imported websites, or add them here.")
        list.forEach { s ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall)
                        Text(listOf(s.contactPerson, s.location).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { s.website }, style = MaterialTheme.typography.bodySmall)
                    }
                    if (s.rating > 0) Text("★".repeat(s.rating), color = MaterialTheme.colorScheme.primary)
                }
                if (s.paymentTerms.isNotBlank()) KeyValue("Payment", s.paymentTerms)
                if (s.deliveryTerms.isNotBlank()) KeyValue("Delivery", s.deliveryTerms)
                if (s.returnPolicy.isNotBlank()) KeyValue("Returns", s.returnPolicy)
                if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { editing = s }) { Text("Edit") }
                    if (s.phone.isNotBlank()) TextButton(onClick = { ctx.openUrl("tel:" + s.phone) }) { Text("Call") }
                    if (s.email.isNotBlank()) TextButton(onClick = { ctx.openUrl("mailto:" + s.email) }) { Text("Email") }
                    if (s.website.isNotBlank()) TextButton(onClick = { ctx.openUrl(if (s.website.startsWith("http")) s.website else "https://" + s.website) }) { Text("Web") }
                    TextButton(onClick = { deleting = s }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SupplierDialog(initial: SupplierEntity, onSave: (SupplierEntity) -> Unit, onDismiss: () -> Unit) {
    var s by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Add supplier" else "Edit supplier") },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Supplier name *", s.name, { s = s.copy(name = it) })
                Field("Website", s.website, { s = s.copy(website = it) }, keyboard = KeyboardType.Uri)
                Field("Contact person", s.contactPerson, { s = s.copy(contactPerson = it) })
                Field("Phone", s.phone, { s = s.copy(phone = it) }, keyboard = KeyboardType.Phone)
                Field("Email", s.email, { s = s.copy(email = it) }, keyboard = KeyboardType.Email)
                Field("Location", s.location, { s = s.copy(location = it) })
                Field("Payment terms", s.paymentTerms, { s = s.copy(paymentTerms = it) })
                Field("Delivery terms", s.deliveryTerms, { s = s.copy(deliveryTerms = it) })
                Field("Return policy", s.returnPolicy, { s = s.copy(returnPolicy = it) })
                Field("Notes", s.notes, { s = s.copy(notes = it) }, singleLine = false)
                Text("Your reliability rating", style = MaterialTheme.typography.labelLarge)
                ChipRow((0..5).toList(), s.rating, { if (it == 0) "None" else "★$it" }) { s = s.copy(rating = it) }
            }
        },
        confirmButton = { TextButton(enabled = s.name.isNotBlank(), onClick = { onSave(s.copy(name = s.name.trim())) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
