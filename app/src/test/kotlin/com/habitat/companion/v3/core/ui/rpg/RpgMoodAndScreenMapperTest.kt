package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RpgMoodAndScreenMapperTest {

    @Test
    fun everyRpgDestinationMapsToExactTwoMoodPalette() {
        val townDestinations = listOf(
            RpgScreenDestination.JOURNEY,
            RpgScreenDestination.SHOP,
            RpgScreenDestination.FORGE,
            RpgScreenDestination.RELICS,
            RpgScreenDestination.SKILL_TREE
        )
        townDestinations.forEach { dest ->
            assertEquals("Expected TOWN_SUNLIGHT for $dest", HabitatRpgMood.TOWN_SUNLIGHT, RpgMoodAndScreenMapper.moodForDestination(dest))
        }

        val cavernDestinations = listOf(
            RpgScreenDestination.DUNGEON_MAP,
            RpgScreenDestination.BOSS_ARENA,
            RpgScreenDestination.COMBAT,
            RpgScreenDestination.RUN_RECAP
        )
        cavernDestinations.forEach { dest ->
            assertEquals("Expected TORCHSTONE_CAVERN for $dest", HabitatRpgMood.TORCHSTONE_CAVERN, RpgMoodAndScreenMapper.moodForDestination(dest))
        }
    }

    @Test
    fun synergyBuffBadgesHonestLabelingWhenHooksUnwired() {
        val buffs = SynergyTransientBuffs(
            recallChainXpBonusDelta = 0.10,
            financeDividendGoldBonusDelta = 0.05,
            fitnessCombatAttackDelta = 0.08,
            fitnessDefenseDelta = 0.04
        )
        val pending = RpgMoodAndScreenMapper.synergyBuffBadges(buffs, liveHooksWired = false)
        assertEquals(3, pending.size)
        pending.forEach { badge ->
            assertEquals(RpgBuffLiveState.COMPUTED_PENDING_HOOK, badge.liveState)
            assertTrue(badge.detail.contains("pending live hook", ignoreCase = true))
        }

        val wired = RpgMoodAndScreenMapper.synergyBuffBadges(buffs, liveHooksWired = true)
        wired.forEach { badge ->
            assertEquals(RpgBuffLiveState.ACTIVE_LIVE, badge.liveState)
            assertTrue(badge.detail.contains("Active", ignoreCase = true))
        }
    }

    @Test
    fun hitImpactAndAutoHideAndStoppingCueRulesWorkCorrectly() {
        assertTrue(RpgMoodAndScreenMapper.shouldTriggerHitImpact(lastHitKey = 1, lastHitDamage = 15, reducedMotion = false))
        assertFalse(RpgMoodAndScreenMapper.shouldTriggerHitImpact(lastHitKey = 1, lastHitDamage = 15, reducedMotion = true))
        assertFalse(RpgMoodAndScreenMapper.shouldTriggerHitImpact(lastHitKey = 0, lastHitDamage = 15, reducedMotion = false))

        assertTrue(RpgMoodAndScreenMapper.shouldAutoHideChrome("COMBAT_ARENA_OVERLAY"))
        assertTrue(RpgMoodAndScreenMapper.shouldAutoHideChrome("WRAPPED_OVERLAY"))
        assertTrue(RpgMoodAndScreenMapper.shouldAutoHideChrome("GAMBLING_OVERLAY"))
        assertFalse(RpgMoodAndScreenMapper.shouldAutoHideChrome("TODAY"))

        assertFalse(RpgMoodAndScreenMapper.combatStoppingCueNeeded(CombatStatus.IN_PROGRESS))
        assertTrue(RpgMoodAndScreenMapper.combatStoppingCueNeeded(CombatStatus.VICTORY))
        assertTrue(RpgMoodAndScreenMapper.combatStoppingCueNeeded(CombatStatus.DEFEAT))
        assertTrue(RpgMoodAndScreenMapper.enemyIntentLabel(EnemyKind.CRITTER, 2).contains("2 turns"))
    }
}
