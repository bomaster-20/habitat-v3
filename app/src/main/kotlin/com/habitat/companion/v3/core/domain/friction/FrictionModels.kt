package com.habitat.companion.v3.core.domain.friction

import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry

/**
 * Rule mutation identifiers guarded by the Anti-Bum Friction Gate.
 * Pure Kotlin — zero Android, Room, or Compose dependencies.
 */
enum class FrictionRuleId {
    RAISE_CATEGORY_CAP,
    LOWER_EARN_RATE,
    DISABLE_AI_PROOF,
    DISABLE_SPOKE,
    SHORTEN_FOCUS_TIMER,
    RELAX_STRICTNESS,
    CHANGE_WEEKEND_DAYS,
    DELETE_BOSS,
    ENABLE_FREE_WEEKDAY_OVERRIDE,
    EMERGENCY_OVERRIDE,
    MODIFY_CURBOX_ALLOWLIST_SETTINGS,
    DELETE_CUSTOM_QUOTE,
    LOOSEN_FRICTION_GATE,
    DECREASE_GOLD_EXCHANGE_COST
}

/**
 * Required friction intensity before a rule change can be submitted.
 */
enum class FrictionSeverity {
    /** Tightening or neutral edit — executes immediately with zero gate. */
    NONE,

    /** 20s breathing countdown + random reality-check quote. */
    STANDARD,

    /** 20s breathing countdown + reality-check quote + rotating typed verifier + ledger + cooldown. */
    SEVERE
}

enum class QuotePoolType {
    GATE_REALITY_CHECK,
    TYPED_VERIFIER,
    CURBOX_TAMPER_CALLOUT
}

data class FrictionQuoteItem(
    val id: String,
    val pool: QuotePoolType,
    val text: String,
    val emoji: String = "",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val isBuiltIn: Boolean = false
)

enum class WarningPlacement {
    TOP,
    CENTER,
    BOTTOM
}

enum class WarningDisplayStyle {
    FULL_MODAL,
    BANNER,
    SYSTEM_NOTIFICATION
}

/**
 * Display configuration for Anti-Bum warning gates (UI built in Wave 12B).
 * Hard minimum floor: [MIN_COUNTDOWN_SECONDS] (20s) — never silently skipped.
 */
data class WarningDisplayConfig(
    val placement: WarningPlacement = WarningPlacement.CENTER,
    val style: WarningDisplayStyle = WarningDisplayStyle.FULL_MODAL,
    val showBreathingAnimation: Boolean = true,
    val countdownSeconds: Int = MIN_COUNTDOWN_SECONDS
) {
    fun sanitized(): WarningDisplayConfig = copy(
        countdownSeconds = countdownSeconds.coerceAtLeast(MIN_COUNTDOWN_SECONDS)
    )

    companion object {
        const val MIN_COUNTDOWN_SECONDS: Int = 20
    }
}

/**
 * Consequence settings applied when a SEVERE friction gate is bypassed.
 */
data class FrictionConsequencePolicy(
    val capRaiseCooldownHours: Int = 24,
    val overrideDebtMinutes: Int = 15,
    val rpgGoldPenaltySuggested: Int = 25,
    val recordPermanentLedgerEntry: Boolean = true
) {
    fun sanitized(): FrictionConsequencePolicy = copy(
        capRaiseCooldownHours = capRaiseCooldownHours.coerceIn(1, 168),
        overrideDebtMinutes = overrideDebtMinutes.coerceIn(0, 180),
        rpgGoldPenaltySuggested = rpgGoldPenaltySuggested.coerceIn(0, 500)
    )
}

/**
 * Permanent audit entry recorded whenever a friction gate is bypassed.
 */
data class RuleBreakRecord(
    val id: String,
    val ruleId: FrictionRuleId,
    val severity: FrictionSeverity,
    val epochMs: Long,
    val quoteShown: String,
    val typedQuoteUsed: String? = null,
    val cooldownUntilEpochMs: Long? = null,
    val debtMinutesApplied: Int = 0,
    val note: String = "",
    val isSyntheticDev: Boolean = false
)

/**
 * Active per-rule cooldown preventing rapid repeat loosening.
 */
data class FrictionCooldownRecord(
    val ruleId: FrictionRuleId,
    val cooldownUntilEpochMs: Long,
    val reason: String = "",
    val isSyntheticDev: Boolean = false
)

/**
 * Immutable session token created when a user triggers a friction gate.
 */
data class FrictionGateSession(
    val sessionId: String,
    val ruleId: FrictionRuleId,
    val severity: FrictionSeverity,
    val startedAtEpochMs: Long,
    val requiredCountdownSeconds: Int,
    val realityCheckQuote: FrictionQuoteItem,
    val requiredVerifierQuote: FrictionQuoteItem? = null,
    val warningConfigSnapshot: WarningDisplayConfig = WarningDisplayConfig()
)

sealed interface GateSubmitResult {
    data object Ready : GateSubmitResult
    data class CountdownNotFinished(val remainingSeconds: Int) : GateSubmitResult
    data class QuoteMismatch(val expectedText: String) : GateSubmitResult
    data class CooldownActive(val remainingMs: Long) : GateSubmitResult
}

data class FrictionBypassOutcome(
    val record: RuleBreakRecord,
    val cooldownUntilEpochMs: Long?,
    val overrideDebtEntry: TimeBankEntry?,
    val events: List<HabitatEvent>
)

sealed interface QuoteMutationResult {
    data class Allowed(val updatedPool: List<FrictionQuoteItem>) : QuoteMutationResult
    data class Rejected(val reason: String) : QuoteMutationResult
}
