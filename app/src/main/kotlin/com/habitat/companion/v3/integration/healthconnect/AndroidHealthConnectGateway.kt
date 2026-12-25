package com.habitat.companion.v3.integration.healthconnect

import android.content.Context
import android.os.RemoteException
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.health.DailyNutritionSummary
import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthPermissionStatus
import com.habitat.companion.v3.core.domain.health.HealthRecoveryEngine
import com.habitat.companion.v3.core.domain.health.HealthSdkAvailability
import com.habitat.companion.v3.core.domain.integration.HealthDailySummary
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.reflect.KClass

/**
 * Foreground-only, strictly read-only Health Connect 1.1.0 adapter (ADR-0002, Wave 7).
 *
 * Strict guarantees:
 * - Uses `HealthConnectClient.getSdkStatus(context)` for Android 14+ APEX & legacy detection.
 * - Uses ONLY read permissions (zero `READ_HEALTH_DATA_IN_BACKGROUND`, zero `WRITE_*`).
 * - Zero `insertRecords`, `updateRecords`, or `deleteRecords` calls anywhere in this package.
 * - Uses `aggregate()` for steps, sleep, active/total calories, and avg HR to prevent
 *   Watch + phone double-counting across overlapping intervals.
 * - Tolerates partial permissions cleanly so granted metrics still sync.
 */
class AndroidHealthConnectGateway(
    private val context: Context,
    private val eventBus: HabitatEventBus? = null
) : HealthConnectGateway {

    private val activatedEmitted = AtomicBoolean(false)

    companion object {
        val READ_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(NutritionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        )
    }

    override fun resolveAvailability(): HealthSdkAvailability =
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthSdkAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthSdkAvailability.UPDATE_REQUIRED
            else -> HealthSdkAvailability.UNAVAILABLE
        }

    override suspend fun readTodaySummary(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        epochDay: Long,
        nowEpochMs: Long
    ): HealthConnectSyncResult {
        val zone = ZoneId.systemDefault()
        val localDateIso = Instant.ofEpochMilli(startOfDayEpochMs).atZone(zone).toLocalDate().toString()
        val snapshot = readDailySnapshot(
            localDateIso = localDateIso,
            startOfDayEpochMs = startOfDayEpochMs,
            endOfDayEpochMs = endOfDayEpochMs,
            nowEpochMs = nowEpochMs,
            zoneId = zone
        )
        return when (snapshot.permissionStatus) {
            HealthPermissionStatus.UNAVAILABLE -> HealthConnectSyncResult.SdkUnavailable
            HealthPermissionStatus.UPDATE_REQUIRED -> HealthConnectSyncResult.ProviderUpdateRequired
            HealthPermissionStatus.MISSING_PERMISSIONS -> HealthConnectSyncResult.PermissionDenied
            HealthPermissionStatus.PARTIAL_PERMISSIONS,
            HealthPermissionStatus.ALL_GRANTED -> HealthConnectSyncResult.Success(
                HealthDailySummary(
                    epochDay = epochDay,
                    steps = snapshot.stepsCount,
                    sleepMinutes = snapshot.sleepMinutes.toLong(),
                    exerciseSessions = snapshot.exerciseSessions.size,
                    avgHeartRateBpm = snapshot.avgHeartRateBpm?.toLong(),
                    nutritionCaloriesKcal = snapshot.nutrition.caloriesKcal,
                    totalCaloriesBurnedKcal = snapshot.totalCaloriesKcal ?: snapshot.activeCaloriesKcal,
                    syncedAtEpochMs = snapshot.syncedAtEpochMs
                )
            )
        }
    }

    override suspend fun readDailySnapshot(
        localDateIso: String,
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): HealthDailySnapshot = withContext(Dispatchers.IO) {
        val availability = resolveAvailability()
        if (availability != HealthSdkAvailability.AVAILABLE) {
            val status = if (availability == HealthSdkAvailability.UPDATE_REQUIRED) {
                HealthPermissionStatus.UPDATE_REQUIRED
            } else {
                HealthPermissionStatus.UNAVAILABLE
            }
            return@withContext HealthDailySnapshot(
                localDateIso = localDateIso,
                syncedAtEpochMs = nowEpochMs,
                availability = availability,
                permissionStatus = status
            )
        }

        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (_: Exception) {
            return@withContext HealthDailySnapshot(
                localDateIso = localDateIso,
                syncedAtEpochMs = nowEpochMs,
                availability = HealthSdkAvailability.UNAVAILABLE,
                permissionStatus = HealthPermissionStatus.UNAVAILABLE
            )
        }

        val granted = try {
            client.permissionController.getGrantedPermissions()
        } catch (_: SecurityException) {
            emptySet()
        } catch (_: RemoteException) {
            emptySet()
        } catch (_: IllegalStateException) {
            emptySet()
        }

        val relevantGranted = READ_PERMISSIONS.intersect(granted)
        val missing = READ_PERMISSIONS - relevantGranted
        if (relevantGranted.isEmpty()) {
            return@withContext HealthDailySnapshot(
                localDateIso = localDateIso,
                syncedAtEpochMs = nowEpochMs,
                availability = availability,
                permissionStatus = HealthPermissionStatus.MISSING_PERMISSIONS,
                grantedPermissions = emptySet(),
                missingPermissions = missing
            )
        }

        if (activatedEmitted.compareAndSet(false, true)) {
            eventBus?.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.HEALTH_CONNECT.name,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.HEALTH_CONNECT
                )
            )
        }

        val permissionStatus = if (missing.isEmpty()) {
            HealthPermissionStatus.ALL_GRANTED
        } else {
            HealthPermissionStatus.PARTIAL_PERMISSIONS
        }

        val timeRange = TimeRangeFilter.between(
            Instant.ofEpochMilli(startOfDayEpochMs),
            Instant.ofEpochMilli(endOfDayEpochMs)
        )
        val sleepRange = TimeRangeFilter.between(
            Instant.ofEpochMilli(startOfDayEpochMs - 12L * 3_600_000L),
            Instant.ofEpochMilli(endOfDayEpochMs)
        )
        val sourcesObserved = mutableSetOf<String>()

        val metricsToAggregate = buildSet<AggregateMetric<*>> {
            if (HealthPermission.getReadPermission(StepsRecord::class) in relevantGranted) {
                add(StepsRecord.COUNT_TOTAL)
            }
            if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in relevantGranted) {
                add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            }
            if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in relevantGranted) {
                add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            }
            if (HealthPermission.getReadPermission(HeartRateRecord::class) in relevantGranted) {
                add(HeartRateRecord.BPM_AVG)
            }
        }

        val aggResult = if (metricsToAggregate.isNotEmpty()) {
            runCatching {
                val res = client.aggregate(
                    AggregateRequest(
                        metrics = metricsToAggregate,
                        timeRangeFilter = timeRange
                    )
                )
                res.dataOrigins.forEach { sourcesObserved += it.packageName }
                res
            }.getOrNull()
        } else {
            null
        }

        val sleepMinutes = if (HealthPermission.getReadPermission(SleepSessionRecord::class) in relevantGranted) {
            runCatching {
                val res = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),
                        timeRangeFilter = sleepRange
                    )
                )
                res.dataOrigins.forEach { sourcesObserved += it.packageName }
                res[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.toInt()?.coerceAtLeast(0) ?: 0
            }.getOrDefault(0)
        } else {
            0
        }

        val stepsCount = aggResult?.get(StepsRecord.COUNT_TOTAL)?.coerceAtLeast(0L) ?: 0L
        val activeCalories = aggResult?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            ?.inKilocalories?.coerceAtLeast(0.0) ?: 0.0
        val totalCalories = aggResult?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            ?.inKilocalories?.coerceAtLeast(0.0)
        val avgHeartRate = aggResult?.get(HeartRateRecord.BPM_AVG)?.toDouble()

        val nutrition = if (HealthPermission.getReadPermission(NutritionRecord::class) in relevantGranted) {
            runCatching {
                val records = readAll(client, NutritionRecord::class, timeRange)
                var calories = 0.0
                var protein = 0.0
                var carbs = 0.0
                var fat = 0.0
                val nutSources = mutableSetOf<String>()
                for (rec in records) {
                    calories += (rec.energy?.inKilocalories ?: 0.0).coerceAtLeast(0.0)
                    protein += (rec.protein?.inGrams ?: 0.0).coerceAtLeast(0.0)
                    carbs += (rec.totalCarbohydrate?.inGrams ?: 0.0).coerceAtLeast(0.0)
                    fat += (rec.totalFat?.inGrams ?: 0.0).coerceAtLeast(0.0)
                    val pkg = rec.metadata.dataOrigin.packageName
                    if (pkg.isNotBlank()) {
                        nutSources += pkg
                        sourcesObserved += pkg
                    }
                }
                DailyNutritionSummary(
                    caloriesKcal = calories,
                    proteinGrams = protein,
                    carbsGrams = carbs,
                    fatGrams = fat,
                    mealEntryCount = records.size,
                    sourcePackages = nutSources
                )
            }.getOrDefault(DailyNutritionSummary())
        } else {
            DailyNutritionSummary()
        }

        val exerciseSessions = if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in relevantGranted) {
            runCatching {
                val records = readAll(client, ExerciseSessionRecord::class, timeRange)
                val mapped = records.map { rec ->
                    val pkg = rec.metadata.dataOrigin.packageName
                    if (pkg.isNotBlank()) sourcesObserved += pkg
                    val startMs = rec.startTime.toEpochMilli()
                    val endMs = rec.endTime.toEpochMilli()
                    val durationMin = Duration.between(rec.startTime, rec.endTime).toMinutes().toInt().coerceAtLeast(0)
                    HealthExerciseSession(
                        recordId = rec.metadata.id.ifBlank { "${pkg}_${startMs}_$endMs" },
                        title = rec.title?.takeIf { it.isNotBlank() },
                        exerciseTypeCode = rec.exerciseType,
                        exerciseTypeLabel = HealthRecoveryEngine.mapExerciseTypeLabel(rec.exerciseType),
                        startEpochMs = startMs,
                        endEpochMs = endMs,
                        durationMinutes = durationMin,
                        sourcePackageName = pkg,
                        caloriesKcal = null,
                        mergedSourcePackages = if (pkg.isNotBlank()) setOf(pkg) else emptySet()
                    )
                }
                HealthRecoveryEngine.deduplicateExerciseSessions(mapped)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        HealthDailySnapshot(
            localDateIso = localDateIso,
            syncedAtEpochMs = nowEpochMs,
            availability = availability,
            permissionStatus = permissionStatus,
            grantedPermissions = relevantGranted,
            missingPermissions = missing,
            stepsCount = stepsCount,
            sleepMinutes = sleepMinutes,
            activeCaloriesKcal = activeCalories,
            totalCaloriesKcal = totalCalories,
            avgHeartRateBpm = avgHeartRate,
            restingHeartRateBpm = null,
            nutrition = nutrition,
            exerciseSessions = exerciseSessions,
            sourcesObserved = sourcesObserved
        )
    }

    private suspend fun <T : Record> readAll(
        client: HealthConnectClient,
        recordType: KClass<T>,
        timeRange: TimeRangeFilter
    ): List<T> = HealthConnectReadLogic.collectAllPages { pageToken ->
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = recordType,
                timeRangeFilter = timeRange,
                pageToken = pageToken
            )
        )
        HealthConnectReadLogic.PageResult(
            records = response.records,
            nextPageToken = response.pageToken
        )
    }
}
