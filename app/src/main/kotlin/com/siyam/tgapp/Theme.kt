package com.siyam.tgapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7AAEFF),
    onPrimary = Color(0xFF002F65),
    primaryContainer = Color(0xFF1B4A8C),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondaryContainer = Color(0xFF25324A),
    onSecondaryContainer = Color(0xFFD6E3FF),
    background = Color(0xFF0E1013),
    onBackground = Color(0xFFE3E5EA),
    surface = Color(0xFF0E1013),
    onSurface = Color(0xFFE3E5EA),
    surfaceVariant = Color(0xFF1C2027),
    onSurfaceVariant = Color(0xFFA9AEB8),
    error = Color(0xFFFFB4AB),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
