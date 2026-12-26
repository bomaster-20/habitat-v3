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
    border = Color(0xFF343948),
    elevated = Color(0xFF1E212A),
    gold = Color(0xFFE0B85A),
    positive = Color(0xFF5CA87B),
    danger = Color(0xFFD46A6A)
)

val WarmPaperHabitatColors = HabitatColors(
    border = Color(0xFFC7BCA7),
    elevated = Color(0xFFE4DAC6),
    gold = Color(0xFF9A6B16),
    positive = Color(0xFF3A7A54),
    danger = Color(0xFFB34A4A)
)

val AmoledColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE0B85A),
    onPrimary = Color(0xFF1A1400),
    primaryContainer = Color(0xFF2E250C),
    onPrimaryContainer = Color(0xFFF3DDA2),
    secondary = Color(0xFF5CA87B),
    onSecondary = Color(0xFF041F11),
    secondaryContainer = Color(0xFF122E1E),
    onSecondaryContainer = Color(0xFFB8E2C8),
    tertiary = Color(0xFFD46A6A),
    onTertiary = Color(0xFF2A0909),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF15171D),
    onSurfaceVariant = Color(0xFFB0B5C2),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0E12),
    surfaceContainer = Color(0xFF15171D),
    surfaceContainerHigh = Color(0xFF1E212A),
    surfaceContainerHighest = Color(0xFF282C38),
    outline = Color(0xFF343948),
    outlineVariant = Color(0xFF262A36),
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
    surfaceVariant = Color(0xFFECE4D4),
    onSurfaceVariant = Color(0xFF5C5448),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4EFE4),
    surfaceContainer = Color(0xFFECE4D4),
    surfaceContainerHigh = Color(0xFFE4DAC6),
    surfaceContainerHighest = Color(0xFFDBD0BA),
    outline = Color(0xFFC7BCA7),
    outlineVariant = Color(0xFFD8CEBA),
    error = Color(0xFFB34A4A),
    onError = Color(0xFFFFF8F8)
)
