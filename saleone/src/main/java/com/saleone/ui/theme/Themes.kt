package com.saleone.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class SaleTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val primary: Color,
    val accent: Color,
    val background: Color,
    val surface: Color,
    val card: Color,
    val outline: Color,
    val onBg: Color,
    val muted: Color
) {
    val gradient: List<Color> get() = listOf(primary, accent)
    val accentArgb: Int get() = primary.toArgb()
    /** Text colour that reads well on the primary→accent gradient. */
    val onGradient: Color get() = if (id in setOf("midnight_gold", "emerald", "amoled")) Color.Black else Color.White
}

val Positive = Color(0xFF22C55E)
val Negative = Color(0xFFEF4444)
val Warning = Color(0xFFF59E0B)

object Themes {
    val all = listOf(
        SaleTheme("midnight_gold", "Midnight Gold", true, Color(0xFFF5C04A), Color(0xFFFF8A3D),
            Color(0xFF0B0D12), Color(0xFF12151C), Color(0xFF1A1E27), Color(0xFF2A303B), Color(0xFFF3F4F6), Color(0xFF9AA3AF)),
        SaleTheme("ocean_neon", "Ocean Neon", true, Color(0xFF22D3EE), Color(0xFF6366F1),
            Color(0xFF070B14), Color(0xFF0E1424), Color(0xFF141C30), Color(0xFF243150), Color(0xFFEFF6FF), Color(0xFF94A3B8)),
        SaleTheme("emerald", "Emerald Pro", true, Color(0xFF34D399), Color(0xFF14B8A6),
            Color(0xFF07110D), Color(0xFF0D1A15), Color(0xFF13241D), Color(0xFF22392F), Color(0xFFECFDF5), Color(0xFF94A3A0)),
        SaleTheme("royal_purple", "Royal Purple", true, Color(0xFFC084FC), Color(0xFFF472B6),
            Color(0xFF0D0A14), Color(0xFF151022), Color(0xFF1E1730), Color(0xFF33284A), Color(0xFFF5F3FF), Color(0xFFA5A0B8)),
        SaleTheme("sunset", "Sunset Coral", true, Color(0xFFFF6B6B), Color(0xFFFFB347),
            Color(0xFF120A0A), Color(0xFF1C1212), Color(0xFF261918), Color(0xFF3D2A28), Color(0xFFFFF1F0), Color(0xFFB3A09E)),
        SaleTheme("amoled", "AMOLED Black", true, Color(0xFFFFFFFF), Color(0xFF9CA3AF),
            Color(0xFF000000), Color(0xFF000000), Color(0xFF111111), Color(0xFF262626), Color(0xFFFFFFFF), Color(0xFF8A8A8A)),
        SaleTheme("clean_light", "Clean Light", false, Color(0xFF2563EB), Color(0xFF7C3AED),
            Color(0xFFF6F7FB), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFE3E6EE), Color(0xFF111827), Color(0xFF6B7280)),
        SaleTheme("rose_light", "Rose Light", false, Color(0xFFE11D48), Color(0xFFF97316),
            Color(0xFFFFF7F8), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFF3DDE2), Color(0xFF1F1315), Color(0xFF7A6468))
    )

    fun byId(id: String): SaleTheme = all.firstOrNull { it.id == id } ?: all.first()
}

val LocalSaleTheme = staticCompositionLocalOf { Themes.all.first() }

private fun scheme(t: SaleTheme): ColorScheme {
    val onPrimary = if (t.id == "amoled" || (t.dark && t.primary.luminance() > 0.5f)) Color.Black else Color.White
    return if (t.dark) darkColorScheme(
        primary = t.primary, onPrimary = onPrimary,
        primaryContainer = t.primary.copy(alpha = 0.18f).compositeOver(t.card), onPrimaryContainer = t.onBg,
        secondary = t.accent, onSecondary = Color.Black,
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
        primaryContainer = t.primary.copy(alpha = 0.12f).compositeOver(Color.White), onPrimaryContainer = t.onBg,
        secondary = t.accent, onSecondary = Color.White,
        tertiary = t.accent,
        background = t.background, onBackground = t.onBg,
        surface = t.surface, onSurface = t.onBg,
        surfaceVariant = Color(0xFFF1F3F8), onSurfaceVariant = t.muted,
        surfaceContainer = t.card, surfaceContainerHigh = Color(0xFFF3F4F8), surfaceContainerHighest = Color(0xFFECEEF4),
        surfaceContainerLow = t.surface, surfaceContainerLowest = Color.White,
        outline = t.outline, outlineVariant = t.outline,
        error = Color(0xFFDC2626)
    )
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
private fun Color.lighten(f: Float): Color = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SaleOneTheme(themeId: String, content: @Composable () -> Unit) {
    val t = Themes.byId(themeId)
    androidx.compose.runtime.CompositionLocalProvider(LocalSaleTheme provides t) {
        MaterialTheme(colorScheme = scheme(t), typography = AppTypography, shapes = AppShapes, content = content)
    }
}
