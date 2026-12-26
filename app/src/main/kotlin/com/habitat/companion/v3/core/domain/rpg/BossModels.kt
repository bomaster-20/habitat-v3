package com.habitat.companion.v3.core.domain.rpg

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Wave 10B 52-Boss roster, Acts, Exam-Week Mega Boss, retaliation,
 * and JSON Story Pack domain models.
 *
 * ZERO `android.*` imports, ZERO `org.json`, ZERO wall-clock calls.
 */
@Serializable
enum class BossTier {
    WEEKLY_BOSS,
    ACT_FINALE_BOSS,
    MEGA_BOSS,
    CUSTOM_STORY_BOSS
}

@Serializable
enum class BossStatus {
    LOCKED,
    ACTIVE,
    DEFEATED,
    DELETED_VIA_FRICTION
}

@Serializable
enum class BossDamageSource {
    TASK_COMPLETE,
    DAILY_HABIT,
    GOAL_HIGH_LEVERAGE,
    FOCUS_COMPLETE,
    STUDY_PROOF_PASS,
    ANKI_STAGE1,
    ANKI_STAGE2,
    WORKOUT_SYNC,
    GYM_PR,
    CRONOMETER_TARGET,
    MANUAL_DEV
}

/**
 * Editable boss balance & retaliation configuration.
 * Multiplier hook ([damageMultiplier]) readies Wave 10E Skill Tree & Wave 10F Relics.
 */
@Serializable
data class BossConfig(
    val autoPromoteMegaBossOnExamWeek: Boolean = true,
    val megaBossHpMultiplier: Double = 1.5,
    val megaBossRewardMultiplier: Double = 1.5,
    val maxTimeBankBountyMinutes: Int = HARD_MAX_TIME_BANK_BOUNTY_MINUTES,
    val habitMissHpPenalty: Int = 5,
    val dailyRetaliationHpCap: Int = 25,
    val damageMultiplier: Double = 1.0,
    val dailyHabitDamage: Int = 15,
    val taskCompleteDamage: Int = 20,
    val goalHighLeverageDamage: Int = 45,
    val focusCompleteDamage: Int = 20,
    val studyProofPassDamage: Int = 35,
    val ankiStage1Damage: Int = 40,
    val ankiStage2Damage: Int = 30,
    val workoutSyncDamage: Int = 40,
    val gymPrDamage: Int = 30,
    val cronometerTargetDamage: Int = 20
) {
    fun baseDamageFor(source: BossDamageSource): Int = when (source) {
        BossDamageSource.DAILY_HABIT -> dailyHabitDamage
        BossDamageSource.TASK_COMPLETE -> taskCompleteDamage
        BossDamageSource.GOAL_HIGH_LEVERAGE -> goalHighLeverageDamage
        BossDamageSource.FOCUS_COMPLETE -> focusCompleteDamage
        BossDamageSource.STUDY_PROOF_PASS -> studyProofPassDamage
        BossDamageSource.ANKI_STAGE1 -> ankiStage1Damage
        BossDamageSource.ANKI_STAGE2 -> ankiStage2Damage
        BossDamageSource.WORKOUT_SYNC -> workoutSyncDamage
        BossDamageSource.GYM_PR -> gymPrDamage
        BossDamageSource.CRONOMETER_TARGET -> cronometerTargetDamage
        BossDamageSource.MANUAL_DEV -> taskCompleteDamage
    }

    fun sanitized(): BossConfig = copy(
        megaBossHpMultiplier = megaBossHpMultiplier.coerceIn(1.0, 3.0),
        megaBossRewardMultiplier = megaBossRewardMultiplier.coerceIn(1.0, 3.0),
        maxTimeBankBountyMinutes = maxTimeBankBountyMinutes.coerceIn(0, HARD_MAX_TIME_BANK_BOUNTY_MINUTES),
        habitMissHpPenalty = habitMissHpPenalty.coerceIn(0, 25),
        dailyRetaliationHpCap = dailyRetaliationHpCap.coerceIn(0, 100),
        damageMultiplier = damageMultiplier.coerceIn(0.1, 5.0),
        dailyHabitDamage = dailyHabitDamage.coerceAtLeast(1),
        taskCompleteDamage = taskCompleteDamage.coerceAtLeast(1),
        goalHighLeverageDamage = goalHighLeverageDamage.coerceAtLeast(1),
        focusCompleteDamage = focusCompleteDamage.coerceAtLeast(1),
        studyProofPassDamage = studyProofPassDamage.coerceAtLeast(1),
        ankiStage1Damage = ankiStage1Damage.coerceAtLeast(1),
        ankiStage2Damage = ankiStage2Damage.coerceAtLeast(1),
        workoutSyncDamage = workoutSyncDamage.coerceAtLeast(1),
        gymPrDamage = gymPrDamage.coerceAtLeast(1),
        cronometerTargetDamage = cronometerTargetDamage.coerceAtLeast(1)
    )

    companion object {
        const val HARD_MAX_TIME_BANK_BOUNTY_MINUTES = 90
    }
}

@Serializable
data class BossDefinition(
    val bossId: String,
    val weekIndex: Int,
    val actIndex: Int,
    val actTitle: String,
    val name: String,
    val title: String,
    val lore: String,
    val elementTag: String,
    val visualThemeKey: String,
    val baseTier: BossTier,
    val baseMaxHp: Int,
    val baseXpReward: Int,
    val baseGoldReward: Int,
    val baseTimeBankRewardMinutes: Int
)

@Serializable
data class BossDamageRecord(
    val referenceId: String,
    val source: BossDamageSource,
    val damageAmount: Int,
    val epochMs: Long,
    val note: String = ""
)

@Serializable
data class ActiveBossState(
    val bossId: String,
    val definition: BossDefinition,
    val effectiveMaxHp: Int,
    val currentHp: Int,
    val effectiveTier: BossTier,
    val status: BossStatus,
    val isPromotedMegaBoss: Boolean = false,
    val promotedExamWindowKey: String? = null,
    val effectiveXpReward: Int,
    val effectiveGoldReward: Int,
    val effectiveTimeBankRewardMinutes: Int,
    val activatedAtEpochMs: Long,
    val defeatedAtEpochMs: Long? = null,
    val bountyRpgAwarded: Boolean = false,
    val bountyTimeBankAwarded: Boolean = false
)

@Serializable
data class BossStoryPack(
    val packId: String,
    val packTitle: String,
    val packAuthor: String,
    val version: Int = 1,
    val bosses: List<BossDefinition>
)

sealed interface StoryPackImportResult {
    data class Valid(
        val pack: BossStoryPack,
        val warnings: List<String> = emptyList()
    ) : StoryPackImportResult

    data class Invalid(val reason: String) : StoryPackImportResult
}

sealed interface BossDamageOutcome {
    data class Damaged(
        val previousHp: Int,
        val newHp: Int,
        val appliedDamage: Int,
        val defeatedNow: Boolean,
        val state: ActiveBossState
    ) : BossDamageOutcome

    data class SkippedDuplicate(val referenceId: String) : BossDamageOutcome
    data object NoActiveBoss : BossDamageOutcome
    data object IgnoredInvalid : BossDamageOutcome
}

data class MegaBossPromotionResult(
    val state: ActiveBossState,
    val promotedNow: Boolean
)

sealed interface BossRetaliationOutcome {
    data class Applied(
        val missedCount: Int,
        val hpDamage: Int,
        val localDateIso: String
    ) : BossRetaliationOutcome

    data object SkippedAlreadyRetaliatedToday : BossRetaliationOutcome
    data object SkippedZeroMissed : BossRetaliationOutcome
}

sealed interface BossDeleteResult {
    data class Deleted(
        val deletedBossId: String,
        val nextActiveBoss: ActiveBossState?,
        val allBossesCompleted: Boolean
    ) : BossDeleteResult

    data class Rejected(val reason: String) : BossDeleteResult
}

data class BossRosterSnapshot(
    val activePackId: String,
    val activePackTitle: String,
    val currentWeekIndex: Int,
    val currentActIndex: Int,
    val activeBoss: ActiveBossState?,
    val defeatedCount: Int,
    val totalBossCount: Int,
    val allBossesCompleted: Boolean,
    val prestigeCycle: Int,
    val lastRetaliationDateIso: String?,
    val recentDamageLog: List<BossDamageRecord>
)
