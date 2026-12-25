package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.calendar.CalendarDescriptor
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncPermissionState
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncSnapshot
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteRequest
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteResult
import com.habitat.companion.v3.core.domain.calendar.ExamFileParseResult
import com.habitat.companion.v3.core.domain.integration.CalendarAgendaItem
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import java.time.ZoneId

sealed interface CalendarSyncResult {
    data class Success(val items: List<CalendarAgendaItem>) : CalendarSyncResult
    data object PermissionDenied : CalendarSyncResult
    data class Error(val message: String) : CalendarSyncResult
}

/**
 * Foreground-only Calendar gateway with recurring `Instances` reads and strictly opt-in writes.
 * Replaces dormant `CalendarPort.kt`. ZERO Gmail OAuth, ZERO `GET_ACCOUNTS`, ZERO network calls.
 */
interface CalendarGateway {
    suspend fun fetchTodayAgenda(startOfDayEpochMs: Long, endOfDayEpochMs: Long): CalendarSyncResult

    suspend fun resolvePermissionState(): CalendarSyncPermissionState =
        CalendarSyncPermissionState.READ_MISSING

    suspend fun listCalendars(): List<CalendarDescriptor> = emptyList()

    suspend fun syncSnapshot(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): CalendarSyncSnapshot = CalendarSyncSnapshot(
        syncedAtEpochMs = nowEpochMs,
        permissionState = resolvePermissionState()
    )

    suspend fun createEvent(
        request: CalendarWriteRequest,
        nowEpochMs: Long
    ): CalendarWriteResult = CalendarWriteResult.SkippedWriteDisabled

    suspend fun scheduleTaskBlock(
        task: NormalizedHabitatTask,
        zoneId: ZoneId,
        nowEpochMs: Long
    ): CalendarWriteResult = CalendarWriteResult.SkippedWriteDisabled

    suspend fun importExamScheduleText(
        rawContent: String,
        fileName: String?,
        zoneId: ZoneId
    ): ExamFileParseResult = ExamFileParseResult(errorReason = "Calendar exam import unavailable.")
}
