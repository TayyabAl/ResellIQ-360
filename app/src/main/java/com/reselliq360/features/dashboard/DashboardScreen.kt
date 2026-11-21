package com.reselliq360.features.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.reselliq360.AppContainer
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.data.repositories.DashboardNumbers
import com.reselliq360.data.repositories.MonthPoint
import com.reselliq360.domain.calculators.OrderStatus
import com.reselliq360.navigation.Routes
import com.reselliq360.ui.components.*
import com.reselliq360.ui.theme.Positive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(c: AppContainer) : ViewModel() {
    val numbers = c.reports.observeDashboard().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardNumbers())
    val productCount = c.products.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val activeCount = c.products.observeActiveCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val listingCount = c.listings.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val recentProducts = c.products.observeRows("", 0, "", 5).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentOrders = c.orders.observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun DashboardScreen(nav: NavController) {
    val vm = appViewModel { DashboardViewModel(it) }
    val n by vm.numbers.collectAsStateWithLifecycle()
    val products by vm.productCount.collectAsStateWithLifecycle()
    val active by vm.activeCount.collectAsStateWithLifecycle()
    val listings by vm.listingCount.collectAsStateWithLifecycle()
    val recentProducts by vm.recentProducts.collectAsStateWithLifecycle()
    val recentOrders by vm.recentOrders.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    ScreenColumn {
        OutlinedTextField(
            value = search, onValueChange = { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search products, brands, codes…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (search.isNotBlank()) TextButton(onClick = { nav.navigate(Routes.products(search)) }) { Text("Go") } }
        )

        SectionCard("Quick actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { nav.navigate(Routes.import()) }, Modifier.weight(1f)) { Text("Import URL") }
                OutlinedButton(onClick = { nav.navigate(Routes.order(0)) }, Modifier.weight(1f)) { Text("New order") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { nav.navigate(Routes.profit()) }, Modifier.weight(1f)) { Text("Profit calc") }
                OutlinedButton(onClick = { nav.navigate(Routes.trends()) }, Modifier.weight(1f)) { Text("Trend Radar") }
            }
        }

        if (products == 0 && n.totalOrders == 0) {
            SectionCard {
                EmptyState(
                    "Welcome to ResellIQ 360",
                    "No data yet. Import your first product from a website link, or share a link from your browser/Instagram to ResellIQ.",
                    "Import first product"
                ) { nav.navigate(Routes.import()) }
            }
        }

        StatGrid(listOf(
            Triple("Products imported", products.toString(), null),
            Triple("Active products", active.toString(), null),
            Triple("Listings", listings.toString(), null),
            Triple("Total orders", n.totalOrders.toString(), null),
            Triple("Pending orders", n.pendingOrders.toString(), null),
            Triple("Delivered", n.delivered.toString(), null),
            Triple("Returned", n.returned.toString(), null),
            Triple("Pending COD", Money.format(n.pendingCodPaisa), null),
            Triple("Expected profit (est.)", Money.format(n.expectedProfitPaisa), profitColor(n.expectedProfitPaisa)),
            Triple("Realized profit", Money.format(n.realizedProfitPaisa), profitColor(n.realizedProfitPaisa)),
            Triple("This month settled", Money.format(n.monthlyRevenuePaisa), null),
            Triple("This month expenses", Money.format(n.monthlyExpensesPaisa), null)
        )) { label ->
            when {
                label.contains("order", true) || label == "Delivered" || label == "Returned" -> nav.navigate(Routes.ORDERS)
                label.contains("COD", true) || label.contains("settled") -> nav.navigate(Routes.COD)
                label.contains("product", true) -> nav.navigate(Routes.products())
                label == "Listings" -> nav.navigate(Routes.listing())
                else -> nav.navigate(Routes.REPORTS)
            }
        }

        SectionCard("Profit performance (6 months)") {
            if (n.chart.all { it.expectedPaisa == 0L && it.realizedPaisa == 0L }) {
                Text("No orders yet — the chart fills in as you record orders and COD settlements.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ProfitChart(n.chart)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend(MaterialTheme.colorScheme.primary, "Expected (est.)")
                    Legend(Positive, "Realized (settled)")
                }
            }
        }

        SectionCard("Recent products", action = { TextButton(onClick = { nav.navigate(Routes.products()) }) { Text("All") } }) {
            if (recentProducts.isEmpty()) Text("No products yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            recentProducts.forEach { p ->
                Row(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.product(p.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.code} · ${p.brandName ?: "No brand"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(Money.format(p.supplierPricePaisa), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SectionCard("Recent orders", action = { TextButton(onClick = { nav.navigate(Routes.ORDERS) }) { Text("All") } }) {
            if (recentOrders.isEmpty()) Text("No orders yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            recentOrders.forEach { o ->
                Row(Modifier.fillMaxWidth().clickable { nav.navigate(Routes.order(o.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${o.orderCode} · ${o.customerName}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Dates.format(o.orderDate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(OrderStatus.from(o.status).label)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatGrid(items: List<Triple<String, String, Color?>>, onClick: (String) -> Unit) {
    items.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (label, value, color) -> StatCard(label, value, Modifier.weight(1f), color) { onClick(label) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) { drawRect(color) }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProfitChart(points: List<MonthPoint>) {
    val expColor = MaterialTheme.colorScheme.primary
    val realColor = Positive
    val axis = MaterialTheme.colorScheme.outline
    val maxAbs = (points.flatMap { listOf(kotlin.math.abs(it.expectedPaisa), kotlin.math.abs(it.realizedPaisa)) }.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Column {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val hasNeg = points.any { it.expectedPaisa < 0 || it.realizedPaisa < 0 }
            val zeroY = if (hasNeg) size.height / 2 else size.height
            val scale = (if (hasNeg) size.height / 2 else size.height) / maxAbs.toFloat()
            drawLine(axis, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 2f)
            val group = size.width / points.size
            val barW = group * 0.3f
            points.forEachIndexed { i, p ->
                val x = i * group + group * 0.15f
                fun bar(v: Long, dx: Float, c: Color) {
                    val h = v * scale
                    val top = if (h >= 0) zeroY - h else zeroY
                    drawRect(c, Offset(x + dx, top), Size(barW, kotlin.math.abs(h)))
                }
                bar(p.expectedPaisa, 0f, expColor)
                bar(p.realizedPaisa, barW + 4f, realColor)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            points.forEach { Text(it.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
