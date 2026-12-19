package com.frypan.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object FryPanColors {
    val White = Color(0xFFFFFFFF)
    val SurfaceAlt = Color(0xFFF6F6F6)
    val SurfaceMuted = Color(0xFFEDEDED)
    val BorderLight = Color(0xFFD9D9D9)
    val BorderStrong = Color(0xFF000000)
    val Black = Color(0xFF000000)
    val TextSecondary = Color(0xFF424242)
    val TextMuted = Color(0xFF6B6B6B)
}

private val FryPanColorScheme = lightColorScheme(
    primary = FryPanColors.Black,
    onPrimary = FryPanColors.White,
    primaryContainer = FryPanColors.SurfaceMuted,
    onPrimaryContainer = FryPanColors.Black,
    secondary = FryPanColors.Black,
    onSecondary = FryPanColors.White,
    secondaryContainer = FryPanColors.SurfaceAlt,
    onSecondaryContainer = FryPanColors.Black,
    background = FryPanColors.White,
    onBackground = FryPanColors.Black,
    surface = FryPanColors.White,
    onSurface = FryPanColors.Black,
    surfaceVariant = FryPanColors.SurfaceAlt,
    onSurfaceVariant = FryPanColors.TextSecondary,
    outline = FryPanColors.Black,
    outlineVariant = FryPanColors.BorderLight,
    error = FryPanColors.Black,
    onError = FryPanColors.White
)

// Keep TextStyle colors Unspecified so LocalContentColor works properly on black Buttons (white text)
// and white OutlinedButtons/Surfaces (black text).
private val FryPanTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun FryPanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FryPanColorScheme,
        typography = FryPanTypography,
        content = content
    )
}
