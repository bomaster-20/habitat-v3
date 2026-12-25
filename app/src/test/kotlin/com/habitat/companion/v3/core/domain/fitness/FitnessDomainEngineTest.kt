package com.habitat.companion.v3.core.domain.fitness

import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class FitnessDomainEngineTest {

    @Test
    fun epley1Rm_handlesRep1CapsAt30AndExcludesWarmups() {
        assertEquals(100.0, FitnessDomainEngine.estimate1RmEpley(100.0, 1), 0.001)
        assertEquals(100.0 * (1.0 + 5.0 / 30.0), FitnessDomainEngine.estimate1RmEpley(100.0, 5), 0.001)
        assertEquals(
            FitnessDomainEngine.estimate1RmEpley(50.0, 30),
            FitnessDomainEngine.estimate1RmEpley(50.0, 50),
            0.001
        )
        assertEquals(0.0, FitnessDomainEngine.estimate1RmEpley(0.0, 10), 0.001)

        val (sets, vol) = FitnessDomainEngine.evaluateWorkoutMetrics(
            listOf(
                WorkoutSetRecord("Bench Press", 1, 10, 40.0, isWarmup = true),
                WorkoutSetRecord("Bench Press", 2, 5, 80.0, isWarmup = false),
                WorkoutSetRecord("Bench Press", 3, 5, 85.0, isWarmup = false)
            )
        )
        assertEquals(2, sets)
        assertEquals(825.0, vol, 0.001)
    }

    @Test
    fun detectPersonalRecords_seedsBaselineSilentlyThenFlagsOnlyGenuineImprovements() {
        val w1 = OpenGymWorkoutSession(
            workoutKey = "og_1", remoteId = "1", title = "Upper 1",
            startEpochMs = 1_000L, endEpochMs = 2_000L, durationMinutes = 50,
            localDateIso = "2026-12-20",
            sets = listOf(
                WorkoutSetRecord("Bench Press (Barbell)", 1, 10, 60.0, isWarmup = true),
                WorkoutSetRecord("Bench Press (Barbell)", 2, 5, 80.0, isWarmup = false)
            ),
            totalWorkingSets = 1, totalVolumeKg = 400.0,
            sourceFormat = OpenGymImportFormat.JSON, sourcePackageName = "ch.opengym.app"
        )
        val (bests1, hits1) = FitnessDomainEngine.detectPersonalRecords(listOf(w1), emptyMap())
        assertEquals(1, bests1.size)
        assertTrue("Initial baseline should seed silently with zero fake PR spam", hits1.isEmpty())

        // Re-evaluating identical workout produces zero PR hits
        val (bestsDup, hitsDup) = FitnessDomainEngine.detectPersonalRecords(listOf(w1), bests1)
        assertTrue(hitsDup.isEmpty())
        assertEquals(bests1, bestsDup)

        // Strict improvement emits PR hits and updates bests
        val w2 = w1.copy(
            workoutKey = "og_2", localDateIso = "2026-12-25", startEpochMs = 5_000L,
            sets = listOf(WorkoutSetRecord("bench press barbell", 1, 5, 90.0, isWarmup = false))
        )
        val (bests2, hits2) = FitnessDomainEngine.detectPersonalRecords(listOf(w2), bests1)
        assertEquals(3, hits2.size) // MAX_WEIGHT, E1RM, MAX_SINGLE_SET_VOLUME
        assertEquals(90.0, bests2.values.first().bestWeightKg, 0.001)
    }

    @Test
    fun mergeWithHealthConnect_mergesOverlappingAndKeepsDistinctSeparate() {
        val t0 = 1_798_200_000_000L
        val ogPush = OpenGymWorkoutSession(
            workoutKey = "og_push", remoteId = "p1", title = "Push Strength",
            startEpochMs = t0, endEpochMs = t0 + 50L * 60_000L, durationMinutes = 50,
            localDateIso = "2026-12-25",
            sets = listOf(WorkoutSetRecord("OHP", 1, 6, 55.0)),
            totalWorkingSets = 1, totalVolumeKg = 330.0,
            sourceFormat = OpenGymImportFormat.JSON, sourcePackageName = "ch.opengym.app"
        )
        val hcWatchOverlap = HealthExerciseSession(
            recordId = "hc_watch_1", title = null, exerciseTypeCode = 70, exerciseTypeLabel = "Strength Training",
            startEpochMs = t0 + 2L * 60_000L, endEpochMs = t0 + 51L * 60_000L, durationMinutes = 49,
            sourcePackageName = "com.sec.android.app.shealth", caloriesKcal = 300.0
        )
        val hcSeparateRun = HealthExerciseSession(
            recordId = "hc_run_1", title = "Morning Run", exerciseTypeCode = 56, exerciseTypeLabel = "Running",
            startEpochMs = t0 - 6L * 3_600_000L, endEpochMs = t0 - 5L * 3_600_000L - 30L * 60_000L, durationMinutes = 30,
            sourcePackageName = "com.sec.android.app.shealth", caloriesKcal = 260.0
        )

        val merged = FitnessDomainEngine.mergeWithHealthConnect(
            listOf(ogPush),
            listOf(hcWatchOverlap, hcSeparateRun)
        )
        assertEquals(2, merged.size)
        val pushMerged = merged.first()
        assertTrue(pushMerged.isCrossSourceMerged)
        assertEquals("Push Strength", pushMerged.title)
        assertNotNull(pushMerged.openGymWorkout)
        assertNotNull(pushMerged.healthConnectSession)
        assertEquals(setOf("ch.opengym.app", "com.sec.android.app.shealth"), pushMerged.mergedSourcePackages)

        val runOnly = merged.last()
        assertFalse(runOnly.isCrossSourceMerged)
        assertEquals("Morning Run", runOnly.title)
    }

    @Test
    fun weeklySummaryAndBossDamageSummary_computeCleanly() {
        val t0 = LocalDate.of(2026, 12, 23).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val workout = OpenGymWorkoutSession(
            workoutKey = "og_w", remoteId = "w", title = "Heavy Legs",
            startEpochMs = t0, endEpochMs = t0 + 65L * 60_000L, durationMinutes = 65,
            localDateIso = "2026-12-23", totalWorkingSets = 12, totalVolumeKg = 6_200.0,
            sourceFormat = OpenGymImportFormat.JSON, sourcePackageName = "ch.opengym.app"
        )
        val pr = PersonalRecordHit("squat", "Squat", PersonalRecordKind.MAX_WEIGHT_KG, 100.0, 110.0, "og_w", "2026-12-23")
        assertEquals("PR_CRIT", FitnessDomainEngine.buildBossDamageSummary(workout, listOf(pr)).suggestedIntensityTier)
        assertEquals("HEAVY", FitnessDomainEngine.buildBossDamageSummary(workout, emptyList()).suggestedIntensityTier)

        val merged = FitnessDomainEngine.mergeWithHealthConnect(listOf(workout), emptyList())
        val weekly = FitnessDomainEngine.computeWeeklySummary(merged, listOf(pr), LocalDate.of(2026, 12, 21), ZoneOffset.UTC)
        assertEquals(1, weekly.workoutCount)
        assertEquals(6_200.0, weekly.totalVolumeKg, 0.001)
        assertEquals(1, weekly.prCount)
        assertEquals(1, weekly.activeDaysCount)
    }
}
