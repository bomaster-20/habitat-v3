package com.habitat.companion.v3.core.domain.rpg

import kotlinx.serialization.Serializable

/**
 * Virtual-only RPG currencies earned through local real-world progress.
 * Zero IAP, zero ads, zero real-money conversions.
 * Pure Kotlin — ZERO `android.*` imports, ZERO wall-clock calls.
 */
@Serializable
enum class RpgStatCurrency {
    XP,
    GOLD,
    HP,
    MANA
}

/**
 * Append-only RPG ledger entry types.
 * Earn types cover core productivity, Phase 2 spokes, and reserved Wave 10B/10C hooks.
 * Spend/penalty types handle Gold→Bum exchanges, Friction penalties, HP/Mana changes, and compaction.
 */
@Serializable
enum class RpgLedgerEntryType {
    // Earn
    TASK_COMPLETE_REWARD,
    HABIT_DAILY_REWARD,
    GOAL_HIGH_LEVERAGE_REWARD,
    STUDY_PROOF_PASS_REWARD,
    ANKI_STAGE1_REWARD,
    ANKI_STAGE2_REWARD,
    WORKOUT_SYNC_REWARD,
    GYM_PR_REWARD,
    CRONOMETER_TARGET_REWARD,
    FINANCE_DIVIDEND_REWARD,
    FOCUS_COMPLETE_REWARD,
    BOSS_DEFEAT_REWARD,
    CHEST_REWARD,
    MANUAL_ADJUSTMENT_DEV,

    // Spend / Penalty / Recovery / System
    GOLD_TO_BUM_EXCHANGE,
    SKILL_RESPEC,
    SHOP_PURCHASE,
    GAMBLING_WAGER,
    GAMBLING_PAYOUT,
    FRICTION_RULE_BREAK_PENALTY,
    EMERGENCY_OVERRIDE_PENALTY,
    HP_DAMAGE,
    HP_HEAL,
    MANA_SPEND,
    MANA_RESTORE,
    RPG_RESET_SNAPSHOT;

    val isPenalty: Boolean
        get() = this == FRICTION_RULE_BREAK_PENALTY || this == EMERGENCY_OVERRIDE_PENALTY
}

/**
 * Compact baseline state embedded solely inside [RpgLedgerEntryType.RPG_RESET_SNAPSHOT]
 * anchor entries emitted by [RpgCoreEngine.compactEntriesIfNeeded] so rolling compaction
 * preserves exact lifetime totals, pools, today counters, and active streaks.
 */
@Serializable
data class RpgSnapshotAnchor(
    val totalXp: Int,
    val goldBalance: Int,
    val currentHp: Int,
    val currentMana: Int,
    val lifetimeGoldEarned: Int,
    val lifetimeGoldSpent: Int,
    val lifetimePenaltiesCount: Int,
    val activeStreakDays: Int,
    val longestStreakDays: Int,
    val lastActiveDateIso: String? = null,
    val anchorDateIso: String,
    val anchorTodayXpEarned: Int = 0,
    val anchorTodayGoldEarned: Int = 0
)

/**
 * Editable RPG economy & progression curve defaults.
 * Exchange defaults (`30 Gold -> +10m`) mirror Wave 1B `TimeBankConfig` verbatim.
 * Multiplier hooks default to `1.0` for Wave 10E Skill Tree & Wave 10C Relics.
 */
@Serializable
data class RpgRewardConfig(
    val taskCompleteXp: Int = 20,
    val taskCompleteGold: Int = 10,
    val habitDailyXp: Int = 15,
    val habitDailyGold: Int = 8,
    val goalHighLeverageXp: Int = 35,
    val goalHighLeverageGold: Int = 18,
    val focusCompleteXp: Int = 15,
    val focusCompleteGold: Int = 8,
    val studyProofPassXp: Int = 30,
    val studyProofPassGold: Int = 15,
    val ankiStage1Xp: Int = 35,
    val ankiStage1Gold: Int = 15,
    val ankiStage2Xp: Int = 25,
    val ankiStage2Gold: Int = 12,
    val workoutSyncXp: Int = 40,
    val workoutSyncGold: Int = 20,
    val gymPrBonusXp: Int = 25,
    val gymPrBonusGold: Int = 15,
    val cronometerTargetXp: Int = 20,
    val cronometerTargetGold: Int = 10,
    val financeDividendXp: Int = 30,
    val financeDividendGold: Int = 15,
    val frictionPenaltyHp: Int = 10,
    val emergencyOverrideHpPenalty: Int = 15,
    val xpMultiplier: Double = 1.0,
    val goldMultiplier: Double = 1.0,
    val penaltyMultiplier: Double = 1.0,
    val goldExchangeCost: Int = DEFAULT_GOLD_EXCHANGE_COST,
    val goldExchangeRewardMinutes: Int = DEFAULT_GOLD_EXCHANGE_REWARD_MINUTES,
    val allowNegativeGold: Boolean = false
) {
    /**
     * Strictly monotonic quadratic leveling curve:
     * `100 + (level - 1) * 50 + (level - 1)^2 * 10` (clamped for `level >= 1`).
     * Level 1→2: 100 XP, 2→3: 160 XP, 3→4: 240 XP, 4→5: 340 XP, 5→6: 460 XP.
     */
    fun xpForNextLevel(level: Int): Int {
        val d = (level.coerceAtLeast(1) - 1).toLong()
        val raw = 100L + d * 50L + d * d * 10L
        return raw.coerceIn(100L, Int.MAX_VALUE.toLong()).toInt()
    }

    /** Max HP scales cleanly with level: `100 + (level - 1) * 10`. */
    fun maxHpForLevel(level: Int): Int {
        val d = (level.coerceAtLeast(1) - 1).toLong()
        return (100L + d * 10L).coerceIn(100L, Int.MAX_VALUE.toLong()).toInt()
    }

    /** Max Mana scales cleanly with level: `50 + (level - 1) * 5`. */
    fun maxManaForLevel(level: Int): Int {
        val d = (level.coerceAtLeast(1) - 1).toLong()
        return (50L + d * 5L).coerceIn(50L, Int.MAX_VALUE.toLong()).toInt()
    }

    fun sanitized(): RpgRewardConfig = copy(
        taskCompleteXp = taskCompleteXp.coerceAtLeast(0),
        taskCompleteGold = taskCompleteGold.coerceAtLeast(0),
        habitDailyXp = habitDailyXp.coerceAtLeast(0),
        habitDailyGold = habitDailyGold.coerceAtLeast(0),
        goalHighLeverageXp = goalHighLeverageXp.coerceAtLeast(0),
        goalHighLeverageGold = goalHighLeverageGold.coerceAtLeast(0),
        focusCompleteXp = focusCompleteXp.coerceAtLeast(0),
        focusCompleteGold = focusCompleteGold.coerceAtLeast(0),
        studyProofPassXp = studyProofPassXp.coerceAtLeast(0),
        studyProofPassGold = studyProofPassGold.coerceAtLeast(0),
        ankiStage1Xp = ankiStage1Xp.coerceAtLeast(0),
        ankiStage1Gold = ankiStage1Gold.coerceAtLeast(0),
        ankiStage2Xp = ankiStage2Xp.coerceAtLeast(0),
        ankiStage2Gold = ankiStage2Gold.coerceAtLeast(0),
        workoutSyncXp = workoutSyncXp.coerceAtLeast(0),
        workoutSyncGold = workoutSyncGold.coerceAtLeast(0),
        gymPrBonusXp = gymPrBonusXp.coerceAtLeast(0),
        gymPrBonusGold = gymPrBonusGold.coerceAtLeast(0),
        cronometerTargetXp = cronometerTargetXp.coerceAtLeast(0),
        cronometerTargetGold = cronometerTargetGold.coerceAtLeast(0),
        financeDividendXp = financeDividendXp.coerceAtLeast(0),
        financeDividendGold = financeDividendGold.coerceAtLeast(0),
        frictionPenaltyHp = frictionPenaltyHp.coerceIn(0, 100),
        emergencyOverrideHpPenalty = emergencyOverrideHpPenalty.coerceIn(0, 100),
        xpMultiplier = xpMultiplier.coerceIn(0.0, MAX_MULTIPLIER),
        goldMultiplier = goldMultiplier.coerceIn(0.0, MAX_MULTIPLIER),
        penaltyMultiplier = penaltyMultiplier.coerceIn(0.0, MAX_MULTIPLIER),
        goldExchangeCost = goldExchangeCost.coerceAtLeast(1),
        goldExchangeRewardMinutes = goldExchangeRewardMinutes.coerceAtLeast(1)
    )

    companion object {
        const val DEFAULT_GOLD_EXCHANGE_COST = 30
        const val DEFAULT_GOLD_EXCHANGE_REWARD_MINUTES = 10
        const val MAX_MULTIPLIER = 5.0
    }
}

/**
 * Immutable append-only RPG ledger entry keyed by mandatory idempotency [referenceId].
 */
@Serializable
data class RpgLedgerEntry(
    val id: String,
    val epochMs: Long,
    val localDateIso: String,
    val type: RpgLedgerEntryType,
    val xpDelta: Int = 0,
    val goldDelta: Int = 0,
    val hpDelta: Int = 0,
    val manaDelta: Int = 0,
    val referenceId: String,
    val note: String = "",
    val isSyntheticDev: Boolean = false,
    val snapshotAnchor: RpgSnapshotAnchor? = null
)

/**
 * Deterministic derived RPG snapshot folded directly from the append-only ledger.
 */
data class RpgCoreSnapshot(
    val level: Int,
    val totalXp: Int,
    val xpIntoCurrentLevel: Int,
    val xpRequiredForNextLevel: Int,
    val levelProgressRatio: Double,
    val goldBalance: Int,
    val currentHp: Int,
    val maxHp: Int,
    val currentMana: Int,
    val maxMana: Int,
    val lifetimeGoldEarned: Int,
    val lifetimeGoldSpent: Int,
    val lifetimePenaltiesCount: Int,
    val todayXpEarned: Int,
    val todayGoldEarned: Int,
    val activeStreakDays: Int,
    val longestStreakDays: Int,
    val lastActiveDateIso: String?,
    val isDowned: Boolean
) {
    companion object {
        fun initial(config: RpgRewardConfig = RpgRewardConfig()): RpgCoreSnapshot {
            val maxHp = config.maxHpForLevel(1)
            val maxMana = config.maxManaForLevel(1)
            return RpgCoreSnapshot(
                level = 1,
                totalXp = 0,
                xpIntoCurrentLevel = 0,
                xpRequiredForNextLevel = config.xpForNextLevel(1),
                levelProgressRatio = 0.0,
                goldBalance = 0,
                currentHp = maxHp,
                maxHp = maxHp,
                currentMana = maxMana,
                maxMana = maxMana,
                lifetimeGoldEarned = 0,
                lifetimeGoldSpent = 0,
                lifetimePenaltiesCount = 0,
                todayXpEarned = 0,
                todayGoldEarned = 0,
                activeStreakDays = 0,
                longestStreakDays = 0,
                lastActiveDateIso = null,
                isDowned = false
            )
        }
    }
}

sealed interface RpgAwardResult {
    data class Applied(
        val entry: RpgLedgerEntry,
        val previousSnapshot: RpgCoreSnapshot,
        val newSnapshot: RpgCoreSnapshot,
        val levelsGained: Int
    ) : RpgAwardResult

    data class SkippedDuplicate(val referenceId: String) : RpgAwardResult
    data object SkippedDisabled : RpgAwardResult
}

data class RpgGoldExchangePlan(
    val debitEntry: RpgLedgerEntry,
    val goldSpent: Int,
    val bumMinutesCredited: Int,
    val timeBankReferenceId: String
)

sealed interface RpgGoldExchangeBuildResult {
    data class Ready(val plan: RpgGoldExchangePlan) : RpgGoldExchangeBuildResult
    data class InsufficientGold(val available: Int, val required: Int) : RpgGoldExchangeBuildResult
}

sealed interface RpgGoldExchangeResult {
    data class Exchanged(
        val goldSpent: Int,
        val bumMinutesCredited: Int,
        val timeBankReferenceId: String,
        val newSnapshot: RpgCoreSnapshot
    ) : RpgGoldExchangeResult

    data class InsufficientGold(val available: Int, val required: Int) : RpgGoldExchangeResult
    data class TimeBankRejected(val reason: String) : RpgGoldExchangeResult
    data object Disabled : RpgGoldExchangeResult
}
