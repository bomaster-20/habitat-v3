package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatRpgWrappedDataStore by preferencesDataStore(name = "habitat_rpg_wrapped")

/**
 * Isolated `habitat_rpg_wrapped` DataStore backed by `kotlinx.serialization.json`.
 * Caps archived weekly reports at [WrappedPreferencesStore.MAX_ARCHIVED_WEEKS] (FIFO).
 * Synthetic Dev Lab reports remain strictly in memory.
 */
class DataStoreWrappedPreferencesStore(
    private val context: Context
) : WrappedPreferencesStore {

    private object Keys {
        val LATEST_WEEKLY_JSON = stringPreferencesKey("wrapped_latest_weekly_json")
        val LATEST_YEARLY_JSON = stringPreferencesKey("wrapped_latest_yearly_json")
        val ARCHIVED_WEEKS_JSON = stringPreferencesKey("wrapped_archived_weeks_json")
        val LAST_DIFF_KEY = stringPreferencesKey("wrapped_last_diff_key")
        val LAST_GENERATED_EPOCH_MS = longPreferencesKey("wrapped_last_generated_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val archivedWeeksSerializer =
        MapSerializer(String.serializer(), WeeklyWrappedReport.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(WrappedPersistedState())
    override val syntheticState: StateFlow<WrappedPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<WrappedPersistedState> =
        context.habitatRpgWrappedDataStore.data.map { prefs ->
            WrappedPersistedState(
                latestWeekly = prefs[Keys.LATEST_WEEKLY_JSON]?.let {
                    runCatching { json.decodeFromString(WeeklyWrappedReport.serializer(), it) }.getOrNull()
                },
                latestYearly = prefs[Keys.LATEST_YEARLY_JSON]?.let {
                    runCatching { json.decodeFromString(YearlyWrappedReport.serializer(), it) }.getOrNull()
                },
                archivedWeekReports = prefs[Keys.ARCHIVED_WEEKS_JSON]?.let {
                    runCatching { json.decodeFromString(archivedWeeksSerializer, it) }.getOrNull()
                } ?: emptyMap(),
                lastDiffKey = prefs[Keys.LAST_DIFF_KEY],
                lastGeneratedEpochMs = prefs[Keys.LAST_GENERATED_EPOCH_MS]
            )
        }

    override suspend fun currentState(): WrappedPersistedState = state.first()

    override suspend fun <T> mutateAtomically(
        transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetWrappedArchive() {
        writeMutex.withLock {
            writeStateLocked(WrappedPersistedState())
        }
    }

    override suspend fun replaceFromBackup(restored: WrappedPersistedState) {
        writeMutex.withLock {
            writeStateLocked(boundState(restored))
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
    ): T = syntheticMutex.withLock {
        val (nextRaw, output) = transform(_syntheticState.value)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticWrappedState(): Int = syntheticMutex.withLock {
        val s = _syntheticState.value
        val hadData = s.latestWeekly != null || s.latestYearly != null || s.archivedWeekReports.isNotEmpty()
        _syntheticState.value = WrappedPersistedState()
        if (hadData) 1 else 0
    }

    private fun boundState(raw: WrappedPersistedState): WrappedPersistedState {
        val sortedEntries = raw.archivedWeekReports.entries
            .sortedBy { it.key }
        val trimmed = if (sortedEntries.size > WrappedPreferencesStore.MAX_ARCHIVED_WEEKS) {
            sortedEntries.takeLast(WrappedPreferencesStore.MAX_ARCHIVED_WEEKS)
        } else {
            sortedEntries
        }
        val cappedArchive = LinkedHashMap<String, WeeklyWrappedReport>(trimmed.size).apply {
            trimmed.forEach { (k, v) -> put(k, v) }
        }
        return raw.copy(archivedWeekReports = cappedArchive)
    }

    private suspend fun writeStateLocked(clean: WrappedPersistedState) {
        context.habitatRpgWrappedDataStore.edit { prefs ->
            if (clean.latestWeekly != null) {
                prefs[Keys.LATEST_WEEKLY_JSON] = json.encodeToString(
                    WeeklyWrappedReport.serializer(),
                    clean.latestWeekly
                )
            } else {
                prefs.remove(Keys.LATEST_WEEKLY_JSON)
            }
            if (clean.latestYearly != null) {
                prefs[Keys.LATEST_YEARLY_JSON] = json.encodeToString(
                    YearlyWrappedReport.serializer(),
                    clean.latestYearly
                )
            } else {
                prefs.remove(Keys.LATEST_YEARLY_JSON)
            }
            prefs[Keys.ARCHIVED_WEEKS_JSON] = json.encodeToString(
                archivedWeeksSerializer,
                clean.archivedWeekReports
            )
            if (clean.lastDiffKey != null) {
                prefs[Keys.LAST_DIFF_KEY] = clean.lastDiffKey
            } else {
                prefs.remove(Keys.LAST_DIFF_KEY)
            }
            if (clean.lastGeneratedEpochMs != null) {
                prefs[Keys.LAST_GENERATED_EPOCH_MS] = clean.lastGeneratedEpochMs
            } else {
                prefs.remove(Keys.LAST_GENERATED_EPOCH_MS)
            }
        }
    }
}
