package com.evgenijkafanov.temperaturemonitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = ColorPalette.Cyan,
    onPrimary = ColorPalette.Dark,
    background = ColorPalette.Dark,
    onBackground = ColorPalette.White,
    surface = ColorPalette.Card,
    onSurface = ColorPalette.White,
)

private val LightColors = lightColorScheme()

@Composable
fun TemperatureMonitorTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}

