package com.reselliq360.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.reselliq360.data.entities.*
import kotlinx.coroutines.flow.Flow

data class ProductRow(
    val id: Long,
    val code: String,
    val title: String,
    val brandName: String?,
    val supplierPricePaisa: Long,
    val status: String,
    val thumbPath: String?,
    val createdAt: Long
)

data class BrandStats(
    val id: Long,
    val name: String,
    val description: String,
    val productCount: Int,
    val avgSupplierPaisa: Long?
)

data class OrderRow(
    val id: Long,
    val orderCode: String,
    val customerName: String,
    val customerPhone: String,
    val city: String,
    val status: String,
    val orderDate: Long,
    val codAmountPaisa: Long,
    val courierName: String?,
    val trackingNumber: String
)

data class SettlementRow(
    val id: Long,
    val orderId: Long,
    val orderCode: String,
    val customerName: String,
    val orderStatus: String,
    val courierId: Long?,
    val courierName: String,
    val expectedCodPaisa: Long,
    val courierDeductionPaisa: Long,
    val returnDeductionPaisa: Long,
    val otherDeductionPaisa: Long,
    val actualRemittedPaisa: Long?,
    val settlementDate: Long?,
    val status: String,
    val reference: String,
    val notes: String,
    val createdAt: Long
)

data class ImageUsage(val productId: Long, val brandName: String?, val count: Int, val bytes: Long)

@Dao
interface BrandDao {
    @Query("SELECT * FROM brands ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<BrandEntity>>

    @Query("SELECT * FROM brands ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<BrandEntity>

    @Query("SELECT * FROM brands WHERE id = :id")
    suspend fun get(id: Long): BrandEntity?

    @Query("SELECT * FROM brands WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): BrandEntity?

    @Query("""SELECT b.id, b.name, b.description, COUNT(p.id) AS productCount, AVG(p.supplierPricePaisa) AS avgSupplierPaisa
              FROM brands b LEFT JOIN products p ON p.brandId = b.id
              GROUP BY b.id ORDER BY productCount DESC, b.name COLLATE NOCASE""")
    fun observeStats(): Flow<List<BrandStats>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(b: BrandEntity): Long

    @Update suspend fun update(b: BrandEntity)
    @Delete suspend fun delete(b: BrandEntity)

    @Query("SELECT COUNT(*) FROM products WHERE brandId = :brandId")
    suspend fun productCount(brandId: Long): Int
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id")
    suspend fun get(id: Long): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): SupplierEntity?

    @Insert suspend fun insert(s: SupplierEntity): Long
    @Update suspend fun update(s: SupplierEntity)
    @Delete suspend fun delete(s: SupplierEntity)

    @Query("SELECT COUNT(*) FROM products WHERE supplierId = :id")
    suspend fun productCount(id: Long): Int
}

@Dao
interface ProductDao {
    @Query("""SELECT p.id, p.code, p.title, b.name AS brandName, p.supplierPricePaisa, p.status,
              (SELECT i.thumbPath FROM product_images i WHERE i.productId = p.id AND i.thumbPath IS NOT NULL ORDER BY i.sortOrder LIMIT 1) AS thumbPath,
              p.createdAt
              FROM products p LEFT JOIN brands b ON b.id = p.brandId
              WHERE (:query = '' OR p.title LIKE '%' || :query || '%' OR p.code LIKE '%' || :query || '%' OR p.model LIKE '%' || :query || '%' OR b.name LIKE '%' || :query || '%')
                AND (:brandId = 0 OR p.brandId = :brandId)
                AND (:status = '' OR p.status = :status)
              ORDER BY p.createdAt DESC LIMIT :limit""")
    fun observeRows(query: String, brandId: Long, status: String, limit: Int): Flow<List<ProductRow>>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun get(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE id = :id")
    fun observe(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE status = 'ACTIVE' ORDER BY title COLLATE NOCASE")
    fun observeActive(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY title COLLATE NOCASE")
    suspend fun all(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE normalizedUrl = :norm AND normalizedUrl != '' LIMIT 1")
    suspend fun findByNormalizedUrl(norm: String): ProductEntity?

    @Query("SELECT * FROM products WHERE brandId = :brandId AND model = :model AND model != '' LIMIT 1")
    suspend fun findByBrandModel(brandId: Long, model: String): ProductEntity?

    @Query("SELECT * FROM products WHERE brandId IS :brandId ORDER BY createdAt DESC LIMIT 300")
    suspend fun byBrand(brandId: Long?): List<ProductEntity>

    @Query("SELECT code FROM products WHERE code LIKE 'RSQ-' || :year || '-%' ORDER BY code DESC LIMIT 1")
    suspend fun lastCodeForYear(year: Int): String?

    @Query("SELECT COUNT(*) FROM products") fun observeCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM products WHERE status = 'ACTIVE'") fun observeActiveCount(): Flow<Int>

    @Insert suspend fun insert(p: ProductEntity): Long
    @Update suspend fun update(p: ProductEntity)
    @Delete suspend fun delete(p: ProductEntity)

    @Query("SELECT COUNT(*) FROM order_items WHERE productId = :productId")
    suspend fun orderItemCount(productId: Long): Int

    // Variants
    @Query("SELECT * FROM product_variants WHERE productId = :productId ORDER BY id")
    fun observeVariants(productId: Long): Flow<List<ProductVariantEntity>>
    @Query("SELECT * FROM product_variants WHERE productId = :productId ORDER BY id")
    suspend fun variants(productId: Long): List<ProductVariantEntity>
    @Insert suspend fun insertVariants(v: List<ProductVariantEntity>)
    @Insert suspend fun insertVariant(v: ProductVariantEntity): Long
    @Delete suspend fun deleteVariant(v: ProductVariantEntity)

    // Sources (price intelligence)
    @Query("SELECT * FROM product_sources WHERE productId = :productId ORDER BY (pricePaisa + deliveryPaisa)")
    fun observeSources(productId: Long): Flow<List<ProductSourceEntity>>
    @Query("SELECT * FROM product_sources")
    suspend fun allSources(): List<ProductSourceEntity>
    @Insert suspend fun insertSource(s: ProductSourceEntity): Long
    @Update suspend fun updateSource(s: ProductSourceEntity)
    @Delete suspend fun deleteSource(s: ProductSourceEntity)

    // Price history
    @Query("SELECT * FROM price_history WHERE productId = :productId ORDER BY recordedAt DESC LIMIT 50")
    fun observePriceHistory(productId: Long): Flow<List<PriceHistoryEntity>>
    @Insert suspend fun insertPriceHistory(p: PriceHistoryEntity): Long
}

@Dao
interface ImageDao {
    @Query("SELECT * FROM product_images WHERE productId = :productId ORDER BY sortOrder, id")
    fun observeForProduct(productId: Long): Flow<List<ProductImageEntity>>

    @Query("SELECT * FROM product_images WHERE productId = :productId ORDER BY sortOrder, id")
    suspend fun forProduct(productId: Long): List<ProductImageEntity>

    @Query("SELECT * FROM product_images WHERE id = :id")
    suspend fun get(id: Long): ProductImageEntity?

    @Query("SELECT * FROM product_images WHERE downloadState IN ('PENDING','FAILED') AND isSelected = 1 AND sourceUrl != '' LIMIT 50")
    suspend fun pendingDownloads(): List<ProductImageEntity>

    @Query("SELECT * FROM product_images")
    suspend fun all(): List<ProductImageEntity>

    @Query("SELECT COUNT(*) FROM product_images WHERE productId = :productId AND sourceUrl = :url")
    suspend fun countByUrl(productId: Long, url: String): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM product_images WHERE productId = :productId")
    suspend fun maxSort(productId: Long): Int

    @Insert suspend fun insert(i: ProductImageEntity): Long
    @Insert suspend fun insertAll(i: List<ProductImageEntity>)
    @Update suspend fun update(i: ProductImageEntity)
    @Delete suspend fun delete(i: ProductImageEntity)
}

@Dao
interface PricingDao {
    @Query("SELECT * FROM cost_profiles ORDER BY isDefault DESC, name COLLATE NOCASE")
    fun observeProfiles(): Flow<List<CostProfileEntity>>
    @Query("SELECT * FROM cost_profiles ORDER BY isDefault DESC, name COLLATE NOCASE")
    suspend fun profiles(): List<CostProfileEntity>
    @Upsert suspend fun upsertProfile(p: CostProfileEntity): Long
    @Delete suspend fun deleteProfile(p: CostProfileEntity)
    @Query("UPDATE cost_profiles SET isDefault = 0") suspend fun clearDefault()

    @Insert suspend fun insertCalc(c: ProfitCalculationEntity): Long
    @Query("SELECT * FROM profit_calculations WHERE productId = :productId ORDER BY createdAt DESC LIMIT 1")
    suspend fun latestCalc(productId: Long): ProfitCalculationEntity?
    @Query("SELECT * FROM profit_calculations WHERE productId = :productId ORDER BY createdAt DESC LIMIT 20")
    fun observeCalcs(productId: Long): Flow<List<ProfitCalculationEntity>>
    @Query("""SELECT * FROM profit_calculations pc WHERE pc.id IN (SELECT MAX(id) FROM profit_calculations GROUP BY productId)""")
    fun observeLatestCalcs(): Flow<List<ProfitCalculationEntity>>
}

@Dao
interface ListingDao {
    @Query("SELECT * FROM listings ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ListingEntity>>
    @Query("SELECT * FROM listings WHERE productId = :productId ORDER BY updatedAt DESC")
    fun observeForProduct(productId: Long): Flow<List<ListingEntity>>
    @Query("SELECT * FROM listings WHERE id = :id") suspend fun get(id: Long): ListingEntity?
    @Query("SELECT * FROM listings WHERE productId = :productId ORDER BY updatedAt DESC") suspend fun forProduct(productId: Long): List<ListingEntity>
    @Query("SELECT COUNT(*) FROM listings") fun observeCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM listings WHERE publishedUrl != ''") fun observePublishedCount(): Flow<Int>
    @Upsert suspend fun upsert(l: ListingEntity): Long
    @Delete suspend fun delete(l: ListingEntity)
}

@Dao
interface OrderDao {
    @Query("""SELECT o.id, o.orderCode, o.customerName, o.customerPhone, o.city, o.status, o.orderDate, o.codAmountPaisa,
              c.name AS courierName, o.trackingNumber
              FROM orders o LEFT JOIN couriers c ON c.id = o.courierId
              WHERE (:query = '' OR o.customerName LIKE '%' || :query || '%' OR o.orderCode LIKE '%' || :query || '%'
                     OR o.customerPhone LIKE '%' || :query || '%' OR o.trackingNumber LIKE '%' || :query || '%')
                AND (:status = '' OR o.status = :status)
              ORDER BY o.orderDate DESC, o.id DESC LIMIT :limit""")
    fun observeRows(query: String, status: String, limit: Int): Flow<List<OrderRow>>

    @Query("SELECT * FROM orders WHERE id = :id") suspend fun get(id: Long): OrderEntity?
    @Query("SELECT * FROM orders WHERE id = :id") fun observe(id: Long): Flow<OrderEntity?>
    @Query("SELECT * FROM orders WHERE orderDate BETWEEN :from AND :to")
    suspend fun inRange(from: Long, to: Long): List<OrderEntity>
    @Query("SELECT * FROM orders") suspend fun all(): List<OrderEntity>
    @Query("SELECT * FROM orders") fun observeAllOrders(): Flow<List<OrderEntity>>
    @Query("SELECT COUNT(*) FROM orders WHERE orderCode LIKE :prefix || '%'") suspend fun countWithPrefix(prefix: String): Int

    @Insert suspend fun insert(o: OrderEntity): Long
    @Update suspend fun update(o: OrderEntity)
    @Delete suspend fun delete(o: OrderEntity)

    @Query("SELECT * FROM order_items WHERE orderId = :orderId ORDER BY id") suspend fun items(orderId: Long): List<OrderItemEntity>
    @Query("SELECT * FROM order_items WHERE orderId = :orderId ORDER BY id") fun observeItems(orderId: Long): Flow<List<OrderItemEntity>>
    @Query("SELECT * FROM order_items WHERE orderId IN (:orderIds)") suspend fun itemsFor(orderIds: List<Long>): List<OrderItemEntity>
    @Query("SELECT * FROM order_items") fun observeAllItems(): Flow<List<OrderItemEntity>>
    @Insert suspend fun insertItems(items: List<OrderItemEntity>)
    @Query("DELETE FROM order_items WHERE orderId = :orderId") suspend fun deleteItems(orderId: Long)

    @Insert suspend fun insertLog(l: OrderStatusLogEntity): Long
    @Query("SELECT * FROM order_status_log WHERE orderId = :orderId ORDER BY changedAt DESC")
    fun observeLog(orderId: Long): Flow<List<OrderStatusLogEntity>>

    @Query("SELECT * FROM orders ORDER BY orderDate DESC LIMIT 5") fun observeRecent(): Flow<List<OrderEntity>>
}

@Dao
interface CourierDao {
    @Query("SELECT * FROM couriers ORDER BY isActive DESC, name COLLATE NOCASE") fun observeAll(): Flow<List<CourierEntity>>
    @Query("SELECT * FROM couriers ORDER BY name COLLATE NOCASE") suspend fun all(): List<CourierEntity>
    @Query("SELECT * FROM couriers WHERE id = :id") suspend fun get(id: Long): CourierEntity?
    @Insert suspend fun insert(c: CourierEntity): Long
    @Update suspend fun update(c: CourierEntity)
    @Delete suspend fun delete(c: CourierEntity)

    @Query("SELECT * FROM courier_shipments ORDER BY bookedAt DESC LIMIT :limit") fun observeShipments(limit: Int): Flow<List<CourierShipmentEntity>>
    @Query("SELECT * FROM courier_shipments WHERE orderId = :orderId ORDER BY bookedAt DESC") fun observeShipmentsForOrder(orderId: Long): Flow<List<CourierShipmentEntity>>
    @Query("SELECT * FROM courier_shipments WHERE orderId = :orderId ORDER BY bookedAt DESC LIMIT 1") suspend fun latestShipment(orderId: Long): CourierShipmentEntity?
    @Insert suspend fun insertShipment(s: CourierShipmentEntity): Long
    @Update suspend fun updateShipment(s: CourierShipmentEntity)
}

@Dao
interface CodDao {
    @Query("""SELECT s.id, s.orderId, o.orderCode, o.customerName, o.status AS orderStatus, s.courierId, s.courierName,
              s.expectedCodPaisa, s.courierDeductionPaisa, s.returnDeductionPaisa, s.otherDeductionPaisa,
              s.actualRemittedPaisa, s.settlementDate, s.status, s.reference, s.notes, s.createdAt
              FROM cod_settlements s JOIN orders o ON o.id = s.orderId
              WHERE (:status = '' OR s.status = :status) AND (:courierId = 0 OR s.courierId = :courierId)
                AND (s.createdAt BETWEEN :from AND :to)
                AND (:query = '' OR o.orderCode LIKE '%' || :query || '%' OR o.customerName LIKE '%' || :query || '%')
              ORDER BY s.createdAt DESC""")
    fun observeRows(status: String, courierId: Long, from: Long, to: Long, query: String): Flow<List<SettlementRow>>

    @Query("SELECT * FROM cod_settlements WHERE orderId = :orderId LIMIT 1") suspend fun forOrder(orderId: Long): CODSettlementEntity?
    @Query("SELECT * FROM cod_settlements WHERE id = :id") suspend fun get(id: Long): CODSettlementEntity?
    @Query("SELECT * FROM cod_settlements") suspend fun all(): List<CODSettlementEntity>
    @Query("SELECT * FROM cod_settlements") fun observeAll(): Flow<List<CODSettlementEntity>>
    @Insert suspend fun insert(s: CODSettlementEntity): Long
    @Update suspend fun update(s: CODSettlementEntity)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY date DESC LIMIT 200") fun observeAll(): Flow<List<ExpenseEntity>>
    @Query("SELECT * FROM expenses") fun observeEvery(): Flow<List<ExpenseEntity>>
    @Query("SELECT COALESCE(SUM(amountPaisa),0) FROM expenses WHERE date BETWEEN :from AND :to") suspend fun total(from: Long, to: Long): Long
    @Insert suspend fun insert(e: ExpenseEntity): Long
    @Delete suspend fun delete(e: ExpenseEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT value FROM app_settings WHERE `key` = :key") suspend fun get(key: String): String?
    @Query("SELECT value FROM app_settings WHERE `key` = :key") fun observe(key: String): Flow<String?>
    @Upsert suspend fun put(s: AppSettingsEntity)
}

@Dao
interface TrendDao {
    @Query("SELECT * FROM trend_signals ORDER BY lastSeenAt DESC") fun observeAll(): Flow<List<TrendSignalEntity>>
    @Query("SELECT * FROM trend_signals WHERE id = :id") suspend fun get(id: Long): TrendSignalEntity?
    @Query("SELECT * FROM trend_signals WHERE keyword = :keyword COLLATE NOCASE LIMIT 1") suspend fun findByKeyword(keyword: String): TrendSignalEntity?
    @Insert suspend fun insert(t: TrendSignalEntity): Long
    @Update suspend fun update(t: TrendSignalEntity)
    @Delete suspend fun delete(t: TrendSignalEntity)
}
