package com.habitat.companion.v3.core.domain.rpg.shop

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopAndRelicEngineTest {

    private val nowMs = 1_766_660_400_000L

    @Test
    fun defaultCatalog_passesAllInvariants() {
        val errors = DefaultShopAndRelicCatalog.validateCatalogInvariants()
        assertTrue("Expected zero catalog invariant errors, got: $errors", errors.isEmpty())
    }

    @Test
    fun syncCombatShardWatermark_addsDeltaOnce_andPreservesShardsOnCombatReset() {
        val (bal1, wm1) = ShopAndRelicEngine.syncCombatShardWatermark(currentCombatBank = 5, lastSeenWatermark = 0, currentShardBalance = 2)
        assertEquals(7, bal1)
        assertEquals(5, wm1)

        // Repeated read at same watermark -> zero double-claim.
        val (bal2, wm2) = ShopAndRelicEngine.syncCombatShardWatermark(currentCombatBank = 5, lastSeenWatermark = wm1, currentShardBalance = bal1)
        assertEquals(7, bal2)
        assertEquals(5, wm2)

        // Combat reset drops bank to 0 -> spendable balance preserved, watermark lowers cleanly.
        val (bal3, wm3) = ShopAndRelicEngine.syncCombatShardWatermark(currentCombatBank = 0, lastSeenWatermark = wm2, currentShardBalance = bal2)
        assertEquals(7, bal3)
        assertEquals(0, wm3)

        // Next combat gain after reset credits accurately.
        val (bal4, wm4) = ShopAndRelicEngine.syncCombatShardWatermark(currentCombatBank = 3, lastSeenWatermark = wm3, currentShardBalance = bal3)
        assertEquals(10, bal4)
        assertEquals(3, wm4)
    }

    @Test
    fun rollChestLoot_isDeterministicAndUsesUniqueReferenceId() {
        val trigger = PendingNodeTrigger("n4", DungeonNodeType.TREASURE_CHEST, rewardSeed = 777L, actIndex = 2, prestigeCycle = 1, triggeredAtEpochMs = nowMs)
        val a = ShopAndRelicEngine.rollChestLoot(trigger, "graph_a")!!
        val b = ShopAndRelicEngine.rollChestLoot(trigger, "graph_a")!!
        assertEquals(a, b)
        assertEquals("chest:graph_a:n4", a.referenceId)
        assertTrue(a.xpBonus > 0 && a.goldBonus > 0 && a.relicShardsBonus in 2..5)
    }

    @Test
    fun forgeRelic_createsAndUpgrades_andMysteryForgeAutoSalvagesMaxTier() {
        // Tier 0 -> Tier 1 (cost 4 for rel_amber_vial)
        val (r1, o1) = ShopAndRelicEngine.planDirectedForge("rel_amber_vial", emptyMap(), shardBalance = 30, nowEpochMs = nowMs)
        assertTrue(r1 is RelicForgeResult.ForgedNew && r1.newTier == 1 && r1.shardCost == 4)
        val map1 = mapOf("rel_amber_vial" to o1!!)

        // Tier 1 -> Tier 2 (cost ceil(4 * 1.5) = 6)
        val (r2, o2) = ShopAndRelicEngine.planDirectedForge("rel_amber_vial", map1, shardBalance = 26, nowEpochMs = nowMs + 1000L)
        assertTrue(r2 is RelicForgeResult.Upgraded && r2.newTier == 2 && r2.shardCost == 6)
        val map2 = mapOf("rel_amber_vial" to o2!!)

        // Tier 2 -> Tier 3 (cost 4 * 2 = 8)
        val (r3, o3) = ShopAndRelicEngine.planDirectedForge("rel_amber_vial", map2, shardBalance = 20, nowEpochMs = nowMs + 2000L)
        assertTrue(r3 is RelicForgeResult.Upgraded && r3.newTier == 3 && r3.shardCost == 8)
        val map3 = mapOf("rel_amber_vial" to o3!!)

        // Directed forge at max tier rejects safely without wasting shards.
        val (rMax, _) = ShopAndRelicEngine.planDirectedForge("rel_amber_vial", map3, shardBalance = 12, nowEpochMs = nowMs + 3000L)
        assertTrue(rMax is RelicForgeResult.AlreadyMaxTier)

        // Mystery forge when ALL relics are maxed Tier 3 auto-salvages for 50% of baseShardCost.
        val allMaxed = DefaultShopAndRelicCatalog.relics.associate { it.relicId to OwnedRelic(it.relicId, 3, nowMs, nowMs) }
        val (salvage, _) = ShopAndRelicEngine.planMysteryForge(seed = 42L, ownedRelics = allMaxed, shardBalance = 10, nowEpochMs = nowMs + 4000L)
        assertTrue(salvage is RelicForgeResult.SalvagedMaxTier)
        val sv = salvage as RelicForgeResult.SalvagedMaxTier
        assertEquals(6, sv.shardCost)
        assertTrue(sv.shardsRefunded >= 2)
        assertEquals(10 - sv.shardCost + sv.shardsRefunded, sv.newShardBalance)
    }

    @Test
    fun equippedOnlyRelicStacking_andCombinedAntiCompoundClamps() {
        val cfg = ShopAndRelicConfig()
        val owned = mapOf(
            "rel_sunlit_hourglass" to OwnedRelic("rel_sunlit_hourglass", 3, nowMs, nowMs),
            "rel_onyx_bookmark" to OwnedRelic("rel_onyx_bookmark", 3, nowMs, nowMs),
            "rel_gilded_ledger" to OwnedRelic("rel_gilded_ledger", 3, nowMs, nowMs),
            "rel_chalk_dust_compass" to OwnedRelic("rel_chalk_dust_compass", 3, nowMs, nowMs)
        )
        // Unequipped rel_chalk_dust_compass MUST contribute zero scout flag!
        val relicMods = ShopAndRelicEngine.composeRelicModifiers(
            ownedRelics = owned,
            equippedRelicIds = setOf("rel_sunlit_hourglass", "rel_onyx_bookmark", "rel_gilded_ledger"),
            config = cfg
        )
        assertTrue(!relicMods.revealFullMapForScout)
        assertTrue(relicMods.xpMultiplierBonus > 0.0)

        // Stack maxed 25-node skill tree + 3 maxed Epic relics -> still obeys combined hard ceilings!
        val allSkills = DefaultSkillTreeCatalog.nodes.map { it.nodeId }.toSet()
        val skillMods = SkillTreeEngine.composeModifiers(unlockedNodeIds = allSkills)
        val combined = ShopAndRelicEngine.composeCombinedModifiers(skillMods, relicMods, cfg, scoutChargeActive = false)

        val baseReward = RpgRewardConfig()
        val effReward1 = combined.applyToRewardConfig(baseReward)
        val effReward2 = combined.applyToRewardConfig(baseReward)
        assertEquals(effReward1, effReward2) // Pure & anti-compound!
        assertTrue(effReward1.xpMultiplier <= cfg.maxXpMultiplier)
        assertTrue(effReward1.goldMultiplier <= cfg.maxGoldMultiplier)
        assertTrue(effReward1.penaltyMultiplier >= cfg.minPenaltyMultiplier)

        val baseBoss = BossConfig()
        assertEquals(combined.applyToBossConfig(baseBoss), combined.applyToBossConfig(baseBoss))
        assertTrue(combined.applyToBossConfig(baseBoss).damageMultiplier <= cfg.maxBossDamageMultiplier)

        val baseDungeon = DungeonConfig()
        assertTrue(combined.applyToDungeonConfig(baseDungeon).shrineHealPercent <= cfg.maxShrineHealPercent)
        assertTrue(combined.applyToDungeonConfig(baseDungeon).trapDamagePercent >= cfg.minTrapDamagePercent)

        val baseCombat = CombatConfig()
        val effCombat = combined.applyToCombatConfig(baseCombat)
        assertTrue(effCombat.attackMultiplier <= cfg.maxAttackMultiplier)
        assertTrue(effCombat.defenseMultiplier <= cfg.maxDefenseMultiplier)
        assertTrue(effCombat.critChance <= cfg.maxCritChance)
        assertTrue(effCombat.critMultiplier <= cfg.maxCritMultiplier)
        assertTrue(effCombat.permadeathGoldFeeRatio >= cfg.minPermadeathGoldFeeRatio)
    }

    @Test
    fun consumableEffect_rejectsWastedPotionAtFullHpOrMana() {
        val hpPotion = DefaultShopAndRelicCatalog.shopItems.first { it.itemId == "item_hp_potion" }
        assertTrue(
            ShopAndRelicEngine.computeConsumableEffect(hpPotion, 100, 100, 50, 50, false, 0).isFailure
        )
        val heal = ShopAndRelicEngine.computeConsumableEffect(hpPotion, 50, 100, 50, 50, false, 0).getOrThrow()
        assertEquals(40, heal.hpToRestore)
    }
}
