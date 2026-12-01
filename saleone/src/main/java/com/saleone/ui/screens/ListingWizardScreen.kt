package com.saleone.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.saleone.core.Money
import com.saleone.core.UrlCheck
import com.saleone.core.UrlValidator
import com.saleone.data.ProductDraft
import com.saleone.data.ProductEntity
import com.saleone.data.ProductStatus
import com.saleone.domain.FbOptions
import com.saleone.domain.ListingKitBuilder
import com.saleone.domain.PricingEngine
import com.saleone.ui.Dropdown
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.SupplierField
import com.saleone.ui.Wrap
import com.saleone.ui.copy
import com.saleone.ui.money
import com.saleone.ui.openExternal
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.Negative
import com.saleone.ui.theme.Positive
import com.saleone.ui.toast
import com.saleone.ui.tr
import com.saleone.work.PublishBubbleService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val wizardSteps = listOf("Photos", "Details", "Price", "Publish")

/** 4-step listing builder that mirrors the Facebook Marketplace form. */
@Composable
fun ListingWizardScreen(nav: NavHostController, startPid: Long, startUrl: String = "") {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    var pid by rememberSaveable { mutableLongStateOf(startPid) }
    var step by rememberSaveable { mutableIntStateOf(if (startPid > 0) 1 else 0) }
    val productFlow = remember(pid) { app.repo.product(pid) }
    val sourcesFlow = remember(pid) { app.repo.sources(pid) }
    val product by productFlow.collectAsState(initial = null)
    val sources by sourcesFlow.collectAsState(initial = emptyList())

    // Step 1 state
    var link by rememberSaveable { mutableStateOf(startUrl) }
    var dupState by remember { mutableStateOf<Pair<List<com.saleone.data.DupMatch>, () -> Unit>?>(null) }
    var pendingCreate by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Steps 2-3 state (filled from product)
    var title by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var condition by rememberSaveable { mutableStateOf("New") }
    var desc by rememberSaveable { mutableStateOf("") }
    var supplier by rememberSaveable { mutableStateOf("") }
    var supplierUrl by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var style by remember { mutableStateOf(ListingKitBuilder.Style.PROFESSIONAL) }

    LaunchedEffect(product?.id, sources.size) {
        val p = product ?: return@LaunchedEffect
        if (loaded) return@LaunchedEffect
        loaded = true
        title = p.title; brand = p.brand; condition = FbOptions.normalizeCondition(p.condition)
        category = if (p.category in FbOptions.categories) p.category else FbOptions.suggestCategory(p.title, p.specs)
        desc = p.description; price = Money.toEditText(p.myPrice)
        sources.firstOrNull()?.let { src -> supplier = src.site; supplierUrl = src.url; cost = Money.toEditText(src.price) }
    }

    suspend fun ensureProduct(draft: ProductDraft = ProductDraft(title = title.ifBlank { "New listing" })): Long {
        if (pid > 0) return pid
        val id = app.repo.createProduct(draft)
        pid = id
        return id
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = tr0(s.uiLanguage, "Adding photos…", "Photos add ho rahi hain…")
            val refs = withContext(Dispatchers.IO) { uris.mapNotNull { app.images.importPicked(it) } }
            val id = ensureProduct()
            val cur = app.repo.getProduct(id)
            if (cur != null) app.repo.saveProduct(cur.copy(images = (cur.imageList + refs).distinct().joinToString("\n")))
            busy = null
        }
    }

    fun fetchLink() {
        val c = UrlValidator.validate(link)
        if (c !is UrlCheck.Valid) { error = (c as UrlCheck.Invalid).reason; return }
        busy = tr0(s.uiLanguage, "Reading product page…", "Product page parh rahe hain…"); error = null
        scope.launch {
            val (e, err) = fetchProduct(c.url)
            if (e == null) { busy = null; error = err; return@launch }
            val sites = app.db.sites().all()
            val sName = siteNameFor(c.url, sites)
            if (pid > 0) {
                val cur = app.repo.getProduct(pid)
                if (cur != null) app.repo.saveProduct(cur.copy(
                    title = cur.title.takeIf { it.isNotBlank() && it != "New listing" } ?: e.title.orEmpty(),
                    brand = cur.brand.ifBlank { e.brand.orEmpty() },
                    images = (cur.imageList + e.images.take(10)).distinct().joinToString("\n"),
                    specs = cur.specs.ifBlank { e.specs.joinToString("\n") { "${it.first}: ${it.second}" } },
                    description = cur.description.ifBlank { e.description.orEmpty().take(2000) }
                ))
                app.repo.addSource(pid, sName, c.url, e.pricePaisa)
            } else {
                val create: suspend () -> Unit = {
                    ensureProduct(ProductDraft(
                        title = e.title.orEmpty().ifBlank { "New listing" }, brand = e.brand.orEmpty(), model = e.model.orEmpty(),
                        category = FbOptions.suggestCategory(e.title.orEmpty()), description = e.description.orEmpty().take(2000),
                        specs = e.specs, images = e.images.take(10), sourceSite = sName, sourceUrl = c.url, sourcePrice = e.pricePaisa
                    ))
                    loaded = false
                }
                val dups = app.repo.findDuplicates(c.url, e.title.orEmpty(), e.brand.orEmpty(), e.model.orEmpty())
                if (dups.isNotEmpty()) {
                    busy = null
                    pendingCreate = create
                    dupState = dups to { scope.launch { dups.first().let { d -> app.repo.addSource(d.productId, sName, c.url, e.pricePaisa) }; ctx.toast(tr0(s.uiLanguage, "Added as supplier price", "Supplier price add ho gayi")) } }
                    return@launch
                }
                create()
            }
            loaded = false
            busy = null
            ctx.toast(tr0(s.uiLanguage, "Product details added", "Product details aa gayin"))
        }
    }

    LaunchedEffect(Unit) { if (startUrl.isNotBlank() && pid == 0L) fetchLink() }

    dupState?.let { (dups, addAsSource) ->
        val d = dups.first()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dupState = null },
            title = { Text(tr("Possible duplicate", "Ye product pehle se ho sakta hai")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dups.take(3).forEach { m ->
                        val label = when (m.type) { com.saleone.data.DupType.EXACT -> tr("Exact match", "Bilkul same"); com.saleone.data.DupType.PROBABLE -> tr("Probable duplicate", "Shayad same"); else -> tr("Variant", "Variant") }
                        Text("$label: ${m.title}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { dupState = null; nav.popBackStack(); nav.navigate(Routes.product(d.productId)) }) { Text(tr("Open existing", "Purana kholein")) }
                    TextButton(onClick = { dupState = null; addAsSource() }) { Text(tr("Add as supplier price", "Supplier price ke tor par add")) }
                    TextButton(onClick = { val c = pendingCreate; dupState = null; if (c != null) scope.launch { c(); ctx.toast(tr0(s.uiLanguage, "New product created", "Naya product ban gaya")) } }) { Text(tr("Create new anyway", "Phir bhi naya banayein")) }
                }
            },
            dismissButton = { TextButton(onClick = { dupState = null }) { Text(tr("Cancel", "Cancel")) } }
        )
    }

    suspend fun saveDetails() {
        val id = ensureProduct()
        val p = app.repo.getProduct(id) ?: return
        app.repo.saveProduct(p.copy(title = title.trim().ifBlank { p.title }, brand = brand.trim(), category = category.ifBlank { p.category },
            condition = condition, description = desc.trim()))
    }

    suspend fun savePrice() {
        val id = ensureProduct()
        val c = parseMoney(cost)
        val src = app.db.sources().forProduct(id).firstOrNull()
        if (src == null) {
            if (c != null || supplierUrl.isNotBlank() || supplier.isNotBlank()) app.repo.addSource(id, supplier.ifBlank { UrlValidator.host(supplierUrl) }, supplierUrl, c)
        } else {
            app.repo.updateSource(src.copy(site = supplier.ifBlank { src.site }, url = supplierUrl.ifBlank { src.url }, price = c ?: src.price))
        }
        parseMoney(price)?.let { app.repo.applyPrice(id, it) }
    }

    fun next() {
        scope.launch {
            when (step) {
                0 -> { if (pid == 0L && link.isBlank()) { ctx.toast(tr0(s.uiLanguage, "Add a link or photos first", "Pehle link ya photos add karein")); return@launch }; ensureProduct(); loaded = false }
                1 -> saveDetails()
                2 -> {
                    if (parseMoney(price) == null) { ctx.toast(tr0(s.uiLanguage, "Choose a selling price", "Selling price chunein")); return@launch }
                    savePrice()
                }
            }
            if (step < 3) step++
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()) {
        // ---------- Top bar + stepper ----------
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Outlined.Close, "Close") }
                    Text(if (startPid > 0) tr("Edit listing", "Listing edit") else tr("New listing", "Nayi listing"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (pid > 0) TextButton(onClick = { nav.popBackStack(); nav.navigate(Routes.product(pid)) }) { Text(tr("Advanced", "Advanced")) }
                }
                WizardStepper(step) { i -> if (pid > 0 || i == 0) step = i }
            }
        }
        // ---------- Step content ----------
        AnimatedContent(
            targetState = step, modifier = Modifier.weight(1f),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
            }, label = "wizard"
        ) { st ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (st) {
                    0 -> PhotosStep(nav, product, link, { link = it; error = null }, busy, error, onFetch = { fetchLink() },
                        onGallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onBrowser = {
                            val u = (UrlValidator.validate(link) as? UrlCheck.Valid)?.url ?: "https://www.google.com"
                            nav.navigate(Routes.browser(u))
                        },
                        onEdit = { ref -> scope.launch { val id = ensureProduct(); nav.navigate(Routes.editor(id, ref)) } })
                    1 -> {
                        StepTitle(tr("Details", "Details"), tr("Exactly the fields Facebook asks for.", "Wahi fields jo Facebook poochta hai."))
                        Field(title, { title = it }, "What are you selling?", singleLine = false)
                        Text("${title.length}/99", style = MaterialTheme.typography.labelSmall, color = if (title.length > 99) Negative else MaterialTheme.colorScheme.onSurfaceVariant)
                        Dropdown("Category", FbOptions.categories, category.ifBlank { FbOptions.suggestCategory(title) }, { category = it },
                            display = { c -> (FbOptions.groups.firstOrNull { c in it.second }?.first?.let { "$it › " } ?: "") + c })
                        Text("Condition", style = MaterialTheme.typography.labelLarge)
                        Wrap(gap = 8.dp) { FbOptions.conditions.forEach { c -> FilterChip(selected = condition == c, onClick = { condition = c }, label = { Text(c) }) } }
                        Field(brand, { brand = it }, "Brand")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Description", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                val p = product ?: return@TextButton
                                desc = ListingKitBuilder.description(p.copy(title = title, brand = brand, myPrice = parseMoney(price) ?: p.myPrice), s, s.listingLanguage, style)
                            }) { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Write for me", "Khud likho")) }
                        }
                        Wrap(gap = 8.dp) {
                            ListingKitBuilder.Style.entries.forEach { st2 ->
                                FilterChip(selected = style == st2, onClick = {
                                    style = st2
                                    product?.let { p -> desc = ListingKitBuilder.description(p.copy(title = title, brand = brand, myPrice = parseMoney(price) ?: p.myPrice), s, s.listingLanguage, st2) }
                                }, label = { Text(st2.label) })
                            }
                        }
                        Field(desc, { desc = it }, "Description", singleLine = false, minLines = 6)
                    }
                    2 -> {
                        StepTitle(tr("Price", "Price"), tr("Where you buy it, and what you sell it for.", "Kahan se khareedna hai, aur kitne mein bechna hai."))
                        SupplierField(supplier, { supplier = it }, { pick -> supplier = pick.name; if (supplierUrl.isBlank() || !supplierUrl.contains(UrlValidator.host(pick.url))) supplierUrl = pick.url })
                        Field(supplierUrl, { supplierUrl = it }, tr("Supplier product link (optional)", "Supplier ka product link (optional)"), keyboard = KeyboardType.Uri)
                        MoneyField(cost, { cost = it }, tr("Supplier price (your cost)", "Supplier price (aap ki cost)"))
                        val c = parseMoney(cost)
                        if (c != null) {
                            val r = PricingEngine.calculate(app.repo.pricingInput(c, s, product?.marketPrice))
                            Text(tr("Pick a selling price", "Selling price chunein"), style = MaterialTheme.typography.titleSmall)
                            r.options.forEach { o ->
                                val sel = parseMoney(price) == o.price
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                        .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                        .clickable { price = Money.toEditText(o.price) }.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(o.label + if (o.key == "REC") " • " + tr("best", "best") else "", style = MaterialTheme.typography.labelLarge,
                                            color = if (o.key == "REC") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(money(o.price), style = MaterialTheme.typography.headlineSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("+" + money(o.profit), color = Positive, style = MaterialTheme.typography.titleSmall)
                                        Text(tr("profit", "profit"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (sel) { Spacer(Modifier.width(8.dp)); Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                }
                            }
                            r.warning?.let { Text(it, color = Negative, style = MaterialTheme.typography.bodySmall) }
                        }
                        MoneyField(price, { price = it }, tr("Your selling price (COD)", "Aap ki selling price (COD)"))
                        val pr = parseMoney(price)
                        if (c != null && pr != null) {
                            val profit = PricingEngine.profitAt(pr, app.repo.pricingInput(c, s))
                            Text(tr("Profit after delivery, COD fee & packing: ", "Delivery, COD fee aur packing ke baad profit: ") + money(profit),
                                color = if (profit >= s.minProfit) Positive else Negative, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    else -> PublishStep(nav, product)
                }
                Gap(12.dp)
            }
        }
        // ---------- Bottom actions ----------
        if (step < 3) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(52.dp)) { Text(tr("Back", "Wapas")) }
                Button(onClick = { next() }, enabled = busy == null, modifier = Modifier.weight(1.6f).height(52.dp)) {
                    Text(if (step == 2) tr("Preview listing", "Listing preview") else tr("Continue", "Aage"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun tr0(lang: String, en: String, ur: String) = if (lang == "UR") ur else en

@Composable
private fun WizardStepper(step: Int, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        wizardSteps.forEachIndexed { i, label ->
            val done = i < step; val cur = i == step
            Column(Modifier.weight(1f).clickable { onStep(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .background(if (done || cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    else Text("${i + 1}", color = if (cur) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal,
                    color = if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (i < wizardSteps.size - 1) Box(Modifier.weight(0.5f).padding(bottom = 18.dp).height(2.dp)
                .background(if (i < step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
        }
    }
}

@Composable
private fun StepTitle(title: String, sub: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PhotosStep(
    nav: NavHostController, product: ProductEntity?, link: String, onLink: (String) -> Unit, busy: String?, error: String?,
    onFetch: () -> Unit, onGallery: () -> Unit, onBrowser: () -> Unit, onEdit: (String) -> Unit
) {
    val app = LocalApp.current
    val images = product?.imageList ?: emptyList()
    StepTitle(tr("Photos", "Photos"), tr("Paste the supplier's product link, or add your own photos.", "Supplier ka product link paste karein, ya apni photos add karein."))
    SCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Link, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(tr("From a product link", "Product link se"), style = MaterialTheme.typography.titleSmall)
        }
        Gap(8.dp)
        Field(link, onLink, "https://…", keyboard = KeyboardType.Uri)
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onFetch, enabled = busy == null && link.isNotBlank(), modifier = Modifier.weight(1f)) { Text(tr("Get details", "Details lao")) }
            OutlinedButton(onClick = onBrowser, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.Language, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Browser")
            }
        }
        if (busy != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text(busy, style = MaterialTheme.typography.bodySmall)
        }
        error?.let { Text(it, color = Negative, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }
    OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Icon(Icons.Outlined.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text(tr("Add photos from phone", "Phone se photos add karein"))
    }
    if (images.isNotEmpty()) {
        Text(tr("${images.size} photos • first photo is the cover • tap to view, edit to crop / remove background / make a poster",
            "${images.size} photos • pehli photo cover hai • tap = dekhein, edit = crop / background / poster"),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        images.chunked(3).forEachIndexed { row, chunk ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.forEachIndexed { col, ref ->
                    val index = row * 3 + col
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color.White)
                            .border(if (index == 0) 2.dp else 1.dp, if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .clickable {
                                app.viewerRefs = images; app.viewerIndex = index; app.viewerPid = product?.id ?: 0
                                nav.navigate(Routes.VIEWER)
                            }
                    ) {
                        AsyncImage(ref, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(5.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable { onEdit(ref) },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Outlined.Edit, "Edit", tint = Color.White, modifier = Modifier.size(16.dp)) }
                        if (index == 0) Text("Cover", color = Color.White, style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                }
                repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Facebook-style preview of the listing + publish tools. */
@Composable
private fun PublishStep(nav: NavHostController, product: ProductEntity?) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.settings.state.collectAsState()
    val p = product ?: return
    val kit = remember(p, s) { ListingKitBuilder.build(p, s) }
    var saving by remember { mutableStateOf(false) }
    val images = p.imageList

    StepTitle(tr("Preview", "Preview"), tr("This is how buyers will see it on Marketplace.", "Buyers ko Marketplace par aise nazar aayegi."))
    androidx.compose.material3.FilledTonalButton(onClick = { nav.navigate(Routes.poster(p.id)) }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
        Text(tr("Make a premium poster (cover photo)", "Premium poster banayein (cover photo)"))
    }
    androidx.compose.material3.OutlinedButton(onClick = { nav.navigate(Routes.reel(p.id)) }, modifier = Modifier.fillMaxWidth()) {
        Text(tr("Make a video reel", "Video reel banayein"))
    }
    // ---- FB-like preview card ----
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Color(0xFFE4E6EB), RoundedCornerShape(20.dp))) {
        if (images.isNotEmpty()) {
            val pager = rememberPagerState { images.size }
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFFF0F2F5))) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { i -> AsyncImage(images[i], null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                Text("${pager.currentPage + 1}/${images.size}", color = Color.White, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        Column(Modifier.padding(16.dp)) {
            Text(kit.title, color = Color(0xFF050505), style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("Rs " + (p.myPrice?.let { Money.format(it, withSymbol = false) } ?: "—"), color = Color(0xFF050505), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Outlined.LocationOn, null, tint = Color(0xFF65676B), modifier = Modifier.size(14.dp))
                Text(" Listed in ${kit.location}", color = Color(0xFF65676B), style = MaterialTheme.typography.labelMedium)
            }
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1877F2)).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Message", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE4E6EB)).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text("Save", color = Color(0xFF050505), style = MaterialTheme.typography.labelLarge)
                }
            }
            Gap(12.dp)
            Text("Details", color = Color(0xFF050505), style = MaterialTheme.typography.titleSmall)
            PreviewRow("Condition", kit.condition)
            if (kit.brand.isNotBlank()) PreviewRow("Brand", kit.brand)
            PreviewRow("Category", kit.category)
            Gap(6.dp)
            Text(kit.description, color = Color(0xFF050505), style = MaterialTheme.typography.bodySmall, maxLines = 12, overflow = TextOverflow.Ellipsis)
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color(0xFFE4E6EB))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text(s.businessName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(s.businessName, color = Color(0xFF050505), style = MaterialTheme.typography.labelLarge)
                    Text("Seller details", color = Color(0xFF65676B), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    // ---- Publish tools ----
    Button(onClick = {
        saving = true
        scope.launch {
            val n = exportForMarketplace(app, p) { _, _ -> }
            saving = false
            val fields = listOf("Title" to kit.title, "Price" to kit.price, "Category" to kit.category, "Condition" to kit.condition,
                "Brand" to kit.brand, "Location" to kit.location, "Description" to kit.description)
            if (PublishBubbleService.canDraw(ctx)) {
                PublishBubbleService.start(ctx, fields)
                ctx.toast(tr0(s.uiLanguage, "$n photos saved. Use the floating button in Facebook to copy fields.", "$n photos save. Facebook mein floating button se fields copy karein."))
            } else {
                ctx.copy("Title", kit.title)
            }
            ctx.openExternal("https://www.facebook.com/marketplace/create/item")
        }
    }, enabled = !saving, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        if (saving) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
        else { Icon(Icons.Outlined.RocketLaunch, null); Spacer(Modifier.width(8.dp)); Text(tr("Publish on Facebook", "Facebook par lagao"), fontWeight = FontWeight.Bold) }
    }
    if (!PublishBubbleService.canDraw(ctx)) {
        SCard(padding = 12.dp) {
            Text(tr("Turn on the Publish Assistant", "Publish Assistant ON karein"), style = MaterialTheme.typography.titleSmall)
            Text(tr("A small floating button over Facebook with one-tap copy for every field. Allow \"Display over other apps\" once.",
                "Facebook ke upar chhota floating button — har field ek tap mein copy. Ek dafa \"Display over other apps\" allow karein."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { ctx.startActivity(PublishBubbleService.permissionIntent(ctx)) }) { Text(tr("Allow", "Allow karein")) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { ctx.copy("Listing", kit.allText()) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Copy all", "Sab copy"))
        }
        OutlinedButton(onClick = {
            scope.launch { exportForMarketplace(app, p) { _, _ -> }; ctx.toast("Photos → Pictures/SaleOne/${p.sku}") }
        }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Save photos", "Photos save"))
        }
    }
    Button(onClick = {
        scope.launch {
            app.repo.setStatus(p.id, ProductStatus.LISTED)
            ctx.toast(tr0(s.uiLanguage, "Listing is live", "Listing live ho gayi"))
            nav.popBackStack(); nav.navigate(Routes.product(p.id))
        }
    }, modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Positive, contentColor = Color.White)) {
        Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(8.dp)); Text(tr("I posted it — mark Live", "Post ho gayi — Live mark karo"), fontWeight = FontWeight.SemiBold)
    }
    TextButton(onClick = { nav.popBackStack() }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Save as Ready and close", "Ready save karke band karein"))
    }
}

@Composable
private fun PreviewRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, color = Color(0xFF65676B), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(90.dp))
        Text(v, color = Color(0xFF050505), style = MaterialTheme.typography.bodySmall)
    }
}

@Suppress("unused")
private fun iconRef(): ImageVector = Icons.Outlined.Check
