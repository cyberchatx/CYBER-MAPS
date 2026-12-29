package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CyberDarkColorScheme = darkColorScheme(
    primary = CyberNeonCyan,
    onPrimary = CyberVoid,
    primaryContainer = Color(0xFF003B46),
    onPrimaryContainer = CyberNeonCyan,
    secondary = CyberNeonEmerald,
    onSecondary = CyberVoid,
    secondaryContainer = Color(0xFF003D22),
    onSecondaryContainer = CyberNeonEmerald,
    tertiary = CyberNeonAmber,
    onTertiary = CyberVoid,
    tertiaryContainer = Color(0xFF3E2A00),
    onTertiaryContainer = CyberNeonAmber,
    error = CyberNeonCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF470E18),
    onErrorContainer = Color(0xFFFFB4BE),
    background = CyberVoid,
    onBackground = CyberTextPrimary,
    surface = CyberSurface,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurfaceElevated,
    onSurfaceVariant = CyberTextSecondary,
    surfaceContainerHigh = CyberSurfaceHighest,
    outline = CyberOutline,
    outlineVariant = Color(0xFF1A2A3F),
)

private val CyberLightColorScheme = lightColorScheme(
    primary = DayPrimaryCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E6FF),
    onPrimaryContainer = Color(0xFF002D6C),
    secondary = DayEmerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F5DC),
    onSecondaryContainer = Color(0xFF00391F),
    tertiary = DayAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE7BE),
    onTertiaryContainer = Color(0xFF4A2A00),
    error = DayCrimson,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF52000E),
    background = DayBackground,
    onBackground = DayTextPrimary,
    surface = DaySurface,
    onSurface = DayTextPrimary,
    surfaceVariant = DaySurfaceElevated,
    onSurfaceVariant = DayTextSecondary,
    outline = DayOutline,
    outlineVariant = Color(0xFFD5E1F0),
)

val CyberShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CyberMapsXTheme(
    nightMode: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = if (nightMode) CyberDarkColorScheme else CyberLightColorScheme
    MaterialTheme(
        colorScheme = scheme,
        typography = CyberTypography,
        shapes = CyberShapes,
        content = content,
    )
}
