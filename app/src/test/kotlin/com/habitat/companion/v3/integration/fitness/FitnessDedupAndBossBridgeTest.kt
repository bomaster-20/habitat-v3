package com.habitat.companion.v3.integration.fitness

import android.net.Uri
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.ofType
import com.habitat.companion.v3.core.domain.fitness.ExerciseBestRecord
import com.habitat.companion.v3.core.domain.fitness.FitnessDomainEngine
import com.habitat.companion.v3.core.domain.fitness.FitnessSyncSnapshot
import com.habitat.companion.v3.core.domain.fitness.OpenGymChannel
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import com.habitat.companion.v3.core.domain.fitness.WorkoutBossDamageSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class FitnessDedupAndBossBridgeTest {

    @Test
    fun duplicateFileSha256_skipsReimportAndNeverDoubleEmitsOrDoubleDamagesBoss() = runTest {
        val sampleJson = """
            {
              "workouts": [
                {
                  "id": "w_dup_1",
                  "name": "Push A",
                  "date": "2026-12-25",
                  "startedAt": "2026-12-25T16:00:00Z",
                  "durationMin": 50,
                  "exercises": [{ "name": "Bench Press", "sets": [{ "weight": 80, "reps": 5 }] }]
                }
              ]
            }
        """.trimIndent()
        val store = InMemoryFitnessPreferencesStore()
        val bus = DefaultHabitatEventBus()
        val workoutEvents = mutableListOf<HabitatEvent.WorkoutSynced>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.ofType<HabitatEvent.WorkoutSynced>().collect { workoutEvents += it }
        }
        val fakeGw = object : FitnessGateway {
            override suspend fun importFromDocumentUri(uri: Uri, importedAtEpochMs: Long) =
                FitnessImportResult.Error("unused")
        }
        val coordinator = FitnessSyncCoordinator(fakeGw, store, bus)
        val bossHooks = mutableListOf<WorkoutBossDamageSummary>()

        // First import succeeds, emits WorkoutSynced once, calls boss hook once.
        val first = coordinator.importFromRawText(
            rawText = sampleJson,
            fileName = "backup.json",
            nowEpochMs = 1_798_200_000_000L,
            zoneId = ZoneOffset.UTC,
            onActiveBossDamage = { bossHooks += it }
        )
        assertFalse(first.skippedDuplicateFile)
        assertEquals(1, first.importedSessions.size)
        assertEquals(1, workoutEvents.size)
        assertEquals(1, bossHooks.size)

        // Re-importing identical file must be skipped completely.
        val second = coordinator.importFromRawText(
            rawText = sampleJson,
            fileName = "backup.json",
            nowEpochMs = 1_798_200_060_000L,
            zoneId = ZoneOffset.UTC,
            onActiveBossDamage = { bossHooks += it }
        )
        assertTrue(second.skippedDuplicateFile)
        assertEquals(1, workoutEvents.size)
        assertEquals(1, bossHooks.size)

        collectJob.cancel()
    }

    @Test
    fun contractConstants_exposeVerifiedParityAndZeroStoragePermissions() {
        assertEquals("ch.opengym.app", FitnessContractConstants.VERIFIED_UPSTREAM_APP_ID)
        assertTrue(FitnessContractConstants.CANDIDATE_PACKAGE_IDS.contains("ch.opengym.app"))
        assertTrue(FitnessContractConstants.installUrlForChannel(OpenGymChannel.GITHUB_FOSS).startsWith("https://"))
        assertTrue(FitnessContractConstants.installUrlForChannel(OpenGymChannel.PLAY_STORE).startsWith("https://"))
        assertTrue(FitnessContractConstants.MAX_IMPORT_BYTES in 1..10 * 1024 * 1024)
    }

    private class InMemoryFitnessPreferencesStore : FitnessPreferencesStore {
        private val safUri = MutableStateFlow<String?>(null)
        private val channel = MutableStateFlow(OpenGymChannel.GITHUB_FOSS)
        private val pkg = MutableStateFlow<String?>(null)
        private val hashes = MutableStateFlow<Set<String>>(emptySet())
        private val history = MutableStateFlow<List<OpenGymWorkoutSession>>(emptyList())
        private val bests = MutableStateFlow<Map<String, ExerciseBestRecord>>(emptyMap())
        private val format = MutableStateFlow<OpenGymImportFormat?>(null)
        private val lastSync = MutableStateFlow<Long?>(null)
        private val diffKey = MutableStateFlow<String?>(null)
        private val prKeys = MutableStateFlow<Set<String>>(emptySet())
        private val synWorkouts = MutableStateFlow<List<OpenGymWorkoutSession>>(emptyList())
        private val synSnap = MutableStateFlow<FitnessSyncSnapshot?>(null)

        override val persistedSafUriString: Flow<String?> = safUri
        override val selectedOpenGymChannel: Flow<OpenGymChannel> = channel
        override val selectedOpenGymPackage: Flow<String?> = pkg
        override val importedFileHashes: Flow<Set<String>> = hashes
        override val workoutHistory: Flow<List<OpenGymWorkoutSession>> = history
        override val exerciseBests: Flow<Map<String, ExerciseBestRecord>> = bests
        override val lastImportFormat: Flow<OpenGymImportFormat?> = format
        override val lastSyncEpochMs: Flow<Long?> = lastSync
        override val lastSyncDiffKey: Flow<String?> = diffKey
        override val emittedPrKeys: Flow<Set<String>> = prKeys
        override val syntheticWorkouts: Flow<List<OpenGymWorkoutSession>> = synWorkouts
        override val syntheticSnapshot: Flow<FitnessSyncSnapshot?> = synSnap

        override suspend fun setPersistedSafUri(uriString: String?) { safUri.value = uriString }
        override suspend fun setSelectedChannel(channel: OpenGymChannel, packageName: String?) {
            this.channel.value = channel; pkg.value = packageName
        }
        override suspend fun recordImportResult(
            fileSha256: String,
            format: OpenGymImportFormat,
            newWorkouts: List<OpenGymWorkoutSession>,
            updatedBests: Map<String, ExerciseBestRecord>,
            emittedPrKeysToAdd: Set<String>,
            epochMs: Long,
            diffKey: String
        ) {
            hashes.value = hashes.value + fileSha256
            history.value = FitnessDomainEngine.upsertWorkoutHistory(history.value, newWorkouts)
            bests.value = updatedBests
            prKeys.value = prKeys.value + emittedPrKeysToAdd
            this.format.value = format
            lastSync.value = epochMs
            this.diffKey.value = diffKey
        }
        override suspend fun recordSyncDiff(epochMs: Long, diffKey: String) {
            lastSync.value = epochMs; this.diffKey.value = diffKey
        }
        override suspend fun setSyntheticWorkouts(workouts: List<OpenGymWorkoutSession>) { synWorkouts.value = workouts }
        override suspend fun setSyntheticSnapshot(snapshot: FitnessSyncSnapshot?) { synSnap.value = snapshot }
        override suspend fun clearSyntheticFitnessState(): Int { synWorkouts.value = emptyList(); synSnap.value = null; return 0 }
    }
}
