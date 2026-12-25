package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BossDamageEngineTest {

    private fun baseBoss(maxHp: Int = 100, currentHp: Int = maxHp, defeated: Boolean = false, resetCount: Int = 0) =
        BossState(
            id = "boss_1",
            name = "Weekly Boss",
            weekStartEpochDay = 20445L,
            maxHp = maxHp,
            currentHp = currentHp,
            defeated = defeated,
            resetCount = resetCount
        )

    @Test
    fun calculateDamage_appliesBaseFrogPrAndComboMultipliers() {
        assertEquals(10, BossDamageEngine.calculateDamage(HabitatTask("t1", "Normal")))
        assertEquals(20, BossDamageEngine.calculateDamage(HabitatTask("t2", "Frog", isFrog = true)))
        assertEquals(25, BossDamageEngine.calculateDamage(HabitatTask("t3", "PR", isPr = true)))
        assertEquals(30, BossDamageEngine.calculateDamage(HabitatTask("t4", "Frog PR", isFrog = true, isPr = true)))
    }

    @Test
    fun applyDamage_clampsHpAtZeroAndMarksDefeated() {
        val boss = baseBoss(maxHp = 50, currentHp = 15)
        val after = BossDamageEngine.applyDamage(boss, HabitatTask("t1", "Big Frog PR", isFrog = true, isPr = true))
        assertEquals(0, after.currentHp)
        assertTrue(after.defeated)
    }

    @Test
    fun resetExamWeekZeroPunishment_restoresHpAndIncrementsResetCountWithoutDebt() {
        val defeated = baseBoss(maxHp = 120, currentHp = 0, defeated = true, resetCount = 2)
        val resetCleared = BossDamageEngine.resetExamWeekZeroPunishment(
            boss = defeated,
            clearDefeatedFlag = true,
            newWeekStartEpochDay = 20452L
        )
        assertEquals(120, resetCleared.currentHp)
        assertFalse(resetCleared.defeated)
        assertEquals(3, resetCleared.resetCount)
        assertEquals(20452L, resetCleared.weekStartEpochDay)

        val resetKeptDefeat = BossDamageEngine.resetExamWeekZeroPunishment(
            boss = defeated,
            clearDefeatedFlag = false
        )
        assertEquals(120, resetKeptDefeat.currentHp)
        assertTrue(resetKeptDefeat.defeated)
        assertEquals(3, resetKeptDefeat.resetCount)
    }
}
