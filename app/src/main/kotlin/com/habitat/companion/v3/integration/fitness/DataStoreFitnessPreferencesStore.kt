package com.habitat.companion.v3.integration.fitness

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.fitness.ExerciseBestRecord
import com.habitat.companion.v3.core.domain.fitness.FitnessDomainEngine
import com.habitat.companion.v3.core.domain.fitness.FitnessSyncSnapshot
import com.habitat.companion.v3.core.domain.fitness.OpenGymChannel
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatFitnessDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_fitness"
)

/**
 * Isolated `habitat_fitness` DataStore persisting SAF URI metadata, bounded SHA-256 import hashes,
 * rolling workout history (max 365), exercise PR bests, selected channel/package, and dedup keys.
 * Keeps `HabitatDatabase` frozen at `version = 6`.
 *
 * Synthetic Dev Lab state stays strictly in memory and never touches real user DataStore keys.
 */
class DataStoreFitnessPreferencesStore(
    private val context: Context
) : FitnessPreferencesStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syntheticWorkoutsState = MutableStateFlow<List<OpenGymWorkoutSession>>(emptyList())
    private val syntheticSnapshotState = MutableStateFlow<FitnessSyncSnapshot?>(null)

    private object Keys {
        val SAF_URI = stringPreferencesKey("persisted_saf_uri")
        val CHANNEL = stringPreferencesKey("selected_opengym_channel")
        val PACKAGE = stringPreferencesKey("selected_opengym_package")
        val FILE_HASHES_JSON = stringPreferencesKey("imported_file_hashes_json")
        val WORKOUT_HISTORY_JSON = stringPreferencesKey("workout_history_json")
        val EXERCISE_BESTS_JSON = stringPreferencesKey("exercise_bests_json")
        val LAST_FORMAT = stringPreferencesKey("last_import_format")
        val LAST_SYNC_MS = longPreferencesKey("last_sync_epoch_ms")
        val LAST_DIFF_KEY = stringPreferencesKey("last_sync_diff_key")
        val EMITTED_PR_KEYS_JSON = stringPreferencesKey("emitted_pr_keys_json")
    }

    override val persistedSafUriString: Flow<String?> =
        context.habitatFitnessDataStore.data.map { it[Keys.SAF_URI] }

    override val selectedOpenGymChannel: Flow<OpenGymChannel> =
        context.habitatFitnessDataStore.data.map { prefs ->
            prefs[Keys.CHANNEL]?.let { raw -> runCatching { OpenGymChannel.valueOf(raw) }.getOrNull() }
                ?: OpenGymChannel.GITHUB_FOSS
        }

    override val selectedOpenGymPackage: Flow<String?> =
        context.habitatFitnessDataStore.data.map { it[Keys.PACKAGE] }

    override val importedFileHashes: Flow<Set<String>> =
        context.habitatFitnessDataStore.data.map { decodeStringList(it[Keys.FILE_HASHES_JSON]).toSet() }

    override val workoutHistory: Flow<List<OpenGymWorkoutSession>> =
        context.habitatFitnessDataStore.data.map { decodeWorkouts(it[Keys.WORKOUT_HISTORY_JSON]) }

    override val exerciseBests: Flow<Map<String, ExerciseBestRecord>> =
        context.habitatFitnessDataStore.data.map { decodeBests(it[Keys.EXERCISE_BESTS_JSON]) }

    override val lastImportFormat: Flow<OpenGymImportFormat?> =
        context.habitatFitnessDataStore.data.map { prefs ->
            prefs[Keys.LAST_FORMAT]?.let { raw -> runCatching { OpenGymImportFormat.valueOf(raw) }.getOrNull() }
        }

    override val lastSyncEpochMs: Flow<Long?> =
        context.habitatFitnessDataStore.data.map { it[Keys.LAST_SYNC_MS] }

    override val lastSyncDiffKey: Flow<String?> =
        context.habitatFitnessDataStore.data.map { it[Keys.LAST_DIFF_KEY] }

    override val emittedPrKeys: Flow<Set<String>> =
        context.habitatFitnessDataStore.data.map { decodeStringList(it[Keys.EMITTED_PR_KEYS_JSON]).toSet() }

    override val syntheticWorkouts: Flow<List<OpenGymWorkoutSession>> = syntheticWorkoutsState
    override val syntheticSnapshot: Flow<FitnessSyncSnapshot?> = syntheticSnapshotState

    override suspend fun setPersistedSafUri(uriString: String?) {
        context.habitatFitnessDataStore.edit { prefs ->
            if (uriString.isNullOrBlank()) prefs.remove(Keys.SAF_URI)
            else prefs[Keys.SAF_URI] = uriString
        }
    }

    override suspend fun setSelectedChannel(channel: OpenGymChannel, packageName: String?) {
        context.habitatFitnessDataStore.edit { prefs ->
            prefs[Keys.CHANNEL] = channel.name
            if (packageName.isNullOrBlank()) prefs.remove(Keys.PACKAGE)
            else prefs[Keys.PACKAGE] = packageName
        }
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
        context.habitatFitnessDataStore.edit { prefs ->
            val hashes = (decodeStringList(prefs[Keys.FILE_HASHES_JSON]) + fileSha256)
                .distinct()
                .takeLast(FitnessContractConstants.MAX_IMPORTED_FILE_HASHES)
            prefs[Keys.FILE_HASHES_JSON] = json.encodeToString(hashes)

            val history = FitnessDomainEngine.upsertWorkoutHistory(
                existing = decodeWorkouts(prefs[Keys.WORKOUT_HISTORY_JSON]),
                incoming = newWorkouts,
                maxSessions = FitnessDomainEngine.DEFAULT_MAX_STORED_WORKOUTS
            )
            prefs[Keys.WORKOUT_HISTORY_JSON] = json.encodeToString(history)
            prefs[Keys.EXERCISE_BESTS_JSON] = json.encodeToString(updatedBests)

            val prKeys = (decodeStringList(prefs[Keys.EMITTED_PR_KEYS_JSON]) + emittedPrKeysToAdd)
                .distinct()
                .takeLast(FitnessContractConstants.MAX_EMITTED_PR_KEYS)
            prefs[Keys.EMITTED_PR_KEYS_JSON] = json.encodeToString(prKeys)

            prefs[Keys.LAST_FORMAT] = format.name
            prefs[Keys.LAST_SYNC_MS] = epochMs
            prefs[Keys.LAST_DIFF_KEY] = diffKey
        }
    }

    override suspend fun recordSyncDiff(epochMs: Long, diffKey: String) {
        context.habitatFitnessDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_MS] = epochMs
            prefs[Keys.LAST_DIFF_KEY] = diffKey
        }
    }

    override suspend fun setSyntheticWorkouts(workouts: List<OpenGymWorkoutSession>) {
        syntheticWorkoutsState.value = workouts
    }

    override suspend fun setSyntheticSnapshot(snapshot: FitnessSyncSnapshot?) {
        syntheticSnapshotState.value = snapshot
    }

    override suspend fun clearSyntheticFitnessState(): Int {
        var cleared = 0
        if (syntheticWorkoutsState.value.isNotEmpty()) {
            syntheticWorkoutsState.value = emptyList()
            cleared++
        }
        if (syntheticSnapshotState.value != null) {
            syntheticSnapshotState.value = null
            cleared++
        }
        return cleared
    }

    private fun decodeStringList(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    private fun decodeWorkouts(raw: String?): List<OpenGymWorkoutSession> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<OpenGymWorkoutSession>>(raw) }.getOrDefault(emptyList())

    private fun decodeBests(raw: String?): Map<String, ExerciseBestRecord> =
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, ExerciseBestRecord>>(raw) }.getOrDefault(emptyMap())
}
