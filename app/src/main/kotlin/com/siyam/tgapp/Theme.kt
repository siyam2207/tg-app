package com.siyam.tgapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class AccentPreset(val name: String, val primary: Color, val container: Color)

val ACCENTS = listOf(
    AccentPreset("Blue", Color(0xFF7AAEFF), Color(0xFF1B4A8C)),
    AccentPreset("Green", Color(0xFF5FD38D), Color(0xFF1B5E3A)),
    AccentPreset("Red", Color(0xFFFF7A7A), Color(0xFF8C1B1B)),
    AccentPreset("Purple", Color(0xFFC39BFF), Color(0xFF4A2A8C)),
    AccentPreset("Orange", Color(0xFFFFA45C), Color(0xFF8C4A1B)),
    AccentPreset("Pink", Color(0xFFFF8AC4), Color(0xFF8C1B5A)),
    AccentPreset("Teal", Color(0xFF4FD8D0), Color(0xFF176B66)),
    AccentPreset("Yellow", Color(0xFFFFD75E), Color(0xFF7A6210)),
    AccentPreset("Lime", Color(0xFFB5E65A), Color(0xFF4A6B14)),
    AccentPreset("Rose", Color(0xFFFF6F91), Color(0xFF7A1F3A)),
    AccentPreset("Sky", Color(0xFF6FD3FF), Color(0xFF14587A)),
    AccentPreset("Silver", Color(0xFFD0D4DC), Color(0xFF454A55)),
)

fun parseHex(hex: String): Color? = runCatching {
    val h = hex.trim().let { if (it.startsWith("#")) it else "#$it" }
    Color(android.graphics.Color.parseColor(h))
}.getOrNull()

@Composable
fun AppTheme(accent: Int, amoled: Boolean, accentHex: String, fontScale: Float, content: @Composable () -> Unit) {
    val preset = ACCENTS[accent.coerceIn(0, ACCENTS.lastIndex)]
    val custom = parseHex(accentHex)
    val a = if (custom != null) AccentPreset("Custom", custom, androidx.compose.ui.graphics.lerp(custom, Color.Black, 0.6f)) else preset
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
        surfaceContainer = if (amoled) Color(0xFF0D0E10) else Color(0xFF14171C),
        surfaceContainerHigh = if (amoled) Color(0xFF16181C) else Color(0xFF1B1F26),
        surfaceContainerHighest = if (amoled) Color(0xFF1D2025) else Color(0xFF232832),
        outlineVariant = Color(0xFF2B303A),
        onSurfaceVariant = Color(0xFFA9AEB8),
        error = Color(0xFFFFB4AB),
    )
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * fontScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

private val base = androidx.compose.material3.Typography()

val AppTypography = androidx.compose.material3.Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
    titleLarge = base.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
)

val AppShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)
