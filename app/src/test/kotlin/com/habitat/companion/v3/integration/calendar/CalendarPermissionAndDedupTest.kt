package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.calendar.CalendarDomainEngine
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncPermissionState
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteRequest
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteResult
import com.habitat.companion.v3.core.domain.calendar.ExternalCalendarEvent
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class CalendarPermissionAndDedupTest {

    @Test
    fun contractConstants_matchAndroidCalendarContractWithoutEagerUriInit() {
        assertEquals("android.permission.READ_CALENDAR", CalendarContractConstants.PERMISSION_READ_CALENDAR)
        assertEquals("android.permission.WRITE_CALENDAR", CalendarContractConstants.PERMISSION_WRITE_CALENDAR)
        assertEquals("_id", CalendarContractConstants.CAL_ID)
        assertEquals("event_id", CalendarContractConstants.INST_EVENT_ID)
        assertEquals("begin", CalendarContractConstants.INST_BEGIN)
        assertEquals("end", CalendarContractConstants.INST_END)
        assertEquals(500, CalendarContractConstants.ACCESS_CONTRIBUTOR_MIN)
        assertEquals(7L, CalendarContractConstants.SYNC_LOOKBACK_DAYS)
        assertEquals(60L, CalendarContractConstants.SYNC_LOOKAHEAD_DAYS)
    }

    @Test
    fun calendarGateway_defaultImplementationsKeepWritesStrictlyDisabled() = runTest {
        val gateway = object : CalendarGateway {
            override suspend fun fetchTodayAgenda(startOfDayEpochMs: Long, endOfDayEpochMs: Long): CalendarSyncResult =
                CalendarSyncResult.Success(emptyList())
        }

        assertEquals(CalendarSyncPermissionState.READ_MISSING, gateway.resolvePermissionState())

        val req = CalendarWriteRequest(
            title = "Blocked write",
            startEpochMs = 1_000L,
            endEpochMs = 3_700_000L,
            habitatTaskKey = "remote:1"
        )
        assertEquals(CalendarWriteResult.SkippedWriteDisabled, gateway.createEvent(req, nowEpochMs = 1_000L))

        val task = NormalizedHabitatTask(
            taskKey = "remote:1",
            title = "Blocked task block",
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE
        )
        assertEquals(
            CalendarWriteResult.SkippedWriteDisabled,
            gateway.scheduleTaskBlock(task, ZoneId.of("Africa/Cairo"), nowEpochMs = 1_000L)
        )
        assertTrue(gateway.listCalendars().isEmpty())
    }

    @Test
    fun writeRequestDedup_matchesEmbeddedTaskTagOrTitleWithinFiveMinutes() {
        val existing = listOf(
            ExternalCalendarEvent(
                instanceKey = "10_1000000",
                eventId = 10L,
                calendarId = 1L,
                title = "Cardio Review Block",
                description = "Auto scheduled [habitat:task=remote:77]",
                startEpochMs = 1_000_000L,
                endEpochMs = 4_600_000L
            )
        )

        val tagDup = CalendarWriteRequest(
            title = "Renamed Cardio Block",
            startEpochMs = 2_000_000L,
            endEpochMs = 5_600_000L,
            habitatTaskKey = "remote:77"
        )
        assertNotNull(CalendarDomainEngine.isWriteRequestDuplicate(tagDup, existing))

        val timeDup = CalendarWriteRequest(
            title = "  cardio review block ",
            startEpochMs = 1_000_000L + 180_000L, // +3m
            endEpochMs = 4_600_000L + 180_000L
        )
        assertNotNull(CalendarDomainEngine.isWriteRequestDuplicate(timeDup, existing))
    }

    @Test
    fun permissionStates_includeOptInDisabledDistinctFromReady() {
        val states = CalendarSyncPermissionState.entries
        assertTrue(states.contains(CalendarSyncPermissionState.READ_WRITE_DISABLED_BY_USER))
        assertTrue(states.contains(CalendarSyncPermissionState.READ_WRITE_READY))
    }
}
