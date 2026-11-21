package com.reselliq360.data.repositories

import androidx.room.withTransaction
import com.reselliq360.core.common.Dates
import com.reselliq360.core.common.Money
import com.reselliq360.core.common.Names
import com.reselliq360.core.common.ProductCodes
import com.reselliq360.core.common.Similarity
import com.reselliq360.core.common.UrlCheck
import com.reselliq360.core.common.UrlValidator
import com.reselliq360.core.database.AppDatabase
import com.reselliq360.core.network.BrandDetector
import com.reselliq360.core.network.ExtractedProduct
import com.reselliq360.core.network.FailureKind
import com.reselliq360.core.network.FetchResult
import com.reselliq360.core.network.HttpClient
import com.reselliq360.core.network.ProductExtractor
import com.reselliq360.core.storage.ImageStorage
import com.reselliq360.data.entities.*
import com.reselliq360.domain.usecases.ListingGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Editable form state for creating / editing a product (review screen). */
data class ProductDraft(
    val id: Long = 0,
    val code: String = "",
    val title: String = "",
    val brand: String = "",
    val model: String = "",
    val sku: String = "",
    val supplierPrice: String = "",
    val currency: String = "PKR",
    val description: String = "",
    val specs: String = "",
    val variants: String = "",
    val warranty: String = "",
    val availability: String = "",
    val condition: String = "New",
    val category: String = "",
    val supplierName: String = "",
    val sourceWebsite: String = "",
    val originalUrl: String = "",
    val imageUrls: List<String> = emptyList(),
    val selectedImageUrls: Set<String> = emptySet(),
    val methods: String = "",
    val fieldSources: Map<String, String> = emptyMap()
) {
    fun validationError(): String? = when {
        title.isBlank() -> "Product title is required."
        supplierPrice.isNotBlank() && Money.parseToPaisa(supplierPrice) == null -> "Supplier price is not a valid number."
        else -> null
    }

    companion object {
        fun fromExtracted(e: ExtractedProduct): ProductDraft = ProductDraft(
            title = e.title.orEmpty(),
            brand = e.brand?.let { Names.brandDisplay(it) }.orEmpty(),
            model = e.model.orEmpty(),
            sku = e.sku.orEmpty(),
            supplierPrice = Money.toEditText(e.pricePaisa),
            currency = e.currency ?: "PKR",
            description = e.description.orEmpty(),
            specs = ListingGenerator.specsToText(e.specs),
            variants = e.variants.joinToString("\n") { (n, p) -> if (p != null) "$n | ${Money.toEditText(p)}" else n },
            warranty = e.warranty.orEmpty(),
            availability = e.availability.orEmpty(),
            category = ListingGenerator.suggestCategory(e.title.orEmpty()),
            sourceWebsite = e.sourceWebsite.orEmpty(),
            supplierName = e.sourceWebsite.orEmpty(),
            originalUrl = e.originalUrl,
            imageUrls = e.images,
            selectedImageUrls = e.images.take(8).toSet(),
            methods = e.methodsUsed.joinToString(", "),
            fieldSources = e.sources.mapValues { it.value.name }
        )
    }
}

sealed class ImportOutcome {
    data class Extracted(val draft: ProductDraft, val duplicate: ProductEntity?, val note: String?) : ImportOutcome()
    data class Failed(val kind: FailureKind?, val message: String, val draft: ProductDraft) : ImportOutcome()
}

class ProductRepository(
    private val db: AppDatabase,
    private val storage: ImageStorage,
    private val onImagesQueued: () -> Unit
) {
    private val products = db.productDao()
    private val brands = db.brandDao()
    private val suppliers = db.supplierDao()
    private val images = db.imageDao()

    fun observeRows(query: String, brandId: Long, status: String, limit: Int) = products.observeRows(query.trim(), brandId, status, limit)
    fun observe(id: Long) = products.observe(id)
    fun observeActive() = products.observeActive()
    fun observeVariants(id: Long) = products.observeVariants(id)
    fun observeSources(id: Long) = products.observeSources(id)
    fun observePriceHistory(id: Long) = products.observePriceHistory(id)
    fun observeCount() = products.observeCount()
    fun observeActiveCount() = products.observeActiveCount()
    suspend fun get(id: Long) = products.get(id)
    suspend fun brandName(brandId: Long?): String? = brandId?.let { brands.get(it)?.name }

    suspend fun nextCode(now: Long = System.currentTimeMillis()): String {
        val year = Dates.year(now)
        val last = ProductCodes.parseSequence(products.lastCodeForYear(year)) ?: 0L
        return ProductCodes.format(year, last + 1)
    }

    // ---------------- Import ----------------
    suspend fun importFromUrl(input: String): ImportOutcome = withContext(Dispatchers.IO) {
        when (val check = UrlValidator.validate(input)) {
            is UrlCheck.Invalid -> ImportOutcome.Failed(null, check.reason, ProductDraft())
            is UrlCheck.Valid -> {
                val url = check.url
                val manualDraft = ProductDraft(originalUrl = url, sourceWebsite = UrlValidator.host(url), supplierName = UrlValidator.host(url))
                when (val r = HttpClient.fetchHtml(url)) {
                    is FetchResult.Failure -> ImportOutcome.Failed(r.kind, r.message, manualDraft)
                    is FetchResult.Success -> {
                        val known = brands.all().map { it.name }
                        var extracted = try { ProductExtractor.parse(r.html, r.finalUrl) } catch (e: Exception) {
                            return@withContext ImportOutcome.Failed(FailureKind.OTHER, "Could not read this page: ${e.message}", manualDraft)
                        }
                        if (extracted.brand.isNullOrBlank()) BrandDetector.detect(extracted.title, known)?.let { extracted = extracted.copy(brand = it) }
                        if (!extracted.hasUsefulData) {
                            return@withContext ImportOutcome.Failed(
                                FailureKind.UNSUPPORTED,
                                "No product information found. The site may load products with JavaScript or be unsupported. Please enter the details manually.",
                                manualDraft
                            )
                        }
                        val draft = ProductDraft.fromExtracted(extracted.copy(originalUrl = url))
                        val dup = findDuplicate(draft)
                        val note = when {
                            extracted.pricePaisa == null -> "Price was not found — please enter it."
                            extracted.currency != null && !extracted.currency.equals("PKR", true) -> "Price is in ${extracted.currency}; convert to PKR before calculating profit."
                            else -> null
                        }
                        ImportOutcome.Extracted(draft, dup, note)
                    }
                }
            }
        }
    }

    /** Duplicate = same normalised URL, or same brand+model, or very similar title in the same brand. */
    suspend fun findDuplicate(d: ProductDraft): ProductEntity? {
        val norm = UrlValidator.normalize(d.originalUrl)
        if (norm.isNotEmpty()) products.findByNormalizedUrl(norm)?.let { if (it.id != d.id) return it }
        val brand = d.brand.takeIf { it.isNotBlank() }?.let { brands.findByName(it) }
        if (brand != null && d.model.isNotBlank()) products.findByBrandModel(brand.id, d.model.trim())?.let { if (it.id != d.id) return it }
        if (d.title.isNotBlank()) {
            val candidates = products.byBrand(brand?.id)
            candidates.firstOrNull { it.id != d.id && Similarity.jaccard(it.title, d.title) >= 0.85 }?.let { return it }
        }
        return null
    }

    suspend fun findOrCreateBrand(name: String?): Long? {
        val n = name?.trim().orEmpty()
        if (n.isEmpty()) return null
        brands.findByName(n)?.let { return it.id }
        val id = brands.insert(BrandEntity(name = Names.brandDisplay(n)))
        storage.dir(n, com.reselliq360.core.storage.ImageKind.ORIGINAL)
        return id
    }

    suspend fun findOrCreateSupplier(name: String?, website: String = ""): Long? {
        val n = name?.trim().orEmpty()
        if (n.isEmpty()) return null
        suppliers.findByName(n)?.let { return it.id }
        return suppliers.insert(SupplierEntity(name = n, website = website))
    }

    private fun parseVariants(text: String, productId: Long): List<ProductVariantEntity> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split('|')
            ProductVariantEntity(productId = productId, name = parts[0].trim(), pricePaisa = parts.getOrNull(1)?.let { Money.parseToPaisa(it) })
        }

    /** Saves a new product. Returns the new product id. */
    suspend fun create(d: ProductDraft): Long {
        val now = System.currentTimeMillis()
        val id = db.withTransaction {
            val brandId = findOrCreateBrand(d.brand)
            val supplierId = findOrCreateSupplier(d.supplierName, d.sourceWebsite)
            val code = nextCode(now)
            val price = Money.parseToPaisa(d.supplierPrice) ?: 0L
            val pid = products.insert(
                ProductEntity(
                    code = code, title = d.title.trim(), brandId = brandId, supplierId = supplierId, model = d.model.trim(), sku = d.sku.trim(),
                    supplierPricePaisa = price, currency = d.currency.ifBlank { "PKR" }, description = d.description.trim(), specs = d.specs.trim(),
                    warranty = d.warranty.trim(), availability = d.availability.trim(), condition = d.condition.ifBlank { "New" },
                    category = d.category.trim(), sourceWebsite = d.sourceWebsite, originalUrl = d.originalUrl,
                    normalizedUrl = UrlValidator.normalize(d.originalUrl), userVerified = true, extractionMethods = d.methods,
                    createdAt = now, updatedAt = now
                )
            )
            products.insertVariants(parseVariants(d.variants, pid))
            if (price > 0) products.insertPriceHistory(PriceHistoryEntity(productId = pid, supplierId = supplierId, pricePaisa = price, note = "Initial import"))
            if (d.supplierName.isNotBlank() || d.originalUrl.isNotBlank()) {
                products.insertSource(
                    ProductSourceEntity(productId = pid, supplierId = supplierId, supplierName = d.supplierName.ifBlank { d.sourceWebsite.ifBlank { "Source" } },
                        url = d.originalUrl, pricePaisa = price, warranty = d.warranty, available = !d.availability.contains("OutOfStock", true),
                        lastVerifiedAt = if (price > 0) now else null)
                )
            }
            val urls = d.imageUrls.filter { it in d.selectedImageUrls }
            images.insertAll(urls.mapIndexed { i, u -> ProductImageEntity(productId = pid, sourceUrl = u, sortOrder = i, downloadState = "PENDING") })
            pid
        }
        if (d.selectedImageUrls.isNotEmpty()) onImagesQueued()
        return id
    }

    /** Updates a product. Verified data is only replaced by what the user typed in the form. */
    suspend fun update(d: ProductDraft) {
        val existing = products.get(d.id) ?: return
        val oldBrand = brandName(existing.brandId)
        db.withTransaction {
            val brandId = findOrCreateBrand(d.brand)
            val supplierId = findOrCreateSupplier(d.supplierName, d.sourceWebsite) ?: existing.supplierId
            val price = Money.parseToPaisa(d.supplierPrice) ?: 0L
            products.update(
                existing.copy(
                    title = d.title.trim(), brandId = brandId, supplierId = supplierId, model = d.model.trim(), sku = d.sku.trim(),
                    supplierPricePaisa = price, currency = d.currency, description = d.description.trim(), specs = d.specs.trim(),
                    warranty = d.warranty.trim(), availability = d.availability.trim(), condition = d.condition, category = d.category.trim(),
                    originalUrl = d.originalUrl, normalizedUrl = UrlValidator.normalize(d.originalUrl), userVerified = true,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (price != existing.supplierPricePaisa && price > 0) {
                products.insertPriceHistory(PriceHistoryEntity(productId = d.id, supplierId = supplierId, pricePaisa = price, note = "Edited"))
            }
            val oldVariants = products.variants(d.id)
            val newVariants = parseVariants(d.variants, d.id)
            if (oldVariants.map { it.name to it.pricePaisa } != newVariants.map { it.name to it.pricePaisa }) {
                oldVariants.forEach { products.deleteVariant(it) }
                products.insertVariants(newVariants)
            }
        }
        // Brand corrected -> move image files into the right brand folder
        if (!oldBrand.equals(d.brand.trim(), ignoreCase = true)) {
            val imgs = images.forProduct(d.id)
            val paths = imgs.flatMap { listOfNotNull(it.originalPath, it.editedPath, it.marketplacePath, it.thumbPath) }
            val moved = storage.relocate(paths, d.brand.ifBlank { null })
            imgs.forEach { i ->
                images.update(i.copy(
                    originalPath = i.originalPath?.let { moved[it] ?: it },
                    editedPath = i.editedPath?.let { moved[it] ?: it },
                    marketplacePath = i.marketplacePath?.let { moved[it] ?: it },
                    thumbPath = i.thumbPath?.let { moved[it] ?: it }
                ))
            }
        }
    }

    suspend fun toDraft(id: Long): ProductDraft? {
        val p = products.get(id) ?: return null
        val vars = products.variants(id)
        val supplier = p.supplierId?.let { suppliers.get(it) }
        return ProductDraft(
            id = p.id, code = p.code, title = p.title, brand = brandName(p.brandId).orEmpty(), model = p.model, sku = p.sku,
            supplierPrice = Money.toEditText(p.supplierPricePaisa), currency = p.currency, description = p.description, specs = p.specs,
            variants = vars.joinToString("\n") { v -> if (v.pricePaisa != null) "${v.name} | ${Money.toEditText(v.pricePaisa)}" else v.name },
            warranty = p.warranty, availability = p.availability, condition = p.condition, category = p.category,
            supplierName = supplier?.name.orEmpty(), sourceWebsite = p.sourceWebsite, originalUrl = p.originalUrl, methods = p.extractionMethods
        )
    }

    sealed class DeleteResult { data object Deleted : DeleteResult(); data object Archived : DeleteResult() }

    /** Products with order history are archived (financial history is never deleted). */
    suspend fun deleteOrArchive(id: Long, deleteFiles: Boolean): DeleteResult {
        val p = products.get(id) ?: return DeleteResult.Deleted
        if (products.orderItemCount(id) > 0) {
            products.update(p.copy(status = "ARCHIVED", updatedAt = System.currentTimeMillis()))
            return DeleteResult.Archived
        }
        val imgs = images.forProduct(id)
        products.delete(p)
        if (deleteFiles) imgs.flatMap { listOfNotNull(it.originalPath, it.editedPath, it.marketplacePath, it.thumbPath) }.forEach { File(it).delete() }
        return DeleteResult.Deleted
    }

    suspend fun setStatus(id: Long, status: String) {
        products.get(id)?.let { products.update(it.copy(status = status, updatedAt = System.currentTimeMillis())) }
    }

    // ---------------- Sources / price intelligence ----------------
    suspend fun addSource(s: ProductSourceEntity) {
        val supplierId = s.supplierId ?: findOrCreateSupplier(s.supplierName, s.url)
        products.insertSource(s.copy(supplierId = supplierId))
        if (s.pricePaisa > 0) products.insertPriceHistory(PriceHistoryEntity(productId = s.productId, supplierId = supplierId, pricePaisa = s.pricePaisa, note = s.supplierName))
    }
    suspend fun updateSource(s: ProductSourceEntity) = products.updateSource(s)
    suspend fun deleteSource(s: ProductSourceEntity) = products.deleteSource(s)

    // ---------------- Brands ----------------
    fun observeBrands() = brands.observeAll()
    fun observeBrandStats() = brands.observeStats()
    suspend fun addBrand(name: String, description: String): Result<Long> = runCatching {
        require(name.isNotBlank()) { "Brand name is required" }
        require(brands.findByName(name.trim()) == null) { "Brand already exists" }
        brands.insert(BrandEntity(name = Names.brandDisplay(name), description = description.trim()))
    }
    suspend fun updateBrand(b: BrandEntity) = brands.update(b.copy(updatedAt = System.currentTimeMillis()))

    /** Safe delete: brands with products cannot be deleted (move products first). */
    suspend fun deleteBrand(b: BrandEntity): Result<Unit> = runCatching {
        val n = brands.productCount(b.id)
        require(n == 0) { "This brand has $n product(s). Move them to another brand first." }
        brands.delete(b)
    }

    // ---------------- Suppliers ----------------
    fun observeSuppliers() = suppliers.observeAll()
    suspend fun saveSupplier(s: SupplierEntity): Result<Long> = runCatching {
        require(s.name.isNotBlank()) { "Supplier name is required" }
        if (s.id == 0L) suppliers.insert(s) else { suppliers.update(s.copy(updatedAt = System.currentTimeMillis())); s.id }
    }
    suspend fun deleteSupplier(s: SupplierEntity): Result<Unit> = runCatching {
        val n = suppliers.productCount(s.id)
        require(n == 0) { "This supplier is linked to $n product(s)." }
        suppliers.delete(s)
    }
}
