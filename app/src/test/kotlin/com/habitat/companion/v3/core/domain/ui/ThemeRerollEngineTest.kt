package com.habitat.companion.v3.core.domain.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRerollEngineTest {

    @Test
    fun reroll_isDeterministicForSameSeedAndVariesAcrossSeeds() {
        val a1 = ThemeRerollEngine.reroll(seed = 42L, preferDark = true)
        val a2 = ThemeRerollEngine.reroll(seed = 42L, preferDark = true)
        val b = ThemeRerollEngine.reroll(seed = 9999L, preferDark = true)

        assertEquals(a1, a2)
        assertNotEquals(a1.accentHex, b.accentHex)
    }

    @Test
    fun reroll_guaranteesWcagContrastAcrossFiftyDarkAndLightPalettes() {
        for (i in 1L..25L) {
            val dark = ThemeRerollEngine.reroll(seed = i * 7919L, preferDark = true, amoledBackground = (i % 2L == 0L))
            assertTrue(
                "Dark seed $i primary contrast ${dark.primaryContrastRatio} < 4.5",
                dark.primaryContrastRatio >= ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO
            )
            assertTrue(
                "Dark seed $i surface contrast ${dark.surfaceContrastRatio} < 4.5",
                dark.surfaceContrastRatio >= ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO
            )

            val light = ThemeRerollEngine.reroll(seed = i * 104729L, preferDark = false)
            assertTrue(
                "Light seed $i primary contrast ${light.primaryContrastRatio} < 4.5",
                light.primaryContrastRatio >= ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO
            )
            assertTrue(
                "Light seed $i surface contrast ${light.surfaceContrastRatio} < 4.5",
                light.surfaceContrastRatio >= ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO
            )
        }
    }

    @Test
    fun freshBuiltInDefaults_haveZeroUnlockedBossThemes() {
        assertTrue(HabitatUiConfig().unlockedBossThemeIds.isEmpty())
        assertEquals(2, HabitatBuiltInPresets.bossThemeSlots.size)
        assertEquals(4, HabitatBuiltInPresets.all.size)
    }

    @Test
    fun wcagContrastRatio_usesModern004045LinearizationThreshold() {
        val blackWhite = ThemeRerollEngine.contrastRatio(0xFF000000L, 0xFFFFFFFFL)
        assertEquals(21.0, blackWhite, 0.01)

        // 0x0A = 10/255 ≈ 0.0392157 (below 0.04045) -> linear 0.0392157 / 12.92 = 0.00303527
        // Ratio against pure black (L=0): (0.00303527 + 0.05) / 0.05 ≈ 1.0607
        val nearThreshold = ThemeRerollEngine.contrastRatio(0xFF0A0A0AL, 0xFF000000L)
        assertEquals(1.0607, nearThreshold, 0.002)

        // White vs pure black identical check
        val sameColor = ThemeRerollEngine.contrastRatio(0xFF123456L, 0xFF123456L)
        assertEquals(1.0, sameColor, 0.0001)
    }
}
