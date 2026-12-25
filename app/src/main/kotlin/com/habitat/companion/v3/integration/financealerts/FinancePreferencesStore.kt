package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetSnapshot
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Wave 9 Finance Alerts (`habitat_finance` DataStore).
 * Keeps `HabitatDatabase` frozen at `version = 6`.
 *
 * Strictly zero raw SMS/notification text, sender phone numbers, IBANs, OTP codes, or card digits.
 */
interface FinancePreferencesStore {
    val budgetConfig: Flow<FinanceBudgetConfig>
    val sanitizedTransactions: Flow<List<ParsedFinanceTransaction>>
    val seenFingerprintRing: Flow<Set<String>>
    val lastSmsScanEpochMs: Flow<Long?>
    val lastSyncDiffKey: Flow<String?>
    val lastNotificationListenerEventEpochMs: Flow<Long?>

    /** In-memory synthetic Dev Lab state (never persisted into real user DataStore). */
    val syntheticTransactions: Flow<List<ParsedFinanceTransaction>>
    val syntheticSnapshot: Flow<FinanceBudgetSnapshot?>

    suspend fun setBudgetConfig(config: FinanceBudgetConfig)
    suspend fun saveLedgerState(
        transactions: List<ParsedFinanceTransaction>,
        seenFingerprints: Set<String>,
        syncDiffKey: String
    )
    suspend fun setLastSmsScanEpochMs(epochMs: Long)
    suspend fun setLastNotificationListenerEventEpochMs(epochMs: Long)

    suspend fun saveSyntheticState(
        transactions: List<ParsedFinanceTransaction>,
        snapshot: FinanceBudgetSnapshot
    )
    suspend fun clearSyntheticFinanceState(): Int
}
