package com.habitat.companion.v3.core.domain.health

import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin deterministic recovery scorer, Cronometer target checker, exercise deduplicator,
 * and history cap engine. ZERO `android.*` imports, ZERO system clock calls.
 */
object HealthRecoveryEngine {

    const val DEFAULT_MAX_HISTORY_DAYS: Int = 90
    const val DEFAULT_EXERCISE_RETENTION_DAYS: Int = 14
    const val DEFAULT_DEDUP_TOLERANCE_MS: Long = 5L * 60_000L
    private const val DAY_MS: Long = 86_400_000L

    private const val WEIGHT_SLEEP = 35.0
    private const val WEIGHT_NUTRITION = 30.0
    private const val WEIGHT_STEPS = 25.0
    private const val WEIGHT_WORKOUT = 10.0

    fun evaluateProgress(
        snapshot: HealthDailySnapshot,
        targets: HealthTargetsConfig
    ): HealthTargetProgress {
        val ratio = targets.calorieToleranceRatio.coerceIn(0.5, 1.0)
        val calEnabled = targets.dailyCaloriesTargetKcal > 0
        val protEnabled = targets.dailyProteinTargetGrams > 0
        val stepsEnabled = targets.dailyStepsTarget > 0L
        val sleepEnabled = targets.dailySleepMinutesTarget > 0

        val stepsHit = stepsEnabled && snapshot.stepsCount >= targets.dailyStepsTarget
        val sleepHit = sleepEnabled && snapshot.sleepMinutes >= targets.dailySleepMinutesTarget
        val caloriesHit = calEnabled && snapshot.nutrition.caloriesKcal >= targets.dailyCaloriesTargetKcal * ratio
        val proteinHit = protEnabled && snapshot.nutrition.proteinGrams >= targets.dailyProteinTargetGrams * ratio
        val workoutLogged = snapshot.exerciseSessions.isNotEmpty()

        val hasNutritionSignal = snapshot.nutrition.caloriesKcal > 0.0 || snapshot.nutrition.proteinGrams > 0.0
        val cronometerTargetReached = if (!hasNutritionSignal || (!calEnabled && !protEnabled)) {
            false
        } else if (targets.cronometerRequireBothCaloriesAndProtein) {
            (!calEnabled || caloriesHit) && (!protEnabled || proteinHit)
        } else {
            (calEnabled && caloriesHit) || (protEnabled && proteinHit)
        }

        // Re-normalize recoveryScore strictly across active available signals so ungranted permissions
        // or disabled targets never penalize the user.
        var totalWeight = 0.0
        var earnedWeight = 0.0

        if (sleepEnabled && snapshot.sleepMinutes > 0) {
            val sleepRatio = (snapshot.sleepMinutes.toDouble() / targets.dailySleepMinutesTarget.toDouble())
                .coerceIn(0.0, 1.0)
            totalWeight += WEIGHT_SLEEP
            earnedWeight += sleepRatio * WEIGHT_SLEEP
        }

        if (hasNutritionSignal && (calEnabled || protEnabled)) {
            val nutritionRatios = buildList {
                if (calEnabled) {
                    add((snapshot.nutrition.caloriesKcal / (targets.dailyCaloriesTargetKcal * ratio)).coerceIn(0.0, 1.0))
                }
                if (protEnabled) {
                    add((snapshot.nutrition.proteinGrams / (targets.dailyProteinTargetGrams * ratio)).coerceIn(0.0, 1.0))
                }
            }
            if (nutritionRatios.isNotEmpty()) {
                totalWeight += WEIGHT_NUTRITION
                earnedWeight += nutritionRatios.average() * WEIGHT_NUTRITION
            }
        }

        if (stepsEnabled && snapshot.stepsCount > 0L) {
            val stepsRatio = (snapshot.stepsCount.toDouble() / targets.dailyStepsTarget.toDouble())
                .coerceIn(0.0, 1.0)
            totalWeight += WEIGHT_STEPS
            earnedWeight += stepsRatio * WEIGHT_STEPS
        }

        if (workoutLogged || snapshot.activeCaloriesKcal > 0.0) {
            val activityRatio = if (workoutLogged) 1.0 else (snapshot.activeCaloriesKcal / 300.0).coerceIn(0.0, 1.0)
            totalWeight += WEIGHT_WORKOUT
            earnedWeight += activityRatio * WEIGHT_WORKOUT
        }

        if (totalWeight <= 0.0) {
            return HealthTargetProgress(
                stepsHit = stepsHit,
                sleepHit = sleepHit,
                caloriesHit = caloriesHit,
                proteinHit = proteinHit,
                cronometerTargetReached = false,
                workoutLoggedToday = workoutLogged,
                recoveryScore = 0,
                recoveryTier = HealthRecoveryTier.NO_DATA
            )
        }

        val score = ((earnedWeight / totalWeight) * 100.0).roundToInt().coerceIn(0, 100)
        val tier = when {
            score >= 75 -> HealthRecoveryTier.PRIMED
            score >= 45 -> HealthRecoveryTier.STEADY
            else -> HealthRecoveryTier.LOW
        }

        return HealthTargetProgress(
            stepsHit = stepsHit,
            sleepHit = sleepHit,
            caloriesHit = caloriesHit,
            proteinHit = proteinHit,
            cronometerTargetReached = cronometerTargetReached,
            workoutLoggedToday = workoutLogged,
            recoveryScore = score,
            recoveryTier = tier
        )
    }

    /**
     * Merges duplicate or overlapping sessions (e.g. Watch + openGym) within [toleranceMs]
     * on start and end timestamps, keeping richer title/calories metadata and preserving origins.
     */
    fun deduplicateExerciseSessions(
        sessions: List<HealthExerciseSession>,
        toleranceMs: Long = DEFAULT_DEDUP_TOLERANCE_MS
    ): List<HealthExerciseSession> {
        if (sessions.size <= 1) return sessions.map { session ->
            val sources = if (session.mergedSourcePackages.isEmpty()) setOf(session.sourcePackageName)
            else session.mergedSourcePackages + session.sourcePackageName
            session.copy(mergedSourcePackages = sources)
        }

        val sorted = sessions.sortedWith(compareBy({ it.startEpochMs }, { it.endEpochMs }, { it.recordId }))
        val merged = mutableListOf<HealthExerciseSession>()

        for (candidate in sorted) {
            val candidateSources = if (candidate.mergedSourcePackages.isEmpty()) {
                setOf(candidate.sourcePackageName)
            } else {
                candidate.mergedSourcePackages + candidate.sourcePackageName
            }
            val matchIndex = merged.indexOfFirst { existing ->
                existing.recordId == candidate.recordId ||
                    (abs(existing.startEpochMs - candidate.startEpochMs) <= toleranceMs &&
                        abs(existing.endEpochMs - candidate.endEpochMs) <= toleranceMs)
            }
            if (matchIndex < 0) {
                merged += candidate.copy(mergedSourcePackages = candidateSources)
            } else {
                val existing = merged[matchIndex]
                val combinedSources = existing.mergedSourcePackages + candidateSources
                val chosenTitle = listOfNotNull(
                    existing.title?.takeIf { it.isNotBlank() },
                    candidate.title?.takeIf { it.isNotBlank() }
                ).maxByOrNull { it.length }
                val chosenCalories = when {
                    existing.caloriesKcal != null && candidate.caloriesKcal != null ->
                        maxOf(existing.caloriesKcal, candidate.caloriesKcal)
                    else -> existing.caloriesKcal ?: candidate.caloriesKcal
                }
                val chosenPrimary = if (existing.title.isNullOrBlank() && !candidate.title.isNullOrBlank()) {
                    candidate
                } else if (candidate.durationMinutes > existing.durationMinutes) {
                    candidate
                } else {
                    existing
                }
                merged[matchIndex] = chosenPrimary.copy(
                    title = chosenTitle,
                    startEpochMs = minOf(existing.startEpochMs, candidate.startEpochMs),
                    endEpochMs = maxOf(existing.endEpochMs, candidate.endEpochMs),
                    durationMinutes = maxOf(existing.durationMinutes, candidate.durationMinutes),
                    caloriesKcal = chosenCalories,
                    mergedSourcePackages = combinedSources
                )
            }
        }
        return merged
    }

    fun pruneRecentExerciseSessions(
        existing: List<HealthExerciseSession>,
        incoming: List<HealthExerciseSession>,
        nowEpochMs: Long,
        maxAgeDays: Int = DEFAULT_EXERCISE_RETENTION_DAYS
    ): List<HealthExerciseSession> {
        val cutoff = nowEpochMs - maxAgeDays.coerceAtLeast(1).toLong() * DAY_MS
        return deduplicateExerciseSessions(existing + incoming)
            .filter { it.endEpochMs >= cutoff }
            .sortedByDescending { it.startEpochMs }
    }

    fun computeSnapshotDiffKey(
        snapshot: HealthDailySnapshot,
        progress: HealthTargetProgress
    ): String {
        val payload = buildString {
            append(snapshot.localDateIso).append('|')
            append(snapshot.permissionStatus.name).append('|')
            append(snapshot.stepsCount).append('|')
            append(snapshot.sleepMinutes).append('|')
            append(snapshot.activeCaloriesKcal.roundToInt()).append('|')
            append(snapshot.totalCaloriesKcal?.roundToInt() ?: -1).append('|')
            append(snapshot.avgHeartRateBpm?.roundToInt() ?: -1).append('|')
            append(snapshot.nutrition.caloriesKcal.roundToInt()).append('|')
            append(snapshot.nutrition.proteinGrams.roundToInt()).append('|')
            append(snapshot.nutrition.mealEntryCount).append('|')
            append(snapshot.exerciseSessions.size).append('|')
            append(snapshot.exerciseSessions.joinToString(",") { it.recordId }).append('|')
            append(progress.recoveryScore).append('|')
            append(progress.cronometerTargetReached)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun shouldEmitCronometerTargetReached(
        lastAwardedDateIso: String?,
        localDateIso: String,
        progress: HealthTargetProgress
    ): Boolean = progress.cronometerTargetReached && lastAwardedDateIso != localDateIso

    fun toHistoryEntry(
        snapshot: HealthDailySnapshot,
        progress: HealthTargetProgress
    ): HealthDailyHistoryEntry = HealthDailyHistoryEntry(
        localDateIso = snapshot.localDateIso,
        stepsCount = snapshot.stepsCount,
        sleepMinutes = snapshot.sleepMinutes,
        caloriesKcal = snapshot.nutrition.caloriesKcal,
        proteinGrams = snapshot.nutrition.proteinGrams,
        exerciseCount = snapshot.exerciseSessions.size,
        recoveryScore = progress.recoveryScore,
        cronometerTargetReached = progress.cronometerTargetReached
    )

    fun upsertDailyHistory(
        existing: List<HealthDailyHistoryEntry>,
        entry: HealthDailyHistoryEntry,
        maxDays: Int = DEFAULT_MAX_HISTORY_DAYS
    ): List<HealthDailyHistoryEntry> {
        val byDate = LinkedHashMap<String, HealthDailyHistoryEntry>()
        existing.forEach { byDate[it.localDateIso] = it }
        byDate[entry.localDateIso] = entry
        return byDate.values
            .sortedBy { it.localDateIso }
            .takeLast(maxDays.coerceAtLeast(1))
    }

    fun mapExerciseTypeLabel(code: Int): String = when (code) {
        2 -> "Badminton"
        8 -> "Biking"
        9 -> "Biking (Stationary)"
        10 -> "Boot Camp"
        11 -> "Boxing"
        13 -> "Calisthenics"
        16 -> "Dancing"
        25 -> "Elliptical"
        29 -> "Football (Soccer)"
        35 -> "High-Intensity Interval"
        36 -> "Hiking"
        44 -> "Martial Arts"
        56 -> "Running"
        57 -> "Running (Treadmill)"
        68 -> "Stair Climbing"
        70 -> "Strength Training"
        71 -> "Stretching"
        73 -> "Swimming (Open Water)"
        74 -> "Swimming (Pool)"
        79 -> "Walking"
        80 -> "Weightlifting"
        83 -> "Yoga"
        else -> "Workout"
    }
}
