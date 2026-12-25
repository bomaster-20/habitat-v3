package com.habitat.companion.v3.integration.tasks

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.integration.ExternalTaskItem
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.tasks.ExternalTaskRecord
import com.habitat.companion.v3.core.domain.tasks.GroupedTasksSnapshot
import com.habitat.companion.v3.core.domain.tasks.HabitatTaskMetadata
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskSyncPermissionState
import com.habitat.companion.v3.core.domain.tasks.TaskWriteRequest
import com.habitat.companion.v3.core.domain.tasks.TaskWriteResult
import com.habitat.companion.v3.core.domain.tasks.TasksDomainEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Clean foreground-only OpenTasks (`org.tasks.opentasks`) adapter with strictly opt-in writes.
 *
 * Security & durability invariants:
 * - `writeEnabled` in [TasksPreferencesStore] defaults to `false`: even if Android grants
 *   `WRITE_TASKS`, zero inserts/updates occur unless the user explicitly enables write mode.
 * - Optional OpenTasks columns are read defensively (`getColumnIndex >= 0`) so schema variations
 *   across Tasks.org releases never crash.
 * - When STT tasks arrive while write mode is OFF or Tasks.org is missing, tasks persist safely
 *   in `habitat_tasks` DataStore `pendingLocalSttTasks`.
 */
class AndroidTasksGateway(
    private val context: Context,
    private val preferencesStore: TasksPreferencesStore? = null,
    private val eventBus: HabitatEventBus? = null
) : TasksGateway {

    private val activationEmitted = AtomicBoolean(false)

    override suspend fun resolvePermissionState(): TaskSyncPermissionState {
        if (!isTasksAppInstalled()) return TaskSyncPermissionState.NOT_INSTALLED
        val readGranted = isPermissionGranted(TasksContract.PERMISSION_READ_TASKS)
        if (!readGranted) return TaskSyncPermissionState.READ_MISSING
        val writeGranted = isPermissionGranted(TasksContract.PERMISSION_WRITE_TASKS)
        if (!writeGranted) return TaskSyncPermissionState.READ_ONLY
        val writeOptIn = preferencesStore?.writeEnabled?.first() ?: false
        return if (writeOptIn) {
            TaskSyncPermissionState.READ_WRITE_READY
        } else {
            TaskSyncPermissionState.READ_WRITE_DISABLED_BY_USER
        }
    }

    override suspend fun pullReadOnlyTasks(): TasksSyncResult = withContext(Dispatchers.IO) {
        if (!isTasksAppInstalled()) return@withContext TasksSyncResult.NotInstalled
        try {
            val records = queryExternalRecords() ?: return@withContext TasksSyncResult.ProviderUnavailable
            emitActivatedOnce(System.currentTimeMillis())
            val items = records.filterNot { it.isDeleted }.map { rec ->
                ExternalTaskItem(
                    id = rec.remoteId,
                    title = rec.title,
                    completed = rec.isCompleted,
                    dueEpochMs = rec.dueEpochMs
                )
            }
            TasksSyncResult.Success(items)
        } catch (_: SecurityException) {
            TasksSyncResult.PermissionDenied
        } catch (_: IllegalArgumentException) {
            TasksSyncResult.ProviderUnavailable
        } catch (ex: Exception) {
            TasksSyncResult.Error(ex.message ?: "Unable to read Tasks.org provider")
        }
    }

    override suspend fun syncGroupedTasks(
        currentLocalDate: LocalDate,
        zoneId: ZoneId,
        nowEpochMs: Long
    ): GroupedTasksSnapshot = withContext(Dispatchers.IO) {
        val permissionState = resolvePermissionState()
        val metadataByKey = preferencesStore?.taskMetadataByKey?.first().orEmpty()
        val localStt = preferencesStore?.pendingLocalSttTasks?.first().orEmpty()

        val externalRecords = if (permissionState == TaskSyncPermissionState.NOT_INSTALLED ||
            permissionState == TaskSyncPermissionState.READ_MISSING
        ) {
            emptyList()
        } else {
            runCatching { queryExternalRecords().orEmpty() }.getOrDefault(emptyList())
                .also { if (it.isNotEmpty() || isPermissionGranted(TasksContract.PERMISSION_READ_TASKS)) emitActivatedOnce(nowEpochMs) }
        }

        val initialSnapshot = TasksDomainEngine.reconcileAndGroup(
            records = externalRecords,
            localSttTasks = localStt,
            metadataByKey = metadataByKey,
            currentLocalDate = currentLocalDate,
            zoneId = zoneId,
            permissionState = permissionState,
            syncedAtEpochMs = nowEpochMs
        )

        val resetEval = TasksDomainEngine.evaluateDailyResets(
            tasks = initialSnapshot.allTasks,
            metadataByKey = metadataByKey,
            currentLocalDate = currentLocalDate
        )
        if (resetEval.resetNeededTasks.isNotEmpty()) {
            preferencesStore?.upsertTaskMetadataBatch(resetEval.updatedMetadataByKey)
        }

        if (resetEval.resetNeededTasks.isNotEmpty()) {
            TasksDomainEngine.reconcileAndGroup(
                records = externalRecords,
                localSttTasks = localStt,
                metadataByKey = resetEval.updatedMetadataByKey,
                currentLocalDate = currentLocalDate,
                zoneId = zoneId,
                permissionState = permissionState,
                syncedAtEpochMs = nowEpochMs
            )
        } else {
            initialSnapshot
        }
    }

    override suspend fun createTask(
        request: TaskWriteRequest,
        nowEpochMs: Long
    ): TaskWriteResult = withContext(Dispatchers.IO) {
        if (!isTasksAppInstalled()) return@withContext TaskWriteResult.NotInstalled
        val writeOptIn = preferencesStore?.writeEnabled?.first() ?: false
        if (!writeOptIn) return@withContext TaskWriteResult.SkippedWriteDisabled
        if (!isPermissionGranted(TasksContract.PERMISSION_WRITE_TASKS)) {
            return@withContext TaskWriteResult.DeniedPermission
        }

        val idempotencyKey = request.metadata.idempotencyKey
        if (!idempotencyKey.isNullOrBlank()) {
            val existingMeta = preferencesStore?.taskMetadataByKey?.first().orEmpty()
            val existing = existingMeta.entries.firstOrNull { it.value.idempotencyKey == idempotencyKey }
            if (existing != null) {
                return@withContext TaskWriteResult.DuplicateSkipped(existing.key)
            }
        }

        try {
            val values = ContentValues().apply {
                put(TasksContract.COL_TITLE, request.title.trim())
                put(TasksContract.COL_STATUS, TasksContract.STATUS_NEEDS_ACTION)
                request.dueEpochMs?.let { put(TasksContract.COL_DUE, it) }
                request.notes?.takeIf { it.isNotBlank() }?.let { put(TasksContract.COL_DESCRIPTION, it) }
                if (request.priority > 0) put(TasksContract.COL_PRIORITY, request.priority)
                request.rrule?.takeIf { it.isNotBlank() }?.let { put(TasksContract.COL_RRULE, it) }
                val targetListId = request.listId ?: preferencesStore?.defaultListId?.first()
                targetListId?.toLongOrNull()?.let { put(TasksContract.COL_LIST_ID, it) }
            }
            val insertedUri = context.contentResolver.insert(TasksContract.TASKS_URI, values)
                ?: return@withContext TaskWriteResult.Failed("Tasks.org provider declined insert.")
            val remoteId = insertedUri.lastPathSegment ?: insertedUri.toString()
            val stableKey = "remote:$remoteId"
            preferencesStore?.upsertTaskMetadata(request.metadata.copy(taskKey = stableKey))
            emitActivatedOnce(nowEpochMs)
            TaskWriteResult.Created(remoteId = remoteId, localTaskKey = stableKey)
        } catch (_: SecurityException) {
            TaskWriteResult.DeniedPermission
        } catch (ex: Exception) {
            TaskWriteResult.Failed(ex.message ?: "Failed to create task in Tasks.org.")
        }
    }

    override suspend fun createTasksFromVoiceBatch(
        batch: ParsedVoiceTaskBatch,
        currentLocalDate: LocalDate,
        nowEpochMs: Long
    ): List<TaskWriteResult> = withContext(Dispatchers.IO) {
        val mapped = TasksDomainEngine.fromParsedVoiceBatch(batch, currentLocalDate)
        val results = mutableListOf<TaskWriteResult>()

        for (request in mapped.requests) {
            val result = createTask(request, nowEpochMs)
            if (result is TaskWriteResult.SkippedWriteDisabled ||
                result is TaskWriteResult.DeniedPermission ||
                result is TaskWriteResult.NotInstalled ||
                result is TaskWriteResult.Failed
            ) {
                val localTask = NormalizedHabitatTask(
                    taskKey = request.metadata.taskKey,
                    remoteId = null,
                    title = request.title,
                    notes = request.notes,
                    priority = request.priority,
                    dueDateIso = request.dueDateIso,
                    rrule = request.rrule,
                    effectiveBucket = request.metadata.taskKindOverride ?: TaskBucketKind.ONE_OFF_TASK,
                    effectiveRecurrence = TasksDomainEngine.parseRecurrence(request.rrule),
                    timeBankCategory = request.metadata.timeBankCategory,
                    estimatedMinutes = request.metadata.estimatedMinutes,
                    studyProofRequired = request.metadata.studyProofRequired,
                    proofContextTag = request.metadata.proofContextTag,
                    dailyResetEnabled = request.metadata.dailyResetEnabled,
                    lastDailyResetDateIso = request.metadata.lastDailyResetDateIso,
                    isDueToday = request.dueDateIso == currentLocalDate.toString() || request.metadata.dailyResetEnabled,
                    isCompletedToday = false,
                    sourceOrigin = request.metadata.sourceOrigin,
                    idempotencyKey = request.metadata.idempotencyKey,
                    calendarStartIsoHint = request.metadata.calendarStartIsoHint,
                    calendarDurationMinutes = request.metadata.calendarDurationMinutes
                )
                preferencesStore?.saveLocalSttTask(localTask)
                preferencesStore?.upsertTaskMetadata(request.metadata)
            }
            results += result
        }
        results
    }

    override suspend fun markTaskCompleted(
        remoteId: String,
        completedEpochMs: Long
    ): TaskWriteResult = withContext(Dispatchers.IO) {
        if (!isTasksAppInstalled()) return@withContext TaskWriteResult.NotInstalled
        val writeOptIn = preferencesStore?.writeEnabled?.first() ?: false
        if (!writeOptIn) return@withContext TaskWriteResult.SkippedWriteDisabled
        if (!isPermissionGranted(TasksContract.PERMISSION_WRITE_TASKS)) {
            return@withContext TaskWriteResult.DeniedPermission
        }
        val numericId = remoteId.toLongOrNull()
            ?: return@withContext TaskWriteResult.Failed("Invalid Tasks.org numeric ID: $remoteId")
        try {
            val uri = ContentUris.withAppendedId(TasksContract.TASKS_URI, numericId)
            val values = ContentValues().apply {
                put(TasksContract.COL_STATUS, TasksContract.STATUS_COMPLETED)
                put(TasksContract.COL_COMPLETED, completedEpochMs)
            }
            val updated = context.contentResolver.update(uri, values, null, null)
            if (updated > 0) {
                TaskWriteResult.Completed(remoteId)
            } else {
                TaskWriteResult.Failed("Task $remoteId was not updated.")
            }
        } catch (_: SecurityException) {
            TaskWriteResult.DeniedPermission
        } catch (ex: Exception) {
            TaskWriteResult.Failed(ex.message ?: "Failed to mark task complete in Tasks.org.")
        }
    }

    override suspend fun updateTaskMetadata(
        taskKey: String,
        metadata: HabitatTaskMetadata
    ) {
        preferencesStore?.upsertTaskMetadata(metadata.copy(taskKey = taskKey))
    }

    private fun queryExternalRecords(): List<ExternalTaskRecord>? {
        val cursor = context.contentResolver.query(
            TasksContract.TASKS_URI,
            null,
            null,
            null,
            null
        ) ?: return null

        val records = mutableListOf<ExternalTaskRecord>()
        cursor.use { cur ->
            while (cur.moveToNext()) {
                val id = cur.longOrNull(TasksContract.COL_ID)?.toString() ?: continue
                val title = cur.stringOrNull(TasksContract.COL_TITLE).orEmpty()
                if (title.isBlank()) continue
                val status = cur.intOrNull(TasksContract.COL_STATUS) ?: TasksContract.STATUS_NEEDS_ACTION
                val due = cur.longOrNull(TasksContract.COL_DUE)
                val completed = cur.longOrNull(TasksContract.COL_COMPLETED)
                val deleted = (cur.intOrNull(TasksContract.COL_DELETED) ?: 0) != 0
                val priority = cur.intOrNull(TasksContract.COL_PRIORITY) ?: 0
                val dueDateIso = due?.takeIf { it > 0L }?.let {
                    runCatching {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                    }.getOrNull()
                }
                records += ExternalTaskRecord(
                    remoteId = id,
                    remoteUid = cur.stringOrNull(TasksContract.COL_UID),
                    listId = cur.longOrNull(TasksContract.COL_LIST_ID)?.toString(),
                    title = title,
                    notes = cur.stringOrNull(TasksContract.COL_DESCRIPTION),
                    priority = priority,
                    dueEpochMs = due,
                    dueDateIso = dueDateIso,
                    completedEpochMs = completed,
                    isCompleted = status == TasksContract.STATUS_COMPLETED || (completed != null && completed > 0L),
                    isDeleted = deleted,
                    rrule = cur.stringOrNull(TasksContract.COL_RRULE),
                    modifiedEpochMs = cur.longOrNull(TasksContract.COL_LAST_MODIFIED),
                    isStarredOrHighPriority = priority in 1..2
                )
            }
        }
        return records
    }

    private fun isTasksAppInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(TasksContract.PACKAGE_TASKS, 0)
    }.isSuccess

    private fun isPermissionGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun emitActivatedOnce(nowEpochMs: Long) {
        val bus = eventBus ?: return
        if (activationEmitted.compareAndSet(false, true)) {
            bus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.TASKS_ORG.name,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
    }

    private fun Cursor.stringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }

    private fun Cursor.intOrNull(column: String): Int? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else null
    }
}
