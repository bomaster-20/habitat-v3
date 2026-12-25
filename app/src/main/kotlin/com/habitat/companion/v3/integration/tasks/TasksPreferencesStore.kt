package com.habitat.companion.v3.integration.tasks

import com.habitat.companion.v3.core.domain.tasks.HabitatTaskMetadata
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Wave 4 Tasks.org metadata (`habitat_tasks` DataStore).
 * Keeps `HabitatDatabase` frozen at v6.
 */
interface TasksPreferencesStore {
    /** Strictly OFF (`false`) by default — even when `WRITE_TASKS` is granted by Android. */
    val writeEnabled: Flow<Boolean>
    val defaultListId: Flow<String?>
    val lastSyncEpochMs: Flow<Long?>
    val lastKnownCompletedIds: Flow<Set<String>>
    val taskMetadataByKey: Flow<Map<String, HabitatTaskMetadata>>
    val pendingLocalSttTasks: Flow<List<NormalizedHabitatTask>>

    suspend fun setWriteEnabled(enabled: Boolean)
    suspend fun setDefaultListId(listId: String?)
    suspend fun recordSync(epochMs: Long, completedIds: Set<String>)
    suspend fun upsertTaskMetadata(metadata: HabitatTaskMetadata)
    suspend fun upsertTaskMetadataBatch(metadataByKey: Map<String, HabitatTaskMetadata>)
    suspend fun saveLocalSttTask(task: NormalizedHabitatTask)
    suspend fun enqueueSyntheticTask(task: NormalizedHabitatTask)
    suspend fun removeLocalSttTask(taskKey: String)
    suspend fun clearSyntheticTasks(): Int
}
