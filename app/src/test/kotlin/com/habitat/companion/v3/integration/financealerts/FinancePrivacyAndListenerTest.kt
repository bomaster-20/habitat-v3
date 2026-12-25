package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.finance.FinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetSnapshot
import com.habitat.companion.v3.core.domain.finance.FinanceParseOutcome
import com.habitat.companion.v3.core.domain.finance.FinancePermissionState
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

class FinancePrivacyAndListenerTest {

    private class InMemoryFinanceStore : FinancePreferencesStore {
        val configFlow = MutableStateFlow(FinanceBudgetConfig())
        val txFlow = MutableStateFlow<List<ParsedFinanceTransaction>>(emptyList())
        val ringFlow = MutableStateFlow<Set<String>>(emptySet())
        val lastSmsFlow = MutableStateFlow<Long?>(null)
        val diffKeyFlow = MutableStateFlow<String?>(null)
        val lastListenerFlow = MutableStateFlow<Long?>(null)
        val synTxFlow = MutableStateFlow<List<ParsedFinanceTransaction>>(emptyList())
        val synSnapFlow = MutableStateFlow<FinanceBudgetSnapshot?>(null)

        override val budgetConfig: Flow<FinanceBudgetConfig> = configFlow
        override val sanitizedTransactions: Flow<List<ParsedFinanceTransaction>> = txFlow
        override val seenFingerprintRing: Flow<Set<String>> = ringFlow
        override val lastSmsScanEpochMs: Flow<Long?> = lastSmsFlow
        override val lastSyncDiffKey: Flow<String?> = diffKeyFlow
        override val lastNotificationListenerEventEpochMs: Flow<Long?> = lastListenerFlow
        override val syntheticTransactions: Flow<List<ParsedFinanceTransaction>> = synTxFlow
        override val syntheticSnapshot: Flow<FinanceBudgetSnapshot?> = synSnapFlow

        override suspend fun setBudgetConfig(config: FinanceBudgetConfig) {
            configFlow.value = config
        }

        override suspend fun saveLedgerState(
            transactions: List<ParsedFinanceTransaction>,
            seenFingerprints: Set<String>,
            syncDiffKey: String
        ) {
            txFlow.value = transactions
            ringFlow.value = seenFingerprints
            diffKeyFlow.value = syncDiffKey
        }

        override suspend fun setLastSmsScanEpochMs(epochMs: Long) {
            lastSmsFlow.value = epochMs
        }

        override suspend fun setLastNotificationListenerEventEpochMs(epochMs: Long) {
            lastListenerFlow.value = epochMs
        }

        override suspend fun saveSyntheticState(
            transactions: List<ParsedFinanceTransaction>,
            snapshot: FinanceBudgetSnapshot
        ) {
            synTxFlow.value = transactions
            synSnapFlow.value = snapshot
        }

        override suspend fun clearSyntheticFinanceState(): Int {
            val n = synTxFlow.value.size + if (synSnapFlow.value != null) 1 else 0
            synTxFlow.value = emptyList()
            synSnapFlow.value = null
            return n
        }
    }

    private class FakeFinanceGateway(
        var readSmsGranted: Boolean = true,
        var listenerGranted: Boolean = true
    ) : FinanceAlertsGateway {
        var scanInvocations: Int = 0

        override fun resolvePermissionState(
            notificationListenerEnabledByUser: Boolean,
            smsScanEnabledByUser: Boolean
        ): FinancePermissionState = when {
            notificationListenerEnabledByUser && listenerGranted && smsScanEnabledByUser && readSmsGranted ->
                FinancePermissionState.DUAL_ACTIVE
            notificationListenerEnabledByUser && listenerGranted ->
                FinancePermissionState.NOTIFICATION_LISTENER_ACTIVE
            smsScanEnabledByUser && readSmsGranted ->
                FinancePermissionState.SMS_ACTIVE
            readSmsGranted && !smsScanEnabledByUser ->
                FinancePermissionState.SMS_GRANTED_OPTED_OUT
            else -> FinancePermissionState.ALL_OFF
        }

        override fun isNotificationListenerGranted(): Boolean = listenerGranted
        override fun isReadSmsGranted(): Boolean = readSmsGranted

        override suspend fun scanSmsInboxSince(
            sinceEpochMs: Long,
            zoneId: ZoneId,
            maxMessages: Int
        ): FinanceRawSmsScanBatch {
            scanInvocations++
            return FinanceRawSmsScanBatch.Success(0, 0, emptyList())
        }
    }

    @Test
    fun smsScanDefaultsStrictlyOffAndDoesNotScanWhenDisabled() = runTest {
        val store = InMemoryFinanceStore()
        val gateway = FakeFinanceGateway(readSmsGranted = true)
        val bus = DefaultHabitatEventBus()
        val coordinator = FinanceAlertsSyncCoordinator(store, gateway, bus)

        assertFalse(FinanceBudgetConfig().smsScanEnabled)
        val res = coordinator.scanSmsIfOptedIn(nowEpochMs = 1_767_004_200_000L, zoneId = ZoneId.of("UTC"))
        assertEquals(FinanceSmsScanResult.PermissionDenied, res)
        assertEquals(0, gateway.scanInvocations)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun syncCoordinatorDedupsRepeatedAlertAndMergesCrossSourceWithoutRawText() = runTest {
        val store = InMemoryFinanceStore()
        val gateway = FakeFinanceGateway()
        val bus = DefaultHabitatEventBus()
        val emitted = mutableListOf<HabitatEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            bus.events.collect { emitted += it }
        }
        val coordinator = FinanceAlertsSyncCoordinator(store, gateway, bus)
        val ts = 1_767_004_200_000L
        val zone = ZoneId.of("Africa/Cairo")

        val parsedPush = (FinanceAlertParser.parse(
            "SyntheticBank",
            "Paid EGP 250.00 at Sample Store ending in 0000",
            FinanceSourceChannel.NOTIFICATION,
            ts,
            zone
        ) as FinanceParseOutcome.Parsed).transaction

        val first = coordinator.ingestTransaction(parsedPush, nowEpochMs = ts, zoneId = zone)
        assertTrue(first.accepted)
        assertTrue(first.emittedBusEvent)

        // Exact repeat is suppressed via seenFingerprintRing + diffKey
        val repeat = coordinator.ingestTransaction(parsedPush, nowEpochMs = ts, zoneId = zone)
        assertFalse(repeat.accepted)
        assertFalse(repeat.emittedBusEvent)

        // Delayed SMS twin merges into the single record cleanly
        val parsedSms = (FinanceAlertParser.parse(
            "SyntheticBank",
            "Charged 250.00 EGP at Sample Store",
            FinanceSourceChannel.SMS,
            ts + 90_000L,
            zone
        ) as FinanceParseOutcome.Parsed).transaction
        val merged = coordinator.ingestTransaction(parsedSms, nowEpochMs = ts + 90_000L, zoneId = zone)
        assertTrue(merged.mergedWithExisting)
        assertEquals(1, store.txFlow.value.size)
        assertEquals(
            setOf(FinanceSourceChannel.NOTIFICATION, FinanceSourceChannel.SMS),
            store.txFlow.value.first().mergedSources
        )
        assertTrue(emitted.any { it is HabitatEvent.FinanceLedgerUpdated && it.netDeltaMinorUnits == -25000L })
        assertTrue(emitted.none { it.toString().contains("ending in 0000") })
        job.cancel()
    }

    @Test
    fun manifestExportsNotificationListenerWithBindPermission() {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        val manifest = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate AndroidManifest.xml from ${File(".").absolutePath}")
        val xml = manifest.readText()
        val serviceBlock = xml.substringAfter("FinanceAlertNotificationListenerService")
            .substringBefore("</service>")
        assertTrue(serviceBlock.contains("""android:exported="true""""))
        assertTrue(serviceBlock.contains("""android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE""""))
        assertFalse(xml.contains("android.permission.RECEIVE_SMS"))
    }
}
