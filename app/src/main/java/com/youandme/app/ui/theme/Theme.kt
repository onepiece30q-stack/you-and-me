package com.youandme.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Calendar

val NavyBackground = Color(0xFF101321)
val NavySurface = Color(0xFF191D30)
val NavySurfaceElevated = Color(0xFF222740)
val AccentPink = Color(0xFFFF6B9D)
val SecondaryPink = Color(0xFFFFB6CE)
val AnniversaryGold = Color(0xFFFFD54F)
val AnniversaryRose = Color(0xFFFF4D8D)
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

private val Monthly26thColorScheme = darkColorScheme(
    primary = AnniversaryGold,
    onPrimary = Color(0xFF1A0F1D),
    primaryContainer = Color(0xFF521836),
    onPrimaryContainer = AnniversaryGold,
    secondary = AnniversaryRose,
    onSecondary = Color.White,
    background = Color(0xFF1A0F1D),
    onBackground = TextPrimary,
    surface = Color(0xFF27152B),
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF361D3B),
    onSurfaceVariant = Color(0xFFF3D1DC),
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

data class SpecialDateStatus(
    val is26thOfMonth: Boolean,
    val isGrandAnniversary26Aug: Boolean,
    val bannerTitle: String,
    val bannerSubtitle: String
)

fun getSpecialDateStatus(): SpecialDateStatus {
    val cal = Calendar.getInstance()
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = cal.get(Calendar.MONTH) // Calendar.AUGUST == 7
    val is26 = day == 26
    val isAug26 = is26 && month == Calendar.AUGUST
    return when {
        isAug26 -> SpecialDateStatus(
            is26thOfMonth = true,
            isGrandAnniversary26Aug = true,
            bannerTitle = "Happy Anniversary My Love ❤️ 26/08",
            bannerSubtitle = "Forever & always — our special day is here ✨"
        )
        is26 -> SpecialDateStatus(
            is26thOfMonth = true,
            isGrandAnniversary26Aug = false,
            bannerTitle = "Happy 26th Monthiversary ❤️",
            bannerSubtitle = "Celebrating another month of us • Est. 26/08 ✨"
        )
        else -> SpecialDateStatus(
            is26thOfMonth = false,
            isGrandAnniversary26Aug = false,
            bannerTitle = "Our Story • 26/08 ❤️",
            bannerSubtitle = "Every 26th belongs to you & me"
        )
    }
}

@Composable
fun YouAndMeTheme(content: @Composable () -> Unit) {
    val specialDate = remember { getSpecialDateStatus() }
    MaterialTheme(
        colorScheme = if (specialDate.is26thOfMonth) Monthly26thColorScheme else YouAndMeColorScheme,
        typography = YouAndMeTypography,
        content = content
    )
}