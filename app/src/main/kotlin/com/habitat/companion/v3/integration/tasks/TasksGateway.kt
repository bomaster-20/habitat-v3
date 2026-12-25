package com.habitat.companion.v3.integration.tasks

import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.integration.ExternalTaskItem
import com.habitat.companion.v3.core.domain.tasks.GroupedTasksSnapshot
import com.habitat.companion.v3.core.domain.tasks.HabitatTaskMetadata
import com.habitat.companion.v3.core.domain.tasks.TaskSyncPermissionState
import com.habitat.companion.v3.core.domain.tasks.TaskWriteRequest
import com.habitat.companion.v3.core.domain.tasks.TaskWriteResult
import java.time.LocalDate
import java.time.ZoneId

sealed interface TasksSyncResult {
    data class Success(val items: List<ExternalTaskItem>) : TasksSyncResult {
        val openCount: Int get() = items.count { !it.completed }
        val completedCount: Long get() = items.count { it.completed }.toLong()
    }

    data object NotInstalled : TasksSyncResult
    data object PermissionDenied : TasksSyncResult
    data object ProviderUnavailable : TasksSyncResult
    data class Error(val message: String) : TasksSyncResult
}

/**
 * Foreground-only Tasks.org / OpenTasks gateway with strictly opt-in writes (ADR-0002, ADR-0003).
 * Replaces dormant `TasksPort.kt`.
 */
interface TasksGateway {
    suspend fun pullReadOnlyTasks(): TasksSyncResult

    suspend fun resolvePermissionState(): TaskSyncPermissionState =
        TaskSyncPermissionState.NOT_INSTALLED

    suspend fun syncGroupedTasks(
        currentLocalDate: LocalDate,
        zoneId: ZoneId,
        nowEpochMs: Long
    ): GroupedTasksSnapshot = GroupedTasksSnapshot(
        syncedAtEpochMs = nowEpochMs,
        permissionState = resolvePermissionState()
    )

    suspend fun createTask(
        request: TaskWriteRequest,
        nowEpochMs: Long
    ): TaskWriteResult = TaskWriteResult.SkippedWriteDisabled

    suspend fun createTasksFromVoiceBatch(
        batch: ParsedVoiceTaskBatch,
        currentLocalDate: LocalDate,
        nowEpochMs: Long
    ): List<TaskWriteResult> = emptyList()

    suspend fun markTaskCompleted(
        remoteId: String,
        completedEpochMs: Long
    ): TaskWriteResult = TaskWriteResult.SkippedWriteDisabled

    suspend fun updateTaskMetadata(
        taskKey: String,
        metadata: HabitatTaskMetadata
    ) = Unit
}
