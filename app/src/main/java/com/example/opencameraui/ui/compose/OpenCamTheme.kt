package com.example.opencameraui.ui.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Shared palette with the legacy overlay controls so the transition stays visually consistent.
val OcAccent = Color(0xFF4DDEC4)
val OcOnAccent = Color(0xFF04241F)
val OcBarSurface = Color(0xD912161C)
val OcSheetSurface = Color(0xE012161C)
val OcMoreSheetSurface = Color(0xB812161C)
val OcHubBackground = Color(0xFF0E1217)
val OcRaised = Color(0xEB262D38)
val OcTextPrimary = Color.White
val OcTextSecondary = Color(0xFFB8C2D0)
val OcStroke = Color(0x2EFFFFFF)
val OcWarning = Color(0xFFFFC957)
val OcTrack = Color(0xFF3A4250)
val OcRecording = Color(0xFFF0565A)
val OcShutter = Color.White

private val OpenCamColors = darkColorScheme(
    primary = OcAccent,
    onPrimary = OcOnAccent,
    secondary = OcAccent,
    onSecondary = OcOnAccent,
    background = Color.Black,
    onBackground = OcTextPrimary,
    surface = OcSheetSurface,
    onSurface = OcTextPrimary,
    surfaceVariant = OcRaised,
    onSurfaceVariant = OcTextSecondary,
    outline = OcStroke,
    error = OcWarning,
)

@Composable
fun OpenCamTheme(content: @Composable () -> Unit) {
    // The camera screen is always a dark surface over the viewfinder.
    @Suppress("UNUSED_VARIABLE")
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = OpenCamColors, content = content)
}
