package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthPermissionStatus
import com.habitat.companion.v3.core.domain.health.HealthSdkAvailability
import com.habitat.companion.v3.core.domain.integration.HealthDailySummary
import java.time.ZoneId

sealed interface HealthConnectSyncResult {
    data object SdkUnavailable : HealthConnectSyncResult
    data object ProviderUpdateRequired : HealthConnectSyncResult
    data object PermissionDenied : HealthConnectSyncResult
    data class Success(val summary: HealthDailySummary) : HealthConnectSyncResult
    data class Error(val message: String) : HealthConnectSyncResult
}

/**
 * Pure foreground-only, strictly read-only Health Connect 1.1.0 contract (ADR-0002).
 * ZERO background permissions and ZERO write methods (`insertRecords`/`updateRecords`/`deleteRecords`).
 */
interface HealthConnectGateway {
    suspend fun readTodaySummary(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        epochDay: Long,
        nowEpochMs: Long
    ): HealthConnectSyncResult

    fun resolveAvailability(): HealthSdkAvailability = HealthSdkAvailability.UNAVAILABLE

    suspend fun readDailySnapshot(
        localDateIso: String,
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): HealthDailySnapshot = HealthDailySnapshot(
        localDateIso = localDateIso,
        syncedAtEpochMs = nowEpochMs,
        availability = resolveAvailability(),
        permissionStatus = HealthPermissionStatus.UNAVAILABLE
    )
}
