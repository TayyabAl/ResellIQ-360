package com.saleone.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saleone.R

@Immutable
data class SaleTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val dark: Boolean,
    val primary: Color,
    val accent: Color,
    val heroStart: Color,
    val background: Color,
    val surface: Color,
    val card: Color,
    val outline: Color,
    val onBg: Color,
    val muted: Color,
    val premium: Boolean = false,
    /** Thin premium accent lines (gold). */
    val line: Color = Color(0xFFC9A227)
) {
    /** Hero / header gradient: deep start → primary → accent. */
    val gradient: List<Color> get() = listOf(heroStart, primary, accent)
    val accentArgb: Int get() = primary.toArgb()
    /** Text colour on the hero gradient. */
    val onGradient: Color get() = if (id == "midnight_gold") Color(0xFF111111) else Color.White
}

val Positive = Color(0xFF16A34A)
val Negative = Color(0xFFE11D48)
val Warning = Color(0xFFF59E0B)
val Gold = Color(0xFFF5C04A)

object Themes {
    val all = listOf(
        SaleTheme("royal_blue", "Premium White", "White • royal blue • gold lines", false,
            primary = Color(0xFF1146E0), accent = Color(0xFF2F6BFF), heroStart = Color(0xFF071F73),
            background = Color(0xFFF6F7FB), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFE7E9F0), onBg = Color(0xFF0B1324), muted = Color(0xFF5F6779), premium = true,
            line = Color(0xFFC9A227)),
        SaleTheme("sapphire_night", "Dark Navy", "Navy dark • premium", true,
            primary = Color(0xFF3B82F6), accent = Color(0xFF38BDF8), heroStart = Color(0xFF0A1A4F),
            background = Color(0xFF050A1C), surface = Color(0xFF0A1230), card = Color(0xFF0F1A40),
            outline = Color(0xFF1E2B57), onBg = Color(0xFFEAF0FF), muted = Color(0xFF8FA0C8), premium = true),
        SaleTheme("black_gold", "Black Gold", "Luxury • premium", true,
            primary = Color(0xFFD4AF37), accent = Color(0xFFF7DC8B), heroStart = Color(0xFF1A1405),
            background = Color(0xFF070707), surface = Color(0xFF0F0F0F), card = Color(0xFF171717),
            outline = Color(0xFF2A2618), onBg = Color(0xFFF7F3E8), muted = Color(0xFFA39B86), premium = true),
        SaleTheme("platinum", "Platinum", "Executive light • premium", false,
            primary = Color(0xFF111827), accent = Color(0xFF6B7280), heroStart = Color(0xFF000000),
            background = Color(0xFFF4F4F6), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFE5E7EB), onBg = Color(0xFF0B0B0F), muted = Color(0xFF6B7280), premium = true)
    )

    fun byId(id: String): SaleTheme = all.firstOrNull { it.id == id } ?: all.first()
}

val LocalSaleTheme = staticCompositionLocalOf { Themes.all.first() }

private fun scheme(t: SaleTheme): ColorScheme {
    val onPrimary = if (t.dark && t.primary.lum() > 0.45f) Color(0xFF0B0B0B) else Color.White
    return if (t.dark) darkColorScheme(
        primary = t.primary, onPrimary = onPrimary,
        primaryContainer = t.primary.copy(alpha = 0.18f).over(t.card), onPrimaryContainer = t.onBg,
        secondary = t.accent, onSecondary = Color.Black,
        secondaryContainer = t.primary.copy(alpha = 0.28f).over(t.surface), onSecondaryContainer = t.onBg,
        tertiary = t.accent,
        background = t.background, onBackground = t.onBg,
        surface = t.surface, onSurface = t.onBg,
        surfaceVariant = t.card, onSurfaceVariant = t.muted,
        surfaceContainer = t.card, surfaceContainerHigh = t.card.lighten(0.05f), surfaceContainerHighest = t.card.lighten(0.09f),
        surfaceContainerLow = t.surface, surfaceContainerLowest = t.background,
        outline = t.outline, outlineVariant = t.outline,
        error = Negative
    ) else lightColorScheme(
        primary = t.primary, onPrimary = Color.White,
        primaryContainer = t.primary.copy(alpha = 0.10f).over(Color.White), onPrimaryContainer = t.onBg,
        secondary = t.accent, onSecondary = Color.White,
        secondaryContainer = t.primary.copy(alpha = 0.14f).over(Color.White), onSecondaryContainer = t.onBg,
        tertiary = t.accent,
        background = t.background, onBackground = t.onBg,
        surface = t.surface, onSurface = t.onBg,
        surfaceVariant = t.primary.copy(alpha = 0.05f).over(Color.White), onSurfaceVariant = t.muted,
        surfaceContainer = t.card, surfaceContainerHigh = Color(0xFFF0F2F5),
        surfaceContainerHighest = Color(0xFFE4E6EB),
        surfaceContainerLow = t.surface, surfaceContainerLowest = Color.White,
        outline = t.outline, outlineVariant = t.outline,
        error = Negative
    )
}

private fun Color.lum(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
private fun Color.lighten(f: Float): Color = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
private fun Color.over(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_medium, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_bold, FontWeight.ExtraBold)
)

private fun ts(size: Int, weight: FontWeight, spacing: Float = 0f) = TextStyle(
    fontFamily = Poppins, fontSize = size.sp, fontWeight = weight, letterSpacing = spacing.sp,
    lineHeight = (size * 1.35f).sp
)

private val AppTypography = Typography(
    displaySmall = ts(32, FontWeight.Bold, -0.5f),
    headlineLarge = ts(28, FontWeight.Bold, -0.4f),
    headlineMedium = ts(24, FontWeight.Bold, -0.3f),
    headlineSmall = ts(20, FontWeight.Bold, -0.2f),
    titleLarge = ts(18, FontWeight.SemiBold, -0.1f),
    titleMedium = ts(15, FontWeight.SemiBold),
    titleSmall = ts(13, FontWeight.SemiBold),
    bodyLarge = ts(15, FontWeight.Normal),
    bodyMedium = ts(13, FontWeight.Normal),
    bodySmall = ts(12, FontWeight.Normal),
    labelLarge = ts(13, FontWeight.Medium),
    labelMedium = ts(12, FontWeight.Medium),
    labelSmall = ts(11, FontWeight.Medium)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SaleOneTheme(themeId: String, content: @Composable () -> Unit) {
    val t = Themes.byId(themeId)
    CompositionLocalProvider(LocalSaleTheme provides t) {
        MaterialTheme(colorScheme = scheme(t), typography = AppTypography, shapes = AppShapes, content = content)
    }
}
