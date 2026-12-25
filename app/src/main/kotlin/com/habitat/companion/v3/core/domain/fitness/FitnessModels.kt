package com.habitat.companion.v3.core.domain.fitness

import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import kotlinx.serialization.Serializable

/**
 * Distribution channel parity for openGym (Play Store + GitHub/FOSS APK).
 * Both flavors share the same signing key upstream (docs/reference/opengym/docs/MOBILE.md).
 */
@Serializable
enum class OpenGymChannel {
    PLAY_STORE,
    GITHUB_FOSS,
    UNKNOWN
}

@Serializable
enum class OpenGymImportFormat {
    JSON,
    CSV,
    UNSUPPORTED
}

@Serializable
data class WorkoutSetRecord(
    val exerciseName: String,
    val setIndex: Int,
    val reps: Int,
    val weightKg: Double,
    val isWarmup: Boolean = false,
    val rpe: Double? = null,
    val distanceMeters: Double? = null,
    val durationSeconds: Int? = null,
    val muscleGroupHint: String? = null
)

@Serializable
data class OpenGymWorkoutSession(
    val workoutKey: String,
    val remoteId: String? = null,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMinutes: Int,
    val localDateIso: String,
    val sets: List<WorkoutSetRecord> = emptyList(),
    val totalWorkingSets: Int,
    val totalVolumeKg: Double,
    val muscleGroups: Set<String> = emptySet(),
    val sourceFormat: OpenGymImportFormat,
    val sourcePackageName: String,
    val caloriesKcal: Double? = null
)

@Serializable
enum class PersonalRecordKind {
    MAX_WEIGHT_KG,
    ESTIMATED_1RM_KG,
    MAX_SINGLE_SET_VOLUME_KG
}

@Serializable
data class ExerciseBestRecord(
    val normalizedExerciseKey: String,
    val displayName: String,
    val bestWeightKg: Double,
    val bestEstimated1RmKg: Double,
    val bestSetVolumeKg: Double,
    val achievedDateIso: String
)

@Serializable
data class PersonalRecordHit(
    val exerciseKey: String,
    val displayName: String,
    val kind: PersonalRecordKind,
    val previousBest: Double,
    val newBest: Double,
    val workoutKey: String,
    val localDateIso: String
)

data class MergedWorkoutSession(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMinutes: Int,
    val title: String,
    val sourcePackageName: String,
    val mergedSourcePackages: Set<String>,
    val openGymWorkout: OpenGymWorkoutSession? = null,
    val healthConnectSession: HealthExerciseSession? = null,
    val isCrossSourceMerged: Boolean
)

data class OpenGymImportResult(
    val format: OpenGymImportFormat,
    val fileSha256: String,
    val skippedDuplicateFile: Boolean = false,
    val importedSessions: List<OpenGymWorkoutSession> = emptyList(),
    val newPersonalRecords: List<PersonalRecordHit> = emptyList(),
    val skippedMalformedRows: Int = 0,
    val errorReason: String? = null
)

data class FitnessWeeklySummary(
    val weekStartDateIso: String,
    val workoutCount: Int,
    val totalDurationMinutes: Int,
    val totalVolumeKg: Double,
    val totalWorkingSets: Int,
    val prCount: Int,
    val crossSourceMergedCount: Int,
    val activeDaysCount: Int
)

/**
 * Typed handoff preserving Wave 1A's active-boss SAF import targeting without importing `feature/rpg`.
 */
data class WorkoutBossDamageSummary(
    val workoutKey: String,
    val title: String,
    val durationMinutes: Int,
    val totalVolumeKg: Double,
    val prCount: Int,
    val suggestedIntensityTier: String
)

data class FitnessSyncSnapshot(
    val syncedAtEpochMs: Long,
    val lastImportFormat: OpenGymImportFormat?,
    val persistedSafUriPresent: Boolean,
    val totalStoredWorkouts: Int,
    val recentMergedSessions: List<MergedWorkoutSession>,
    val personalRecords: Map<String, ExerciseBestRecord>,
    val weeklySummary: FitnessWeeklySummary,
    val latestBossDamageHook: WorkoutBossDamageSummary? = null
)
