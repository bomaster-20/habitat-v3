package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.integration.HealthDailySummary

sealed interface HealthConnectSyncResult {
    data object SdkUnavailable : HealthConnectSyncResult
    data object ProviderUpdateRequired : HealthConnectSyncResult
    data object PermissionDenied : HealthConnectSyncResult
    data class Success(val summary: HealthDailySummary) : HealthConnectSyncResult
    data class Error(val message: String) : HealthConnectSyncResult
}

/**
 * Pure foreground-only Health Connect 1.1.0 read contract (ADR-0002).
 * ZERO background permissions and ZERO write methods.
 */
interface HealthConnectGateway {
    suspend fun readTodaySummary(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long,
        epochDay: Long,
        nowEpochMs: Long
    ): HealthConnectSyncResult
}
