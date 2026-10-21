package com.anasivs.opengymwatch.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

/** openGym's dark theme with its default lime accent (frontend index.css: --acc). */
private val OpenGymColors = Colors(
    primary = Color(0xFFC6FF3D),
    primaryVariant = Color(0xFF9ACC2E),
    secondary = Color(0xFF8AB4F8),
    secondaryVariant = Color(0xFF5C8DE0),
    background = Color.Black,
    surface = Color(0xFF1A1D24),
    error = Color(0xFFFF6B6B),
    onPrimary = Color(0xFF0C0E12),
    onSecondary = Color(0xFF0C0E12),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB8BCC6),
    onError = Color.Black
)

@Composable
fun OpenGymTheme(content: @Composable () -> Unit) {
    MaterialTheme(colors = OpenGymColors, content = content)
}
