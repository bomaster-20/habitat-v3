package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.ofType
import com.habitat.companion.v3.core.domain.health.DailyNutritionSummary
import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthPermissionStatus
import com.habitat.companion.v3.core.domain.health.HealthRecoveryEngine
import com.habitat.companion.v3.core.domain.health.HealthSdkAvailability
import com.habitat.companion.v3.core.domain.health.HealthTargetsConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HealthReadOnlyAndDedupTest {

    @Test
    fun contractConstants_containOnlyReadPermissionsAndZeroWriteOrBackground() {
        assertTrue(HealthConnectContractConstants.REQUIRED_READ_PERMISSIONS.isNotEmpty())
        for (perm in HealthConnectContractConstants.REQUIRED_READ_PERMISSIONS) {
            assertTrue("Expected health.READ_ prefix: $perm", perm.startsWith("android.permission.health.READ_"))
            assertTrue("Forbidden WRITE_ permission: $perm", !perm.contains("WRITE_"))
            assertTrue("Forbidden BACKGROUND permission: $perm", !perm.contains("BACKGROUND"))
            assertTrue("Forbidden HISTORY permission: $perm", !perm.contains("HISTORY"))
        }

        val forbiddenMethods = listOf("insert", "update", "delete", "write")
        val methodNames = HealthConnectGateway::class.java.declaredMethods.map { it.name.lowercase() }
        for (forbidden in forbiddenMethods) {
            assertTrue(
                "HealthConnectGateway must stay strictly read-only, found '$forbidden'",
                methodNames.none { it.contains(forbidden) }
            )
        }
    }

    @Test
    fun syncCoordinator_dedupsRepeatedEventsAndExposesRecentExercisesForWave8() = runTest {
        val zone = ZoneId.of("Africa/Cairo")
        val nowMs = 1_798_200_000_000L
        val exercise = HealthExerciseSession(
            recordId = "hc_ex_1",
            title = "Morning Pull Session",
            exerciseTypeCode = 70,
            exerciseTypeLabel = "Strength Training",
            startEpochMs = nowMs - 3_600_000L,
            endEpochMs = nowMs - 300_000L,
            durationMinutes = 55,
            sourcePackageName = "com.sec.android.app.shealth",
            caloriesKcal = 310.0
        )
        val fakeGateway = object : HealthConnectGateway {
            override suspend fun readTodaySummary(
                startOfDayEpochMs: Long,
                endOfDayEpochMs: Long,
                epochDay: Long,
                nowEpochMs: Long
            ) = HealthConnectSyncResult.SdkUnavailable

            override fun resolveAvailability() = HealthSdkAvailability.AVAILABLE

            override suspend fun readDailySnapshot(
                localDateIso: String,
                startOfDayEpochMs: Long,
                endOfDayEpochMs: Long,
                nowEpochMs: Long,
                zoneId: ZoneId
            ) = HealthDailySnapshot(
                localDateIso = localDateIso,
                syncedAtEpochMs = nowEpochMs,
                availability = HealthSdkAvailability.AVAILABLE,
                permissionStatus = HealthPermissionStatus.ALL_GRANTED,
                grantedPermissions = HealthConnectContractConstants.REQUIRED_READ_PERMISSIONS,
                stepsCount = 8_500L,
                sleepMinutes = 440,
                activeCaloriesKcal = 400.0,
                nutrition = DailyNutritionSummary(
                    caloriesKcal = 2_500.0,
                    proteinGrams = 145.0,
                    mealEntryCount = 3,
                    sourcePackages = setOf("com.cronometer.android.gold")
                ),
                exerciseSessions = listOf(exercise),
                sourcesObserved = setOf("com.cronometer.android.gold", "com.sec.android.app.shealth")
            )
        }

        val store = InMemoryHealthPreferencesStore(HealthTargetsConfig())
        val bus = DefaultHabitatEventBus()
        val syncedEvents = mutableListOf<HabitatEvent.HealthSnapshotSynced>()
        val cronometerEvents = mutableListOf<HabitatEvent.CronometerTargetReached>()
        val job1 = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.ofType<HabitatEvent.HealthSnapshotSynced>().collect { syncedEvents += it }
        }
        val job2 = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.ofType<HabitatEvent.CronometerTargetReached>().collect { cronometerEvents += it }
        }

        val coordinator = HealthConnectSyncCoordinator(fakeGateway, store, bus)

        // First sync emits both events once and stores exercise bridge.
        val first = coordinator.syncToday(nowMs, zone)
        assertTrue(first.progress.cronometerTargetReached)
        assertEquals(1, syncedEvents.size)
        assertEquals(1, cronometerEvents.size)
        val recent = coordinator.getRecentExerciseSessions()
        assertEquals(1, recent.size)
        assertEquals("com.sec.android.app.shealth", recent.first().sourcePackageName)

        // Second sync with identical snapshot must NOT re-emit either event.
        coordinator.syncToday(nowMs + 60_000L, zone)
        assertEquals(1, syncedEvents.size)
        assertEquals(1, cronometerEvents.size)

        job1.cancel()
        job2.cancel()
    }

    private class InMemoryHealthPreferencesStore(initialTargets: HealthTargetsConfig) : HealthPreferencesStore {
        private val targetsFlow = MutableStateFlow(initialTargets)
        private val lastSyncMsFlow = MutableStateFlow<Long?>(null)
        private val lastDateFlow = MutableStateFlow<String?>(null)
        private val lastDiffFlow = MutableStateFlow<String?>(null)
        private val lastCronoFlow = MutableStateFlow<String?>(null)
        private val historyFlow = MutableStateFlow<List<HealthDailyHistoryEntry>>(emptyList())
        private val exercisesFlow = MutableStateFlow<List<HealthExerciseSession>>(emptyList())
        private val synSnapFlow = MutableStateFlow<HealthDailySnapshot?>(null)
        private val synCronoFlow = MutableStateFlow<String?>(null)

        override val targetsConfig: Flow<HealthTargetsConfig> = targetsFlow
        override val lastSyncEpochMs: Flow<Long?> = lastSyncMsFlow
        override val lastSyncedDateIso: Flow<String?> = lastDateFlow
        override val lastSyncDiffKey: Flow<String?> = lastDiffFlow
        override val lastCronometerReachedDateIso: Flow<String?> = lastCronoFlow
        override val dailyHistory: Flow<List<HealthDailyHistoryEntry>> = historyFlow
        override val recentExerciseSessions: Flow<List<HealthExerciseSession>> = exercisesFlow
        override val syntheticSnapshot: Flow<HealthDailySnapshot?> = synSnapFlow
        override val syntheticCronometerReachedDateIso: Flow<String?> = synCronoFlow

        override suspend fun updateTargetsConfig(config: HealthTargetsConfig) { targetsFlow.value = config }
        override suspend fun recordSyncResult(
            epochMs: Long,
            localDateIso: String,
            diffKey: String,
            historyEntry: HealthDailyHistoryEntry,
            incomingExercises: List<HealthExerciseSession>
        ) {
            lastSyncMsFlow.value = epochMs
            lastDateFlow.value = localDateIso
            lastDiffFlow.value = diffKey
            historyFlow.value = HealthRecoveryEngine.upsertDailyHistory(historyFlow.value, historyEntry)
            exercisesFlow.value = HealthRecoveryEngine.pruneRecentExerciseSessions(
                exercisesFlow.value, incomingExercises, epochMs
            )
        }
        override suspend fun markCronometerReached(localDateIso: String) { lastCronoFlow.value = localDateIso }
        override suspend fun setSyntheticSnapshot(snapshot: HealthDailySnapshot?) { synSnapFlow.value = snapshot }
        override suspend fun markSyntheticCronometerReached(localDateIso: String) { synCronoFlow.value = localDateIso }
        override suspend fun clearSyntheticHealthState(): Int { synSnapFlow.value = null; synCronoFlow.value = null; return 0 }
    }
}
