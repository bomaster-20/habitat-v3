package com.habitat.companion.v3.core.domain.timebank

import java.time.DayOfWeek

/**
 * Earning / accounting bucket for Time Bank ledger entries.
 * Pure Kotlin — zero Android, Room, or Compose dependencies.
 */
enum class TimeBankCategory {
    LABS,
    LECTURES,
    TASKS_MISC,
    ANKI,
    FOCUS,
    BOSS,
    GOLD_EXCHANGE,
    BONUS,
    SYSTEM
}

/**
 * Append-only ledger entry type. Positive vs negative delta semantics are enforced by [TimeBankEngine].
 */
enum class TimeBankEntryType {
    // Earn / Credit
    FOCUS_EARN,
    AI_PROOF_EARN,
    ANKI_STAGE1_EARN,
    ANKI_STAGE2_EARN,
    BOSS_DEFEAT_EARN,
    NON_STUDY_EARN,
    GOLD_EXCHANGE_EARN,
    EARLY_RELOCK_REFUND,
    FREE_WEEKEND_AUTO,
    FREE_WEEKEND_BONUS,
    MOVIE_AUTOPASS,

    // Spend / Reserve / Penalty / Debt / System
    BUM_TIME_SPEND,
    PIGGY_BANK_DEPOSIT,
    PIGGY_BANK_WITHDRAW,
    STAKE_LOCK,
    STAKE_WIN,
    STAKE_LOSS,
    RULE_BREAK_PENALTY,
    OVERRIDE_DEBT,
    DEBT_PAYDOWN,
    FREE_WEEKDAY_PASS,
    EXPIRED;

    val isEarnCredit: Boolean
        get() = when (this) {
            FOCUS_EARN,
            AI_PROOF_EARN,
            ANKI_STAGE1_EARN,
            ANKI_STAGE2_EARN,
            BOSS_DEFEAT_EARN,
            NON_STUDY_EARN,
            GOLD_EXCHANGE_EARN,
            FREE_WEEKEND_AUTO,
            FREE_WEEKEND_BONUS,
            MOVIE_AUTOPASS,
            STAKE_WIN,
            PIGGY_BANK_WITHDRAW -> true
            else -> false
        }

    val isSpendDebit: Boolean
        get() = when (this) {
            BUM_TIME_SPEND,
            PIGGY_BANK_DEPOSIT,
            STAKE_LOCK,
            STAKE_LOSS,
            RULE_BREAK_PENALTY -> true
            else -> false
        }
}

/**
 * Editable Time Bank policy initialized to strict V2 defaults.
 * Caps reset at `00:00` local time in the caller-supplied `ZoneId`.
 */
data class TimeBankConfig(
    val focusMinMinutes: Int = 15,
    val focusMaxMinutes: Int = 180,
    val focusMinutesPerBumMinute: Int = 5,
    val aiProofRewardMinutes: Int = 5,
    val ankiStage1RewardMinutes: Int = 15,
    val ankiStage2RewardMinutes: Int = 10,
    val bossDefeatRewardMinutes: Int = 45,
    val goldExchangeCost: Int = 30,
    val goldExchangeRewardMinutes: Int = 10,
    val categoryDailyCaps: Map<TimeBankCategory, Int> = DEFAULT_CATEGORY_DAILY_CAPS,
    val weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS,
    val maxExtraWeekendDaysPerWeek: Int = 1,
    val maxFreeWeekdaysPerMonth: Int = 2
) {
    fun capFor(category: TimeBankCategory): Int? = when (category) {
        TimeBankCategory.LABS,
        TimeBankCategory.LECTURES,
        TimeBankCategory.TASKS_MISC,
        TimeBankCategory.ANKI -> categoryDailyCaps[category]
        TimeBankCategory.FOCUS,
        TimeBankCategory.BOSS,
        TimeBankCategory.GOLD_EXCHANGE,
        TimeBankCategory.BONUS,
        TimeBankCategory.SYSTEM -> null
    }

    fun sanitized(): TimeBankConfig = copy(
        focusMinMinutes = focusMinMinutes.coerceIn(5, 60),
        focusMaxMinutes = focusMaxMinutes.coerceIn(focusMinMinutes.coerceIn(5, 60), 240),
        focusMinutesPerBumMinute = focusMinutesPerBumMinute.coerceIn(1, 30),
        aiProofRewardMinutes = aiProofRewardMinutes.coerceAtLeast(0),
        ankiStage1RewardMinutes = ankiStage1RewardMinutes.coerceAtLeast(0),
        ankiStage2RewardMinutes = ankiStage2RewardMinutes.coerceAtLeast(0),
        bossDefeatRewardMinutes = bossDefeatRewardMinutes.coerceAtLeast(0),
        goldExchangeCost = goldExchangeCost.coerceAtLeast(1),
        goldExchangeRewardMinutes = goldExchangeRewardMinutes.coerceAtLeast(1),
        categoryDailyCaps = DEFAULT_CATEGORY_DAILY_CAPS.mapValues { (cat, defaultCap) ->
            (categoryDailyCaps[cat] ?: defaultCap).coerceAtLeast(0)
        },
        weekendDays = weekendDays.ifEmpty { DEFAULT_WEEKEND_DAYS },
        maxExtraWeekendDaysPerWeek = maxExtraWeekendDaysPerWeek.coerceIn(0, 1),
        maxFreeWeekdaysPerMonth = maxFreeWeekdaysPerMonth.coerceIn(0, 2)
    )

    companion object {
        val DEFAULT_CATEGORY_DAILY_CAPS: Map<TimeBankCategory, Int> = mapOf(
            TimeBankCategory.LABS to 30,
            TimeBankCategory.LECTURES to 20,
            TimeBankCategory.TASKS_MISC to 40,
            TimeBankCategory.ANKI to 25
        )

        /** Egypt Fri–Sat default; configurable for users abroad. */
        val DEFAULT_WEEKEND_DAYS: Set<DayOfWeek> = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
    }
}

/**
 * Immutable append-only Time Bank ledger record.
 * Signed [deltaMinutes]: positive = credit, negative = debit.
 */
data class TimeBankEntry(
    val id: String,
    val epochMs: Long,
    val localDateIso: String,
    val type: TimeBankEntryType,
    val category: TimeBankCategory,
    val deltaMinutes: Int,
    val note: String = "",
    val referenceId: String? = null,
    val isSyntheticDev: Boolean = false
)

/**
 * Currently running Bum Time spend session eligible for early re-lock whole-minute refund.
 */
data class ActiveBumSession(
    val sessionId: String,
    val plannedMinutes: Int,
    val startedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val spentEntryId: String,
    val isSyntheticDev: Boolean = false
)

/**
 * Granted limited-time Free Weekday Pass record (capped at 1–2 per calendar month).
 */
data class FreeWeekdayPassRecord(
    val id: String,
    val localDateIso: String,
    val grantedAtEpochMs: Long,
    val source: String,
    val isSyntheticDev: Boolean = false
)

/**
 * Live derived snapshot computed deterministically from the append-only ledger.
 */
data class TimeBankSnapshot(
    val todayAvailableMinutes: Int,
    val rawNetTodayMinutes: Int,
    val piggyBankMinutes: Int,
    val debtMinutes: Int,
    val todayEarnedMinutes: Int,
    val todaySpentMinutes: Int,
    val todayExpiredMinutes: Int,
    val verifiedCountToday: Int,
    val categoryUsedToday: Map<TimeBankCategory, Int>,
    val activeSession: ActiveBumSession?,
    val isWeekendToday: Boolean,
    val freeWeekendExtraUsedThisWeek: Int,
    val freeWeekdaysUsedThisMonth: Int,
    val weeklyFocusMinutes: Int,
    val weeklyBumUsedMinutes: Int,
    val weeklyBumSavedMinutes: Int
)

/**
 * Rolling 7-day summary ready for Wave 12C Stats and Wave 10H Wrapped.
 */
data class DailyWeeklySummary(
    val weeklyFocusMinutes: Int,
    val weeklyBumUsedMinutes: Int,
    val weeklyBumSavedMinutes: Int
)

data class EarnOutcome(
    val creditedMinutes: Int,
    val cappedOutMinutes: Int,
    val debtRepaidMinutes: Int,
    val piggyDepositedMinutes: Int,
    val newEntry: TimeBankEntry?,
    val reason: String? = null,
    val debtPaydownEntry: TimeBankEntry? = null,
    val piggyBankEntry: TimeBankEntry? = null
)

enum class SpendDenialReason {
    INVALID_DURATION,
    SESSION_ALREADY_ACTIVE,
    INSUFFICIENT_BALANCE
}

sealed interface SpendOutcome {
    data class Success(
        val session: ActiveBumSession,
        val spendEntry: TimeBankEntry,
        val newAvailableMinutes: Int
    ) : SpendOutcome

    data class Denied(
        val reason: SpendDenialReason,
        val message: String
    ) : SpendOutcome
}

enum class RelockDenialReason {
    NO_ACTIVE_SESSION,
    ALREADY_REFUNDED
}

sealed interface RelockOutcome {
    data class Success(
        val refundMinutes: Int,
        val elapsedSeconds: Long,
        val refundEntry: TimeBankEntry?
    ) : RelockOutcome

    data class Denied(
        val reason: RelockDenialReason,
        val message: String
    ) : RelockOutcome
}

enum class FreeWeekdayDenialReason {
    EXAM_WEEK_BLOCKED,
    MONTHLY_CAP_REACHED,
    REQUIRED_TASKS_INCOMPLETE,
    RULE_BREAK_COOLDOWN_ACTIVE,
    ALREADY_ACTIVE_TODAY,
    INSUFFICIENT_BALANCE_OR_DEBT
}

sealed interface FreeWeekdayEligibility {
    data object Eligible : FreeWeekdayEligibility
    data class Denied(
        val reason: FreeWeekdayDenialReason,
        val message: String
    ) : FreeWeekdayEligibility
}

sealed interface ExtraWeekendEligibility {
    data object Eligible : ExtraWeekendEligibility
    data class Denied(val reason: String) : ExtraWeekendEligibility
}

sealed interface GoldExchangeOutcome {
    data class Success(
        val goldDebited: Int,
        val bumMinutesCredited: Int,
        val creditEntry: TimeBankEntry
    ) : GoldExchangeOutcome

    data class Denied(val reason: String) : GoldExchangeOutcome
}
