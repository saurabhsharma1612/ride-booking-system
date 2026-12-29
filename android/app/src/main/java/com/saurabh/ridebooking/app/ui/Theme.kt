package com.saurabh.ridebooking.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The colours of an Indian taxi's yellow number plate and an auto-rickshaw. */
object Palette {
    val PlateYellow = Color(0xFFF7C600)
    val Ink = Color(0xFF1B1F2A)
    val AutoGreen = Color(0xFF17693F)
    val Mist = Color(0xFFF2F4F3)
    val Slate = Color(0xFF566068)
    val Line = Color(0xFFD5DBD8)
    val Alarm = Color(0xFFB3261E)
}

private val colors = lightColorScheme(
    primary = Palette.Ink,
    onPrimary = Color.White,
    primaryContainer = Palette.PlateYellow,
    onPrimaryContainer = Palette.Ink,
    secondary = Palette.AutoGreen,
    onSecondary = Color.White,
    secondaryContainer = Palette.PlateYellow,
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.AutoGreen,
    background = Palette.Mist,
    onBackground = Palette.Ink,
    surface = Palette.Mist,
    onSurface = Palette.Ink,
    onSurfaceVariant = Palette.Slate,
    surfaceVariant = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Palette.Slate,
    outlineVariant = Palette.Line,
    error = Palette.Alarm,
)

private val base = Typography()

private val typography = Typography(
    // Fares
    displaySmall = base.displaySmall.copy(
        fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em,
    ),
    // Screen titles
    headlineSmall = base.headlineSmall.copy(
        fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em,
    ),
    titleMedium = base.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(letterSpacing = 0.sp),
    labelLarge = base.labelLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun RideBookingTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
