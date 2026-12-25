package com.habitat.companion.v3.core.domain.calendar

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Pure-JVM parser for user-imported exam schedules (`.ics`, `.csv`, `.json`).
 * Never throws on malformed input and caps total parsed items to [MAX_PARSED_EXAMS].
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
object ExamScheduleFileParser {

    const val MAX_PARSED_EXAMS: Int = 100
    private const val DEFAULT_EXAM_DURATION_MS: Long = 2 * 3_600_000L

    private val basicDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val basicDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(
        rawContent: String,
        fileName: String?,
        zoneId: ZoneId
    ): ExamFileParseResult {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return ExamFileParseResult(errorReason = "Exam schedule file is empty.")
        }

        val lowerName = fileName?.trim()?.lowercase().orEmpty()
        return try {
            when {
                lowerName.endsWith(".ics") || trimmed.startsWith("BEGIN:VCALENDAR", ignoreCase = true) ->
                    parseIcs(trimmed, zoneId)
                lowerName.endsWith(".json") || trimmed.startsWith("[") ->
                    parseJson(trimmed, zoneId)
                lowerName.endsWith(".csv") || looksLikeCsv(trimmed) ->
                    parseCsv(trimmed, zoneId)
                else -> ExamFileParseResult(
                    errorReason = "Unsupported exam schedule format. Use .ics, .csv, or .json."
                )
            }
        } catch (ex: Exception) {
            ExamFileParseResult(errorReason = ex.message ?: "Unable to parse exam schedule file.")
        }
    }

    private fun parseIcs(content: String, zoneId: ZoneId): ExamFileParseResult {
        val unfolded = unfoldIcsLines(content)
        val modules = mutableListOf<ExamModuleDetection>()
        var skipped = 0

        var inEvent = false
        var summary: String? = null
        var description: String? = null
        var uid: String? = null
        var dtStartRaw: String? = null
        var dtEndRaw: String? = null
        var status: String? = null

        fun flushEvent() {
            val title = summary?.trim().orEmpty()
            val startRaw = dtStartRaw?.trim().orEmpty()
            if (status.equals("CANCELLED", ignoreCase = true) || title.isEmpty() || startRaw.isEmpty()) {
                skipped++
                return
            }
            val parsedStart = parseIcsDateTime(startRaw, zoneId)
            if (parsedStart == null) {
                skipped++
                return
            }
            val endMs = dtEndRaw?.let { parseIcsDateTime(it, zoneId)?.second }
                ?.takeIf { it > parsedStart.second }
                ?: (parsedStart.second + DEFAULT_EXAM_DURATION_MS)
            val moduleCode = CalendarDomainEngine.extractModuleCode("$title ${description.orEmpty()}")
            val key = uid?.takeIf { it.isNotBlank() }?.let { "ics:$it" }
                ?: "ics:${CalendarDomainEngine.sha256Short("$title|${parsedStart.first}|${parsedStart.second}")}"

            if (modules.size < MAX_PARSED_EXAMS) {
                modules += ExamModuleDetection(
                    eventKey = key,
                    title = title,
                    moduleCode = moduleCode,
                    examDateIso = parsedStart.first.toString(),
                    startEpochMs = parsedStart.second,
                    endEpochMs = endMs,
                    source = ExamSource.IMPORTED_FILE
                )
            } else {
                skipped++
            }
        }

        for (line in unfolded) {
            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    summary = null
                    description = null
                    uid = null
                    dtStartRaw = null
                    dtEndRaw = null
                    status = null
                }
                line.equals("END:VEVENT", ignoreCase = true) -> {
                    if (inEvent) flushEvent()
                    inEvent = false
                }
                inEvent -> {
                    val colon = line.indexOf(':')
                    if (colon <= 0) continue
                    val propKey = line.substring(0, colon).uppercase()
                    val propVal = line.substring(colon + 1)
                        .replace("\\n", " ")
                        .replace("\\,", ",")
                        .replace("\\;", ";")
                        .trim()
                    when {
                        propKey == "SUMMARY" -> summary = propVal
                        propKey == "DESCRIPTION" -> description = propVal
                        propKey == "UID" -> uid = propVal
                        propKey == "STATUS" -> status = propVal
                        propKey == "DTSTART" || propKey.startsWith("DTSTART;") -> dtStartRaw = propVal
                        propKey == "DTEND" || propKey.startsWith("DTEND;") -> dtEndRaw = propVal
                    }
                }
            }
        }

        return ExamFileParseResult(modules = modules, skippedCount = skipped)
    }

    private fun unfoldIcsLines(content: String): List<String> {
        val rawLines = content.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val unfolded = mutableListOf<String>()
        for (line in rawLines) {
            if ((line.startsWith(' ') || line.startsWith('\t')) && unfolded.isNotEmpty()) {
                unfolded[unfolded.lastIndex] = unfolded.last() + line.substring(1)
            } else {
                unfolded += line
            }
        }
        return unfolded
    }

    private fun parseIcsDateTime(raw: String, zoneId: ZoneId): Pair<LocalDate, Long>? {
        val value = raw.trim()
        // DATE-only yyyyMMdd
        if (value.length == 8 && value.all { it.isDigit() }) {
            val date = runCatching { LocalDate.parse(value, basicDateFormatter) }.getOrNull() ?: return null
            val ms = date.atTime(LocalTime.of(9, 0)).atZone(zoneId).toInstant().toEpochMilli()
            return date to ms
        }
        // UTC yyyyMMddTHHmmssZ
        if (value.endsWith("Z", ignoreCase = true) && value.length >= 16) {
            val core = value.dropLast(1).take(15)
            val ldt = runCatching { LocalDateTime.parse(core, basicDateTimeFormatter) }.getOrNull() ?: return null
            val instant = ldt.toInstant(ZoneOffset.UTC)
            return instant.atZone(zoneId).toLocalDate() to instant.toEpochMilli()
        }
        // Floating local yyyyMMddTHHmmss
        if (value.length >= 15 && value[8].uppercaseChar() == 'T') {
            val ldt = runCatching { LocalDateTime.parse(value.take(15), basicDateTimeFormatter) }.getOrNull()
                ?: return null
            val zoned = ldt.atZone(zoneId)
            return zoned.toLocalDate() to zoned.toInstant().toEpochMilli()
        }
        return parseFlexibleIsoDate(value, null, zoneId)
    }

    private fun parseCsv(content: String, zoneId: ZoneId): ExamFileParseResult {
        val lines = content.replace("\r\n", "\n").replace("\r", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.size < 2) {
            return ExamFileParseResult(errorReason = "CSV must contain a header row and at least one exam row.")
        }

        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase() }
        val titleIdx = headers.indexOfFirst { it in setOf("title", "subject", "name", "exam") }
        val moduleIdx = headers.indexOfFirst { it in setOf("module", "modulecode", "module_code", "code") }
        val dateIdx = headers.indexOfFirst { it in setOf("date", "examdate", "exam_date", "examdateiso") }
        val startIdx = headers.indexOfFirst { it in setOf("start", "starttime", "start_time", "time") }
        val endIdx = headers.indexOfFirst { it in setOf("end", "endtime", "end_time") }

        if (dateIdx < 0 || (titleIdx < 0 && moduleIdx < 0)) {
            return ExamFileParseResult(errorReason = "CSV header must include date and title/subject/module columns.")
        }

        val modules = mutableListOf<ExamModuleDetection>()
        var skipped = 0

        for (rowLine in lines.drop(1)) {
            val cols = splitCsvLine(rowLine)
            val dateRaw = cols.getOrNull(dateIdx)?.trim().orEmpty()
            val titleRaw = cols.getOrNull(titleIdx)?.trim().orEmpty()
            val moduleRaw = cols.getOrNull(moduleIdx)?.trim().orEmpty()
            val title = titleRaw.ifBlank { moduleRaw }
            if (title.isBlank() || dateRaw.isBlank()) {
                skipped++
                continue
            }
            val parsedStart = parseFlexibleIsoDate(dateRaw, cols.getOrNull(startIdx)?.trim(), zoneId)
            if (parsedStart == null) {
                skipped++
                continue
            }
            val endMs = cols.getOrNull(endIdx)?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { parseFlexibleIsoDate(dateRaw, it, zoneId)?.second }
                ?.takeIf { it > parsedStart.second }
                ?: (parsedStart.second + DEFAULT_EXAM_DURATION_MS)
            val moduleCode = moduleRaw.takeIf { it.isNotBlank() }?.let {
                CalendarDomainEngine.extractModuleCode(it) ?: it.uppercase()
            } ?: CalendarDomainEngine.extractModuleCode(title)

            if (modules.size < MAX_PARSED_EXAMS) {
                modules += ExamModuleDetection(
                    eventKey = "csv:${CalendarDomainEngine.sha256Short("$title|${parsedStart.first}|${parsedStart.second}")}",
                    title = title,
                    moduleCode = moduleCode,
                    examDateIso = parsedStart.first.toString(),
                    startEpochMs = parsedStart.second,
                    endEpochMs = endMs,
                    source = ExamSource.IMPORTED_FILE
                )
            } else {
                skipped++
            }
        }

        return ExamFileParseResult(modules = modules, skippedCount = skipped)
    }

    private fun parseJson(content: String, zoneId: ZoneId): ExamFileParseResult {
        val element = json.parseToJsonElement(content)
        val array = element as? JsonArray
            ?: return ExamFileParseResult(errorReason = "Exam JSON must be an array of exam objects.")

        val modules = mutableListOf<ExamModuleDetection>()
        var skipped = 0

        for (item in array) {
            val obj = item as? JsonObject ?: run {
                skipped++
                continue
            }
            val title = (obj["title"] ?: obj["name"] ?: obj["subject"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val dateRaw = (obj["date"] ?: obj["examDateIso"] ?: obj["examDate"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty() || dateRaw.isEmpty()) {
                skipped++
                continue
            }
            val startTime = (obj["startTime"] ?: obj["start"])?.jsonPrimitive?.contentOrNull?.trim()
            val endTime = (obj["endTime"] ?: obj["end"])?.jsonPrimitive?.contentOrNull?.trim()
            val parsedStart = parseFlexibleIsoDate(dateRaw, startTime, zoneId)
            if (parsedStart == null) {
                skipped++
                continue
            }
            val endMs = endTime?.takeIf { it.isNotEmpty() }
                ?.let { parseFlexibleIsoDate(dateRaw, it, zoneId)?.second }
                ?.takeIf { it > parsedStart.second }
                ?: (parsedStart.second + DEFAULT_EXAM_DURATION_MS)
            val rawCode = obj["moduleCode"]?.jsonPrimitive?.contentOrNull?.trim()
            val moduleCode = rawCode?.takeIf { it.isNotEmpty() }?.let {
                CalendarDomainEngine.extractModuleCode(it) ?: it.uppercase()
            } ?: CalendarDomainEngine.extractModuleCode(title)

            if (modules.size < MAX_PARSED_EXAMS) {
                modules += ExamModuleDetection(
                    eventKey = "json:${CalendarDomainEngine.sha256Short("$title|${parsedStart.first}|${parsedStart.second}")}",
                    title = title,
                    moduleCode = moduleCode,
                    examDateIso = parsedStart.first.toString(),
                    startEpochMs = parsedStart.second,
                    endEpochMs = endMs,
                    source = ExamSource.IMPORTED_FILE
                )
            } else {
                skipped++
            }
        }

        return ExamFileParseResult(modules = modules, skippedCount = skipped)
    }

    private fun parseFlexibleIsoDate(
        dateRaw: String,
        timeRaw: String?,
        zoneId: ZoneId
    ): Pair<LocalDate, Long>? {
        runCatching { Instant.parse(dateRaw) }.getOrNull()?.let {
            return it.atZone(zoneId).toLocalDate() to it.toEpochMilli()
        }
        runCatching { OffsetDateTime.parse(dateRaw).toInstant() }.getOrNull()?.let {
            return it.atZone(zoneId).toLocalDate() to it.toEpochMilli()
        }
        runCatching { LocalDateTime.parse(dateRaw) }.getOrNull()?.let {
            val zoned = it.atZone(zoneId)
            return zoned.toLocalDate() to zoned.toInstant().toEpochMilli()
        }
        val date = runCatching { LocalDate.parse(dateRaw.take(10)) }.getOrNull() ?: return null
        val time = timeRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { LocalTime.parse(it) }.getOrNull()
        } ?: LocalTime.of(9, 0)
        val zoned = date.atTime(time).atZone(zoneId)
        return date to zoned.toInstant().toEpochMilli()
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result += current.toString()
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result += current.toString()
        return result
    }

    private fun looksLikeCsv(content: String): Boolean {
        val firstLine = content.lineSequence().firstOrNull()?.lowercase().orEmpty()
        return firstLine.contains(',') && (firstLine.contains("date") || firstLine.contains("title") || firstLine.contains("module"))
    }
}
