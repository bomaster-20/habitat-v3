package com.habitat.companion.v3.core.domain.timebank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class TimeBankEngineTest {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")
    private val mondayNoonMs: Long = LocalDate.of(2026, 12, 21)
        .atTime(12, 0)
        .atZone(cairoZone)
        .toInstant()
        .toEpochMilli()
    private val fridayNoonMs: Long = LocalDate.of(2026, 12, 25)
        .atTime(12, 0)
        .atZone(cairoZone)
        .toInstant()
        .toEpochMilli()
    private val sundayNoonMs: Long = LocalDate.of(2026, 12, 27)
        .atTime(12, 0)
        .atZone(cairoZone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun focusReward_matchesV2TableAndMinimumThreshold() {
        val cfg = TimeBankConfig()
        assertEquals(0, TimeBankEngine.calculateFocusReward(0, cfg))
        assertEquals(0, TimeBankEngine.calculateFocusReward(14, cfg))
        assertEquals(3, TimeBankEngine.calculateFocusReward(15, cfg))
        assertEquals(5, TimeBankEngine.calculateFocusReward(25, cfg))
        assertEquals(10, TimeBankEngine.calculateFocusReward(50, cfg))
        assertEquals(18, TimeBankEngine.calculateFocusReward(90, cfg))
        assertEquals(36, TimeBankEngine.calculateFocusReward(180, cfg))
        // Clamped at max 180m
        assertEquals(36, TimeBankEngine.calculateFocusReward(240, cfg))
    }

    @Test
    fun earn_enforcesDailyCategoryCapsAndAnkiExactFit() {
        val cfg = TimeBankConfig()
        val entries = mutableListOf<TimeBankEntry>()

        // ANKI S1 (15) + S2 (10) = 25 exact fit
        val s1 = TimeBankEngine.earn(
            config = cfg,
            existingEntries = entries,
            type = TimeBankEntryType.ANKI_STAGE1_EARN,
            category = TimeBankCategory.ANKI,
            requestedMinutes = 15,
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertEquals(15, s1.creditedMinutes)
        assertEquals(0, s1.cappedOutMinutes)
        entries += s1.newEntry!!

        val s2 = TimeBankEngine.earn(
            config = cfg,
            existingEntries = entries,
            type = TimeBankEntryType.ANKI_STAGE2_EARN,
            category = TimeBankCategory.ANKI,
            requestedMinutes = 10,
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertEquals(10, s2.creditedMinutes)
        assertEquals(0, s2.cappedOutMinutes)
        entries += s2.newEntry!!

        // Overflow clipped completely
        val s3 = TimeBankEngine.earn(
            config = cfg,
            existingEntries = entries,
            type = TimeBankEntryType.ANKI_STAGE2_EARN,
            category = TimeBankCategory.ANKI,
            requestedMinutes = 5,
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertEquals(0, s3.creditedMinutes)
        assertEquals(5, s3.cappedOutMinutes)
        assertNull(s3.newEntry)

        // LABS cap = 30m (25 -> ok, +10 -> 5 credited / 5 clipped)
        val lab1 = TimeBankEngine.earn(cfg, entries, TimeBankEntryType.NON_STUDY_EARN, TimeBankCategory.LABS, 25, mondayNoonMs, cairoZone)
        assertEquals(25, lab1.creditedMinutes)
        entries += lab1.newEntry!!
        val lab2 = TimeBankEngine.earn(cfg, entries, TimeBankEntryType.NON_STUDY_EARN, TimeBankCategory.LABS, 10, mondayNoonMs, cairoZone)
        assertEquals(5, lab2.creditedMinutes)
        assertEquals(5, lab2.cappedOutMinutes)

        // LECTURES cap = 20m
        val lec = TimeBankEngine.earn(cfg, entries, TimeBankEntryType.NON_STUDY_EARN, TimeBankCategory.LECTURES, 35, mondayNoonMs, cairoZone)
        assertEquals(20, lec.creditedMinutes)
        assertEquals(15, lec.cappedOutMinutes)

        // TASKS_MISC cap = 40m
        val misc = TimeBankEngine.earn(cfg, entries, TimeBankEntryType.NON_STUDY_EARN, TimeBankCategory.TASKS_MISC, 45, mondayNoonMs, cairoZone)
        assertEquals(40, misc.creditedMinutes)
        assertEquals(5, misc.cappedOutMinutes)
    }

    @Test
    fun earlyRelock_refundsWholeMinutesClampsSkewAndPreventsDoubleRefund() {
        val cfg = TimeBankConfig()
        val entries = mutableListOf<TimeBankEntry>()
        val earned = TimeBankEngine.earnFromFocus(90, cfg, entries, mondayNoonMs, cairoZone)
        assertEquals(18, earned.creditedMinutes)
        entries += earned.newEntry!!

        val spend = TimeBankEngine.startBumSession(
            plannedMinutes = 10,
            config = cfg,
            entries = entries,
            activeSession = null,
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertTrue(spend is SpendOutcome.Success)
        val session = (spend as SpendOutcome.Success).session
        entries += spend.spendEntry

        // 60s elapsed -> +9m refund
        val relock60 = TimeBankEngine.earlyRelockSession(
            session = session,
            entries = entries,
            nowEpochMs = mondayNoonMs + 60_000L,
            zoneId = cairoZone
        )
        assertTrue(relock60 is RelockOutcome.Success)
        val ok60 = relock60 as RelockOutcome.Success
        assertEquals(9, ok60.refundMinutes)
        assertEquals(60L, ok60.elapsedSeconds)
        assertNotNull(ok60.refundEntry)
        entries += ok60.refundEntry!!

        // Double refund rejected
        val doubleRefund = TimeBankEngine.earlyRelockSession(
            session = session,
            entries = entries,
            nowEpochMs = mondayNoonMs + 65_000L,
            zoneId = cairoZone
        )
        assertTrue(doubleRefund is RelockOutcome.Denied)
        assertEquals(RelockDenialReason.ALREADY_REFUNDED, (doubleRefund as RelockOutcome.Denied).reason)

        // New session: backwards clock skew clamps elapsed to 0s -> full +10m refund
        val session2 = (TimeBankEngine.startBumSession(10, cfg, entries, null, mondayNoonMs + 120_000L, cairoZone) as SpendOutcome.Success)
        entries += session2.spendEntry
        val skew = TimeBankEngine.earlyRelockSession(
            session = session2.session,
            entries = entries,
            nowEpochMs = mondayNoonMs - 999_000L,
            zoneId = cairoZone
        ) as RelockOutcome.Success
        assertEquals(0L, skew.elapsedSeconds)
        assertEquals(10, skew.refundMinutes)
        entries += skew.refundEntry!!

        // New session: 10m+ elapsed -> 0m refund
        val session3 = (TimeBankEngine.startBumSession(10, cfg, entries, null, mondayNoonMs + 240_000L, cairoZone) as SpendOutcome.Success)
        entries += session3.spendEntry
        val expired = TimeBankEngine.earlyRelockSession(
            session = session3.session,
            entries = entries,
            nowEpochMs = mondayNoonMs + 240_000L + 650_000L,
            zoneId = cairoZone
        ) as RelockOutcome.Success
        assertEquals(0, expired.refundMinutes)
        assertNull(expired.refundEntry)
    }

    @Test
    fun weekendConfig_defaultsEgyptFriSatSupportsCustomSatSunAndHardCapsExtraDay() {
        val egyptCfg = TimeBankConfig()
        val friSnap = TimeBankEngine.computeSnapshot(egyptCfg, emptyList(), null, emptyList(), fridayNoonMs, cairoZone)
        val sunSnap = TimeBankEngine.computeSnapshot(egyptCfg, emptyList(), null, emptyList(), sundayNoonMs, cairoZone)
        assertTrue(friSnap.isWeekendToday)
        assertTrue(!sunSnap.isWeekendToday)

        val intlCfg = TimeBankConfig(weekendDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        val friIntl = TimeBankEngine.computeSnapshot(intlCfg, emptyList(), null, emptyList(), fridayNoonMs, cairoZone)
        val sunIntl = TimeBankEngine.computeSnapshot(intlCfg, emptyList(), null, emptyList(), sundayNoonMs, cairoZone)
        assertTrue(!friIntl.isWeekendToday)
        assertTrue(sunIntl.isWeekendToday)

        assertTrue(TimeBankEngine.evaluateExtraWeekendDayEligibility(0, egyptCfg) is ExtraWeekendEligibility.Eligible)
        assertTrue(TimeBankEngine.evaluateExtraWeekendDayEligibility(1, egyptCfg) is ExtraWeekendEligibility.Denied)
    }

    @Test
    fun freeWeekdayEligibility_enforcesEveryRuleAndDenialReason() {
        val cfg = TimeBankConfig(maxFreeWeekdaysPerMonth = 2)

        val examDenied = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = true,
            allCurrentWeekRequiredTasksDone = true,
            hasUnresolvedRuleBreakCooldown = false,
            passesUsedThisMonth = 0,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 0,
            config = cfg
        )
        assertEquals(FreeWeekdayDenialReason.EXAM_WEEK_BLOCKED, (examDenied as FreeWeekdayEligibility.Denied).reason)

        val capDenied = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = false,
            allCurrentWeekRequiredTasksDone = true,
            hasUnresolvedRuleBreakCooldown = false,
            passesUsedThisMonth = 2,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 0,
            config = cfg
        )
        assertEquals(FreeWeekdayDenialReason.MONTHLY_CAP_REACHED, (capDenied as FreeWeekdayEligibility.Denied).reason)

        val tasksDenied = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = false,
            allCurrentWeekRequiredTasksDone = false,
            hasUnresolvedRuleBreakCooldown = false,
            passesUsedThisMonth = 0,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 0,
            config = cfg
        )
        assertEquals(FreeWeekdayDenialReason.REQUIRED_TASKS_INCOMPLETE, (tasksDenied as FreeWeekdayEligibility.Denied).reason)

        val cooldownDenied = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = false,
            allCurrentWeekRequiredTasksDone = true,
            hasUnresolvedRuleBreakCooldown = true,
            passesUsedThisMonth = 0,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 0,
            config = cfg
        )
        assertEquals(FreeWeekdayDenialReason.RULE_BREAK_COOLDOWN_ACTIVE, (cooldownDenied as FreeWeekdayEligibility.Denied).reason)

        val debtDenied = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = false,
            allCurrentWeekRequiredTasksDone = true,
            hasUnresolvedRuleBreakCooldown = false,
            passesUsedThisMonth = 0,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 15,
            config = cfg
        )
        assertEquals(FreeWeekdayDenialReason.INSUFFICIENT_BALANCE_OR_DEBT, (debtDenied as FreeWeekdayEligibility.Denied).reason)

        val eligible = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = false,
            allCurrentWeekRequiredTasksDone = true,
            hasUnresolvedRuleBreakCooldown = false,
            passesUsedThisMonth = 1,
            isAlreadyWeekendOrActive = false,
            debtMinutes = 0,
            config = cfg
        )
        assertTrue(eligible is FreeWeekdayEligibility.Eligible)
    }

    @Test
    fun goldExchangeAndWeeklySummary_computeExactLedgerTotals() {
        val cfg = TimeBankConfig(goldExchangeCost = 30, goldExchangeRewardMinutes = 10)
        assertTrue(TimeBankEngine.exchangeGoldForBumMinutes(29, cfg, mondayNoonMs, cairoZone) is GoldExchangeOutcome.Denied)
        val ok = TimeBankEngine.exchangeGoldForBumMinutes(35, cfg, mondayNoonMs, cairoZone) as GoldExchangeOutcome.Success
        assertEquals(30, ok.goldDebited)
        assertEquals(10, ok.bumMinutesCredited)

        val entries = mutableListOf<TimeBankEntry>()
        entries += TimeBankEngine.earnFromFocus(50, cfg, entries, mondayNoonMs, cairoZone).newEntry!! // +10m earned, 50m focus
        entries += ok.creditEntry // +10m earned
        val spend = TimeBankEngine.startBumSession(10, cfg, entries, null, mondayNoonMs, cairoZone) as SpendOutcome.Success
        entries += spend.spendEntry
        val relock = TimeBankEngine.earlyRelockSession(spend.session, entries, mondayNoonMs + 60_000L, cairoZone) as RelockOutcome.Success
        entries += relock.refundEntry!! // +9m refund -> net used 1m

        val summary = TimeBankEngine.buildDailyWeeklySummary(entries, cfg, mondayNoonMs, cairoZone)
        assertEquals(50, summary.weeklyFocusMinutes)
        assertEquals(1, summary.weeklyBumUsedMinutes)
        // saved = 9m refund + (20m earned - 1m used) unused earned = 28m
        assertEquals(28, summary.weeklyBumSavedMinutes)
    }

    @Test
    fun debtFirstPaydown_consumesEarnBeforeCreditingAvailable() {
        val cfg = TimeBankConfig()
        val debtEntry = TimeBankEntry(
            id = "d1",
            epochMs = mondayNoonMs - 10_000L,
            localDateIso = LocalDate.of(2026, 12, 21).toString(),
            type = TimeBankEntryType.OVERRIDE_DEBT,
            category = TimeBankCategory.SYSTEM,
            deltaMinutes = -15
        )
        val outcome = TimeBankEngine.earnFromFocus(
            completedFocusMinutes = 50, // +10m reward
            config = cfg,
            existingEntries = listOf(debtEntry),
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertEquals(0, outcome.creditedMinutes)
        assertEquals(10, outcome.debtRepaidMinutes)
        val snap = TimeBankEngine.computeSnapshot(
            config = cfg,
            entries = listOf(debtEntry, outcome.debtPaydownEntry!!),
            activeSession = null,
            nowEpochMs = mondayNoonMs,
            zoneId = cairoZone
        )
        assertEquals(5, snap.debtMinutes)
        assertEquals(0, snap.todayAvailableMinutes)
    }
}
