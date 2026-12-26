package com.habitat.companion.v3.core.design.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatColorTokensTest {

    private fun assertContrast(label: String, fg: Long, bg: Long) {
        val ratio = HabitatColorTokens.contrastRatio(fg, bg)
        assertTrue(
            "$label contrast $ratio is below WCAG AA ${HabitatColorTokens.MIN_WCAG_TEXT_CONTRAST}:1 " +
                "(fg=0x${fg.toString(16)}, bg=0x${bg.toString(16)})",
            ratio >= HabitatColorTokens.MIN_WCAG_TEXT_CONTRAST
        )
    }

    @Test
    fun lightCorePalette_meetsWcagAaAcrossAllTextAndAccentPairings() {
        val p = HabitatColorTokens.LightCoreHex
        assertContrast("Light inkPrimary/background", p.inkPrimary, p.background)
        assertContrast("Light inkPrimary/surface", p.inkPrimary, p.surface)
        assertContrast("Light inkPrimary/surfaceContainer", p.inkPrimary, p.surfaceContainer)
        assertContrast("Light inkSecondary/background", p.inkSecondary, p.background)
        assertContrast("Light inkSecondary/surface", p.inkSecondary, p.surface)
        assertContrast("Light inkSecondary/surfaceContainer", p.inkSecondary, p.surfaceContainer)
        assertContrast("Light onPrimary/primary", p.onPrimary, p.primary)
        assertContrast("Light onPrimaryContainer/primaryContainer", p.onPrimaryContainer, p.primaryContainer)
        assertContrast("Light onSecondary/secondary", p.onSecondary, p.secondary)
        assertContrast("Light onSecondaryContainer/secondaryContainer", p.onSecondaryContainer, p.secondaryContainer)
        assertContrast("Light onError/error", p.onError, p.error)
    }

    @Test
    fun darkCorePalette_meetsWcagAaAcrossAllTextAndAccentPairings() {
        val p = HabitatColorTokens.DarkCoreHex
        assertContrast("Dark inkPrimary/background", p.inkPrimary, p.background)
        assertContrast("Dark inkPrimary/surface", p.inkPrimary, p.surface)
        assertContrast("Dark inkPrimary/surfaceContainer", p.inkPrimary, p.surfaceContainer)
        assertContrast("Dark inkSecondary/background", p.inkSecondary, p.background)
        assertContrast("Dark inkSecondary/surface", p.inkSecondary, p.surface)
        assertContrast("Dark inkSecondary/surfaceContainer", p.inkSecondary, p.surfaceContainer)
        assertContrast("Dark onPrimary/primary", p.onPrimary, p.primary)
        assertContrast("Dark onPrimaryContainer/primaryContainer", p.onPrimaryContainer, p.primaryContainer)
        assertContrast("Dark onSecondary/secondary", p.onSecondary, p.secondary)
        assertContrast("Dark onSecondaryContainer/secondaryContainer", p.onSecondaryContainer, p.secondaryContainer)
        assertContrast("Dark onError/error", p.onError, p.error)
    }

    @Test
    fun townSunlightPalette_meetsWcagAaAcrossTextAccentsAndElements() {
        val p = HabitatColorTokens.TownSunlightHex
        assertContrast("Town inkPrimary/background", p.inkPrimary, p.background)
        assertContrast("Town inkPrimary/surface", p.inkPrimary, p.surface)
        assertContrast("Town inkPrimary/surfaceContainer", p.inkPrimary, p.surfaceContainer)
        assertContrast("Town inkSecondary/background", p.inkSecondary, p.background)
        assertContrast("Town inkSecondary/surfaceContainer", p.inkSecondary, p.surfaceContainer)
        assertContrast("Town onAccentPrimary/accentPrimary", p.onAccentPrimary, p.accentPrimary)
        assertContrast("Town onAccentSecondary/accentSecondary", p.onAccentSecondary, p.accentSecondary)
        assertContrast("Town ember/surface", p.ember, p.surface)
        assertContrast("Town frost/surface", p.frost, p.surface)
        assertContrast("Town arcane/surface", p.arcane, p.surface)
        assertContrast("Town verdant/surface", p.verdant, p.surface)
        assertContrast("Town shield/surface", p.shield, p.surface)
        assertContrast("Town warning/surface", p.warning, p.surface)
        assertContrast("Town danger/surface", p.danger, p.surface)
    }

    @Test
    fun torchstoneCavernPalette_meetsWcagAaAcrossTextAccentsAndElements() {
        val p = HabitatColorTokens.TorchstoneCavernHex
        assertContrast("Cavern inkPrimary/background", p.inkPrimary, p.background)
        assertContrast("Cavern inkPrimary/surface", p.inkPrimary, p.surface)
        assertContrast("Cavern inkPrimary/surfaceElevated", p.inkPrimary, p.surfaceElevated)
        assertContrast("Cavern inkSecondary/background", p.inkSecondary, p.background)
        assertContrast("Cavern inkSecondary/surfaceContainer", p.inkSecondary, p.surfaceContainer)
        assertContrast("Cavern onAccentPrimary/accentPrimary", p.onAccentPrimary, p.accentPrimary)
        assertContrast("Cavern onAccentSecondary/accentSecondary", p.onAccentSecondary, p.accentSecondary)
        assertContrast("Cavern ember/surface", p.ember, p.surface)
        assertContrast("Cavern frost/surface", p.frost, p.surface)
        assertContrast("Cavern arcane/surface", p.arcane, p.surface)
        assertContrast("Cavern verdant/surface", p.verdant, p.surface)
        assertContrast("Cavern shield/surface", p.shield, p.surface)
        assertContrast("Cavern warning/surface", p.warning, p.surface)
        assertContrast("Cavern danger/surface", p.danger, p.surface)
    }
}
