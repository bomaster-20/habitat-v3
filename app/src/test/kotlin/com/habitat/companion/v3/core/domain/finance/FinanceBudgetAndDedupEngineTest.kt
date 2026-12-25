package com.habitat.companion.v3.core.domain.finance

import com.habitat.companion.v3.core.domain.calendar.AutoPassKind
import com.habitat.companion.v3.core.domain.calendar.AutoPassWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceBudgetAndDedupEngineTest {

    private val baseMs = 1_767_004_200_000L

    private fun tx(
        amountMinor: Long,
        currency: String = "EGP",
        direction: FinanceDirection = FinanceDirection.EXPENSE,
        category: FinanceCategory = FinanceCategory.UNCATEGORIZED,
        merchant: String = "Bank",
        channel: FinanceSourceChannel = FinanceSourceChannel.NOTIFICATION,
        offsetMs: Long = 0L,
        dateIso: String = "2026-12-25"
    ): ParsedFinanceTransaction = ParsedFinanceTransaction(
        fingerprintSha256 = FinanceAlertParser.computeFingerprintSha256(
            occurredAtEpochMs = baseMs + offsetMs,
            localDateIso = dateIso,
            currencyCode = currency,
            amountMinor = amountMinor,
            direction = direction,
            sanitizedMerchantLabel = merchant
        ),
        occurredAtEpochMs = baseMs + offsetMs,
        localDateIso = dateIso,
        amountMinor = amountMinor,
        currencyCode = currency,
        direction = direction,
        category = category,
        sanitizedMerchantLabel = merchant,
        providerLabel = "Bank",
        sourceChannel = channel,
        mergedSources = setOf(channel)
    )

    @Test
    fun mergesCrossSourceDuplicateWithinFiveMinutesAndKeepsSeparatePurchasesDistinct() {
        val push = tx(
            amountMinor = 18000L,
            merchant = "Bank",
            category = FinanceCategory.UNCATEGORIZED,
            channel = FinanceSourceChannel.NOTIFICATION,
            offsetMs = 0L
        )
        val sms = tx(
            amountMinor = 18000L,
            merchant = "Sample Cinema",
            category = FinanceCategory.CINEMA_ENTERTAINMENT,
            channel = FinanceSourceChannel.SMS,
            offsetMs = 2L * 60_000L
        )
        val merged = FinanceBudgetAndDedupEngine.deduplicateAndMerge(listOf(push), sms)
        assertTrue(merged.mergedWithExisting)
        assertEquals(1, merged.transactions.size)
        assertEquals(
            setOf(FinanceSourceChannel.NOTIFICATION, FinanceSourceChannel.SMS),
            merged.resultingTransaction.mergedSources
        )
        assertEquals("Sample Cinema", merged.resultingTransaction.sanitizedMerchantLabel)
        assertEquals(FinanceCategory.CINEMA_ENTERTAINMENT, merged.resultingTransaction.category)

        // Second separate coffee 20 minutes later must stay distinct!
        val coffee1 = tx(amountMinor = 6500L, merchant = "Cafe A", offsetMs = 0L)
        val coffee2 = tx(amountMinor = 6500L, merchant = "Cafe A", offsetMs = 20L * 60_000L)
        val separate = FinanceBudgetAndDedupEngine.deduplicateAndMerge(listOf(coffee1), coffee2)
        assertFalse(separate.mergedWithExisting)
        assertEquals(2, separate.transactions.size)
    }

    @Test
    fun isolatesForeignCurrencyExcludesInternalTransfersAndSubtractsRefunds() {
        val txs = listOf(
            tx(amountMinor = 20000L, currency = "EGP", direction = FinanceDirection.EXPENSE, category = FinanceCategory.DINING_CAFE),
            tx(amountMinor = 5000L, currency = "EGP", direction = FinanceDirection.REFUND_REVERSAL),
            tx(amountMinor = 90000L, currency = "EGP", direction = FinanceDirection.TRANSFER_INTERNAL),
            tx(amountMinor = 100000L, currency = "EGP", direction = FinanceDirection.INCOME),
            tx(amountMinor = 1500L, currency = "USD", direction = FinanceDirection.EXPENSE)
        )
        val cfg = FinanceBudgetConfig(dailyCapMinor = 30000L, monthlyCapMinor = 500000L)
        val snap = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(txs, cfg, "2026-12-25", "2026-12")

        assertEquals(20000L, snap.todaySpendMinor)
        assertEquals(5000L, snap.todayRefundMinor)
        assertEquals(15000L, snap.todayNetSpendMinor)
        assertEquals(100000L, snap.todayIncomeMinor)
        assertEquals(mapOf("USD" to 1500L), snap.foreignCurrencySpendMinor)
        assertEquals(15000L, snap.dailyCapRemainingMinor)
        assertEquals(485000L, snap.monthlyCapRemainingMinor)
        assertFalse(snap.isDailyCapExceeded)
        assertTrue(snap.dividendEligible)
    }

    @Test
    fun linksAutoPassWindowAndUpgradesUncategorizedToCinemaEntertainment() {
        val cinemaTx = tx(amountMinor = 18000L, merchant = "Merchant X", offsetMs = 30L * 60_000L)
        val farTx = tx(amountMinor = 18000L, merchant = "Merchant Y", offsetMs = 10L * 60L * 60_000L)
        val window = AutoPassWindow(
            windowKey = "cinema_win_1",
            sourceEventKey = "evt_1",
            title = "Evening Film",
            kind = AutoPassKind.MOVIE_OR_CINEMA,
            eventStartEpochMs = baseMs + 60L * 60_000L,
            eventEndEpochMs = baseMs + 180L * 60_000L,
            passStartEpochMs = baseMs,
            passEndEpochMs = baseMs + 240L * 60_000L,
            matchedKeyword = "cinema",
            isActiveNow = true
        )
        val linked = FinanceBudgetAndDedupEngine.linkAutoPassWindows(
            transactions = listOf(cinemaTx, farTx),
            autoPassWindows = listOf(window),
            toleranceMs = 2L * 60L * 60_000L
        )
        assertEquals("cinema_win_1", linked[0].linkedAutoPassWindowKey)
        assertEquals(FinanceCategory.CINEMA_ENTERTAINMENT, linked[0].category)
        assertNull(linked[1].linkedAutoPassWindowKey)
        assertEquals(FinanceCategory.UNCATEGORIZED, linked[1].category)
    }

    @Test
    fun dividendEligibleFalseWhenNoCapSetOrWhenCapExceeded() {
        val spend = listOf(tx(amountMinor = 40000L, currency = "EGP", direction = FinanceDirection.EXPENSE))

        val unsetCapSnap = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            spend,
            FinanceBudgetConfig(dailyCapMinor = 0L, monthlyCapMinor = 0L),
            "2026-12-25",
            "2026-12"
        )
        assertFalse(unsetCapSnap.dividendEligible)
        assertNull(unsetCapSnap.dailyCapRemainingMinor)
        assertNull(unsetCapSnap.monthlyCapRemainingMinor)

        val exceededSnap = FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
            spend,
            FinanceBudgetConfig(dailyCapMinor = 30000L, monthlyCapMinor = 500000L),
            "2026-12-25",
            "2026-12"
        )
        assertTrue(exceededSnap.isDailyCapExceeded)
        assertFalse(exceededSnap.dividendEligible)
        assertNotNull(exceededSnap.dailyCapRemainingMinor)
        assertEquals(-10000L, exceededSnap.dailyCapRemainingMinor)
    }
}
