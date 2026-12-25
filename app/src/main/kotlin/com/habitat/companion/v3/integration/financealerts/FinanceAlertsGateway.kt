package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.finance.FinancePermissionState
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import java.time.ZoneId

/**
 * Pure opt-in on-device finance gateway contract (replaces dormant `FinanceAlertsPort.kt`).
 * Zero network calls, zero raw message persistence.
 */
interface FinanceAlertsGateway {
    fun resolvePermissionState(
        notificationListenerEnabledByUser: Boolean,
        smsScanEnabledByUser: Boolean
    ): FinancePermissionState

    fun isNotificationListenerGranted(): Boolean
    fun isReadSmsGranted(): Boolean

    suspend fun scanSmsInboxSince(
        sinceEpochMs: Long,
        zoneId: ZoneId,
        maxMessages: Int = DEFAULT_MAX_SCAN_MESSAGES
    ): FinanceRawSmsScanBatch

    companion object {
        const val DEFAULT_MAX_SCAN_MESSAGES: Int = 250
        const val DEFAULT_INITIAL_LOOKBACK_MS: Long = 7L * 86_400_000L
    }
}

sealed interface FinanceRawSmsScanBatch {
    data object PermissionDenied : FinanceRawSmsScanBatch
    data class Success(
        val scannedCount: Int,
        val skippedCount: Int,
        val transactions: List<ParsedFinanceTransaction>
    ) : FinanceRawSmsScanBatch
    data class Error(val message: String) : FinanceRawSmsScanBatch
}
