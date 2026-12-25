package com.habitat.companion.v3.core.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class FinanceAlertParserTest {

    private val zone = ZoneId.of("Africa/Cairo")
    private val baseEpochMs = 1_767_004_200_000L

    @Test
    fun parsesEnglishAndArabicIndicAmountsIntoExactLongMinorUnitsAndCurrencies() {
        val egpArabic = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticBank",
            rawText = "\u200Fتم خصم مبلغ \u0661\u0665\u0660\u066B\u0665\u0660 جنيه لدى Merchant X\u200E",
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(15050L, egpArabic.transaction.amountMinor)
        assertEquals("EGP", egpArabic.transaction.currencyCode)
        assertEquals(FinanceDirection.EXPENSE, egpArabic.transaction.direction)

        val egpThousands = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticBank",
            rawText = "Paid EGP 1,250 at Sample Market. Available balance is EGP 8,400.00",
            sourceChannel = FinanceSourceChannel.NOTIFICATION,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(125000L, egpThousands.transaction.amountMinor)
        assertEquals("EGP", egpThousands.transaction.currencyCode)
        assertEquals(FinanceCategory.GROCERIES, egpThousands.transaction.category)

        val usd = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticCard",
            rawText = "Charged USD 19.99 at Cloud Service",
            sourceChannel = FinanceSourceChannel.NOTIFICATION,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(1999L, usd.transaction.amountMinor)
        assertEquals("USD", usd.transaction.currencyCode)

        val sar = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticBank",
            rawText = "Purchase of 45.50 SAR at Sample Cafe",
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(4550L, sar.transaction.amountMinor)
        assertEquals("SAR", sar.transaction.currencyCode)

        val eur = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticBank",
            rawText = "Paid EUR 12.25 at Example Bookshop",
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(1225L, eur.transaction.amountMinor)
        assertEquals("EUR", eur.transaction.currencyCode)
    }

    @Test
    fun hardSkipsOtpVerificationDeclinedInsufficientBalanceAndPromoNoise() {
        val otpEn = FinanceAlertParser.parse(
            "SyntheticBank",
            "Your OTP verification code for EGP 500.00 is 000000",
            FinanceSourceChannel.SMS,
            baseEpochMs,
            zone
        )
        assertEquals(FinanceParseOutcome.Skipped(FinanceSkipReason.OTP_OR_SECURITY_ALERT), otpEn)

        val otpAr = FinanceAlertParser.parse(
            "SyntheticBank",
            "كود التحقق لعملية بمبلغ 250 جنيه هو 112233",
            FinanceSourceChannel.SMS,
            baseEpochMs,
            zone
        )
        assertEquals(FinanceParseOutcome.Skipped(FinanceSkipReason.OTP_OR_SECURITY_ALERT), otpAr)

        val declined = FinanceAlertParser.parse(
            "SyntheticBank",
            "Your purchase of EGP 320.00 at Merchant Y was declined.",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        )
        assertEquals(FinanceParseOutcome.Skipped(FinanceSkipReason.DECLINED_OR_FAILED), declined)

        val insufficient = FinanceAlertParser.parse(
            "SampleWallet",
            "Transaction failed for EGP 400.00 due to insufficient balance.",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        )
        assertEquals(FinanceParseOutcome.Skipped(FinanceSkipReason.INSUFFICIENT_BALANCE_NOTICE), insufficient)

        val promo = FinanceAlertParser.parse(
            "SyntheticCard",
            "Special offer: enjoy cashback when you spend EGP 1,000.00 today!",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        )
        assertEquals(FinanceParseOutcome.Skipped(FinanceSkipReason.PROMOTIONAL_NOISE), promo)
    }

    @Test
    fun classifiesAllFourDirectionsAccurately() {
        val expense = FinanceAlertParser.parse(
            "SyntheticBank",
            "Paid EGP 90.00 at Sample Coffee",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(FinanceDirection.EXPENSE, expense.transaction.direction)

        val income = FinanceAlertParser.parse(
            "SampleWallet",
            "Received EGP 750.00 from Study Group",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(FinanceDirection.INCOME, income.transaction.direction)

        val internal = FinanceAlertParser.parse(
            "SyntheticBank",
            "Transferred EGP 500.00 between your accounts",
            FinanceSourceChannel.SMS,
            baseEpochMs,
            zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(FinanceDirection.TRANSFER_INTERNAL, internal.transaction.direction)

        val refund = FinanceAlertParser.parse(
            "SyntheticCard",
            "Refund of EGP 120.00 credited back from Merchant Z",
            FinanceSourceChannel.NOTIFICATION,
            baseEpochMs,
            zone
        ) as FinanceParseOutcome.Parsed
        assertEquals(FinanceDirection.REFUND_REVERSAL, refund.transaction.direction)
    }

    @Test
    fun sanitizesPiiTokensAndProducesOpaqueSha256Fingerprint() {
        val rawMessage = "Paid EGP 210.00 at PAYMOB-Sample Store ending in 0000 ref TRX998877 IBAN EG380019000500000000263180002 phone +201000000000"
        val outcome = FinanceAlertParser.parse(
            senderOrPackage = "SyntheticBank",
            rawText = rawMessage,
            sourceChannel = FinanceSourceChannel.SMS,
            occurredAtEpochMs = baseEpochMs,
            zoneId = zone
        ) as FinanceParseOutcome.Parsed

        val merchant = outcome.transaction.sanitizedMerchantLabel
        assertFalse(merchant.contains("0000"))
        assertFalse(merchant.contains("TRX998877"))
        assertFalse(merchant.contains("EG380019"))
        assertFalse(merchant.contains("PAYMOB", ignoreCase = true))
        assertTrue(merchant.contains("Sample Store"))

        val fp = outcome.transaction.fingerprintSha256
        assertEquals(64, fp.length)
        assertFalse(fp.contains("Sample"))
        assertFalse(fp.contains("TRX998877"))
        assertFalse(fp.contains("EG380019"))
        assertFalse(fp.contains("210"))
    }
}
