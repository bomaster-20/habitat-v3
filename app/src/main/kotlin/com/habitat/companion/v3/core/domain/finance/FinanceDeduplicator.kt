package com.habitat.companion.v3.core.domain.finance

import java.security.MessageDigest
import java.util.Locale

/**
 * Deterministic SHA-256 deduplication across overlapping SMS and notification alerts (ADR-0005).
 * Buckets timestamps into 10-minute windows:
 *   SHA-256(source|direction|amountMinorUnits|currency|normalizedMerchant|10MinBucket)
 */
object FinanceDeduplicator {
    const val TEN_MINUTES_MS: Long = 10L * 60L * 1000L

    fun tenMinuteBucket(timestampEpochMs: Long): Long =
        timestampEpochMs / TEN_MINUTES_MS

    fun normalizeMerchant(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), " ")
            .trim()

    fun computeDedupHash(
        source: FinanceSource,
        direction: TransactionDirection,
        amountMinorUnits: Long,
        currency: String,
        merchantOrCounterparty: String,
        timestampEpochMs: Long
    ): String {
        val canonical = buildString {
            append(source.name)
            append('|')
            append(direction.name)
            append('|')
            append(amountMinorUnits)
            append('|')
            append(currency.trim().uppercase(Locale.ROOT))
            append('|')
            append(normalizeMerchant(merchantOrCounterparty))
            append('|')
            append(tenMinuteBucket(timestampEpochMs))
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isDuplicate(existingHashes: Set<String>, tx: ParsedTransaction): Boolean =
        tx.dedupHash in existingHashes

    /**
     * Cross-bucket sliding-window match: catches identical alerts separated by a few seconds
     * across a 10-minute boundary (e.g., 10:09:59 vs 10:10:01).
     */
    fun matchesSlidingWindow(
        a: ParsedTransaction,
        b: ParsedTransaction,
        windowMs: Long = TEN_MINUTES_MS
    ): Boolean {
        if (a.source != b.source || a.direction != b.direction) return false
        if (a.amountMinorUnits != b.amountMinorUnits) return false
        if (!a.currency.trim().equals(b.currency.trim(), ignoreCase = true)) return false
        if (normalizeMerchant(a.merchantOrCounterparty) != normalizeMerchant(b.merchantOrCounterparty)) return false
        return kotlin.math.abs(a.timestampEpochMs - b.timestampEpochMs) <= windowMs
    }

    fun isSlidingWindowDuplicate(
        existing: List<ParsedTransaction>,
        candidate: ParsedTransaction,
        windowMs: Long = TEN_MINUTES_MS
    ): Boolean = existing.any { it.dedupHash == candidate.dedupHash || matchesSlidingWindow(it, candidate, windowMs) }
}
