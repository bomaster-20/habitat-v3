package com.habitat.companion.v3.core.design.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine

/**
 * Pure-Kotlin ARGB hex palette definition so WCAG 2.1 contrast ratios can be verified
 * directly on the JVM without Robolectric or Compose runtime initialization.
 *
 * Original Habitat palette names only: no copyrighted IP or ripped assets.
 */
@Immutable
data class HabitatCorePaletteHex(
    val background: Long,
    val surface: Long,
    val surfaceContainer: Long,
    val surfaceHigh: Long,
    val border: Long,
    val inkPrimary: Long,
    val inkSecondary: Long,
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val onSecondary: Long,
    val secondaryContainer: Long,
    val onSecondaryContainer: Long,
    val error: Long,
    val onError: Long
)

@Immutable
data class HabitatRpgPaletteHex(
    val background: Long,
    val surface: Long,
    val surfaceElevated: Long,
    val surfaceContainer: Long,
    val border: Long,
    val inkPrimary: Long,
    val inkSecondary: Long,
    val accentPrimary: Long,
    val onAccentPrimary: Long,
    val accentSecondary: Long,
    val onAccentSecondary: Long,
    val ember: Long,
    val frost: Long,
    val arcane: Long,
    val verdant: Long,
    val shield: Long,
    val warning: Long,
    val danger: Long
)

enum class HabitatRpgMood {
    TOWN_SUNLIGHT,
    TORCHSTONE_CAVERN
}

/**
 * Canonical Wave 12A Material 3 Expressive color token specifications.
 * Every text/surface and foreground/accent pairing is verified >= 4.5:1 WCAG contrast
 * in `HabitatColorTokensTest`.
 */
object HabitatColorTokens {
    const val MIN_WCAG_TEXT_CONTRAST: Double = ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO

    /**
     * Reuses the repository's canonical WCAG 2.1 contrast ratio calculator.
     */
    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double =
        ThemeRerollEngine.contrastRatio(fgArgb, bgArgb)

    val LightCoreHex = HabitatCorePaletteHex(
        background = 0xFFF8F4ECL,
        surface = 0xFFFDFBF7L,
        surfaceContainer = 0xFFF0EAE0L,
        surfaceHigh = 0xFFFFFFFFL,
        border = 0xFFD9CFC0L,
        inkPrimary = 0xFF1F1A14L,
        inkSecondary = 0xFF5A5145L,
        primary = 0xFF8C5319L,
        onPrimary = 0xFFFFFCF7L,
        primaryContainer = 0xFFF4E1C8L,
        onPrimaryContainer = 0xFF331C04L,
        secondary = 0xFF2E6B47L,
        onSecondary = 0xFFF6FDF9L,
        secondaryContainer = 0xFFD6ECE0L,
        onSecondaryContainer = 0xFF0D2B1AL,
        error = 0xFFA33434L,
        onError = 0xFFFFF8F8L
    )

    val DarkCoreHex = HabitatCorePaletteHex(
        background = 0xFF000000L,
        surface = 0xFF0B0C0FL,
        surfaceContainer = 0xFF14161BL,
        surfaceHigh = 0xFF1E2129L,
        border = 0xFF2C303BL,
        inkPrimary = 0xFFF3F1EDL,
        inkSecondary = 0xFFB0AAA0L,
        primary = 0xFFE6BE65L,
        onPrimary = 0xFF1C1400L,
        primaryContainer = 0xFF2E240DL,
        onPrimaryContainer = 0xFFF8E5B5L,
        secondary = 0xFF6BC28EL,
        onSecondary = 0xFF041F10L,
        secondaryContainer = 0xFF102A1CL,
        onSecondaryContainer = 0xFFC8EBD6L,
        error = 0xFFF08080L,
        onError = 0xFF2B0707L
    )

    /**
     * Cozy sunlit parchment/sandstone mood for Shop, Forge, Relics, and Town hub screens.
     */
    val TownSunlightHex = HabitatRpgPaletteHex(
        background = 0xFFF7F0E2L,
        surface = 0xFFFFFAF0L,
        surfaceElevated = 0xFFFFFFFFL,
        surfaceContainer = 0xFFEDE2CCL,
        border = 0xFFD4C4A8L,
        inkPrimary = 0xFF281D13L,
        inkSecondary = 0xFF614E3CL,
        accentPrimary = 0xFF9C4B16L,
        onAccentPrimary = 0xFFFFFAF5L,
        accentSecondary = 0xFF316643L,
        onAccentSecondary = 0xFFF5FDF7L,
        ember = 0xFFA83E1BL,
        frost = 0xFF205E80L,
        arcane = 0xFF5D3A8CL,
        verdant = 0xFF2C6B3EL,
        shield = 0xFF42546BL,
        warning = 0xFF8A5400L,
        danger = 0xFF9E2B2BL
    )

    /**
     * Deep slate/obsidian stone mood with warm torch-gold highlights and crisp elemental
     * silhouettes for Dungeon, Boss, and Combat screens.
     */
    val TorchstoneCavernHex = HabitatRpgPaletteHex(
        background = 0xFF0D0F14L,
        surface = 0xFF151820L,
        surfaceElevated = 0xFF1F2430L,
        surfaceContainer = 0xFF1A1E28L,
        border = 0xFF303748L,
        inkPrimary = 0xFFF2ECE1L,
        inkSecondary = 0xFFB8B0A0L,
        accentPrimary = 0xFFF0C15AL,
        onAccentPrimary = 0xFF1D1400L,
        accentSecondary = 0xFF6DC9A6L,
        onAccentSecondary = 0xFF052017L,
        ember = 0xFFFF8A5CL,
        frost = 0xFF7AD0F8L,
        arcane = 0xFFC89EFFL,
        verdant = 0xFF7EDB8EL,
        shield = 0xFFA7BFE0L,
        warning = 0xFFF5C45BL,
        danger = 0xFFFF8282L
    )
}

@Immutable
data class HabitatRpgPalette(
    val mood: HabitatRpgMood,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceContainer: Color,
    val border: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val accentPrimary: Color,
    val onAccentPrimary: Color,
    val accentSecondary: Color,
    val onAccentSecondary: Color,
    val ember: Color,
    val frost: Color,
    val arcane: Color,
    val verdant: Color,
    val shield: Color,
    val warning: Color,
    val danger: Color
)

private fun HabitatRpgPaletteHex.toComposePalette(mood: HabitatRpgMood): HabitatRpgPalette =
    HabitatRpgPalette(
        mood = mood,
        background = Color(background),
        surface = Color(surface),
        surfaceElevated = Color(surfaceElevated),
        surfaceContainer = Color(surfaceContainer),
        border = Color(border),
        inkPrimary = Color(inkPrimary),
        inkSecondary = Color(inkSecondary),
        accentPrimary = Color(accentPrimary),
        onAccentPrimary = Color(onAccentPrimary),
        accentSecondary = Color(accentSecondary),
        onAccentSecondary = Color(onAccentSecondary),
        ember = Color(ember),
        frost = Color(frost),
        arcane = Color(arcane),
        verdant = Color(verdant),
        shield = Color(shield),
        warning = Color(warning),
        danger = Color(danger)
    )

val TownSunlightPalette: HabitatRpgPalette =
    HabitatColorTokens.TownSunlightHex.toComposePalette(HabitatRpgMood.TOWN_SUNLIGHT)

val TorchstoneCavernPalette: HabitatRpgPalette =
    HabitatColorTokens.TorchstoneCavernHex.toComposePalette(HabitatRpgMood.TORCHSTONE_CAVERN)

val HabitatCoreLightColorScheme: ColorScheme = HabitatColorTokens.LightCoreHex.let { p ->
    lightColorScheme(
        primary = Color(p.primary),
        onPrimary = Color(p.onPrimary),
        primaryContainer = Color(p.primaryContainer),
        onPrimaryContainer = Color(p.onPrimaryContainer),
        secondary = Color(p.secondary),
        onSecondary = Color(p.onSecondary),
        secondaryContainer = Color(p.secondaryContainer),
        onSecondaryContainer = Color(p.onSecondaryContainer),
        tertiary = TownSunlightPalette.arcane,
        onTertiary = Color(0xFFFFFBFF),
        background = Color(p.background),
        onBackground = Color(p.inkPrimary),
        surface = Color(p.surface),
        onSurface = Color(p.inkPrimary),
        surfaceVariant = Color(p.surfaceContainer),
        onSurfaceVariant = Color(p.inkSecondary),
        surfaceContainerLowest = Color(p.surfaceHigh),
        surfaceContainerLow = Color(p.surface),
        surfaceContainer = Color(p.surfaceContainer),
        surfaceContainerHigh = Color(p.surfaceHigh),
        surfaceContainerHighest = Color(0xFFE7DECEL),
        outline = Color(p.border),
        outlineVariant = Color(p.border),
        error = Color(p.error),
        onError = Color(p.onError)
    )
}

val HabitatCoreDarkColorScheme: ColorScheme = HabitatColorTokens.DarkCoreHex.let { p ->
    darkColorScheme(
        primary = Color(p.primary),
        onPrimary = Color(p.onPrimary),
        primaryContainer = Color(p.primaryContainer),
        onPrimaryContainer = Color(p.onPrimaryContainer),
        secondary = Color(p.secondary),
        onSecondary = Color(p.onSecondary),
        secondaryContainer = Color(p.secondaryContainer),
        onSecondaryContainer = Color(p.onSecondaryContainer),
        tertiary = TorchstoneCavernPalette.arcane,
        onTertiary = Color(0xFF210A3AL),
        background = Color(p.background),
        onBackground = Color(p.inkPrimary),
        surface = Color(p.surface),
        onSurface = Color(p.inkPrimary),
        surfaceVariant = Color(p.surfaceContainer),
        onSurfaceVariant = Color(p.inkSecondary),
        surfaceContainerLowest = Color(p.background),
        surfaceContainerLow = Color(p.surface),
        surfaceContainer = Color(p.surfaceContainer),
        surfaceContainerHigh = Color(p.surfaceHigh),
        surfaceContainerHighest = Color(0xFF272B36L),
        outline = Color(p.border),
        outlineVariant = Color(p.border),
        error = Color(p.error),
        onError = Color(p.onError)
    )
}

val LocalHabitatRpgPalette = staticCompositionLocalOf { TownSunlightPalette }

/**
 * Provides the semantic two-mood RPG palette for Shop/Town vs. Dungeon/Boss subtrees
 * without overriding the user's global core theme.
 */
@Composable
fun HabitatRpgMoodSurface(
    mood: HabitatRpgMood,
    content: @Composable () -> Unit
) {
    val palette = when (mood) {
        HabitatRpgMood.TOWN_SUNLIGHT -> TownSunlightPalette
        HabitatRpgMood.TORCHSTONE_CAVERN -> TorchstoneCavernPalette
    }
    CompositionLocalProvider(LocalHabitatRpgPalette provides palette, content = content)
}
