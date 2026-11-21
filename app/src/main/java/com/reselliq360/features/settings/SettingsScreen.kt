package com.reselliq360.features.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.BuildConfig
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.repositories.SettingsRepository
import com.reselliq360.domain.usecases.ListingGenerator
import com.reselliq360.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    var theme by mutableStateOf("DARK")
        private set
    var delivery by mutableStateOf("")
    var templateEn by mutableStateOf("")
    var templateUr by mutableStateOf("")
    var minMargin by mutableStateOf("10")
    var targetMargin by mutableStateOf("20")
    var premiumMargin by mutableStateOf("30")
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var restartNeeded by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            theme = c.settings.get(SettingsRepository.THEME, "DARK")
            delivery = c.settings.get(SettingsRepository.DELIVERY_INFO, "")
            templateEn = c.settings.get(SettingsRepository.TEMPLATE_EN, ListingGenerator.DEFAULT_EN_TEMPLATE)
            templateUr = c.settings.get(SettingsRepository.TEMPLATE_UR, ListingGenerator.DEFAULT_UR_TEMPLATE)
            minMargin = Money.bpToEditText(c.settings.get(SettingsRepository.MIN_MARGIN, "1000").toLongOrNull() ?: 1000)
            targetMargin = Money.bpToEditText(c.settings.get(SettingsRepository.TARGET_MARGIN, "2000").toLongOrNull() ?: 2000)
            premiumMargin = Money.bpToEditText(c.settings.get(SettingsRepository.PREMIUM_MARGIN, "3000").toLongOrNull() ?: 3000)
        }
    }

    fun chooseTheme(t: String) { theme = t; viewModelScope.launch { c.settings.put(SettingsRepository.THEME, t) } }

    fun saveTexts() {
        viewModelScope.launch {
            c.settings.put(SettingsRepository.DELIVERY_INFO, delivery.trim())
            c.settings.put(SettingsRepository.TEMPLATE_EN, templateEn)
            c.settings.put(SettingsRepository.TEMPLATE_UR, templateUr)
            val mn = Money.parsePercentToBp(minMargin) ?: 1000L; val tg = Money.parsePercentToBp(targetMargin) ?: 2000L; val pr = Money.parsePercentToBp(premiumMargin) ?: 3000L
            if (!(mn <= tg && tg <= pr && pr < 9000)) { message = "Margins must be minimum ≤ target ≤ premium (< 90%)"; return@launch }
            c.settings.put(SettingsRepository.MIN_MARGIN, mn.toString())
            c.settings.put(SettingsRepository.TARGET_MARGIN, tg.toString())
            c.settings.put(SettingsRepository.PREMIUM_MARGIN, pr.toString())
            message = "Settings saved"
        }
    }

    fun resetTemplates() { templateEn = ListingGenerator.DEFAULT_EN_TEMPLATE; templateUr = ListingGenerator.DEFAULT_UR_TEMPLATE }

    private fun work(block: suspend () -> String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            message = runCatching { withContext(Dispatchers.IO) { block() } }.getOrElse { "Failed: ${it.message}" }
            busy = false
        }
    }

    fun backup(uri: Uri, images: Boolean) = work { val n = c.backup.backup(uri, images).getOrThrow(); "Backup saved ($n files)" }
    fun restore(uri: Uri) = work { c.backup.restore(uri).getOrThrow(); restartNeeded = true; "Restore complete — restart the app" }
    fun loadSample() = work { "Sample data added (${c.sample.load()} records, tagged [SAMPLE])" }
    fun removeSample() = work { "Removed ${c.sample.remove()} sample records" }
}

@Composable
fun SettingsScreen(nav: NavController) {
    val vm = appViewModel { SettingsViewModel(it) }
    val ctx = LocalContext.current
    var includeImages by remember { mutableStateOf(true) }
    var confirmRestore by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) vm.backup(uri, includeImages) }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) confirmRestore = uri }

    confirmRestore?.let { uri ->
        ConfirmDialog("Restore backup?", "Current data will be replaced by the backup. A safety copy of the current database is kept in ResellIQ360/Backups.", "Restore", true,
            onConfirm = { vm.restore(uri) }, onDismiss = { confirmRestore = null })
    }

    if (vm.restartNeeded) {
        AlertDialog(onDismissRequest = {}, title = { Text("Restart required") }, text = { Text("The backup was restored. The app will now restart.") },
            confirmButton = {
                TextButton(onClick = {
                    val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    if (i != null) ctx.startActivity(i)
                    Runtime.getRuntime().exit(0)
                }) { Text("Restart now") }
            })
    }

    ScreenColumn {
        SectionCard("Appearance") {
            ChipRow(listOf("DARK", "LIGHT", "SYSTEM"), vm.theme, { it.lowercase().replaceFirstChar { c -> c.uppercase() } }) { vm.chooseTheme(it) }
        }
        SectionCard("Pricing") {
            Text("Margins used for Competitive / Recommended / Premium suggestions.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PercentField("Minimum %", vm.minMargin, { vm.minMargin = it }, Modifier.weight(1f))
                PercentField("Target %", vm.targetMargin, { vm.targetMargin = it }, Modifier.weight(1f))
                PercentField("Premium %", vm.premiumMargin, { vm.premiumMargin = it }, Modifier.weight(1f))
            }
        }
        SectionCard("Listing defaults") {
            Field("Default delivery information", vm.delivery, { vm.delivery = it }, singleLine = false, supporting = "e.g. Cash on delivery all over Pakistan, 3–5 working days. Only write what you actually offer.")
            Text("Template placeholders: {title} {short} {description} {specs} {variants} {warranty} {delivery} {price} {brand} {model}", style = MaterialTheme.typography.bodySmall)
            Field("English template", vm.templateEn, { vm.templateEn = it }, singleLine = false, minLines = 4)
            Field("Roman Urdu template", vm.templateUr, { vm.templateUr = it }, singleLine = false, minLines = 4)
            TextButton(onClick = vm::resetTemplates) { Text("Reset templates") }
        }
        Button(onClick = vm::saveTexts, Modifier.fillMaxWidth()) { Text("Save settings") }

        SectionCard("Backup & restore") {
            Text("Backups are saved only where you choose (phone storage, USB, Google Drive app). Nothing is uploaded by ResellIQ.", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(includeImages, { includeImages = it }); Text("Include images (bigger file)") }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { backupLauncher.launch("ResellIQ360-backup-${Dates.format(System.currentTimeMillis(), "yyyyMMdd-HHmm")}.zip") }, Modifier.weight(1f), enabled = !vm.busy) { Text("Create backup") }
                OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.weight(1f), enabled = !vm.busy) { Text("Restore") }
            }
        }
        SectionCard("Sample data") {
            Text("Adds a few clearly-labelled [SAMPLE] records to try the full workflow. Remove them any time.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::loadSample, Modifier.weight(1f), enabled = !vm.busy) { Text("Load sample") }
                OutlinedButton(onClick = vm::removeSample, Modifier.weight(1f), enabled = !vm.busy) { Text("Remove sample") }
            }
        }
        SectionCard("Privacy") {
            Text("• Everything is stored on this phone only.\n• No login, no cloud, no ads, no analytics, no telemetry.\n• Internet is used only when you import a link or download images.\n• Customer details are never sent anywhere.\n• Courier passwords are never stored.", style = MaterialTheme.typography.bodySmall)
        }
        SectionCard("About") {
            KeyValue("App", "ResellIQ 360")
            KeyValue("Version", BuildConfig.VERSION_NAME)
            Text("Source Smart. Sell Better. Track Every Profit.", style = MaterialTheme.typography.bodySmall)
            Text("Prepared by Tayyab Shoukat | Business Intelligence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(24.dp))
    }
}
