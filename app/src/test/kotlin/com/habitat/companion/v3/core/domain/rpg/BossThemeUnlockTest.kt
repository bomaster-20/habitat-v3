package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BossThemeUnlockTest {

    @Test
    fun zeroDefeats_unlocksNoBossThemes() {
        assertTrue(BossThemeUnlockResolver.resolveUnlockedThemeIds(0).isEmpty())
        val undefeatedBoss = BossState("b1", "Week 1", 20450L, 100, 100, defeated = false)
        assertTrue(BossThemeUnlockResolver.resolveUnlockedThemeIds(listOf(undefeatedBoss)).isEmpty())
    }

    @Test
    fun oneDefeat_unlocksObsidianEmberOnly() {
        val unlocked = BossThemeUnlockResolver.resolveUnlockedThemeIds(1)
        assertEquals(setOf(BossThemeUnlockResolver.THEME_OBSIDIAN_EMBER), unlocked)
    }

    @Test
    fun twoOrMoreDefeats_unlocksBothObsidianEmberAndLinenSage() {
        val expected = setOf(
            BossThemeUnlockResolver.THEME_OBSIDIAN_EMBER,
            BossThemeUnlockResolver.THEME_LINEN_SAGE
        )
        assertEquals(expected, BossThemeUnlockResolver.resolveUnlockedThemeIds(2))
        assertEquals(expected, BossThemeUnlockResolver.resolveUnlockedThemeIds(5))

        val b1 = BossState("b1", "W1", 20450L, 100, 0, defeated = true)
        val b2 = BossState("b2", "W2", 20457L, 120, 0, defeated = true)
        assertEquals(expected, BossThemeUnlockResolver.resolveUnlockedThemeIds(listOf(b1, b2)))
    }
}
