package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.finance.EgyptFinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction

/**
 * Pure in-memory alert ingestion wrapper (ADR-0005).
 * Raw SMS / notification bodies are parsed transiently and discarded immediately —
 * never returned to persistence, analytics, or logs.
 */
object FinanceAlertIngestion {
    fun parseInMemory(
        sender: String,
        body: String,
        timestampEpochMs: Long
    ): ParsedTransaction? {
        if (body.isBlank()) return null
        return EgyptFinanceAlertParser.parse(
            sender = sender,
            body = body,
            timestampEpochMs = timestampEpochMs
        )
    }
}
