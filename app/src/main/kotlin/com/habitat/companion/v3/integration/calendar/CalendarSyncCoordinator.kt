package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.calendar.CalendarDomainEngine
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncSnapshot
import com.habitat.companion.v3.core.domain.calendar.ExamScheduleFileParser
import com.habitat.companion.v3.core.domain.calendar.ExternalCalendarEvent
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

/**
 * Thin coordinator helper isolating Wave 5 Calendar bus-emission dedup and Dev Lab
 * simulations so `HabitatSpokeCoordinator` and `HabitatDevLabController` stay concise.
 */
class CalendarSyncCoordinator(
    private val calendarGateway: CalendarGateway,
    private val preferencesStore: CalendarPreferencesStore,
    private val eventBus: HabitatEventBus
) {
    suspend fun syncAndEmitEvents(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): CalendarSyncSnapshot {
        val snapshot = calendarGateway.syncSnapshot(nowEpochMs, zoneId)
        eventBus.tryEmit(
            HabitatEvent.CalendarEventsSynced(
                eventCount = snapshot.events.size,
                timestampEpochMs = nowEpochMs
            )
        )

        val prevExamKey = preferencesStore.lastKnownExamWindowKey.first()
        if (CalendarDomainEngine.examWindowChanged(prevExamKey, snapshot.examWindow)) {
            val label = snapshot.examWindow.activeModuleCodes
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?: snapshot.examWindow.upcomingExams.firstOrNull()?.title
            eventBus.tryEmit(
                HabitatEvent.ExamWindowChanged(
                    active = snapshot.examWindow.isExamWeekActive,
                    label = label,
                    timestampEpochMs = nowEpochMs
                )
            )
        }

        val prevAutoPassKeys = preferencesStore.emittedAutoPassWindowKeys.first()
        val newlyDetected = CalendarDomainEngine.newAutoPassWindowKeys(
            previouslyEmittedKeys = prevAutoPassKeys,
            currentWindows = snapshot.autoPassWindows
        )
        newlyDetected.forEach { window ->
            eventBus.tryEmit(
                HabitatEvent.MovieWindowDetected(
                    title = window.title,
                    startEpochMs = window.passStartEpochMs,
                    endEpochMs = window.passEndEpochMs,
                    timestampEpochMs = nowEpochMs
                )
            )
        }

        preferencesStore.recordSyncState(
            epochMs = nowEpochMs,
            examWindowKey = snapshot.examWindow.activeWindowKey,
            newAutoPassKeys = newlyDetected.map { it.windowKey }.toSet()
        )
        return snapshot
    }

    suspend fun simulateMovieAutoPass(
        title: String,
        offsetMinutes: Int,
        nowEpochMs: Long
    ): DevLabActionResult {
        val startMs = nowEpochMs + offsetMinutes * 60_000L
        val endMs = startMs + 120 * 60_000L
        val event = ExternalCalendarEvent(
            instanceKey = "devlab_movie_$nowEpochMs",
            eventId = -900_001L,
            calendarId = -1L,
            title = title,
            location = "VOX Cinemas",
            startEpochMs = startMs,
            endEpochMs = endMs
        )
        preferencesStore.enqueueSyntheticEvent(event)
        val windows = CalendarDomainEngine.detectAutoPassWindows(
            events = listOf(event),
            nowEpochMs = nowEpochMs,
            keywordConfig = preferencesStore.keywordConfig.first()
        )
        val win = windows.firstOrNull()
        if (win != null) {
            eventBus.tryEmit(
                HabitatEvent.MovieWindowDetected(
                    title = win.title,
                    startEpochMs = win.passStartEpochMs,
                    endEpochMs = win.passEndEpochMs,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
        return DevLabActionResult.Success(
            summary = "Simulated Movie Auto-Pass '${win?.title ?: title}' (activeNow=${win?.isActiveNow == true})",
            details = mapOf(
                "windowKey" to win?.windowKey.orEmpty(),
                "passStartEpochMs" to (win?.passStartEpochMs?.toString().orEmpty()),
                "passEndEpochMs" to (win?.passEndEpochMs?.toString().orEmpty()),
                "isActiveNow" to (win?.isActiveNow?.toString().orEmpty())
            )
        )
    }

    suspend fun simulateExamWindowImport(
        sampleContent: String,
        fileName: String,
        zoneId: ZoneId,
        currentLocalDate: LocalDate
    ): DevLabActionResult {
        val parsed = ExamScheduleFileParser.parse(sampleContent, fileName, zoneId)
        if (parsed.modules.isNotEmpty()) {
            preferencesStore.enqueueSyntheticExams(parsed.modules)
        }
        val window = CalendarDomainEngine.detectExamWindow(
            events = emptyList(),
            importedExams = parsed.modules,
            currentLocalDate = currentLocalDate,
            zoneId = zoneId
        )
        return DevLabActionResult.Success(
            summary = "Parsed ${parsed.modules.size} exam(s), examWeekActive=${window.isExamWeekActive}",
            details = mapOf(
                "parsedCount" to parsed.modules.size.toString(),
                "skippedCount" to parsed.skippedCount.toString(),
                "isExamWeekActive" to window.isExamWeekActive.toString(),
                "moduleCodes" to window.activeModuleCodes.joinToString(",")
            )
        )
    }

    suspend fun simulateTaskBlockWrite(
        taskTitle: String,
        zoneId: ZoneId,
        nowEpochMs: Long
    ): DevLabActionResult {
        val task = NormalizedHabitatTask(
            taskKey = "devlab_cal_task_$nowEpochMs",
            title = taskTitle,
            dueDateIso = LocalDate.now(zoneId).toString(),
            calendarDurationMinutes = 60,
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE
        )
        val result = calendarGateway.scheduleTaskBlock(task, zoneId, nowEpochMs)
        return DevLabActionResult.Success(
            summary = "Simulated task block '$taskTitle' -> ${result::class.simpleName}",
            details = mapOf(
                "taskKey" to task.taskKey,
                "resultType" to result::class.simpleName.orEmpty()
            )
        )
    }
}
