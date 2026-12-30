package com.example.opencameraui.ui.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import net.sourceforge.opencamera.R

// "Darkroom instrument" palette from the OpenCam UI design system.
// Amber marks what is active or capturable; cyan marks automatic exposure choices;
// red is reserved for recording and destructive actions.
val OcBg = Color(0xFF0B0C0F)
val OcSurface = Color(0xFF13151A)
val OcSurface2 = Color(0xFF191C22)
val OcSurface3 = Color(0xFF222630)
val OcCardDeep = Color(0xFF101216)
val OcLine = Color(0x1CF4F2EC)
val OcLineStrong = Color(0x33F4F2EC)

val OcTextPrimary = Color(0xFFF4F2EC)
val OcTextSecondary = Color(0xFFA6A9B2)
val OcTextFaint = Color(0xFF858A96)

val OcAccent = Color(0xFFFFB547)
val OcOnAccent = Color(0xFF1B1304)
val OcAccentSoft = Color(0x21FFB547)
val OcCyan = Color(0xFF6FD3E3)
val OcOnCyan = Color(0xFF06161A)
val OcReady = Color(0xFF78D6A5)
val OcRecording = Color(0xFFFF5D5D)
val OcOnRecording = Color(0xFF2A0707)
val OcRecordingSoft = Color(0x21FF5D5D)
val OcWarning = Color(0xFFFFB547)
val OcShutter = Color(0xFFF4F2EC)
val OcTrack = Color(0xFF2B2F39)
val OcSwitchTrack = Color(0xFF262A33)
val OcScrim = Color(0xB8030406)

// Legacy semantic aliases kept so existing Compose screens follow the new tokens.
val OcBarSurface = Color(0xD608090C)
val OcSheetSurface = OcSurface
val OcMoreSheetSurface = OcSurface
val OcHubBackground = OcBg
val OcRaised = OcSurface
val OcStroke = OcLine

val OcFontDisplay = FontFamily(
    Font(R.font.space_grotesk_regular, FontWeight.Normal),
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)
val OcFontBody = FontFamily.SansSerif
val OcFontMono = FontFamily.Monospace

private val OpenCamColors = darkColorScheme(
    primary = OcAccent,
    onPrimary = OcOnAccent,
    primaryContainer = OcAccentSoft,
    onPrimaryContainer = OcAccent,
    secondary = OcCyan,
    onSecondary = OcOnCyan,
    secondaryContainer = Color(0x1F6FD3E3),
    onSecondaryContainer = OcCyan,
    tertiary = OcReady,
    onTertiary = OcOnCyan,
    background = OcBg,
    onBackground = OcTextPrimary,
    surface = OcSurface,
    onSurface = OcTextPrimary,
    surfaceVariant = OcSurface2,
    onSurfaceVariant = OcTextSecondary,
    surfaceContainerLowest = OcBg,
    surfaceContainerLow = OcSurface,
    surfaceContainer = OcSurface,
    surfaceContainerHigh = OcSurface,
    surfaceContainerHighest = OcSurface2,
    outline = OcLineStrong,
    outlineVariant = OcLine,
    error = OcRecording,
    onError = OcOnRecording,
)

private val OpenCamTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.44).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.42).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.44).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.08).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = OcFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = OcFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = OcFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.07.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.05.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = OcFontDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 1.3.sp,
    ),
)

@Composable
fun OpenCamTheme(content: @Composable () -> Unit) {
    // The camera screen is always a dark surface over the viewfinder.
    @Suppress("UNUSED_VARIABLE")
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = OpenCamColors,
        typography = OpenCamTypography,
        content = content,
    )
}
