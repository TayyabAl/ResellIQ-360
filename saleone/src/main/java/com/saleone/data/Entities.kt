package com.saleone.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** All money values are Long paisa (Rs 1 = 100). Percentages are basis points (1% = 100). */

object ProductStatus {
    const val DRAFT = "DRAFT"
    const val LISTED = "LISTED"
    const val SOLD_OUT = "SOLD_OUT"
    const val ARCHIVED = "ARCHIVED"
    val all = listOf(DRAFT, LISTED, SOLD_OUT, ARCHIVED)
    fun label(s: String) = when (s) {
        DRAFT -> "Draft"; LISTED -> "Listed"; SOLD_OUT -> "Sold out"; ARCHIVED -> "Archived"; else -> s
    }
}

@Entity(tableName = "products", indices = [Index(value = ["sku"], unique = true)])
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sku: String,
    val title: String,
    val brand: String = "",
    val model: String = "",
    val category: String = "Electronics & computers",
    val condition: String = "New",
    val description: String = "",
    /** "Key: Value" per line */
    val specs: String = "",
    /** Image URLs or local file paths, one per line; first is the main image. */
    val images: String = "",
    val myPrice: Long? = null,
    /** Source cost at the time my price was set — used for loss alerts. */
    val costBasis: Long? = null,
    /** Competitor / FB Marketplace price the user observed. */
    val marketPrice: Long? = null,
    val status: String = ProductStatus.DRAFT,
    val fbUrl: String = "",
    val listedAt: Long? = null,
    val lastStaleAlertAt: Long? = null,
    val notes: String = "",
    val favorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // ---- v3 ----
    /** Business category / subcategory (Category Intelligence), separate from the FB category. */
    val bizCategory: String = "",
    val subcategory: String = "",
    /** Permanent unique ID that never changes for the product's lifetime (also survives backups). */
    val uuid: String = java.util.UUID.randomUUID().toString()
) {
    val imageList: List<String> get() = images.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val specList: List<Pair<String, String>>
        get() = specs.lines().mapNotNull { l ->
            val i = l.indexOf(':')
            if (i <= 0) null else l.substring(0, i).trim() to l.substring(i + 1).trim()
        }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
}

@Entity(
    tableName = "sources",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")]
)
data class SourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val site: String,
    val url: String = "",
    val price: Long? = null,
    val oldPrice: Long? = null,
    val available: Boolean = true,
    val watch: Boolean = true,
    val lastChecked: Long? = null,
    val lastChanged: Long? = null,
    val lastError: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "price_history",
    foreignKeys = [ForeignKey(entity = SourceEntity::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sourceId"), Index("productId")]
)
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val sourceId: Long,
    val price: Long,
    val at: Long = System.currentTimeMillis()
)

object AlertKind {
    const val PRICE_UP = "PRICE_UP"
    const val PRICE_DOWN = "PRICE_DOWN"
    const val LOSS = "LOSS"
    const val UNAVAILABLE = "UNAVAILABLE"
    const val STALE = "STALE"
    const val POSTER = "POSTER"
}

@Entity(tableName = "alerts", indices = [Index("productId")])
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val sourceId: Long? = null,
    val kind: String,
    val title: String,
    val message: String,
    val oldPrice: Long? = null,
    val newPrice: Long? = null,
    val read: Boolean = false,
    val at: Long = System.currentTimeMillis()
)

@Entity(tableName = "ideas")
data class IdeaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val site: String = "",
    val url: String = "",
    val price: Long? = null,
    val oldPrice: Long? = null,
    val imageUrl: String = "",
    /** e.g. "1.2K sold" from Daraz */
    val soldInfo: String = "",
    val notes: String = "",
    val starred: Boolean = false,
    val productId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

object Platform {
    const val SHOPIFY = "SHOPIFY"
    const val DARAZ = "DARAZ"
    const val WOO = "WOO"
    const val OTHER = "OTHER"
    val all = listOf(SHOPIFY, WOO, DARAZ, OTHER)
}

@Entity(tableName = "sites")
data class SiteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val homeUrl: String,
    val saleUrl: String = "",
    /** Search URL with {q} placeholder */
    val searchUrl: String = "",
    val platform: String = Platform.OTHER,
    val enabled: Boolean = true,
    val sort: Int = 0,
    // ---- v2: supplier database ----
    val phone: String = "",
    val city: String = "",
    val category: String = "",
    val notes: String = "",
    val rating: Int = 0,
    // ---- v4: competitor intel ----
    val role: String = SiteRole.SUPPLIER
)

object OrderStatus {
    const val PENDING = "PENDING"
    const val SOURCED = "SOURCED"
    const val DISPATCHED = "DISPATCHED"
    const val DELIVERED = "DELIVERED"
    const val RETURNED = "RETURNED"
    const val CANCELLED = "CANCELLED"
    val all = listOf(PENDING, SOURCED, DISPATCHED, DELIVERED, RETURNED, CANCELLED)
    fun label(s: String) = when (s) {
        PENDING -> "Pending"; SOURCED -> "Source se order"; DISPATCHED -> "Dispatched"
        DELIVERED -> "Delivered"; RETURNED -> "Returned"; CANCELLED -> "Cancelled"; else -> s
    }
}

object CodStatus {
    const val NOT_DUE = "NOT_DUE"
    const val PENDING = "PENDING"
    const val RECEIVED = "RECEIVED"
    fun label(s: String) = when (s) {
        NOT_DUE -> "Abhi nahi"; PENDING -> "Courier ke paas"; RECEIVED -> "Mil gaya"; else -> s
    }
}

@Entity(tableName = "orders", indices = [Index("productId"), Index(value = ["code"], unique = true)])
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val productId: Long? = null,
    val sku: String = "",
    val title: String = "",
    val qty: Int = 1,
    val salePrice: Long = 0,
    val costPrice: Long = 0,
    val deliveryCost: Long = 0,
    val codFee: Long = 0,
    val packaging: Long = 0,
    val otherCost: Long = 0,
    val customerName: String = "",
    val phone: String = "",
    val city: String = "",
    val address: String = "",
    val courier: String = "",
    val tracking: String = "",
    val status: String = OrderStatus.PENDING,
    val codStatus: String = CodStatus.NOT_DUE,
    val codReceived: Long? = null,
    val returnLoss: Long = 0,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** Product with its cheapest available source, for lists. */
data class ProductRow(
    val id: Long,
    val sku: String,
    val title: String,
    val brand: String,
    val images: String,
    val myPrice: Long?,
    val costBasis: Long?,
    val status: String,
    val listedAt: Long?,
    val favorite: Boolean,
    val createdAt: Long,
    val bestCost: Long?,
    val sourceCount: Int,
    val bizCategory: String = ""
) {
    val mainImage: String? get() = images.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
}

object LeadStatus {
    const val NEW = "NEW"
    const val TALKING = "TALKING"
    const val OFFER = "OFFER"
    const val ORDERED = "ORDERED"
    const val LOST = "LOST"
    val all = listOf(NEW, TALKING, OFFER, ORDERED, LOST)
    val open = listOf(NEW, TALKING, OFFER)
    fun label(s: String) = when (s) {
        NEW -> "New"; TALKING -> "Talking"; OFFER -> "Offer"; ORDERED -> "Ordered"; LOST -> "Lost"; else -> s
    }
}

/** A buyer who messaged (FB Marketplace / WhatsApp / Instagram) — the sales pipeline before an order. */
@Entity(tableName = "leads")
data class LeadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val productId: Long? = null,
    val productTitle: String = "",
    val channel: String = "FB Marketplace",
    val status: String = LeadStatus.NEW,
    val offer: Long? = null,
    val followUpAt: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** Category Intelligence: parent categories (parentId = null) and subcategories with match keywords. */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentId: Long? = null,
    /** Comma-separated words that identify this category in a product title / search. */
    val keywords: String = "",
    val sort: Int = 0
)

/** Activity log — what happened and when (imports, prices, listings, orders, backups). */
@Entity(tableName = "activity")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long = System.currentTimeMillis(),
    val kind: String,
    val message: String,
    val productId: Long? = null
)
