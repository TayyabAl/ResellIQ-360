package com.reselliq360.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Orange = Color(0xFFFF7A1A)
val OrangeDark = Color(0xFFE0650C)
val Charcoal = Color(0xFF121417)
val CharcoalSurface = Color(0xFF1B1E23)
val CharcoalCard = Color(0xFF22262C)
val Border = Color(0xFF30353D)
val Positive = Color(0xFF3DDC84)
val Negative = Color(0xFFFF5C5C)
val Muted = Color(0xFF9AA3AE)

private val DarkColors = darkColorScheme(
    primary = Orange,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF3A2414),
    onPrimaryContainer = Color(0xFFFFD8BF),
    secondary = Color(0xFFFFB27A),
    onSecondary = Color.Black,
    background = Charcoal,
    onBackground = Color.White,
    surface = CharcoalSurface,
    onSurface = Color.White,
    surfaceVariant = CharcoalCard,
    onSurfaceVariant = Color(0xFFC7CDD4),
    surfaceContainer = CharcoalCard,
    surfaceContainerHigh = Color(0xFF2A2F36),
    outline = Border,
    outlineVariant = Border,
    error = Negative
)

private val LightColors = lightColorScheme(
    primary = OrangeDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2CF),
    onPrimaryContainer = Color(0xFF3A1A00),
    secondary = Color(0xFF8A4B1C),
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF15171A),
    surface = Color.White,
    onSurface = Color(0xFF15171A),
    surfaceVariant = Color(0xFFF0F1F3),
    onSurfaceVariant = Color(0xFF4A5058),
    outline = Color(0xFFD8DBDF),
    outlineVariant = Color(0xFFE3E5E8),
    error = Color(0xFFD32F2F)
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun ResellTheme(themeMode: String, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "LIGHT" -> false
        "SYSTEM" -> isSystemInDarkTheme()
        else -> true // premium dark by default
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = AppTypography, shapes = AppShapes, content = content)
}
