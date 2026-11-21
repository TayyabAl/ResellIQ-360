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

private val BrandGradient = listOf(Color(0xFF0A1A4F), Color(0xFF1D4ED8), Color(0xFF38BDF8))

// ======================================================================= Splash
@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val logoScale = remember { Animatable(0.55f) }
    val logoAlpha = remember { Animatable(0f) }
    val textShift = remember { Animatable(40f) }
    val all = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(450)) }
        launch { logoScale.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) }
        delay(250)
        textShift.animateTo(0f, tween(550, easing = FastOutSlowInEasing))
        delay(650)
        all.animateTo(0f, tween(380))
        onDone()
    }
    Box(
        Modifier.fillMaxSize().alpha(all.value).background(Brush.linearGradient(BrandGradient)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.75f, center = Offset(size.width * 0.9f, size.height * 0.1f))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.5f, center = Offset(0f, size.height * 0.95f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandLogo(116.dp, Modifier.scale(logoScale.value).alpha(logoAlpha.value))
            Spacer(Modifier.height(22.dp))
            Column(
                Modifier.graphicsLayer { translationY = textShift.value; alpha = 1f - textShift.value / 40f },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Wordmark(Color.White, size = 34.sp)
                Spacer(Modifier.height(6.dp))
                Text("Source • Price • List • Sell", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(
            "by Tayyab Business Intelligence", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp)
        )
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
                        Text("Aap ka poora reselling business — ek app mein.", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("Sale wale products dhoondo, sahi COD price lagao, FB Marketplace par list karo, orders aur paisa track karo.",
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    }
                    SectionTitle("Sale One framework — 6 steps")
                    FlowStep.values().forEach { st -> StepRow(st) }
                }
                1 -> {
                    StepHeader("🏪", "Aap ka business", "Ye listing, catalogue aur customer messages mein aayega.")
                    Field(biz, { biz = it }, "Business / page name", placeholder = "e.g. Tayyab Deals")
                    Field(phone, { phone = it }, "WhatsApp number", keyboard = androidx.compose.ui.text.input.KeyboardType.Phone, placeholder = "03xx xxxxxxx")
                    Field(city, { city = it }, "City (Marketplace location)")
                }
                2 -> {
                    StepHeader("💰", "Pricing basics", "In se har product ki COD price automatically calculate hogi. Baad mein Settings se badal sakte hain.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneyField(delivery, { delivery = it }, "Delivery cost (Rs)", Modifier.weight(1f))
                        MoneyField(cod, { cod = it }, "COD fee %", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneyField(minProfit, { minProfit = it }, "Min profit (Rs)", Modifier.weight(1f))
                        MoneyField(margin, { margin = it }, "Target margin %", Modifier.weight(1f))
                    }
                    SCard {
                        Text("Misaal", style = MaterialTheme.typography.titleSmall)
                        Text("Source Rs 20,000 + delivery + COD fee + return risk → app aap ko Competitive, Recommended aur Premium price batayegi (jaise Rs 24,399).",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    StepHeader("🎨", "Apna look chunein", "Blue & white default hai. Premium themes bhi try karein.")
                    ThemePicker(settings.theme) { id -> app.settings.update { it.copy(theme = id) } }
                }
            }
            Gap(12.dp)
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Back") }
            Button(onClick = { if (step < total - 1) step++ else finish() }, modifier = Modifier.weight(if (step > 0) 1.6f else 1f).height(52.dp)) {
                Text(if (step < total - 1) "Next →" else "Shuru karein 🚀", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun StepHeader(emoji: String, title: String, sub: String) {
    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 26.sp)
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
                Text("${st.emoji}  ${st.title}", style = MaterialTheme.typography.titleSmall)
                Text(st.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Text(if (sel) "✓ Active" else t.tagline, color = if (sel) t.primary else t.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ======================================================================= Help & Guide
private data class Guide(val emoji: String, val title: String, val steps: List<String>)

private val guides = listOf(
    Guide("🔎", "Step 1 — Source: product add karna", listOf(
        "Home → \"Link se\" dabayein, ya Chrome/Daraz app mein product kholein → Share → Sale One.",
        "Link paste karke \"Details lao\" — title, price, images khud aa jayengi.",
        "Daraz jaisi sites ke liye \"Browser mein\" kholein, product page par \"📥 Product import\" dabayein.",
        "Har product ko SKU milta hai (SO-0001) — isi se price track hoti hai.",
        "Compare tab mein doosri sites ke source bhi add karein — sab se sasta khud highlight hoga."
    )),
    Guide("💰", "Step 2 — Price: COD profit ke sath", listOf(
        "Product → Pricing tab. Cost, delivery, packing, COD fee aur return risk jor kar 3 prices milti hain.",
        "Competitive = jaldi bikne wali, Recommended = best, Premium = zyada margin.",
        "Compare tab mein FB Marketplace ki market price likhein — Competitive us se thora kam aayegi.",
        "\"Lagao\" dabayein — price set ho jayegi aur loss alert isi ke hisaab se chalega."
    )),
    Guide("🖼", "Step 3 — Images: clean & professional", listOf(
        "Images tab → kisi image ko select karke \"✂ Edit studio\" kholein.",
        "Crop: Free, 1:1, 4:5 ya 16:9 — kone kheench kar frame set karein.",
        "AI Background remover: product ko alag karke white, grey ya brand background lagata hai (pehli dafa model download hota hai).",
        "\"Clean image dhoondo\" se brand ki official images lein — browser mein image par lamba daba kar add karein.",
        "Price card, collage aur apna watermark bhi yahin se."
    )),
    Guide("📣", "Step 4 — List: FB Marketplace", listOf(
        "FB Kit tab → \"Images gallery mein save\" (Pictures/SaleOne/SKU).",
        "Title, price, description, tags — har ek ke sath Copy button.",
        "\"Marketplace ↗\" se Facebook khulega — paste karein, gallery se images lagayein.",
        "Wapas aa kar \"Listed mark karo\" — listing ki age track hogi aur purani hone par alert aayega."
    )),
    Guide("📦", "Step 5 — Sell: order handle karna", listOf(
        "Orders → + Order, ya product se \"+ Order\". Cost aur price khud aa jati hai.",
        "Customer ka naam, phone, address — WhatsApp button se seedha message.",
        "Status: Pending → Source se order → Dispatched → Delivered / Returned.",
        "Courier aur tracking number save karein."
    )),
    Guide("💵", "Step 6 — COD: paisa aur profit", listOf(
        "Delivered hone par COD \"Courier ke paas\" dikhega — paisa milne par \"Mil gaya\" karein.",
        "Home par is mahine ka asal profit aur COD pending nazar aata hai.",
        "Return par total nuksan likhein — profit mein minus hoga."
    )),
    Guide("🔔", "Price alerts (MIUI / Redmi zaroor parhein)", listOf(
        "Source link wale har product ki price app khud 3/6/12/24 ghante baad check karti hai.",
        "Price upar/neeche, stock khatam, loss risk aur purani listing par notification aati hai.",
        "Redmi par: Settings → Price watch → Battery = No restrictions aur Autostart = ON.",
        "Japan Electronics / Bismillah (Shopify) ki price exact milti hai; kuch sites block karti hain — wahan manual update karein."
    )),
    Guide("🔥", "Trend Radar & Deals", listOf(
        "Radar → Deal Scanner: store ke saare products scan karke sab se zyada discount upar.",
        "Daraz: keyword likhein (air fryer) — \"sold\" count se pata chalta hai kya bik raha hai.",
        "⭐ Idea save karein — Idea board score deta hai (discount + sales + kitni sites par)."
    )),
    Guide("📒", "Customer catalogue", listOf(
        "More → Catalogue → products select karein → PDF ya image cards.",
        "Catalogue mein sirf aap ki price aur contact hota hai — source/cost kabhi nahi."
    ))
)

@Composable
fun HelpScreen(nav: NavHostController) {
    var open by rememberSaveable { mutableIntStateOf(0) }
    Screen(title = "Help & Guide", subtitle = "Step-by-step Sale One framework", onBack = { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                GradientCard(padding = 16.dp) {
                    Text("Sale One kaise kaam karta hai", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("Har product 6 steps se guzarta hai: Source → Price → Images → List → Sell → COD. Product page par upar tracker dikhata hai ke agla step kya hai.",
                        color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            guides.forEachIndexed { i, g ->
                item(key = "g$i") {
                    SCard(onClick = { open = if (open == i) -1 else i }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.emoji, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(g.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(if (open == i) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        AnimatedVisibility(open == i, enter = expandVertically(), exit = shrinkVertically()) {
                            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                g.steps.forEachIndexed { n, t ->
                                    Row {
                                        Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                            Text("${n + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { nav.navigate(Routes.ONBOARD) }, modifier = Modifier.weight(1f)) { Text("Setup dobara") }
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
                Text("Prepared by Tayyab Shoukat", style = MaterialTheme.typography.titleSmall)
                Text("Business Intelligence • E-commerce • Supply chain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { ctx.openExternal("https://www.linkedin.com/in/tayyabshoukat1/") }, modifier = Modifier.fillMaxWidth()) { Text("LinkedIn par connect karein ↗") }
            }
            SCard {
                Text("Sale One mein", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "🔎 Kisi bhi website se product import + SKU",
                    "📊 Multi-site price comparison & history",
                    "💰 COD pricing engine (break-even, 3 strategies)",
                    "🔔 Automatic price-change & loss alerts",
                    "🖼 Image studio: crop, AI background remover",
                    "📣 FB Marketplace listing kit",
                    "🔥 Deal scanner & trend radar",
                    "📒 Customer catalogue PDF",
                    "📦 Orders, courier & COD tracking"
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
