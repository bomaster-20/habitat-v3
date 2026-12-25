package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.anki.AnkiPermissionState
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.anki.AnkiTrackingConfig
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.ofType
import com.habitat.companion.v3.core.domain.timebank.EarnOutcome
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.core.domain.timebank.TimeBankSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class AnkiContractAndIdempotencyTest {

    @Test
    fun contractConstants_alignWithVendoredSubsetAndRemainReadOnly() {
        assertEquals("com.ichi2.anki", AnkiContractConstants.PACKAGE_ANKI)
        assertEquals("com.ichi2.anki.flashcards", AnkiContractConstants.AUTHORITY)
        assertEquals(
            "com.ichi2.anki.permission.READ_WRITE_DATABASE",
            AnkiContractConstants.PERMISSION_READ_WRITE_DATABASE
        )
        assertEquals("deck_id", AnkiContractConstants.DECK_COL_ID)
        assertEquals("deck_name", AnkiContractConstants.DECK_COL_NAME)
        assertEquals("deck_count", AnkiContractConstants.DECK_COL_COUNTS)
        assertEquals("reps", AnkiContractConstants.CARD_COL_REPS)

        val forbiddenWriteNames = listOf("insert", "update", "delete", "write", "put", "addCard", "addDeck")
        val methodNames = AnkiGateway::class.java.declaredMethods.map { it.name.lowercase() }
        for (forbidden in forbiddenWriteNames) {
            assertTrue(
                "AnkiGateway must stay strictly read-only, found forbidden '$forbidden'",
                methodNames.none { it.contains(forbidden.lowercase()) }
            )
        }
    }

    @Test
    fun syncCoordinator_secondSyncSameDayNeverDoublePaysOrReEmitsStageCleared() = runTest {
        val zone = ZoneId.of("Africa/Cairo")
        val nowMs = 1_798_200_000_000L
        val fakeGateway = object : AnkiGateway {
            override suspend fun pullReadOnlySnapshot(): AnkiSyncResult = AnkiSyncResult.NotInstalled
            override suspend fun readDeckRows(localDateIso: String, nowEpochMs: Long) = AnkiDeckReadResult(
                permissionState = AnkiPermissionState.READY,
                rows = listOf(
                    AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 60)
                ),
                totalCumulativeReps = 600L
            )
        }
        val fakeStore = InMemoryAnkiPreferencesStore(
            AnkiTrackingConfig(trackedDeckPaths = setOf("IPKA::NEU205"))
        )
        val fakeTimeBank = FakeTimeBankRepository()
        val bus = DefaultHabitatEventBus()
        val clearedEvents = mutableListOf<HabitatEvent.AnkiStageCleared>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.ofType<HabitatEvent.AnkiStageCleared>().collect { clearedEvents += it }
        }

        val coordinator = AnkiSyncCoordinator(fakeGateway, fakeStore, fakeTimeBank, bus)

        // First sync unlocks S1 (+15m) and S2 (+10m) = 25m total.
        coordinator.syncAndEvaluate(setOf("NEU205"), nowMs, zone)
        assertEquals(2, fakeTimeBank.entries.value.size)
        assertEquals(25, fakeTimeBank.entries.value.sumOf { it.deltaMinutes })
        assertEquals(2, clearedEvents.size)

        // Second sync same day must NEVER double-credit or re-emit AnkiStageCleared.
        coordinator.syncAndEvaluate(setOf("NEU205"), nowMs + 60_000L, zone)
        assertEquals(2, fakeTimeBank.entries.value.size)
        assertEquals(25, fakeTimeBank.entries.value.sumOf { it.deltaMinutes })
        assertEquals(2, clearedEvents.size)

        collectJob.cancel()
    }

    private class InMemoryAnkiPreferencesStore(initial: AnkiTrackingConfig) : AnkiPreferencesStore {
        private val configFlow = MutableStateFlow(initial)
        private val lastSyncFlow = MutableStateFlow<Long?>(null)
        private val s1Flow = MutableStateFlow<String?>(null)
        private val s2Flow = MutableStateFlow<String?>(null)
        private val historyFlow = MutableStateFlow<List<AnkiDailyHistoryEntry>>(emptyList())
        private val syncKeyFlow = MutableStateFlow<String?>(null)
        private val baseDateFlow = MutableStateFlow<String?>(null)
        private val baseRepsFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())
        private val synDecksFlow = MutableStateFlow<List<AnkiRawDeckRow>>(emptyList())
        private val synS1Flow = MutableStateFlow<String?>(null)
        private val synS2Flow = MutableStateFlow<String?>(null)

        override val trackingConfig: Flow<AnkiTrackingConfig> = configFlow
        override val lastSyncEpochMs: Flow<Long?> = lastSyncFlow
        override val lastAwardedStage1DateIso: Flow<String?> = s1Flow
        override val lastAwardedStage2DateIso: Flow<String?> = s2Flow
        override val dailyHistory: Flow<List<AnkiDailyHistoryEntry>> = historyFlow
        override val lastSyncCompletedKey: Flow<String?> = syncKeyFlow
        override val dailyBaselineDateIso: Flow<String?> = baseDateFlow
        override val dailyBaselineRepsByDeckId: Flow<Map<Long, Long>> = baseRepsFlow
        override val syntheticRawDecks: Flow<List<AnkiRawDeckRow>> = synDecksFlow
        override val syntheticAwardedStage1DateIso: Flow<String?> = synS1Flow
        override val syntheticAwardedStage2DateIso: Flow<String?> = synS2Flow

        override suspend fun updateTrackingConfig(config: AnkiTrackingConfig) { configFlow.value = config }
        override suspend fun recordDailyBaseline(dateIso: String, repsByDeckId: Map<Long, Long>) {
            baseDateFlow.value = dateIso; baseRepsFlow.value = repsByDeckId
        }
        override suspend fun recordSyncResult(epochMs: Long, syncCompletedKey: String, historyEntry: AnkiDailyHistoryEntry) {
            lastSyncFlow.value = epochMs; syncKeyFlow.value = syncCompletedKey
        }
        override suspend fun markStage1Awarded(dateIso: String) { s1Flow.value = dateIso }
        override suspend fun markStage2Awarded(dateIso: String) { s2Flow.value = dateIso }
        override suspend fun setSyntheticRawDecks(rows: List<AnkiRawDeckRow>) { synDecksFlow.value = rows }
        override suspend fun markSyntheticStageAwarded(stage: Int, dateIso: String) {
            if (stage == 1) synS1Flow.value = dateIso else synS2Flow.value = dateIso
        }
        override suspend fun clearSyntheticAnkiState(): Int { synDecksFlow.value = emptyList(); return 0 }
    }

    private class FakeTimeBankRepository : TimeBankRepository {
        val entries = MutableStateFlow<List<TimeBankEntry>>(emptyList())
        override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
        override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> =
            throw UnsupportedOperationException()
        override fun observeEntries(): Flow<List<TimeBankEntry>> = entries
        override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
        override suspend fun updateConfig(config: TimeBankConfig) = Unit
        override suspend fun earn(
            type: TimeBankEntryType,
            category: TimeBankCategory,
            requestedMinutes: Int,
            nowEpochMs: Long,
            zoneId: ZoneId,
            note: String,
            referenceId: String?,
            routeToDebtFirst: Boolean,
            debtPaydownMultiplier: Double,
            routeToPiggyBank: Boolean,
            isSyntheticDev: Boolean
        ): EarnOutcome {
            val entry = TimeBankEntry("e_${entries.value.size}", nowEpochMs, "2026-12-25", type, category, requestedMinutes, note, referenceId, isSyntheticDev)
            entries.value = entries.value + entry
            return EarnOutcome(requestedMinutes, 0, 0, 0, entry)
        }
        override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = throw UnsupportedOperationException()
        override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = throw UnsupportedOperationException()
        override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = throw UnsupportedOperationException()
        override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = throw UnsupportedOperationException()
        override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = throw UnsupportedOperationException()
        override suspend fun appendEntry(entry: TimeBankEntry) { entries.value = entries.value + entry }
        override suspend fun clearSyntheticDevEntries(): Int = 0
    }
}
