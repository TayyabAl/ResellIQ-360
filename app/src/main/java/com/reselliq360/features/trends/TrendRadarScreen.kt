package com.reselliq360.features.trends

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.entities.TrendSignalEntity
import com.reselliq360.data.repositories.TrendRepository
import com.reselliq360.domain.calculators.TrendPlatform
import com.reselliq360.domain.calculators.TrendScorer
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import com.reselliq360.ui.theme.Positive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScoredTrend(val t: TrendSignalEntity, val score: Int)

class TrendViewModel(private val c: AppContainer) : ViewModel() {
    val trends = c.trends.observeAll()
        .map { list -> val now = System.currentTimeMillis(); list.map { ScoredTrend(it, c.trends.score(it, now)) }.sortedByDescending { it.score } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    var message by mutableStateOf<String?>(null)

    fun record(keyword: String, platform: TrendPlatform, url: String, advertiser: String, price: String, notes: String, done: () -> Unit) {
        viewModelScope.launch {
            runCatching { c.trends.recordSighting(keyword, platform, url, advertiser, Money.parseToPaisa(price), notes) }
                .onSuccess { message = "Saved to Trend Radar"; done() }.onFailure { message = it.message }
        }
    }
    fun seenAgain(t: TrendSignalEntity) { viewModelScope.launch { c.trends.update(t.copy(sightings = t.sightings + 1, lastSeenAt = System.currentTimeMillis())) } }
    fun update(t: TrendSignalEntity) { viewModelScope.launch { c.trends.update(t) } }
    fun delete(t: TrendSignalEntity) { viewModelScope.launch { c.trends.delete(t) } }
}

@Composable
fun TrendRadarScreen(nav: NavController, initialKeyword: String, initialUrl: String) {
    val vm = appViewModel { TrendViewModel(it) }
    val trends by vm.trends.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var showAdd by remember { mutableStateOf(initialKeyword.isNotBlank() || initialUrl.isNotBlank()) }
    var editing by remember { mutableStateOf<TrendSignalEntity?>(null) }
    var search by remember { mutableStateOf("") }
    LaunchedEffect(vm.message) { vm.message?.let { ctx.toast(it); vm.message = null } }

    if (showAdd) AddSightingDialog(initialKeyword, initialUrl, onSave = { k, p, u, a, pr, n -> vm.record(k, p, u, a, pr, n) { showAdd = false } }, onDismiss = { showAdd = false })
    editing?.let { t -> EditSignalDialog(t, onSave = { vm.update(it); editing = null }, onDelete = { vm.delete(t); editing = null }, onDismiss = { editing = null }) }

    ScreenColumn {
        SectionCard("Research what's trending") {
            Text("Search a product idea in the official Meta Ad Library (Pakistan, active ads). Many advertisers + ads running for weeks = a product that is probably selling.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("e.g. smart watch, air fryer, earbuds") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { ctx.openUrl(TrendRepository.adLibraryUrl(search)) }, Modifier.weight(1f), enabled = search.isNotBlank()) { Text("FB Ad Library") }
                OutlinedButton(onClick = { ctx.openUrl(TrendRepository.marketplaceSearchUrl(search)) }, Modifier.weight(1f), enabled = search.isNotBlank()) { Text("Marketplace") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { ctx.openUrl(TrendRepository.darazSearchUrl(search)) }, Modifier.weight(1f), enabled = search.isNotBlank()) { Text("Daraz prices") }
                OutlinedButton(onClick = { ctx.openUrl(TrendRepository.tiktokCreativeCenterUrl()) }, Modifier.weight(1f)) { Text("TikTok top ads") }
            }
            Text("Seeing a product ad on Instagram/Facebook? Tap Share on the ad → ResellIQ 360 → Save to Trend Radar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Button(onClick = { showAdd = true }, Modifier.fillMaxWidth()) { Text("Log a product ad I saw") }
        }

        if (trends.isEmpty()) EmptyState("No trend signals yet", "Every ad you log adds to a product's score. Log the same product again to count another sighting.")
        trends.forEach { (t, score) ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.keyword, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${TrendPlatform.from(t.platform).label} · last seen ${Dates.format(t.lastSeenAt)} · ${t.status.lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("$score", style = MaterialTheme.typography.headlineSmall, color = if (score >= 45) Positive else MaterialTheme.colorScheme.primary)
                        Text(TrendScorer.label(score), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Seen ${t.sightings}× · ${t.activeAdsCount} active ads · longest ${t.daysRunning} days · advertisers: ${t.advertisers.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                t.priceSeenPaisa?.let { Text("Price seen in ads: ${Money.format(it)}", style = MaterialTheme.typography.bodySmall) }
                if (t.notes.isNotBlank()) Text(t.notes, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Row {
                    TextButton(onClick = { vm.seenAgain(t) }) { Text("+1 seen") }
                    TextButton(onClick = { ctx.openUrl(TrendRepository.adLibraryUrl(t.keyword)) }) { Text("Ad Library") }
                    TextButton(onClick = { editing = t }) { Text("Update") }
                }
                Row {
                    if (t.adUrl.isNotBlank()) TextButton(onClick = { ctx.openUrl(t.adUrl) }) { Text("Open ad") }
                    TextButton(onClick = { nav.navigate(Routes.import()) }) { Text("Find supplier → Import") }
                    if (t.linkedProductId != null) TextButton(onClick = { nav.navigate(Routes.product(t.linkedProductId)) }) { Text("Product") }
                }
            }
        }
        Text("Score uses only what you record (sightings, ad counts, days running, advertisers, recency). It is a guide, not market data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AddSightingDialog(keyword0: String, url0: String, onSave: (String, TrendPlatform, String, String, String, String) -> Unit, onDismiss: () -> Unit) {
    var keyword by remember { mutableStateOf(keyword0) }
    var url by remember { mutableStateOf(url0) }
    val guess = when {
        url0.contains("instagram", true) -> TrendPlatform.INSTAGRAM_AD
        url0.contains("ads/library", true) -> TrendPlatform.FB_AD_LIBRARY
        url0.contains("marketplace", true) -> TrendPlatform.FB_MARKETPLACE
        url0.contains("facebook", true) || url0.contains("fb.", true) -> TrendPlatform.FACEBOOK_AD
        url0.contains("tiktok", true) -> TrendPlatform.TIKTOK
        url0.contains("daraz", true) -> TrendPlatform.DARAZ
        else -> TrendPlatform.INSTAGRAM_AD
    }
    var platform by remember { mutableStateOf(guess) }
    var advertiser by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log product ad") },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Product (short name) *", keyword, { keyword = it }, supporting = "Use the same name each time, e.g. \"Ultra smart watch\"")
                ChipRow(TrendPlatform.entries, platform, { it.label }) { platform = it }
                Field("Ad / post link", url, { url = it }, keyboard = KeyboardType.Uri)
                Field("Advertiser / page name", advertiser, { advertiser = it })
                MoneyField("Price shown in ad", price, { price = it })
                Field("Notes (offer, angle, comments…)", notes, { notes = it }, singleLine = false)
            }
        },
        confirmButton = { TextButton(enabled = keyword.isNotBlank(), onClick = { onSave(keyword, platform, url, advertiser, price, notes) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditSignalDialog(t: TrendSignalEntity, onSave: (TrendSignalEntity) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var activeAds by remember { mutableStateOf(t.activeAdsCount.toString()) }
    var days by remember { mutableStateOf(t.daysRunning.toString()) }
    var advertisers by remember { mutableStateOf(t.advertisers) }
    var notes by remember { mutableStateOf(t.notes) }
    var status by remember { mutableStateOf(t.status) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.keyword) },
        text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("From the Ad Library search results:", style = MaterialTheme.typography.bodySmall)
                Field("Active ads count", activeAds, { activeAds = it.filter(Char::isDigit) }, keyboard = KeyboardType.Number)
                Field("Longest-running ad (days)", days, { days = it.filter(Char::isDigit) }, keyboard = KeyboardType.Number)
                Field("Advertisers (comma separated)", advertisers, { advertisers = it }, singleLine = false)
                Field("Notes", notes, { notes = it }, singleLine = false)
                ChipRow(listOf("WATCHING", "TESTING", "SELLING", "DROPPED"), status, { it.lowercase() }) { status = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(t.copy(activeAdsCount = activeAds.toIntOrNull() ?: 0, daysRunning = days.toIntOrNull() ?: 0, advertisers = advertisers.trim(), notes = notes.trim(), status = status))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
