package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.data.AppSettings
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.ui.EmptyState
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import java.util.Locale

private val filters = listOf("All", "Draft", "Listed", "Sold out", "Old", "Loss risk", "Favourite")
private val sorts = listOf("Newest", "Profit ↓", "Price ↑", "Price ↓")

@Composable
fun ProductsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val s by app.settings.state.collectAsState()
    val rows by app.repo.productRows().collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var sort by rememberSaveable { mutableStateOf("Newest") }
    var addMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    val shown = remember(rows, query, filter, sort, s) {
        val q = query.trim().lowercase(Locale.ROOT)
        rows.filter { p ->
            (q.isEmpty() || p.title.lowercase(Locale.ROOT).contains(q) || p.sku.lowercase(Locale.ROOT).contains(q) || p.brand.lowercase(Locale.ROOT).contains(q)) &&
                when (filter) {
                    "Draft" -> p.status == ProductStatus.DRAFT
                    "Listed" -> p.status == ProductStatus.LISTED
                    "Sold out" -> p.status == ProductStatus.SOLD_OUT
                    "Old" -> Insights.isStale(p, s)
                    "Loss risk" -> Insights.lossRisk(p, s)
                    "Favourite" -> p.favorite
                    else -> p.status != ProductStatus.ARCHIVED
                }
        }.let { list ->
            when (sort) {
                "Profit ↓" -> list.sortedByDescending { Insights.profit(it, s) ?: Long.MIN_VALUE }
                "Price ↑" -> list.sortedBy { it.myPrice ?: Long.MAX_VALUE }
                "Price ↓" -> list.sortedByDescending { it.myPrice ?: Long.MIN_VALUE }
                else -> list
            }
        }
    }

    Screen(
        title = "Products",
        subtitle = "${rows.size} products",
        onBack = { nav.popBackStack() },
        actions = {
            Box {
                androidx.compose.material3.TextButton(onClick = { sortMenu = true }) { Text(sort) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    sorts.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { sort = o; sortMenu = false }) }
                }
            }
        },
        floating = {
            Box {
                ExtendedFloatingActionButton(
                    onClick = { addMenu = true },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text("Product") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text(com.saleone.ui.tr("Paste a link", "Link paste karo")) }, onClick = { addMenu = false; nav.navigate(Routes.wizard()) })
                    DropdownMenuItem(text = { Text(com.saleone.ui.tr("Import from browser", "Browser se import")) }, onClick = { addMenu = false; nav.navigate(Routes.browser("https://www.google.com")) })
                    DropdownMenuItem(text = { Text(com.saleone.ui.tr("From Deals / Radar", "Deals / Radar se")) }, onClick = { addMenu = false; nav.navigate(Routes.RADAR) })
                    DropdownMenuItem(text = { Text(com.saleone.ui.tr("Manual entry", "Manual entry")) }, onClick = { addMenu = false; nav.navigate(Routes.edit(url = "manual")) })
                }
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search title, SKU, brand") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
            }
            if (shown.isEmpty()) {
                EmptyState("", if (rows.isEmpty()) com.saleone.ui.tr("Add your first product", "Pehla product add karein") else com.saleone.ui.tr("Nothing found", "Kuch nahi mila"),
                    if (rows.isEmpty()) com.saleone.ui.tr("Paste any product link, or open a product in the browser and tap Import.", "Kisi bhi website ka product link paste karein, ya browser mein product khol kar Import dabayein.")
                    else com.saleone.ui.tr("Try another filter or search.", "Filter ya search badal kar dekhein."))
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown, key = { it.id }) { p -> ProductCard(p, s) { nav.navigate(Routes.product(p.id)) } }
                }
            }
        }
    }
}

@Composable
fun ProductCard(p: ProductRow, s: AppSettings, onClick: () -> Unit) {
    val profit = Insights.profit(p, s)
    val stale = Insights.isStale(p, s)
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p.mainImage, 72.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                com.saleone.ui.Wrap(modifier = Modifier.padding(top = 4.dp)) {
                    Pill(p.sku, MaterialTheme.colorScheme.onSurfaceVariant)
                    Pill(ProductStatus.label(p.status), statusColor(p.status))
                    if (stale) Pill("Old", Warning)
                    if (p.favorite) Pill("★", Warning)
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(money(p.myPrice), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Cost ${money(p.bestCost)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (profit != null) Text(
                        (if (profit >= 0) "+" else "") + money(profit),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (profit >= s.minProfit) Positive else Negative
                    )
                }
            }
        }
    }
}

@Composable
fun statusColor(status: String) = when (status) {
    ProductStatus.LISTED -> Positive
    ProductStatus.SOLD_OUT -> Negative
    ProductStatus.ARCHIVED -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> Warning
}
