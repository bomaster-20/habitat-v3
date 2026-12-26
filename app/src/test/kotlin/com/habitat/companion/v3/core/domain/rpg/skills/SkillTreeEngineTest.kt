package com.habitat.companion.v3.core.domain.rpg.skills

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillTreeEngineTest {

    @Test
    fun defaultCatalog_passesAllDagInvariants() {
        val errors = DefaultSkillTreeCatalog.validateSkillTreeInvariants()
        assertTrue("Expected zero DAG invariant errors, got: $errors", errors.isEmpty())
    }

    @Test
    fun validator_rejectsCycleInSyntheticGraph() {
        val cyclic = DefaultSkillTreeCatalog.nodes.toMutableList()
        cyclic[0] = cyclic[0].copy(prerequisiteIds = listOf("focus_t2_deep_block"))
        val errors = DefaultSkillTreeCatalog.validateSkillTreeInvariants(cyclic)
        assertTrue(errors.any { it.contains("Cycle detected", ignoreCase = true) })
    }

    @Test
    fun prereqGating_enforcesAnyForTier3AndAllForDiamondCapstone() {
        val nodes = DefaultSkillTreeCatalog.nodes
        // Missing Tier 1 -> Tier 2 rejected
        val missingRoot = SkillTreeEngine.attemptUnlock(nodes, emptySet(), heroLevel = 10, nodeId = "focus_t2_deep_block")
        assertTrue(missingRoot is SkillUnlockResult.PrerequisitesNotMet)

        // Unlock Tier 1 + ONE Tier 2 fork -> Tier 3 (ANY) unlocks!
        val withOneFork = setOf("focus_t1_anchor", "focus_t2_deep_block")
        val tier3 = SkillTreeEngine.attemptUnlock(nodes, withOneFork, heroLevel = 10, nodeId = "focus_t3_flow_cadence")
        assertTrue(tier3 is SkillUnlockResult.Unlocked)

        // Tier 4 capstone (ALL) rejects when only one Tier 2 fork + Tier 3 are unlocked.
        val missingOtherFork = setOf("focus_t1_anchor", "focus_t2_deep_block", "focus_t3_flow_cadence")
        val capstoneDenied = SkillTreeEngine.attemptUnlock(nodes, missingOtherFork, heroLevel = 10, nodeId = "focus_t4_iron_monk")
        assertTrue(capstoneDenied is SkillUnlockResult.PrerequisitesNotMet)
        assertEquals(listOf("focus_t2_proof_rigor"), (capstoneDenied as SkillUnlockResult.PrerequisitesNotMet).missingIds)

        // Once ALL 3 parents are unlocked, capstone succeeds (costs 2 SP).
        val allParents = missingOtherFork + "focus_t2_proof_rigor"
        val capstoneOk = SkillTreeEngine.attemptUnlock(nodes, allParents, heroLevel = 10, nodeId = "focus_t4_iron_monk")
        assertTrue(capstoneOk is SkillUnlockResult.Unlocked)
        assertEquals(2, (capstoneOk as SkillUnlockResult.Unlocked).spentCost)
    }

    @Test
    fun skillPointEconomy_handlesLevelingInsufficientAndDoubleUnlock() {
        assertEquals(0, SkillTreeEngine.computeEarnedSkillPoints(heroLevel = 1))
        assertEquals(4, SkillTreeEngine.computeEarnedSkillPoints(heroLevel = 5))

        // Level 1 -> 0 SP -> insufficient
        val noSp = SkillTreeEngine.attemptUnlock(unlockedNodeIds = emptySet(), heroLevel = 1, nodeId = "focus_t1_anchor")
        assertTrue(noSp is SkillUnlockResult.InsufficientSkillPoints)

        // Double unlock rejected cleanly
        val dup = SkillTreeEngine.attemptUnlock(unlockedNodeIds = setOf("focus_t1_anchor"), heroLevel = 5, nodeId = "focus_t1_anchor")
        assertTrue(dup is SkillUnlockResult.AlreadyUnlocked)

        // Unknown node rejected cleanly
        val missing = SkillTreeEngine.attemptUnlock(unlockedNodeIds = emptySet(), heroLevel = 5, nodeId = "does_not_exist")
        assertTrue(missing is SkillUnlockResult.NodeNotFound)
    }

    @Test
    fun modifiers_enforceHardSafetyClamps_andNeverCompoundWhenAppliedTwice() {
        val allIds = DefaultSkillTreeCatalog.nodes.map { it.nodeId }.toSet()
        val cfg = SkillTreeConfig()
        val mods = SkillTreeEngine.composeModifiers(unlockedNodeIds = allIds, config = cfg)

        // Safety bounds across all 25 nodes
        assertTrue(1.0 + mods.xpMultiplierBonus <= cfg.maxXpMultiplier)
        assertTrue(1.0 + mods.goldMultiplierBonus <= cfg.maxGoldMultiplier)
        assertTrue(1.0 + mods.penaltyMultiplierDelta >= cfg.minPenaltyMultiplier)
        assertTrue(1.0 + mods.bossDamageMultiplierBonus <= cfg.maxBossDamageMultiplier)
        assertTrue(1.0 + mods.attackMultiplierBonus <= cfg.maxAttackMultiplier)
        assertTrue(1.0 + mods.defenseMultiplierBonus <= cfg.maxDefenseMultiplier)
        assertTrue(mods.revealFullMapForScout)
        assertTrue(mods.ankiMasteryTag && mods.studyProofMasteryTag && mods.financeDividendTag)

        // Pure anti-compound check: applying twice to the SAME base produces identical output.
        val baseReward = RpgRewardConfig()
        val onceReward = mods.applyToRewardConfig(baseReward)
        val twiceReward = mods.applyToRewardConfig(baseReward)
        assertEquals(onceReward, twiceReward)
        assertTrue(onceReward.xpMultiplier <= cfg.maxXpMultiplier)
        assertTrue(onceReward.penaltyMultiplier >= cfg.minPenaltyMultiplier)

        val baseBoss = BossConfig()
        assertEquals(mods.applyToBossConfig(baseBoss), mods.applyToBossConfig(baseBoss))

        val baseDungeon = DungeonConfig()
        val effDungeon = mods.applyToDungeonConfig(baseDungeon)
        assertEquals(effDungeon, mods.applyToDungeonConfig(baseDungeon))
        assertTrue(effDungeon.shrineHealPercent <= cfg.maxShrineHealPercent)
        assertTrue(effDungeon.trapDamagePercent >= cfg.minTrapDamagePercent)

        val baseCombat = CombatConfig()
        val effCombat = mods.applyToCombatConfig(baseCombat)
        assertEquals(effCombat, mods.applyToCombatConfig(baseCombat))
        assertTrue(effCombat.critChance <= cfg.maxCritChance)
        assertTrue(effCombat.critMultiplier <= cfg.maxCritMultiplier)
        assertTrue(effCombat.fleeSuccessChance <= cfg.maxFleeSuccessChance)
        assertTrue(effCombat.permadeathGoldFeeRatio >= cfg.minPermadeathGoldFeeRatio)

        // Extreme hypothetical bonus still clamped cleanly!
        val absurd = RpgSkillModifierSnapshot(
            xpMultiplierBonus = 99.0,
            penaltyMultiplierDelta = -99.0,
            permadeathGoldFeeRatioDelta = -99.0
        )
        val clampedReward = absurd.applyToRewardConfig(baseReward)
        assertEquals(cfg.maxXpMultiplier, clampedReward.xpMultiplier, 1e-9)
        assertEquals(cfg.minPenaltyMultiplier, clampedReward.penaltyMultiplier, 1e-9)
        assertEquals(cfg.minPermadeathGoldFeeRatio, absurd.applyToCombatConfig(baseCombat).permadeathGoldFeeRatio, 1e-9)
    }

    @Test
    fun dungeonTacticsPathfinder_flipsRevealFullMapForScout() {
        val without = SkillTreeEngine.composeModifiers(unlockedNodeIds = setOf("dun_t1_keen_blade", "dun_t2_quick_step"))
        assertFalse(without.revealFullMapForScout)
        val with = SkillTreeEngine.composeModifiers(unlockedNodeIds = setOf("dun_t1_keen_blade", "dun_t2_quick_step", "dun_t3_pathfinder"))
        assertTrue(with.revealFullMapForScout)
    }

    @Test
    fun canRespec_handlesEmptyInsufficientGoldAndReady() {
        assertTrue(SkillTreeEngine.canRespec(emptySet(), goldBalance = 200) is SkillRespecResult.NothingToRespec)
        assertTrue(SkillTreeEngine.canRespec(setOf("focus_t1_anchor"), goldBalance = 49) is SkillRespecResult.InsufficientGold)
        assertNull(SkillTreeEngine.canRespec(setOf("focus_t1_anchor"), goldBalance = 50))
    }
}
