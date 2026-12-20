package com.siyam.tgapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

class AccentPreset(val name: String, val primary: Color, val container: Color)

val ACCENTS = listOf(
    AccentPreset("Blue", Color(0xFF7AAEFF), Color(0xFF1B4A8C)),
    AccentPreset("Green", Color(0xFF5FD38D), Color(0xFF1B5E3A)),
    AccentPreset("Red", Color(0xFFFF7A7A), Color(0xFF8C1B1B)),
    AccentPreset("Purple", Color(0xFFC39BFF), Color(0xFF4A2A8C)),
    AccentPreset("Orange", Color(0xFFFFA45C), Color(0xFF8C4A1B)),
    AccentPreset("Pink", Color(0xFFFF8AC4), Color(0xFF8C1B5A)),
)

@Composable
fun AppTheme(accent: Int, amoled: Boolean, content: @Composable () -> Unit) {
    val a = ACCENTS[accent.coerceIn(0, ACCENTS.lastIndex)]
    val bg = if (amoled) Color.Black else Color(0xFF0E1013)
    val scheme = darkColorScheme(
        primary = a.primary,
        onPrimary = Color(0xFF0E1013),
        primaryContainer = a.container,
        onPrimaryContainer = Color(0xFFF1F1F1),
        secondaryContainer = a.container,
        onSecondaryContainer = Color(0xFFF1F1F1),
        background = bg,
        onBackground = Color(0xFFE3E5EA),
        surface = bg,
        onSurface = Color(0xFFE3E5EA),
        surfaceVariant = if (amoled) Color(0xFF16181C) else Color(0xFF1C2027),
        onSurfaceVariant = Color(0xFFA9AEB8),
        error = Color(0xFFFFB4AB),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
