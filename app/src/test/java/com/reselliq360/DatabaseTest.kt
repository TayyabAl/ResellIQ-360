package com.reselliq360

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.core.storage.ImageKind
import com.reselliq360.core.storage.ImageStorage
import com.reselliq360.data.entities.CourierEntity
import com.reselliq360.data.repositories.*
import com.reselliq360.domain.calculators.OrderStatus
import com.reselliq360.domain.calculators.SettlementStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DatabaseTest {
    private lateinit var ctx: Context
    private lateinit var db: AppDatabase
    private lateinit var storage: ImageStorage
    private lateinit var products: ProductRepository
    private lateinit var orders: OrderRepository

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        storage = ImageStorage(ctx)
        products = ProductRepository(db, storage) { }
        orders = OrderRepository(db)
    }

    @After fun tearDown() { db.close() }

    private fun draft(title: String = "Wireless Earbuds", url: String = "https://shop.pk/products/buds?utm_source=fb") =
        ProductDraft(title = title, brand = "Audionic", model = "AB-1", supplierPrice = "2,800", originalUrl = url, supplierName = "shop.pk",
            variants = "Black | 2800\nWhite", imageUrls = listOf("https://shop.pk/a.jpg", "https://shop.pk/b.jpg"), selectedImageUrls = setOf("https://shop.pk/a.jpg"))

    @Test fun productCrudAndCodes() = runBlocking {
        val id = products.create(draft())
        val p = products.get(id)!!
        assertEquals("RSQ-" + com.reselliq360.core.common.Dates.year(System.currentTimeMillis()) + "-000001", p.code)
        assertEquals(280000L, p.supplierPricePaisa)
        assertEquals("Audionic", products.brandName(p.brandId))
        assertEquals(2, db.productDao().variants(id).size)
        assertEquals(1, db.imageDao().forProduct(id).size)        // only selected image queued
        val id2 = products.create(draft(title = "Other product", url = "https://shop.pk/x"))
        assertTrue(products.get(id2)!!.code.endsWith("000002"))

        products.update(products.toDraft(id)!!.copy(title = "Earbuds Pro", supplierPrice = "2900"))
        assertEquals("Earbuds Pro", products.get(id)!!.title)
        assertEquals(290000L, products.get(id)!!.supplierPricePaisa)
    }

    @Test fun duplicateDetection() = runBlocking {
        products.create(draft())
        assertNotNull(products.findDuplicate(draft(title = "Something else", url = "https://www.shop.pk/products/buds/")))
        assertNotNull(products.findDuplicate(draft(url = "https://other.pk/z").copy(model = "AB-1")))
        assertNull(products.findDuplicate(ProductDraft(title = "Totally different item", brand = "Anker", originalUrl = "https://x.pk/1")))
    }

    @Test fun orderLifecycleCreatesSettlementAndProtectsHistory() = runBlocking {
        val pid = products.create(draft())
        val courierId = db.courierDao().insert(CourierEntity(name = "TCS", deliveryPaisa = 25000, codFeeBp = 400, returnPaisa = 20000))
        val oid = orders.save(OrderDraft(customerName = "Ali", customerPhone = "03001234567", courierId = courierId, trackingNumber = "CN1",
            items = listOf(OrderItemDraft(pid, "Buds", "", 1, 450000, 300000)))).getOrThrow()
        assertEquals(450000L, db.orderDao().get(oid)!!.codAmountPaisa)

        assertTrue(orders.changeStatus(oid, OrderStatus.DELIVERED).isFailure)   // invalid jump
        orders.changeStatus(oid, OrderStatus.CONFIRMED).getOrThrow()
        orders.changeStatus(oid, OrderStatus.DISPATCHED).getOrThrow()
        assertNotNull(db.courierDao().latestShipment(oid))
        orders.changeStatus(oid, OrderStatus.DELIVERED).getOrThrow()

        val s = db.codDao().forOrder(oid)!!
        assertEquals(SettlementStatus.PENDING.name, s.status)
        assertEquals(450000L, s.expectedCodPaisa)
        assertEquals(25000L + 18000L, s.courierDeductionPaisa)

        val r = CodRepository(db).record(s.id, s.courierDeductionPaisa, 0, 0, 405000, null, "CPR-1", "", false).getOrThrow()
        assertEquals(SettlementStatus.SETTLED, r.status)
        assertEquals(-2000L, r.actualDifferencePaisa)

        // financial history protection
        assertTrue(orders.delete(oid).isFailure)
        assertTrue(products.deleteOrArchive(pid, deleteFiles = false) is ProductRepository.DeleteResult.Archived)
        assertEquals("ARCHIVED", products.get(pid)!!.status)

        val report = ReportsRepository(db).build(ReportsRepository.Range(0, Long.MAX_VALUE))
        assertEquals(405000L - 300000L, report.realizedProfitPaisa)
    }

    @Test fun brandDeleteIsSafe() = runBlocking {
        products.create(draft())
        val brand = db.brandDao().findByName("Audionic")!!
        assertTrue(products.deleteBrand(brand).isFailure)
        val other = products.addBrand("Empty Brand", "").getOrThrow()
        assertTrue(products.deleteBrand(db.brandDao().get(other)!!).isSuccess)
    }

    @Test fun imageFoldersAreBrandWise() {
        val f = storage.newFile("Samsung Electronics", ImageKind.ORIGINAL, "RSQ-2026-000001")
        assertTrue(f.path.replace(File.separatorChar, '/').contains("ResellIQ360/Products/Samsung_Electronics/Original/RSQ-2026-000001_1.jpg"))
        f.writeText("x")
        val f2 = storage.newFile("Samsung Electronics", ImageKind.ORIGINAL, "RSQ-2026-000001")
        assertTrue(f2.name.endsWith("_2.jpg"))
        val moved = storage.relocate(listOf(f.absolutePath), "Samsung")
        assertTrue(moved[f.absolutePath]!!.replace(File.separatorChar, '/').contains("/Products/Samsung/Original/"))
        File(moved[f.absolutePath]!!).delete()
    }

    @Test fun csvExportFromDatabase() = runBlocking {
        val pid = products.create(draft())
        orders.save(OrderDraft(orderCode = "ORD-1", customerName = "Sara, Khan", items = listOf(OrderItemDraft(pid, "Buds", "", 2, 100000, 60000)))).getOrThrow()
        val csv = ReportsRepository(db).csvOrders(ReportsRepository.Range(0, Long.MAX_VALUE))
        val lines = csv.trim().split("\r\n")
        assertEquals(2, lines.size)
        assertTrue(lines[1].startsWith("ORD-1,"))
        assertTrue(lines[1].contains("2000"))
    }

    @Test fun fileDatabaseReopensWithMigrationsList() {
        val name = "migration-test.db"
        ctx.deleteDatabase(name)
        val first = AppDatabase.build(ctx, name)
        runBlocking { first.brandDao().insert(com.reselliq360.data.entities.BrandEntity(name = "Keep")) }
        first.close()
        val reopened = AppDatabase.build(ctx, name)
        assertNotNull(runBlocking { reopened.brandDao().findByName("Keep") })
        assertEquals(AppDatabase.VERSION, reopened.openHelper.readableDatabase.version)
        reopened.close()
        ctx.deleteDatabase(name)
    }
}
