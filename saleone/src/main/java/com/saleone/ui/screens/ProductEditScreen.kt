package com.saleone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.saleone.core.Money
import com.saleone.core.UrlCheck
import com.saleone.core.UrlValidator
import com.saleone.core.net.ExtractedProduct
import com.saleone.core.net.FetchResult
import com.saleone.core.net.HttpClient
import com.saleone.core.net.PriceChecker
import com.saleone.core.net.ProductExtractor
import com.saleone.data.ProductDraft
import com.saleone.data.SiteEntity
import com.saleone.domain.FbOptions
import com.saleone.domain.PricingEngine
import com.saleone.ui.Dropdown
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Thumb
import com.saleone.ui.money
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.Negative
import com.saleone.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Matches a URL's host to one of the user's saved sites to get a friendly name. */
fun siteNameFor(url: String, sites: List<SiteEntity>): String {
    val host = UrlValidator.host(url)
    if (host.isEmpty()) return ""
    return sites.firstOrNull { UrlValidator.host(it.homeUrl).equals(host, true) }?.name
        ?: host.substringBefore('.').replaceFirstChar { it.uppercase() }
}

/** Fetch + parse a product page off the main thread. */
suspend fun fetchProduct(url: String): Pair<ExtractedProduct?, String?> = withContext(Dispatchers.IO) {
    when (val r = HttpClient.fetchHtml(url)) {
        is FetchResult.Failure -> null to r.message
        is FetchResult.Success -> {
            var e = ProductExtractor.parse(r.html, r.finalUrl)
            if (PriceChecker.isShopifyProductUrl(url)) {
                val pc = runCatching { PriceChecker.check(url) }.getOrNull()
                if (pc?.price != null) e = e.copy(pricePaisa = pc.price)
            }
            if (!e.hasUsefulData) null to "Is page se product details nahi milin. Browser mein khol kar Import dabayein ya manual likhein."
            else e to null
        }
    }
}

@Composable
fun ProductEditScreen(nav: NavHostController, productId: Long, initialUrl: String, useDraft: Boolean) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val sites by app.repo.sites().collectAsState(initial = emptyList())
    val isNew = productId == 0L

    var url by rememberSaveable { mutableStateOf(if (initialUrl == "manual") "" else initialUrl) }
    var showForm by rememberSaveable { mutableStateOf(!isNew || initialUrl == "manual" || useDraft) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var title by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(FbOptions.categories.first()) }
    var condition by rememberSaveable { mutableStateOf("New") }
    var site by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    var oldPrice by rememberSaveable { mutableStateOf("") }
    var myPrice by rememberSaveable { mutableStateOf("") }
    var specs by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    val images = remember { mutableStateListOf<String>() }
    var loaded by rememberSaveable { mutableStateOf(false) }

    fun fill(e: ExtractedProduct) {
        title = e.title.orEmpty(); brand = e.brand.orEmpty(); model = e.model.orEmpty()
        site = siteNameFor(e.originalUrl.ifBlank { url }, sites).ifBlank { e.sourceWebsite.orEmpty() }
        cost = Money.toEditText(e.pricePaisa)
        specs = e.specs.joinToString("\n") { "${it.first}: ${it.second}" }
        category = FbOptions.suggestCategory(e.title.orEmpty(), specs)
        desc = e.description.orEmpty().take(2000)
        if (e.originalUrl.isNotBlank()) url = e.originalUrl
        images.clear(); images.addAll(e.images.take(12))
        showForm = true
    }

    fun fetch() {
        when (val c = UrlValidator.validate(url)) {
            is UrlCheck.Invalid -> error = c.reason
            is UrlCheck.Valid -> {
                url = c.url; loading = true; error = null
                scope.launch {
                    val (e, err) = fetchProduct(c.url)
                    loading = false
                    if (e != null) fill(e) else error = err
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (loaded) return@LaunchedEffect
        loaded = true
        if (!isNew) {
            val p = app.repo.getProduct(productId) ?: return@LaunchedEffect
            title = p.title; brand = p.brand; model = p.model; category = p.category; condition = p.condition
            myPrice = Money.toEditText(p.myPrice); specs = p.specs; desc = p.description; notes = p.notes
            images.clear(); images.addAll(p.imageList)
        } else if (useDraft) {
            app.pendingDraft?.let { fill(it) }
            app.pendingDraft = null
        } else if (url.isNotBlank()) {
            fetch()
        }
    }

    fun suggestPrice() {
        val c = parseMoney(cost)
        if (c == null) { ctx.toast("Pehle source price likhein"); return }
        val r = PricingEngine.calculate(app.repo.pricingInput(c, s))
        myPrice = Money.toEditText(r.recommended.price)
    }

    fun save() {
        if (title.isBlank()) { ctx.toast("Title likhein"); return }
        scope.launch {
            val specList = specs.lines().mapNotNull { l -> val i = l.indexOf(':'); if (i <= 0) null else l.substring(0, i).trim() to l.substring(i + 1).trim() }
            if (isNew) {
                val id = app.repo.createProduct(
                    ProductDraft(
                        title = title, brand = brand, model = model, category = category, condition = condition,
                        description = desc, specs = specList, images = images.toList(),
                        sourceSite = site, sourceUrl = url, sourcePrice = parseMoney(cost), sourceOldPrice = parseMoney(oldPrice),
                        myPrice = parseMoney(myPrice), notes = notes
                    )
                )
                ctx.toast("Product save ho gaya")
                nav.popBackStack()
                nav.navigate(Routes.product(id))
            } else {
                val p = app.repo.getProduct(productId) ?: return@launch
                val newPrice = parseMoney(myPrice)
                app.repo.saveProduct(
                    p.copy(
                        title = title.trim(), brand = brand.trim(), model = model.trim(), category = category, condition = condition,
                        description = desc.trim(), specs = specList.joinToString("\n") { "${it.first}: ${it.second}" },
                        images = images.joinToString("\n"), notes = notes,
                        myPrice = newPrice, costBasis = if (newPrice != p.myPrice) app.repo.bestCost(productId) else p.costBasis
                    )
                )
                ctx.toast("Update ho gaya")
                nav.popBackStack()
            }
        }
    }

    Screen(
        title = if (isNew) "Naya product" else "Product edit",
        onBack = { nav.popBackStack() },
        actions = { if (showForm) TextButton(onClick = { save() }) { Text("Save") } }
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isNew) {
                SCard {
                    Text("Product link", style = MaterialTheme.typography.titleSmall)
                    Text("Daraz, Japan Electronics, Bismillah, Umar ya kisi bhi store ka link paste karein.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Gap(8.dp)
                    Field(url, { url = it; error = null }, "https://…", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
                    Gap(8.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { fetch() }, enabled = !loading && url.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Details lao") }
                        OutlinedButton(onClick = {
                            val u = (UrlValidator.validate(url) as? UrlCheck.Valid)?.url ?: "https://www.google.com"
                            nav.navigate(Routes.browser(u))
                        }, modifier = Modifier.weight(1f)) { Text("Browser mein") }
                    }
                    if (!showForm) TextButton(onClick = { showForm = true }) { Text("Manual likhna hai →") }
                    if (loading) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("  Page parh raha hoon…")
                    }
                    error?.let { Text(it, color = Negative, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            if (showForm) {
                if (images.isNotEmpty()) {
                    SectionTitle("Images (${images.size}) — pehli main image hai")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        itemsIndexed(images.toList()) { i, img ->
                            Box {
                                Thumb(img, 92.dp)
                                IconButton(onClick = { images.removeAt(i) }, modifier = Modifier.align(Alignment.TopEnd).size(28.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Negative)
                                }
                            }
                        }
                    }
                }
                Field(title, { title = it }, "Title *", singleLine = false)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(brand, { brand = it }, "Brand", Modifier.weight(1f))
                    Field(model, { model = it }, "Model", Modifier.weight(1f))
                }
                Dropdown("FB category", FbOptions.categories, category, { category = it })
                Dropdown("Condition", FbOptions.conditions, condition, { condition = it })
                if (isNew) {
                    SectionTitle("Source (jahan se mangwana hai)")
                    Field(site, { site = it }, "Website / supplier name")
                    if (url.isBlank()) Field(url, { url = it }, "Source link (optional)", keyboard = androidx.compose.ui.text.input.KeyboardType.Uri)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoneyField(cost, { cost = it }, "Source price", Modifier.weight(1f))
                        MoneyField(oldPrice, { oldPrice = it }, "Pehle price (optional)", Modifier.weight(1f))
                    }
                }
                SectionTitle("Meri selling price")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyField(myPrice, { myPrice = it }, "Selling price (COD)", Modifier.weight(1f))
                    if (isNew) OutlinedButton(onClick = { suggestPrice() }) { Text("Suggest") }
                }
                if (isNew) {
                    val c = parseMoney(cost); val m = parseMoney(myPrice)
                    if (c != null && m != null) {
                        val pr = PricingEngine.profitAt(m, app.repo.pricingInput(c, s))
                        Text("Andaza profit (delivery, COD fee, packing ke baad): ${money(pr)}", style = MaterialTheme.typography.bodySmall,
                            color = if (pr >= s.minProfit) MaterialTheme.colorScheme.primary else Negative)
                    }
                }
                Field(specs, { specs = it }, "Specs (har line: Key: Value)", singleLine = false, minLines = 3)
                Field(desc, { desc = it }, "Description", singleLine = false, minLines = 3)
                Field(notes, { notes = it }, "Private notes (sirf aap ke liye)", singleLine = false, minLines = 2)
                Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text(if (isNew) "Product save karo" else "Update karo") }
                Gap(24.dp)
            }
        }
    }
}
