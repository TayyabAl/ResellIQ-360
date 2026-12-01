package com.saleone.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query(
        """SELECT p.id, p.sku, p.title, p.brand, p.images, p.myPrice, p.costBasis, p.status, p.listedAt, p.favorite, p.createdAt,
        (SELECT MIN(s.price) FROM sources s WHERE s.productId = p.id AND s.available = 1 AND s.price IS NOT NULL) AS bestCost,
        (SELECT COUNT(*) FROM sources s WHERE s.productId = p.id) AS sourceCount
        , p.bizCategory AS bizCategory
        FROM products p ORDER BY p.updatedAt DESC"""
    )
    fun observeRows(): Flow<List<ProductRow>>

    @Query("SELECT * FROM products WHERE id = :id")
    fun observe(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun get(id: Long): ProductEntity?

    @Query("SELECT * FROM products ORDER BY updatedAt DESC")
    suspend fun all(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<ProductEntity>

    @Query("SELECT * FROM products WHERE status = 'LISTED'")
    suspend fun listed(): List<ProductEntity>

    @Insert
    suspend fun insert(p: ProductEntity): Long

    @Update
    suspend fun update(p: ProductEntity)

    @Delete
    suspend fun delete(p: ProductEntity)

    @Query("SELECT COUNT(*) FROM products")
    fun countFlow(): Flow<Int>

    @Query("DELETE FROM products")
    suspend fun clear()
}

@Dao
interface SourceDao {
    @Query("SELECT * FROM sources WHERE productId = :productId ORDER BY CASE WHEN price IS NULL THEN 1 ELSE 0 END, price ASC")
    fun observeFor(productId: Long): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources WHERE productId = :productId")
    suspend fun forProduct(productId: Long): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE watch = 1 AND url != ''")
    suspend fun watched(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: Long): SourceEntity?

    @Query("SELECT * FROM sources")
    suspend fun all(): List<SourceEntity>

    @Insert
    suspend fun insert(s: SourceEntity): Long

    @Update
    suspend fun update(s: SourceEntity)

    @Delete
    suspend fun delete(s: SourceEntity)

    @Query("DELETE FROM sources")
    suspend fun clear()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM price_history WHERE productId = :productId ORDER BY at ASC")
    fun observeFor(productId: Long): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history")
    suspend fun all(): List<PriceHistoryEntity>

    @Insert
    suspend fun insert(h: PriceHistoryEntity): Long

    @Query("DELETE FROM price_history")
    suspend fun clear()
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM alerts ORDER BY at DESC LIMIT 300")
    fun observeAll(): Flow<List<AlertEntity>>

    @Query("SELECT COUNT(*) FROM alerts WHERE read = 0")
    fun unreadCount(): Flow<Int>

    @Query("SELECT * FROM alerts WHERE productId = :productId ORDER BY at DESC")
    fun observeFor(productId: Long): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts")
    suspend fun all(): List<AlertEntity>

    @Insert
    suspend fun insert(a: AlertEntity): Long

    @Query("UPDATE alerts SET read = 1")
    suspend fun markAllRead()

    @Query("UPDATE alerts SET read = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("DELETE FROM alerts")
    suspend fun clear()
}

@Dao
interface IdeaDao {
    @Query("SELECT * FROM ideas ORDER BY starred DESC, createdAt DESC")
    fun observeAll(): Flow<List<IdeaEntity>>

    @Query("SELECT * FROM ideas")
    suspend fun all(): List<IdeaEntity>

    @Insert
    suspend fun insert(i: IdeaEntity): Long

    @Update
    suspend fun update(i: IdeaEntity)

    @Delete
    suspend fun delete(i: IdeaEntity)

    @Query("DELETE FROM ideas")
    suspend fun clear()
}

@Dao
interface SiteDao {
    @Query("SELECT * FROM sites ORDER BY sort ASC, id ASC")
    fun observeAll(): Flow<List<SiteEntity>>

    @Query("SELECT * FROM sites ORDER BY sort ASC, id ASC")
    suspend fun all(): List<SiteEntity>

    @Query("SELECT * FROM sites WHERE id = :id")
    suspend fun get(id: Long): SiteEntity?

    @Query("SELECT COUNT(*) FROM sites")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(s: SiteEntity): Long

    @Delete
    suspend fun delete(s: SiteEntity)

    @Query("DELETE FROM sites")
    suspend fun clear()
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE productId = :productId ORDER BY createdAt DESC")
    fun observeFor(productId: Long): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE id = :id")
    suspend fun get(id: Long): OrderEntity?

    @Query("SELECT * FROM orders")
    suspend fun all(): List<OrderEntity>

    @Insert
    suspend fun insert(o: OrderEntity): Long

    @Update
    suspend fun update(o: OrderEntity)

    @Delete
    suspend fun delete(o: OrderEntity)

    @Query("DELETE FROM orders")
    suspend fun clear()
}

@Dao
interface LeadDao {
    @Query("SELECT * FROM leads ORDER BY CASE WHEN status IN ('ORDERED','LOST') THEN 1 ELSE 0 END, COALESCE(followUpAt, updatedAt) ASC")
    fun observeAll(): Flow<List<LeadEntity>>

    @Query("SELECT * FROM leads WHERE id = :id")
    suspend fun get(id: Long): LeadEntity?

    @Query("SELECT * FROM leads WHERE followUpAt IS NOT NULL AND followUpAt <= :now AND status IN ('NEW','TALKING','OFFER')")
    suspend fun dueFollowUps(now: Long): List<LeadEntity>

    @Insert
    suspend fun insert(l: LeadEntity): Long

    @Update
    suspend fun update(l: LeadEntity)

    @Delete
    suspend fun delete(l: LeadEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sort ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sort ASC, name ASC")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert
    suspend fun insert(c: CategoryEntity): Long

    @Update
    suspend fun update(c: CategoryEntity)

    @Delete
    suspend fun delete(c: CategoryEntity)

    @Query("DELETE FROM categories WHERE parentId = :parentId")
    suspend fun deleteChildren(parentId: Long)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insert(a: ActivityEntity): Long

    @Query("DELETE FROM activity WHERE at < :before")
    suspend fun prune(before: Long)
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN bizCategory TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN subcategory TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE products ADD COLUMN uuid TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE products SET uuid = lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-' || hex(randomblob(2)) || '-' || hex(randomblob(2)) || '-' || hex(randomblob(6))) WHERE uuid = ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `parentId` INTEGER, `keywords` TEXT NOT NULL, `sort` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `activity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `kind` TEXT NOT NULL, `message` TEXT NOT NULL, `productId` INTEGER)")
    }
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sites ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sites ADD COLUMN city TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sites ADD COLUMN category TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sites ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sites ADD COLUMN rating INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `leads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`phone` TEXT NOT NULL, `productId` INTEGER, `productTitle` TEXT NOT NULL, `channel` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, `offer` INTEGER, `followUpAt` INTEGER, `notes` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
    }
}

@Database(
    entities = [
        ProductEntity::class, SourceEntity::class, PriceHistoryEntity::class, AlertEntity::class,
        IdeaEntity::class, SiteEntity::class, OrderEntity::class, LeadEntity::class,
        CategoryEntity::class, ActivityEntity::class,
        IntelItem::class, IntelPrice::class, IntelEvent::class, AdEntity::class, PosterRecord::class
    ],
    version = 4,
    exportSchema = true
)
abstract class SaleDb : RoomDatabase() {
    abstract fun products(): ProductDao
    abstract fun sources(): SourceDao
    abstract fun history(): HistoryDao
    abstract fun alerts(): AlertDao
    abstract fun ideas(): IdeaDao
    abstract fun sites(): SiteDao
    abstract fun orders(): OrderDao
    abstract fun leads(): LeadDao
    abstract fun categories(): CategoryDao
    abstract fun activity(): ActivityDao
    abstract fun intel(): IntelDao
    abstract fun ads(): AdDao
    abstract fun posters(): PosterDao

    companion object {
        fun build(context: Context): SaleDb =
            Room.databaseBuilder(context.applicationContext, SaleDb::class.java, "saleone.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
