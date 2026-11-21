package com.reselliq360.data

import com.reselliq360.core.common.Money
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.data.entities.CourierEntity
import com.reselliq360.data.entities.SupplierEntity
import com.reselliq360.data.repositories.OrderDraft
import com.reselliq360.data.repositories.OrderItemDraft
import com.reselliq360.data.repositories.OrderRepository
import com.reselliq360.data.repositories.ProductDraft
import com.reselliq360.data.repositories.ProductRepository
import com.reselliq360.domain.calculators.OrderStatus

/**
 * Optional, clearly-labelled demo records for testing the workflow. Only inserted when the user taps
 * "Load sample data" in Settings, and every record is tagged [SAMPLE] / SAMPLE- so it can be removed.
 * Prices are illustrative, not market data.
 */
class SampleData(private val db: AppDatabase, private val products: ProductRepository, private val orders: OrderRepository) {

    suspend fun load(): Int {
        var n = 0
        val supplierId = db.supplierDao().insert(SupplierEntity(name = "[SAMPLE] Demo Wholesaler", location = "Lahore", paymentTerms = "Advance", notes = "Sample record"))
        val courierId = db.courierDao().insert(CourierEntity(name = "[SAMPLE] Demo Courier", serviceName = "Overnight", deliveryPaisa = Money.rupees(250),
            codFeeBp = 400, returnPaisa = Money.rupees(200), trackingUrlTemplate = "https://example.com/track?cn={tracking}"))
        val p1 = products.create(ProductDraft(title = "[SAMPLE] Wireless Earbuds Pro", brand = "Audionic", model = "AB-100", supplierPrice = "2800",
            description = "Sample product for testing the app workflow.", specs = "Bluetooth: 5.3\nBattery: 30 hours with case", condition = "New",
            supplierName = "[SAMPLE] Demo Wholesaler"))
        val p2 = products.create(ProductDraft(title = "[SAMPLE] 20W USB-C Fast Charger", brand = "Anker", model = "A2633", supplierPrice = "1900",
            specs = "Output: 20W\nPort: USB-C", supplierName = "[SAMPLE] Demo Wholesaler"))
        n += 2
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        val o1 = orders.save(OrderDraft(orderCode = "SAMPLE-001", customerName = "[SAMPLE] Ali", customerPhone = "03001234567", address = "Street 1", city = "Islamabad",
            deliveryCharges = "0", courierId = courierId, trackingNumber = "SMP123", orderDate = now - 5 * day,
            items = listOf(OrderItemDraft(p1, "[SAMPLE] Wireless Earbuds Pro", "", 1, Money.rupees(4499), Money.rupees(3300))))).getOrThrow()
        orders.changeStatus(o1, OrderStatus.CONFIRMED); orders.changeStatus(o1, OrderStatus.DISPATCHED); orders.changeStatus(o1, OrderStatus.DELIVERED)
        orders.save(OrderDraft(orderCode = "SAMPLE-002", customerName = "[SAMPLE] Sara", customerPhone = "03211234567", city = "Rawalpindi", courierId = courierId,
            orderDate = now - 1 * day, items = listOf(OrderItemDraft(p2, "[SAMPLE] 20W USB-C Fast Charger", "", 2, Money.rupees(2999), Money.rupees(2300))))).getOrThrow()
        n += 2
        db.supplierDao().get(supplierId)
        return n
    }

    /** Removes only records tagged as sample data. */
    suspend fun remove(): Int {
        var n = 0
        val sampleOrders = db.orderDao().all().filter { it.orderCode.startsWith("SAMPLE-") }
        db.openHelper.writableDatabase.apply {
            for (o in sampleOrders) {
                execSQL("DELETE FROM cod_settlements WHERE orderId = ?", arrayOf<Any>(o.id))
                execSQL("DELETE FROM courier_shipments WHERE orderId = ?", arrayOf<Any>(o.id))
                execSQL("DELETE FROM orders WHERE id = ?", arrayOf<Any>(o.id)); n++
            }
        }
        db.productDao().all().filter { it.title.startsWith("[SAMPLE]") }.forEach { products.deleteOrArchive(it.id, deleteFiles = true); n++ }
        db.courierDao().all().filter { it.name.startsWith("[SAMPLE]") }.forEach { db.courierDao().delete(it); n++ }
        db.supplierDao().all().filter { it.name.startsWith("[SAMPLE]") }.forEach { runCatching { db.supplierDao().delete(it) }; n++ }
        return n
    }
}
