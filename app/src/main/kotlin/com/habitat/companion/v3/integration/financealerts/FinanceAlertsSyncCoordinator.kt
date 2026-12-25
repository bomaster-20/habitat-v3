package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.calendar.AutoPassKind
import com.habitat.companion.v3.core.domain.calendar.AutoPassWindow
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.finance.FinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetAndDedupEngine
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetSnapshot
import com.habitat.companion.v3.core.domain.finance.FinanceDirection
import com.habitat.companion.v3.core.domain.finance.FinanceIngestionOutcome
import com.habitat.companion.v3.core.domain.finance.FinanceParseOutcome
import com.habitat.companion.v3.core.domain.finance.FinancePermissionState
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Coordinates Wave 9 on-device finance alert ingestion, cross-source SMS + Notification
 * deduplication (`±5m`), Wave 5 Cinema/Booking `AutoPassWindow` cross-check linking,
 * minor-unit budget evaluation, deduped `HabitatEventBus` emission, and Dev Lab simulations.
 *
 * Strictly zero raw message retention and zero outbound network calls.
 */
class FinanceAlertsSyncCoordinator(
    private val preferencesStore: FinancePreferencesStore,
    private val gateway: FinanceAlertsGateway,
    private val eventBus: HabitatEventBus,
    private val repository: HabitatRepository? = null,
    private val autoPassWindowsProvider: suspend () -> List<AutoPassWindow> = { emptyList() }
) {
    private val activationEmitted = AtomicBoolean(false)
    private val cachedAutoPassWindows = AtomicReference<List<AutoPassWindow>>(emptyList())

    fun updateCachedAutoPassWindows(windows: List<AutoPassWindow>) {
        cachedAutoPassWindows.set(windows)
    }

    suspend fun currentPermissionState(): FinancePermissionState {
        val config = preferencesStore.budgetConfig.first()
        return gateway.resolvePermissionState(
            notificationListenerEnabledByUser = config.notificationListenerEnabled,
            smsScanEnabledByUser = config.smsScanEnabled
        )
    }

    suspend fun isNotificationListenerEnabledByUser(): Boolean =
        preferencesStore.budgetConfig.first().notificationListenerEnabled

    suspend fun updateBudgetConfig(config: FinanceBudgetConfig) {
        preferencesStore.setBudgetConfig(config)
    }

    suspend fun ingestTransaction(
        tx: ParsedFinanceTransaction,
        autoPassWindows: List<AutoPassWindow>? = null,
        nowEpochMs: Long = tx.occurredAtEpochMs,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FinanceIngestionOutcome {
        val config = preferencesStore.budgetConfig.first()
        val existing = preferencesStore.sanitizedTransactions.first()
        val seenRing = preferencesStore.seenFingerprintRing.first().toMutableSet()

        val resolvedWindows = resolveWindows(autoPassWindows)
        val mergeResult = FinanceBudgetAndDedupEngine.deduplicateAndMerge(existing, tx)
        val linked = FinanceBudgetAndDedupEngine.linkAutoPassWindows(
            transactions = mergeResult.transactions,
            autoPassWindows = resolvedWindows,
            toleranceMs = config.autoPassMatchToleranceMs,
            enabled = config.cinemaAutoPassCrossCheckEnabled
        )
        val trimmed = FinanceBudgetAndDedupEngine.trimRetention(linked, nowEpochMs)

        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val snapshot = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            transactions = trimmed,
            config = config,
            localDateIso = localDate.toString(),
            monthKeyIso = localDate.toString().take(7)
        )

        val isExactRingRepeat = tx.fingerprintSha256 in seenRing &&
            mergeResult.mergedWithExisting &&
            tx.sourceChannel in existing.firstOrNull {
                FinanceBudgetAndDedupEngine.isSameTransaction(it, tx)
            }?.mergedSources.orEmpty()

        seenRing += tx.fingerprintSha256
        val prevDiffKey = preferencesStore.lastSyncDiffKey.first()
        val nextDiffKey = FinanceBudgetAndDedupEngine.computeSyncDiffKey(trimmed, snapshot)
        val shouldEmit = !isExactRingRepeat && nextDiffKey != prevDiffKey

        preferencesStore.saveLedgerState(
            transactions = trimmed,
            seenFingerprints = seenRing,
            syncDiffKey = nextDiffKey
        )
        if (tx.sourceChannel == FinanceSourceChannel.NOTIFICATION) {
            preferencesStore.setLastNotificationListenerEventEpochMs(nowEpochMs)
        }
        emitActivationOnce(nowEpochMs)

        val insertedLegacy = !mergeResult.mergedWithExisting
        if (insertedLegacy) {
            repository?.saveTransactionIfUnique(FinanceBudgetAndDedupEngine.toLegacyParsedTransaction(tx))
        }

        if (shouldEmit) {
            val delta = when (tx.direction) {
                FinanceDirection.EXPENSE -> -tx.amountMinor
                FinanceDirection.INCOME,
                FinanceDirection.REFUND_REVERSAL -> tx.amountMinor
                FinanceDirection.TRANSFER_INTERNAL -> 0L
            }
            eventBus.tryEmit(
                HabitatEvent.FinanceLedgerUpdated(
                    insertedCount = if (mergeResult.mergedWithExisting) 0 else 1,
                    netDeltaMinorUnits = if (mergeResult.mergedWithExisting) 0L else delta,
                    currencyCode = tx.currencyCode,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.FINANCE
                )
            )
        }

        val updatedTx = trimmed.firstOrNull {
            FinanceBudgetAndDedupEngine.isSameTransaction(it, mergeResult.resultingTransaction)
        } ?: mergeResult.resultingTransaction

        return FinanceIngestionOutcome(
            accepted = !isExactRingRepeat,
            mergedWithExisting = mergeResult.mergedWithExisting,
            transaction = updatedTx,
            snapshot = snapshot,
            emittedBusEvent = shouldEmit
        )
    }

    /**
     * Scans SMS inbox ONLY when BOTH `budgetConfig.smsScanEnabled == true` AND `READ_SMS` is granted.
     * Returns clean opted-out/permission-denied result without touching `Telephony.Sms.Inbox` otherwise.
     */
    suspend fun scanSmsIfOptedIn(
        autoPassWindows: List<AutoPassWindow>? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        explicitOptInOverride: Boolean? = null
    ): FinanceSmsScanResult {
        val config = preferencesStore.budgetConfig.first()
        val optedIn = explicitOptInOverride ?: config.smsScanEnabled
        if (!optedIn || !gateway.isReadSmsGranted()) {
            return FinanceSmsScanResult.PermissionDenied
        }

        val lastScan = preferencesStore.lastSmsScanEpochMs.first()
        val sinceMs = lastScan ?: (nowEpochMs - FinanceAlertsGateway.DEFAULT_INITIAL_LOOKBACK_MS)
        val batch = gateway.scanSmsInboxSince(sinceEpochMs = sinceMs, zoneId = zoneId)
        return when (batch) {
            FinanceRawSmsScanBatch.PermissionDenied -> FinanceSmsScanResult.PermissionDenied
            is FinanceRawSmsScanBatch.Error -> FinanceSmsScanResult.Error(batch.message)
            is FinanceRawSmsScanBatch.Success -> {
                var inserted = 0
                var duplicates = 0
                val windows = resolveWindows(autoPassWindows)
                for (tx in batch.transactions) {
                    val outcome = ingestTransaction(
                        tx = tx,
                        autoPassWindows = windows,
                        nowEpochMs = nowEpochMs,
                        zoneId = zoneId
                    )
                    if (!outcome.mergedWithExisting && outcome.accepted) {
                        inserted++
                    } else {
                        duplicates++
                    }
                }
                preferencesStore.setLastSmsScanEpochMs(nowEpochMs)
                FinanceSmsScanResult.Success(
                    scannedCount = batch.scannedCount,
                    parsedCount = batch.transactions.size,
                    insertedCount = inserted,
                    duplicatesSkipped = duplicates
                )
            }
        }
    }

    suspend fun refreshBudgetSnapshot(
        autoPassWindows: List<AutoPassWindow>? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FinanceBudgetSnapshot {
        val config = preferencesStore.budgetConfig.first()
        val existing = preferencesStore.sanitizedTransactions.first()
        val linked = FinanceBudgetAndDedupEngine.linkAutoPassWindows(
            transactions = existing,
            autoPassWindows = resolveWindows(autoPassWindows),
            toleranceMs = config.autoPassMatchToleranceMs,
            enabled = config.cinemaAutoPassCrossCheckEnabled
        )
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            transactions = linked,
            config = config,
            localDateIso = localDate.toString(),
            monthKeyIso = localDate.toString().take(7)
        )
    }

    // --- Isolated In-Memory Dev Lab Simulations (never touch real user DataStore/Room) ---

    suspend fun simulateFinanceAlertParse(
        syntheticSampleKind: String = "DUAL_CHANNEL_CINEMA",
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val notifSample = when (syntheticSampleKind.uppercase()) {
            "ARABIC_DIGIT" -> "SyntheticBank" to "تم خصم مبلغ ١٥٠٫٥٠ جنيه لدى Merchant X"
            else -> "SyntheticBank" to "Paid EGP 180.00 at VOX Cinemas ending in 0000 ref REF12345"
        }
        val smsSample = when (syntheticSampleKind.uppercase()) {
            "ARABIC_DIGIT" -> "SyntheticBank" to "تم خصم مبلغ ١٥٠٫٥٠ جنيه لدى Merchant X"
            else -> "SyntheticBank" to "Your card was charged 180.00 EGP at VOX Cinemas ending in 0000"
        }
        val otpSample = "SyntheticBank" to "Your OTP verification code for EGP 999.00 is 123456"

        val notifOutcome = FinanceAlertParser.parse(
            senderOrPackage = notifSample.first,
            rawText = notifSample.second,
            sourceChannel = FinanceSourceChannel.NOTIFICATION,
            occurredAtEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        val smsOutcome = FinanceAlertParser.parse(
            senderOrPackage = smsSample.first,
            rawText = smsSample.second,
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = nowEpochMs + 60_000L,
            zoneId = zoneId
        )
        val otpOutcome = FinanceAlertParser.parse(
            senderOrPackage = otpSample.first,
            rawText = otpSample.second,
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = nowEpochMs,
            zoneId = zoneId
        )

        var list = emptyList<ParsedFinanceTransaction>()
        var merged = false
        if (notifOutcome is FinanceParseOutcome.Parsed) {
            list = FinanceBudgetAndDedupEngine.deduplicateAndMerge(list, notifOutcome.transaction).transactions
        }
        if (smsOutcome is FinanceParseOutcome.Parsed) {
            val res = FinanceBudgetAndDedupEngine.deduplicateAndMerge(list, smsOutcome.transaction)
            list = res.transactions
            merged = res.mergedWithExisting
        }

        val syntheticWindow = AutoPassWindow(
            windowKey = "devlab_cinema_window",
            sourceEventKey = "devlab_cinema_event",
            title = "Synthetic Screening",
            kind = AutoPassKind.MOVIE_OR_CINEMA,
            eventStartEpochMs = nowEpochMs + 30L * 60_000L,
            eventEndEpochMs = nowEpochMs + 150L * 60_000L,
            passStartEpochMs = nowEpochMs - 30L * 60_000L,
            passEndEpochMs = nowEpochMs + 210L * 60_000L,
            matchedKeyword = "cinema",
            isActiveNow = true
        )
        val linked = FinanceBudgetAndDedupEngine.linkAutoPassWindows(list, listOf(syntheticWindow))
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val cfg = FinanceBudgetConfig(dailyCapMinor = 500_00L, monthlyCapMinor = 5_000_00L)
        val snapshot = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            transactions = linked,
            config = cfg,
            localDateIso = localDate.toString(),
            monthKeyIso = localDate.toString().take(7)
        )
        preferencesStore.saveSyntheticState(linked, snapshot)

        val first = linked.firstOrNull()
        return DevLabActionResult.Success(
            summary = "Simulated finance parse: merged=$merged, otpSkipped=${otpOutcome is FinanceParseOutcome.Skipped}, cinemaMatched=${snapshot.matchedCinemaEventCount}",
            details = mapOf(
                "sampleKind" to syntheticSampleKind,
                "transactionCount" to linked.size.toString(),
                "mergedCrossSource" to merged.toString(),
                "mergedSources" to (first?.mergedSources?.joinToString(",") { it.name }.orEmpty()),
                "amountMinor" to (first?.amountMinor?.toString().orEmpty()),
                "sanitizedMerchant" to (first?.sanitizedMerchantLabel.orEmpty()),
                "otpSkipReason" to ((otpOutcome as? FinanceParseOutcome.Skipped)?.reason?.name.orEmpty()),
                "cinemaWindowKey" to (first?.linkedAutoPassWindowKey.orEmpty())
            )
        )
    }

    suspend fun simulateFinanceBudgetCheck(
        dailyCapMinor: Long = 500_00L,
        monthlyCapMinor: Long = 5_000_00L,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val currentSynthetic = preferencesStore.syntheticTransactions.first()
        val txs = currentSynthetic.ifEmpty { preferencesStore.sanitizedTransactions.first() }
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val cfg = FinanceBudgetConfig(dailyCapMinor = dailyCapMinor, monthlyCapMinor = monthlyCapMinor)
        val snapshot = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            transactions = txs,
            config = cfg,
            localDateIso = localDate.toString(),
            monthKeyIso = localDate.toString().take(7)
        )
        return DevLabActionResult.Success(
            summary = "Budget check (${snapshot.currencyCode}): todayNet=${snapshot.todayNetSpendMinor} monthlyNet=${snapshot.monthlyNetSpendMinor} dividendEligible=${snapshot.dividendEligible}",
            details = mapOf(
                "currencyCode" to snapshot.currencyCode,
                "todayNetSpendMinor" to snapshot.todayNetSpendMinor.toString(),
                "monthlyNetSpendMinor" to snapshot.monthlyNetSpendMinor.toString(),
                "dividendEligible" to snapshot.dividendEligible.toString(),
                "matchedCinemaEventCount" to snapshot.matchedCinemaEventCount.toString(),
                "isDailyCapExceeded" to snapshot.isDailyCapExceeded.toString(),
                "isMonthlyCapExceeded" to snapshot.isMonthlyCapExceeded.toString()
            )
        )
    }

    private suspend fun resolveWindows(explicit: List<AutoPassWindow>?): List<AutoPassWindow> {
        if (explicit != null) return explicit
        val cached = cachedAutoPassWindows.get()
        if (cached.isNotEmpty()) return cached
        return runCatching { autoPassWindowsProvider() }.getOrDefault(emptyList())
    }

    private fun emitActivationOnce(nowEpochMs: Long) {
        if (activationEmitted.compareAndSet(false, true)) {
            eventBus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.FINANCE_ALERTS.name,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
    }
}
