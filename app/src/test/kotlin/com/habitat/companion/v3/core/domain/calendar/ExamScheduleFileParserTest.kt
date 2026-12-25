package com.habitat.companion.v3.core.domain.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ExamScheduleFileParserTest {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")

    @Test
    fun parseIcs_unfoldsLinesHandlesUtcAndDateOnlyAndSkipsCancelled() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:exam-1
            SUMMARY:NEU205 Comprehensive Midt
             erm Examination
            DTSTART:20261228T070000Z
            DTEND:20261228T090000Z
            END:VEVENT
            BEGIN:VEVENT
            UID:exam-2
            SUMMARY:PAT210 Practical OSCE
            DTSTART;VALUE=DATE:20261230
            END:VEVENT
            BEGIN:VEVENT
            UID:exam-3
            SUMMARY:Cancelled Bio Quiz
            DTSTART:20261229T080000Z
            STATUS:CANCELLED
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val result = ExamScheduleFileParser.parse(ics, "schedule.ics", cairoZone)
        assertNull(result.errorReason)
        assertEquals(2, result.modules.size)
        assertEquals(1, result.skippedCount)
        assertEquals("NEU205 Comprehensive Midterm Examination", result.modules[0].title)
        assertEquals("NEU205", result.modules[0].moduleCode)
        assertEquals("2026-12-28", result.modules[0].examDateIso)
        assertEquals("PAT210", result.modules[1].moduleCode)
        assertEquals("2026-12-30", result.modules[1].examDateIso)
    }

    @Test
    fun parseCsv_handlesQuotedCommasAndModuleCodes() {
        val csv = """
            title,module,date,start,end
            "Pharmacology, Renal & CV Exam",PHA301,2027-01-05,09:30,11:30
            Anatomy Viva,ANA-102,2027-01-08,10:00,12:00
            Invalid Row,BAD,not-a-date,09:00,10:00
        """.trimIndent()

        val result = ExamScheduleFileParser.parse(csv, "exams.csv", cairoZone)
        assertNull(result.errorReason)
        assertEquals(2, result.modules.size)
        assertEquals(1, result.skippedCount)
        assertEquals("Pharmacology, Renal & CV Exam", result.modules[0].title)
        assertEquals("PHA301", result.modules[0].moduleCode)
        assertEquals("ANA102", result.modules[1].moduleCode)
    }

    @Test
    fun parseJson_parsesArrayAndEnforcesMax100Cap() {
        val json = """
            [
              {"title":"Microbiology Final","moduleCode":"MIC201","date":"2027-01-12","startTime":"08:30","endTime":"10:30"},
              {"name":"Biochem Quiz","date":"2027-01-15"}
            ]
        """.trimIndent()
        val parsed = ExamScheduleFileParser.parse(json, "exams.json", cairoZone)
        assertNull(parsed.errorReason)
        assertEquals(2, parsed.modules.size)
        assertEquals("MIC201", parsed.modules[0].moduleCode)
        assertEquals("2027-01-15", parsed.modules[1].examDateIso)

        val oversized = (1..120).joinToString(prefix = "[", postfix = "]") { idx ->
            """{"title":"Exam $idx","date":"2027-02-01"}"""
        }
        val capped = ExamScheduleFileParser.parse(oversized, "many.json", cairoZone)
        assertEquals(ExamScheduleFileParser.MAX_PARSED_EXAMS, capped.modules.size)
        assertEquals(20, capped.skippedCount)
    }

    @Test
    fun parseMalformedAndEmpty_neverThrows() {
        val empty = ExamScheduleFileParser.parse("   ", "empty.csv", cairoZone)
        assertNotNull(empty.errorReason)
        assertTrue(empty.modules.isEmpty())

        val badJson = ExamScheduleFileParser.parse("{not an array", "broken.json", cairoZone)
        assertNotNull(badJson.errorReason)
        assertTrue(badJson.modules.isEmpty())

        val unknown = ExamScheduleFileParser.parse("random text", "notes.txt", cairoZone)
        assertNotNull(unknown.errorReason)
        assertTrue(unknown.modules.isEmpty())
    }
}
