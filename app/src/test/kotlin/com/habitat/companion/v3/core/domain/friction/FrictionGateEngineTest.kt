package com.habitat.companion.v3.core.domain.friction

import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FrictionGateEngineTest {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")
    private val baseMs: Long = LocalDate.of(2026, 12, 21)
        .atTime(10, 0)
        .atZone(cairoZone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun classifyRuleChange_tighteningIsNoneLooseningIsStandardOrSevere() {
        // Tightening / neutral = NONE
        assertEquals(
            FrictionSeverity.NONE,
            FrictionGateEngine.classifyRuleChange(FrictionRuleId.RAISE_CATEGORY_CAP, oldValueNumeric = 30.0, newValueNumeric = 20.0)
        )
        assertEquals(
            FrictionSeverity.NONE,
            FrictionGateEngine.classifyRuleChange(FrictionRuleId.SHORTEN_FOCUS_TIMER, oldValueNumeric = 25.0, newValueNumeric = 50.0)
        )
        assertEquals(
            FrictionSeverity.NONE,
            FrictionGateEngine.classifyRuleChange(FrictionRuleId.LOOSEN_FRICTION_GATE, oldValueNumeric = 20.0, newValueNumeric = 30.0)
        )

        // Loosening = SEVERE / STANDARD
        assertEquals(
            FrictionSeverity.SEVERE,
            FrictionGateEngine.classifyRuleChange(FrictionRuleId.RAISE_CATEGORY_CAP, oldValueNumeric = 30.0, newValueNumeric = 45.0)
        )
        assertEquals(FrictionSeverity.SEVERE, FrictionGateEngine.classifyRuleChange(FrictionRuleId.DISABLE_AI_PROOF))
        assertEquals(FrictionSeverity.SEVERE, FrictionGateEngine.classifyRuleChange(FrictionRuleId.EMERGENCY_OVERRIDE))
        assertEquals(FrictionSeverity.SEVERE, FrictionGateEngine.classifyRuleChange(FrictionRuleId.DELETE_BOSS))
        assertEquals(FrictionSeverity.SEVERE, FrictionGateEngine.classifyRuleChange(FrictionRuleId.LOOSEN_FRICTION_GATE, 20.0, 10.0))
        assertEquals(FrictionSeverity.SEVERE, FrictionGateEngine.classifyRuleChange(FrictionRuleId.ENABLE_FREE_WEEKDAY_OVERRIDE))
        assertEquals(FrictionSeverity.STANDARD, FrictionGateEngine.classifyRuleChange(FrictionRuleId.SHORTEN_FOCUS_TIMER, 50.0, 25.0))
        assertEquals(FrictionSeverity.STANDARD, FrictionGateEngine.classifyRuleChange(FrictionRuleId.DISABLE_SPOKE))
    }

    @Test
    fun countdownFloorAndAntiSkipGuard_enforceMinimumTwentySeconds() {
        val lowConfig = WarningDisplayConfig(countdownSeconds = 3)
        assertEquals(20, lowConfig.sanitized().countdownSeconds)
        assertEquals(20, FrictionGateEngine.effectiveCountdownSeconds(0))

        val session = FrictionGateEngine.startSession(
            ruleId = FrictionRuleId.RAISE_CATEGORY_CAP,
            severity = FrictionSeverity.SEVERE,
            quotes = FrictionDefaultQuotes.allBuiltIns(),
            warningConfig = lowConfig,
            nowEpochMs = baseMs,
            seed = 7L
        )
        assertEquals(20, session.requiredCountdownSeconds)

        // Backwards clock skew still blocked with full 20s remaining
        val skewResult = FrictionGateEngine.canSubmit(session, session.requiredVerifierQuote!!.text, baseMs - 5_000L)
        assertTrue(skewResult is GateSubmitResult.CountdownNotFinished)
        assertEquals(20, (skewResult as GateSubmitResult.CountdownNotFinished).remainingSeconds)

        // 19s elapsed still blocked
        val earlyResult = FrictionGateEngine.canSubmit(session, session.requiredVerifierQuote!!.text, baseMs + 19_000L)
        assertTrue(earlyResult is GateSubmitResult.CountdownNotFinished)
        assertEquals(1, (earlyResult as GateSubmitResult.CountdownNotFinished).remainingSeconds)

        // 20s elapsed passes countdown
        val ready = FrictionGateEngine.canSubmit(session, session.requiredVerifierQuote!!.text, baseMs + 20_000L)
        assertEquals(GateSubmitResult.Ready, ready)
    }

    @Test
    fun typedVerifier_matchesNormalizedTextAndRejectsMismatches() {
        assertEquals("Am I choosing to be a bum?", FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK.text)
        val session = FrictionGateEngine.startSession(
            ruleId = FrictionRuleId.EMERGENCY_OVERRIDE,
            severity = FrictionSeverity.SEVERE,
            quotes = listOf(FrictionDefaultQuotes.DEFAULT_REALITY_CHECK_FALLBACK, FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK),
            nowEpochMs = baseMs,
            seed = 1L
        )

        val mismatch = FrictionGateEngine.canSubmit(session, "nope", baseMs + 25_000L)
        assertTrue(mismatch is GateSubmitResult.QuoteMismatch)

        val normalizedOk = FrictionGateEngine.canSubmit(
            session = session,
            typedInput = "  am i   choosing TO BE a bum?  ",
            nowEpochMs = baseMs + 25_000L
        )
        assertEquals(GateSubmitResult.Ready, normalizedOk)
    }

    @Test
    fun confirmBypass_sets24hCooldownOverrideDebtAndEmitsTypedEvents() {
        val session = FrictionGateEngine.startSession(
            ruleId = FrictionRuleId.EMERGENCY_OVERRIDE,
            severity = FrictionSeverity.SEVERE,
            quotes = FrictionDefaultQuotes.allBuiltIns(),
            nowEpochMs = baseMs,
            seed = 2L
        )
        val outcome = FrictionGateEngine.confirmBypass(
            session = session,
            typedInput = session.requiredVerifierQuote!!.text,
            policy = FrictionConsequencePolicy(),
            nowEpochMs = baseMs + 21_000L,
            zoneId = cairoZone,
            note = "Urgent override test"
        )

        val expectedCooldown = baseMs + 21_000L + 24L * 3_600_000L
        assertEquals(expectedCooldown, outcome.cooldownUntilEpochMs)
        assertNotNull(outcome.overrideDebtEntry)
        assertEquals(TimeBankEntryType.OVERRIDE_DEBT, outcome.overrideDebtEntry!!.type)
        assertEquals(-15, outcome.overrideDebtEntry!!.deltaMinutes)
        assertTrue(outcome.events.any { it is HabitatEvent.EmergencyOverrideUsed })
        assertTrue(outcome.events.any { it is HabitatEvent.BumTimeChanged })

        // Cooldown blocks immediate repeat bypass
        val blocked = FrictionGateEngine.canSubmit(
            session = session,
            typedInput = session.requiredVerifierQuote!!.text,
            nowEpochMs = baseMs + 30_000L,
            activeCooldownUntilEpochMs = expectedCooldown
        )
        assertTrue(blocked is GateSubmitResult.CooldownActive)
    }

    @Test
    fun defaultQuotePools_haveExpectedCountsAndProtectAgainstEmptying() {
        assertEquals(15, FrictionDefaultQuotes.gateRealityCheckQuotes.size)
        assertEquals(5, FrictionDefaultQuotes.typedVerifierQuotes.size)
        assertEquals(5, FrictionDefaultQuotes.curboxTamperCallouts.size)

        // Cannot disable the sole remaining enabled quote in a pool
        val singlePool = listOf(FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK)
        val rejectDisable = FrictionGateEngine.validateQuoteMutation(
            currentPool = singlePool,
            targetQuoteId = FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK.id,
            delete = false,
            newEnabled = false
        )
        assertTrue(rejectDisable is QuoteMutationResult.Rejected)

        // Emptied pool falls back cleanly during session start and tamper callout selection
        val fallbackSession = FrictionGateEngine.startSession(
            ruleId = FrictionRuleId.RAISE_CATEGORY_CAP,
            severity = FrictionSeverity.SEVERE,
            quotes = emptyList(),
            nowEpochMs = baseMs
        )
        assertEquals(FrictionDefaultQuotes.DEFAULT_REALITY_CHECK_FALLBACK.id, fallbackSession.realityCheckQuote.id)
        assertEquals(FrictionDefaultQuotes.DEFAULT_VERIFIER_FALLBACK.id, fallbackSession.requiredVerifierQuote?.id)

        val fallbackCallout = FrictionGateEngine.pickCurboxTamperCallout(emptyList(), seed = 99L)
        assertEquals(FrictionDefaultQuotes.DEFAULT_TAMPER_FALLBACK.id, fallbackCallout.id)
    }
}
