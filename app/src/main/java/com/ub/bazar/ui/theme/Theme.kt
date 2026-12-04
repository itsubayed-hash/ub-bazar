package com.ub.bazar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Extra colour that Material does not have: "done / within budget". */
val SuccessGreen = Color(0xFF4ADE80)

// Dark futuristic: deep charcoal background, dark navy surfaces, violet and blue accents.
private val UbColors = darkColorScheme(
    primary = Color(0xFFA594FF),
    onPrimary = Color(0xFF1A1033),
    primaryContainer = Color(0xFF3B2E7A),
    onPrimaryContainer = Color(0xFFE6E0FF),
    secondary = Color(0xFF6CB4FF),
    onSecondary = Color(0xFF06223F),
    tertiary = SuccessGreen,
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFE8EAF2),
    surface = Color(0xFF161B2E),
    onSurface = Color(0xFFE8EAF2),
    surfaceVariant = Color(0xFF232A47),
    onSurfaceVariant = Color(0xFFB4BAD0),
    outline = Color(0xFF5A6285),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0707)
)

// Larger sizes and generous line height so Bangla letters (with their marks) stay readable.
private val UbTypography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
)

private val UbLightColors = lightColorScheme(
    primary = Color(0xFF5B3FD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E0FF),
    onPrimaryContainer = Color(0xFF1A1033),
    secondary = Color(0xFF0B63B8),
    tertiary = Color(0xFF1E8E4A),
    background = Color(0xFFF5F6FB),
    onBackground = Color(0xFF14172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14172A),
    surfaceVariant = Color(0xFFE7E9F5),
    onSurfaceVariant = Color(0xFF444A66),
    outline = Color(0xFF7A819F),
    error = Color(0xFFB3261E)
)

/** [mode] is one of ThemeMode.DARK / LIGHT / SYSTEM. */
@Composable
fun UbBazarTheme(mode: String = "dark", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    MaterialTheme(
        colorScheme = if (dark) UbColors else UbLightColors,
        typography = UbTypography,
        content = content
    )
}
