package com.habitat.companion.v3.core.domain.calendar

import com.habitat.companion.v3.core.domain.ai.KnownExamModule
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Pure-Kotlin Calendar reconciliation, deduplication, exam-module detection,
 * `-1h/+1h` Movie/Booking Auto-Pass windowing, and Task->Calendar time-block planner.
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
object CalendarDomainEngine {

    const val AUTO_PASS_PADDING_MS: Long = 3_600_000L // 60 minutes before and after
    const val DEDUP_TOLERANCE_MS: Long = 5 * 60_000L // ±5 minutes
    const val DEFAULT_EXAM_LOOKAHEAD_DAYS: Int = 7
    const val MAX_STANDARD_AUTO_PASS_EVENT_MS: Long = 6 * 3_600_000L // 6 hours
    const val MAX_TRANSIT_AUTO_PASS_EVENT_MS: Long = 16 * 3_600_000L // 16 hours
    const val MIN_TASK_BLOCK_MINUTES: Int = 15
    const val MAX_TASK_BLOCK_MINUTES: Int = 240
    const val DEFAULT_TASK_BLOCK_MINUTES: Int = 45

    private val moduleCodeRegex = Regex("""\b([A-Z]{2,5})\s?-?(\d{3})\b""")
    private val habitatTaskTagRegex = Regex("""\[habitat:task=([^\]]+)\]""")
    private val multiWhitespaceRegex = Regex("""\s+""")

    private val movieKeywords: Set<String> = setOf(
        "movie", "cinema", "imax", "vox", "premiere", "screening", "film"
    )
    private val transitKeywords: Set<String> = setOf(
        "flight", "train", "hotel"
    )

    fun extractHabitatTaskKey(description: String?): String? {
        if (description.isNullOrBlank()) return null
        return habitatTaskTagRegex.find(description)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun formatHabitatTaskTag(taskKey: String): String = "[habitat:task=${taskKey.trim()}]"

    fun normalizeTitle(raw: String): String =
        raw.trim().lowercase().replace(multiWhitespaceRegex, " ")

    fun extractModuleCode(text: String): String? {
        val match = moduleCodeRegex.find(text.uppercase()) ?: return null
        return "${match.groupValues[1]}${match.groupValues[2]}"
    }

    /**
     * Merges overlapping/duplicate events across synced calendars while keeping the
     * richest, non-declined, and target-calendar-preferred entry.
     */
    fun deduplicateEvents(
        events: List<ExternalCalendarEvent>,
        targetCalendarId: Long? = null
    ): List<ExternalCalendarEvent> {
        if (events.size <= 1) return events.sortedBy { it.startEpochMs }

        val sorted = events.sortedWith(
            compareBy<ExternalCalendarEvent> { it.startEpochMs }
                .thenBy { it.endEpochMs }
                .thenBy { it.eventId }
        )
        val merged = mutableListOf<ExternalCalendarEvent>()

        for (candidate in sorted) {
            val matchIndex = merged.indexOfFirst { existing -> isDuplicate(existing, candidate) }
            if (matchIndex < 0) {
                merged += candidate
            } else {
                val existing = merged[matchIndex]
                if (candidateScore(candidate, targetCalendarId) > candidateScore(existing, targetCalendarId)) {
                    merged[matchIndex] = candidate
                }
            }
        }
        return merged.sortedBy { it.startEpochMs }
    }

    private fun isDuplicate(a: ExternalCalendarEvent, b: ExternalCalendarEvent): Boolean {
        val taskA = a.habitatTaskKey ?: extractHabitatTaskKey(a.description)
        val taskB = b.habitatTaskKey ?: extractHabitatTaskKey(b.description)
        if (!taskA.isNullOrBlank() && taskA == taskB) return true
        if (!a.sourceUid.isNullOrBlank() && a.sourceUid == b.sourceUid &&
            abs(a.startEpochMs - b.startEpochMs) <= DEDUP_TOLERANCE_MS
        ) {
            return true
        }
        return normalizeTitle(a.title) == normalizeTitle(b.title) &&
            abs(a.startEpochMs - b.startEpochMs) <= DEDUP_TOLERANCE_MS &&
            abs(a.endEpochMs - b.endEpochMs) <= DEDUP_TOLERANCE_MS
    }

    private fun candidateScore(event: ExternalCalendarEvent, targetCalendarId: Long?): Int {
        var score = 0
        if (!event.isCancelledOrDeclined) score += 100
        if (targetCalendarId != null && event.calendarId == targetCalendarId) score += 20
        if (!event.description.isNullOrBlank()) score += 10
        if (!event.location.isNullOrBlank()) score += 5
        if (!event.habitatTaskKey.isNullOrBlank()) score += 4
        if (!event.sourceUid.isNullOrBlank()) score += 2
        return score
    }

    /**
     * Combines synced Calendar events with imported exam schedule items to determine
     * active exam-week lockdown state and extract `KnownExamModule` entries for Wave 3.
     */
    fun detectExamWindow(
        events: List<ExternalCalendarEvent>,
        importedExams: List<ExamModuleDetection> = emptyList(),
        currentLocalDate: LocalDate,
        zoneId: ZoneId,
        keywordConfig: CalendarKeywordConfig = CalendarKeywordConfig(),
        examWeekLookaheadDays: Int = DEFAULT_EXAM_LOOKAHEAD_DAYS
    ): ExamWindowSnapshot {
        val lookahead = examWeekLookaheadDays.coerceIn(0, 30)
        val windowEnd = currentLocalDate.plusDays(lookahead.toLong())
        val detections = mutableListOf<ExamModuleDetection>()

        for (event in events) {
            if (event.isCancelledOrDeclined) continue
            if (containsAnyKeyword(event.title, keywordConfig.negationKeywords)) continue
            val matchedKeyword = findMatchingKeyword(event.title, keywordConfig.examKeywords)
            val moduleCode = extractModuleCode("${event.title} ${event.description.orEmpty()}")
            val hasModuleWithExamContext = moduleCode != null &&
                findMatchingKeyword("${event.title} ${event.description.orEmpty()}", keywordConfig.examKeywords) != null
            if (matchedKeyword == null && !hasModuleWithExamContext) continue

            val examDate = Instant.ofEpochMilli(event.startEpochMs).atZone(zoneId).toLocalDate()
            detections += ExamModuleDetection(
                eventKey = event.instanceKey,
                title = event.title.trim(),
                moduleCode = moduleCode,
                examDateIso = examDate.toString(),
                startEpochMs = event.startEpochMs,
                endEpochMs = event.endEpochMs,
                source = ExamSource.CALENDAR_EVENT
            )
        }

        // Add imported exams without duplicating matching title + date.
        val existingSignatures = detections.map {
            "${normalizeTitle(it.title)}|${it.examDateIso}"
        }.toMutableSet()
        for (imported in importedExams) {
            val sig = "${normalizeTitle(imported.title)}|${imported.examDateIso}"
            if (existingSignatures.add(sig)) {
                detections += imported
            }
        }

        val upcoming = detections
            .filter { det ->
                val date = runCatching { LocalDate.parse(det.examDateIso) }.getOrNull() ?: return@filter false
                !date.isBefore(currentLocalDate)
            }
            .sortedWith(compareBy<ExamModuleDetection> { it.examDateIso }.thenBy { it.startEpochMs })

        val inWindow = upcoming.filter { det ->
            val date = runCatching { LocalDate.parse(det.examDateIso) }.getOrNull() ?: return@filter false
            !date.isAfter(windowEnd)
        }

        val isExamWeekActive = inWindow.isNotEmpty()
        val windowStartIso = inWindow.minOfOrNull { it.examDateIso }
        val windowEndIso = inWindow.maxOfOrNull { it.examDateIso }
        val activeCodes = inWindow.mapNotNull { it.moduleCode }.toSortedSet()
        val windowKey = if (isExamWeekActive) {
            val digest = sha256Short(
                inWindow.joinToString("|") { "${it.examDateIso}:${normalizeTitle(it.title)}:${it.moduleCode.orEmpty()}" }
            )
            "exam_${windowStartIso}_$digest"
        } else {
            null
        }

        val knownModules = upcoming
            .distinctBy { "${it.moduleCode ?: normalizeTitle(it.title)}|${it.examDateIso}" }
            .mapIndexed { idx, det ->
                val displayName = det.moduleCode?.let { code ->
                    if (det.title.contains(code, ignoreCase = true)) det.title else "$code — ${det.title}"
                } ?: det.title
                KnownExamModule(
                    name = displayName,
                    examDateIso = det.examDateIso,
                    actIndex = idx + 1
                )
            }

        return ExamWindowSnapshot(
            isExamWeekActive = isExamWeekActive,
            activeWindowKey = windowKey,
            windowStartDateIso = windowStartIso,
            windowEndDateIso = windowEndIso,
            upcomingExams = upcoming,
            activeModuleCodes = activeCodes,
            knownExamModules = knownModules
        )
    }

    /**
     * Detects local Calendar movie/booking/transit events and expands safe `-1h / +1h`
     * Auto-Pass windows. Strictly rejects all-day, cancelled/declined, negated, and overly long events.
     */
    fun detectAutoPassWindows(
        events: List<ExternalCalendarEvent>,
        nowEpochMs: Long,
        keywordConfig: CalendarKeywordConfig = CalendarKeywordConfig()
    ): List<AutoPassWindow> {
        val windows = mutableListOf<AutoPassWindow>()

        for (event in events) {
            if (event.isAllDay || event.isCancelledOrDeclined) continue
            if (event.endEpochMs <= event.startEpochMs) continue
            if (containsAnyKeyword(event.title, keywordConfig.negationKeywords)) continue

            val matched = findMatchingKeyword(event.title, keywordConfig.autoPassKeywords)
                ?: run {
                    val boundedContext = listOfNotNull(
                        event.location?.take(120),
                        event.description?.take(200)
                    ).joinToString(" ")
                    if (containsAnyKeyword(boundedContext, keywordConfig.negationKeywords)) {
                        null
                    } else {
                        findMatchingKeyword(boundedContext, keywordConfig.autoPassKeywords)
                    }
                }
                ?: continue

            val kind = classifyAutoPassKind(matched)
            val durationMs = event.endEpochMs - event.startEpochMs
            val maxAllowedMs = if (kind == AutoPassKind.TRANSIT_TRAVEL) {
                MAX_TRANSIT_AUTO_PASS_EVENT_MS
            } else {
                MAX_STANDARD_AUTO_PASS_EVENT_MS
            }
            if (durationMs > maxAllowedMs) continue

            val passStart = event.startEpochMs - AUTO_PASS_PADDING_MS
            val passEnd = event.endEpochMs + AUTO_PASS_PADDING_MS
            val key = "ap_${sha256Short("${normalizeTitle(event.title)}|${event.startEpochMs}|${event.endEpochMs}|${kind.name}")}"

            windows += AutoPassWindow(
                windowKey = key,
                sourceEventKey = event.instanceKey,
                title = event.title.trim(),
                kind = kind,
                eventStartEpochMs = event.startEpochMs,
                eventEndEpochMs = event.endEpochMs,
                passStartEpochMs = passStart,
                passEndEpochMs = passEnd,
                matchedKeyword = matched,
                isActiveNow = nowEpochMs in passStart..passEnd,
                locationHint = event.location?.trim()?.takeIf { it.isNotEmpty() }
            )
        }

        return windows.sortedBy { it.passStartEpochMs }
    }

    /**
     * Converts Wave 4's [NormalizedHabitatTask] into a clean Calendar time-block request
     * carrying `[habitat:task=<taskKey>]` for exact idempotency dedup.
     */
    fun planEventFromTask(
        task: NormalizedHabitatTask,
        zoneId: ZoneId,
        fallbackDate: LocalDate,
        targetCalendarId: Long? = null
    ): CalendarWriteRequest {
        val rawDuration = task.calendarDurationMinutes
            ?: task.estimatedMinutes
            ?: DEFAULT_TASK_BLOCK_MINUTES
        val durationMinutes = rawDuration.coerceIn(MIN_TASK_BLOCK_MINUTES, MAX_TASK_BLOCK_MINUTES)

        val startInstant = parseStartHint(task.calendarStartIsoHint, task.dueDateIso, fallbackDate, zoneId)
        val startMs = startInstant.toEpochMilli()
        val endMs = startMs + durationMinutes * 60_000L

        val tag = formatHabitatTaskTag(task.taskKey)
        val descriptionParts = buildList {
            if (!task.notes.isNullOrBlank()) add(task.notes.trim())
            if (!task.proofContextTag.isNullOrBlank()) add("Study proof: ${task.proofContextTag.trim()}")
            add(tag)
        }

        return CalendarWriteRequest(
            title = task.title.trim(),
            description = descriptionParts.joinToString("\n"),
            startEpochMs = startMs,
            endEpochMs = endMs,
            isAllDay = false,
            calendarId = targetCalendarId,
            habitatTaskKey = task.taskKey,
            timeZoneId = zoneId.id
        )
    }

    fun isWriteRequestDuplicate(
        request: CalendarWriteRequest,
        existingEvents: List<ExternalCalendarEvent>
    ): ExternalCalendarEvent? {
        val reqTaskKey = request.habitatTaskKey ?: extractHabitatTaskKey(request.description)
        val reqTitle = normalizeTitle(request.title)
        return existingEvents.firstOrNull { existing ->
            val existingTaskKey = existing.habitatTaskKey ?: extractHabitatTaskKey(existing.description)
            if (!reqTaskKey.isNullOrBlank() && reqTaskKey == existingTaskKey) return@firstOrNull true
            normalizeTitle(existing.title) == reqTitle &&
                abs(existing.startEpochMs - request.startEpochMs) <= DEDUP_TOLERANCE_MS
        }
    }

    fun examWindowChanged(previousKey: String?, current: ExamWindowSnapshot): Boolean =
        previousKey != current.activeWindowKey

    fun newAutoPassWindowKeys(
        previouslyEmittedKeys: Set<String>,
        currentWindows: List<AutoPassWindow>
    ): List<AutoPassWindow> = currentWindows.filter { it.windowKey !in previouslyEmittedKeys }

    fun buildSyncSnapshot(
        rawEvents: List<ExternalCalendarEvent>,
        importedExams: List<ExamModuleDetection>,
        calendars: List<CalendarDescriptor>,
        permissionState: CalendarSyncPermissionState,
        nowEpochMs: Long,
        zoneId: ZoneId,
        targetCalendarId: Long? = null,
        keywordConfig: CalendarKeywordConfig = CalendarKeywordConfig(),
        examWeekLookaheadDays: Int = DEFAULT_EXAM_LOOKAHEAD_DAYS
    ): CalendarSyncSnapshot {
        val deduped = deduplicateEvents(rawEvents, targetCalendarId)
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val examWindow = detectExamWindow(
            events = deduped,
            importedExams = importedExams,
            currentLocalDate = today,
            zoneId = zoneId,
            keywordConfig = keywordConfig,
            examWeekLookaheadDays = examWeekLookaheadDays
        )
        val autoPassWindows = detectAutoPassWindows(
            events = deduped,
            nowEpochMs = nowEpochMs,
            keywordConfig = keywordConfig
        )
        return CalendarSyncSnapshot(
            syncedAtEpochMs = nowEpochMs,
            permissionState = permissionState,
            calendars = calendars,
            events = deduped,
            examWindow = examWindow,
            autoPassWindows = autoPassWindows,
            activeAutoPass = autoPassWindows.firstOrNull { it.isActiveNow }
        )
    }

    private fun parseStartHint(
        startIsoHint: String?,
        dueDateIso: String?,
        fallbackDate: LocalDate,
        zoneId: ZoneId
    ): Instant {
        val hint = startIsoHint?.trim().orEmpty()
        if (hint.isNotEmpty()) {
            runCatching { Instant.parse(hint) }.getOrNull()?.let { return it }
            runCatching { OffsetDateTime.parse(hint).toInstant() }.getOrNull()?.let { return it }
            runCatching { LocalDateTime.parse(hint).atZone(zoneId).toInstant() }.getOrNull()?.let { return it }
            runCatching { LocalDate.parse(hint.take(10)).atTime(LocalTime.of(9, 0)).atZone(zoneId).toInstant() }
                .getOrNull()?.let { return it }
        }
        val date = dueDateIso?.trim()?.let {
            runCatching { LocalDate.parse(it.take(10)) }.getOrNull()
        } ?: fallbackDate
        return date.atTime(LocalTime.of(9, 0)).atZone(zoneId).toInstant()
    }

    private fun classifyAutoPassKind(matchedKeyword: String): AutoPassKind {
        val lower = matchedKeyword.lowercase()
        return when {
            lower in movieKeywords -> AutoPassKind.MOVIE_OR_CINEMA
            lower in transitKeywords -> AutoPassKind.TRANSIT_TRAVEL
            else -> AutoPassKind.BOOKING_OR_EVENT
        }
    }

    private fun findMatchingKeyword(text: String, keywords: Set<String>): String? {
        if (text.isBlank() || keywords.isEmpty()) return null
        val lower = text.lowercase()
        return keywords.firstOrNull { kw ->
            val clean = kw.trim().lowercase()
            if (clean.isEmpty()) return@firstOrNull false
            val regex = Regex("""\b${Regex.escape(clean)}\b""")
            regex.containsMatchIn(lower)
        }?.trim()?.lowercase()
    }

    private fun containsAnyKeyword(text: String, keywords: Set<String>): Boolean =
        findMatchingKeyword(text, keywords) != null

    internal fun sha256Short(canonical: String, hexChars: Int = 16): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(hexChars)
    }
}
