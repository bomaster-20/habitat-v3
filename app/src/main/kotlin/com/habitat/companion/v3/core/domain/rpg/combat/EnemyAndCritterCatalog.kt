package com.habitat.companion.v3.core.domain.rpg.combat

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Original, non-copyrighted Act 1-4 dungeon enemy, elite, critter, and gate guardian catalog.
 * Matches the quiet-iron aesthetic of DefaultBossCatalog.
 *
 * ZERO Android SDK imports, ZERO unseeded Random, ZERO wall-clock calls, ZERO org.json.
 */
object EnemyAndCritterCatalog {

    val standardMonsters: List<CombatEnemyTemplate> = listOf(
        // Act 1 — Foundations of Focus
        CombatEnemyTemplate("a1_m_dust_hound", "Dust Hound", "Scout of Scattered Mornings", EnemyKind.STANDARD_MONSTER, 1, 44, 10, 2, 24, 12, 0),
        CombatEnemyTemplate("a1_m_ink_wisp", "Ink Wisp", "Lingering Half-Draft", EnemyKind.STANDARD_MONSTER, 1, 38, 12, 1, 22, 10, 0),
        CombatEnemyTemplate("a1_m_brass_beetle", "Brass Beetle", "Slow Gear Crawler", EnemyKind.STANDARD_MONSTER, 1, 52, 9, 4, 26, 13, 0),
        // Act 2 — Trials of Endurance
        CombatEnemyTemplate("a2_m_silt_stalker", "Silt Stalker", "Weight of Midweek", EnemyKind.STANDARD_MONSTER, 2, 62, 13, 4, 32, 16, 0),
        CombatEnemyTemplate("a2_m_paper_shade", "Paper Shade", "Echo of Skimmed Lines", EnemyKind.STANDARD_MONSTER, 2, 56, 15, 3, 30, 15, 0),
        CombatEnemyTemplate("a2_m_rust_moth", "Rust Moth", "Boredom Wing", EnemyKind.STANDARD_MONSTER, 2, 58, 14, 4, 34, 17, 0),
        // Act 3 — Crucible of Mastery
        CombatEnemyTemplate("a3_m_shard_golem", "Shard Golem", "Heap of Missed Notes", EnemyKind.STANDARD_MONSTER, 3, 82, 17, 6, 42, 22, 0),
        CombatEnemyTemplate("a3_m_static_crow", "Static Crow", "Feedline Scavenger", EnemyKind.STANDARD_MONSTER, 3, 72, 19, 5, 40, 20, 0),
        CombatEnemyTemplate("a3_m_ash_scribe", "Ash Scribe", "Clerk of Shortcuts", EnemyKind.STANDARD_MONSTER, 3, 76, 18, 6, 44, 21, 0),
        // Act 4 — Citadel of Discipline
        CombatEnemyTemplate("a4_m_frost_sentinel", "Frost Sentinel", "Guard of Late Nights", EnemyKind.STANDARD_MONSTER, 4, 98, 22, 8, 52, 28, 0),
        CombatEnemyTemplate("a4_m_ember_knight", "Ember Knight", "Burnout Halberdier", EnemyKind.STANDARD_MONSTER, 4, 108, 21, 9, 56, 30, 0),
        CombatEnemyTemplate("a4_m_soot_warden", "Soot Warden", "Taxer of Drift", EnemyKind.STANDARD_MONSTER, 4, 94, 24, 7, 54, 27, 0)
    )

    val eliteMonsters: List<CombatEnemyTemplate> = listOf(
        CombatEnemyTemplate("a1_e_iron_bulwark", "Iron Bulwark", "Herald of Friction", EnemyKind.ELITE_MONSTER, 1, 74, 14, 5, 45, 25, 1),
        CombatEnemyTemplate("a2_e_hollow_cantor", "Hollow Cantor", "Voice of Second Guessing", EnemyKind.ELITE_MONSTER, 2, 96, 18, 7, 58, 32, 1),
        CombatEnemyTemplate("a3_e_tempest_lancer", "Tempest Lancer", "Storm of Deadlines", EnemyKind.ELITE_MONSTER, 3, 122, 23, 8, 72, 40, 1),
        CombatEnemyTemplate("a4_e_obsidian_reaver", "Obsidian Reaver", "Executioner of Habits", EnemyKind.ELITE_MONSTER, 4, 148, 27, 10, 88, 50, 2)
    )

    val critters: List<CombatEnemyTemplate> = listOf(
        CombatEnemyTemplate("c_gilded_tick", "Gilded Tick", "Skittish Coin Carrier", EnemyKind.CRITTER, 1, 28, 5, 2, 32, 24, 1),
        CombatEnemyTemplate("c_lantern_shrew", "Lantern Shrew", "Spark Hoarder", EnemyKind.CRITTER, 2, 36, 7, 3, 42, 32, 2),
        CombatEnemyTemplate("c_prism_mouse", "Prism Mouse", "Vault Glimmer Runner", EnemyKind.CRITTER, 3, 46, 9, 4, 54, 42, 2),
        CombatEnemyTemplate("c_amber_fox", "Amber Fox", "Rare Shard Sprinter", EnemyKind.CRITTER, 4, 58, 11, 5, 68, 54, 3)
    )

    val gateGuardians: List<CombatEnemyTemplate> = listOf(
        CombatEnemyTemplate("g_act1_gatekeeper", "Threshold Warden", "Gatekeeper of Act I", EnemyKind.ACT_BOSS_GUARDIAN, 1, 92, 15, 5, 60, 35, 2),
        CombatEnemyTemplate("g_act2_gatekeeper", "Siege Bell Keeper", "Gatekeeper of Act II", EnemyKind.ACT_BOSS_GUARDIAN, 2, 120, 19, 7, 75, 45, 2),
        CombatEnemyTemplate("g_act3_gatekeeper", "Storm Arch Warden", "Gatekeeper of Act III", EnemyKind.ACT_BOSS_GUARDIAN, 3, 148, 24, 9, 95, 58, 3),
        CombatEnemyTemplate("g_act4_gatekeeper", "Citadel Sealbearer", "Gatekeeper of Act IV", EnemyKind.ACT_BOSS_GUARDIAN, 4, 178, 28, 11, 118, 72, 3)
    )

    fun spawnEnemy(
        trigger: PendingNodeTrigger,
        prestigeCycle: Int = trigger.prestigeCycle,
        config: CombatConfig = CombatConfig()
    ): CombatEnemyState {
        val cfg = config.sanitized()
        val act = trigger.actIndex.coerceIn(1, 4)
        val rng = Random(trigger.rewardSeed)
        val template = when (trigger.nodeType) {
            DungeonNodeType.CRITTER -> critters.firstOrNull { it.actIndex == act } ?: critters.first()
            DungeonNodeType.ACT_BOSS_GATE -> gateGuardians.firstOrNull { it.actIndex == act } ?: gateGuardians.last()
            DungeonNodeType.COMBAT -> {
                val rollElite = rng.nextDouble() < 0.25
                if (rollElite) {
                    eliteMonsters.firstOrNull { it.actIndex == act } ?: eliteMonsters.first()
                } else {
                    val pool = standardMonsters.filter { it.actIndex == act }.ifEmpty { standardMonsters }
                    pool[rng.nextInt(pool.size)]
                }
            }
            else -> throw IllegalArgumentException("Non-combat node type: ${trigger.nodeType}")
        }

        val scale = prestigeMultiplier(prestigeCycle)
        val scaledHp = (template.baseMaxHp * scale).roundToInt().coerceAtLeast(1)
        val scaledAtk = (template.baseAttack * scale).roundToInt().coerceAtLeast(1)
        val scaledDef = (template.baseDefense * scale).roundToInt().coerceAtLeast(0)
        return CombatEnemyState(
            enemyId = template.enemyId,
            name = template.name,
            title = template.title,
            kind = template.kind,
            actIndex = act,
            maxHp = scaledHp,
            currentHp = scaledHp,
            attack = scaledAtk,
            defense = scaledDef,
            xpReward = template.baseXpReward,
            goldReward = template.baseGoldReward,
            relicShardHint = template.baseRelicShardHint,
            escapeTurnsRemaining = if (template.kind == EnemyKind.CRITTER) cfg.critterEscapeTurns else null
        )
    }

    private fun prestigeMultiplier(prestigeCycle: Int): Double {
        val clamped = prestigeCycle.coerceIn(0, CombatConfig.MAX_PRESTIGE_SCALING_CYCLES)
        return 1.0 + clamped * CombatConfig.PRESTIGE_SCALING_STEP
    }
}
