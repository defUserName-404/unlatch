package com.defusername.unlatch.ui.components

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFF0B4F4A), onPrimary = Color.White,
    secondaryContainer = Color(0xFFD5E7E1), onSecondaryContainer = Color(0xFF0B3D3A),
    tertiary = Color(0xFF8A5A00),
    background = Color(0xFFF1F5F2), onBackground = Color(0xFF12201E),
    surface = Color(0xFFF1F5F2), onSurface = Color(0xFF12201E),
    surfaceContainer = Color.White, onSurfaceVariant = Color(0xFF4C5F5B),
    outline = Color(0xFF7A8C88), outlineVariant = Color(0xFFD8E1DD),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFD166), onPrimary = Color(0xFF2A1F00),
    secondaryContainer = Color(0xFF17403C), onSecondaryContainer = Color(0xFFD5E7E1),
    tertiary = Color(0xFFFFB871),
    background = Color(0xFF0B1413), onBackground = Color(0xFFE6EEEB),
    surface = Color(0xFF0B1413), onSurface = Color(0xFFE6EEEB),
    surfaceContainer = Color(0xFF14211F), onSurfaceVariant = Color(0xFFA5B7B2),
    outline = Color(0xFF6F827D), outlineVariant = Color(0xFF263532),
)

/** The one dark surface of a screen, in both themes. The mark is always on it. */
val DarkCard: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFF12332F) else Color(0xFF0B4F4A)
val Brass = Color(0xFFFFD166)
val OnBrass = Color(0xFF2A1F00)

private val Type = Typography(
    headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
)

@Composable
fun UnlatchTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
