package com.habitat.companion.v3.core.data.synergy

import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyLiveEvaluator
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HabitatSynergyCoordinatorTest {

    private class FakeSynergyPreferencesStore : SynergyPreferencesStore {
        private val mutex = Mutex()
        private val _state = MutableStateFlow(SynergyPersistedState())
        private val _synthetic = MutableStateFlow(SynergyPersistedState())
        var writeCount: Int = 0

        override val state: Flow<SynergyPersistedState> = _state
        override val syntheticState: StateFlow<SynergyPersistedState> = _synthetic.asStateFlow()

        override suspend fun currentState(): SynergyPersistedState = _state.value

        override suspend fun <T> mutateAtomically(
            transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
        ): T = mutex.withLock {
            val current = _state.value
            val (nextRaw, out) = transform(current)
            val bounded = nextRaw.bounded()
            if (bounded != current) {
                writeCount += 1
                _state.value = bounded
            }
            out
        }

        override suspend fun resetSynergyState() {
            mutex.withLock {
                writeCount += 1
                _state.value = SynergyPersistedState()
            }
        }

        override suspend fun replaceFromBackup(restored: SynergyPersistedState) {
            mutex.withLock {
                writeCount += 1
                _state.value = restored.bounded()
            }
        }

        override suspend fun <T> mutateSynthetic(
            transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
        ): T = mutex.withLock {
            val (nextRaw, out) = transform(_synthetic.value)
            _synthetic.value = nextRaw.copy(
                recentActivations = nextRaw.recentActivations.takeLast(50),
                seenSynergyRefs = nextRaw.seenSynergyRefs.toList().takeLast(500).toCollection(LinkedHashSet()),
                stagedVoiceCandidates = nextRaw.stagedVoiceCandidates.takeLast(25)
            )
            out
        }

        override suspend fun clearSyntheticSynergyState(): Int = mutex.withLock {
            val cur = _synthetic.value
            val count = cur.recentActivations.size + cur.stagedVoiceCandidates.size + cur.discoveredEntries.size
            _synthetic.value = SynergyPersistedState()
            count
        }
    }

    @Test
    fun selfEmittedEvents_areIgnoredForOneHopLoopSafety() = runTest {
        val store = FakeSynergyPreferencesStore()
        val bus = DefaultHabitatEventBus()
        val coordinator = HabitatSynergyCoordinator(
            preferencesStore = store,
            eventBus = bus,
            enabledModulesProvider = { HabitatModuleId.entries.toSet() },
            zoneIdProvider = { ZoneId.of("UTC") },
            autoStartListener = false,
            scope = backgroundScope
        )
        val ts = 1_767_004_200_000L

        assertNull(
            coordinator.handleEvent(
                HabitatEvent.SynergyTriggered(
                    synergyId = SynergyId.EXAM_WEEK_AUTO_LOCKDOWN.name,
                    refKey = "synergy:EXAM_WEEK_AUTO_LOCKDOWN:2026-12-25:exam_3",
                    xpDeltaAwarded = 0,
                    goldDeltaAwarded = 0,
                    timestampEpochMs = ts,
                    source = EventSource.SYNERGY
                )
            )
        )
        assertNull(
            coordinator.handleEvent(
                HabitatEvent.SynergyUnlocked(
                    synergyId = SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC.name,
                    timestampEpochMs = ts
                )
            )
        )
        assertNull(
            coordinator.handleEvent(
                HabitatEvent.WrappedGenerated(
                    periodKind = "WEEKLY",
                    periodKey = "2026-12-25",
                    dataCoverageCount = 3,
                    hasAnyRealData = true,
                    timestampEpochMs = ts
                )
            )
        )
        assertEquals(0, store.writeCount)
    }

    @Test
    fun rpgDisabled_evaluatesReadOnlyWithZeroAwardsAndDedupesRepeatedEvents() = runTest {
        val store = FakeSynergyPreferencesStore()
        val bus = DefaultHabitatEventBus()
        val coordinator = HabitatSynergyCoordinator(
            preferencesStore = store,
            eventBus = bus,
            enabledModulesProvider = { setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI, HabitatModuleId.CALENDAR) },
            zoneIdProvider = { ZoneId.of("UTC") },
            autoStartListener = false,
            scope = backgroundScope
        )
        val ts = 1_767_004_200_000L

        val first = coordinator.handleEvent(
            HabitatEvent.ExamWindowChanged(active = true, label = "Finals", timestampEpochMs = ts)
        )
        assertEquals(SynergyRuntimeStatus.ACTIVE, first?.statusesById?.get(SynergyId.EXAM_WEEK_AUTO_LOCKDOWN))
        assertEquals(7, first?.infographicCards?.size)
        val writesAfterFirst = store.writeCount
        assertEquals(1, writesAfterFirst)
        assertTrue(store.currentState().recentActivations.all { it.xpDeltaAwarded == 0 && it.goldDeltaAwarded == 0 })

        // Repeating the identical event at a later timestamp MUST skip persistence via diffKey dedup
        val second = coordinator.handleEvent(
            HabitatEvent.ExamWindowChanged(active = true, label = "Finals", timestampEpochMs = ts + 60_000L)
        )
        assertTrue(second?.newlyTriggeredRecords.isNullOrEmpty())
        assertEquals(writesAfterFirst, store.writeCount)
    }

    @Test
    fun seenRefsRingBoundedAt500_andDevLabStaysStrictlyInMemory() = runTest {
        val store = FakeSynergyPreferencesStore()
        val bus = DefaultHabitatEventBus()
        val coordinator = HabitatSynergyCoordinator(
            preferencesStore = store,
            eventBus = bus,
            enabledModulesProvider = { HabitatModuleId.DEFAULT_ENABLED_MODULES },
            zoneIdProvider = { ZoneId.of("UTC") },
            autoStartListener = false,
            scope = backgroundScope
        )

        val oversizedRefs = (1..620).mapTo(LinkedHashSet()) { "synergy:TEST:ref_$it" }
        store.replaceFromBackup(SynergyPersistedState(seenSynergyRefs = oversizedRefs))
        assertEquals(SynergyLiveEvaluator.MAX_SEEN_SYNERGY_REFS, store.currentState().seenSynergyRefs.size)
        val writesBeforeDev = store.writeCount

        coordinator.simulateSynergyEvaluation(scenario = "ALL_ACTIVE", nowEpochMs = 1_767_004_200_000L, zoneId = ZoneId.of("UTC"))
        coordinator.simulateVoiceToProofDraft(nowEpochMs = 1_767_004_200_000L, zoneId = ZoneId.of("UTC"))
        assertEquals(writesBeforeDev, store.writeCount)
        assertTrue(store.syntheticState.value.stagedVoiceCandidates.all { !it.autoApproved })

        val cleared = coordinator.clearSyntheticSynergyState()
        assertTrue(cleared > 0)
        assertTrue(store.syntheticState.value.recentActivations.isEmpty())
        assertTrue(store.syntheticState.value.stagedVoiceCandidates.isEmpty())
        assertEquals(writesBeforeDev, store.writeCount)
    }
}
