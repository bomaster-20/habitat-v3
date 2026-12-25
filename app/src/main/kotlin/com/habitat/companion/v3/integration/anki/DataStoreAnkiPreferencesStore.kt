package com.habitat.companion.v3.integration.anki

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.anki.AnkiStagePayoutEngine
import com.habitat.companion.v3.core.domain.anki.AnkiTrackingConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatAnkiDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_anki"
)

/**
 * Isolated `habitat_anki` DataStore implementation.
 * Keeps `HabitatDatabase` frozen at v6 and defaults ALL decks unchecked.
 */
class DataStoreAnkiPreferencesStore(
    private val context: Context
) : AnkiPreferencesStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val syntheticDecksFlow = MutableStateFlow<List<AnkiRawDeckRow>>(emptyList())
    private val syntheticStage1Flow = MutableStateFlow<String?>(null)
    private val syntheticStage2Flow = MutableStateFlow<String?>(null)

    override val trackingConfig: Flow<AnkiTrackingConfig> =
        context.habitatAnkiDataStore.data.map { prefs ->
            prefs[KEY_TRACKING_CONFIG_JSON]?.let { raw ->
                runCatching { json.decodeFromString<AnkiTrackingConfig>(raw) }.getOrNull()
            } ?: AnkiTrackingConfig()
        }

    override val lastSyncEpochMs: Flow<Long?> =
        context.habitatAnkiDataStore.data.map { prefs -> prefs[KEY_LAST_SYNC_MS] }

    override val lastAwardedStage1DateIso: Flow<String?> =
        context.habitatAnkiDataStore.data.map { prefs -> prefs[KEY_STAGE1_AWARDED_DATE] }

    override val lastAwardedStage2DateIso: Flow<String?> =
        context.habitatAnkiDataStore.data.map { prefs -> prefs[KEY_STAGE2_AWARDED_DATE] }

    override val dailyHistory: Flow<List<AnkiDailyHistoryEntry>> =
        context.habitatAnkiDataStore.data.map { prefs ->
            prefs[KEY_DAILY_HISTORY_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<AnkiDailyHistoryEntry>>(raw) }.getOrNull()
            }.orEmpty()
        }

    override val lastSyncCompletedKey: Flow<String?> =
        context.habitatAnkiDataStore.data.map { prefs -> prefs[KEY_LAST_SYNC_COMPLETED_KEY] }

    override val dailyBaselineDateIso: Flow<String?> =
        context.habitatAnkiDataStore.data.map { prefs -> prefs[KEY_BASELINE_DATE_ISO] }

    override val dailyBaselineRepsByDeckId: Flow<Map<Long, Long>> =
        context.habitatAnkiDataStore.data.map { prefs ->
            prefs[KEY_BASELINE_REPS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<Map<Long, Long>>(raw) }.getOrNull()
            }.orEmpty()
        }

    override val syntheticRawDecks: Flow<List<AnkiRawDeckRow>> = syntheticDecksFlow
    override val syntheticAwardedStage1DateIso: Flow<String?> = syntheticStage1Flow
    override val syntheticAwardedStage2DateIso: Flow<String?> = syntheticStage2Flow

    override suspend fun updateTrackingConfig(config: AnkiTrackingConfig) {
        context.habitatAnkiDataStore.edit { prefs ->
            prefs[KEY_TRACKING_CONFIG_JSON] = json.encodeToString(config)
        }
    }

    override suspend fun recordDailyBaseline(dateIso: String, repsByDeckId: Map<Long, Long>) {
        context.habitatAnkiDataStore.edit { prefs ->
            prefs[KEY_BASELINE_DATE_ISO] = dateIso
            prefs[KEY_BASELINE_REPS_JSON] = json.encodeToString(repsByDeckId)
        }
    }

    override suspend fun recordSyncResult(
        epochMs: Long,
        syncCompletedKey: String,
        historyEntry: AnkiDailyHistoryEntry
    ) {
        context.habitatAnkiDataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC_MS] = epochMs
            prefs[KEY_LAST_SYNC_COMPLETED_KEY] = syncCompletedKey
            val current = prefs[KEY_DAILY_HISTORY_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<AnkiDailyHistoryEntry>>(raw) }.getOrNull()
            }.orEmpty()
            val updated = AnkiStagePayoutEngine.upsertDailyHistory(current, historyEntry)
            prefs[KEY_DAILY_HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    override suspend fun markStage1Awarded(dateIso: String) {
        context.habitatAnkiDataStore.edit { prefs ->
            prefs[KEY_STAGE1_AWARDED_DATE] = dateIso
        }
    }

    override suspend fun markStage2Awarded(dateIso: String) {
        context.habitatAnkiDataStore.edit { prefs ->
            prefs[KEY_STAGE2_AWARDED_DATE] = dateIso
        }
    }

    override suspend fun setSyntheticRawDecks(rows: List<AnkiRawDeckRow>) {
        syntheticDecksFlow.value = rows
    }

    override suspend fun markSyntheticStageAwarded(stage: Int, dateIso: String) {
        when (stage) {
            1 -> syntheticStage1Flow.value = dateIso
            2 -> syntheticStage2Flow.value = dateIso
        }
    }

    override suspend fun clearSyntheticAnkiState(): Int {
        val count = syntheticDecksFlow.value.size +
            (if (syntheticStage1Flow.value != null) 1 else 0) +
            (if (syntheticStage2Flow.value != null) 1 else 0)
        syntheticDecksFlow.value = emptyList()
        syntheticStage1Flow.value = null
        syntheticStage2Flow.value = null
        return count
    }

    companion object {
        private val KEY_TRACKING_CONFIG_JSON = stringPreferencesKey("tracking_config_json")
        private val KEY_LAST_SYNC_MS = longPreferencesKey("last_sync_epoch_ms")
        private val KEY_STAGE1_AWARDED_DATE = stringPreferencesKey("stage1_awarded_date_iso")
        private val KEY_STAGE2_AWARDED_DATE = stringPreferencesKey("stage2_awarded_date_iso")
        private val KEY_DAILY_HISTORY_JSON = stringPreferencesKey("daily_history_json")
        private val KEY_LAST_SYNC_COMPLETED_KEY = stringPreferencesKey("last_sync_completed_key")
        private val KEY_BASELINE_DATE_ISO = stringPreferencesKey("daily_baseline_date_iso")
        private val KEY_BASELINE_REPS_JSON = stringPreferencesKey("daily_baseline_reps_json")
    }
}
