package com.habitat.companion.v3.core.domain.rpg.combat

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Wave 10D dungeon combat, critter, relic-shard drop hint, and
 * 48-hour non-destructive permadeath recovery models.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
@Serializable
enum class EnemyKind {
    STANDARD_MONSTER,
    ELITE_MONSTER,
    CRITTER,
    ACT_BOSS_GUARDIAN
}

@Serializable
enum class CombatAction {
    ATTACK,
    SKILL_POWER_STRIKE,
    SKILL_GUARD_PULSE,
    SKILL_MENDING_SPARK,
    DEFEND,
    FLEE
}

@Serializable
enum class CombatStatus {
    IN_PROGRESS,
    VICTORY,
    FLED,
    CRITTER_ESCAPED,
    DEFEAT
}

@Serializable
data class CombatSkillDef(
    val action: CombatAction,
    val displayName: String,
    val manaCost: Int,
    val damageMultiplier: Double = 0.0,
    val shieldAmount: Int = 0,
    val healPercentOfMaxHp: Int = 0
)

/**
 * Editable combat balance and 2-day (48h) permadeath recovery defaults.
 * Multiplier hooks ([attackMultiplier], [defenseMultiplier], [critChance]) ready
 * Wave 10E Skill Tree, Wave 10F Relics, and Wave 11 Synergy #2.
 */
@Serializable
data class CombatConfig(
    val heroBaseAttack: Int = 14,
    val heroAttackPerLevel: Int = 3,
    val heroBaseDefense: Int = 3,
    val heroDefensePerLevel: Int = 1,
    val attackMultiplier: Double = 1.0,
    val defenseMultiplier: Double = 1.0,
    val critChance: Double = 0.12,
    val critMultiplier: Double = 1.5,
    val fleeSuccessChance: Double = 0.70,
    val defendManaRegen: Int = 8,
    val defendDamageFactor: Double = 0.45,
    val downedGraceWindowMs: Long = DEFAULT_DOWNED_GRACE_WINDOW_MS,
    val recoveryActionsRequired: Int = 3,
    val reviveHpPercent: Int = 50,
    val permadeathGoldFeeRatio: Double = 0.25,
    val permadeathGoldFeeMax: Int = 100,
    val critterEscapeTurns: Int = 3,
    val maxLogEntries: Int = 24
) {
    fun skillDef(action: CombatAction): CombatSkillDef? = when (action) {
        CombatAction.SKILL_POWER_STRIKE -> CombatSkillDef(
            action = CombatAction.SKILL_POWER_STRIKE,
            displayName = "Power Strike",
            manaCost = 10,
            damageMultiplier = 1.9
        )
        CombatAction.SKILL_GUARD_PULSE -> CombatSkillDef(
            action = CombatAction.SKILL_GUARD_PULSE,
            displayName = "Guard Pulse",
            manaCost = 8,
            damageMultiplier = 0.65,
            shieldAmount = 18
        )
        CombatAction.SKILL_MENDING_SPARK -> CombatSkillDef(
            action = CombatAction.SKILL_MENDING_SPARK,
            displayName = "Mending Spark",
            manaCost = 12,
            healPercentOfMaxHp = 25
        )
        else -> null
    }

    fun sanitized(): CombatConfig = copy(
        heroBaseAttack = heroBaseAttack.coerceAtLeast(1),
        heroAttackPerLevel = heroAttackPerLevel.coerceAtLeast(0),
        heroBaseDefense = heroBaseDefense.coerceAtLeast(0),
        heroDefensePerLevel = heroDefensePerLevel.coerceAtLeast(0),
        attackMultiplier = attackMultiplier.coerceIn(0.1, 5.0),
        defenseMultiplier = defenseMultiplier.coerceIn(0.1, 5.0),
        critChance = critChance.coerceIn(0.0, 1.0),
        critMultiplier = critMultiplier.coerceIn(1.0, 4.0),
        fleeSuccessChance = fleeSuccessChance.coerceIn(0.0, 1.0),
        defendManaRegen = defendManaRegen.coerceAtLeast(0),
        defendDamageFactor = defendDamageFactor.coerceIn(0.1, 1.0),
        downedGraceWindowMs = downedGraceWindowMs.coerceAtLeast(60_000L),
        recoveryActionsRequired = recoveryActionsRequired.coerceIn(1, 10),
        reviveHpPercent = reviveHpPercent.coerceIn(10, 100),
        permadeathGoldFeeRatio = permadeathGoldFeeRatio.coerceIn(0.0, 1.0),
        permadeathGoldFeeMax = permadeathGoldFeeMax.coerceAtLeast(0),
        critterEscapeTurns = critterEscapeTurns.coerceIn(1, 10),
        maxLogEntries = maxLogEntries.coerceIn(5, 100)
    )

    companion object {
        const val DEFAULT_DOWNED_GRACE_WINDOW_MS: Long = 48L * 60L * 60L * 1000L
        const val MAX_PRESTIGE_SCALING_CYCLES: Int = 10
        const val PRESTIGE_SCALING_STEP: Double = 0.15
    }
}

@Serializable
data class CombatEnemyTemplate(
    val enemyId: String,
    val name: String,
    val title: String,
    val kind: EnemyKind,
    val actIndex: Int,
    val baseMaxHp: Int,
    val baseAttack: Int,
    val baseDefense: Int,
    val baseXpReward: Int,
    val baseGoldReward: Int,
    val baseRelicShardHint: Int
)

@Serializable
data class CombatEnemyState(
    val enemyId: String,
    val name: String,
    val title: String,
    val kind: EnemyKind,
    val actIndex: Int,
    val maxHp: Int,
    val currentHp: Int,
    val attack: Int,
    val defense: Int,
    val xpReward: Int,
    val goldReward: Int,
    val relicShardHint: Int,
    val escapeTurnsRemaining: Int? = null
)

@Serializable
data class CombatLogEntry(
    val turnNumber: Int,
    val actor: String,
    val summary: String,
    val damageDealt: Int = 0,
    val healAmount: Int = 0,
    val wasCrit: Boolean = false
)

@Serializable
data class CombatRewardBundle(
    val xpReward: Int,
    val goldReward: Int,
    val relicShardHint: Int,
    val referenceId: String
)

@Serializable
data class CombatSessionState(
    val sessionId: String,
    val graphId: String,
    val nodeId: String,
    val nodeType: DungeonNodeType,
    val rewardSeed: Long,
    val heroLevel: Int = 1,
    val enemy: CombatEnemyState,
    val turnNumber: Int,
    val heroHpAtStart: Int,
    val heroCurrentHp: Int,
    val heroMaxHp: Int,
    val heroManaAtStart: Int,
    val heroCurrentMana: Int,
    val heroMaxMana: Int,
    val heroShield: Int = 0,
    val heroDefending: Boolean = false,
    val status: CombatStatus,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long? = null,
    val rewardBundle: CombatRewardBundle? = null,
    val log: List<CombatLogEntry> = emptyList()
) {
    val netHeroHpDelta: Int
        get() = heroCurrentHp - heroHpAtStart

    val netHeroManaDelta: Int
        get() = heroCurrentMana - heroManaAtStart
}

sealed interface CombatTurnResult {
    data class Updated(val session: CombatSessionState) : CombatTurnResult
    data class InsufficientMana(val available: Int, val required: Int) : CombatTurnResult
    data class CombatAlreadyFinished(val status: CombatStatus) : CombatTurnResult
    data object NoActiveSession : CombatTurnResult
    data object Disabled : CombatTurnResult
}

@Serializable
data class CombatHistoryRecord(
    val sessionId: String,
    val nodeId: String,
    val enemyName: String,
    val kind: EnemyKind,
    val status: CombatStatus,
    val turnsTaken: Int,
    val xpEarned: Int,
    val goldEarned: Int,
    val relicShardHint: Int,
    val finishedAtEpochMs: Long
)

@Serializable
enum class DownedRecoveryStatus {
    HEALTHY,
    DOWNED_RECOVERY_WINDOW,
    PERMADEATH_APPLIED
}

@Serializable
data class PermadeathSnapshot(
    val status: DownedRecoveryStatus = DownedRecoveryStatus.HEALTHY,
    val downedAtEpochMs: Long? = null,
    val deadlineEpochMs: Long? = null,
    val remainingMs: Long = 0L,
    val recoveryProgress: Int = 0,
    val recoveryRequired: Int = 3,
    val lastPermadeathAtEpochMs: Long? = null,
    val lastGoldFeeApplied: Int = 0,
    val totalPermadeathsCount: Int = 0,
    val totalRevivesCount: Int = 0
)

sealed interface PermadeathCheckResult {
    data class NoActionNeeded(val snapshot: PermadeathSnapshot) : PermadeathCheckResult
    data class Revived(
        val snapshot: PermadeathSnapshot,
        val hpToRestore: Int
    ) : PermadeathCheckResult

    data class PermadeathTriggered(
        val snapshot: PermadeathSnapshot,
        val goldFeeApplied: Int,
        val hpToRestore: Int,
        val shouldResetDungeonFloor: Boolean = true
    ) : PermadeathCheckResult
}
