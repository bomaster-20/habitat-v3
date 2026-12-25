package com.habitat.companion.v3.core.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EgyptFinanceAlertParserTest {

    private val baseTs = 1_767_004_000_000L // aligned cleanly inside a 10-minute bucket

    @Test
    fun positive_cibArabicWithArabicIndicDigits() {
        val tx = EgyptFinanceAlertParser.parse(
            sender = "CIB",
            body = "تم خصم مبلغ ٢٥٠٫٥٠ جنيه من بطاقة **١٢٣٤ لدى صيدلية العزبي",
            timestampEpochMs = baseTs
        )
        assertNotNull(tx)
        assertEquals(FinanceSource.CIB_ARABIC, tx!!.source)
        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(25050L, tx.amountMinorUnits)
        assertEquals("EGP", tx.currency)
    }

    @Test
    fun positive_instapayCreditAndDebit() {
        val credit = EgyptFinanceAlertParser.parse(
            sender = "InstaPay",
            body = "تم استلام Instant Payment بمبلغ 600.00 EGP من طرف Study Group",
            timestampEpochMs = baseTs
        )
        assertNotNull(credit)
        assertEquals(FinanceSource.INSTAPAY, credit!!.source)
        assertEquals(TransactionDirection.CREDIT, credit.direction)
        assertEquals(60000L, credit.amountMinorUnits)

        val debit = EgyptFinanceAlertParser.parse(
            sender = "InstaPay",
            body = "Instant Payment sent of EGP 125.25 to Metro Market",
            timestampEpochMs = baseTs
        )
        assertNotNull(debit)
        assertEquals(FinanceSource.INSTAPAY, debit!!.source)
        assertEquals(TransactionDirection.DEBIT, debit.direction)
        assertEquals(12525L, debit.amountMinorUnits)
    }

    @Test
    fun positive_teldaSpend() {
        val tx = EgyptFinanceAlertParser.parse(
            sender = "Telda",
            body = "Paid EGP 85,50 at Espresso Lab using your Telda card.",
            timestampEpochMs = baseTs
        )
        assertNotNull(tx)
        assertEquals(FinanceSource.TELDA, tx!!.source)
        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(8550L, tx.amountMinorUnits)
    }

    @Test
    fun positive_myCibDebitAlert() {
        val tx = EgyptFinanceAlertParser.parse(
            sender = "myCIB",
            body = "Your card was charged EGP 1,240.75 at Medical Bookshop.",
            timestampEpochMs = baseTs
        )
        assertNotNull(tx)
        assertEquals(FinanceSource.MY_CIB, tx!!.source)
        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(124075L, tx.amountMinorUnits)
    }

    @Test
    fun positive_nbePhoneCashWalletAlert() {
        val tx = EgyptFinanceAlertParser.parse(
            sender = "NBE PhoneCash",
            body = "تم تحويل مبلغ 300.00 جنيه إلى محفظة فون كاش",
            timestampEpochMs = baseTs
        )
        assertNotNull(tx)
        assertEquals(FinanceSource.NBE_PHONE_CASH, tx!!.source)
        assertEquals(TransactionDirection.DEBIT, tx.direction)
        assertEquals(30000L, tx.amountMinorUnits)
    }

    @Test
    fun negative_rejectsOtpDeclineInsufficientFundsPromoAndBalanceOnly() {
        assertNull(
            EgyptFinanceAlertParser.parse(
                "CIB",
                "رمز التحقق OTP لمعاملة بمبلغ 500 جنيه هو 482913",
                baseTs
            )
        )
        assertNull(
            EgyptFinanceAlertParser.parse(
                "myCIB",
                "Your purchase of EGP 900.00 at Store X was declined.",
                baseTs
            )
        )
        assertNull(
            EgyptFinanceAlertParser.parse(
                "Telda",
                "Transaction failed for EGP 400.00 due to insufficient funds.",
                baseTs
            )
        )
        assertNull(
            EgyptFinanceAlertParser.parse(
                "CIB",
                "Special offer: enjoy 20% cashback when you spend EGP 1000.00 this weekend!",
                baseTs
            )
        )
        assertNull(
            EgyptFinanceAlertParser.parse(
                "myCIB",
                "Balance inquiry: your available balance is EGP 3,400.00",
                baseTs
            )
        )
    }

    @Test
    fun deduplicator_sameAlertWithinTwoMinutesIsDuplicate_elevenMinutesAllowed() {
        val bucketStart = 1_767_004_200_000L // divisible by 600_000 (10 minutes)
        assertEquals(0L, bucketStart % FinanceDeduplicator.TEN_MINUTES_MS)

        val first = EgyptFinanceAlertParser.parse(
            sender = "Telda",
            body = "Paid EGP 150.00 at Cafe Alpha using Telda card.",
            timestampEpochMs = bucketStart + 10_000L
        )!!
        val twoMinutesLater = EgyptFinanceAlertParser.parse(
            sender = "Telda",
            body = "Paid EGP 150.00 at Cafe Alpha using Telda card.",
            timestampEpochMs = bucketStart + 130_000L // +2 min, same 10-min bucket
        )!!
        val elevenMinutesLater = EgyptFinanceAlertParser.parse(
            sender = "Telda",
            body = "Paid EGP 150.00 at Cafe Alpha using Telda card.",
            timestampEpochMs = bucketStart + 670_000L // +11 min, next 10-min bucket
        )!!

        val seen = setOf(first.dedupHash)
        assertTrue(FinanceDeduplicator.isDuplicate(seen, twoMinutesLater))
        assertFalse(FinanceDeduplicator.isDuplicate(seen, elevenMinutesLater))
    }
}
