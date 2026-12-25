package com.habitat.companion.v3.core.domain.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class OpenGymWorkoutParserTest {

    private val nowMs = 1_798_200_000_000L

    @Test
    fun parseJson_handlesWrapperObjectArrayAndExistingRepoFormat() {
        val wrapped = """
            {
              "workouts": [
                {
                  "id": "w_101",
                  "name": "Push Day",
                  "date": "2026-12-24",
                  "startedAt": "2026-12-24T17:30:00Z",
                  "durationMin": 61,
                  "unit": "kg",
                  "exercises": [
                    {
                      "name": "Barbell Bench Press",
                      "muscleGroup": "Chest",
                      "sets": [
                        { "weight": 40, "reps": 10, "warmup": true },
                        { "weight": 80, "reps": 6, "rpe": 8.0 },
                        { "weight": 82.5, "reps": 5 }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val res = OpenGymWorkoutParser.parse(wrapped, "opengym-backup-2026-12-24.json", nowEpochMs = nowMs, zoneId = ZoneOffset.UTC)
        assertNull(res.errorReason)
        assertEquals(OpenGymImportFormat.JSON, res.format)
        assertEquals(1, res.importedSessions.size)
        val w = res.importedSessions.first()
        assertEquals("Push Day", w.title)
        assertEquals(2, w.totalWorkingSets)
        assertEquals(80.0 * 6 + 82.5 * 5, w.totalVolumeKg, 0.001)
        assertEquals(setOf("Chest"), w.muscleGroups)
        assertTrue(w.workoutKey.startsWith("og_"))
        assertEquals(23, w.workoutKey.length)

        // Direct array with lb conversion
        val arr = """[{"name":"Squat","date":"2026-12-25","unit":"lb","exercises":[{"name":"Back Squat","sets":[{"weight":220,"reps":5}]}]}]"""
        val arrRes = OpenGymWorkoutParser.parse(arr, "export.json", nowEpochMs = nowMs, zoneId = ZoneOffset.UTC)
        assertNull(arrRes.errorReason)
        assertEquals(1, arrRes.importedSessions.size)
        assertEquals(220.0 * 0.45359237 * 5, arrRes.importedSessions.first().totalVolumeKg, 0.1)
    }

    @Test
    fun parseCsv_handlesQuotedCommasGroupsByWorkoutAndSkipsMalformedRows() {
        val csv = """
            date,workout,exercise,set,weight_kg,reps,warmup,duration_min,muscle_group
            2026-12-25,"Upper, Heavy",Bench Press,1,40,10,true,55,Chest
            2026-12-25,"Upper, Heavy",Bench Press,2,80,5,false,55,Chest
            2026-12-25,"Upper, Heavy",Overhead Press,1,not_a_number,8,false,55,Shoulders
            2026-12-25,"Upper, Heavy","Row, Cable",1,60,10,false,55,Back
        """.trimIndent()
        val res = OpenGymWorkoutParser.parse(csv, "opengym.csv", nowEpochMs = nowMs, zoneId = ZoneOffset.UTC)
        assertNull(res.errorReason)
        assertEquals(OpenGymImportFormat.CSV, res.format)
        assertEquals(1, res.skippedMalformedRows)
        assertEquals(1, res.importedSessions.size)
        val w = res.importedSessions.first()
        assertEquals("Upper, Heavy", w.title)
        assertEquals(2, w.totalWorkingSets)
        assertEquals(80.0 * 5 + 60.0 * 10, w.totalVolumeKg, 0.001)
    }

    @Test
    fun parse_rejectsSqliteBinaryAndOversizedPayloadsCleanly() {
        val sqliteRes = OpenGymWorkoutParser.parse("SQLite format 3\u0000binary", "gym.db", nowEpochMs = nowMs)
        assertEquals(OpenGymImportFormat.UNSUPPORTED, sqliteRes.format)
        assertNotNull(sqliteRes.errorReason)

        val oversized = "x".repeat(OpenGymWorkoutParser.MAX_IMPORT_BYTES + 10)
        val bigRes = OpenGymWorkoutParser.parse(oversized, "huge.json", nowEpochMs = nowMs)
        assertEquals(OpenGymImportFormat.UNSUPPORTED, bigRes.format)
        assertNotNull(bigRes.errorReason)
    }

    @Test
    fun computeSha256AndWorkoutKey_areDeterministic() {
        val sample = """{"workouts":[{"id":"abc","name":"Legs","date":"2026-12-25","exercises":[{"name":"Squat","sets":[{"weight":100,"reps":5}]}]}]}"""
        val h1 = OpenGymWorkoutParser.computeSha256(sample)
        val h2 = OpenGymWorkoutParser.computeSha256(sample)
        assertEquals(h1, h2)

        val dup = OpenGymWorkoutParser.parse(sample, "legs.json", existingFileHashes = setOf(h1), nowEpochMs = nowMs)
        assertTrue(dup.skippedDuplicateFile)
        assertTrue(dup.importedSessions.isEmpty())
    }
}
