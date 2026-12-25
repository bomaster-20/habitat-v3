package com.habitat.companion.v3.core.domain.finance

import kotlinx.serialization.Serializable

enum class FinanceSource {
    CIB_ARABIC,
    INSTAPAY,
    TELDA,
    MY_CIB,
    NBE_PHONE_CASH,
    UNKNOWN
}

enum class TransactionDirection {
    DEBIT,
    CREDIT
}

data class ParsedTransaction(
    val amountMinorUnits: Long,
    val currency: String,
    val direction: TransactionDirection,
    val source: FinanceSource,
    val merchantOrCounterparty: String,
    val timestampEpochMs: Long,
    val dedupHash: String
)

// --- Wave 9 Pure-Kotlin Finance Contracts (zero android.*, strictly Long minor units) ---

@Serializable
enum class FinanceSourceChannel {
    NOTIFICATION,
    SMS,
    MANUAL_ENTRY
}

@Serializable
enum class FinanceDirection {
    EXPENSE,
    INCOME,
    TRANSFER_INTERNAL,
    REFUND_REVERSAL
}

@Serializable
enum class FinanceCategory {
    FOOD_DELIVERY,
    DINING_CAFE,
    GROCERIES,
    TRANSPORT_RIDESHARE,
    CINEMA_ENTERTAINMENT,
    SHOPPING,
    UTILITIES_BILLS,
    HEALTH_GYM,
    EDUCATION_STUDY,
    SUBSCRIPTIONS,
    TRANSFER,
    INCOME_GENERAL,
    UNCATEGORIZED
}

@Serializable
enum class FinancePermissionState {
    ALL_OFF,
    NOTIFICATION_LISTENER_ACTIVE,
    SMS_GRANTED_OPTED_OUT,
    SMS_ACTIVE,
    DUAL_ACTIVE
}

@Serializable
data class ParsedFinanceTransaction(
    val fingerprintSha256: String,
    val occurredAtEpochMs: Long,
    val localDateIso: String,
    val amountMinor: Long,
    val currencyCode: String,
    val direction: FinanceDirection,
    val category: FinanceCategory,
    val sanitizedMerchantLabel: String,
    val providerLabel: String,
    val sourceChannel: FinanceSourceChannel,
    val mergedSources: Set<FinanceSourceChannel> = setOf(sourceChannel),
    val linkedAutoPassWindowKey: String? = null
)

@Serializable
enum class FinanceSkipReason {
    OTP_OR_SECURITY_ALERT,
    PROMOTIONAL_NOISE,
    NO_MONETARY_AMOUNT,
    DECLINED_OR_FAILED,
    INSUFFICIENT_BALANCE_NOTICE,
    ZERO_OR_INVALID_AMOUNT,
    DUPLICATE_EVENT
}

sealed interface FinanceParseOutcome {
    data class Parsed(val transaction: ParsedFinanceTransaction) : FinanceParseOutcome
    data class Skipped(val reason: FinanceSkipReason) : FinanceParseOutcome
}

@Serializable
data class FinanceBudgetConfig(
    val primaryCurrencyCode: String = "EGP",
    val dailyCapMinor: Long = 0L,
    val monthlyCapMinor: Long = 0L,
    val categoryMonthlyCapsMinor: Map<FinanceCategory, Long> = emptyMap(),
    val cinemaAutoPassCrossCheckEnabled: Boolean = true,
    /** Strictly OFF by default — notification-listener-first privacy policy. */
    val smsScanEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = true,
    val autoPassMatchToleranceMs: Long = 2L * 60L * 60L * 1000L
)

@Serializable
data class FinanceBudgetSnapshot(
    val localDateIso: String = "",
    val monthKeyIso: String = "",
    val currencyCode: String = "EGP",
    val todaySpendMinor: Long = 0L,
    val todayIncomeMinor: Long = 0L,
    val todayRefundMinor: Long = 0L,
    val todayNetSpendMinor: Long = 0L,
    val monthlySpendMinor: Long = 0L,
    val monthlyIncomeMinor: Long = 0L,
    val monthlyRefundMinor: Long = 0L,
    val monthlyNetSpendMinor: Long = 0L,
    val foreignCurrencySpendMinor: Map<String, Long> = emptyMap(),
    val spendByCategoryMinor: Map<FinanceCategory, Long> = emptyMap(),
    val dailyCapRemainingMinor: Long? = null,
    val monthlyCapRemainingMinor: Long? = null,
    val isDailyCapExceeded: Boolean = false,
    val isMonthlyCapExceeded: Boolean = false,
    val matchedCinemaEventCount: Int = 0,
    val dividendEligible: Boolean = false,
    val transactionCountToday: Int = 0,
    val transactionCountMonth: Int = 0
)

@Serializable
data class FinanceIngestionOutcome(
    val accepted: Boolean,
    val mergedWithExisting: Boolean,
    val transaction: ParsedFinanceTransaction,
    val snapshot: FinanceBudgetSnapshot,
    val emittedBusEvent: Boolean
)

