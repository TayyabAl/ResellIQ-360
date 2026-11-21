package com.saleone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.saleone.core.SupplierDirectory
import com.saleone.core.UrlValidator
import com.saleone.data.SiteEntity
import kotlinx.coroutines.launch

data class SupplierPick(val name: String, val url: String, val platform: String)

/**
 * Supplier name with live website suggestions: your saved suppliers first, then the built-in
 * directory of Pakistani stores, then "find website" (checks name.pk / name.com.pk / …).
 * Picking a new one saves it to the supplier database automatically.
 */
@Composable
fun SupplierField(name: String, onName: (String) -> Unit, onPick: (SupplierPick) -> Unit, modifier: Modifier = Modifier, label: String = "Supplier / store name", autoSave: Boolean = true) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    var picked by remember { mutableStateOf<String?>(null) }
    var probing by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<String>>(emptyList()) }

    val q = name.trim()
    val showSuggestions = q.length >= 2 && picked != q
    val saved = if (showSuggestions) sites.filter { it.name.contains(q, true) || UrlValidator.host(it.homeUrl).contains(q.replace(" ", ""), true) }.take(4) else emptyList()
    val known = if (showSuggestions) SupplierDirectory.suggest(q).filter { k -> saved.none { UrlValidator.host(it.homeUrl) == UrlValidator.host(k.url) } } else emptyList()

    fun choose(p: SupplierPick) {
        picked = p.name; found = emptyList()
        onName(p.name)
        onPick(p)
        if (autoSave && sites.none { UrlValidator.host(it.homeUrl).equals(UrlValidator.host(p.url), true) }) {
            scope.launch {
                app.repo.saveSite(SiteEntity(name = p.name, homeUrl = p.url, platform = p.platform, sort = sites.size + 1,
                    searchUrl = if (p.platform == "SHOPIFY") p.url.trimEnd('/') + "/search?q={q}" else if (p.platform == "DARAZ") "https://www.daraz.pk/catalog/?q={q}" else ""))
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        Field(name, { onName(it); picked = null; found = emptyList() }, label)
        if (showSuggestions && (saved.isNotEmpty() || known.isNotEmpty() || q.length >= 3)) {
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
                    .then(Modifier)
            ) {
                SCard(padding = 4.dp) {
                    saved.forEach { s -> SuggestionRow(Icons.Outlined.Storefront, s.name, UrlValidator.host(s.homeUrl), tr("Saved", "Saved")) { choose(SupplierPick(s.name, s.homeUrl, s.platform)) } }
                    known.forEach { k -> SuggestionRow(Icons.Outlined.Language, k.name, UrlValidator.host(k.url), null) { choose(SupplierPick(k.name, k.url, k.platform)) } }
                    found.forEach { u -> SuggestionRow(Icons.Outlined.Language, q, UrlValidator.host(u), tr("Found", "Mil gayi")) { choose(SupplierPick(q, u, "OTHER")) } }
                    if (saved.isEmpty() && known.isEmpty() && q.length >= 3) {
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                            if (probing) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                            TextButton(onClick = {
                                probing = true
                                scope.launch { found = SupplierDirectory.probe(q); probing = false }
                            }, enabled = !probing) {
                                Icon(Icons.Outlined.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text(if (probing) tr("Searching website…", "Website dhoond rahe hain…") else tr("Find website for \"$q\"", "\"$q\" ki website dhoondo"))
                            }
                        }
                        if (!probing && found.isEmpty()) {
                            Text(tr("Or type the website below.", "Ya neeche website likh dein."), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, tag: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (tag != null) Pill(tag)
    }
}
