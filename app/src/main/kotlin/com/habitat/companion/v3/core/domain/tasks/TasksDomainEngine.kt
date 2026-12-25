package com.habitat.companion.v3.core.domain.tasks

import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.ai.StudyProofRequest
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure-Kotlin classifier, daily-reset evaluator, STT mapper, Study-Proof bridge,
 * and reconciliation engine for Wave 4 Tasks.org integration.
 *
 * Defaults to Egypt Fri–Sat weekend; callers may inject any configured `weekendDays`.
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`. ZERO `ZoneId.systemDefault()`.
 */
object TasksDomainEngine {

    /** Egypt Fri–Sat default weekend (matches Wave 1B `TimeBankConfig.DEFAULT_WEEKEND_DAYS`). */
    val DEFAULT_WEEKEND_DAYS: Set<DayOfWeek> = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)

    private val goalTagRegex = Regex("""(?i)(#goal\b|\[goal\])""")

    private val rfcDayByDayOfWeek: Map<DayOfWeek, String> = mapOf(
        DayOfWeek.MONDAY to "MO",
        DayOfWeek.TUESDAY to "TU",
        DayOfWeek.WEDNESDAY to "WE",
        DayOfWeek.THURSDAY to "TH",
        DayOfWeek.FRIDAY to "FR",
        DayOfWeek.SATURDAY to "SA",
        DayOfWeek.SUNDAY to "SU"
    )

    private val dayOfWeekByRfc: Map<String, DayOfWeek> =
        rfcDayByDayOfWeek.entries.associate { (dow, code) -> code to dow }

    fun parseRecurrence(
        rrule: String?,
        weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS
    ): TaskRecurrenceKind {
        val raw = rrule?.trim()?.uppercase().orEmpty()
        if (raw.isEmpty()) return TaskRecurrenceKind.NONE

        val parts = raw.removePrefix("RRULE:")
            .split(';')
            .mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0) null else entry.substring(0, idx).trim() to entry.substring(idx + 1).trim()
            }
            .toMap()

        val freq = parts["FREQ"]
        val byDay = parts["BYDAY"]
            ?.split(',')
            ?.mapNotNull { token -> dayOfWeekByRfc[token.takeLast(2)] }
            ?.toSet()
            .orEmpty()

        val safeWeekends = weekendDays.ifEmpty { DEFAULT_WEEKEND_DAYS }
        val expectedWeekdays = DayOfWeek.entries.toSet() - safeWeekends

        return when {
            byDay.isNotEmpty() && byDay == safeWeekends -> TaskRecurrenceKind.WEEKENDS
            byDay.isNotEmpty() && byDay == expectedWeekdays -> TaskRecurrenceKind.WEEKDAYS
            byDay.size == 7 -> TaskRecurrenceKind.DAILY
            freq == "DAILY" && (parts["INTERVAL"] == null || parts["INTERVAL"] == "1") -> TaskRecurrenceKind.DAILY
            freq == "WEEKLY" && byDay.size <= 1 -> TaskRecurrenceKind.WEEKLY
            freq != null -> TaskRecurrenceKind.CUSTOM
            else -> TaskRecurrenceKind.NONE
        }
    }

    fun recurrenceToRrule(
        kind: TaskRecurrenceKind,
        weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS
    ): String? {
        val safeWeekends = weekendDays.ifEmpty { DEFAULT_WEEKEND_DAYS }
        val weekdays = DayOfWeek.entries.filter { it !in safeWeekends }
        val weekends = DayOfWeek.entries.filter { it in safeWeekends }
        return when (kind) {
            TaskRecurrenceKind.NONE -> null
            TaskRecurrenceKind.DAILY -> "FREQ=DAILY"
            TaskRecurrenceKind.WEEKDAYS ->
                "FREQ=WEEKLY;BYDAY=${weekdays.joinToString(",") { rfcDayByDayOfWeek.getValue(it) }}"
            TaskRecurrenceKind.WEEKENDS ->
                "FREQ=WEEKLY;BYDAY=${weekends.joinToString(",") { rfcDayByDayOfWeek.getValue(it) }}"
            TaskRecurrenceKind.WEEKLY -> "FREQ=WEEKLY"
            TaskRecurrenceKind.CUSTOM -> "FREQ=WEEKLY"
        }
    }

    fun classifyBucket(
        record: ExternalTaskRecord,
        metadata: HabitatTaskMetadata?,
        weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS
    ): TaskBucketKind {
        metadata?.taskKindOverride?.let { return it }
        val recurrence = parseRecurrence(record.rrule, weekendDays)
        if (recurrence == TaskRecurrenceKind.DAILY || metadata?.dailyResetEnabled == true) {
            return TaskBucketKind.DAILY_HABIT
        }
        if (recurrence != TaskRecurrenceKind.NONE) {
            return TaskBucketKind.RECURRING_TASK
        }
        val combinedText = "${record.title} ${record.notes.orEmpty()}"
        // OpenTasks priority: 1 = highest (urgent), 2 = high; treat <= 2 (when > 0) or #goal tag as Goal.
        val isHighPriority = record.isStarredOrHighPriority ||
            (record.priority in 1..2) ||
            goalTagRegex.containsMatchIn(combinedText)
        return if (isHighPriority) TaskBucketKind.GOAL_HIGH_LEVERAGE else TaskBucketKind.ONE_OFF_TASK
    }

    fun computeIdempotencyKey(
        title: String,
        bucket: TaskBucketKind,
        dateIso: String?,
        recurrence: TaskRecurrenceKind
    ): String {
        val normTitle = title.trim().lowercase().replace(Regex("""\s+"""), " ")
        val canonical = "$normTitle|${bucket.name}|${dateIso.orEmpty()}|${recurrence.name}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return "tsk_${digest.joinToString("") { "%02x".format(it) }.take(20)}"
    }

    /**
     * Checks daily habits across local midnight rollover without deleting or corrupting
     * historical completion timestamps.
     */
    fun evaluateDailyResets(
        tasks: List<NormalizedHabitatTask>,
        metadataByKey: Map<String, HabitatTaskMetadata>,
        currentLocalDate: LocalDate
    ): DailyResetEvaluation {
        val todayIso = currentLocalDate.toString()
        val updatedMeta = metadataByKey.toMutableMap()
        val resetNeeded = mutableListOf<NormalizedHabitatTask>()

        for (task in tasks) {
            val isDaily = task.effectiveBucket == TaskBucketKind.DAILY_HABIT || task.dailyResetEnabled
            if (!isDaily) continue
            val lastReset = task.lastDailyResetDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (lastReset == null || currentLocalDate.isAfter(lastReset)) {
                resetNeeded += task.copy(
                    isCompletedToday = false,
                    lastDailyResetDateIso = todayIso
                )
                val existing = updatedMeta[task.taskKey] ?: HabitatTaskMetadata(
                    taskKey = task.taskKey,
                    timeBankCategory = task.timeBankCategory,
                    estimatedMinutes = task.estimatedMinutes,
                    studyProofRequired = task.studyProofRequired,
                    proofContextTag = task.proofContextTag,
                    dailyResetEnabled = true,
                    sourceOrigin = task.sourceOrigin,
                    idempotencyKey = task.idempotencyKey,
                    calendarStartIsoHint = task.calendarStartIsoHint,
                    calendarDurationMinutes = task.calendarDurationMinutes
                )
                updatedMeta[task.taskKey] = existing.copy(
                    dailyResetEnabled = true,
                    lastDailyResetDateIso = todayIso
                )
            }
        }
        return DailyResetEvaluation(resetNeededTasks = resetNeeded, updatedMetadataByKey = updatedMeta)
    }

    /**
     * Converts Wave 3's [ParsedVoiceTaskBatch] into Tasks.org write requests + Habitat metadata
     * overlays while preserving `proofContextTag`, `studyProofRequired`, `timeBankCategory`,
     * and deterministic idempotency keys.
     */
    fun fromParsedVoiceBatch(
        batch: ParsedVoiceTaskBatch,
        currentLocalDate: LocalDate,
        weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS
    ): VoiceBatchMappingResult {
        val dateIso = currentLocalDate.toString()
        val requests = mutableListOf<TaskWriteRequest>()
        val metaMap = linkedMapOf<String, HabitatTaskMetadata>()

        for (task in batch.tasks) {
            val recurrence = runCatching {
                TaskRecurrenceKind.valueOf(task.recurrenceRule.trim().uppercase())
            }.getOrDefault(TaskRecurrenceKind.NONE)
            val rrule = recurrenceToRrule(recurrence, weekendDays)
            val bucket = when {
                recurrence == TaskRecurrenceKind.DAILY -> TaskBucketKind.DAILY_HABIT
                recurrence != TaskRecurrenceKind.NONE -> TaskBucketKind.RECURRING_TASK
                goalTagRegex.containsMatchIn(task.title) -> TaskBucketKind.GOAL_HIGH_LEVERAGE
                else -> TaskBucketKind.ONE_OFF_TASK
            }
            val dueIso = task.calendarStartIsoHint?.take(10)?.takeIf {
                runCatching { LocalDate.parse(it) }.isSuccess
            } ?: dateIso
            val idempotencyKey = computeIdempotencyKey(task.title, bucket, dueIso, recurrence)
            val taskKey = "stt:$idempotencyKey"
            val metadata = HabitatTaskMetadata(
                taskKey = taskKey,
                taskKindOverride = bucket,
                timeBankCategory = task.timeBankCategory,
                estimatedMinutes = task.estimatedMinutes,
                studyProofRequired = task.studyProofRequired,
                proofContextTag = task.proofContextTag,
                dailyResetEnabled = bucket == TaskBucketKind.DAILY_HABIT,
                lastDailyResetDateIso = if (bucket == TaskBucketKind.DAILY_HABIT) dateIso else null,
                sourceOrigin = TaskSourceOrigin.VOICE_STT,
                idempotencyKey = idempotencyKey,
                calendarStartIsoHint = task.calendarStartIsoHint,
                calendarDurationMinutes = task.calendarDurationMinutes
            )
            requests += TaskWriteRequest(
                title = task.title.trim(),
                notes = task.proofContextTag?.let { "Study proof context: $it" },
                dueDateIso = dueIso,
                priority = if (bucket == TaskBucketKind.GOAL_HIGH_LEVERAGE) 1 else 0,
                rrule = rrule,
                metadata = metadata
            )
            metaMap[taskKey] = metadata
        }

        return VoiceBatchMappingResult(requests = requests, metadataByKey = metaMap)
    }

    /**
     * Bridges a normalized task into Wave 3's [StudyProofRequest] context.
     */
    fun buildStudyProofRequest(
        task: NormalizedHabitatTask,
        draftId: String,
        imageSha256: String,
        imageBytesSize: Int,
        capturedAtEpochMs: Long,
        mimeType: String = "image/jpeg"
    ): StudyProofRequest = StudyProofRequest(
        draftId = draftId,
        taskId = task.taskKey,
        exactTaskTitle = task.title,
        subjectOrModuleHint = task.proofContextTag?.takeIf { it.isNotBlank() } ?: task.listName,
        imageSha256 = imageSha256,
        mimeType = mimeType,
        imageBytesSize = imageBytesSize,
        capturedAtEpochMs = capturedAtEpochMs
    )

    fun reconcileAndGroup(
        records: List<ExternalTaskRecord>,
        localSttTasks: List<NormalizedHabitatTask> = emptyList(),
        metadataByKey: Map<String, HabitatTaskMetadata> = emptyMap(),
        currentLocalDate: LocalDate,
        zoneId: ZoneId,
        permissionState: TaskSyncPermissionState,
        syncedAtEpochMs: Long,
        weekendDays: Set<DayOfWeek> = DEFAULT_WEEKEND_DAYS
    ): GroupedTasksSnapshot {
        val seenKeys = mutableSetOf<String>()
        val seenIdempotency = mutableSetOf<String>()
        val normalized = mutableListOf<NormalizedHabitatTask>()

        for (record in records) {
            if (record.isDeleted || record.title.isBlank()) continue
            val key = record.stableKey
            if (!seenKeys.add(key)) continue
            val meta = metadataByKey[key]
            meta?.idempotencyKey?.let { seenIdempotency.add(it) }

            val recurrence = parseRecurrence(record.rrule, weekendDays)
            val bucket = classifyBucket(record, meta, weekendDays)
            val isDailyHabit = bucket == TaskBucketKind.DAILY_HABIT || meta?.dailyResetEnabled == true

            val completedLocalDate = record.completedEpochMs
                ?.takeIf { it > 0L }
                ?.let { runCatching { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }.getOrNull() }

            val isCompletedToday = when {
                isDailyHabit -> record.isCompleted && completedLocalDate == currentLocalDate
                else -> record.isCompleted
            }

            val dueLocalDate = record.dueDateIso
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: record.dueEpochMs?.takeIf { it > 0L }?.let {
                    runCatching { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }.getOrNull()
                }
            val isDueToday = dueLocalDate == currentLocalDate || isDailyHabit

            normalized += NormalizedHabitatTask(
                taskKey = key,
                remoteId = record.remoteId,
                title = record.title.trim(),
                notes = record.notes,
                listName = record.listName,
                priority = record.priority,
                dueEpochMs = record.dueEpochMs,
                dueDateIso = dueLocalDate?.toString() ?: record.dueDateIso,
                completedEpochMs = record.completedEpochMs,
                rrule = record.rrule,
                effectiveBucket = bucket,
                effectiveRecurrence = recurrence,
                timeBankCategory = meta?.timeBankCategory ?: TimeBankCategory.TASKS_MISC,
                estimatedMinutes = meta?.estimatedMinutes,
                studyProofRequired = meta?.studyProofRequired ?: false,
                proofContextTag = meta?.proofContextTag,
                dailyResetEnabled = isDailyHabit,
                lastDailyResetDateIso = meta?.lastDailyResetDateIso,
                isDueToday = isDueToday,
                isCompletedToday = isCompletedToday,
                sourceOrigin = meta?.sourceOrigin ?: TaskSourceOrigin.TASKS_ORG,
                idempotencyKey = meta?.idempotencyKey,
                calendarStartIsoHint = meta?.calendarStartIsoHint,
                calendarDurationMinutes = meta?.calendarDurationMinutes
            )
        }

        // Merge local STT fallback tasks that haven't been synced into Tasks.org yet.
        for (localTask in localSttTasks) {
            val idem = localTask.idempotencyKey
            if (idem != null && idem in seenIdempotency) continue
            if (!seenKeys.add(localTask.taskKey)) continue
            val isDaily = localTask.effectiveBucket == TaskBucketKind.DAILY_HABIT || localTask.dailyResetEnabled
            val completedToday = if (isDaily) {
                val cDate = localTask.completedEpochMs?.let {
                    runCatching { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }.getOrNull()
                }
                localTask.isCompletedToday && (cDate == null || cDate == currentLocalDate)
            } else {
                localTask.isCompletedToday
            }
            normalized += localTask.copy(
                isCompletedToday = completedToday,
                isDueToday = localTask.isDueToday || localTask.dueDateIso == currentLocalDate.toString() || isDaily
            )
        }

        val habits = normalized.filter {
            it.effectiveBucket == TaskBucketKind.DAILY_HABIT || it.effectiveBucket == TaskBucketKind.RECURRING_TASK
        }
        val goals = normalized.filter { it.effectiveBucket == TaskBucketKind.GOAL_HIGH_LEVERAGE }
        val oneOffs = normalized.filter { it.effectiveBucket == TaskBucketKind.ONE_OFF_TASK }

        val completedTodayCount = normalized.count { it.isCompletedToday }
        val requiredRemaining = (goals + habits).count { it.isDueToday && !it.isCompletedToday }

        return GroupedTasksSnapshot(
            habits = habits,
            goals = goals,
            oneOffTasks = oneOffs,
            completedTodayCount = completedTodayCount,
            totalActiveCount = normalized.size,
            requiredWeeklyTasksRemaining = requiredRemaining,
            syncedAtEpochMs = syncedAtEpochMs,
            permissionState = permissionState
        )
    }

    fun findNewlyCompletedTaskKeys(
        previousCompletedKeys: Set<String>,
        snapshot: GroupedTasksSnapshot
    ): List<String> = snapshot.allTasks
        .filter { it.isCompletedToday && it.taskKey !in previousCompletedKeys }
        .map { it.taskKey }
}
