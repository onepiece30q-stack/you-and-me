package com.youandme.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NavyBackground = Color(0xFF101321)
val NavySurface = Color(0xFF191D30)
val NavySurfaceElevated = Color(0xFF222740)
val AccentPink = Color(0xFFFF6B9D)
val SecondaryPink = Color(0xFFFFB6CE)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA9AEC0)
val StatusGreen = Color(0xFF4ADE80)
val StatusAmber = Color(0xFFFBBF24)
val StatusRed = Color(0xFFF87171)

private val YouAndMeColorScheme = darkColorScheme(
    primary = AccentPink,
    onPrimary = Color(0xFF101321),
    primaryContainer = Color(0xFF4A1D32),
    onPrimaryContainer = SecondaryPink,
    secondary = SecondaryPink,
    onSecondary = Color(0xFF101321),
    background = NavyBackground,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = StatusRed,
    onError = Color(0xFF101321)
)

val YouAndMeTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        letterSpacing = (-0.5).sp,
        color = TextPrimary
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = TextPrimary
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = TextSecondary
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    )
)

@Composable
fun YouAndMeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = YouAndMeColorScheme,
        typography = YouAndMeTypography,
        content = content
    )
}