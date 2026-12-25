package com.habitat.companion.v3.integration.healthconnect

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthRecoveryEngine
import com.habitat.companion.v3.core.domain.health.HealthTargetsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatHealthDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_health"
)

/**
 * Isolated `habitat_health` DataStore backing targets, rolling 90-day history,
 * rolling 14-day `HealthExerciseSession` records (Wave 8 `openGym` bridge),
 * and dedup markers. Keeps `HabitatDatabase` frozen at `version = 6`.
 *
 * Synthetic Dev Lab state stays strictly in memory and never touches real user DataStore keys.
 */
class DataStoreHealthPreferencesStore(
    private val context: Context
) : HealthPreferencesStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syntheticSnapshotState = MutableStateFlow<HealthDailySnapshot?>(null)
    private val syntheticCronometerState = MutableStateFlow<String?>(null)

    private object Keys {
        val TARGETS_JSON = stringPreferencesKey("targets_config_json")
        val LAST_SYNC_EPOCH_MS = longPreferencesKey("last_sync_epoch_ms")
        val LAST_SYNCED_DATE_ISO = stringPreferencesKey("last_synced_date_iso")
        val LAST_SYNC_DIFF_KEY = stringPreferencesKey("last_sync_diff_key")
        val LAST_CRONOMETER_DATE_ISO = stringPreferencesKey("last_cronometer_reached_date_iso")
        val DAILY_HISTORY_JSON = stringPreferencesKey("daily_history_json")
        val RECENT_EXERCISES_JSON = stringPreferencesKey("recent_exercise_sessions_json")
    }

    override val targetsConfig: Flow<HealthTargetsConfig> =
        context.habitatHealthDataStore.data.map { prefs ->
            prefs[Keys.TARGETS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<HealthTargetsConfig>(raw) }.getOrNull()
            } ?: HealthTargetsConfig()
        }

    override val lastSyncEpochMs: Flow<Long?> =
        context.habitatHealthDataStore.data.map { it[Keys.LAST_SYNC_EPOCH_MS] }

    override val lastSyncedDateIso: Flow<String?> =
        context.habitatHealthDataStore.data.map { it[Keys.LAST_SYNCED_DATE_ISO] }

    override val lastSyncDiffKey: Flow<String?> =
        context.habitatHealthDataStore.data.map { it[Keys.LAST_SYNC_DIFF_KEY] }

    override val lastCronometerReachedDateIso: Flow<String?> =
        context.habitatHealthDataStore.data.map { it[Keys.LAST_CRONOMETER_DATE_ISO] }

    override val dailyHistory: Flow<List<HealthDailyHistoryEntry>> =
        context.habitatHealthDataStore.data.map { prefs ->
            decodeHistory(prefs[Keys.DAILY_HISTORY_JSON])
        }

    override val recentExerciseSessions: Flow<List<HealthExerciseSession>> =
        context.habitatHealthDataStore.data.map { prefs ->
            decodeExercises(prefs[Keys.RECENT_EXERCISES_JSON])
        }

    override val syntheticSnapshot: Flow<HealthDailySnapshot?> = syntheticSnapshotState
    override val syntheticCronometerReachedDateIso: Flow<String?> = syntheticCronometerState

    override suspend fun updateTargetsConfig(config: HealthTargetsConfig) {
        context.habitatHealthDataStore.edit { prefs ->
            prefs[Keys.TARGETS_JSON] = json.encodeToString(config)
        }
    }

    override suspend fun recordSyncResult(
        epochMs: Long,
        localDateIso: String,
        diffKey: String,
        historyEntry: HealthDailyHistoryEntry,
        incomingExercises: List<HealthExerciseSession>
    ) {
        context.habitatHealthDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_EPOCH_MS] = epochMs
            prefs[Keys.LAST_SYNCED_DATE_ISO] = localDateIso
            prefs[Keys.LAST_SYNC_DIFF_KEY] = diffKey

            val updatedHistory = HealthRecoveryEngine.upsertDailyHistory(
                existing = decodeHistory(prefs[Keys.DAILY_HISTORY_JSON]),
                entry = historyEntry,
                maxDays = HealthRecoveryEngine.DEFAULT_MAX_HISTORY_DAYS
            )
            prefs[Keys.DAILY_HISTORY_JSON] = json.encodeToString(updatedHistory)

            val prunedExercises = HealthRecoveryEngine.pruneRecentExerciseSessions(
                existing = decodeExercises(prefs[Keys.RECENT_EXERCISES_JSON]),
                incoming = incomingExercises,
                nowEpochMs = epochMs,
                maxAgeDays = HealthRecoveryEngine.DEFAULT_EXERCISE_RETENTION_DAYS
            )
            prefs[Keys.RECENT_EXERCISES_JSON] = json.encodeToString(prunedExercises)
        }
    }

    override suspend fun markCronometerReached(localDateIso: String) {
        context.habitatHealthDataStore.edit { prefs ->
            prefs[Keys.LAST_CRONOMETER_DATE_ISO] = localDateIso
        }
    }

    override suspend fun setSyntheticSnapshot(snapshot: HealthDailySnapshot?) {
        syntheticSnapshotState.value = snapshot
    }

    override suspend fun markSyntheticCronometerReached(localDateIso: String) {
        syntheticCronometerState.value = localDateIso
    }

    override suspend fun clearSyntheticHealthState(): Int {
        var cleared = 0
        if (syntheticSnapshotState.value != null) {
            syntheticSnapshotState.value = null
            cleared++
        }
        if (syntheticCronometerState.value != null) {
            syntheticCronometerState.value = null
            cleared++
        }
        return cleared
    }

    private fun decodeHistory(raw: String?): List<HealthDailyHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<HealthDailyHistoryEntry>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodeExercises(raw: String?): List<HealthExerciseSession> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<HealthExerciseSession>>(raw) }
            .getOrDefault(emptyList())
    }
}
