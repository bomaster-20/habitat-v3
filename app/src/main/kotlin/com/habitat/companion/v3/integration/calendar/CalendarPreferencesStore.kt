package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.calendar.CalendarKeywordConfig
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteRequest
import com.habitat.companion.v3.core.domain.calendar.ExamModuleDetection
import com.habitat.companion.v3.core.domain.calendar.ExternalCalendarEvent
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Wave 5 Calendar metadata (`habitat_calendar` DataStore).
 * Keeps `HabitatDatabase` frozen at `version = 6`.
 */
interface CalendarPreferencesStore {
    /** Strictly OFF (`false`) by default — even when Android grants `WRITE_CALENDAR`. */
    val writeEnabled: Flow<Boolean>
    val selectedCalendarIds: Flow<Set<Long>>
    val targetCalendarId: Flow<Long?>
    val keywordConfig: Flow<CalendarKeywordConfig>
    val importedExamModules: Flow<List<ExamModuleDetection>>
    val lastSyncEpochMs: Flow<Long?>
    val lastKnownExamWindowKey: Flow<String?>
    val emittedAutoPassWindowKeys: Flow<Set<String>>
    val localScheduledBlocks: Flow<List<CalendarWriteRequest>>

    /** In-memory synthetic Dev Lab state (never persisted into user DataStore). */
    val syntheticEvents: Flow<List<ExternalCalendarEvent>>
    val syntheticExams: Flow<List<ExamModuleDetection>>

    suspend fun setWriteEnabled(enabled: Boolean)
    suspend fun setSelectedCalendarIds(ids: Set<Long>)
    suspend fun setTargetCalendarId(calendarId: Long?)
    suspend fun setKeywordConfig(config: CalendarKeywordConfig)
    suspend fun setImportedExamModules(modules: List<ExamModuleDetection>)
    suspend fun recordSyncState(
        epochMs: Long,
        examWindowKey: String?,
        newAutoPassKeys: Set<String>
    )
    suspend fun saveLocalScheduledBlock(request: CalendarWriteRequest)
    suspend fun removeLocalScheduledBlock(habitatTaskKey: String)

    suspend fun enqueueSyntheticEvent(event: ExternalCalendarEvent)
    suspend fun enqueueSyntheticExams(modules: List<ExamModuleDetection>)
    suspend fun clearSyntheticCalendarState(): Int
}
