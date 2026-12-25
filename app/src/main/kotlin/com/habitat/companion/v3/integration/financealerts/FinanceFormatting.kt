package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import kotlin.math.abs

data class BudgetSummary(
    val count: Int,
    val inflowMinorUnits: Long,
    val outflowMinorUnits: Long
) {
    val netMinorUnits: Long get() = inflowMinorUnits - outflowMinorUnits
}

/**
 * Exact integer-based minor-unit EGP formatter (zero Double/Float rounding drift).
 */
object FinanceFormatting {
    fun summarize(transactions: List<ParsedTransaction>): BudgetSummary {
        var inflow = 0L
        var outflow = 0L
        for (tx in transactions) {
            if (tx.direction == TransactionDirection.CREDIT) {
                inflow += tx.amountMinorUnits
            } else {
                outflow += tx.amountMinorUnits
            }
        }
        return BudgetSummary(
            count = transactions.size,
            inflowMinorUnits = inflow,
            outflowMinorUnits = outflow
        )
    }

    fun formatEgp(amountMinorUnits: Long, currency: String = "EGP", signed: Boolean = false): String {
        val negative = amountMinorUnits < 0L
        val absVal = abs(amountMinorUnits)
        val whole = absVal / 100L
        val frac = absVal % 100L
        val wholeGrouped = whole.toString()
            .reversed()
            .chunked(3)
            .joinToString(",")
            .reversed()
        val fracStr = frac.toString().padStart(2, '0')
        val sign = when {
            negative -> "-"
            signed && amountMinorUnits > 0L -> "+"
            else -> ""
        }
        return "$sign$currency $wholeGrouped.$fracStr"
    }

    fun sourceLabel(source: FinanceSource): String = when (source) {
        FinanceSource.CIB_ARABIC -> "CIB Arabic"
        FinanceSource.INSTAPAY -> "InstaPay"
        FinanceSource.TELDA -> "Telda"
        FinanceSource.MY_CIB -> "myCIB"
        FinanceSource.NBE_PHONE_CASH -> "NBE Phone Cash"
        FinanceSource.UNKNOWN -> "Unknown"
    }
}
