package com.example.smartwatchproject.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ProSportsDarkColorScheme = darkColorScheme(
    primary = LivePlayerColors.Emerald,
    onPrimary = Color(0xFF04140B),
    secondary = LivePlayerColors.Sky,
    onSecondary = Color(0xFF04131D),
    tertiary = LivePlayerColors.Orange,
    onTertiary = Color(0xFF1A0F00),
    background = LivePlayerColors.BgDeep,
    onBackground = LivePlayerColors.TextPrimary,
    surface = LivePlayerColors.SurfaceCard,
    onSurface = LivePlayerColors.TextPrimary,
    surfaceVariant = LivePlayerColors.SurfaceElevated,
    onSurfaceVariant = LivePlayerColors.TextSecondary,
    outline = LivePlayerColors.BorderSubtle,
    error = LivePlayerColors.Red,
    onError = Color.White
)

@Composable
fun LivePlayerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ProSportsDarkColorScheme,
        typography = Typography,
        content = content
    )
}
