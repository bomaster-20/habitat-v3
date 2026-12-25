package com.habitat.companion.v3.core.domain.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthRecoveryEngineTest {

    private fun baseSnapshot(
        steps: Long = 0L,
        sleepMinutes: Int = 0,
        activeCalories: Double = 0.0,
        caloriesKcal: Double = 0.0,
        proteinGrams: Double = 0.0,
        exercises: List<HealthExerciseSession> = emptyList(),
        permissionStatus: HealthPermissionStatus = HealthPermissionStatus.ALL_GRANTED
    ) = HealthDailySnapshot(
        localDateIso = "2026-12-25",
        syncedAtEpochMs = 1_798_200_000_000L,
        availability = HealthSdkAvailability.AVAILABLE,
        permissionStatus = permissionStatus,
        stepsCount = steps,
        sleepMinutes = sleepMinutes,
        activeCaloriesKcal = activeCalories,
        nutrition = DailyNutritionSummary(
            caloriesKcal = caloriesKcal,
            proteinGrams = proteinGrams,
            mealEntryCount = if (caloriesKcal > 0 || proteinGrams > 0) 2 else 0,
            sourcePackages = if (caloriesKcal > 0 || proteinGrams > 0) setOf("com.cronometer.android.gold") else emptySet()
        ),
        exerciseSessions = exercises
    )

    @Test
    fun evaluateProgress_zeroDataOrUngrantedReturnsNoData() {
        val snap = baseSnapshot(permissionStatus = HealthPermissionStatus.MISSING_PERMISSIONS)
        val progress = HealthRecoveryEngine.evaluateProgress(snap, HealthTargetsConfig())
        assertEquals(0, progress.recoveryScore)
        assertEquals(HealthRecoveryTier.NO_DATA, progress.recoveryTier)
        assertFalse(progress.cronometerTargetReached)
        assertFalse(progress.workoutLoggedToday)
    }

    @Test
    fun evaluateProgress_renormalizesAcrossPartialAvailableMetricsAndClamps() {
        // Only sleep granted (100% of 420m target) — should score 100 PRIMED, not penalized for ungranted metrics.
        val sleepOnly = baseSnapshot(sleepMinutes = 480, permissionStatus = HealthPermissionStatus.PARTIAL_PERMISSIONS)
        val sleepProgress = HealthRecoveryEngine.evaluateProgress(sleepOnly, HealthTargetsConfig())
        assertEquals(100, sleepProgress.recoveryScore)
        assertEquals(HealthRecoveryTier.PRIMED, sleepProgress.recoveryTier)
        assertTrue(sleepProgress.sleepHit)

        // Half steps only -> 50 STEADY
        val stepsOnly = baseSnapshot(steps = 4_000L, permissionStatus = HealthPermissionStatus.PARTIAL_PERMISSIONS)
        val stepsProgress = HealthRecoveryEngine.evaluateProgress(stepsOnly, HealthTargetsConfig(dailyStepsTarget = 8_000L))
        assertEquals(50, stepsProgress.recoveryScore)
        assertEquals(HealthRecoveryTier.STEADY, stepsProgress.recoveryTier)
        assertFalse(stepsProgress.stepsHit)
    }

    @Test
    fun evaluateProgress_cronometerRespectsToleranceRequireBothAndDisabledTargets() {
        val cfg = HealthTargetsConfig(
            dailyCaloriesTargetKcal = 2_000,
            dailyProteinTargetGrams = 100,
            cronometerRequireBothCaloriesAndProtein = true,
            calorieToleranceRatio = 0.90
        )
        // Exactly at 90% tolerance for both -> reached!
        val hitBoth = baseSnapshot(caloriesKcal = 1_800.0, proteinGrams = 90.0)
        assertTrue(HealthRecoveryEngine.evaluateProgress(hitBoth, cfg).cronometerTargetReached)

        // Calories hit, protein short -> NOT reached when requireBoth = true
        val missProtein = baseSnapshot(caloriesKcal = 2_000.0, proteinGrams = 85.0)
        assertFalse(HealthRecoveryEngine.evaluateProgress(missProtein, cfg).cronometerTargetReached)

        // Same input with requireBoth = false -> reached!
        val eitherCfg = cfg.copy(cronometerRequireBothCaloriesAndProtein = false)
        assertTrue(HealthRecoveryEngine.evaluateProgress(missProtein, eitherCfg).cronometerTargetReached)

        // Both targets disabled (0) -> never reached
        val disabledCfg = cfg.copy(dailyCaloriesTargetKcal = 0, dailyProteinTargetGrams = 0)
        assertFalse(HealthRecoveryEngine.evaluateProgress(hitBoth, disabledCfg).cronometerTargetReached)

        // Once-per-day gate
        val prog = HealthRecoveryEngine.evaluateProgress(hitBoth, cfg)
        assertTrue(HealthRecoveryEngine.shouldEmitCronometerTargetReached(null, "2026-12-25", prog))
        assertFalse(HealthRecoveryEngine.shouldEmitCronometerTargetReached("2026-12-25", "2026-12-25", prog))
        assertTrue(HealthRecoveryEngine.shouldEmitCronometerTargetReached("2026-12-24", "2026-12-25", prog))
    }

    @Test
    fun deduplicateExerciseSessions_mergesOverlappingWatchAndOpenGymSessions() {
        val t0 = 1_798_200_000_000L
        val watch = HealthExerciseSession(
            recordId = "watch_1",
            title = null,
            exerciseTypeCode = 70,
            exerciseTypeLabel = "Strength Training",
            startEpochMs = t0,
            endEpochMs = t0 + 50L * 60_000L,
            durationMinutes = 50,
            sourcePackageName = "com.sec.android.app.shealth",
            caloriesKcal = 320.0
        )
        val openGym = HealthExerciseSession(
            recordId = "opengym_1",
            title = "Upper Body Push A",
            exerciseTypeCode = 80,
            exerciseTypeLabel = "Weightlifting",
            startEpochMs = t0 + 2L * 60_000L,
            endEpochMs = t0 + 52L * 60_000L,
            durationMinutes = 50,
            sourcePackageName = "io.opengym.app",
            caloriesKcal = null
        )
        val eveningRun = HealthExerciseSession(
            recordId = "run_1",
            title = "Evening Jog",
            exerciseTypeCode = 56,
            exerciseTypeLabel = "Running",
            startEpochMs = t0 + 4L * 3_600_000L,
            endEpochMs = t0 + 4L * 3_600_000L + 30L * 60_000L,
            durationMinutes = 30,
            sourcePackageName = "com.sec.android.app.shealth",
            caloriesKcal = 250.0
        )

        val deduped = HealthRecoveryEngine.deduplicateExerciseSessions(listOf(watch, openGym, eveningRun))
        assertEquals(2, deduped.size)
        val mergedStrength = deduped.first()
        assertEquals("Upper Body Push A", mergedStrength.title)
        assertEquals(320.0, mergedStrength.caloriesKcal!!, 0.001)
        assertEquals(setOf("com.sec.android.app.shealth", "io.opengym.app"), mergedStrength.mergedSourcePackages)
    }

    @Test
    fun historyCapAndDiffKeyStability() {
        val entries = (1..95).map { idx ->
            HealthDailyHistoryEntry(
                localDateIso = "2026-%02d-%02d".format(((idx - 1) / 28) + 1, ((idx - 1) % 28) + 1),
                stepsCount = idx * 100L,
                sleepMinutes = 420,
                caloriesKcal = 2200.0,
                proteinGrams = 130.0,
                exerciseCount = 1,
                recoveryScore = 80,
                cronometerTargetReached = false
            )
        }
        var acc = emptyList<HealthDailyHistoryEntry>()
        entries.forEach { acc = HealthRecoveryEngine.upsertDailyHistory(acc, it, maxDays = 90) }
        assertEquals(90, acc.size)
        assertEquals(entries.last().localDateIso, acc.last().localDateIso)

        val s1 = baseSnapshot(steps = 5_000L, sleepMinutes = 400)
        val s2 = s1.copy(syncedAtEpochMs = s1.syncedAtEpochMs + 120_000L)
        val s3 = s1.copy(stepsCount = 5_500L)
        val p1 = HealthRecoveryEngine.evaluateProgress(s1, HealthTargetsConfig())
        val p3 = HealthRecoveryEngine.evaluateProgress(s3, HealthTargetsConfig())
        assertEquals(
            HealthRecoveryEngine.computeSnapshotDiffKey(s1, p1),
            HealthRecoveryEngine.computeSnapshotDiffKey(s2, p1)
        )
        assertNotEquals(
            HealthRecoveryEngine.computeSnapshotDiffKey(s1, p1),
            HealthRecoveryEngine.computeSnapshotDiffKey(s3, p3)
        )
    }
}
