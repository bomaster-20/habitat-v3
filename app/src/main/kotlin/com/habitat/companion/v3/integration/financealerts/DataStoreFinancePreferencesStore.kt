package com.habitat.companion.v3.integration.financealerts

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetAndDedupEngine
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetSnapshot
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatFinanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "habitat_finance"
)

/**
 * Isolated `habitat_finance` DataStore persisting budget caps, opt-in flags
 * (`smsScanEnabled = false` strictly default), sanitized transaction summaries (max 500),
 * bounded fingerprint ring (max 500), and sync cursors.
 *
 * Keeps `HabitatDatabase` frozen at `version = 6`.
 * Synthetic Dev Lab state stays strictly in memory and never touches user DataStore keys.
 */
class DataStoreFinancePreferencesStore(
    private val context: Context
) : FinancePreferencesStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val syntheticTransactionsState = MutableStateFlow<List<ParsedFinanceTransaction>>(emptyList())
    private val syntheticSnapshotState = MutableStateFlow<FinanceBudgetSnapshot?>(null)

    private object Keys {
        val BUDGET_CONFIG_JSON = stringPreferencesKey("budget_config_json")
        val TRANSACTIONS_JSON = stringPreferencesKey("sanitized_transactions_json")
        val FINGERPRINT_RING_JSON = stringPreferencesKey("seen_fingerprint_ring_json")
        val LAST_SMS_SCAN_MS = longPreferencesKey("last_sms_scan_epoch_ms")
        val LAST_SYNC_DIFF_KEY = stringPreferencesKey("last_sync_diff_key")
        val LAST_LISTENER_EVENT_MS = longPreferencesKey("last_notification_listener_event_epoch_ms")
    }

    override val budgetConfig: Flow<FinanceBudgetConfig> =
        context.habitatFinanceDataStore.data.map { prefs ->
            prefs[Keys.BUDGET_CONFIG_JSON]?.let { raw ->
                runCatching { json.decodeFromString<FinanceBudgetConfig>(raw) }.getOrNull()
            } ?: FinanceBudgetConfig()
        }

    override val sanitizedTransactions: Flow<List<ParsedFinanceTransaction>> =
        context.habitatFinanceDataStore.data.map { prefs ->
            decodeTransactions(prefs[Keys.TRANSACTIONS_JSON])
        }

    override val seenFingerprintRing: Flow<Set<String>> =
        context.habitatFinanceDataStore.data.map { prefs ->
            decodeStringList(prefs[Keys.FINGERPRINT_RING_JSON]).toSet()
        }

    override val lastSmsScanEpochMs: Flow<Long?> =
        context.habitatFinanceDataStore.data.map { it[Keys.LAST_SMS_SCAN_MS] }

    override val lastSyncDiffKey: Flow<String?> =
        context.habitatFinanceDataStore.data.map { it[Keys.LAST_SYNC_DIFF_KEY] }

    override val lastNotificationListenerEventEpochMs: Flow<Long?> =
        context.habitatFinanceDataStore.data.map { it[Keys.LAST_LISTENER_EVENT_MS] }

    override val syntheticTransactions: Flow<List<ParsedFinanceTransaction>> =
        syntheticTransactionsState

    override val syntheticSnapshot: Flow<FinanceBudgetSnapshot?> =
        syntheticSnapshotState

    override suspend fun setBudgetConfig(config: FinanceBudgetConfig) {
        val sanitized = config.copy(
            dailyCapMinor = config.dailyCapMinor.coerceAtLeast(0L),
            monthlyCapMinor = config.monthlyCapMinor.coerceAtLeast(0L),
            categoryMonthlyCapsMinor = config.categoryMonthlyCapsMinor.mapValues { (_, v) -> v.coerceAtLeast(0L) },
            autoPassMatchToleranceMs = config.autoPassMatchToleranceMs.coerceAtLeast(0L),
            primaryCurrencyCode = config.primaryCurrencyCode.trim().uppercase().ifEmpty { "EGP" }
        )
        context.habitatFinanceDataStore.edit { prefs ->
            prefs[Keys.BUDGET_CONFIG_JSON] = json.encodeToString(sanitized)
        }
    }

    override suspend fun saveLedgerState(
        transactions: List<ParsedFinanceTransaction>,
        seenFingerprints: Set<String>,
        syncDiffKey: String
    ) {
        val boundedTxs = transactions.take(FinanceBudgetAndDedupEngine.MAX_STORED_TRANSACTIONS)
        val boundedRing = seenFingerprints.toList()
            .takeLast(FinanceBudgetAndDedupEngine.MAX_FINGERPRINT_RING)
        context.habitatFinanceDataStore.edit { prefs ->
            prefs[Keys.TRANSACTIONS_JSON] = json.encodeToString(boundedTxs)
            prefs[Keys.FINGERPRINT_RING_JSON] = json.encodeToString(boundedRing)
            prefs[Keys.LAST_SYNC_DIFF_KEY] = syncDiffKey
        }
    }

    override suspend fun setLastSmsScanEpochMs(epochMs: Long) {
        context.habitatFinanceDataStore.edit { prefs ->
            prefs[Keys.LAST_SMS_SCAN_MS] = epochMs
        }
    }

    override suspend fun setLastNotificationListenerEventEpochMs(epochMs: Long) {
        context.habitatFinanceDataStore.edit { prefs ->
            prefs[Keys.LAST_LISTENER_EVENT_MS] = epochMs
        }
    }

    override suspend fun saveSyntheticState(
        transactions: List<ParsedFinanceTransaction>,
        snapshot: FinanceBudgetSnapshot
    ) {
        syntheticTransactionsState.value = transactions
        syntheticSnapshotState.value = snapshot
    }

    override suspend fun clearSyntheticFinanceState(): Int {
        val clearedCount = syntheticTransactionsState.value.size +
            if (syntheticSnapshotState.value != null) 1 else 0
        syntheticTransactionsState.value = emptyList()
        syntheticSnapshotState.value = null
        return clearedCount
    }

    private fun decodeTransactions(raw: String?): List<ParsedFinanceTransaction> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ParsedFinanceTransaction>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
    }
}
