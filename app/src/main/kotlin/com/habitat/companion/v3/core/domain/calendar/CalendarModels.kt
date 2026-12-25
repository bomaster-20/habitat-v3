package com.habitat.companion.v3.core.domain.calendar

import com.habitat.companion.v3.core.domain.ai.KnownExamModule
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin domain contracts for Wave 5 Calendar integration.
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
@Serializable
enum class CalendarSyncPermissionState {
    READ_MISSING,
    READ_ONLY,
    READ_WRITE_DISABLED_BY_USER,
    READ_WRITE_READY
}

@Serializable
data class CalendarDescriptor(
    val calendarId: Long,
    val displayName: String,
    val accountName: String? = null,
    val isVisible: Boolean = true,
    val isWritable: Boolean = false,
    val isPrimary: Boolean = false,
    val colorArgb: Int? = null
)

@Serializable
data class ExternalCalendarEvent(
    val instanceKey: String,
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val description: String? = null,
    val location: String? = null,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isAllDay: Boolean = false,
    val isCancelledOrDeclined: Boolean = false,
    val sourceUid: String? = null,
    val habitatTaskKey: String? = null
)

@Serializable
enum class ExamSource {
    CALENDAR_EVENT,
    IMPORTED_FILE
}

@Serializable
data class ExamModuleDetection(
    val eventKey: String,
    val title: String,
    val moduleCode: String? = null,
    val examDateIso: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val source: ExamSource = ExamSource.CALENDAR_EVENT
)

@Serializable
data class ExamWindowSnapshot(
    val isExamWeekActive: Boolean = false,
    val activeWindowKey: String? = null,
    val windowStartDateIso: String? = null,
    val windowEndDateIso: String? = null,
    val upcomingExams: List<ExamModuleDetection> = emptyList(),
    val activeModuleCodes: Set<String> = emptySet(),
    val knownExamModules: List<KnownExamModule> = emptyList()
)

@Serializable
enum class AutoPassKind {
    MOVIE_OR_CINEMA,
    BOOKING_OR_EVENT,
    TRANSIT_TRAVEL
}

@Serializable
data class AutoPassWindow(
    val windowKey: String,
    val sourceEventKey: String,
    val title: String,
    val kind: AutoPassKind,
    val eventStartEpochMs: Long,
    val eventEndEpochMs: Long,
    val passStartEpochMs: Long,
    val passEndEpochMs: Long,
    val matchedKeyword: String,
    val isActiveNow: Boolean,
    val locationHint: String? = null
)

@Serializable
data class CalendarSyncSnapshot(
    val syncedAtEpochMs: Long = 0L,
    val permissionState: CalendarSyncPermissionState = CalendarSyncPermissionState.READ_MISSING,
    val calendars: List<CalendarDescriptor> = emptyList(),
    val events: List<ExternalCalendarEvent> = emptyList(),
    val examWindow: ExamWindowSnapshot = ExamWindowSnapshot(),
    val autoPassWindows: List<AutoPassWindow> = emptyList(),
    val activeAutoPass: AutoPassWindow? = null
)

@Serializable
data class CalendarWriteRequest(
    val title: String,
    val description: String? = null,
    val location: String? = null,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isAllDay: Boolean = false,
    val calendarId: Long? = null,
    val habitatTaskKey: String? = null,
    val timeZoneId: String? = null
)

sealed interface CalendarWriteResult {
    data class Created(val eventId: Long, val localBlockKey: String) : CalendarWriteResult
    data object SkippedWriteDisabled : CalendarWriteResult
    data object DeniedPermission : CalendarWriteResult
    data object NoWritableCalendar : CalendarWriteResult
    data class DuplicateSkipped(val existingEventId: Long) : CalendarWriteResult
    data class Failed(val reason: String) : CalendarWriteResult
}

@Serializable
data class CalendarKeywordConfig(
    val examKeywords: Set<String> = DEFAULT_EXAM_KEYWORDS,
    val autoPassKeywords: Set<String> = DEFAULT_AUTO_PASS_KEYWORDS,
    val negationKeywords: Set<String> = DEFAULT_NEGATION_KEYWORDS
) {
    companion object {
        val DEFAULT_EXAM_KEYWORDS: Set<String> = linkedSetOf(
            "exam",
            "midterm",
            "final",
            "osce",
            "viva",
            "practical",
            "quiz",
            "assessment",
            "test"
        )

        val DEFAULT_AUTO_PASS_KEYWORDS: Set<String> = linkedSetOf(
            "movie",
            "cinema",
            "imax",
            "vox",
            "premiere",
            "screening",
            "film",
            "booking",
            "reservation",
            "ticket",
            "flight",
            "train",
            "hotel",
            "concert",
            "theater",
            "theatre"
        )

        val DEFAULT_NEGATION_KEYWORDS: Set<String> = linkedSetOf(
            "cancelled",
            "canceled",
            "refunded",
            "declined",
            "reminder to book",
            "watch later"
        )
    }
}

@Serializable
data class ExamFileParseResult(
    val modules: List<ExamModuleDetection> = emptyList(),
    val skippedCount: Int = 0,
    val errorReason: String? = null
)
