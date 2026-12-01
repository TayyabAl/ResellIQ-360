@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.saleone.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.saleone.R
import com.saleone.SaleOneApp
import com.saleone.core.Money
import com.saleone.domain.FlowState
import com.saleone.domain.FlowStep
import com.saleone.ui.theme.Gold
import com.saleone.ui.theme.LocalSaleTheme
import com.saleone.ui.theme.Poppins

val LocalApp = staticCompositionLocalOf<SaleOneApp> { error("App not provided") }

/** UI language: "EN" (English) or "UR" (Roman Urdu). */
val LocalLang = staticCompositionLocalOf { "EN" }

/** Picks the English or Roman Urdu text for the current UI language. */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
fun tr(en: String, ur: String): String = if (LocalLang.current == "UR") ur else en

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.copy(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    toast("$label copy ho gaya ")
}

fun Context.openExternal(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { toast("Link nahi khul saka") }
}

fun Context.shareText(text: String) {
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Share")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Standard screen. Tab screens (no back button) sit above the bottom bar, so they don't add the
 * system navigation inset again; pushed screens do.
 */
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (onBack != null) WindowInsets.navigationBars else WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = floating,
        content = content
    )
}

@Composable
fun GradientCard(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalSaleTheme.current
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(14.dp, shape, ambientColor = t.primary.copy(alpha = 0.35f), spotColor = t.primary.copy(alpha = 0.45f))
            .clip(shape)
            .background(Brush.linearGradient(t.gradient))
            .border(1.dp, Brush.linearGradient(listOf(t.line.copy(alpha = 0.9f), t.line.copy(alpha = 0.15f), t.line.copy(alpha = 0.7f))), shape)
    ) {
        // decorative glow rings
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.07f), radius = size.width * 0.55f, center = Offset(size.width * 1.02f, -size.height * 0.15f))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.32f, center = Offset(size.width * 0.05f, size.height * 1.1f))
            drawCircle(Color.White.copy(alpha = 0.10f), radius = size.width * 0.42f, center = Offset(size.width * 1.02f, -size.height * 0.15f), style = Stroke(1.5f))
        }
        Column(Modifier.fillMaxWidth().padding(padding), content = content)
    }
}

@Composable
fun SCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalSaleTheme.current
    val shape = RoundedCornerShape(14.dp)
    val base = modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (t.dark) 0.7f else 1f), shape)
    Column(
        base
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = MaterialTheme.colorScheme.primary, onClick: (() -> Unit)? = null) {
    SCard(modifier, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(LocalSaleTheme.current.line))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) { Text(text, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
}

/** Wraps chips/pills onto the next line instead of overflowing on small screens. */
@Composable
fun Wrap(modifier: Modifier = Modifier, gap: Dp = 6.dp, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable
fun Thumb(ref: String?, size: Dp = 64.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.size(size).clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (ref.isNullOrBlank()) Icon(Icons.Outlined.Inventory2, null, tint = Color(0xFFB0B8C6), modifier = Modifier.size(size / 2))
        else AsyncImage(model = ref, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    singleLine: Boolean = true, minLines: Int = 1, keyboard: KeyboardType = KeyboardType.Text, placeholder: String? = null,
    supporting: String? = null
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        )
    )
}

@Composable
fun MoneyField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, supporting: String? = null) =
    Field(value, { s -> onChange(s.filter { it.isDigit() || it == '.' }) }, label, modifier, keyboard = KeyboardType.Decimal, supporting = supporting)

@Composable
fun Dropdown(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, display: (String) -> String = { it }) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = display(selected), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(display(o)) }, onClick = { onSelect(o); expanded = false })
            }
        }
    }
}

@Composable
fun CopyRow(label: String, value: String, multiline: Boolean = false) {
    val ctx = LocalContext.current
    SCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { ctx.copy(label, value) }, enabled = value.isNotBlank()) { Text("Copy") }
        }
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, maxLines = if (multiline) 40 else 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun EmptyState(
    @Suppress("UNUSED_PARAMETER") tag: String, title: String, text: String, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null, icon: ImageVector = Icons.Outlined.Inbox
) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** Square action tile with gradient icon — used in the home quick-action grid. */
@Composable
fun ActionTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalSaleTheme.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp)
                .shadow(6.dp, RoundedCornerShape(18.dp), ambientColor = t.primary.copy(alpha = 0.3f), spotColor = t.primary.copy(alpha = 0.4f))
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(t.primary, t.accent))),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun KeyValue(k: String, v: String, valueColor: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = valueColor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.End)
    }
}

/** App logo mark (same artwork as the launcher icon). */
@Composable
fun BrandLogo(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo_mark), contentDescription = "Sale One", modifier = modifier.size(size))
}

/** "sale one" wordmark — bold lowercase, like big social apps. */
@Composable
fun Wordmark(color: Color, size: TextUnit = 26.sp, @Suppress("UNUSED_PARAMETER") accent: Color = color) {
    Text("sale one", color = color, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = size, letterSpacing = (-0.8).sp, maxLines = 1)
}

/** Facebook-style top bar: wordmark (or title) on the left, round grey icon buttons on the right. */
/** Thin premium gold line (fades at both ends). */
@Composable
fun GoldLine(modifier: Modifier = Modifier, thickness: Dp = 1.5.dp) {
    val g = LocalSaleTheme.current.line
    Box(modifier.fillMaxWidth().height(thickness).background(Brush.horizontalGradient(listOf(g.copy(alpha = 0f), g, g, g.copy(alpha = 0f)))))
}

@Composable
fun FbTopBar(title: String? = null, actions: List<Triple<ImageVector, String, () -> Unit>> = emptyList(), badgeOn: String? = null, badge: Int = 0) {
    Column { FbTopBarRow(title, actions, badgeOn, badge); GoldLine() }
}

@Composable
private fun FbTopBarRow(title: String?, actions: List<Triple<ImageVector, String, () -> Unit>>, badgeOn: String?, badge: Int) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding().padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (title == null) Wordmark(MaterialTheme.colorScheme.primary)
            else Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions.forEach { (icon, label, onClick) ->
            Box(
                Modifier.padding(start = 8.dp).size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                if (badgeOn == label && badge > 0) Box(
                    Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape).background(Color(0xFFE41E3F)),
                    contentAlignment = Alignment.Center
                ) { Text(if (badge > 9) "9+" else "$badge", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Animated money counter for the wow factor on dashboards. */
@Composable
fun AnimatedMoney(paisa: Long, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val v by animateFloatAsState(paisa.toFloat(), tween(900, easing = FastOutSlowInEasing), label = "money")
    Text(Money.format((v / 100f).toLong() * 100), style = style, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
}

/** Horizontal 6-step framework tracker. The next step gently pulses. */
@Composable
fun FlowStepper(state: FlowState, modifier: Modifier = Modifier, compact: Boolean = false, onStep: ((FlowStep) -> Unit)? = null) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.15f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "p")
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        FlowStep.values().forEachIndexed { i, step ->
            val done = step in state.done
            val isNext = state.next == step
            Column(
                Modifier.weight(1f).then(if (onStep != null) Modifier.clickable { onStep(step) } else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.fillMaxWidth().height(if (compact) 26.dp else 32.dp), contentAlignment = Alignment.Center) {
                    // connector line
                    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                        val half = size.width / 2
                        if (i > 0) drawLine(if (done) primary else outline, Offset(0f, 0f), Offset(half, 0f), 4f)
                        if (i < FlowStep.values().size - 1) drawLine(if (FlowStep.values()[i + 1] in state.done) primary else outline, Offset(half, 0f), Offset(size.width, 0f), 4f)
                    }
                    val d = if (compact) 22.dp else 28.dp
                    Box(
                        Modifier.size(d).scale(if (isNext) pulse else 1f).clip(CircleShape)
                            .background(if (done) primary else MaterialTheme.colorScheme.surfaceContainer)
                            .border(2.dp, if (done || isNext) primary else outline, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (done) "" else "${step.no}", color = if (done) MaterialTheme.colorScheme.onPrimary else if (isNext) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Text(step.title, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = if (done || isNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
@androidx.compose.runtime.ReadOnlyComposable
fun stepHint(step: FlowStep): String = tr(step.hintEn, step.hint)

fun money(p: Long?): String = Money.format(p)

fun parseMoney(text: String): Long? = Money.parseToPaisa(text)

@Composable
fun Gap(h: Dp = 10.dp) = Spacer(Modifier.height(h))

@Composable
fun WGap(w: Dp = 10.dp) = Spacer(Modifier.width(w))
