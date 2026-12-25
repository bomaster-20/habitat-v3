package com.habitat.companion.v3.core.domain.health

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Health Connect availability state mapped from `HealthConnectClient.getSdkStatus(context)`.
 */
enum class HealthSdkAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

/**
 * Explicit launch action computed by [HealthAvailabilityResolver] so Android 14+ APEX devices
 * never trigger a false "App Missing" error.
 */
enum class HealthLaunchAction {
    OPEN_HEALTH_CONNECT_SETTINGS,
    OPEN_PLAY_STORE_UPDATE,
    SHOW_UNAVAILABLE
}

/**
 * Fine-grained permission state supporting graceful partial-permission reads.
 */
enum class HealthPermissionStatus {
    UNAVAILABLE,
    UPDATE_REQUIRED,
    MISSING_PERMISSIONS,
    PARTIAL_PERMISSIONS,
    ALL_GRANTED
}

enum class HealthRecoveryTier {
    LOW,
    STEADY,
    PRIMED,
    NO_DATA
}

/**
 * User-editable Health Connect targets. These are personal tracking thresholds — NOT medical advice.
 * Setting calories or protein to `0` disables that metric cleanly.
 */
@Serializable
data class HealthTargetsConfig(
    val dailyStepsTarget: Long = 8_000L,
    val dailySleepMinutesTarget: Int = 420,
    val dailyCaloriesTargetKcal: Int = 2_600,
    val dailyProteinTargetGrams: Int = 140,
    val cronometerRequireBothCaloriesAndProtein: Boolean = true,
    val calorieToleranceRatio: Double = 0.90
)

@Serializable
data class DailyNutritionSummary(
    val caloriesKcal: Double = 0.0,
    val proteinGrams: Double = 0.0,
    val carbsGrams: Double = 0.0,
    val fatGrams: Double = 0.0,
    val mealEntryCount: Int = 0,
    val sourcePackages: Set<String> = emptySet()
) {
    val hasData: Boolean
        get() = caloriesKcal > 0.0 || proteinGrams > 0.0 || carbsGrams > 0.0 || fatGrams > 0.0 || mealEntryCount > 0

    val hasCronometerSource: Boolean
        get() = sourcePackages.any { it.contains("cronometer", ignoreCase = true) }
}

/**
 * Clean cross-source exercise session record designed as the Wave 8 `openGym` deduplication bridge.
 */
@Serializable
data class HealthExerciseSession(
    val recordId: String,
    val title: String? = null,
    val exerciseTypeCode: Int = 0,
    val exerciseTypeLabel: String = "Workout",
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMinutes: Int,
    val sourcePackageName: String,
    val caloriesKcal: Double? = null,
    val mergedSourcePackages: Set<String> = emptySet()
)

data class HealthDailySnapshot(
    val localDateIso: String,
    val syncedAtEpochMs: Long,
    val availability: HealthSdkAvailability,
    val permissionStatus: HealthPermissionStatus,
    val grantedPermissions: Set<String> = emptySet(),
    val missingPermissions: Set<String> = emptySet(),
    val stepsCount: Long = 0L,
    val sleepMinutes: Int = 0,
    val activeCaloriesKcal: Double = 0.0,
    val totalCaloriesKcal: Double? = null,
    val avgHeartRateBpm: Double? = null,
    val restingHeartRateBpm: Double? = null,
    val nutrition: DailyNutritionSummary = DailyNutritionSummary(),
    val exerciseSessions: List<HealthExerciseSession> = emptyList(),
    val sourcesObserved: Set<String> = emptySet()
)

data class HealthTargetProgress(
    val stepsHit: Boolean,
    val sleepHit: Boolean,
    val caloriesHit: Boolean,
    val proteinHit: Boolean,
    val cronometerTargetReached: Boolean,
    val workoutLoggedToday: Boolean,
    val recoveryScore: Int,
    val recoveryTier: HealthRecoveryTier
)

@Serializable
data class HealthDailyHistoryEntry(
    val localDateIso: String,
    val stepsCount: Long,
    val sleepMinutes: Int,
    val caloriesKcal: Double,
    val proteinGrams: Double,
    val exerciseCount: Int,
    val recoveryScore: Int,
    val cronometerTargetReached: Boolean
)

data class HealthSyncResult(
    val snapshot: HealthDailySnapshot,
    val progress: HealthTargetProgress,
    val history: List<HealthDailyHistoryEntry>
)
