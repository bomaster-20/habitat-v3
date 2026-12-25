package com.habitat.companion.v3.core.domain.tasks

import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTask
import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TasksDomainEngineTest {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")
    private val satSunWeekends: Set<DayOfWeek> = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    @Test
    fun parseRecurrenceAndClassifyBucket_respectEgyptAndCustomWeekends() {
        // Default Egypt Fri-Sat weekend
        assertEquals(
            TaskRecurrenceKind.DAILY,
            TasksDomainEngine.parseRecurrence("RRULE:FREQ=DAILY")
        )
        assertEquals(
            TaskRecurrenceKind.WEEKDAYS,
            TasksDomainEngine.parseRecurrence("FREQ=WEEKLY;BYDAY=SU,MO,TU,WE,TH")
        )
        assertEquals(
            TaskRecurrenceKind.WEEKENDS,
            TasksDomainEngine.parseRecurrence("FREQ=WEEKLY;BYDAY=FR,SA")
        )
        assertEquals(
            TaskRecurrenceKind.WEEKLY,
            TasksDomainEngine.parseRecurrence("FREQ=WEEKLY;BYDAY=MO")
        )
        assertEquals(
            TaskRecurrenceKind.CUSTOM,
            TasksDomainEngine.parseRecurrence("FREQ=MONTHLY;BYMONTHDAY=1")
        )
        assertEquals(
            TaskRecurrenceKind.NONE,
            TasksDomainEngine.parseRecurrence(null)
        )

        // Custom Sat-Sun weekend
        assertEquals(
            TaskRecurrenceKind.WEEKDAYS,
            TasksDomainEngine.parseRecurrence("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", satSunWeekends)
        )
        assertEquals(
            TaskRecurrenceKind.WEEKENDS,
            TasksDomainEngine.parseRecurrence("FREQ=WEEKLY;BYDAY=SA,SU", satSunWeekends)
        )

        // Bucket classification
        val dailyRecord = ExternalTaskRecord(remoteId = "1", title = "Morning Stretch", rrule = "FREQ=DAILY")
        assertEquals(TaskBucketKind.DAILY_HABIT, TasksDomainEngine.classifyBucket(dailyRecord, metadata = null))

        val recurringRecord = ExternalTaskRecord(
            remoteId = "2",
            title = "Lab Prep",
            rrule = "FREQ=WEEKLY;BYDAY=SU,MO,TU,WE,TH"
        )
        assertEquals(TaskBucketKind.RECURRING_TASK, TasksDomainEngine.classifyBucket(recurringRecord, metadata = null))

        val goalTagRecord = ExternalTaskRecord(remoteId = "3", title = "Finish Pathology Deck #goal")
        assertEquals(TaskBucketKind.GOAL_HIGH_LEVERAGE, TasksDomainEngine.classifyBucket(goalTagRecord, metadata = null))

        val highPriorityRecord = ExternalTaskRecord(remoteId = "4", title = "Book Exam Slot", priority = 2)
        assertEquals(TaskBucketKind.GOAL_HIGH_LEVERAGE, TasksDomainEngine.classifyBucket(highPriorityRecord, metadata = null))

        val plainRecord = ExternalTaskRecord(remoteId = "5", title = "Buy groceries", priority = 3)
        assertEquals(TaskBucketKind.ONE_OFF_TASK, TasksDomainEngine.classifyBucket(plainRecord, metadata = null))

        // Explicit metadata override always wins
        val overrideMeta = HabitatTaskMetadata(
            taskKey = plainRecord.stableKey,
            taskKindOverride = TaskBucketKind.GOAL_HIGH_LEVERAGE
        )
        assertEquals(TaskBucketKind.GOAL_HIGH_LEVERAGE, TasksDomainEngine.classifyBucket(plainRecord, overrideMeta))

        // Daily reset flag promotes non-recurring task into DAILY_HABIT
        val habitMeta = HabitatTaskMetadata(
            taskKey = plainRecord.stableKey,
            dailyResetEnabled = true
        )
        assertEquals(TaskBucketKind.DAILY_HABIT, TasksDomainEngine.classifyBucket(plainRecord, habitMeta))
    }

    @Test
    fun evaluateDailyResets_rollsOverHabitsAtMidnightAndPreservesOneOffs() {
        val yesterday = LocalDate.of(2026, 12, 25)
        val today = LocalDate.of(2026, 12, 26)
        val habit = NormalizedHabitatTask(
            taskKey = "remote:10",
            remoteId = "10",
            title = "Mobility Routine",
            effectiveBucket = TaskBucketKind.DAILY_HABIT,
            effectiveRecurrence = TaskRecurrenceKind.DAILY,
            dailyResetEnabled = true,
            lastDailyResetDateIso = yesterday.toString(),
            isDueToday = true,
            isCompletedToday = true,
            completedEpochMs = yesterday.atTime(LocalTime.of(21, 0)).atZone(cairoZone).toInstant().toEpochMilli()
        )
        val alreadyResetHabit = habit.copy(
            taskKey = "remote:11",
            remoteId = "11",
            lastDailyResetDateIso = today.toString(),
            isCompletedToday = true
        )
        val oneOff = NormalizedHabitatTask(
            taskKey = "remote:12",
            remoteId = "12",
            title = "Submit Ethics Form",
            effectiveBucket = TaskBucketKind.ONE_OFF_TASK,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            dailyResetEnabled = false,
            isCompletedToday = true
        )

        val evaluation = TasksDomainEngine.evaluateDailyResets(
            tasks = listOf(habit, alreadyResetHabit, oneOff),
            metadataByKey = emptyMap(),
            currentLocalDate = today
        )

        assertEquals(1, evaluation.resetNeededTasks.size)
        val reset = evaluation.resetNeededTasks.single()
        assertEquals("remote:10", reset.taskKey)
        assertFalse(reset.isCompletedToday)
        assertEquals(today.toString(), reset.lastDailyResetDateIso)
        // Historical completion timestamp is preserved
        assertEquals(habit.completedEpochMs, reset.completedEpochMs)

        val updatedMeta = evaluation.updatedMetadataByKey["remote:10"]
        assertEquals(today.toString(), updatedMeta?.lastDailyResetDateIso)
        assertTrue(updatedMeta?.dailyResetEnabled == true)
        assertNull(evaluation.updatedMetadataByKey["remote:12"])
    }

    @Test
    fun fromParsedVoiceBatch_preservesHintsEgyptRrulesAndDeterministicIdempotency() {
        val today = LocalDate.of(2026, 12, 25)
        val batch = ParsedVoiceTaskBatch(
            rawTranscript = "Study renal MCQs, review Anki weekdays, meal prep weekends",
            tasks = listOf(
                ParsedVoiceTask(
                    title = "Solve 20 renal physiology MCQs #goal",
                    estimatedMinutes = 45,
                    timeBankCategory = TimeBankCategory.LECTURES,
                    recurrenceRule = "NONE",
                    studyProofRequired = true,
                    proofContextTag = "renal physiology",
                    calendarStartIsoHint = "2026-12-27T16:00:00",
                    calendarDurationMinutes = 60
                ),
                ParsedVoiceTask(
                    title = "Review Anki deck",
                    estimatedMinutes = 25,
                    timeBankCategory = TimeBankCategory.ANKI,
                    recurrenceRule = "WEEKDAYS"
                ),
                ParsedVoiceTask(
                    title = "Deep clean desk",
                    recurrenceRule = "WEEKENDS"
                )
            )
        )

        val first = TasksDomainEngine.fromParsedVoiceBatch(batch, today)
        val second = TasksDomainEngine.fromParsedVoiceBatch(batch, today)

        assertEquals(3, first.requests.size)
        val renal = first.requests[0]
        assertEquals("Solve 20 renal physiology MCQs #goal", renal.title)
        assertEquals("2026-12-27", renal.dueDateIso)
        assertEquals(1, renal.priority)
        assertEquals(TaskBucketKind.GOAL_HIGH_LEVERAGE, renal.metadata.taskKindOverride)
        assertTrue(renal.metadata.studyProofRequired)
        assertEquals("renal physiology", renal.metadata.proofContextTag)
        assertEquals(TimeBankCategory.LECTURES, renal.metadata.timeBankCategory)
        assertEquals(45, renal.metadata.estimatedMinutes)
        assertEquals("2026-12-27T16:00:00", renal.metadata.calendarStartIsoHint)
        assertEquals(60, renal.metadata.calendarDurationMinutes)
        assertEquals(TaskSourceOrigin.VOICE_STT, renal.metadata.sourceOrigin)
        assertEquals(renal.metadata.idempotencyKey, second.requests[0].metadata.idempotencyKey)

        // Egypt Fri-Sat default weekdays & weekends RRULEs
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,SU", first.requests[1].rrule)
        assertEquals("FREQ=WEEKLY;BYDAY=FR,SA", first.requests[2].rrule)
        assertNotEquals(first.requests[0].metadata.idempotencyKey, first.requests[1].metadata.idempotencyKey)
    }

    @Test
    fun buildStudyProofRequest_preservesTitleAndFallsBackToListNameWhenTagBlank() {
        val taggedTask = NormalizedHabitatTask(
            taskKey = "remote:99",
            title = "Write cardiology summary notes",
            listName = "Med School",
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            studyProofRequired = true,
            proofContextTag = "cardiology block"
        )
        val taggedReq = TasksDomainEngine.buildStudyProofRequest(
            task = taggedTask,
            draftId = "draft_1",
            imageSha256 = "abc123",
            imageBytesSize = 2048,
            capturedAtEpochMs = 1_000L
        )
        assertEquals("Write cardiology summary notes", taggedReq.exactTaskTitle)
        assertEquals("cardiology block", taggedReq.subjectOrModuleHint)
        assertTrue(taggedTask.canBuildStudyProofRequest)

        val fallbackTask = taggedTask.copy(proofContextTag = "   ")
        val fallbackReq = TasksDomainEngine.buildStudyProofRequest(
            task = fallbackTask,
            draftId = "draft_2",
            imageSha256 = "def456",
            imageBytesSize = 4096,
            capturedAtEpochMs = 2_000L
        )
        assertEquals("Med School", fallbackReq.subjectOrModuleHint)
    }

    @Test
    fun reconcileAndGroup_andFindNewlyCompleted_dedupesAndGroupsCorrectly() {
        val today = LocalDate.of(2026, 12, 26)
        val yesterday = today.minusDays(1)
        val todayMs = today.atTime(LocalTime.of(10, 0)).atZone(cairoZone).toInstant().toEpochMilli()
        val yesterdayMs = yesterday.atTime(LocalTime.of(22, 0)).atZone(cairoZone).toInstant().toEpochMilli()

        val idem = TasksDomainEngine.computeIdempotencyKey(
            title = "Solve 20 renal MCQs #goal",
            bucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            dateIso = today.toString(),
            recurrence = TaskRecurrenceKind.NONE
        )

        val records = listOf(
            ExternalTaskRecord(
                remoteId = "1",
                title = "Read 10 pages",
                rrule = "FREQ=DAILY",
                isCompleted = true,
                completedEpochMs = yesterdayMs
            ),
            ExternalTaskRecord(
                remoteId = "2",
                title = "Solve 20 renal MCQs #goal",
                dueDateIso = today.toString(),
                isCompleted = true,
                completedEpochMs = todayMs
            ),
            ExternalTaskRecord(
                remoteId = "3",
                title = "Buy coffee",
                dueDateIso = today.toString(),
                isCompleted = false
            ),
            ExternalTaskRecord(
                remoteId = "4",
                title = "Deleted item",
                isDeleted = true
            )
        )

        val duplicateLocalStt = NormalizedHabitatTask(
            taskKey = "stt:$idem",
            title = "Solve 20 renal MCQs #goal",
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            sourceOrigin = TaskSourceOrigin.VOICE_STT,
            idempotencyKey = idem
        )
        val uniqueLocalStt = NormalizedHabitatTask(
            taskKey = "stt:unique_task",
            title = "Draft pharmacology outline #goal",
            dueDateIso = today.toString(),
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            sourceOrigin = TaskSourceOrigin.VOICE_STT,
            idempotencyKey = "tsk_unique"
        )

        val snapshot = TasksDomainEngine.reconcileAndGroup(
            records = records,
            localSttTasks = listOf(duplicateLocalStt, uniqueLocalStt),
            metadataByKey = mapOf(
                "remote:2" to HabitatTaskMetadata(
                    taskKey = "remote:2",
                    idempotencyKey = idem
                )
            ),
            currentLocalDate = today,
            zoneId = cairoZone,
            permissionState = TaskSyncPermissionState.READ_WRITE_DISABLED_BY_USER,
            syncedAtEpochMs = todayMs
        )

        assertEquals(1, snapshot.habits.size)
        assertFalse(snapshot.habits.single().isCompletedToday) // completed yesterday -> unchecked today
        assertEquals(2, snapshot.goals.size) // remote:2 + uniqueLocalStt (duplicateLocalStt suppressed)
        assertEquals(1, snapshot.oneOffTasks.size)
        assertEquals(4, snapshot.totalActiveCount) // deleted record excluded
        assertEquals(1, snapshot.completedTodayCount) // only remote:2 completed today
        // Required remaining = due & incomplete habits (1) + goals (1) = 2
        assertEquals(2, snapshot.requiredWeeklyTasksRemaining)

        // Newly completed emitted once
        val firstEmit = TasksDomainEngine.findNewlyCompletedTaskKeys(emptySet(), snapshot)
        assertEquals(listOf("remote:2"), firstEmit)
        val secondEmit = TasksDomainEngine.findNewlyCompletedTaskKeys(setOf("remote:2"), snapshot)
        assertTrue(secondEmit.isEmpty())
    }
}
