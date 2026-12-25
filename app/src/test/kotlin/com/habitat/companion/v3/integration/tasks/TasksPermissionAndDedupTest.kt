package com.habitat.companion.v3.integration.tasks

import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTask
import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.integration.ExternalTaskItem
import com.habitat.companion.v3.core.domain.tasks.HabitatTaskMetadata
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import com.habitat.companion.v3.core.domain.tasks.TaskSyncPermissionState
import com.habitat.companion.v3.core.domain.tasks.TaskWriteRequest
import com.habitat.companion.v3.core.domain.tasks.TaskWriteResult
import com.habitat.companion.v3.core.domain.tasks.TasksDomainEngine
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TasksPermissionAndDedupTest {

    @Test
    fun tasksContract_matchesBaselineConstantsAndRoundTripsRrules() {
        assertEquals("org.tasks", TasksContract.PACKAGE_TASKS)
        assertEquals("org.tasks.opentasks", TasksContract.AUTHORITY)
        assertEquals("org.tasks.permission.READ_TASKS", TasksContract.PERMISSION_READ_TASKS)
        assertEquals("org.tasks.permission.WRITE_TASKS", TasksContract.PERMISSION_WRITE_TASKS)
        assertEquals("_id", TasksContract.COL_ID)
        assertEquals("title", TasksContract.COL_TITLE)
        assertEquals("status", TasksContract.COL_STATUS)
        assertEquals("due", TasksContract.COL_DUE)
        assertEquals(2, TasksContract.STATUS_COMPLETED)

        // Egypt Fri-Sat default round-trip
        val egyptWeekdays = TasksContract.rruleFor(TaskRecurrenceKind.WEEKDAYS)
        val egyptWeekends = TasksContract.rruleFor(TaskRecurrenceKind.WEEKENDS)
        assertNotNull(egyptWeekdays)
        assertNotNull(egyptWeekends)
        assertEquals(TaskRecurrenceKind.WEEKDAYS, TasksContract.recurrenceFrom(egyptWeekdays))
        assertEquals(TaskRecurrenceKind.WEEKENDS, TasksContract.recurrenceFrom(egyptWeekends))

        // Custom Sat-Sun round-trip
        val satSun = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        val customWeekdays = TasksContract.rruleFor(TaskRecurrenceKind.WEEKDAYS, satSun)
        val customWeekends = TasksContract.rruleFor(TaskRecurrenceKind.WEEKENDS, satSun)
        assertEquals(TaskRecurrenceKind.WEEKDAYS, TasksContract.recurrenceFrom(customWeekdays, satSun))
        assertEquals(TaskRecurrenceKind.WEEKENDS, TasksContract.recurrenceFrom(customWeekends, satSun))
        assertNull(TasksContract.rruleFor(TaskRecurrenceKind.NONE))
    }

    @Test
    fun tasksGateway_defaultImplementationsKeepWritesStrictlyDisabled() = runTest {
        val gateway = object : TasksGateway {
            override suspend fun pullReadOnlyTasks(): TasksSyncResult =
                TasksSyncResult.Success(listOf(ExternalTaskItem(id = "1", title = "Read", completed = false, dueEpochMs = null)))
        }

        assertEquals(TaskSyncPermissionState.NOT_INSTALLED, gateway.resolvePermissionState())

        val request = TaskWriteRequest(
            title = "Should not write",
            metadata = HabitatTaskMetadata(taskKey = "test:1")
        )
        assertEquals(TaskWriteResult.SkippedWriteDisabled, gateway.createTask(request, nowEpochMs = 1_000L))
        assertEquals(
            TaskWriteResult.SkippedWriteDisabled,
            gateway.markTaskCompleted(remoteId = "1", completedEpochMs = 2_000L)
        )
        assertTrue(
            gateway.createTasksFromVoiceBatch(
                batch = ParsedVoiceTaskBatch(rawTranscript = "x", tasks = emptyList()),
                currentLocalDate = LocalDate.of(2026, 12, 25),
                nowEpochMs = 1_000L
            ).isEmpty()
        )
    }

    @Test
    fun permissionStateAndIdempotency_distinguishOptInOffFromReadyAndNormalizeWhitespace() {
        val states = TaskSyncPermissionState.entries
        assertTrue(states.contains(TaskSyncPermissionState.READ_WRITE_DISABLED_BY_USER))
        assertTrue(states.contains(TaskSyncPermissionState.READ_WRITE_READY))

        val k1 = TasksDomainEngine.computeIdempotencyKey(
            title = "  Finish   Biochem  Flashcards ",
            bucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            dateIso = "2026-12-25",
            recurrence = TaskRecurrenceKind.NONE
        )
        val k2 = TasksDomainEngine.computeIdempotencyKey(
            title = "finish biochem flashcards",
            bucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            dateIso = "2026-12-25",
            recurrence = TaskRecurrenceKind.NONE
        )
        assertEquals(k1, k2)
        assertTrue(k1.startsWith("tsk_"))
    }

    @Test
    fun localSttFallbackMapping_preservesCalendarHintsAndProofContextWithoutWrite() {
        val batch = ParsedVoiceTaskBatch(
            rawTranscript = "Review anatomy atlas tomorrow at 9am for 45 minutes",
            tasks = listOf(
                ParsedVoiceTask(
                    title = "Review anatomy atlas",
                    estimatedMinutes = 45,
                    timeBankCategory = TimeBankCategory.LECTURES,
                    recurrenceRule = "NONE",
                    studyProofRequired = true,
                    proofContextTag = "anatomy atlas",
                    calendarStartIsoHint = "2026-12-26T09:00:00",
                    calendarDurationMinutes = 45
                )
            ),
            usedOfflineFallback = true
        )

        val mapped = TasksDomainEngine.fromParsedVoiceBatch(batch, LocalDate.of(2026, 12, 25))
        val req = mapped.requests.single()
        assertEquals("2026-12-26T09:00:00", req.metadata.calendarStartIsoHint)
        assertEquals(45, req.metadata.calendarDurationMinutes)
        assertEquals("anatomy atlas", req.metadata.proofContextTag)
        assertTrue(req.metadata.studyProofRequired)
        assertEquals(TimeBankCategory.LECTURES, req.metadata.timeBankCategory)
        assertEquals("Study proof context: anatomy atlas", req.notes)
    }
}
