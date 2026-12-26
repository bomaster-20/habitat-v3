package com.habitat.companion.v3.core.ui.synergy

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SynergyHookBridgeTest {

    @Test
    fun unboundBridge_returnsUnmodifiedSanitizedBaseConfigsWithoutCrash() {
        val bridge = SynergyHookBridge()
        assertFalse(bridge.isBound)

        val baseReward = RpgRewardConfig(xpMultiplier = 1.0, goldMultiplier = 1.0, penaltyMultiplier = 1.0)
        val baseBoss = BossConfig(damageMultiplier = 1.0)
        val baseDungeon = DungeonConfig(shrineHealPercent = 25, trapDamagePercent = 12)
        val baseCombat = CombatConfig(attackMultiplier = 1.0, defenseMultiplier = 1.0)

        assertEquals(baseReward.sanitized(), bridge.effectiveRewardConfig(baseReward))
        assertEquals(baseBoss.sanitized(), bridge.effectiveBossConfig(baseBoss))
        assertEquals(baseDungeon.sanitized(), bridge.effectiveDungeonConfig(baseDungeon))
        assertEquals(baseCombat.sanitized(), bridge.effectiveCombatConfig(baseCombat))
    }

    @Test
    fun boundBridge_returnsLiveAdjustedConfigsOnlyWhenBothModulesEnabled() {
        var synergyEnabled = false
        var rpgEnabled = false
        val bridge = SynergyHookBridge(
            isSynergyEnabledProvider = { synergyEnabled },
            isRpgEnabledProvider = { rpgEnabled }
        )

        bridge.bind(
            effectiveReward = { it.copy(xpMultiplier = 1.25, goldMultiplier = 1.15) },
            effectiveBoss = { it.copy(damageMultiplier = 1.20) },
            effectiveDungeon = { it.copy(shrineHealPercent = 35, trapDamagePercent = 8) },
            effectiveCombat = { it.copy(attackMultiplier = 1.12, defenseMultiplier = 1.08) }
        )
        assertTrue(bridge.isBound)

        val baseReward = RpgRewardConfig(xpMultiplier = 1.0, goldMultiplier = 1.0)
        val baseBoss = BossConfig(damageMultiplier = 1.0)
        val baseDungeon = DungeonConfig(shrineHealPercent = 25, trapDamagePercent = 12)
        val baseCombat = CombatConfig(attackMultiplier = 1.0, defenseMultiplier = 1.0)

        // Both OFF -> unmodified base
        assertEquals(1.0, bridge.effectiveRewardConfig(baseReward).xpMultiplier, 0.0001)
        assertEquals(1.0, bridge.effectiveBossConfig(baseBoss).damageMultiplier, 0.0001)
        assertEquals(25, bridge.effectiveDungeonConfig(baseDungeon).shrineHealPercent)
        assertEquals(1.0, bridge.effectiveCombatConfig(baseCombat).attackMultiplier, 0.0001)

        // Only Synergy ON, RPG OFF -> unmodified base
        synergyEnabled = true
        rpgEnabled = false
        assertEquals(1.0, bridge.effectiveRewardConfig(baseReward).goldMultiplier, 0.0001)
        assertEquals(12, bridge.effectiveDungeonConfig(baseDungeon).trapDamagePercent)

        // Only RPG ON, Synergy OFF -> unmodified base
        synergyEnabled = false
        rpgEnabled = true
        assertEquals(1.0, bridge.effectiveBossConfig(baseBoss).damageMultiplier, 0.0001)
        assertEquals(1.0, bridge.effectiveCombatConfig(baseCombat).defenseMultiplier, 0.0001)

        // Both ON -> live effective configs returned without mutating base
        synergyEnabled = true
        rpgEnabled = true
        assertEquals(1.25, bridge.effectiveRewardConfig(baseReward).xpMultiplier, 0.0001)
        assertEquals(1.15, bridge.effectiveRewardConfig(baseReward).goldMultiplier, 0.0001)
        assertEquals(1.20, bridge.effectiveBossConfig(baseBoss).damageMultiplier, 0.0001)
        assertEquals(35, bridge.effectiveDungeonConfig(baseDungeon).shrineHealPercent)
        assertEquals(8, bridge.effectiveDungeonConfig(baseDungeon).trapDamagePercent)
        assertEquals(1.12, bridge.effectiveCombatConfig(baseCombat).attackMultiplier, 0.0001)
        assertEquals(1.08, bridge.effectiveCombatConfig(baseCombat).defenseMultiplier, 0.0001)

        // Original base instances untouched (anti-compound guarantee)
        assertEquals(1.0, baseReward.xpMultiplier, 0.0001)
        assertEquals(1.0, baseBoss.damageMultiplier, 0.0001)
        assertEquals(25, baseDungeon.shrineHealPercent)
        assertEquals(1.0, baseCombat.attackMultiplier, 0.0001)
    }

    @Test
    fun gamblingDefaultIsolationRemainsIntact() {
        assertFalse(GamblingConfig().gamblingEnabled)
    }
}
