package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.core.Dates
import com.saleone.data.ProductEntity
import com.saleone.data.ProductStatus
import com.saleone.data.SourceEntity
import com.saleone.domain.PricingEngine
import com.saleone.ui.Gap
import com.saleone.ui.KeyValue
import com.saleone.ui.LocalApp
import com.saleone.ui.Pill
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.money
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import kotlinx.coroutines.launch

private val detailTabs = listOf("Overview", "Compare", "Pricing", "FB Kit", "Images", "Orders")

@Composable
fun ProductDetailScreen(nav: NavHostController, id: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val product by app.repo.product(id).collectAsState(initial = null)
    val sources by app.repo.sources(id).collectAsState(initial = emptyList())
    val pOrders by app.repo.productOrders(id).collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val p = product
    Screen(
        title = p?.title ?: "Product",
        subtitle = p?.sku,
        onBack = { nav.popBackStack() },
        actions = {
            if (p != null) {
                IconButton(onClick = { scope.launch { app.repo.saveProduct(p.copy(favorite = !p.favorite)) } }) {
                    Icon(if (p.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, contentDescription = "Favourite", tint = if (p.favorite) Warning else MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { nav.navigate(Routes.edit(id)) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                            menu = false
                            scope.launch { val nid = app.repo.duplicateProduct(p); nav.navigate(Routes.product(nid)) }
                        })
                        DropdownMenuItem(text = { Text("Archive") }, onClick = { menu = false; scope.launch { app.repo.setStatus(id, ProductStatus.ARCHIVED) } })
                        DropdownMenuItem(text = { Text("Delete", color = Negative) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        }
    ) { pad ->
        if (p == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { Text("Loading…") }
            return@Screen
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background) {
                detailTabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> OverviewTab(nav, p, sources, pOrders) { tab = it }
                1 -> CompareTab(nav, p, sources)
                2 -> PricingTab(p, sources)
                3 -> FbKitTab(p)
                4 -> ImagesTab(nav, p)
                else -> ProductOrdersTab(nav, p)
            }
        }
    }

    if (confirmDelete && p != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Product delete karein?") },
            text = { Text("${p.sku} aur us ke sources/price history delete ho jayenge. Orders rahenge.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { app.repo.deleteProduct(p); ctx.toast("Delete ho gaya"); nav.popBackStack() }
                }) { Text("Delete", color = Negative) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun OverviewTab(nav: NavHostController, p: ProductEntity, sources: List<SourceEntity>, orders: List<com.saleone.data.OrderEntity>, goTab: (Int) -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val best = sources.filter { it.available && it.price != null }.minByOrNull { it.price!! }
    val profit = if (p.myPrice != null && best?.price != null) PricingEngine.profitAt(p.myPrice, app.repo.pricingInput(best.price, s)) else null
    val ageDays = p.listedAt?.let { (System.currentTimeMillis() - it) / Insights.DAY }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (p.imageList.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(p.imageList) { img ->
                    AsyncImage(
                        model = img, contentDescription = null, contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = 240.dp, height = 200.dp)
                            .clip(RoundedCornerShape(18.dp)).background(Color.White)
                            .clickable {
                                app.viewerRefs = p.imageList; app.viewerIndex = p.imageList.indexOf(img).coerceAtLeast(0); app.viewerPid = p.id
                                nav.navigate(Routes.VIEWER)
                            }.padding(8.dp)
                    )
                }
            }
        }
        val flow = com.saleone.domain.FlowEngine.state(sources.size, p.myPrice, p.imageList.size, p.status, orders)
        val go: (com.saleone.domain.FlowStep) -> Unit = { st ->
            when (st) {
                com.saleone.domain.FlowStep.SOURCE -> goTab(1)
                com.saleone.domain.FlowStep.PRICE -> goTab(2)
                com.saleone.domain.FlowStep.MEDIA -> goTab(4)
                com.saleone.domain.FlowStep.LIST -> goTab(3)
                com.saleone.domain.FlowStep.SELL -> nav.navigate(Routes.order(pid = p.id))
                com.saleone.domain.FlowStep.CASH -> goTab(5)
            }
        }
        SCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Progress", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("${flow.done.size}/6", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Gap(8.dp)
            com.saleone.ui.FlowStepper(flow, onStep = go)
            val next = flow.next
            if (next != null) {
                Gap(10.dp)
                Button(onClick = { go(next) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Next: ${next.title} — ${com.saleone.ui.stepHint(next)}", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            } else {
                Gap(8.dp)
                Text("Is product ka poora cycle complete!", color = Positive, style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(p.title, style = MaterialTheme.typography.titleLarge)
        com.saleone.ui.Wrap {
            Pill(p.sku, MaterialTheme.colorScheme.onSurfaceVariant)
            Pill(ProductStatus.label(p.status), statusColor(p.status))
            if (p.brand.isNotBlank()) Pill(p.brand)
        }
        SCard {
            KeyValue("Meri price", money(p.myPrice), MaterialTheme.colorScheme.primary, bold = true)
            KeyValue("Sab se sasta source", best?.let { "${money(it.price)} (${it.site})" } ?: "—")
            KeyValue("Andaza profit / order", profit?.let { money(it) } ?: "—", if ((profit ?: 0L) >= s.minProfit) Positive else Negative, bold = true)
            KeyValue("Sources", "${sources.size}")
            if (p.marketPrice != null) KeyValue("Market / FB price", money(p.marketPrice))
            KeyValue("Listing age", ageDays?.let { "$it din" } ?: "List nahi hui")
            KeyValue("Created", Dates.format(p.createdAt))
        }
        if (profit != null && profit < s.minProfit) {
            SCard {
                Text("Is price par profit kam hai", color = Negative, style = MaterialTheme.typography.titleSmall)
                Text("Pricing tab mein nayi price dekhein.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { goTab(2) }) { Text("Pricing kholo →") }
            }
        }
        SectionTitle("Status")
        com.saleone.ui.Wrap(gap = 8.dp) {
            listOf(ProductStatus.DRAFT, ProductStatus.LISTED, ProductStatus.SOLD_OUT).forEach { st ->
                FilterChip(selected = p.status == st, onClick = { scope.launch { app.repo.setStatus(p.id, st) } }, label = { Text(ProductStatus.label(st)) })
            }
        }
        if (p.status == ProductStatus.LISTED) {
            OutlinedButton(onClick = { scope.launch { app.repo.renewListing(p.id) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Listing renew ki (age reset)")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { goTab(3) }, modifier = Modifier.weight(1f)) { Text("FB Kit") }
            OutlinedButton(onClick = { nav.navigate(Routes.order(pid = p.id)) }, modifier = Modifier.weight(1f)) { Text("+ Order") }
        }
        if (p.specList.isNotEmpty()) {
            SectionTitle("Specs")
            SCard { p.specList.take(20).forEach { KeyValue(it.first, it.second) } }
        }
        if (p.notes.isNotBlank()) {
            SectionTitle("Notes")
            SCard { Text(p.notes, style = MaterialTheme.typography.bodyMedium) }
        }
        Gap(20.dp)
    }
}
