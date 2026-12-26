package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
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
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RpgWrappedCoordinatorTest {

    private class InMemoryWrappedStore : WrappedPreferencesStore {
        private val _state = MutableStateFlow(WrappedPersistedState())
        override val state: Flow<WrappedPersistedState> = _state.asStateFlow()

        private val _syntheticState = MutableStateFlow(WrappedPersistedState())
        override val syntheticState: StateFlow<WrappedPersistedState> = _syntheticState.asStateFlow()

        var mutationWrites: Int = 0

        override suspend fun currentState(): WrappedPersistedState = _state.value

        override suspend fun <T> mutateAtomically(
            transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
        ): T {
            val current = _state.value
            val (next, out) = transform(current)
            if (next != current) {
                mutationWrites += 1
                val sorted = next.archivedWeekReports.entries.sortedBy { it.key }
                val capped = if (sorted.size > WrappedPreferencesStore.MAX_ARCHIVED_WEEKS) {
                    sorted.takeLast(WrappedPreferencesStore.MAX_ARCHIVED_WEEKS)
                } else sorted
                val map = LinkedHashMap<String, com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport>()
                capped.forEach { (k, v) -> map[k] = v }
                _state.value = next.copy(archivedWeekReports = map)
            }
            return out
        }

        override suspend fun resetWrappedArchive() {
            _state.value = WrappedPersistedState()
        }

        override suspend fun replaceFromBackup(restored: WrappedPersistedState) {
            _state.value = restored
        }

        override suspend fun <T> mutateSynthetic(
            transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
        ): T {
            val (next, out) = transform(_syntheticState.value)
            _syntheticState.value = next
            return out
        }

        override suspend fun clearSyntheticWrappedState(): Int {
            val had = _syntheticState.value.latestWeekly != null || _syntheticState.value.latestYearly != null
            _syntheticState.value = WrappedPersistedState()
            return if (had) 1 else 0
        }
    }

    private class ReadOnlyStubTimeBankRepo(
        private val entries: List<TimeBankEntry>
    ) : TimeBankRepository {
        var writeCalls: Int = 0

        override val config: Flow<TimeBankConfig> = flowOf(TimeBankConfig())
        override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> =
            throw AssertionError("Unexpected observeSnapshot")
        override fun observeEntries(): Flow<List<TimeBankEntry>> = flowOf(entries)
        override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = flowOf(emptyList())
        override suspend fun updateConfig(config: TimeBankConfig) { writeCalls += 1; error("Read-only!") }
        override suspend fun earn(
            type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int,
            nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?,
            routeToDebtFirst: Boolean, debtPaydownMultiplier: Double,
            routeToPiggyBank: Boolean, isSyntheticDev: Boolean
        ): EarnOutcome { writeCalls += 1; error("Read-only!") }
        override suspend fun earnFromFocus(
            completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId,
            referenceId: String?, isSyntheticDev: Boolean
        ): EarnOutcome { writeCalls += 1; error("Read-only!") }
        override suspend fun startBumSession(
            plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId,
            authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean
        ): SpendOutcome { writeCalls += 1; error("Read-only!") }
        override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome { writeCalls += 1; error("Read-only!") }
        override suspend fun grantFreeWeekdayPass(
            isExamWeek: Boolean,
            allCurrentWeekRequiredTasksDone: Boolean,
            hasUnresolvedRuleBreakCooldown: Boolean,
            source: String,
            nowEpochMs: Long,
            zoneId: ZoneId,
            isSyntheticDev: Boolean
        ): FreeWeekdayEligibility { writeCalls += 1; error("Read-only!") }
        override suspend fun recordRuleBreakPenalty(
            penaltyMinutes: Int,
            reason: String,
            referenceId: String?,
            nowEpochMs: Long,
            zoneId: ZoneId,
            isDebt: Boolean,
            isSyntheticDev: Boolean
        ): TimeBankEntry { writeCalls += 1; error("Read-only!") }
        override suspend fun appendEntry(entry: TimeBankEntry) { writeCalls += 1; error("Read-only!") }
        override suspend fun clearSyntheticDevEntries(): Int { writeCalls += 1; error("Read-only!") }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun generateWeekly_isReadOnlyAndDedupesIdenticalRunsViaDiffKey() = runTest {
        val store = InMemoryWrappedStore()
        val tbRepo = ReadOnlyStubTimeBankRepo(
            listOf(
                TimeBankEntry("f1", 1_766_664_000_000L, "2026-12-24", TimeBankEntryType.FOCUS_EARN, TimeBankCategory.FOCUS, 12, "focus_min=60")
            )
        )
        val bus = DefaultHabitatEventBus()
        val events = mutableListOf<HabitatEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.events.collect { events += it }
        }
        val coordinator = RpgWrappedCoordinator(
            preferencesStore = store,
            eventBus = bus,
            enabledModulesProvider = { setOf(HabitatModuleId.CURBOX) },
            timeBankRepository = tbRepo,
            scope = backgroundScope
        )
        val weekEnd = LocalDate.of(2026, 12, 25)
        val r1 = coordinator.generateWeeklyWrapped(weekEnd, 1_766_664_000_000L, ZoneId.of("UTC"))
        val r2 = coordinator.generateWeeklyWrapped(weekEnd, 1_766_664_005_000L, ZoneId.of("UTC"))
        assertEquals(r1.stats, r2.stats)
        assertEquals(0, tbRepo.writeCalls)
        assertEquals(1, store.mutationWrites)
        assertEquals(1, events.count { it is HabitatEvent.WrappedGenerated })
        job.cancel()
    }

    @Test
    fun archive_capsWeeklyReportsAt12Fifo() = runTest {
        val store = InMemoryWrappedStore()
        val coordinator = RpgWrappedCoordinator(
            preferencesStore = store,
            enabledModulesProvider = { setOf(HabitatModuleId.CURBOX) },
            scope = backgroundScope
        )
        val base = LocalDate.of(2026, 1, 10)
        for (i in 0 until 15) {
            coordinator.generateWeeklyWrapped(base.plusWeeks(i.toLong()), 1_766_664_000_000L + i, ZoneId.of("UTC"))
        }
        val archived = store.currentState().archivedWeekReports
        assertEquals(12, archived.size)
        assertFalse(archived.containsKey(base.toString()))
        assertTrue(archived.containsKey(base.plusWeeks(14).toString()))
    }

    @Test
    fun syntheticDevLabSimulations_neverTouchRealStore() = runTest {
        val store = InMemoryWrappedStore()
        val coordinator = RpgWrappedCoordinator(
            preferencesStore = store,
            enabledModulesProvider = { emptySet() },
            scope = backgroundScope
        )
        coordinator.simulateWeeklyWrapped(sparse = false, nowEpochMs = 1_766_664_000_000L, zoneId = ZoneId.of("UTC"))
        coordinator.simulateYearlyWrapped(year = 2026, sparse = true, nowEpochMs = 1_766_664_000_000L, zoneId = ZoneId.of("UTC"))
        assertNull(store.currentState().latestWeekly)
        assertNull(store.currentState().latestYearly)
        assertEquals(0, store.mutationWrites)
        assertEquals(14, store.syntheticState.value.latestYearly?.pages?.size)
        assertEquals("Fresh Chapter", store.syntheticState.value.latestYearly?.archetypeTitle)

        val cleared = coordinator.clearSyntheticWrappedState()
        assertEquals(1, cleared)
        assertNull(store.syntheticState.value.latestWeekly)
        assertNull(store.syntheticState.value.latestYearly)
    }
}
