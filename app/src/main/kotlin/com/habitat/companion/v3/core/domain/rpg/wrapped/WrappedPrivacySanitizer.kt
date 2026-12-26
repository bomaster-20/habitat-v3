package com.habitat.companion.v3.core.domain.rpg.wrapped

import kotlin.math.abs

/**
 * Strict pure-Kotlin privacy sanitizer for Wrapped share-card payloads.
 *
 * Strips BiDi/control characters, angle brackets, API keys, Bearer tokens, emails,
 * URLs, local/Windows paths, IBANs, phone/card/account digit tails while preserving
 * normal metrics like `"420 min"`, `"1,250.50 EGP"`, and `"2026"`.
 * Pure Kotlin — ZERO `android.*` imports, ZERO wall-clock calls, ZERO `org.json`.
 */
object WrappedPrivacySanitizer {

    private val BIDI_AND_CONTROL_REGEX =
        Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\u0000-\\u001F\\u007F]")
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val BEARER_TOKEN_REGEX = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._\\-]{8,}")
    private val GOOGLE_KEY_REGEX = Regex("\\bAIza[A-Za-z0-9_\\-]{10,}")
    private val SK_KEY_REGEX = Regex("\\bsk-[A-Za-z0-9_\\-]{10,}")
    private val EMAIL_REGEX = Regex("\\b[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\\b")
    private val URL_REGEX = Regex("(?i)\\b(?:https?|content|file)://\\S+")
    private val ANDROID_PATH_REGEX = Regex("(?i)/storage/\\S+")
    private val WINDOWS_PATH_REGEX = Regex("(?i)\\b[A-Z]:\\\\\\S+")
    private val IBAN_REGEX = Regex("\\b[A-Z]{2}\\d{2}[A-Z0-9]{10,30}\\b")
    private val CARD_GROUP_REGEX = Regex("\\b\\d{4}[\\s\\-]\\d{4}[\\s\\-]\\d{4}(?:[\\s\\-]\\d{4})?\\b")
    private val PHONE_SEQ_REGEX = Regex("(?:\\+\\d{1,3}[\\s\\-]?)?(?:\\(?\\d{2,4}\\)?[\\s\\-]){2,}\\d{2,4}\\b")
    private val CARD_TAIL_REGEX = Regex("(?i)(?:\\*{2,}|•{2,}|ending(?:\\s+in)?|card|acct|account)\\s*#?\\s*\\d{4}\\b")
    private val LONG_DIGIT_RUN_REGEX = Regex("\\b\\d{5,}\\b")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")

    fun sanitizeShareText(raw: String, maxLen: Int = 120): String {
        val cleanMax = maxLen.coerceIn(16, 280)
        var text = raw
        text = BIDI_AND_CONTROL_REGEX.replace(text, " ")
        text = HTML_TAG_REGEX.replace(text, "")
        text = text.replace("<", "").replace(">", "")
        text = BEARER_TOKEN_REGEX.replace(text, "[redacted]")
        text = GOOGLE_KEY_REGEX.replace(text, "[redacted]")
        text = SK_KEY_REGEX.replace(text, "[redacted]")
        text = EMAIL_REGEX.replace(text, "[redacted]")
        text = URL_REGEX.replace(text, "[redacted]")
        text = ANDROID_PATH_REGEX.replace(text, "[redacted]")
        text = WINDOWS_PATH_REGEX.replace(text, "[redacted]")
        text = IBAN_REGEX.replace(text, "[redacted]")
        text = CARD_GROUP_REGEX.replace(text, "[redacted]")
        text = CARD_TAIL_REGEX.replace(text, "[redacted]")
        text = PHONE_SEQ_REGEX.replace(text, "[redacted]")
        text = LONG_DIGIT_RUN_REGEX.replace(text, "[redacted]")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        return if (text.length <= cleanMax) text else text.take(cleanMax - 1).trimEnd() + "…"
    }

    fun sanitizeCard(card: WrappedShareCardPayload): WrappedShareCardPayload = card.copy(
        headline = sanitizeShareText(card.headline, maxLen = 72),
        metricLine = sanitizeShareText(card.metricLine, maxLen = 64),
        subline = sanitizeShareText(card.subline, maxLen = 120),
        badgeLabel = card.badgeLabel?.let { sanitizeShareText(it, maxLen = 32) },
        isSafeToShare = true
    )

    /**
     * Exact integer-only minor-unit formatter (zero floating-point arithmetic).
     * Example: `(125050L, "EGP") -> "1,250.50 EGP"`.
     */
    fun formatMinorUnitsCompact(amountMinor: Long, currencyCode: String): String {
        val sign = if (amountMinor < 0L) "-" else ""
        val absVal = abs(amountMinor)
        val whole = absVal / 100L
        val frac = absVal % 100L
        val wholeStr = formatWithCommas(whole)
        val fracStr = frac.toString().padStart(2, '0')
        val code = currencyCode.trim().uppercase().ifEmpty { "EGP" }
        return "$sign$wholeStr.$fracStr $code"
    }

    private fun formatWithCommas(value: Long): String {
        val raw = value.toString()
        if (raw.length <= 3) return raw
        val sb = StringBuilder(raw.length + raw.length / 3)
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            sb.append(raw[i])
            count += 1
            if (count == 3 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString()
    }
}
