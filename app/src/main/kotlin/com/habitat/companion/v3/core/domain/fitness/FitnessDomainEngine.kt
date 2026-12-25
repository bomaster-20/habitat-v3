package com.habitat.companion.v3.core.domain.fitness

import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthRecoveryEngine
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Pure-Kotlin fitness metrics, Epley e1RM, PR detection, Wave 7 Health Connect workout merge,
 * and active-boss handoff engine. ZERO `android.*` imports, ZERO system clock calls.
 */
object FitnessDomainEngine {

    const val DEFAULT_MAX_STORED_WORKOUTS: Int = 365
    const val DEFAULT_DEDUP_TOLERANCE_MS: Long = 5L * 60_000L
    const val MAX_EPLEY_REPS: Int = 30
    private const val STRENGTH_TRAINING_TYPE_CODE = 70

    fun normalizeExerciseKey(name: String): String =
        name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "exercise" }

    /**
     * Epley estimated 1RM formula with rep cap at 30 to avoid high-rep endurance distortion.
     */
    fun estimate1RmEpley(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weightKg
        return weightKg * (1.0 + reps.coerceAtMost(MAX_EPLEY_REPS).toDouble() / 30.0)
    }

    /**
     * Excludes warmup sets from working set count and total volume (kg).
     */
    fun evaluateWorkoutMetrics(sets: List<WorkoutSetRecord>): Pair<Int, Double> {
        val working = sets.filter { !it.isWarmup }
        val totalSets = working.size
        val totalVolume = working.sumOf { set ->
            set.weightKg.coerceAtLeast(0.0) * set.reps.coerceAtLeast(0)
        }
        return totalSets to totalVolume
    }

    /**
     * Chronologically updates personal bests from working sets only.
     *
     * Explicit baseline rule: when an exercise has NO prior record in [existingBests],
     * its first working set silently seeds the baseline without firing synthetic PR spam.
     * Any subsequent strict improvement over a positive baseline emits a [PersonalRecordHit].
     */
    fun detectPersonalRecords(
        newWorkouts: List<OpenGymWorkoutSession>,
        existingBests: Map<String, ExerciseBestRecord>
    ): Pair<Map<String, ExerciseBestRecord>, List<PersonalRecordHit>> {
        val updated = existingBests.toMutableMap()
        val hits = mutableListOf<PersonalRecordHit>()

        for (workout in newWorkouts.sortedBy { it.startEpochMs }) {
            for (set in workout.sets) {
                if (set.isWarmup || set.weightKg <= 0.0 || set.reps <= 0) continue
                val key = normalizeExerciseKey(set.exerciseName)
                val e1rm = estimate1RmEpley(set.weightKg, set.reps)
                val setVol = set.weightKg * set.reps

                val current = updated[key]
                if (current == null) {
                    updated[key] = ExerciseBestRecord(
                        normalizedExerciseKey = key,
                        displayName = set.exerciseName.trim(),
                        bestWeightKg = set.weightKg,
                        bestEstimated1RmKg = e1rm,
                        bestSetVolumeKg = setVol,
                        achievedDateIso = workout.localDateIso
                    )
                    continue
                }

                var nextBest = current
                if (set.weightKg > current.bestWeightKg + 1e-6) {
                    if (current.bestWeightKg > 0.0) {
                        hits += PersonalRecordHit(
                            exerciseKey = key,
                            displayName = set.exerciseName.trim(),
                            kind = PersonalRecordKind.MAX_WEIGHT_KG,
                            previousBest = current.bestWeightKg,
                            newBest = set.weightKg,
                            workoutKey = workout.workoutKey,
                            localDateIso = workout.localDateIso
                        )
                    }
                    nextBest = nextBest.copy(bestWeightKg = set.weightKg, achievedDateIso = workout.localDateIso)
                }
                if (e1rm > current.bestEstimated1RmKg + 1e-6) {
                    if (current.bestEstimated1RmKg > 0.0) {
                        hits += PersonalRecordHit(
                            exerciseKey = key,
                            displayName = set.exerciseName.trim(),
                            kind = PersonalRecordKind.ESTIMATED_1RM_KG,
                            previousBest = current.bestEstimated1RmKg,
                            newBest = e1rm,
                            workoutKey = workout.workoutKey,
                            localDateIso = workout.localDateIso
                        )
                    }
                    nextBest = nextBest.copy(bestEstimated1RmKg = e1rm, achievedDateIso = workout.localDateIso)
                }
                if (setVol > current.bestSetVolumeKg + 1e-6) {
                    if (current.bestSetVolumeKg > 0.0) {
                        hits += PersonalRecordHit(
                            exerciseKey = key,
                            displayName = set.exerciseName.trim(),
                            kind = PersonalRecordKind.MAX_SINGLE_SET_VOLUME_KG,
                            previousBest = current.bestSetVolumeKg,
                            newBest = setVol,
                            workoutKey = workout.workoutKey,
                            localDateIso = workout.localDateIso
                        )
                    }
                    nextBest = nextBest.copy(bestSetVolumeKg = setVol, achievedDateIso = workout.localDateIso)
                }
                updated[key] = nextBest
            }
        }
        return updated to hits
    }

    /**
     * Reuses Wave 7's [HealthRecoveryEngine.deduplicateExerciseSessions] to merge overlapping
     * `openGym` and Health Connect / Watch workouts within [toleranceMs], preserving rich
     * `openGym` sets/volume/title while keeping all merged source package origins.
     */
    fun mergeWithHealthConnect(
        openGymSessions: List<OpenGymWorkoutSession>,
        healthSessions: List<HealthExerciseSession>,
        toleranceMs: Long = DEFAULT_DEDUP_TOLERANCE_MS
    ): List<MergedWorkoutSession> {
        val openGymByKey = openGymSessions.associateBy { it.workoutKey }
        val healthById = healthSessions.associateBy { it.recordId }

        val bridgeFromOpenGym = openGymSessions.map { w ->
            HealthExerciseSession(
                recordId = w.workoutKey,
                title = w.title,
                exerciseTypeCode = STRENGTH_TRAINING_TYPE_CODE,
                exerciseTypeLabel = "Strength Training",
                startEpochMs = w.startEpochMs,
                endEpochMs = w.endEpochMs,
                durationMinutes = w.durationMinutes,
                sourcePackageName = w.sourcePackageName,
                caloriesKcal = w.caloriesKcal,
                mergedSourcePackages = setOf(w.sourcePackageName)
            )
        }

        val deduped = HealthRecoveryEngine.deduplicateExerciseSessions(
            sessions = bridgeFromOpenGym + healthSessions,
            toleranceMs = toleranceMs
        )

        return deduped.map { merged ->
            val matchedOpenGym = openGymByKey[merged.recordId]
                ?: openGymSessions.firstOrNull { og ->
                    kotlin.math.abs(og.startEpochMs - merged.startEpochMs) <= toleranceMs &&
                        kotlin.math.abs(og.endEpochMs - merged.endEpochMs) <= toleranceMs
                }
            val matchedHealth = healthById[merged.recordId]
                ?: healthSessions.firstOrNull { hc ->
                    kotlin.math.abs(hc.startEpochMs - merged.startEpochMs) <= toleranceMs &&
                        kotlin.math.abs(hc.endEpochMs - merged.endEpochMs) <= toleranceMs
                }
            val finalTitle = matchedOpenGym?.title?.takeIf { it.isNotBlank() }
                ?: matchedHealth?.title?.takeIf { it.isNotBlank() }
                ?: merged.title
                ?: merged.exerciseTypeLabel
            val finalSources = merged.mergedSourcePackages.ifEmpty { setOf(merged.sourcePackageName) }
            MergedWorkoutSession(
                startEpochMs = merged.startEpochMs,
                endEpochMs = merged.endEpochMs,
                durationMinutes = matchedOpenGym?.durationMinutes?.takeIf { it > 0 } ?: merged.durationMinutes,
                title = finalTitle,
                sourcePackageName = matchedOpenGym?.sourcePackageName ?: merged.sourcePackageName,
                mergedSourcePackages = finalSources,
                openGymWorkout = matchedOpenGym,
                healthConnectSession = matchedHealth,
                isCrossSourceMerged = matchedOpenGym != null && matchedHealth != null
            )
        }.sortedByDescending { it.startEpochMs }
    }

    fun buildBossDamageSummary(
        workout: OpenGymWorkoutSession,
        prs: List<PersonalRecordHit>
    ): WorkoutBossDamageSummary {
        val workoutPrs = prs.count { it.workoutKey == workout.workoutKey }
        val tier = when {
            workoutPrs > 0 -> "PR_CRIT"
            workout.totalVolumeKg >= 5_000.0 || workout.durationMinutes >= 60 -> "HEAVY"
            else -> "STANDARD"
        }
        return WorkoutBossDamageSummary(
            workoutKey = workout.workoutKey,
            title = workout.title,
            durationMinutes = workout.durationMinutes,
            totalVolumeKg = workout.totalVolumeKg,
            prCount = workoutPrs,
            suggestedIntensityTier = tier
        )
    }

    fun upsertWorkoutHistory(
        existing: List<OpenGymWorkoutSession>,
        incoming: List<OpenGymWorkoutSession>,
        maxSessions: Int = DEFAULT_MAX_STORED_WORKOUTS
    ): List<OpenGymWorkoutSession> {
        val byKey = LinkedHashMap<String, OpenGymWorkoutSession>()
        existing.forEach { byKey[it.workoutKey] = it }
        incoming.forEach { byKey[it.workoutKey] = it }
        return byKey.values
            .sortedByDescending { it.startEpochMs }
            .take(maxSessions.coerceAtLeast(1))
    }

    fun computeWeeklySummary(
        mergedSessions: List<MergedWorkoutSession>,
        prs: List<PersonalRecordHit>,
        weekStartLocalDate: LocalDate,
        zoneId: ZoneId
    ): FitnessWeeklySummary {
        val weekEndExclusive = weekStartLocalDate.plusDays(7)
        val inWeek = mergedSessions.filter { session ->
            val d = Instant.ofEpochMilli(session.startEpochMs).atZone(zoneId).toLocalDate()
            !d.isBefore(weekStartLocalDate) && d.isBefore(weekEndExclusive)
        }
        val activeDays = inWeek
            .map { Instant.ofEpochMilli(it.startEpochMs).atZone(zoneId).toLocalDate() }
            .toSet().size
        val prCount = prs.count { hit ->
            val d = runCatching { LocalDate.parse(hit.localDateIso) }.getOrNull()
            d != null && !d.isBefore(weekStartLocalDate) && d.isBefore(weekEndExclusive)
        }
        return FitnessWeeklySummary(
            weekStartDateIso = weekStartLocalDate.toString(),
            workoutCount = inWeek.size,
            totalDurationMinutes = inWeek.sumOf { it.durationMinutes },
            totalVolumeKg = inWeek.sumOf { it.openGymWorkout?.totalVolumeKg ?: 0.0 },
            totalWorkingSets = inWeek.sumOf { it.openGymWorkout?.totalWorkingSets ?: 0 },
            prCount = prCount,
            crossSourceMergedCount = inWeek.count { it.isCrossSourceMerged },
            activeDaysCount = activeDays
        )
    }

    fun computeDiffKey(snapshot: FitnessSyncSnapshot): String {
        val payload = buildString {
            append(snapshot.totalStoredWorkouts).append('|')
            append(snapshot.lastImportFormat?.name.orEmpty()).append('|')
            append(snapshot.personalRecords.size).append('|')
            append(snapshot.recentMergedSessions.size).append('|')
            append(snapshot.weeklySummary.totalVolumeKg.roundToInt()).append('|')
            append(snapshot.weeklySummary.crossSourceMergedCount).append('|')
            append(snapshot.recentMergedSessions.joinToString(",") { "${it.startEpochMs}:${it.isCrossSourceMerged}" })
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun toLegacySummary(
        workout: OpenGymWorkoutSession,
        prCount: Int,
        importedAtEpochMs: Long
    ): WorkoutSessionSummary = WorkoutSessionSummary(
        id = workout.workoutKey,
        name = workout.title,
        dateIso = workout.localDateIso,
        startedAtEpochMs = workout.startEpochMs,
        durationMin = workout.durationMinutes,
        setCount = workout.totalWorkingSets,
        totalVolumeKg = workout.totalVolumeKg,
        prCount = prCount,
        importedAtEpochMs = importedAtEpochMs
    )
}
