package com.habitat.companion.v3.integration.calendar

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.calendar.CalendarKeywordConfig
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteRequest
import com.habitat.companion.v3.core.domain.calendar.ExamModuleDetection
import com.habitat.companion.v3.core.domain.calendar.ExternalCalendarEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatCalendarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_calendar"
)

/**
 * Isolated `habitat_calendar` DataStore implementation.
 * Keeps `HabitatDatabase` frozen at v6 and defaults `writeEnabled = false` strictly.
 */
class DataStoreCalendarPreferencesStore(
    private val context: Context
) : CalendarPreferencesStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val syntheticEventsFlow = MutableStateFlow<List<ExternalCalendarEvent>>(emptyList())
    private val syntheticExamsFlow = MutableStateFlow<List<ExamModuleDetection>>(emptyList())

    override val writeEnabled: Flow<Boolean> =
        context.habitatCalendarDataStore.data.map { prefs -> prefs[KEY_WRITE_ENABLED] ?: false }

    override val selectedCalendarIds: Flow<Set<Long>> =
        context.habitatCalendarDataStore.data.map { prefs ->
            prefs[KEY_SELECTED_CALENDAR_IDS]
                .orEmpty()
                .mapNotNull { it.toLongOrNull() }
                .toSet()
        }

    override val targetCalendarId: Flow<Long?> =
        context.habitatCalendarDataStore.data.map { prefs -> prefs[KEY_TARGET_CALENDAR_ID] }

    override val keywordConfig: Flow<CalendarKeywordConfig> =
        context.habitatCalendarDataStore.data.map { prefs ->
            prefs[KEY_KEYWORD_CONFIG_JSON]?.let { raw ->
                runCatching { json.decodeFromString<CalendarKeywordConfig>(raw) }.getOrNull()
            } ?: CalendarKeywordConfig()
        }

    override val importedExamModules: Flow<List<ExamModuleDetection>> =
        context.habitatCalendarDataStore.data.map { prefs ->
            prefs[KEY_IMPORTED_EXAMS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<ExamModuleDetection>>(raw) }.getOrNull()
            }.orEmpty()
        }

    override val lastSyncEpochMs: Flow<Long?> =
        context.habitatCalendarDataStore.data.map { prefs -> prefs[KEY_LAST_SYNC_MS] }

    override val lastKnownExamWindowKey: Flow<String?> =
        context.habitatCalendarDataStore.data.map { prefs -> prefs[KEY_LAST_EXAM_WINDOW_KEY] }

    override val emittedAutoPassWindowKeys: Flow<Set<String>> =
        context.habitatCalendarDataStore.data.map { prefs ->
            prefs[KEY_EMITTED_AUTO_PASS_KEYS].orEmpty()
        }

    override val localScheduledBlocks: Flow<List<CalendarWriteRequest>> =
        context.habitatCalendarDataStore.data.map { prefs ->
            prefs[KEY_LOCAL_BLOCKS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CalendarWriteRequest>>(raw) }.getOrNull()
            }.orEmpty()
        }

    override val syntheticEvents: Flow<List<ExternalCalendarEvent>> = syntheticEventsFlow
    override val syntheticExams: Flow<List<ExamModuleDetection>> = syntheticExamsFlow

    override suspend fun setWriteEnabled(enabled: Boolean) {
        context.habitatCalendarDataStore.edit { prefs ->
            prefs[KEY_WRITE_ENABLED] = enabled
        }
    }

    override suspend fun setSelectedCalendarIds(ids: Set<Long>) {
        context.habitatCalendarDataStore.edit { prefs ->
            prefs[KEY_SELECTED_CALENDAR_IDS] = ids.map { it.toString() }.toSet()
        }
    }

    override suspend fun setTargetCalendarId(calendarId: Long?) {
        context.habitatCalendarDataStore.edit { prefs ->
            if (calendarId == null) prefs.remove(KEY_TARGET_CALENDAR_ID)
            else prefs[KEY_TARGET_CALENDAR_ID] = calendarId
        }
    }

    override suspend fun setKeywordConfig(config: CalendarKeywordConfig) {
        context.habitatCalendarDataStore.edit { prefs ->
            prefs[KEY_KEYWORD_CONFIG_JSON] = json.encodeToString(config)
        }
    }

    override suspend fun setImportedExamModules(modules: List<ExamModuleDetection>) {
        context.habitatCalendarDataStore.edit { prefs ->
            prefs[KEY_IMPORTED_EXAMS_JSON] = json.encodeToString(modules.take(MAX_IMPORTED_EXAMS))
        }
    }

    override suspend fun recordSyncState(
        epochMs: Long,
        examWindowKey: String?,
        newAutoPassKeys: Set<String>
    ) {
        context.habitatCalendarDataStore.edit { prefs ->
            prefs[KEY_LAST_SYNC_MS] = epochMs
            if (examWindowKey == null) prefs.remove(KEY_LAST_EXAM_WINDOW_KEY)
            else prefs[KEY_LAST_EXAM_WINDOW_KEY] = examWindowKey

            if (newAutoPassKeys.isNotEmpty()) {
                val existing = prefs[KEY_EMITTED_AUTO_PASS_KEYS].orEmpty().toList()
                val merged = (existing + newAutoPassKeys).distinct().takeLast(MAX_EMITTED_AUTO_PASS_KEYS)
                prefs[KEY_EMITTED_AUTO_PASS_KEYS] = merged.toSet()
            }
        }
    }

    override suspend fun saveLocalScheduledBlock(request: CalendarWriteRequest) {
        context.habitatCalendarDataStore.edit { prefs ->
            val current = prefs[KEY_LOCAL_BLOCKS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CalendarWriteRequest>>(raw) }.getOrNull()
            }.orEmpty()
            val taskKey = request.habitatTaskKey
            val updated = if (!taskKey.isNullOrBlank()) {
                current.filterNot { it.habitatTaskKey == taskKey } + request
            } else {
                current + request
            }
            prefs[KEY_LOCAL_BLOCKS_JSON] = json.encodeToString(updated.takeLast(MAX_LOCAL_BLOCKS))
        }
    }

    override suspend fun removeLocalScheduledBlock(habitatTaskKey: String) {
        context.habitatCalendarDataStore.edit { prefs ->
            val current = prefs[KEY_LOCAL_BLOCKS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<CalendarWriteRequest>>(raw) }.getOrNull()
            }.orEmpty()
            prefs[KEY_LOCAL_BLOCKS_JSON] = json.encodeToString(
                current.filterNot { it.habitatTaskKey == habitatTaskKey }
            )
        }
    }

    override suspend fun enqueueSyntheticEvent(event: ExternalCalendarEvent) {
        syntheticEventsFlow.update { current ->
            (current.filterNot { it.instanceKey == event.instanceKey } + event).takeLast(50)
        }
    }

    override suspend fun enqueueSyntheticExams(modules: List<ExamModuleDetection>) {
        syntheticExamsFlow.update { current ->
            val keys = modules.map { it.eventKey }.toSet()
            (current.filterNot { it.eventKey in keys } + modules).takeLast(100)
        }
    }

    override suspend fun clearSyntheticCalendarState(): Int {
        val count = syntheticEventsFlow.value.size + syntheticExamsFlow.value.size
        syntheticEventsFlow.value = emptyList()
        syntheticExamsFlow.value = emptyList()
        return count
    }

    companion object {
        const val MAX_EMITTED_AUTO_PASS_KEYS: Int = 100
        const val MAX_IMPORTED_EXAMS: Int = 100
        const val MAX_LOCAL_BLOCKS: Int = 200

        private val KEY_WRITE_ENABLED = booleanPreferencesKey("write_enabled")
        private val KEY_SELECTED_CALENDAR_IDS = stringSetPreferencesKey("selected_calendar_ids")
        private val KEY_TARGET_CALENDAR_ID = longPreferencesKey("target_calendar_id")
        private val KEY_KEYWORD_CONFIG_JSON = stringPreferencesKey("keyword_config_json")
        private val KEY_IMPORTED_EXAMS_JSON = stringPreferencesKey("imported_exams_json")
        private val KEY_LAST_SYNC_MS = longPreferencesKey("last_sync_epoch_ms")
        private val KEY_LAST_EXAM_WINDOW_KEY = stringPreferencesKey("last_exam_window_key")
        private val KEY_EMITTED_AUTO_PASS_KEYS = stringSetPreferencesKey("emitted_auto_pass_keys")
        private val KEY_LOCAL_BLOCKS_JSON = stringPreferencesKey("local_scheduled_blocks_json")
    }
}
