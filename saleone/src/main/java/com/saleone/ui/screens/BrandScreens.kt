package com.saleone.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.navigation.NavHostController
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import com.saleone.BuildConfig
import com.saleone.core.Money
import com.saleone.domain.FlowStep
import com.saleone.ui.BrandLogo
import com.saleone.ui.Field
import com.saleone.ui.Gap
import com.saleone.ui.GradientCard
import com.saleone.ui.LocalApp
import com.saleone.ui.MoneyField
import com.saleone.ui.Routes
import com.saleone.ui.SCard
import com.saleone.ui.Screen
import com.saleone.ui.SectionTitle
import com.saleone.ui.Wordmark
import com.saleone.ui.openExternal
import com.saleone.ui.parseMoney
import com.saleone.ui.theme.Gold
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Themes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BrandGradient = listOf(Color(0xFF0A2C9E), Color(0xFF1146E0), Color(0xFF3D7BFF))

// ======================================================================= Splash
@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val logoScale = remember { Animatable(0.4f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoTilt = remember { Animatable(-18f) }
    val textShift = remember { Animatable(40f) }
    val tagline = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    val all = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(600)) }
        launch { logoTilt.animateTo(0f, tween(1100, easing = FastOutSlowInEasing)) }
        launch { bar.animateTo(1f, tween(3200, easing = FastOutSlowInEasing)) }
        logoScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 120f))
        textShift.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        tagline.animateTo(1f, tween(900))
        delay(1300)
        all.animateTo(0f, tween(500))
        onDone()
    }
    val taglineText = "Source • Price • List • Sell • Profit"
    Box(
        Modifier.fillMaxSize().alpha(all.value).background(Brush.linearGradient(BrandGradient))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {},
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.75f, center = Offset(size.width * 0.9f, size.height * 0.1f))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.5f, center = Offset(0f, size.height * 0.95f))
            drawCircle(Color.White.copy(alpha = 0.08f), radius = size.width * 0.36f * logoScale.value, center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.48f * logoScale.value, center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandLogo(124.dp, Modifier.graphicsLayer {
                scaleX = logoScale.value; scaleY = logoScale.value; rotationZ = logoTilt.value; alpha = logoAlpha.value
            })
            Spacer(Modifier.height(24.dp))
            Column(
                Modifier.graphicsLayer { translationY = textShift.value; alpha = 1f - textShift.value / 40f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Wordmark(Color.White, size = 36.sp)
                Spacer(Modifier.height(8.dp))
                Text(taglineText.take((taglineText.length * tagline.value).toInt()), color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.height(20.dp))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.width(140.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(bar.value).height(3.dp).clip(CircleShape).background(Gold))
            }
            Spacer(Modifier.height(12.dp))
            Text("by Tayyab Business Intelligence", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ======================================================================= Onboarding
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val app = LocalApp.current
    val s = app.settings.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var biz by rememberSaveable { mutableStateOf(if (s.businessName == "Sale One") "" else s.businessName) }
    var phone by rememberSaveable { mutableStateOf(s.phone) }
    var city by rememberSaveable { mutableStateOf(s.city) }
    var delivery by rememberSaveable { mutableStateOf(Money.toEditText(s.deliveryCost)) }
    var cod by rememberSaveable { mutableStateOf(Money.bpToEditText(s.codFeeBp)) }
    var minProfit by rememberSaveable { mutableStateOf(Money.toEditText(s.minProfit)) }
    var margin by rememberSaveable { mutableStateOf(Money.bpToEditText(s.targetMarginBp)) }
    val settings by app.settings.state.collectAsState()
    val total = 4

    fun finish() {
        app.settings.update {
            it.copy(
                onboarded = true, businessName = biz.trim().ifBlank { "Sale One" }, phone = phone.trim(), city = city.trim().ifBlank { it.city },
                deliveryCost = parseMoney(delivery) ?: it.deliveryCost, codFeeBp = Money.parsePercentToBp(cod) ?: it.codFeeBp,
                minProfit = parseMoney(minProfit) ?: it.minProfit, targetMarginBp = Money.parsePercentToBp(margin) ?: it.targetMarginBp
            )
        }
        onFinish()
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // progress dots
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Step ${step + 1} / $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            repeat(total) { i ->
                Box(
                    Modifier.padding(start = 6.dp).height(8.dp).width(if (i == step) 26.dp else 8.dp).clip(CircleShape)
                        .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                )
            }
            TextButton(onClick = { finish() }) { Text("Skip") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (step) {
                0 -> {
                    GradientCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandLogo(56.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Wordmark(Color.White, size = 26.sp)
                                Text("by Tayyab Business Intelligence", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(com.saleone.ui.tr("Your complete reselling business — in one app.", "Aap ka poora reselling business — ek app mein."), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(com.saleone.ui.tr("Find sale products, set the right COD price, list on FB Marketplace, close leads, track orders and profit.",
                            "Sale wale products dhoondo, sahi COD price lagao, FB Marketplace par list karo, leads close karo, orders aur profit track karo."),
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    }
                    SectionTitle("Language / Zaban")
                    com.saleone.ui.Wrap(gap = 8.dp) {
                        androidx.compose.material3.FilterChip(selected = settings.uiLanguage == "EN", onClick = { app.settings.update { it.copy(uiLanguage = "EN") } }, label = { Text("English") })
                        androidx.compose.material3.FilterChip(selected = settings.uiLanguage == "UR", onClick = { app.settings.update { it.copy(uiLanguage = "UR") } }, label = { Text("Roman Urdu") })
                    }
                    SectionTitle(com.saleone.ui.tr("The Sale One framework — 6 steps", "Sale One framework — 6 steps"))
                    FlowStep.values().forEach { st -> StepRow(st) }
                }
                1 -> {
                    StepHeader(androidx.compose.material.icons.Icons.Outlined.Storefront, com.saleone.ui.tr("Your business", "Aap ka business"), com.saleone.ui.tr("Used in listings, posters, catalogue and replies.", "Ye listing, poster, catalogue aur replies mein aayega."))
                    Field(biz, { biz = it }, "Business / page name", placeholder = "e.g. Tayyab Deals")
                    Field(phone, { phone = it }, "WhatsApp number", keyboard = androidx.compose.ui.text.input.KeyboardType.Phone, placeholder = "03xx xxxxxxx")
                    Field(city, { city = it }, "City (Marketplace location)")
                }
                2 -> {
                    StepHeader(androidx.compose.material.icons.Icons.Outlined.Payments, "Pricing basics", com.saleone.ui.tr("Every product's COD price is calculated from these. Change anytime in Settings.", "In se har product ki COD price calculate hogi. Baad mein Settings se badal sakte hain."))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneyField(delivery, { delivery = it }, "Delivery cost (Rs)", Modifier.weight(1f))
                        MoneyField(cod, { cod = it }, "COD fee %", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneyField(minProfit, { minProfit = it }, "Min profit (Rs)", Modifier.weight(1f))
                        MoneyField(margin, { margin = it }, "Target margin %", Modifier.weight(1f))
                    }
                    SCard {
                        Text(com.saleone.ui.tr("Example", "Misaal"), style = MaterialTheme.typography.titleSmall)
                        Text(com.saleone.ui.tr("Source Rs 20,000 + delivery + COD fee + return risk → Competitive, Recommended and Premium prices (e.g. Rs 24,399).",
                            "Source Rs 20,000 + delivery + COD fee + return risk → app Competitive, Recommended aur Premium price batayegi (jaise Rs 24,399)."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    StepHeader(androidx.compose.material.icons.Icons.Outlined.Palette, com.saleone.ui.tr("Choose your look", "Apna look chunein"), com.saleone.ui.tr("Blue & white is the default. Try the premium themes too.", "Blue & white default hai. Premium themes bhi try karein."))
                    ThemePicker(settings.theme) { id -> app.settings.update { it.copy(theme = id) } }
                }
            }
            Gap(12.dp)
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Back") }
            Button(onClick = { if (step < total - 1) step++ else finish() }, modifier = Modifier.weight(if (step > 0) 1.6f else 1f).height(52.dp)) {
                Text(if (step < total - 1) "Next →" else com.saleone.ui.tr("Get started ", "Shuru karein "), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun StepHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String) {
    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {

            androidx.compose.material3.Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StepRow(st: FlowStep) {
    SCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text("${st.no}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(st.title, style = MaterialTheme.typography.titleSmall)
                Text(com.saleone.ui.stepHint(st), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Theme gallery with live mini-previews. */
@Composable
fun ThemePicker(selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Themes.all.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { t ->
                    val sel = t.id == selected
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(t.background)
                            .border(if (sel) 3.dp else 1.dp, if (sel) t.primary else t.outline, shape)
                            .clickable { onPick(t.id) }.padding(10.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(t.gradient))) {
                            if (t.premium) Text("PREMIUM", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(5.dp)).background(t.card).border(1.dp, t.outline, RoundedCornerShape(5.dp)))
                            Box(Modifier.size(16.dp).clip(CircleShape).background(t.primary))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(t.name, color = t.onBg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(if (sel) "Active" else t.tagline, color = if (sel) t.primary else t.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ======================================================================= Help & Guide
private data class Guide(val icon: androidx.compose.ui.graphics.vector.ImageVector, val en: String, val ur: String, val steps: List<Pair<String, String>>)

private val guides = listOf(
    Guide(androidx.compose.material.icons.Icons.Outlined.Search, "Step 1 — Source: add a product", "Step 1 — Source: product add karna", listOf(
        "Home → \"Link se\", or in Chrome / Daraz app tap Share → Sale One." to "Home → \"Link se\", ya Chrome / Daraz app mein Share → Sale One.",
        "Paste the link and tap \"Details lao\" — title, price and images fill in automatically." to "Link paste karke \"Details lao\" — title, price, images khud aa jayengi.",
        "For Daraz-type sites open the in-app browser and tap \"Product import\" on the product page." to "Daraz jaisi sites ke liye browser kholein aur product page par \"Product import\" dabayein.",
        "Every product gets a SKU (SO-0001) — prices are tracked with it." to "Har product ko SKU milta hai (SO-0001) — isi se price track hoti hai.",
        "Add more suppliers in the Compare tab — the cheapest is highlighted." to "Compare tab mein mazeed suppliers add karein — sab se sasta highlight hoga."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.Payments, "Step 2 — Price with COD profit", "Step 2 — COD profit ke sath price", listOf(
        "Pricing tab adds cost, delivery, packing, COD fee and return risk." to "Pricing tab cost, delivery, packing, COD fee aur return risk jorta hai.",
        "You get 3 prices: Competitive (fast sale), Recommended (best), Premium (more margin)." to "3 prices milti hain: Competitive (jaldi sale), Recommended (best), Premium (zyada margin).",
        "Enter the FB market price in Compare — Competitive will undercut it." to "Compare mein FB market price likhein — Competitive us se thora kam hogi.",
        "Tap \"Lagao\" — loss alerts now watch this price." to "\"Lagao\" dabayein — loss alerts isi price ko dekhenge."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.Image, "Step 3 — Images that sell", "Step 3 — Bechne wali images", listOf(
        "Images tab → Edit studio." to "Images tab → Edit studio.",
        "Crop: drag corners or edges, choose 1:1 / 4:5 / 16:9, or Auto-trim." to "Crop: kone ya kinare kheenchein, 1:1 / 4:5 / 16:9 chunein, ya Auto-trim.",
        "AI Background: cut the product out and place it in Red Studio, Royal Blue, Black Gold… with floor reflection." to "AI Background: product alag karke Red Studio, Royal Blue, Black Gold… scene mein, floor reflection ke sath.",
        "Sale Poster: your business name, badge and your own WAS / NOW price." to "Sale Poster: aap ka naam, badge aur aap ki apni WAS / NOW price.",
        "Everything is saved in More → Gallery and your phone gallery." to "Sab kuch More → Gallery aur phone gallery mein save hota hai."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.Campaign, "Step 4 — List on Marketplace", "Step 4 — Marketplace par listing", listOf(
        "FB Kit follows the exact FB form order: Photos → Category → Condition → Brand → Title → Price → Location → Description." to "FB Kit bilkul FB form ki tarteeb mein hai: Photos → Category → Condition → Brand → Title → Price → Location → Description.",
        "Save photos to gallery, tap \"Open FB\", paste each field." to "Photos gallery mein save karein, \"Open FB\" dabayein, har field paste karein.",
        "Choose \"List as In Stock\" for items you can re-order." to "Jo item dobara mangwa sakte hain us ke liye \"List as In Stock\".",
        "Come back and tap \"Mark as listed\" — listing age is tracked." to "Wapas aa kar \"Mark as listed\" — listing ki age track hogi."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.PersonSearch, "Step 5 — Sell: leads → orders", "Step 5 — Sell: leads → orders", listOf(
        "Sales → Leads: add every buyer who messages you." to "Sales → Leads: har message karne wala buyer add karein.",
        "Use Replies for instant answers (Roman Urdu / English), copy or send on WhatsApp." to "Replies se foran jawab (Roman Urdu / English), copy ya WhatsApp par bhejein.",
        "Set a follow-up — the app reminds you so no buyer is forgotten." to "Follow-up set karein — app yaad dilayegi, koi buyer nahi bhoolega.",
        "Tap \"→ Order\" to convert a lead; price and cost fill in automatically." to "\"→ Order\" se lead order ban jati hai; price aur cost khud aa jati hai."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.AccountBalanceWallet, "Step 6 — COD & profit", "Step 6 — COD aur profit", listOf(
        "Dispatched → Delivered; mark COD \"Received\" when the courier pays you." to "Dispatched → Delivered; courier paisa de to COD \"Mil gaya\".",
        "Sales → Profit shows your monthly goal, weekly chart and top products." to "Sales → Profit mein mahana target, weekly chart aur top products.",
        "Returns: enter the total loss — profit stays honest." to "Return par total nuksan likhein — profit sahi rahega."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.NotificationsActive, "Price alerts (Redmi / MIUI)", "Price alerts (Redmi / MIUI)", listOf(
        "Prices of linked sources are checked every 3/6/12/24 hours." to "Link wale sources ki price har 3/6/12/24 ghante check hoti hai.",
        "You get alerts for price up/down, out of stock, loss risk and old listings." to "Price upar/neeche, stock khatam, loss risk aur purani listing par alert.",
        "On Redmi: Settings → Price watch → Battery = No restrictions, Autostart = ON." to "Redmi par: Settings → Price watch → Battery = No restrictions, Autostart = ON."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.Storefront, "Supplier database", "Supplier database", listOf(
        "More → Supplier database: save every website / wholesaler with URL, phone, city, notes, rating." to "More → Supplier database: har website / wholesaler URL, phone, city, notes, rating ke sath.",
        "\"Auto-detect\" finds Shopify stores — they get exact price alerts and the Deal Scanner." to "\"Auto-detect\" Shopify stores pehchanta hai — exact price alerts aur Deal Scanner.",
        "In the browser tap ＋ to save the current website as a supplier." to "Browser mein ＋ daba kar current website supplier ban jati hai."
    )),
    Guide(androidx.compose.material.icons.Icons.Outlined.LocalFireDepartment, "Trend Radar & deals", "Trend Radar aur deals", listOf(
        "Deal Scanner lists the biggest discounts of a store." to "Deal Scanner store ke sab se bare discounts dikhata hai.",
        "Daraz keyword search shows \"sold\" counts — what is really selling." to "Daraz keyword search \"sold\" count dikhata hai — kya waqai bik raha hai.",
        "Save ideas — the Idea board scores them." to "Ideas save karein — Idea board score deta hai."
    ))
)

@Composable
fun HelpScreen(nav: NavHostController) {
    var open by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf("BOTH") }
    Screen(title = "Help & Guide", subtitle = "English • Roman Urdu", onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                GradientCard(padding = 16.dp) {
                    Text("How Sale One works", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("Every product moves through 6 steps: Source → Price → Images → List → Sell → COD.", color = Color.White.copy(alpha = 0.95f), style = MaterialTheme.typography.bodyMedium)
                    if (mode != "EN") Text("Har product 6 steps se guzarta hai. Product page par tracker agla step batata hai.", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                com.saleone.ui.Wrap(gap = 8.dp) {
                    listOf("BOTH" to "English + Roman Urdu", "EN" to "English", "UR" to "Roman Urdu").forEach { (k, l) ->
                        androidx.compose.material3.FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(l) })
                    }
                }
            }
            guides.forEachIndexed { i, g ->
                item(key = "g$i") {
                    SCard(onClick = { open = if (open == i) -1 else i }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(g.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (mode == "UR") g.ur else g.en, style = MaterialTheme.typography.titleSmall)
                                if (mode == "BOTH" && g.ur != g.en) Text(g.ur, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (open == i) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        AnimatedVisibility(open == i, enter = expandVertically(), exit = shrinkVertically()) {
                            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                g.steps.forEachIndexed { n, (en, ur) ->
                                    Row {
                                        Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                            Text("${n + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            if (mode != "UR") Text(en, style = MaterialTheme.typography.bodyMedium)
                                            if (mode != "EN") Text(ur, style = if (mode == "UR") MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                                                color = if (mode == "UR") MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { nav.navigate(Routes.ONBOARD) }, modifier = Modifier.weight(1f)) { Text("Setup again") }
                    OutlinedButton(onClick = { nav.navigate(Routes.ABOUT) }, modifier = Modifier.weight(1f)) { Text("About") }
                }
            }
        }
    }
}

// ======================================================================= About
@Composable
fun AboutScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val t = LocalSaleTheme.current
    Screen(title = "About", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(BrandGradient)).padding(vertical = 30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BrandLogo(92.dp)
                    Spacer(Modifier.height(14.dp))
                    Wordmark(Color.White, size = 30.sp)
                    Text("Version ${BuildConfig.VERSION_NAME}", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
            }
            SCard {
                Text("A product of", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Tayyab Business Intelligence", style = MaterialTheme.typography.headlineSmall, color = t.primary)
                Spacer(Modifier.height(6.dp))
                Text("Retail aur e-commerce ke liye data-driven tools: sales targets, competitor intelligence, pricing aur reselling automation — Pakistan ki market ke hisaab se.",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text("Prepared by Tayyab Shoukat | Business Intelligence", style = MaterialTheme.typography.titleSmall)
                Text("Business Intelligence • E-commerce • Supply chain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { ctx.openExternal("https://www.linkedin.com/in/tayyabshoukat1/") }, modifier = Modifier.fillMaxWidth()) { Text("LinkedIn par connect karein ↗") }
            }
            SCard {
                Text("Sale One mein", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "Kisi bhi website se product import + SKU",
                    "Multi-site price comparison & history",
                    "COD pricing engine (break-even, 3 strategies)",
                    "Automatic price-change & loss alerts",
                    "Image studio: crop, AI background remover",
                    "FB Marketplace listing kit",
                    "Deal scanner & trend radar",
                    "Customer catalogue PDF",
                    "Orders, courier & COD tracking"
                ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
            }
            SCard {
                Text("Privacy", style = MaterialTheme.typography.titleSmall)
                Text("Aap ka saara data sirf aap ke phone par rehta hai. App kisi website ka login, captcha ya security bypass nahi karti.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("© Tayyab Business Intelligence", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Gap(20.dp)
        }
    }
}
