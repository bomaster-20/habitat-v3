package com.habitat.companion.v3.core.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class HabitatColors(
    val border: Color,
    val elevated: Color,
    val gold: Color,
    val positive: Color,
    val danger: Color
)

val AmoledHabitatColors = HabitatColors(
    border = Color(0xFF262626),
    elevated = Color(0xFF1A1A1A),
    gold = Color(0xFFE0B85A),
    positive = Color(0xFF5CA87B),
    danger = Color(0xFFD46A6A)
)

val WarmPaperHabitatColors = HabitatColors(
    border = Color(0xFFDDD4C2),
    elevated = Color(0xFFFFFFFF),
    gold = Color(0xFF9A6B16),
    positive = Color(0xFF3A7A54),
    danger = Color(0xFFB34A4A)
)

val AmoledColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE0B85A),
    onPrimary = Color(0xFF1A1400),
    primaryContainer = Color(0xFF2A220B),
    onPrimaryContainer = Color(0xFFF3DDA2),
    secondary = Color(0xFF5CA87B),
    onSecondary = Color(0xFF041F11),
    secondaryContainer = Color(0xFF10281B),
    onSecondaryContainer = Color(0xFFB8E2C8),
    tertiary = Color(0xFFD46A6A),
    onTertiary = Color(0xFF2A0909),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF121212),
    onSurfaceVariant = Color(0xFF9A9A9A),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF202020),
    outline = Color(0xFF262626),
    outlineVariant = Color(0xFF262626),
    error = Color(0xFFD46A6A),
    onError = Color(0xFF2A0909)
)

val WarmPaperColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF9A6B16),
    onPrimary = Color(0xFFFFFCF5),
    primaryContainer = Color(0xFFF0E2C4),
    onPrimaryContainer = Color(0xFF332100),
    secondary = Color(0xFF3A7A54),
    onSecondary = Color(0xFFF4FCF7),
    secondaryContainer = Color(0xFFD6E9DD),
    onSecondaryContainer = Color(0xFF0E2B1A),
    tertiary = Color(0xFFB34A4A),
    onTertiary = Color(0xFFFFF8F8),
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF1E1B16),
    surface = Color(0xFFF7F3EA),
    onSurface = Color(0xFF1E1B16),
    surfaceVariant = Color(0xFFEFE9DC),
    onSurfaceVariant = Color(0xFF6C6458),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2ECE0),
    surfaceContainer = Color(0xFFEFE9DC),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE5DEC9),
    outline = Color(0xFFDDD4C2),
    outlineVariant = Color(0xFFDDD4C2),
    error = Color(0xFFB34A4A),
    onError = Color(0xFFFFF8F8)
)
