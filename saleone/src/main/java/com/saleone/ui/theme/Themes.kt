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
    val premium: Boolean = false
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
        // ---- Blue & White (default) ----
        SaleTheme("royal_blue", "Royal Blue", "Blue & white • default", false,
            primary = Color(0xFF1D4ED8), accent = Color(0xFF38BDF8), heroStart = Color(0xFF0A1A4F),
            background = Color(0xFFF3F6FC), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFE1E7F2), onBg = Color(0xFF0B1530), muted = Color(0xFF64748B)),
        SaleTheme("ocean_white", "Ocean White", "Light sky blue", false,
            primary = Color(0xFF0284C7), accent = Color(0xFF22D3EE), heroStart = Color(0xFF083344),
            background = Color(0xFFF2F8FC), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFDCEAF3), onBg = Color(0xFF082F49), muted = Color(0xFF5B7083)),
        SaleTheme("sapphire_night", "Sapphire Night", "Navy dark • premium", true,
            primary = Color(0xFF3B82F6), accent = Color(0xFF38BDF8), heroStart = Color(0xFF0A1A4F),
            background = Color(0xFF050A1C), surface = Color(0xFF0A1230), card = Color(0xFF0F1A40),
            outline = Color(0xFF1E2B57), onBg = Color(0xFFEAF0FF), muted = Color(0xFF8FA0C8), premium = true),
        // ---- Premium ----
        SaleTheme("black_gold", "Black Gold", "Luxury • premium", true,
            primary = Color(0xFFD4AF37), accent = Color(0xFFF7DC8B), heroStart = Color(0xFF1A1405),
            background = Color(0xFF070707), surface = Color(0xFF0F0F0F), card = Color(0xFF171717),
            outline = Color(0xFF2A2618), onBg = Color(0xFFF7F3E8), muted = Color(0xFFA39B86), premium = true),
        SaleTheme("platinum", "Platinum", "Executive light • premium", false,
            primary = Color(0xFF111827), accent = Color(0xFF6B7280), heroStart = Color(0xFF000000),
            background = Color(0xFFF4F4F6), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFE5E7EB), onBg = Color(0xFF0B0B0F), muted = Color(0xFF6B7280), premium = true),
        SaleTheme("emerald_luxe", "Emerald Luxe", "Green & gold • premium", true,
            primary = Color(0xFF10B981), accent = Color(0xFFD4AF37), heroStart = Color(0xFF022C22),
            background = Color(0xFF04120D), surface = Color(0xFF081C15), card = Color(0xFF0D261D),
            outline = Color(0xFF173B2E), onBg = Color(0xFFE9FBF3), muted = Color(0xFF8DB3A3), premium = true),
        SaleTheme("royal_purple", "Royal Purple", "Bold & modern", true,
            primary = Color(0xFF8B5CF6), accent = Color(0xFFEC4899), heroStart = Color(0xFF1E0B3D),
            background = Color(0xFF0B0716), surface = Color(0xFF130D24), card = Color(0xFF1B1333),
            outline = Color(0xFF2E2250), onBg = Color(0xFFF4F0FF), muted = Color(0xFFA59CC4)),
        SaleTheme("rose_light", "Rose Light", "Soft light", false,
            primary = Color(0xFFE11D48), accent = Color(0xFFF97316), heroStart = Color(0xFF4C0519),
            background = Color(0xFFFFF6F7), surface = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF),
            outline = Color(0xFFF5DDE2), onBg = Color(0xFF1F1315), muted = Color(0xFF7A6468)),
        SaleTheme("midnight_gold", "Midnight Gold", "Dark & warm", true,
            primary = Color(0xFFF5C04A), accent = Color(0xFFFF8A3D), heroStart = Color(0xFFF5C04A),
            background = Color(0xFF0B0D12), surface = Color(0xFF12151C), card = Color(0xFF1A1E27),
            outline = Color(0xFF2A303B), onBg = Color(0xFFF3F4F6), muted = Color(0xFF9AA3AF)),
        SaleTheme("amoled", "AMOLED Black", "Pure black • battery saver", true,
            primary = Color(0xFF60A5FA), accent = Color(0xFFA78BFA), heroStart = Color(0xFF111111),
            background = Color(0xFF000000), surface = Color(0xFF000000), card = Color(0xFF0E0E0E),
            outline = Color(0xFF222222), onBg = Color(0xFFFFFFFF), muted = Color(0xFF8A8A8A))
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
        surfaceContainer = t.card, surfaceContainerHigh = t.primary.copy(alpha = 0.04f).over(Color.White),
        surfaceContainerHighest = t.primary.copy(alpha = 0.08f).over(Color.White),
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
