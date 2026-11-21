package com.saleone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Update
import com.saleone.core.Dates
import com.saleone.data.AlertKind
import com.saleone.data.AppSettings
import com.saleone.data.CodStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductRow
import com.saleone.data.ProductStatus
import com.saleone.domain.FlowEngine
import com.saleone.domain.FlowStep
import com.saleone.domain.OrderMath
import com.saleone.domain.PricingEngine
import com.saleone.domain.PricingInput
import com.saleone.ui.ActionTile
import com.saleone.ui.AnimatedMoney
import com.saleone.ui.BrandLogo
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SectionTitle
import com.saleone.ui.StatTile
import com.saleone.ui.Thumb
import com.saleone.ui.Wordmark
import com.saleone.ui.money
import com.saleone.ui.switchTab
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.theme.Warning
import com.saleone.ui.toast
import com.saleone.work.PriceWatchWorker

object Insights {
    const val DAY = 24L * 60 * 60 * 1000

    fun isStale(p: ProductRow, s: AppSettings, now: Long = System.currentTimeMillis()): Boolean =
        p.status == ProductStatus.LISTED && p.listedAt != null && now - p.listedAt >= s.staleDays * DAY

    fun input(cost: Long, s: AppSettings) = PricingInput(
        cost = cost, delivery = s.deliveryCost, packaging = s.packaging, codFeeBp = s.codFeeBp, returnRiskBp = s.returnRiskBp,
        targetMarginBp = s.targetMarginBp, minProfit = s.minProfit, roundStep = s.roundStep, end99 = s.end99
    )

    fun profit(p: ProductRow, s: AppSettings): Long? {
        val price = p.myPrice ?: return null
        val cost = p.bestCost ?: return null
        return PricingEngine.profitAt(price, input(cost, s))
    }

    fun lossRisk(p: ProductRow, s: AppSettings): Boolean {
        if (p.status == ProductStatus.ARCHIVED || p.status == ProductStatus.SOLD_OUT) return false
        val pr = profit(p, s) ?: return false
        return pr < s.minProfit
    }

    fun isOpen(o: OrderEntity) = o.status !in listOf(OrderStatus.DELIVERED, OrderStatus.RETURNED, OrderStatus.CANCELLED)

    fun codPending(orders: List<OrderEntity>): Long = orders
        .filter { (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.DISPATCHED) && it.codStatus != CodStatus.RECEIVED }
        .sumOf { OrderMath.codDue(it) }

    fun monthProfit(orders: List<OrderEntity>, now: Long = System.currentTimeMillis()): Long {
        val start = Dates.startOfMonth(now)
        return orders.filter { it.updatedAt >= start && (it.status == OrderStatus.DELIVERED || it.status == OrderStatus.RETURNED) }
            .sumOf { OrderMath.actualProfit(it) }
    }

    fun imageCount(p: ProductRow) = p.images.lineSequence().count { it.isNotBlank() }

    fun flow(p: ProductRow, orders: List<OrderEntity>) =
        FlowEngine.state(p.sourceCount, p.myPrice, imageCount(p), p.status, orders.filter { it.productId == p.id })
}

@Composable
fun ProductMini(p: ProductRow, note: String, noteColor: Color, onClick: () -> Unit) {
    SCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(p.mainImage, 46.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.sku} • ${money(p.myPrice)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Text(note, color = noteColor, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun AlertRow(a: com.saleone.data.AlertEntity, onClick: () -> Unit) {
    val (icon, color) = when (a.kind) {
        AlertKind.PRICE_UP -> androidx.compose.material.icons.Icons.Outlined.TrendingUp to Negative
        AlertKind.PRICE_DOWN -> androidx.compose.material.icons.Icons.Outlined.TrendingDown to Positive
        AlertKind.LOSS -> androidx.compose.material.icons.Icons.Outlined.WarningAmber to Negative
        AlertKind.UNAVAILABLE -> androidx.compose.material.icons.Icons.Outlined.Block to Warning
        else -> androidx.compose.material.icons.Icons.Outlined.Update to Warning
    }
    SCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (a.read) FontWeight.Medium else FontWeight.Bold)
                Text(a.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(Dates.formatDateTime(a.at), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!a.read) Box(Modifier.padding(top = 4.dp).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}
