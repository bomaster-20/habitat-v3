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
}
