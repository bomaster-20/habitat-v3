package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillTreeTest {

    @Test
    fun freshInstall_cannotUnlockWithZeroPoints() {
        val check = SkillTreeCatalog.checkUnlock("focus_01_clarity", emptySet(), availablePoints = 0)
        assertTrue(check is SkillUnlockCheck.InsufficientPoints)
        assertTrue(SkillTreeCatalog.unlock("focus_01_clarity", emptySet(), availablePoints = 0).isFailure)
    }

    @Test
    fun prerequisites_areStrictlyEnforced() {
        val check = SkillTreeCatalog.checkUnlock("focus_02_frog", emptySet(), availablePoints = 5)
        assertTrue(check is SkillUnlockCheck.MissingPrerequisites)
        assertTrue(SkillTreeCatalog.unlock("focus_02_frog", emptySet(), availablePoints = 5).isFailure)

        val apexCheck = SkillTreeCatalog.checkUnlock("res_04_apex", setOf("res_01_margin", "res_02_cache"), availablePoints = 10)
        assertTrue(apexCheck is SkillUnlockCheck.MissingPrerequisites)
    }

    @Test
    fun unlock_deductsExactCostOnce_andIsIdempotent() {
        val first = SkillTreeCatalog.unlock("focus_01_clarity", emptySet(), availablePoints = 3).getOrThrow()
        assertTrue(first.newlyUnlocked)
        assertEquals(2, first.remainingPoints)
        assertTrue("focus_01_clarity" in first.unlockedIds)

        val duplicate = SkillTreeCatalog.unlock("focus_01_clarity", first.unlockedIds, availablePoints = first.remainingPoints).getOrThrow()
        assertFalse(duplicate.newlyUnlocked)
        assertEquals(2, duplicate.remainingPoints)
        assertEquals(first.unlockedIds, duplicate.unlockedIds)
    }

    @Test
    fun modifiers_clampCleanlyWithinSafeBounds() {
        val huge = CombatModifierBundle(
            flatBaseDamageBonus = 999,
            frogDamageBonus = 999,
            prDamageBonus = 999,
            subtaskMicroDamage = 99,
            bonusStepEveryNTasks = 1,
            critPercentBonus = 500,
            lootCacheSkillPointBonus = 9
        ).clamped()
        assertEquals(CombatModifierBundle.MAX_FLAT_BASE_BONUS, huge.flatBaseDamageBonus)
        assertEquals(CombatModifierBundle.MAX_FROG_BONUS, huge.frogDamageBonus)
        assertEquals(CombatModifierBundle.MAX_PR_BONUS, huge.prDamageBonus)
        assertEquals(CombatModifierBundle.MAX_SUBTASK_MICRO_DAMAGE, huge.subtaskMicroDamage)
        assertEquals(2, huge.bonusStepEveryNTasks)
        assertEquals(CombatModifierBundle.MAX_CRIT_PERCENT_BONUS, huge.critPercentBonus)
        assertEquals(1, huge.lootCacheSkillPointBonus)

        val task = HabitatTask("t1", "Focus Frog", isFrog = true, createdAtEpochMs = 10L)
        val boosted = BossDamageEngine.calculateDamage(task, SkillTreeCatalog.aggregateModifiers(setOf("focus_01_clarity", "focus_02_frog")))
        // Standard Frog (20) + flat (2) + frog bonus (5) = 27
        assertEquals(27, boosted)
    }
}
