package com.habitat.companion.v3.core.domain.finance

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
