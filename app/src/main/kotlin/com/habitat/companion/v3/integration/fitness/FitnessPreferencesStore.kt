package com.habitat.companion.v3.integration.fitness

import com.habitat.companion.v3.core.domain.fitness.ExerciseBestRecord
import com.habitat.companion.v3.core.domain.fitness.FitnessSyncSnapshot
import com.habitat.companion.v3.core.domain.fitness.OpenGymChannel
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import kotlinx.coroutines.flow.Flow

/**
 * Isolated `habitat_fitness` preference store contract (keeps Room frozen at v6).
 */
interface FitnessPreferencesStore {
    val persistedSafUriString: Flow<String?>
    val selectedOpenGymChannel: Flow<OpenGymChannel>
    val selectedOpenGymPackage: Flow<String?>
    val importedFileHashes: Flow<Set<String>>
    val workoutHistory: Flow<List<OpenGymWorkoutSession>>
    val exerciseBests: Flow<Map<String, ExerciseBestRecord>>
    val lastImportFormat: Flow<OpenGymImportFormat?>
    val lastSyncEpochMs: Flow<Long?>
    val lastSyncDiffKey: Flow<String?>
    val emittedPrKeys: Flow<Set<String>>

    val syntheticWorkouts: Flow<List<OpenGymWorkoutSession>>
    val syntheticSnapshot: Flow<FitnessSyncSnapshot?>

    suspend fun setPersistedSafUri(uriString: String?)
    suspend fun setSelectedChannel(channel: OpenGymChannel, packageName: String?)
    suspend fun recordImportResult(
        fileSha256: String,
        format: OpenGymImportFormat,
        newWorkouts: List<OpenGymWorkoutSession>,
        updatedBests: Map<String, ExerciseBestRecord>,
        emittedPrKeysToAdd: Set<String>,
        epochMs: Long,
        diffKey: String
    )
    suspend fun recordSyncDiff(epochMs: Long, diffKey: String)

    suspend fun setSyntheticWorkouts(workouts: List<OpenGymWorkoutSession>)
    suspend fun setSyntheticSnapshot(snapshot: FitnessSyncSnapshot?)
    suspend fun clearSyntheticFitnessState(): Int
}
