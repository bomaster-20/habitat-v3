package com.habitat.companion.v3.core.domain.friction

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * Pure deterministic Anti-Bum Friction Gate engine.
 * Zero Android dependencies; callers inject `nowEpochMs`, `zoneId`, and deterministic seeds.
 */
object FrictionGateEngine {

    /**
     * Classifies whether a proposed rule edit is tightening/neutral (`NONE`),
     * standard loosening (`STANDARD`), or severe loosening (`SEVERE`).
     *
     * Numeric direction conventions:
     * - `RAISE_CATEGORY_CAP`: higher new value = loosening (`SEVERE`); lower/equal = `NONE`
     * - `LOWER_EARN_RATE` / `SHORTEN_FOCUS_TIMER` / `DECREASE_GOLD_EXCHANGE_COST` / `LOOSEN_FRICTION_GATE`:
     *   lower new value = loosening; higher/equal = `NONE`
     * - `RELAX_STRICTNESS`: lower new value = loosening (`STANDARD`); higher/equal = `NONE`
     */
    fun classifyRuleChange(
        ruleId: FrictionRuleId,
        oldValueNumeric: Double? = null,
        newValueNumeric: Double? = null
    ): FrictionSeverity {
        if (oldValueNumeric != null && newValueNumeric != null) {
            val isTighteningOrNeutral = when (ruleId) {
                FrictionRuleId.RAISE_CATEGORY_CAP -> newValueNumeric <= oldValueNumeric
                FrictionRuleId.LOWER_EARN_RATE,
                FrictionRuleId.SHORTEN_FOCUS_TIMER,
                FrictionRuleId.DECREASE_GOLD_EXCHANGE_COST,
                FrictionRuleId.LOOSEN_FRICTION_GATE,
                FrictionRuleId.RELAX_STRICTNESS -> newValueNumeric >= oldValueNumeric
                else -> false
            }
            if (isTighteningOrNeutral) return FrictionSeverity.NONE
        }

        return when (ruleId) {
            FrictionRuleId.DISABLE_AI_PROOF,
            FrictionRuleId.RAISE_CATEGORY_CAP,
            FrictionRuleId.EMERGENCY_OVERRIDE,
            FrictionRuleId.DELETE_BOSS,
            FrictionRuleId.LOOSEN_FRICTION_GATE,
            FrictionRuleId.ENABLE_FREE_WEEKDAY_OVERRIDE -> FrictionSeverity.SEVERE

            FrictionRuleId.LOWER_EARN_RATE,
            FrictionRuleId.DISABLE_SPOKE,
            FrictionRuleId.SHORTEN_FOCUS_TIMER,
            FrictionRuleId.RELAX_STRICTNESS,
            FrictionRuleId.CHANGE_WEEKEND_DAYS,
            FrictionRuleId.MODIFY_CURBOX_ALLOWLIST_SETTINGS,
            FrictionRuleId.DELETE_CUSTOM_QUOTE,
            FrictionRuleId.DECREASE_GOLD_EXCHANGE_COST -> FrictionSeverity.STANDARD
        }
    }

    /**
     * Enforces the hard minimum 20s countdown floor so lowering config never silently skips gates.
     */
    fun effectiveCountdownSeconds(requestedSeconds: Int): Int =
        requestedSeconds.coerceAtLeast(WarningDisplayConfig.MIN_COUNTDOWN_SECONDS)

    /**
     * Creates a friction gate session using enabled quotes from the supplied pool.
     * Falls back to built-in default quotes if the user disabled all items in a pool.
     */
    fun startSession(
        ruleId: FrictionRuleId,
        severity: FrictionSeverity,
        quotes: List<FrictionQuoteItem>,
        warningConfig: WarningDisplayConfig = WarningDisplayConfig(),
        nowEpochMs: Long,
        seed: Long = nowEpochMs,
        sessionId: String = UUID.randomUUID().toString()
    ): FrictionGateSession {
        val safeConfig = warningConfig.sanitized()
        val rng = Random(seed)

        val realityPool = quotes.filter { it.pool == QuotePoolType.GATE_REALITY_CHECK && it.enabled }
            .ifEmpty { listOf(FrictionDefaultQuotes.fallbackFor(QuotePoolType.GATE_REALITY_CHECK)) }
        val realityQuote = realityPool[rng.nextInt(realityPool.size)]

        val verifierQuote = if (severity == FrictionSeverity.SEVERE) {
            val verifierPool = quotes.filter { it.pool == QuotePoolType.TYPED_VERIFIER && it.enabled }
                .ifEmpty { listOf(FrictionDefaultQuotes.fallbackFor(QuotePoolType.TYPED_VERIFIER)) }
            verifierPool[rng.nextInt(verifierPool.size)]
        } else {
            null
        }

        return FrictionGateSession(
            sessionId = sessionId,
            ruleId = ruleId,
            severity = severity,
            startedAtEpochMs = nowEpochMs,
            requiredCountdownSeconds = effectiveCountdownSeconds(safeConfig.countdownSeconds),
            realityCheckQuote = realityQuote,
            requiredVerifierQuote = verifierQuote,
            warningConfigSnapshot = safeConfig
        )
    }

    /**
     * Validates countdown completion, active cooldown, and (for SEVERE) normalized typed verifier input.
     * Protects against backwards clock skew (`nowEpochMs < startedAtEpochMs`).
     */
    fun canSubmit(
        session: FrictionGateSession,
        typedInput: String,
        nowEpochMs: Long,
        activeCooldownUntilEpochMs: Long? = null
    ): GateSubmitResult {
        if (activeCooldownUntilEpochMs != null && activeCooldownUntilEpochMs > nowEpochMs) {
            return GateSubmitResult.CooldownActive(remainingMs = activeCooldownUntilEpochMs - nowEpochMs)
        }

        val requiredMs = session.requiredCountdownSeconds.toLong() * 1000L
        val elapsedMs = if (nowEpochMs < session.startedAtEpochMs) {
            0L
        } else {
            nowEpochMs - session.startedAtEpochMs
        }
        if (elapsedMs < requiredMs) {
            val remainingMs = requiredMs - elapsedMs
            val remainingSeconds = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            return GateSubmitResult.CountdownNotFinished(remainingSeconds)
        }

        if (session.severity == FrictionSeverity.SEVERE) {
            val expected = session.requiredVerifierQuote?.text
                ?: FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK.text
            if (normalizeForMatch(typedInput) != normalizeForMatch(expected)) {
                return GateSubmitResult.QuoteMismatch(expectedText = expected)
            }
        }

        return GateSubmitResult.Ready
    }

    /**
     * Produces the permanent [RuleBreakRecord], cooldown timestamp, optional `OVERRIDE_DEBT`
     * ledger entry, and typed [HabitatEvent] emissions for a confirmed bypass.
     */
    fun confirmBypass(
        session: FrictionGateSession,
        typedInput: String?,
        policy: FrictionConsequencePolicy = FrictionConsequencePolicy(),
        nowEpochMs: Long,
        zoneId: ZoneId,
        note: String = "",
        isSyntheticDev: Boolean = false,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): FrictionBypassOutcome {
        val safePolicy = policy.sanitized()
        val applySevereConsequences = session.severity == FrictionSeverity.SEVERE
        val cooldownUntil = if (applySevereConsequences && safePolicy.capRaiseCooldownHours > 0) {
            nowEpochMs + safePolicy.capRaiseCooldownHours.toLong() * 3_600_000L
        } else {
            null
        }
        val debtMinutes = if (
            applySevereConsequences &&
            safePolicy.recordPermanentLedgerEntry &&
            safePolicy.overrideDebtMinutes > 0 &&
            (session.ruleId == FrictionRuleId.EMERGENCY_OVERRIDE ||
                session.ruleId == FrictionRuleId.RAISE_CATEGORY_CAP ||
                session.ruleId == FrictionRuleId.ENABLE_FREE_WEEKDAY_OVERRIDE)
        ) {
            safePolicy.overrideDebtMinutes
        } else {
            0
        }

        val recordId = idGenerator()
        val record = RuleBreakRecord(
            id = recordId,
            ruleId = session.ruleId,
            severity = session.severity,
            epochMs = nowEpochMs,
            quoteShown = session.realityCheckQuote.text,
            typedQuoteUsed = if (session.severity == FrictionSeverity.SEVERE) typedInput?.trim() else null,
            cooldownUntilEpochMs = cooldownUntil,
            debtMinutesApplied = debtMinutes,
            note = note,
            isSyntheticDev = isSyntheticDev
        )

        val debtEntry = if (debtMinutes > 0) {
            val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
            TimeBankEntry(
                id = idGenerator(),
                epochMs = nowEpochMs,
                localDateIso = todayIso,
                type = TimeBankEntryType.OVERRIDE_DEBT,
                category = TimeBankCategory.SYSTEM,
                deltaMinutes = -debtMinutes,
                note = "Friction override debt (${session.ruleId.name})",
                referenceId = recordId,
                isSyntheticDev = isSyntheticDev
            )
        } else {
            null
        }

        val events = buildList {
            if (session.ruleId == FrictionRuleId.EMERGENCY_OVERRIDE) {
                add(
                    HabitatEvent.EmergencyOverrideUsed(
                        scope = session.ruleId.name,
                        reason = note.ifBlank { "Manual emergency override confirmed after friction gate" },
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.FRICTION
                    )
                )
            } else {
                add(
                    HabitatEvent.FrictionGateBypassed(
                        requestedMinutes = debtMinutes.toLong(),
                        reason = "${session.ruleId.name}${if (note.isNotBlank()) ": $note" else ""}",
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.FRICTION
                    )
                )
            }
            if (debtEntry != null) {
                add(
                    HabitatEvent.BumTimeChanged(
                        deltaMinutes = -debtMinutes.toLong(),
                        newBalanceMinutes = 0L,
                        reason = "Override debt incurred (${session.ruleId.name})",
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.FRICTION
                    )
                )
            }
        }

        return FrictionBypassOutcome(
            record = record,
            cooldownUntilEpochMs = cooldownUntil,
            overrideDebtEntry = debtEntry,
            events = events
        )
    }

    /**
     * Validates a delete or disable mutation so an active quote pool can never be left empty.
     */
    fun validateQuoteMutation(
        currentPool: List<FrictionQuoteItem>,
        targetQuoteId: String,
        delete: Boolean,
        newEnabled: Boolean? = null
    ): QuoteMutationResult {
        val target = currentPool.firstOrNull { it.id == targetQuoteId }
            ?: return QuoteMutationResult.Rejected("Quote '$targetQuoteId' not found.")

        val poolItems = currentPool.filter { it.pool == target.pool }
        val resultingEnabledCount = poolItems.count { item ->
            when {
                item.id != targetQuoteId -> item.enabled
                delete -> false
                else -> newEnabled ?: item.enabled
            }
        }

        if (resultingEnabledCount == 0) {
            return QuoteMutationResult.Rejected(
                "Pool ${target.pool.name} must retain at least one enabled quote as a safety net."
            )
        }

        val updated = if (delete) {
            if (target.isBuiltIn) {
                return QuoteMutationResult.Rejected(
                    "Built-in quote '${target.id}' cannot be deleted; disable or edit it instead."
                )
            }
            currentPool.filterNot { it.id == targetQuoteId }
        } else {
            currentPool.map { item ->
                if (item.id == targetQuoteId) item.copy(enabled = newEnabled ?: item.enabled) else item
            }
        }

        return QuoteMutationResult.Allowed(updated)
    }

    /**
     * Picks an enabled Curbox tamper callout deterministically (reused by Wave 2 Curbox watcher).
     */
    fun pickCurboxTamperCallout(
        pool: List<FrictionQuoteItem>,
        seed: Long
    ): FrictionQuoteItem {
        val enabled = pool.filter { it.pool == QuotePoolType.CURBOX_TAMPER_CALLOUT && it.enabled }
            .ifEmpty { listOf(FrictionDefaultQuotes.DEFAULT_TAMPER_FALLBACK) }
        return enabled[Random(seed).nextInt(enabled.size)]
    }

    internal fun normalizeForMatch(input: String): String =
        input.trim().replace(Regex("""\s+"""), " ").lowercase(Locale.ROOT)
}
