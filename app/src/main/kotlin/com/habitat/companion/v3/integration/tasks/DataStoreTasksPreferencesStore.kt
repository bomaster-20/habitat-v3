package com.habitat.companion.v3.integration.tasks

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.tasks.HabitatTaskMetadata
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatTasksDataStore by preferencesDataStore(name = "habitat_tasks")

/**
 * Dedicated `habitat_tasks` DataStore keeping HabitatDatabase frozen at v6.
 * Synthetic Dev Lab tasks live strictly in memory so cleanup never touches real data.
 */
class DataStoreTasksPreferencesStore(
    private val context: Context
) : TasksPreferencesStore {

    private object Keys {
        val WRITE_ENABLED = booleanPreferencesKey("tasks_write_enabled")
        val DEFAULT_LIST_ID = stringPreferencesKey("tasks_default_list_id")
        val LAST_SYNC_EPOCH_MS = longPreferencesKey("tasks_last_sync_epoch_ms")
        val LAST_KNOWN_COMPLETED_IDS = stringSetPreferencesKey("tasks_last_known_completed_ids")
        val TASK_METADATA_MAP_JSON = stringPreferencesKey("tasks_metadata_map_json")
        val PENDING_LOCAL_STT_JSON = stringPreferencesKey("tasks_pending_local_stt_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val syntheticTasks = MutableStateFlow<List<NormalizedHabitatTask>>(emptyList())

    override val writeEnabled: Flow<Boolean> =
        context.habitatTasksDataStore.data.map { prefs -> prefs[Keys.WRITE_ENABLED] ?: false }

    override val defaultListId: Flow<String?> =
        context.habitatTasksDataStore.data.map { prefs ->
            prefs[Keys.DEFAULT_LIST_ID]?.takeIf { it.isNotBlank() }
        }

    override val lastSyncEpochMs: Flow<Long?> =
        context.habitatTasksDataStore.data.map { prefs -> prefs[Keys.LAST_SYNC_EPOCH_MS] }

    override val lastKnownCompletedIds: Flow<Set<String>> =
        context.habitatTasksDataStore.data.map { prefs -> prefs[Keys.LAST_KNOWN_COMPLETED_IDS].orEmpty() }

    override val taskMetadataByKey: Flow<Map<String, HabitatTaskMetadata>> =
        context.habitatTasksDataStore.data.map { prefs -> decodeMetadata(prefs[Keys.TASK_METADATA_MAP_JSON]) }

    override val pendingLocalSttTasks: Flow<List<NormalizedHabitatTask>> = combine(
        context.habitatTasksDataStore.data,
        syntheticTasks
    ) { prefs, devTasks ->
        decodeLocalTasks(prefs[Keys.PENDING_LOCAL_STT_JSON]) + devTasks
    }

    override suspend fun setWriteEnabled(enabled: Boolean) {
        context.habitatTasksDataStore.edit { prefs -> prefs[Keys.WRITE_ENABLED] = enabled }
    }

    override suspend fun setDefaultListId(listId: String?) {
        context.habitatTasksDataStore.edit { prefs ->
            val cleaned = listId?.trim().orEmpty()
            if (cleaned.isEmpty()) prefs.remove(Keys.DEFAULT_LIST_ID) else prefs[Keys.DEFAULT_LIST_ID] = cleaned
        }
    }

    override suspend fun recordSync(epochMs: Long, completedIds: Set<String>) {
        context.habitatTasksDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_EPOCH_MS] = epochMs
            prefs[Keys.LAST_KNOWN_COMPLETED_IDS] = completedIds.take(MAX_COMPLETED_IDS).toSet()
        }
    }

    override suspend fun upsertTaskMetadata(metadata: HabitatTaskMetadata) {
        upsertTaskMetadataBatch(mapOf(metadata.taskKey to metadata))
    }

    override suspend fun upsertTaskMetadataBatch(metadataByKey: Map<String, HabitatTaskMetadata>) {
        if (metadataByKey.isEmpty()) return
        mutex.withLock {
            context.habitatTasksDataStore.edit { prefs ->
                val merged = decodeMetadata(prefs[Keys.TASK_METADATA_MAP_JSON]).toMutableMap()
                merged.putAll(metadataByKey)
                val capped = if (merged.size > MAX_METADATA_ENTRIES) {
                    merged.entries.toList().takeLast(MAX_METADATA_ENTRIES).associate { it.key to it.value }
                } else {
                    merged
                }
                prefs[Keys.TASK_METADATA_MAP_JSON] = json.encodeToString(capped)
            }
        }
    }

    override suspend fun saveLocalSttTask(task: NormalizedHabitatTask) {
        mutex.withLock {
            context.habitatTasksDataStore.edit { prefs ->
                val existing = decodeLocalTasks(prefs[Keys.PENDING_LOCAL_STT_JSON])
                val updated = (existing.filterNot {
                    it.taskKey == task.taskKey ||
                        (task.idempotencyKey != null && it.idempotencyKey == task.idempotencyKey)
                } + task).takeLast(MAX_LOCAL_STT_TASKS)
                prefs[Keys.PENDING_LOCAL_STT_JSON] = json.encodeToString(updated)
            }
        }
    }

    override suspend fun enqueueSyntheticTask(task: NormalizedHabitatTask) {
        syntheticTasks.update { current ->
            (current.filterNot { it.taskKey == task.taskKey } + task).takeLast(MAX_LOCAL_STT_TASKS)
        }
    }

    override suspend fun removeLocalSttTask(taskKey: String) {
        var removedSynthetic = false
        syntheticTasks.update { current ->
            val next = current.filterNot { it.taskKey == taskKey }
            removedSynthetic = next.size != current.size
            next
        }
        if (removedSynthetic) return
        mutex.withLock {
            context.habitatTasksDataStore.edit { prefs ->
                val existing = decodeLocalTasks(prefs[Keys.PENDING_LOCAL_STT_JSON])
                val updated = existing.filterNot { it.taskKey == taskKey }
                prefs[Keys.PENDING_LOCAL_STT_JSON] = json.encodeToString(updated)
            }
        }
    }

    override suspend fun clearSyntheticTasks(): Int {
        var count = 0
        syntheticTasks.update { current ->
            count = current.size
            emptyList()
        }
        return count
    }

    private fun decodeMetadata(raw: String?): Map<String, HabitatTaskMetadata> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, HabitatTaskMetadata>>(raw) }
            .getOrDefault(emptyMap())
    }

    private fun decodeLocalTasks(raw: String?): List<NormalizedHabitatTask> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<NormalizedHabitatTask>>(raw) }
            .getOrDefault(emptyList())
    }

    private companion object {
        const val MAX_METADATA_ENTRIES = 500
        const val MAX_LOCAL_STT_TASKS = 100
        const val MAX_COMPLETED_IDS = 500
    }
}
