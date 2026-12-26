package com.habitat.companion.v3.core.domain.rpg.skills

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Wave 10E 5-branch Skill Tree DAG domain models and anti-compound
 * modifier composer.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
@Serializable
enum class SkillBranch {
    FOCUS_STUDY,
    ANKI_RECALL,
    FITNESS_RECOVERY,
    DISCIPLINE_FINANCE,
    DUNGEON_TACTICS
}

@Serializable
enum class SkillPrereqMode {
    ALL,
    ANY
}

@Serializable
data class SkillEffectDelta(
    val xpMultiplierDelta: Double = 0.0,
    val goldMultiplierDelta: Double = 0.0,
    val penaltyMultiplierDelta: Double = 0.0,
    val bossDamageMultiplierDelta: Double = 0.0,
    val attackMultiplierDelta: Double = 0.0,
    val defenseMultiplierDelta: Double = 0.0,
    val critChanceDelta: Double = 0.0,
    val critMultiplierDelta: Double = 0.0,
    val fleeSuccessChanceDelta: Double = 0.0,
    val shrineHealPercentBonus: Int = 0,
    val trapDamagePercentReduction: Int = 0,
    val permadeathGoldFeeRatioDelta: Double = 0.0,
    val revealFullMapForScout: Boolean = false,
    val ankiMasteryTag: Boolean = false,
    val studyProofMasteryTag: Boolean = false,
    val financeDividendTag: Boolean = false
)

@Serializable
data class SkillNodeDef(
    val nodeId: String,
    val branch: SkillBranch,
    val tier: Int,
    val normalizedX: Double,
    val normalizedY: Double,
    val name: String,
    val description: String,
    val costSkillPoints: Int,
    val prerequisiteIds: List<String> = emptyList(),
    val prereqMode: SkillPrereqMode = SkillPrereqMode.ALL,
    val effect: SkillEffectDelta
)

/**
 * Editable skill-point economy and hard safety clamp limits.
 * Penalty dampening NEVER lowers virtual RPG penalties below [minPenaltyMultiplier] (`0.50`),
 * and NEVER weakens real Friction Gate timers, Curbox locks, or Time Bank caps.
 */
@Serializable
data class SkillTreeConfig(
    val skillPointsPerLevelAboveOne: Int = 1,
    val bonusSkillPoints: Int = 0,
    val respecGoldCost: Int = DEFAULT_RESPEC_GOLD_COST,
    val maxXpMultiplier: Double = 1.60,
    val maxGoldMultiplier: Double = 1.60,
    val minPenaltyMultiplier: Double = 0.50,
    val maxBossDamageMultiplier: Double = 1.80,
    val maxAttackMultiplier: Double = 1.75,
    val maxDefenseMultiplier: Double = 1.75,
    val maxCritChance: Double = 0.45,
    val maxCritMultiplier: Double = 2.50,
    val maxFleeSuccessChance: Double = 0.95,
    val maxShrineHealPercent: Int = 50,
    val minTrapDamagePercent: Int = 3,
    val minPermadeathGoldFeeRatio: Double = 0.05
) {
    fun sanitized(): SkillTreeConfig = copy(
        skillPointsPerLevelAboveOne = skillPointsPerLevelAboveOne.coerceIn(1, 5),
        bonusSkillPoints = bonusSkillPoints.coerceIn(0, 50),
        respecGoldCost = respecGoldCost.coerceIn(0, 1_000),
        maxXpMultiplier = maxXpMultiplier.coerceIn(1.0, RpgRewardConfig.MAX_MULTIPLIER),
        maxGoldMultiplier = maxGoldMultiplier.coerceIn(1.0, RpgRewardConfig.MAX_MULTIPLIER),
        minPenaltyMultiplier = minPenaltyMultiplier.coerceIn(0.50, 1.0),
        maxBossDamageMultiplier = maxBossDamageMultiplier.coerceIn(1.0, 5.0),
        maxAttackMultiplier = maxAttackMultiplier.coerceIn(1.0, 5.0),
        maxDefenseMultiplier = maxDefenseMultiplier.coerceIn(1.0, 5.0),
        maxCritChance = maxCritChance.coerceIn(0.0, 1.0),
        maxCritMultiplier = maxCritMultiplier.coerceIn(1.0, 4.0),
        maxFleeSuccessChance = maxFleeSuccessChance.coerceIn(0.0, 1.0),
        maxShrineHealPercent = maxShrineHealPercent.coerceIn(0, 100),
        minTrapDamagePercent = minTrapDamagePercent.coerceIn(0, 50),
        minPermadeathGoldFeeRatio = minPermadeathGoldFeeRatio.coerceIn(0.05, 1.0)
    )

    companion object {
        const val DEFAULT_RESPEC_GOLD_COST: Int = 50
    }
}

/**
 * Pure, capped modifier snapshot composed strictly from unlocked nodes.
 * Every `applyTo*Config(base)` helper is idempotent and side-effect free:
 * NEVER persist its output back into another coordinator's base config!
 */
@Serializable
data class RpgSkillModifierSnapshot(
    val xpMultiplierBonus: Double = 0.0,
    val goldMultiplierBonus: Double = 0.0,
    val penaltyMultiplierDelta: Double = 0.0,
    val bossDamageMultiplierBonus: Double = 0.0,
    val attackMultiplierBonus: Double = 0.0,
    val defenseMultiplierBonus: Double = 0.0,
    val critChanceBonus: Double = 0.0,
    val critMultiplierBonus: Double = 0.0,
    val fleeSuccessChanceBonus: Double = 0.0,
    val shrineHealPercentBonus: Int = 0,
    val trapDamagePercentReduction: Int = 0,
    val permadeathGoldFeeRatioDelta: Double = 0.0,
    val revealFullMapForScout: Boolean = false,
    val ankiMasteryTag: Boolean = false,
    val studyProofMasteryTag: Boolean = false,
    val financeDividendTag: Boolean = false,
    val maxXpMultiplier: Double = 1.60,
    val maxGoldMultiplier: Double = 1.60,
    val minPenaltyMultiplier: Double = 0.50,
    val maxBossDamageMultiplier: Double = 1.80,
    val maxAttackMultiplier: Double = 1.75,
    val maxDefenseMultiplier: Double = 1.75,
    val maxCritChance: Double = 0.45,
    val maxCritMultiplier: Double = 2.50,
    val maxFleeSuccessChance: Double = 0.95,
    val maxShrineHealPercent: Int = 50,
    val minTrapDamagePercent: Int = 3,
    val minPermadeathGoldFeeRatio: Double = 0.05
) {
    fun applyToRewardConfig(base: RpgRewardConfig): RpgRewardConfig {
        val cleanBase = base.sanitized()
        return cleanBase.copy(
            xpMultiplier = (cleanBase.xpMultiplier + xpMultiplierBonus).coerceIn(0.0, maxXpMultiplier),
            goldMultiplier = (cleanBase.goldMultiplier + goldMultiplierBonus).coerceIn(0.0, maxGoldMultiplier),
            penaltyMultiplier = (cleanBase.penaltyMultiplier + penaltyMultiplierDelta).coerceIn(minPenaltyMultiplier, RpgRewardConfig.MAX_MULTIPLIER)
        ).sanitized()
    }

    fun applyToBossConfig(base: BossConfig): BossConfig {
        val cleanBase = base.sanitized()
        return cleanBase.copy(
            damageMultiplier = (cleanBase.damageMultiplier + bossDamageMultiplierBonus).coerceIn(0.1, maxBossDamageMultiplier)
        ).sanitized()
    }

    fun applyToDungeonConfig(base: DungeonConfig): DungeonConfig {
        val cleanBase = base.sanitized()
        return cleanBase.copy(
            shrineHealPercent = (cleanBase.shrineHealPercent + shrineHealPercentBonus).coerceIn(cleanBase.shrineHealPercent, maxShrineHealPercent),
            trapDamagePercent = (cleanBase.trapDamagePercent - trapDamagePercentReduction).coerceIn(minTrapDamagePercent, cleanBase.trapDamagePercent)
        ).sanitized()
    }

    fun applyToCombatConfig(base: CombatConfig): CombatConfig {
        val cleanBase = base.sanitized()
        return cleanBase.copy(
            attackMultiplier = (cleanBase.attackMultiplier + attackMultiplierBonus).coerceIn(0.1, maxAttackMultiplier),
            defenseMultiplier = (cleanBase.defenseMultiplier + defenseMultiplierBonus).coerceIn(0.1, maxDefenseMultiplier),
            critChance = (cleanBase.critChance + critChanceBonus).coerceIn(0.0, maxCritChance),
            critMultiplier = (cleanBase.critMultiplier + critMultiplierBonus).coerceIn(1.0, maxCritMultiplier),
            fleeSuccessChance = (cleanBase.fleeSuccessChance + fleeSuccessChanceBonus).coerceIn(0.0, maxFleeSuccessChance),
            permadeathGoldFeeRatio = (cleanBase.permadeathGoldFeeRatio + permadeathGoldFeeRatioDelta).coerceIn(minPermadeathGoldFeeRatio, 1.0)
        ).sanitized()
    }

    companion object {
        fun neutral(config: SkillTreeConfig = SkillTreeConfig()): RpgSkillModifierSnapshot {
            val cfg = config.sanitized()
            return RpgSkillModifierSnapshot(
                maxXpMultiplier = cfg.maxXpMultiplier,
                maxGoldMultiplier = cfg.maxGoldMultiplier,
                minPenaltyMultiplier = cfg.minPenaltyMultiplier,
                maxBossDamageMultiplier = cfg.maxBossDamageMultiplier,
                maxAttackMultiplier = cfg.maxAttackMultiplier,
                maxDefenseMultiplier = cfg.maxDefenseMultiplier,
                maxCritChance = cfg.maxCritChance,
                maxCritMultiplier = cfg.maxCritMultiplier,
                maxFleeSuccessChance = cfg.maxFleeSuccessChance,
                maxShrineHealPercent = cfg.maxShrineHealPercent,
                minTrapDamagePercent = cfg.minTrapDamagePercent,
                minPermadeathGoldFeeRatio = cfg.minPermadeathGoldFeeRatio
            )
        }
    }
}

data class SkillTreeSnapshot(
    val heroLevel: Int,
    val totalSkillPointsEarned: Int,
    val spentSkillPoints: Int,
    val availableSkillPoints: Int,
    val unlockedNodeIds: Set<String>,
    val unlockableNowNodeIds: Set<String>,
    val branchPointsSpent: Map<SkillBranch, Int>,
    val modifiers: RpgSkillModifierSnapshot,
    val respecCount: Int,
    val respecGoldCost: Int,
    val canRespec: Boolean
)

sealed interface SkillUnlockResult {
    data class Unlocked(
        val nodeId: String,
        val spentCost: Int,
        val newSnapshot: SkillTreeSnapshot
    ) : SkillUnlockResult

    data class AlreadyUnlocked(val nodeId: String) : SkillUnlockResult
    data class NodeNotFound(val nodeId: String) : SkillUnlockResult
    data class PrerequisitesNotMet(
        val nodeId: String,
        val missingIds: List<String>,
        val mode: SkillPrereqMode
    ) : SkillUnlockResult

    data class InsufficientSkillPoints(
        val available: Int,
        val required: Int
    ) : SkillUnlockResult

    data object Disabled : SkillUnlockResult
}

sealed interface SkillRespecResult {
    data class Respecced(
        val refundedPoints: Int,
        val goldSpent: Int,
        val newSnapshot: SkillTreeSnapshot
    ) : SkillRespecResult

    data object NothingToRespec : SkillRespecResult
    data class InsufficientGold(
        val available: Int,
        val required: Int
    ) : SkillRespecResult

    data object Disabled : SkillRespecResult
}
