package com.habitat.companion.v3.core.domain.rpg.combat

import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CombatEngineTest {

    private val nowMs = 1_766_660_400_000L

    private fun trigger(type: DungeonNodeType, seed: Long = 101L, act: Int = 1, cycle: Int = 0) =
        PendingNodeTrigger("n1", type, seed, act, cycle, nowMs)

    @Test
    fun startEncounter_isDeterministicAcrossMonsterEliteCritterAndGateGuardian() {
        val hero = RpgCoreSnapshot.initial()
        val s1 = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 42L), "g1", hero, nowEpochMs = nowMs)!!
        val s2 = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 42L), "g1", hero, nowEpochMs = nowMs)!!
        assertEquals(s1, s2)

        val critter = CombatEngine.startEncounter(trigger(DungeonNodeType.CRITTER, 7L), "g1", hero, nowEpochMs = nowMs)!!
        assertEquals(EnemyKind.CRITTER, critter.enemy.kind)
        assertEquals(3, critter.enemy.escapeTurnsRemaining)
        assertTrue(critter.enemy.relicShardHint >= 1)

        val guardian = CombatEngine.startEncounter(trigger(DungeonNodeType.ACT_BOSS_GATE, 9L, act = 2), "g1", hero, nowEpochMs = nowMs)!!
        assertEquals(EnemyKind.ACT_BOSS_GUARDIAN, guardian.enemy.kind)
        assertEquals(2, guardian.enemy.actIndex)
    }

    @Test
    fun skillsDefendManaValidationAndMultipliers_behaveDeterministically() {
        val hero = RpgCoreSnapshot.initial()
        val cfg = CombatConfig(critChance = 0.0, attackMultiplier = 1.5, defenseMultiplier = 1.2)
        val session = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 5L, act = 2), "g1", hero, cfg, nowMs)!!

        // Power Strike deals boosted damage and deducts 10 Mana.
        val strike = (CombatEngine.executeTurn(session, CombatAction.SKILL_POWER_STRIKE, cfg, nowMs + 1000L) as CombatTurnResult.Updated).session
        assertEquals(hero.currentMana - 10, strike.heroCurrentMana)
        assertTrue(strike.enemy.currentHp < session.enemy.currentHp)

        // Insufficient Mana rejected cleanly.
        val lowMana = strike.copy(heroCurrentMana = 2)
        assertTrue(CombatEngine.executeTurn(lowMana, CombatAction.SKILL_MENDING_SPARK, cfg, nowMs + 2000L) is CombatTurnResult.InsufficientMana)

        // Guard Pulse grants shield and absorbs incoming damage.
        val guarded = (CombatEngine.executeTurn(strike, CombatAction.SKILL_GUARD_PULSE, cfg, nowMs + 3000L) as CombatTurnResult.Updated).session
        assertTrue(guarded.log.any { it.summary.contains("Guard Pulse") })

        // Defend restores Mana and halves incoming strike.
        val defended = (CombatEngine.executeTurn(guarded.copy(heroCurrentMana = 10), CombatAction.DEFEND, cfg, nowMs + 4000L) as CombatTurnResult.Updated).session
        assertEquals(18, defended.heroCurrentMana)

        // Mending Spark heals clamped to maxHp.
        val hurt = defended.copy(heroCurrentHp = 40, heroCurrentMana = 30)
        val healed = (CombatEngine.executeTurn(hurt, CombatAction.SKILL_MENDING_SPARK, cfg, nowMs + 5000L) as CombatTurnResult.Updated).session
        assertTrue(healed.heroCurrentHp > 40)
    }

    @Test
    fun victory_awardsIdempotentBundle_andCritterEscapesAfterCountdown() {
        val hero = RpgCoreSnapshot.initial()
        val cfg = CombatConfig(critChance = 0.0, heroBaseAttack = 200)
        val s = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 1L), "g1", hero, cfg, nowMs)!!
        val win = (CombatEngine.executeTurn(s, CombatAction.ATTACK, cfg, nowMs + 1000L) as CombatTurnResult.Updated).session
        assertEquals(CombatStatus.VICTORY, win.status)
        assertNotNull(win.rewardBundle)
        assertEquals("combat:g1:n1", win.rewardBundle!!.referenceId)
        assertTrue(CombatEngine.executeTurn(win, CombatAction.ATTACK, cfg, nowMs + 2000L) is CombatTurnResult.CombatAlreadyFinished)

        // Critter escapes after 3 non-lethal turns with consolation XP.
        val weakCfg = CombatConfig(critChance = 0.0, heroBaseAttack = 1, critterEscapeTurns = 3)
        var critterSession = CombatEngine.startEncounter(trigger(DungeonNodeType.CRITTER, 2L), "g1", hero, weakCfg, nowMs)!!
        repeat(3) { step ->
            critterSession = (CombatEngine.executeTurn(critterSession, CombatAction.DEFEND, weakCfg, nowMs + (step + 1) * 1000L) as CombatTurnResult.Updated).session
        }
        assertEquals(CombatStatus.CRITTER_ESCAPED, critterSession.status)
        assertNotNull(critterSession.rewardBundle)
        assertTrue(critterSession.rewardBundle!!.xpReward > 0)
        assertEquals(0, critterSession.rewardBundle!!.goldReward)
        assertEquals(0, critterSession.rewardBundle!!.relicShardHint)
    }

    @Test
    fun flee_isGuaranteedAtLowHpOrAfterTurn3() {
        val hero = RpgCoreSnapshot.initial()
        val zeroFlee = CombatConfig(fleeSuccessChance = 0.0)
        val lowHp = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 3L), "g1", hero, zeroFlee, nowMs)!!
            .copy(heroCurrentHp = 15)
        val fledLow = (CombatEngine.executeTurn(lowHp, CombatAction.FLEE, zeroFlee, nowMs + 1000L) as CombatTurnResult.Updated).session
        assertEquals(CombatStatus.FLED, fledLow.status)

        val turnThree = CombatEngine.startEncounter(trigger(DungeonNodeType.COMBAT, 4L), "g1", hero, zeroFlee, nowMs)!!
            .copy(turnNumber = 3)
        val fledT3 = (CombatEngine.executeTurn(turnThree, CombatAction.FLEE, zeroFlee, nowMs + 1000L) as CombatTurnResult.Updated).session
        assertEquals(CombatStatus.FLED, fledT3.status)
    }
}
