package com.saleone.domain

import com.saleone.data.CodStatus
import com.saleone.data.OrderEntity
import com.saleone.data.OrderStatus
import com.saleone.data.ProductStatus

/** The Sale One business framework: every product moves through these 6 steps. */
enum class FlowStep(val no: Int, val title: String, val hint: String, val emoji: String) {
    SOURCE(1, "Source", "Product dhoondo, source link + cost add karo", "🔎"),
    PRICE(2, "Price", "COD profit ke sath selling price lagao", "💰"),
    MEDIA(3, "Images", "Clean images: crop, background, card", "🖼"),
    LIST(4, "List", "FB Kit copy karke Marketplace par lagao", "📣"),
    SELL(5, "Sell", "Order lo, source se mangwao, dispatch karo", "📦"),
    CASH(6, "COD", "Courier se paisa wasool, profit lock", "💵");
}

data class FlowState(val done: Set<FlowStep>) {
    val next: FlowStep? get() = FlowStep.values().firstOrNull { it !in done }
    val progress: Float get() = done.size / FlowStep.values().size.toFloat()
}

object FlowEngine {
    fun state(
        sourceCount: Int, myPrice: Long?, imageCount: Int, status: String, orders: List<OrderEntity>
    ): FlowState {
        val d = mutableSetOf<FlowStep>()
        if (sourceCount > 0) d += FlowStep.SOURCE
        if (myPrice != null) d += FlowStep.PRICE
        if (imageCount > 0) d += FlowStep.MEDIA
        if (status == ProductStatus.LISTED || status == ProductStatus.SOLD_OUT || orders.isNotEmpty()) d += FlowStep.LIST
        if (orders.any { it.status != OrderStatus.CANCELLED }) d += FlowStep.SELL
        if (orders.any { it.codStatus == CodStatus.RECEIVED }) d += FlowStep.CASH
        return FlowState(d)
    }
}
