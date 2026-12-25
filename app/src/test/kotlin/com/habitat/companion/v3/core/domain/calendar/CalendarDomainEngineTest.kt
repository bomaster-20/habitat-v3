package com.habitat.companion.v3.core.domain.calendar

import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CalendarDomainEngineTest {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")
    private val baseDate: LocalDate = LocalDate.of(2026, 12, 25)

    private fun epochAt(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(LocalTime.of(hour, minute)).atZone(cairoZone).toInstant().toEpochMilli()

    @Test
    fun deduplicateEvents_mergesTitleOverlapAndTaskKeyKeepingRichestWritableEntry() {
        val start = epochAt(baseDate, 14, 0)
        val end = epochAt(baseDate, 15, 0)

        val poorDup = ExternalCalendarEvent(
            instanceKey = "1_$start",
            eventId = 1L,
            calendarId = 10L,
            title = "Neuroanatomy Lecture",
            startEpochMs = start,
            endEpochMs = end
        )
        val richPreferred = ExternalCalendarEvent(
            instanceKey = "2_${start + 120_000L}",
            eventId = 2L,
            calendarId = 20L,
            title = "  neuroanatomy   lecture ",
            description = "Hall B slides",
            location = "Kasr Al-Ainy",
            startEpochMs = start + 120_000L, // within ±5m
            endEpochMs = end + 120_000L
        )
        val cancelledCopy = ExternalCalendarEvent(
            instanceKey = "3_$start",
            eventId = 3L,
            calendarId = 20L,
            title = "Neuroanatomy Lecture",
            description = "Old cancelled slot",
            startEpochMs = start,
            endEpochMs = end,
            isCancelledOrDeclined = true
        )
        val taskTaggedA = ExternalCalendarEvent(
            instanceKey = "4_$start",
            eventId = 4L,
            calendarId = 10L,
            title = "Study Block",
            startEpochMs = epochAt(baseDate, 18, 0),
            endEpochMs = epochAt(baseDate, 19, 0),
            habitatTaskKey = "remote:99"
        )
        val taskTaggedB = ExternalCalendarEvent(
            instanceKey = "5_$start",
            eventId = 5L,
            calendarId = 20L,
            title = "Study Block (Renamed)",
            description = "Notes [habitat:task=remote:99]",
            startEpochMs = epochAt(baseDate, 18, 30),
            endEpochMs = epochAt(baseDate, 19, 30)
        )

        val deduped = CalendarDomainEngine.deduplicateEvents(
            events = listOf(poorDup, richPreferred, cancelledCopy, taskTaggedA, taskTaggedB),
            targetCalendarId = 20L
        )

        assertEquals(2, deduped.size)
        assertEquals(2L, deduped[0].eventId)
        assertEquals(5L, deduped[1].eventId)
    }

    @Test
    fun detectExamWindow_findsKeywordsAndModuleCodesIgnoresCancelledAndMapsKnownModules() {
        val neuEvent = ExternalCalendarEvent(
            instanceKey = "e1",
            eventId = 10L,
            calendarId = 1L,
            title = "NEU205 Midterm",
            startEpochMs = epochAt(baseDate.plusDays(3), 9, 0),
            endEpochMs = epochAt(baseDate.plusDays(3), 11, 0)
        )
        val cancelledExam = ExternalCalendarEvent(
            instanceKey = "e2",
            eventId = 11L,
            calendarId = 1L,
            title = "PAT210 Final Exam",
            startEpochMs = epochAt(baseDate.plusDays(1), 9, 0),
            endEpochMs = epochAt(baseDate.plusDays(1), 11, 0),
            isCancelledOrDeclined = true
        )
        val futureImported = ExamModuleDetection(
            eventKey = "ics:pat210",
            title = "PAT-210 Practical OSCE",
            moduleCode = "PAT210",
            examDateIso = baseDate.plusDays(12).toString(),
            startEpochMs = epochAt(baseDate.plusDays(12), 10, 0),
            endEpochMs = epochAt(baseDate.plusDays(12), 12, 0),
            source = ExamSource.IMPORTED_FILE
        )
        val regularLecture = ExternalCalendarEvent(
            instanceKey = "e3",
            eventId = 12L,
            calendarId = 1L,
            title = "Weekly Physiology Seminar",
            startEpochMs = epochAt(baseDate.plusDays(2), 12, 0),
            endEpochMs = epochAt(baseDate.plusDays(2), 13, 0)
        )

        val window = CalendarDomainEngine.detectExamWindow(
            events = listOf(neuEvent, cancelledExam, regularLecture),
            importedExams = listOf(futureImported),
            currentLocalDate = baseDate,
            zoneId = cairoZone
        )

        assertTrue(window.isExamWeekActive)
        assertNotNull(window.activeWindowKey)
        assertEquals(baseDate.plusDays(3).toString(), window.windowStartDateIso)
        assertEquals(setOf("NEU205"), window.activeModuleCodes)
        assertEquals(2, window.upcomingExams.size)
        assertEquals(2, window.knownExamModules.size)
        assertEquals(1, window.knownExamModules[0].actIndex)
        assertTrue(window.knownExamModules[0].name.contains("NEU205"))
        assertEquals(baseDate.plusDays(12).toString(), window.knownExamModules[1].examDateIso)
    }

    @Test
    fun detectAutoPassWindows_appliesExactPaddingFiltersUnsafeEventsAndSupportsCustomKeywords() {
        val movieStart = epochAt(baseDate, 20, 0)
        val movieEnd = epochAt(baseDate, 22, 0)
        val nowInsidePadding = movieStart - 45 * 60_000L

        val validMovie = ExternalCalendarEvent(
            instanceKey = "m1",
            eventId = 100L,
            calendarId = 1L,
            title = "Dune Screening",
            location = "VOX Cinemas",
            startEpochMs = movieStart,
            endEpochMs = movieEnd
        )
        val allDayPlaceholder = validMovie.copy(
            instanceKey = "m2",
            eventId = 101L,
            title = "Movie Day Festival",
            isAllDay = true
        )
        val cancelledBooking = validMovie.copy(
            instanceKey = "m3",
            eventId = 102L,
            title = "Cancelled Cinema Ticket"
        )
        val overlyLongMovie = validMovie.copy(
            instanceKey = "m4",
            eventId = 103L,
            title = "Movie Marathon",
            endEpochMs = movieStart + 8 * 3_600_000L // > 6h standard cap
        )
        val customVenueEvent = ExternalCalendarEvent(
            instanceKey = "m5",
            eventId = 104L,
            calendarId = 1L,
            title = "Night Out at Zawya",
            startEpochMs = epochAt(baseDate.plusDays(1), 19, 0),
            endEpochMs = epochAt(baseDate.plusDays(1), 21, 0)
        )

        val customConfig = CalendarKeywordConfig(
            autoPassKeywords = CalendarKeywordConfig.DEFAULT_AUTO_PASS_KEYWORDS + "zawya"
        )

        val windows = CalendarDomainEngine.detectAutoPassWindows(
            events = listOf(validMovie, allDayPlaceholder, cancelledBooking, overlyLongMovie, customVenueEvent),
            nowEpochMs = nowInsidePadding,
            keywordConfig = customConfig
        )

        assertEquals(2, windows.size)
        val dune = windows[0]
        assertEquals(AutoPassKind.MOVIE_OR_CINEMA, dune.kind)
        assertEquals(movieStart - 3_600_000L, dune.passStartEpochMs)
        assertEquals(movieEnd + 3_600_000L, dune.passEndEpochMs)
        assertTrue(dune.isActiveNow)

        val zawya = windows[1]
        assertEquals("zawya", zawya.matchedKeyword)
        assertFalse(zawya.isActiveNow)
    }

    @Test
    fun planEventFromTask_consumesWave4HintsClampsDurationAndEmbedsIdempotencyTag() {
        val task = NormalizedHabitatTask(
            taskKey = "remote:42",
            title = "Solve 20 renal MCQs",
            notes = "Focus on nephron transport",
            dueDateIso = "2026-12-27",
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            proofContextTag = "renal physiology",
            calendarStartIsoHint = "2026-12-27T16:30:00",
            calendarDurationMinutes = 5 // should clamp to 15
        )

        val request = CalendarDomainEngine.planEventFromTask(
            task = task,
            zoneId = cairoZone,
            fallbackDate = baseDate,
            targetCalendarId = 7L
        )

        assertEquals("Solve 20 renal MCQs", request.title)
        assertEquals(7L, request.calendarId)
        assertEquals("remote:42", request.habitatTaskKey)
        assertEquals(15 * 60_000L, request.endEpochMs - request.startEpochMs)
        assertTrue(request.description!!.contains("[habitat:task=remote:42]"))
        assertTrue(request.description!!.contains("Study proof: renal physiology"))

        val oversized = task.copy(calendarDurationMinutes = 600, calendarStartIsoHint = null)
        val clampedReq = CalendarDomainEngine.planEventFromTask(oversized, cairoZone, baseDate)
        assertEquals(240 * 60_000L, clampedReq.endEpochMs - clampedReq.startEpochMs)
    }

    @Test
    fun diffHelpers_preventDuplicateExamAndAutoPassBusEvents() {
        val exam = ExamWindowSnapshot(isExamWeekActive = true, activeWindowKey = "exam_2026-12-28_abc")
        assertTrue(CalendarDomainEngine.examWindowChanged(null, exam))
        assertFalse(CalendarDomainEngine.examWindowChanged("exam_2026-12-28_abc", exam))

        val win = AutoPassWindow(
            windowKey = "ap_1234",
            sourceEventKey = "e1",
            title = "Movie",
            kind = AutoPassKind.MOVIE_OR_CINEMA,
            eventStartEpochMs = 1_000L,
            eventEndEpochMs = 5_000L,
            passStartEpochMs = 0L,
            passEndEpochMs = 6_000L,
            matchedKeyword = "movie",
            isActiveNow = true
        )
        assertEquals(listOf(win), CalendarDomainEngine.newAutoPassWindowKeys(emptySet(), listOf(win)))
        assertTrue(CalendarDomainEngine.newAutoPassWindowKeys(setOf("ap_1234"), listOf(win)).isEmpty())
    }
}
