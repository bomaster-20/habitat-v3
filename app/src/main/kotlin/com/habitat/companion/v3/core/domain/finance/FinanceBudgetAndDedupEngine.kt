package com.habitat.companion.v3.core.domain.finance

import com.habitat.companion.v3.core.domain.calendar.AutoPassWindow
import java.security.MessageDigest
import kotlin.math.abs

/**
 * Pure-Kotlin Wave 9 cross-source deduplication, minor-unit budget calculation,
 * and Wave 5 Cinema/Booking Auto-Pass cross-check engine.
 *
 * Strictly zero `android.*` imports, zero ambient clocks, and strictly `Long` minor units.
 */
object FinanceBudgetAndDedupEngine {

    const val CROSS_SOURCE_WINDOW_MS: Long = 5L * 60L * 1000L
    const val MAX_STORED_TRANSACTIONS: Int = 500
    const val MAX_FINGERPRINT_RING: Int = 500
    const val DEFAULT_RETENTION_DAYS: Long = 120L
    private const val DAY_MS: Long = 86_400_000L

    data class MergeResult(
        val transactions: List<ParsedFinanceTransaction>,
        val mergedWithExisting: Boolean,
        val resultingTransaction: ParsedFinanceTransaction
    )

    /**
     * Merges a candidate transaction into [existing] if an identical transaction exists within
     * [windowMs] (exact `amountMinor`, exact `currencyCode`, exact `direction`).
     * Preserves richer merchant label, more specific category, and merged source channels.
     * Distinct transactions > [windowMs] apart are NEVER merged.
     */
    fun deduplicateAndMerge(
        existing: List<ParsedFinanceTransaction>,
        candidate: ParsedFinanceTransaction,
        windowMs: Long = CROSS_SOURCE_WINDOW_MS
    ): MergeResult {
        val matchIndex = existing.indexOfFirst { current ->
            isSameTransaction(current, candidate, windowMs)
        }
        if (matchIndex < 0) {
            return MergeResult(
                transactions = (existing + candidate).sortedByDescending { it.occurredAtEpochMs },
                mergedWithExisting = false,
                resultingTransaction = candidate
            )
        }

        val current = existing[matchIndex]
        val merged = mergePair(current, candidate)
        val updated = existing.toMutableList()
        updated[matchIndex] = merged
        return MergeResult(
            transactions = updated.sortedByDescending { it.occurredAtEpochMs },
            mergedWithExisting = true,
            resultingTransaction = merged
        )
    }

    fun isSameTransaction(
        a: ParsedFinanceTransaction,
        b: ParsedFinanceTransaction,
        windowMs: Long = CROSS_SOURCE_WINDOW_MS
    ): Boolean {
        if (a.amountMinor != b.amountMinor) return false
        if (a.direction != b.direction) return false
        if (!a.currencyCode.equals(b.currencyCode, ignoreCase = true)) return false
        return abs(a.occurredAtEpochMs - b.occurredAtEpochMs) <= windowMs
    }

    /**
     * Links EXPENSE transactions falling within `[passStart - toleranceMs, passEnd + toleranceMs]`
     * of a Wave 5 [AutoPassWindow]. Upgrades `UNCATEGORIZED` to `CINEMA_ENTERTAINMENT` cleanly.
     */
    fun linkAutoPassWindows(
        transactions: List<ParsedFinanceTransaction>,
        autoPassWindows: List<AutoPassWindow>,
        toleranceMs: Long = 2L * 60L * 60L * 1000L,
        enabled: Boolean = true
    ): List<ParsedFinanceTransaction> {
        if (!enabled || autoPassWindows.isEmpty()) return transactions
        val safeTolerance = toleranceMs.coerceAtLeast(0L)
        return transactions.map { tx ->
            if (tx.direction != FinanceDirection.EXPENSE) return@map tx
            val matched = autoPassWindows
                .filter { win ->
                    tx.occurredAtEpochMs >= win.passStartEpochMs - safeTolerance &&
                        tx.occurredAtEpochMs <= win.passEndEpochMs + safeTolerance
                }
                .minByOrNull { win ->
                    val center = win.eventStartEpochMs + (win.eventEndEpochMs - win.eventStartEpochMs) / 2L
                    abs(tx.occurredAtEpochMs - center)
                }
            if (matched == null) {
                tx
            } else {
                tx.copy(
                    linkedAutoPassWindowKey = matched.windowKey,
                    category = if (tx.category == FinanceCategory.UNCATEGORIZED) {
                        FinanceCategory.CINEMA_ENTERTAINMENT
                    } else {
                        tx.category
                    }
                )
            }
        }
    }

    /**
     * Computes exact `Long` minor-unit daily & monthly budget snapshot.
     * - Isolates foreign currencies in [FinanceBudgetSnapshot.foreignCurrencySpendMinor].
     * - Excludes [FinanceDirection.TRANSFER_INTERNAL] from spend and income.
     * - Subtracts [FinanceDirection.REFUND_REVERSAL] from gross spend (`netSpend >= 0L`).
     * - Sets `dividendEligible = true` strictly when at least one cap (`> 0L`) is configured
     *   and net spend for every configured cap stays `<= cap`.
     */
    fun computeBudgetSnapshot(
        transactions: List<ParsedFinanceTransaction>,
        config: FinanceBudgetConfig,
        localDateIso: String,
        monthKeyIso: String
    ): FinanceBudgetSnapshot {
        val primaryCurrency = config.primaryCurrencyCode.trim().uppercase().ifEmpty { "EGP" }
        var todaySpend = 0L
        var todayIncome = 0L
        var todayRefund = 0L
        var monthlySpend = 0L
        var monthlyIncome = 0L
        var monthlyRefund = 0L
        var countToday = 0
        var countMonth = 0
        var matchedCinema = 0
        val foreignSpend = linkedMapOf<String, Long>()
        val categorySpend = linkedMapOf<FinanceCategory, Long>()

        for (tx in transactions) {
            val isMonth = tx.localDateIso.startsWith(monthKeyIso)
            val isToday = tx.localDateIso == localDateIso
            if (!isMonth && !isToday) continue

            if (tx.linkedAutoPassWindowKey != null && isMonth) {
                matchedCinema++
            }
            if (isMonth) countMonth++
            if (isToday) countToday++

            if (tx.direction == FinanceDirection.TRANSFER_INTERNAL) continue

            val txCurrency = tx.currencyCode.trim().uppercase()
            if (txCurrency != primaryCurrency) {
                if (tx.direction == FinanceDirection.EXPENSE && isMonth) {
                    foreignSpend[txCurrency] = (foreignSpend[txCurrency] ?: 0L) + tx.amountMinor
                }
                continue
            }

            when (tx.direction) {
                FinanceDirection.EXPENSE -> {
                    if (isMonth) {
                        monthlySpend += tx.amountMinor
                        categorySpend[tx.category] = (categorySpend[tx.category] ?: 0L) + tx.amountMinor
                    }
                    if (isToday) todaySpend += tx.amountMinor
                }
                FinanceDirection.INCOME -> {
                    if (isMonth) monthlyIncome += tx.amountMinor
                    if (isToday) todayIncome += tx.amountMinor
                }
                FinanceDirection.REFUND_REVERSAL -> {
                    if (isMonth) monthlyRefund += tx.amountMinor
                    if (isToday) todayRefund += tx.amountMinor
                }
                FinanceDirection.TRANSFER_INTERNAL -> Unit
            }
        }

        val todayNetSpend = (todaySpend - todayRefund).coerceAtLeast(0L)
        val monthlyNetSpend = (monthlySpend - monthlyRefund).coerceAtLeast(0L)

        val dailyCapRemaining = config.dailyCapMinor.takeIf { it > 0L }?.let { it - todayNetSpend }
        val monthlyCapRemaining = config.monthlyCapMinor.takeIf { it > 0L }?.let { it - monthlyNetSpend }
        val dailyExceeded = dailyCapRemaining != null && dailyCapRemaining < 0L
        val monthlyExceeded = monthlyCapRemaining != null && monthlyCapRemaining < 0L

        val hasAnyCap = config.dailyCapMinor > 0L || config.monthlyCapMinor > 0L
        val dividendEligible = hasAnyCap && !dailyExceeded && !monthlyExceeded

        return FinanceBudgetSnapshot(
            localDateIso = localDateIso,
            monthKeyIso = monthKeyIso,
            currencyCode = primaryCurrency,
            todaySpendMinor = todaySpend,
            todayIncomeMinor = todayIncome,
            todayRefundMinor = todayRefund,
            todayNetSpendMinor = todayNetSpend,
            monthlySpendMinor = monthlySpend,
            monthlyIncomeMinor = monthlyIncome,
            monthlyRefundMinor = monthlyRefund,
            monthlyNetSpendMinor = monthlyNetSpend,
            foreignCurrencySpendMinor = foreignSpend,
            spendByCategoryMinor = categorySpend,
            dailyCapRemainingMinor = dailyCapRemaining,
            monthlyCapRemainingMinor = monthlyCapRemaining,
            isDailyCapExceeded = dailyExceeded,
            isMonthlyCapExceeded = monthlyExceeded,
            matchedCinemaEventCount = matchedCinema,
            dividendEligible = dividendEligible,
            transactionCountToday = countToday,
            transactionCountMonth = countMonth
        )
    }

    fun trimRetention(
        transactions: List<ParsedFinanceTransaction>,
        nowEpochMs: Long,
        maxRecords: Int = MAX_STORED_TRANSACTIONS,
        retentionDays: Long = DEFAULT_RETENTION_DAYS
    ): List<ParsedFinanceTransaction> {
        val cutoffMs = nowEpochMs - retentionDays.coerceAtLeast(1L) * DAY_MS
        return transactions
            .filter { it.occurredAtEpochMs >= cutoffMs }
            .sortedByDescending { it.occurredAtEpochMs }
            .take(maxRecords.coerceAtLeast(1))
    }

    fun computeSyncDiffKey(
        transactions: List<ParsedFinanceTransaction>,
        snapshot: FinanceBudgetSnapshot
    ): String {
        val canonical = buildString {
            append(snapshot.localDateIso).append('|')
            append(snapshot.monthKeyIso).append('|')
            append(snapshot.currencyCode).append('|')
            append(snapshot.todayNetSpendMinor).append('|')
            append(snapshot.monthlyNetSpendMinor).append('|')
            append(snapshot.matchedCinemaEventCount).append('|')
            append(snapshot.dividendEligible).append('|')
            append(transactions.size)
            for (tx in transactions.take(50)) {
                append('|').append(tx.fingerprintSha256.take(12))
                append(':').append(tx.mergedSources.size)
                append(':').append(tx.linkedAutoPassWindowKey.orEmpty())
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun toLegacyParsedTransaction(tx: ParsedFinanceTransaction): ParsedTransaction {
        val legacyDirection = when (tx.direction) {
            FinanceDirection.INCOME, FinanceDirection.REFUND_REVERSAL -> TransactionDirection.CREDIT
            FinanceDirection.EXPENSE, FinanceDirection.TRANSFER_INTERNAL -> TransactionDirection.DEBIT
        }
        val legacySource = when (tx.providerLabel) {
            "Instant Transfer" -> FinanceSource.INSTAPAY
            "Prepaid Card" -> FinanceSource.TELDA
            "Mobile Wallet" -> FinanceSource.NBE_PHONE_CASH
            else -> FinanceSource.MY_CIB
        }
        return ParsedTransaction(
            amountMinorUnits = tx.amountMinor,
            currency = tx.currencyCode,
            direction = legacyDirection,
            source = legacySource,
            merchantOrCounterparty = tx.sanitizedMerchantLabel,
            timestampEpochMs = tx.occurredAtEpochMs,
            dedupHash = tx.fingerprintSha256
        )
    }

    private fun mergePair(
        a: ParsedFinanceTransaction,
        b: ParsedFinanceTransaction
    ): ParsedFinanceTransaction {
        val preferredMerchant = chooseRicherLabel(a, b)
        val preferredCategory = when {
            a.category != FinanceCategory.UNCATEGORIZED -> a.category
            b.category != FinanceCategory.UNCATEGORIZED -> b.category
            else -> FinanceCategory.UNCATEGORIZED
        }
        val preferredProvider = if (a.providerLabel != "Bank") a.providerLabel else b.providerLabel
        return a.copy(
            sanitizedMerchantLabel = preferredMerchant,
            category = preferredCategory,
            providerLabel = preferredProvider,
            mergedSources = a.mergedSources + b.mergedSources,
            linkedAutoPassWindowKey = a.linkedAutoPassWindowKey ?: b.linkedAutoPassWindowKey
        )
    }

    private fun chooseRicherLabel(
        a: ParsedFinanceTransaction,
        b: ParsedFinanceTransaction
    ): String {
        val genericLabels = setOf("bank", "prepaid card", "mobile wallet", "instant transfer", "unknown")
        val aGeneric = a.sanitizedMerchantLabel.lowercase() in genericLabels
        val bGeneric = b.sanitizedMerchantLabel.lowercase() in genericLabels
        return when {
            aGeneric && !bGeneric -> b.sanitizedMerchantLabel
            !aGeneric && bGeneric -> a.sanitizedMerchantLabel
            b.sanitizedMerchantLabel.length > a.sanitizedMerchantLabel.length -> b.sanitizedMerchantLabel
            else -> a.sanitizedMerchantLabel
        }
    }
}
