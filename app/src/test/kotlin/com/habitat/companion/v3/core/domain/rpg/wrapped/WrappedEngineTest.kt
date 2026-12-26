package com.habitat.companion.v3.core.domain.rpg.wrapped

import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.calendar.ExamModuleDetection
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceCategory
import com.habitat.companion.v3.core.domain.finance.FinanceDirection
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import com.habitat.companion.v3.core.domain.fitness.ExerciseBestRecord
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedEngineTest {

    private val baseEpochMs = 1_766_664_000_000L // 2025-12-25 UTC

    @Test
    fun emptyAndDisabledBundle_emitsZeroFabricationAndFreshChapter() {
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = baseEpochMs,
            localDateIso = "2026-12-25",
            enabledModules = setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI),
            gamblingStats = disabledGamblingSnapshot()
        )
        val weekly = WrappedEngine.buildWeeklyReport(bundle, LocalDate.of(2026, 12, 25))
        assertEquals(7, weekly.stats.size)
        assertFalse(weekly.hasAnyRealData)
        assertEquals(0, weekly.overallActiveDaysCount)
        assertEquals(WrappedDataStatus.NO_DATA, weekly.stats.first { it.id == WrappedWeeklyStatId.FOCUS_MINUTES }.status)
        assertEquals("No data yet", weekly.stats.first { it.id == WrappedWeeklyStatId.FOCUS_MINUTES }.primaryValueFormatted)
        assertEquals(WrappedDataStatus.MODULE_DISABLED, weekly.stats.first { it.id == WrappedWeeklyStatId.ANKI_REVIEWS }.status)
        assertEquals("Module turned off", weekly.stats.first { it.id == WrappedWeeklyStatId.ANKI_REVIEWS }.primaryValueFormatted)
        assertEquals(WrappedDataStatus.MODULE_DISABLED, weekly.stats.first { it.id == WrappedWeeklyStatId.FINANCE_ADHERENCE }.status)
        assertEquals(WrappedDataStatus.MODULE_DISABLED, weekly.stats.first { it.id == WrappedWeeklyStatId.RPG_MOMENTUM }.status)

        val yearly = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        assertEquals(14, yearly.pages.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14), yearly.pages.map { it.pageIndex })
        assertFalse(yearly.hasAnyRealData)
        assertEquals("Fresh Chapter", yearly.archetypeTitle)
        assertEquals("fresh_chapter", yearly.archetypeKey)
        val p13 = yearly.pages.first { it.id == WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY }
        assertEquals(WrappedDataStatus.OPTED_OUT, p13.status)
        assertEquals("Opted out", p13.headlineMetric)
    }

    @Test
    fun weeklyAndYearly_excludeAllStakeEntriesFromFocusAndTimeBankTotals() {
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = baseEpochMs,
            localDateIso = "2026-12-25",
            enabledModules = setOf(HabitatModuleId.CURBOX),
            timeBankEntries = listOf(
                TimeBankEntry("f1", baseEpochMs, "2026-12-24", TimeBankEntryType.FOCUS_EARN, TimeBankCategory.FOCUS, 20, "focus_min=100"),
                TimeBankEntry("s1", baseEpochMs, "2026-12-24", TimeBankEntryType.STAKE_LOCK, TimeBankCategory.SYSTEM, -50, "stake lock"),
                TimeBankEntry("s2", baseEpochMs, "2026-12-24", TimeBankEntryType.STAKE_WIN, TimeBankCategory.SYSTEM, 90, "stake win"),
                TimeBankEntry("s3", baseEpochMs, "2026-12-24", TimeBankEntryType.STAKE_LOSS, TimeBankCategory.SYSTEM, -30, "stake loss")
            )
        )
        val weekly = WrappedEngine.buildWeeklyReport(bundle, LocalDate.of(2026, 12, 25))
        val focusStat = weekly.stats.first { it.id == WrappedWeeklyStatId.FOCUS_MINUTES }
        val tbStat = weekly.stats.first { it.id == WrappedWeeklyStatId.BUM_TIME_DISCIPLINE }
        assertEquals(100L, focusStat.rawNumericValue)
        assertEquals("100 min", focusStat.primaryValueFormatted)
        assertEquals(20L, tbStat.rawNumericValue)

        val yearly = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        val p2 = yearly.pages.first { it.id == WrappedYearlyPageId.P02_FOCUS_DEEP_WORK }
        val p3 = yearly.pages.first { it.id == WrappedYearlyPageId.P03_TIME_BANK_ECONOMY }
        assertEquals("100 min", p2.headlineMetric)
        assertEquals("+20m earned", p3.headlineMetric)
    }

    @Test
    fun financePage_neverLeaksMerchantLabelsAndFormatsMinorUnitsExact() {
        val secretMerchant = "ACME_SECRET_BISTRO_CARD_4242"
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = baseEpochMs,
            localDateIso = "2026-12-25",
            enabledModules = setOf(HabitatModuleId.FINANCE_ALERTS),
            financeBudgetConfig = FinanceBudgetConfig(primaryCurrencyCode = "EGP", dailyCapMinor = 30_000L),
            financeTransactions = listOf(
                ParsedFinanceTransaction(
                    fingerprintSha256 = "h1",
                    occurredAtEpochMs = baseEpochMs,
                    localDateIso = "2026-12-24",
                    amountMinor = 125_050L,
                    currencyCode = "EGP",
                    direction = FinanceDirection.EXPENSE,
                    category = FinanceCategory.DINING_CAFE,
                    sanitizedMerchantLabel = secretMerchant,
                    providerLabel = "BANK",
                    sourceChannel = FinanceSourceChannel.NOTIFICATION
                ),
                ParsedFinanceTransaction(
                    fingerprintSha256 = "h2",
                    occurredAtEpochMs = baseEpochMs,
                    localDateIso = "2026-12-24",
                    amountMinor = 5_000L,
                    currencyCode = "EGP",
                    direction = FinanceDirection.REFUND_REVERSAL,
                    category = FinanceCategory.DINING_CAFE,
                    sanitizedMerchantLabel = secretMerchant,
                    providerLabel = "BANK",
                    sourceChannel = FinanceSourceChannel.NOTIFICATION
                )
            )
        )
        val yearly = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        val p9 = yearly.pages.first { it.id == WrappedYearlyPageId.P09_FINANCE_DISCIPLINE_SUMMARY }
        assertEquals(WrappedDataStatus.HAS_DATA, p9.status)
        assertEquals("1,200.50 EGP", p9.headlineMetric)
        val combinedText = listOf(p9.title, p9.headlineMetric, p9.narrative, p9.detailBullets.joinToString(" "), p9.shareCard.subline).joinToString(" ")
        assertFalse(combinedText.contains(secretMerchant))
        assertFalse(combinedText.contains("4242"))
        assertTrue(p9.detailBullets.any { it.contains("Dining cafe") })
    }

    @Test
    fun yearBoundaryFiltering_excludesPriorYearRecordsAndArchetypeIsDeterministic() {
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = baseEpochMs,
            localDateIso = "2026-12-25",
            enabledModules = HabitatModuleId.entries.toSet(),
            timeBankEntries = listOf(
                TimeBankEntry("y2025", baseEpochMs, "2025-12-31", TimeBankEntryType.FOCUS_EARN, TimeBankCategory.FOCUS, 40, "focus_min=200"),
                TimeBankEntry("y2026", baseEpochMs, "2026-06-15", TimeBankEntryType.FOCUS_EARN, TimeBankCategory.FOCUS, 18, "focus_min=90")
            ),
            ankiHistory = listOf(
                AnkiDailyHistoryEntry("2025-12-30", 100, 0, true, true),
                AnkiDailyHistoryEntry("2026-06-15", 45, 5, true, false)
            ),
            healthHistory = listOf(
                HealthDailyHistoryEntry("2026-06-15", 8_500L, 460, 2_100.0, 120.0, 1, 84, true)
            ),
            workouts = listOf(
                OpenGymWorkoutSession("w1", null, "Push", baseEpochMs, baseEpochMs + 3_600_000L, 60, "2026-06-15", emptyList(), 12, 4_000.0, setOf("Chest"), OpenGymImportFormat.JSON, "opengym")
            ),
            exerciseBests = mapOf(
                "bench" to ExerciseBestRecord("bench", "Bench Press", 80.0, 101.3, 640.0, "2026-06-15")
            ),
            examModules = listOf(
                ExamModuleDetection("ex1", "Final", "DIG206", "2026-05-12", baseEpochMs, baseEpochMs + 7_200_000L)
            ),
            rpgCore = RpgCoreSnapshot.initial().copy(level = 3, totalXp = 210, longestStreakDays = 5, lifetimeGoldEarned = 90),
            rpgLedgerEntries = listOf(
                RpgLedgerEntry(
                    id = "r1",
                    epochMs = baseEpochMs,
                    localDateIso = "2026-06-15",
                    type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
                    xpDelta = 20,
                    goldDelta = 10,
                    referenceId = "t:1"
                )
            ),
            gamblingStats = disabledGamblingSnapshot()
        )
        val first = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        val second = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        assertEquals(first, second)
        assertEquals("90 min", first.pages.first { it.id == WrappedYearlyPageId.P02_FOCUS_DEEP_WORK }.headlineMetric)
        assertEquals("45 reviews", first.pages.first { it.id == WrappedYearlyPageId.P05_ANKI_RECALL_STREAK }.headlineMetric)
        assertEquals(WrappedEngine.computeContentDiffKey(null, first), WrappedEngine.computeContentDiffKey(null, second))
    }

    @Test
    fun weeklyDeltaPercent_comparesAgainstPriorWeekAndSkipsWhenPriorEmpty() {
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = baseEpochMs,
            localDateIso = "2026-12-25",
            enabledModules = setOf(HabitatModuleId.ANKI_DROID),
            ankiHistory = listOf(
                AnkiDailyHistoryEntry("2026-12-15", 50, 0, true, false),
                AnkiDailyHistoryEntry("2026-12-22", 75, 0, true, false)
            )
        )
        val report = WrappedEngine.buildWeeklyReport(bundle, LocalDate.of(2026, 12, 25))
        val anki = report.stats.first { it.id == WrappedWeeklyStatId.ANKI_REVIEWS }
        assertEquals("75 reviews", anki.primaryValueFormatted)
        assertEquals("+50% vs prior week", anki.secondaryDeltaText)
    }

    private fun disabledGamblingSnapshot() = GamblingStatsSnapshot(
        gamblingEnabled = false,
        activeCurrency = GamblingStakeCurrency.BUM_TIME_MINUTES,
        pausedUntilEpochMs = null,
        dailyCounters = GamblingDailyCounters(),
        lifetimeRounds = 0,
        lifetimeWins = 0,
        lifetimeLosses = 0,
        lifetimePushes = 0,
        lifetimeNetGoldDelta = 0,
        lifetimeNetMinutesDelta = 0,
        roundsByMode = emptyMap(),
        activeBlackjackHand = null,
        recentHistory = emptyList(),
        modesMetadata = emptyList()
    )
}
