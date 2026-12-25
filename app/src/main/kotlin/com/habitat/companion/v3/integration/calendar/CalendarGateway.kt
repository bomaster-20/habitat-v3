package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.integration.CalendarAgendaItem

sealed interface CalendarSyncResult {
    data class Success(val items: List<CalendarAgendaItem>) : CalendarSyncResult
    data object PermissionDenied : CalendarSyncResult
    data class Error(val message: String) : CalendarSyncResult
}

/**
 * Strictly read-only foreground Calendar gateway (READ_CALENDAR only, never WRITE_CALENDAR).
 */
interface CalendarGateway {
    suspend fun fetchTodayAgenda(startOfDayEpochMs: Long, endOfDayEpochMs: Long): CalendarSyncResult
}
