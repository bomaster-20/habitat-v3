package com.habitat.companion.v3.core.domain.rpg.combat

import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure deterministic turn-based dungeon combat resolver (Wave 10D).
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO unseeded Random, ZERO org.json.
 */
object CombatEngine {

    val combatNodeTypes: Set<DungeonNodeType> = setOf(
        DungeonNodeType.COMBAT,
        DungeonNodeType.CRITTER,
        DungeonNodeType.ACT_BOSS_GATE
    )

    fun startEncounter(
        trigger: PendingNodeTrigger,
        graphId: String,
        heroSnapshot: RpgCoreSnapshot,
        config: CombatConfig = CombatConfig(),
        nowEpochMs: Long
    ): CombatSessionState? {
        if (trigger.nodeType !in combatNodeTypes) return null
        val cfg = config.sanitized()
        val enemy = EnemyAndCritterCatalog.spawnEnemy(
            trigger = trigger,
            prestigeCycle = trigger.prestigeCycle,
            config = cfg
        )
        val startHp = heroSnapshot.currentHp.coerceIn(1, heroSnapshot.maxHp.coerceAtLeast(1))
        val startMana = heroSnapshot.currentMana.coerceIn(0, heroSnapshot.maxMana.coerceAtLeast(0))
        val sessionId = "cmb_${graphId}_${trigger.nodeId}"
        val openerLog = CombatLogEntry(
            turnNumber = 0,
            actor = "SYSTEM",
            summary = if (enemy.kind == EnemyKind.CRITTER) {
                "Spotted elusive ${enemy.name}! (${enemy.escapeTurnsRemaining} turns before escape)"
            } else {
                "Encountered ${enemy.name} (${enemy.title})."
            }
        )
        return CombatSessionState(
            sessionId = sessionId,
            graphId = graphId,
            nodeId = trigger.nodeId,
            nodeType = trigger.nodeType,
            rewardSeed = trigger.rewardSeed,
            heroLevel = heroSnapshot.level.coerceAtLeast(1),
            enemy = enemy,
            turnNumber = 1,
            heroHpAtStart = startHp,
            heroCurrentHp = startHp,
            heroMaxHp = heroSnapshot.maxHp.coerceAtLeast(1),
            heroManaAtStart = startMana,
            heroCurrentMana = startMana,
            heroMaxMana = heroSnapshot.maxMana.coerceAtLeast(0),
            heroShield = 0,
            heroDefending = false,
            status = CombatStatus.IN_PROGRESS,
            startedAtEpochMs = nowEpochMs,
            finishedAtEpochMs = null,
            rewardBundle = null,
            log = listOf(openerLog)
        )
    }

    fun executeTurn(
        session: CombatSessionState?,
        action: CombatAction,
        config: CombatConfig = CombatConfig(),
        nowEpochMs: Long
    ): CombatTurnResult {
        if (session == null) return CombatTurnResult.NoActiveSession
        if (session.status != CombatStatus.IN_PROGRESS) {
            return CombatTurnResult.CombatAlreadyFinished(session.status)
        }
        val cfg = config.sanitized()
        val rng = Random(session.rewardSeed + session.turnNumber.toLong() * 7919L)

        var heroHp = session.heroCurrentHp
        var heroMana = session.heroCurrentMana
        var heroShield = session.heroShield
        var heroDefending = false
        var enemy = session.enemy
        val turnLogs = mutableListOf<CombatLogEntry>()
        val turn = session.turnNumber

        val rawHeroAtk = (cfg.heroBaseAttack + (session.heroLevel - 1) * cfg.heroAttackPerLevel) * cfg.attackMultiplier
        val rawHeroDef = (cfg.heroBaseDefense + (session.heroLevel - 1) * cfg.heroDefensePerLevel) * cfg.defenseMultiplier

        when (action) {
            CombatAction.ATTACK -> {
                val (dmg, crit) = computeStrikeDamage(rawHeroAtk, enemy.defense, 1.0, cfg, rng)
                enemy = enemy.copy(currentHp = (enemy.currentHp - dmg).coerceAtLeast(0))
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "HERO",
                    summary = if (crit) "Critical hit for $dmg!" else "Struck ${enemy.name} for $dmg.",
                    damageDealt = dmg,
                    wasCrit = crit
                )
            }

            CombatAction.SKILL_POWER_STRIKE -> {
                val def = cfg.skillDef(action)!!
                if (heroMana < def.manaCost) {
                    return CombatTurnResult.InsufficientMana(heroMana, def.manaCost)
                }
                heroMana -= def.manaCost
                val (dmg, crit) = computeStrikeDamage(rawHeroAtk, enemy.defense, def.damageMultiplier, cfg, rng)
                enemy = enemy.copy(currentHp = (enemy.currentHp - dmg).coerceAtLeast(0))
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "HERO",
                    summary = if (crit) "Power Strike CRIT for $dmg!" else "Power Strike hit for $dmg.",
                    damageDealt = dmg,
                    wasCrit = crit
                )
            }

            CombatAction.SKILL_GUARD_PULSE -> {
                val def = cfg.skillDef(action)!!
                if (heroMana < def.manaCost) {
                    return CombatTurnResult.InsufficientMana(heroMana, def.manaCost)
                }
                heroMana -= def.manaCost
                heroShield += def.shieldAmount
                val (dmg, crit) = computeStrikeDamage(rawHeroAtk, enemy.defense, def.damageMultiplier, cfg, rng)
                enemy = enemy.copy(currentHp = (enemy.currentHp - dmg).coerceAtLeast(0))
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "HERO",
                    summary = "Guard Pulse (+${def.shieldAmount} shield, $dmg dmg).",
                    damageDealt = dmg,
                    wasCrit = crit
                )
            }

            CombatAction.SKILL_MENDING_SPARK -> {
                val def = cfg.skillDef(action)!!
                if (heroMana < def.manaCost) {
                    return CombatTurnResult.InsufficientMana(heroMana, def.manaCost)
                }
                heroMana -= def.manaCost
                val heal = (session.heroMaxHp * (def.healPercentOfMaxHp / 100.0)).roundToInt().coerceAtLeast(1)
                val before = heroHp
                heroHp = (heroHp + heal).coerceAtMost(session.heroMaxHp)
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "HERO",
                    summary = "Mending Spark restored ${heroHp - before} HP.",
                    healAmount = heroHp - before
                )
            }

            CombatAction.DEFEND -> {
                heroDefending = true
                val beforeMana = heroMana
                heroMana = (heroMana + cfg.defendManaRegen).coerceAtMost(session.heroMaxMana)
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "HERO",
                    summary = "Braced defensively (+${heroMana - beforeMana} Mana)."
                )
            }

            CombatAction.FLEE -> {
                val guaranteedEscape = heroHp <= (session.heroMaxHp * 0.20) || turn >= 3
                val escaped = guaranteedEscape || rng.nextDouble() < cfg.fleeSuccessChance
                if (escaped) {
                    turnLogs += CombatLogEntry(
                        turnNumber = turn,
                        actor = "HERO",
                        summary = "Disengaged cleanly from ${enemy.name}."
                    )
                    return CombatTurnResult.Updated(
                        session.copy(
                            enemy = enemy,
                            heroCurrentHp = heroHp,
                            heroCurrentMana = heroMana,
                            heroShield = heroShield,
                            heroDefending = false,
                            status = CombatStatus.FLED,
                            finishedAtEpochMs = nowEpochMs,
                            rewardBundle = null,
                            log = (session.log + turnLogs).takeLast(cfg.maxLogEntries)
                        )
                    )
                } else {
                    turnLogs += CombatLogEntry(
                        turnNumber = turn,
                        actor = "HERO",
                        summary = "Attempted to flee but ${enemy.name} blocked the exit."
                    )
                }
            }
        }

        // Victory check — skip enemy counterattack.
        if (enemy.currentHp <= 0) {
            val bundle = CombatRewardBundle(
                xpReward = enemy.xpReward,
                goldReward = enemy.goldReward,
                relicShardHint = enemy.relicShardHint,
                referenceId = "combat:${session.graphId}:${session.nodeId}"
            )
            turnLogs += CombatLogEntry(
                turnNumber = turn,
                actor = "SYSTEM",
                summary = "Victory over ${enemy.name}! (+${bundle.xpReward} XP, +${bundle.goldReward} Gold" +
                    (if (bundle.relicShardHint > 0) ", +${bundle.relicShardHint} shard hint)" else ")")
            )
            return CombatTurnResult.Updated(
                session.copy(
                    enemy = enemy,
                    heroCurrentHp = heroHp,
                    heroCurrentMana = heroMana,
                    heroShield = 0,
                    heroDefending = false,
                    status = CombatStatus.VICTORY,
                    finishedAtEpochMs = nowEpochMs,
                    rewardBundle = bundle,
                    log = (session.log + turnLogs).takeLast(cfg.maxLogEntries)
                )
            )
        }

        // Critter escape countdown check (non-lethal, small consolation XP).
        if (enemy.kind == EnemyKind.CRITTER && enemy.escapeTurnsRemaining != null) {
            val remainingTurns = (enemy.escapeTurnsRemaining - 1).coerceAtLeast(0)
            enemy = enemy.copy(escapeTurnsRemaining = remainingTurns)
            if (remainingTurns == 0) {
                val consolationXp = (enemy.xpReward * 0.25).roundToInt().coerceAtLeast(1)
                val bundle = CombatRewardBundle(
                    xpReward = consolationXp,
                    goldReward = 0,
                    relicShardHint = 0,
                    referenceId = "combat:${session.graphId}:${session.nodeId}"
                )
                turnLogs += CombatLogEntry(
                    turnNumber = turn,
                    actor = "ENEMY",
                    summary = "${enemy.name} bolted into the shadows! (+$consolationXp consolation XP)"
                )
                return CombatTurnResult.Updated(
                    session.copy(
                        enemy = enemy,
                        heroCurrentHp = heroHp,
                        heroCurrentMana = heroMana,
                        heroShield = 0,
                        heroDefending = false,
                        status = CombatStatus.CRITTER_ESCAPED,
                        finishedAtEpochMs = nowEpochMs,
                        rewardBundle = bundle,
                        log = (session.log + turnLogs).takeLast(cfg.maxLogEntries)
                    )
                )
            }
        }

        // Enemy counterattack.
        val rawIncoming = (enemy.attack - rawHeroDef).coerceAtLeast(1.0)
        val afterDefend = if (heroDefending) rawIncoming * cfg.defendDamageFactor else rawIncoming
        val preShieldDmg = afterDefend.roundToInt().coerceAtLeast(1)
        val absorbed = minOf(heroShield, preShieldDmg)
        heroShield = (heroShield - absorbed).coerceAtLeast(0)
        val actualDmg = (preShieldDmg - absorbed).coerceAtLeast(0)
        heroHp = (heroHp - actualDmg).coerceAtLeast(0)

        turnLogs += CombatLogEntry(
            turnNumber = turn,
            actor = "ENEMY",
            summary = if (absorbed > 0) {
                "${enemy.name} struck for $preShieldDmg ($absorbed absorbed, $actualDmg taken)."
            } else {
                "${enemy.name} struck for $actualDmg."
            },
            damageDealt = actualDmg
        )

        val status = if (heroHp <= 0) CombatStatus.DEFEAT else CombatStatus.IN_PROGRESS
        val finishedAt = if (status == CombatStatus.DEFEAT) nowEpochMs else null
        if (status == CombatStatus.DEFEAT) {
            turnLogs += CombatLogEntry(
                turnNumber = turn,
                actor = "SYSTEM",
                summary = "Downed by ${enemy.name}. 48h recovery window initiated."
            )
        }

        return CombatTurnResult.Updated(
            session.copy(
                enemy = enemy,
                turnNumber = if (status == CombatStatus.IN_PROGRESS) turn + 1 else turn,
                heroCurrentHp = heroHp,
                heroCurrentMana = heroMana,
                heroShield = heroShield,
                heroDefending = false,
                status = status,
                finishedAtEpochMs = finishedAt,
                rewardBundle = null,
                log = (session.log + turnLogs).takeLast(cfg.maxLogEntries)
            )
        )
    }

    private fun computeStrikeDamage(
        rawAttack: Double,
        enemyDefense: Int,
        multiplier: Double,
        config: CombatConfig,
        rng: Random
    ): Pair<Int, Boolean> {
        val crit = rng.nextDouble() < config.critChance
        val scaled = rawAttack * multiplier * (if (crit) config.critMultiplier else 1.0)
        val net = (scaled - enemyDefense).roundToInt().coerceAtLeast(1)
        return net to crit
    }
}
