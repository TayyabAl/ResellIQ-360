package com.reselliq360.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Money: Long paisa. Percentages: Long basis points. Time: Long epoch millis (UTC).

@Entity(tableName = "brands", indices = [Index(value = ["name"], unique = true)])
data class BrandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val logoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "suppliers", indices = [Index(value = ["name"])])
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val website: String = "",
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val location: String = "",
    val paymentTerms: String = "",
    val deliveryTerms: String = "",
    val returnPolicy: String = "",
    val notes: String = "",
    val rating: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(entity = BrandEntity::class, parentColumns = ["id"], childColumns = ["brandId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["code"], unique = true), Index("brandId"), Index("supplierId"), Index("normalizedUrl"), Index("status"), Index("title")]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val title: String,
    val brandId: Long? = null,
    val supplierId: Long? = null,
    val model: String = "",
    val sku: String = "",
    val supplierPricePaisa: Long = 0,
    val currency: String = "PKR",
    val description: String = "",
    /** "Key: Value" per line */
    val specs: String = "",
    val warranty: String = "",
    val availability: String = "",
    val condition: String = "New",
    val category: String = "",
    val sourceWebsite: String = "",
    val originalUrl: String = "",
    val normalizedUrl: String = "",
    /** ACTIVE or ARCHIVED */
    val status: String = "ACTIVE",
    val userVerified: Boolean = false,
    val extractionMethods: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "product_sources",
    foreignKeys = [
        ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("productId"), Index("supplierId")]
)
data class ProductSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val supplierId: Long? = null,
    val supplierName: String,
    val url: String = "",
    val pricePaisa: Long = 0,
    val deliveryPaisa: Long = 0,
    val warranty: String = "",
    val available: Boolean = true,
    val variant: String = "",
    val lastVerifiedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "product_images",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId"), Index("downloadState")]
)
data class ProductImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val sourceUrl: String = "",
    val originalPath: String? = null,
    val editedPath: String? = null,
    val marketplacePath: String? = null,
    val thumbPath: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0,
    val mime: String = "",
    val dHash: Long = 0,
    val isSelected: Boolean = true,
    val hasWatermark: Boolean = false,
    /** PENDING, DOWNLOADED, FAILED, LOCAL */
    val downloadState: String = "PENDING",
    val error: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "product_variants",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")]
)
data class ProductVariantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val name: String,
    val pricePaisa: Long? = null,
    val sku: String = ""
)

@Entity(
    tableName = "price_history",
    foreignKeys = [
        ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SupplierEntity::class, parentColumns = ["id"], childColumns = ["supplierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("productId"), Index("supplierId"), Index("recordedAt")]
)
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val supplierId: Long? = null,
    val pricePaisa: Long,
    val note: String = "",
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cost_profiles", indices = [Index(value = ["name"], unique = true)])
data class CostProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val inboundShippingPaisa: Long = 0,
    val courierPaisa: Long = 0,
    val codFeeBp: Long = 0,
    val codFeeFixedPaisa: Long = 0,
    val packagingPaisa: Long = 0,
    val advertisingPaisa: Long = 0,
    val paymentFeeBp: Long = 0,
    val returnRateBp: Long = 0,
    val returnChargePaisa: Long = 0,
    val otherPaisa: Long = 0,
    /** INCLUDED_IN_PRICE or CUSTOMER_PAYS_SEPARATELY */
    val deliveryMode: String = "INCLUDED_IN_PRICE",
    val customerDeliveryChargePaisa: Long = 0,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "profit_calculations",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId"), Index("createdAt")]
)
data class ProfitCalculationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val supplierPricePaisa: Long,
    val inboundShippingPaisa: Long,
    val courierPaisa: Long,
    val codFeeBp: Long,
    val codFeeFixedPaisa: Long,
    val packagingPaisa: Long,
    val advertisingPaisa: Long,
    val paymentFeeBp: Long,
    val returnRateBp: Long,
    val returnChargePaisa: Long,
    val otherPaisa: Long,
    val sellingPricePaisa: Long,
    val discountPaisa: Long,
    val deliveryMode: String,
    val customerDeliveryChargePaisa: Long,
    val competitorPrices: String = "",
    val totalCostPaisa: Long,
    val netProfitPaisa: Long,
    val netMarginBp: Long?,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "listings",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("productId")]
)
data class ListingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val title: String,
    val shortDescription: String = "",
    val detailedDescription: String = "",
    val specs: String = "",
    val condition: String = "New",
    val category: String = "",
    val keywords: String = "",
    val askingPricePaisa: Long = 0,
    val deliveryInfo: String = "",
    val warrantyInfo: String = "",
    /** ENGLISH or ROMAN_URDU */
    val language: String = "ENGLISH",
    val publishedUrl: String = "",
    val publishedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "couriers", indices = [Index(value = ["name", "serviceName"], unique = true)])
data class CourierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val serviceName: String = "Standard",
    /** Account number / reference only. Passwords are never stored. */
    val accountReference: String = "",
    val deliveryPaisa: Long = 0,
    val codFeeBp: Long = 0,
    val codFeeFixedPaisa: Long = 0,
    val returnPaisa: Long = 0,
    /** e.g. https://example.com/track?cn={tracking} */
    val trackingUrlTemplate: String = "",
    val isActive: Boolean = true
)

@Entity(
    tableName = "orders",
    foreignKeys = [ForeignKey(entity = CourierEntity::class, parentColumns = ["id"], childColumns = ["courierId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index(value = ["orderCode"], unique = true), Index("courierId"), Index("status"), Index("orderDate")]
)
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderCode: String,
    val customerName: String,
    val customerPhone: String = "",
    val address: String = "",
    val city: String = "",
    val deliveryChargesPaisa: Long = 0,
    val discountPaisa: Long = 0,
    val codAmountPaisa: Long = 0,
    val courierId: Long? = null,
    val trackingNumber: String = "",
    val orderDate: Long = System.currentTimeMillis(),
    val status: String = "NEW_INQUIRY",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"], onDelete = ForeignKey.CASCADE),
        // Product deletion must not erase sales history: products with orders are archived, never deleted.
        ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["productId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("orderId"), Index("productId")]
)
data class OrderItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val productId: Long?,
    /** Snapshot so history stays readable even if product is edited */
    val productTitle: String,
    val variant: String = "",
    val quantity: Int = 1,
    val unitPricePaisa: Long,
    /** Estimated landed cost per unit at the time of the order */
    val unitCostPaisa: Long
)

@Entity(
    tableName = "order_status_log",
    foreignKeys = [ForeignKey(entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("orderId")]
)
data class OrderStatusLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val fromStatus: String,
    val toStatus: String,
    val note: String = "",
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "courier_shipments",
    foreignKeys = [
        ForeignKey(entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CourierEntity::class, parentColumns = ["id"], childColumns = ["courierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("orderId"), Index("courierId"), Index("shipmentNumber")]
)
data class CourierShipmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val courierId: Long?,
    val courierName: String,
    val shipmentNumber: String,
    /** BOOKED, IN_TRANSIT, DELIVERED, RETURNED, CANCELLED */
    val status: String = "BOOKED",
    val codAmountPaisa: Long = 0,
    val chargesPaisa: Long = 0,
    val bookedAt: Long = System.currentTimeMillis(),
    val deliveredAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cod_settlements",
    foreignKeys = [
        ForeignKey(entity = OrderEntity::class, parentColumns = ["id"], childColumns = ["orderId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CourierEntity::class, parentColumns = ["id"], childColumns = ["courierId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["orderId"], unique = true), Index("courierId"), Index("status"), Index("settlementDate")]
)
data class CODSettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val courierId: Long?,
    val courierName: String = "",
    val expectedCodPaisa: Long,
    val courierDeductionPaisa: Long = 0,
    val returnDeductionPaisa: Long = 0,
    val otherDeductionPaisa: Long = 0,
    val actualRemittedPaisa: Long? = null,
    val settlementDate: Long? = null,
    /** PENDING, SETTLED, DISPUTED */
    val status: String = "PENDING",
    val reference: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses", indices = [Index("date"), Index("category")])
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val amountPaisa: Long,
    val date: Long = System.currentTimeMillis(),
    val note: String = "",
    val productId: Long? = null
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(
    tableName = "trend_signals",
    foreignKeys = [ForeignKey(entity = ProductEntity::class, parentColumns = ["id"], childColumns = ["linkedProductId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("keyword"), Index("linkedProductId"), Index("lastSeenAt")]
)
data class TrendSignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val platform: String = "INSTAGRAM_AD",
    val advertisers: String = "",
    val adUrl: String = "",
    val sightings: Int = 1,
    val activeAdsCount: Int = 0,
    val daysRunning: Int = 0,
    val priceSeenPaisa: Long? = null,
    val notes: String = "",
    /** WATCHING, TESTING, SELLING, DROPPED */
    val status: String = "WATCHING",
    val linkedProductId: Long? = null,
    val firstSeenAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis()
)
