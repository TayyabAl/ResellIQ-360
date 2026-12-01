package com.saleone.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** What a website is to the business. Competitor / both are catalogue-synced by Competitor Intel. */
object SiteRole {
    const val SUPPLIER = "SUPPLIER"
    const val COMPETITOR = "COMPETITOR"
    const val BOTH = "BOTH"
    val all = listOf(SUPPLIER, COMPETITOR, BOTH)
    fun tracked(r: String) = r == COMPETITOR || r == BOTH
    fun label(r: String) = when (r) { SUPPLIER -> "Supplier"; COMPETITOR -> "Competitor"; else -> "Supplier + Competitor" }
}

/** One product from a tracked store's public catalogue. Money in paisa. */
@Entity(tableName = "intel_items", indices = [Index(value = ["siteId", "extKey"], unique = true), Index("modelKey"), Index("productId")])
data class IntelItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val siteId: Long,
    val extKey: String,
    val title: String,
    val brand: String,
    val category: String,
    val url: String,
    val imageUrl: String,
    val sku: String,
    val modelKey: String,
    val price: Long?,
    val oldPrice: Long?,
    val prevPrice: Long?,
    val available: Boolean,
    val firstSeen: Long,
    val lastSeen: Long,
    val lastChangedAt: Long?,
    val watch: Boolean,
    /** My product this competitor item is linked to (for price suggestions). */
    val productId: Long?,
    val removed: Boolean
) {
    val discountPct: Int get() = if (price == null || oldPrice == null || oldPrice <= price) 0 else ((oldPrice - price) * 100 / oldPrice).toInt()
}

@Entity(tableName = "intel_prices", indices = [Index("itemId")])
data class IntelPrice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val at: Long,
    val price: Long
)

object IntelKind {
    const val NEW = "NEW"
    const val PRICE_DOWN = "PRICE_DOWN"
    const val PRICE_UP = "PRICE_UP"
    const val SALE = "SALE"
    const val OUT = "OUT"
    const val BACK = "BACK"
    const val REMOVED = "REMOVED"
    fun label(k: String) = when (k) {
        NEW -> "New product"; PRICE_DOWN -> "Price down"; PRICE_UP -> "Price up"; SALE -> "Sale started"
        OUT -> "Out of stock"; BACK -> "Back in stock"; REMOVED -> "Removed from website"; else -> k
    }
    fun labelUr(k: String) = when (k) {
        NEW -> "Naya product"; PRICE_DOWN -> "Price kam"; PRICE_UP -> "Price zyada"; SALE -> "Sale shuru"
        OUT -> "Stock khatam"; BACK -> "Stock wapas"; REMOVED -> "Website se hata"; else -> k
    }
}

/** Change radar entry. */
@Entity(tableName = "intel_events", indices = [Index("at")])
data class IntelEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val siteId: Long,
    val itemId: Long,
    val kind: String,
    val title: String,
    val oldValue: Long?,
    val newValue: Long?,
    val read: Boolean
)

/** An ad saved from the Meta Ad Library page the user was viewing. */
@Entity(tableName = "ads", indices = [Index(value = ["libraryId"], unique = true)])
data class AdEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val libraryId: String,
    val query: String,
    val page: String,
    val text: String,
    val imageUrl: String,
    val started: String,
    val startedAt: Long?,
    val capturedAt: Long,
    val modelKey: String,
    val matchedItemId: Long?,
    val starred: Boolean
) {
    val daysRunning: Int get() = startedAt?.let { ((System.currentTimeMillis() - it) / 86_400_000L).toInt().coerceAtLeast(0) } ?: 0
}

/** A poster made in Poster Studio, so it can be re-made when the price changes. */
@Entity(tableName = "posters", indices = [Index("productId")])
data class PosterRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val template: String,
    val size: String,
    /** "kind|c1|c2|pattern" */
    val bg: String,
    val file: String,
    val price: Long?,
    val createdAt: Long,
    val stale: Boolean
)

data class SiteCount(val siteId: Long, val n: Int)

@Dao
interface IntelDao {
    @Query("SELECT * FROM intel_items WHERE siteId = :siteId")
    suspend fun forSite(siteId: Long): List<IntelItem>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<IntelItem>): List<Long>

    @Update
    suspend fun updateAll(items: List<IntelItem>)

    @Query("SELECT * FROM intel_items WHERE id = :id")
    suspend fun get(id: Long): IntelItem?

    @Query("SELECT * FROM intel_items WHERE id = :id")
    fun observe(id: Long): Flow<IntelItem?>

    @Query("SELECT * FROM intel_items WHERE removed = 0")
    suspend fun allActive(): List<IntelItem>

    @Query("SELECT * FROM intel_items WHERE removed = 0 AND (title LIKE :q OR modelKey LIKE :q OR sku LIKE :q OR brand LIKE :q) ORDER BY CASE WHEN price IS NULL THEN 1 ELSE 0 END, price LIMIT 300")
    suspend fun search(q: String): List<IntelItem>

    @Query("SELECT * FROM intel_items WHERE watch = 1 ORDER BY lastChangedAt DESC")
    fun observeWatch(): Flow<List<IntelItem>>

    @Query("SELECT siteId, COUNT(*) AS n FROM intel_items WHERE removed = 0 GROUP BY siteId")
    fun observeCounts(): Flow<List<SiteCount>>

    @Query("UPDATE intel_items SET watch = :watch WHERE id = :id")
    suspend fun setWatch(id: Long, watch: Boolean)

    @Query("UPDATE intel_items SET productId = :productId WHERE id = :id")
    suspend fun link(id: Long, productId: Long?)

    @Query("SELECT * FROM intel_items WHERE productId = :productId")
    fun observeLinked(productId: Long): Flow<List<IntelItem>>

    @Query("DELETE FROM intel_items WHERE siteId = :siteId")
    suspend fun deleteSite(siteId: Long)

    @Insert
    suspend fun insertPrices(list: List<IntelPrice>)

    @Query("SELECT * FROM intel_prices WHERE itemId IN (:ids) ORDER BY at")
    suspend fun pricesFor(ids: List<Long>): List<IntelPrice>

    @Insert
    suspend fun insertEvents(list: List<IntelEvent>)

    @Query("SELECT * FROM intel_events ORDER BY at DESC LIMIT :limit")
    fun observeEvents(limit: Int): Flow<List<IntelEvent>>

    @Query("SELECT COUNT(*) FROM intel_events WHERE read = 0")
    fun unreadEvents(): Flow<Int>

    @Query("UPDATE intel_events SET read = 1")
    suspend fun markEventsRead()

    @Query("DELETE FROM intel_events WHERE at < :before")
    suspend fun pruneEvents(before: Long)
}

@Dao
interface AdDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(a: AdEntity): Long

    @Update
    suspend fun update(a: AdEntity)

    @androidx.room.Delete
    suspend fun delete(a: AdEntity)

    @Query("SELECT * FROM ads ORDER BY capturedAt DESC")
    fun observeAll(): Flow<List<AdEntity>>

    @Query("SELECT * FROM ads")
    suspend fun all(): List<AdEntity>
}

@Dao
interface PosterDao {
    @Insert
    suspend fun insert(p: PosterRecord): Long

    @Update
    suspend fun update(p: PosterRecord)

    @androidx.room.Delete
    suspend fun delete(p: PosterRecord)

    @Query("SELECT * FROM posters ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PosterRecord>>

    @Query("UPDATE posters SET stale = 1 WHERE productId = :productId AND (price IS NULL OR price != :price)")
    suspend fun markStale(productId: Long, price: Long): Int

    @Query("SELECT COUNT(*) FROM posters WHERE stale = 1")
    fun staleCount(): Flow<Int>
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sites ADD COLUMN role TEXT NOT NULL DEFAULT 'SUPPLIER'")
        db.execSQL("UPDATE sites SET role = 'BOTH' WHERE lower(name) LIKE '%japan%' OR lower(name) LIKE '%bismillah%' OR lower(name) LIKE '%umar%'")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `intel_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `siteId` INTEGER NOT NULL, `extKey` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `brand` TEXT NOT NULL, `category` TEXT NOT NULL, `url` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `sku` TEXT NOT NULL, " +
                "`modelKey` TEXT NOT NULL, `price` INTEGER, `oldPrice` INTEGER, `prevPrice` INTEGER, `available` INTEGER NOT NULL, `firstSeen` INTEGER NOT NULL, " +
                "`lastSeen` INTEGER NOT NULL, `lastChangedAt` INTEGER, `watch` INTEGER NOT NULL, `productId` INTEGER, `removed` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_intel_items_siteId_extKey` ON `intel_items` (`siteId`, `extKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_intel_items_modelKey` ON `intel_items` (`modelKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_intel_items_productId` ON `intel_items` (`productId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `intel_prices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` INTEGER NOT NULL, `at` INTEGER NOT NULL, `price` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_intel_prices_itemId` ON `intel_prices` (`itemId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `intel_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `siteId` INTEGER NOT NULL, " +
                "`itemId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `oldValue` INTEGER, `newValue` INTEGER, `read` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_intel_events_at` ON `intel_events` (`at`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `libraryId` TEXT NOT NULL, `query` TEXT NOT NULL, `page` TEXT NOT NULL, " +
                "`text` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `started` TEXT NOT NULL, `startedAt` INTEGER, `capturedAt` INTEGER NOT NULL, `modelKey` TEXT NOT NULL, " +
                "`matchedItemId` INTEGER, `starred` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ads_libraryId` ON `ads` (`libraryId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `posters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `template` TEXT NOT NULL, " +
                "`size` TEXT NOT NULL, `bg` TEXT NOT NULL, `file` TEXT NOT NULL, `price` INTEGER, `createdAt` INTEGER NOT NULL, `stale` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_posters_productId` ON `posters` (`productId`)")
    }
}
