package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.health.DailyNutritionSummary
import com.habitat.companion.v3.core.domain.health.HealthAvailabilityResolver
import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthPermissionStatus
import com.habitat.companion.v3.core.domain.health.HealthRecoveryEngine
import com.habitat.companion.v3.core.domain.health.HealthSdkAvailability
import com.habitat.companion.v3.core.domain.health.HealthSyncResult
import com.habitat.companion.v3.core.domain.health.HealthTargetsConfig
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Coordinates Health Connect read-only sync, recovery scoring, deduped bus events,
 * Wave 8 `openGym` exercise session bridging, and headless Dev Lab simulations.
 *
 * Strictly zero Time Bank inflation in Wave 7 (economy balancing belongs to Waves 10A/11).
 */
class HealthConnectSyncCoordinator(
    private val healthConnectGateway: HealthConnectGateway,
    private val preferencesStore: HealthPreferencesStore,
    private val eventBus: HabitatEventBus
) {
    suspend fun syncToday(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): HealthSyncResult {
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val localDateIso = localDate.toString()
        val startOfDayMs = localDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endOfDayMs = localDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

        val targets = preferencesStore.targetsConfig.first()
        val snapshot = healthConnectGateway.readDailySnapshot(
            localDateIso = localDateIso,
            startOfDayEpochMs = startOfDayMs,
            endOfDayEpochMs = endOfDayMs,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        val progress = HealthRecoveryEngine.evaluateProgress(snapshot, targets)
        val historyEntry = HealthRecoveryEngine.toHistoryEntry(snapshot, progress)
        val diffKey = HealthRecoveryEngine.computeSnapshotDiffKey(snapshot, progress)

        val previousDiffKey = preferencesStore.lastSyncDiffKey.first()
        val previousCronometerDate = preferencesStore.lastCronometerReachedDateIso.first()

        val canPersist = snapshot.permissionStatus == HealthPermissionStatus.ALL_GRANTED ||
            snapshot.permissionStatus == HealthPermissionStatus.PARTIAL_PERMISSIONS

        if (canPersist) {
            preferencesStore.recordSyncResult(
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                diffKey = diffKey,
                historyEntry = historyEntry,
                incomingExercises = snapshot.exerciseSessions
            )
            if (diffKey != previousDiffKey) {
                eventBus.tryEmit(
                    HabitatEvent.HealthSnapshotSynced(
                        steps = snapshot.stepsCount,
                        stepMilestonesDelta = 0L,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.HEALTH_CONNECT
                    )
                )
            }
            if (HealthRecoveryEngine.shouldEmitCronometerTargetReached(
                    lastAwardedDateIso = previousCronometerDate,
                    localDateIso = localDateIso,
                    progress = progress
                )
            ) {
                preferencesStore.markCronometerReached(localDateIso)
                eventBus.tryEmit(
                    HabitatEvent.CronometerTargetReached(
                        targetKey = "daily_nutrition:$localDateIso",
                        value = snapshot.nutrition.caloriesKcal.roundToLong(),
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.HEALTH_CONNECT
                    )
                )
            }
        }

        val history = preferencesStore.dailyHistory.first()
        return HealthSyncResult(
            snapshot = snapshot,
            progress = progress,
            history = history
        )
    }

    suspend fun updateTargets(config: HealthTargetsConfig) {
        preferencesStore.updateTargetsConfig(config)
    }

    /** Clean direct read hook for Wave 8 `openGym` cross-source workout deduplication. */
    suspend fun getRecentExerciseSessions(): List<HealthExerciseSession> =
        preferencesStore.recentExerciseSessions.first()

    suspend fun simulateHealthSnapshot(
        steps: Long = 9_200L,
        sleepMinutes: Int = 450,
        caloriesKcal: Double = 2_450.0,
        proteinGrams: Double = 148.0,
        includeWorkout: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val exercises = if (includeWorkout) {
            listOf(
                HealthExerciseSession(
                    recordId = "devlab_workout_$localDateIso",
                    title = "Upper Body Strength (Dev)",
                    exerciseTypeCode = 70,
                    exerciseTypeLabel = HealthRecoveryEngine.mapExerciseTypeLabel(70),
                    startEpochMs = nowEpochMs - 60L * 60_000L,
                    endEpochMs = nowEpochMs - 5L * 60_000L,
                    durationMinutes = 55,
                    sourcePackageName = "com.habitat.devlab",
                    caloriesKcal = 340.0,
                    mergedSourcePackages = setOf("com.habitat.devlab")
                )
            )
        } else {
            emptyList()
        }
        val snapshot = HealthDailySnapshot(
            localDateIso = localDateIso,
            syncedAtEpochMs = nowEpochMs,
            availability = HealthSdkAvailability.AVAILABLE,
            permissionStatus = HealthPermissionStatus.ALL_GRANTED,
            grantedPermissions = HealthConnectContractConstants.REQUIRED_READ_PERMISSIONS,
            missingPermissions = emptySet(),
            stepsCount = steps,
            sleepMinutes = sleepMinutes,
            activeCaloriesKcal = if (includeWorkout) 420.0 else 180.0,
            totalCaloriesKcal = 2_380.0,
            avgHeartRateBpm = 68.0,
            nutrition = DailyNutritionSummary(
                caloriesKcal = caloriesKcal,
                proteinGrams = proteinGrams,
                carbsGrams = 240.0,
                fatGrams = 70.0,
                mealEntryCount = 3,
                sourcePackages = setOf("com.cronometer.android.gold")
            ),
            exerciseSessions = exercises,
            sourcesObserved = setOf("com.cronometer.android.gold", "com.habitat.devlab")
        )
        val targets = preferencesStore.targetsConfig.first()
        val progress = HealthRecoveryEngine.evaluateProgress(snapshot, targets)
        val prevSyntheticCronometer = preferencesStore.syntheticCronometerReachedDateIso.first()

        preferencesStore.setSyntheticSnapshot(snapshot)
        eventBus.tryEmit(
            HabitatEvent.HealthSnapshotSynced(
                steps = snapshot.stepsCount,
                stepMilestonesDelta = 0L,
                timestampEpochMs = nowEpochMs,
                source = EventSource.HEALTH_CONNECT
            )
        )
        var cronometerEmitted = false
        if (HealthRecoveryEngine.shouldEmitCronometerTargetReached(prevSyntheticCronometer, localDateIso, progress)) {
            preferencesStore.markSyntheticCronometerReached(localDateIso)
            cronometerEmitted = true
            eventBus.tryEmit(
                HabitatEvent.CronometerTargetReached(
                    targetKey = "devlab_nutrition:$localDateIso",
                    value = caloriesKcal.roundToLong(),
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.HEALTH_CONNECT
                )
            )
        }
        return DevLabActionResult.Success(
            summary = "Simulated Health snapshot: recovery=${progress.recoveryScore} (${progress.recoveryTier.name}), cronometer=${progress.cronometerTargetReached}",
            details = mapOf(
                "localDateIso" to localDateIso,
                "recoveryScore" to progress.recoveryScore.toString(),
                "recoveryTier" to progress.recoveryTier.name,
                "cronometerTargetReached" to progress.cronometerTargetReached.toString(),
                "cronometerEventEmitted" to cronometerEmitted.toString(),
                "workoutLoggedToday" to progress.workoutLoggedToday.toString()
            )
        )
    }

    fun simulateHealthSdkStatusMatrix(): DevLabActionResult {
        val a14Available = HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.AVAILABLE, 34)
        val a13Update = HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UPDATE_REQUIRED, 33)
        val a14Update = HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UPDATE_REQUIRED, 34)
        val unavailable = HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UNAVAILABLE, 34)
        return DevLabActionResult.Success(
            summary = "Verified Health Connect SDK matrix across API 33/34+",
            details = mapOf(
                "api34Available" to a14Available.name,
                "api33UpdateRequired" to a13Update.name,
                "api34UpdateRequired" to a14Update.name,
                "api34Unavailable" to unavailable.name
            )
        )
    }
}
