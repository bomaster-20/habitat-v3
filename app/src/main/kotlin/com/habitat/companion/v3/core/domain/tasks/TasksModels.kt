package com.habitat.companion.v3.core.domain.tasks

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin domain models for Wave 4 Tasks.org integration.
 * Separates daily-reset habits and recurring tasks cleanly from goals and one-offs.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`. ZERO `ZoneId.systemDefault()`.
 */
@Serializable
enum class TaskBucketKind {
    DAILY_HABIT,
    RECURRING_TASK,
    GOAL_HIGH_LEVERAGE,
    ONE_OFF_TASK
}

@Serializable
enum class TaskRecurrenceKind {
    NONE,
    DAILY,
    WEEKDAYS,
    WEEKENDS,
    WEEKLY,
    CUSTOM
}

@Serializable
enum class TaskSyncPermissionState {
    NOT_INSTALLED,
    READ_MISSING,
    READ_ONLY,
    READ_WRITE_DISABLED_BY_USER,
    READ_WRITE_READY
}

@Serializable
enum class TaskSourceOrigin {
    TASKS_ORG,
    VOICE_STT,
    HABITAT_LOCAL
}

@Serializable
data class ExternalTaskRecord(
    val remoteId: String,
    val remoteUid: String? = null,
    val listId: String? = null,
    val listName: String? = null,
    val title: String,
    val notes: String? = null,
    val priority: Int = 0,
    val dueEpochMs: Long? = null,
    val dueDateIso: String? = null,
    val completedEpochMs: Long? = null,
    val isCompleted: Boolean = false,
    val isDeleted: Boolean = false,
    val rrule: String? = null,
    val modifiedEpochMs: Long? = null,
    val isStarredOrHighPriority: Boolean = false
) {
    val stableKey: String
        get() = remoteUid?.trim()?.takeIf { it.isNotEmpty() } ?: "remote:$remoteId"
}

@Serializable
data class HabitatTaskMetadata(
    val taskKey: String,
    val taskKindOverride: TaskBucketKind? = null,
    val timeBankCategory: TimeBankCategory = TimeBankCategory.TASKS_MISC,
    val estimatedMinutes: Int? = null,
    val studyProofRequired: Boolean = false,
    val proofContextTag: String? = null,
    val dailyResetEnabled: Boolean = false,
    val lastDailyResetDateIso: String? = null,
    val sourceOrigin: TaskSourceOrigin = TaskSourceOrigin.TASKS_ORG,
    val idempotencyKey: String? = null,
    val calendarStartIsoHint: String? = null,
    val calendarDurationMinutes: Int? = null
)

@Serializable
data class NormalizedHabitatTask(
    val taskKey: String,
    val remoteId: String? = null,
    val title: String,
    val notes: String? = null,
    val listName: String? = null,
    val priority: Int = 0,
    val dueEpochMs: Long? = null,
    val dueDateIso: String? = null,
    val completedEpochMs: Long? = null,
    val rrule: String? = null,
    val effectiveBucket: TaskBucketKind,
    val effectiveRecurrence: TaskRecurrenceKind,
    val timeBankCategory: TimeBankCategory = TimeBankCategory.TASKS_MISC,
    val estimatedMinutes: Int? = null,
    val studyProofRequired: Boolean = false,
    val proofContextTag: String? = null,
    val dailyResetEnabled: Boolean = false,
    val lastDailyResetDateIso: String? = null,
    val isDueToday: Boolean = false,
    val isCompletedToday: Boolean = false,
    val sourceOrigin: TaskSourceOrigin = TaskSourceOrigin.TASKS_ORG,
    val idempotencyKey: String? = null,
    val calendarStartIsoHint: String? = null,
    val calendarDurationMinutes: Int? = null
) {
    val canBuildStudyProofRequest: Boolean
        get() = studyProofRequired && title.isNotBlank()
}

@Serializable
data class GroupedTasksSnapshot(
    val habits: List<NormalizedHabitatTask> = emptyList(),
    val goals: List<NormalizedHabitatTask> = emptyList(),
    val oneOffTasks: List<NormalizedHabitatTask> = emptyList(),
    val completedTodayCount: Int = 0,
    val totalActiveCount: Int = 0,
    val requiredWeeklyTasksRemaining: Int = 0,
    val syncedAtEpochMs: Long = 0L,
    val permissionState: TaskSyncPermissionState = TaskSyncPermissionState.NOT_INSTALLED
) {
    val allTasks: List<NormalizedHabitatTask>
        get() = habits + goals + oneOffTasks
}

data class TaskWriteRequest(
    val title: String,
    val notes: String? = null,
    val listId: String? = null,
    val dueEpochMs: Long? = null,
    val dueDateIso: String? = null,
    val priority: Int = 0,
    val rrule: String? = null,
    val metadata: HabitatTaskMetadata
)

sealed interface TaskWriteResult {
    data class Created(val remoteId: String, val localTaskKey: String) : TaskWriteResult
    data class Updated(val remoteId: String) : TaskWriteResult
    data class Completed(val remoteId: String) : TaskWriteResult
    data object SkippedWriteDisabled : TaskWriteResult
    data object DeniedPermission : TaskWriteResult
    data object NotInstalled : TaskWriteResult
    data class DuplicateSkipped(val existingRemoteId: String) : TaskWriteResult
    data class Failed(val reason: String) : TaskWriteResult
}

data class DailyResetEvaluation(
    val resetNeededTasks: List<NormalizedHabitatTask>,
    val updatedMetadataByKey: Map<String, HabitatTaskMetadata>
)

data class VoiceBatchMappingResult(
    val requests: List<TaskWriteRequest>,
    val metadataByKey: Map<String, HabitatTaskMetadata>
)
