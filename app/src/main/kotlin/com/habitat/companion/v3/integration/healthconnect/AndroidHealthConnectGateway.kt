package com.habitat.companion.v3.integration.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.habitat.companion.v3.core.domain.integration.HealthDailySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import kotlin.reflect.KClass

/**
 * Foreground-only Health Connect 1.1.0 stable adapter (ADR-0002).
 *
 * Strict guarantees:
 * - Checks HealthConnectClient.getSdkStatus(context) before client access.
 * - Uses ONLY read permissions (ZERO READ_HEALTH_DATA_IN_BACKGROUND, ZERO WRITE_*).
 * - Paginates all record queries via pageToken and sums StepsRecord.count as Long.
 */
class AndroidHealthConnectGateway(
    private val context: Context
) : HealthConnectGateway {

    companion object {
        val READ_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(NutritionRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
        )
    }

    override suspend fun readTodaySummary(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        epochDay: Long,
        nowEpochMs: Long
    ): HealthConnectSyncResult = withContext(Dispatchers.IO) {
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_UNAVAILABLE -> return@withContext HealthConnectSyncResult.SdkUnavailable
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                return@withContext HealthConnectSyncResult.ProviderUpdateRequired
            HealthConnectClient.SDK_AVAILABLE -> Unit
            else -> return@withContext HealthConnectSyncResult.SdkUnavailable
        }

        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (ex: Exception) {
            return@withContext HealthConnectSyncResult.Error(ex.message ?: "Unable to initialize Health Connect")
        }

        val granted = try {
            client.permissionController.getGrantedPermissions()
        } catch (_: SecurityException) {
            return@withContext HealthConnectSyncResult.PermissionDenied
        } catch (ex: Exception) {
            return@withContext HealthConnectSyncResult.Error(ex.message ?: "Permission check failed")
        }

        if (READ_PERMISSIONS.none { it in granted }) {
            return@withContext HealthConnectSyncResult.PermissionDenied
        }

        val timeRange = TimeRangeFilter.between(
            Instant.ofEpochMilli(startOfDayEpochMs),
            Instant.ofEpochMilli(endOfDayEpochMs)
        )

        try {
            val steps = if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
                val records = readAll(client, StepsRecord::class, timeRange)
                HealthConnectReadLogic.sumStepsLong(records.map { it.count })
            } else 0L

            val sleepMinutes = if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
                val sleepRange = TimeRangeFilter.between(
                    Instant.ofEpochMilli(startOfDayEpochMs - 12L * 3_600_000L),
                    Instant.ofEpochMilli(endOfDayEpochMs)
                )
                readAll(client, SleepSessionRecord::class, sleepRange).sumOf { session ->
                    Duration.between(session.startTime, session.endTime).toMinutes().coerceAtLeast(0L)
                }
            } else 0L

            val exercises = if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
                readAll(client, ExerciseSessionRecord::class, timeRange).size
            } else 0

            val avgHr = if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) {
                val samples = readAll(client, HeartRateRecord::class, timeRange)
                    .flatMap { rec -> rec.samples.map { it.beatsPerMinute } }
                HealthConnectReadLogic.avgHeartRateOrNull(samples)
            } else null

            val nutritionKcal = if (HealthPermission.getReadPermission(NutritionRecord::class) in granted) {
                readAll(client, NutritionRecord::class, timeRange)
                    .sumOf { (it.energy?.inKilocalories ?: 0.0).coerceAtLeast(0.0) }
            } else 0.0

            val burnedKcal = if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted) {
                readAll(client, TotalCaloriesBurnedRecord::class, timeRange)
                    .sumOf { it.energy.inKilocalories.coerceAtLeast(0.0) }
            } else 0.0

            HealthConnectSyncResult.Success(
                HealthDailySummary(
                    epochDay = epochDay,
                    steps = steps,
                    sleepMinutes = sleepMinutes,
                    exerciseSessions = exercises,
                    avgHeartRateBpm = avgHr,
                    nutritionCaloriesKcal = nutritionKcal,
                    totalCaloriesBurnedKcal = burnedKcal,
                    syncedAtEpochMs = nowEpochMs
                )
            )
        } catch (_: SecurityException) {
            HealthConnectSyncResult.PermissionDenied
        } catch (ex: Exception) {
            HealthConnectSyncResult.Error(ex.message ?: "Unable to read Health Connect records")
        }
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
