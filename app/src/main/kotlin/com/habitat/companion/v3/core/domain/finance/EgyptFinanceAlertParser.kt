package com.habitat.companion.v3.core.domain.finance

import java.util.Locale

/**
 * Pure Kotlin on-device Egypt finance alert parser (ADR-0005).
 *
 * Targets debit/wallet flows only:
 * - CIB Arabic
 * - InstaPay
 * - Telda
 * - myCIB
 * - NBE Phone Cash
 *
 * Strict guarantees:
 * - ZERO android.* imports, ZERO network calls, ZERO LLM usage
 * - Amounts returned strictly in Long minor units (piasters) via decimal string arithmetic
 * - Arabic-Indic digits (٠١٢٣٤٥٦٧٨٩) normalized to ASCII 0-9
 */
object EgyptFinanceAlertParser {

    private val negativePatterns = listOf(
        // OTP & verification codes
        Regex("\\botp\\b", RegexOption.IGNORE_CASE),
        Regex("one[- ]?time", RegexOption.IGNORE_CASE),
        Regex("verification code", RegexOption.IGNORE_CASE),
        Regex("كود"),
        Regex("رمز التحقق"),
        Regex("الرقم السري"),
        // Declined, failed, reversed, insufficient funds
        Regex("\\bdeclined\\b", RegexOption.IGNORE_CASE),
        Regex("\\bfailed\\b", RegexOption.IGNORE_CASE),
        Regex("\\breversed\\b", RegexOption.IGNORE_CASE),
        Regex("\\bunsuccessful\\b", RegexOption.IGNORE_CASE),
        Regex("insufficient funds?", RegexOption.IGNORE_CASE),
        Regex("not been charged", RegexOption.IGNORE_CASE),
        Regex("مرفوضة"),
        Regex("تم رفض"),
        Regex("فشلت"),
        Regex("غير كاف"),
        // Promotional / marketing
        Regex("\\bpromo(?:tion(?:al)?)?\\b", RegexOption.IGNORE_CASE),
        Regex("\\boffer\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcashback\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdiscount\\b", RegexOption.IGNORE_CASE),
        Regex("special deal", RegexOption.IGNORE_CASE),
        Regex("عرض خاص"),
        Regex("كاش باك"),
        Regex("استمتع ب"),
        Regex("اربح")
    )

    private val balanceOnlyHints = listOf(
        Regex("balance inquiry", RegexOption.IGNORE_CASE),
        Regex("available balance is", RegexOption.IGNORE_CASE),
        Regex("your current balance", RegexOption.IGNORE_CASE),
        Regex("استعلام عن الرصيد"),
        Regex("رصيدك المتاح هو")
    )

    private val transactionVerbHints = listOf(
        "debited", "charged", "paid", "spent", "purchase", "withdrawn", "sent",
        "credited", "received", "deposited", "instant payment", "transfer",
        "تم خصم", "خصم مبلغ", "تم إضافة", "تم اضافة", "تم إيداع", "تم ايداع",
        "تم تحويل", "تم استلام", "تم دفع", "سحب مبلغ", "إضافة مبلغ"
    )

    private val creditHints = listOf(
        "credited", "received", "deposited", "added", "incoming",
        "تم إضافة", "تم اضافة", "تم إيداع", "تم ايداع", "تم استلام", "إضافة مبلغ", "تحويل وارد"
    )

    private val amountWithCurrencyPatterns = listOf(
        Regex("(?:EGP|LE|L\\.E\\.)\\s*([0-9][0-9.,]*)", RegexOption.IGNORE_CASE),
        Regex("([0-9][0-9.,]*)\\s*(?:EGP|LE|L\\.E\\.|ج\\.م|جنيه(?:ا|اً| مصري)?)", RegexOption.IGNORE_CASE)
    )

    private val merchantPatterns = listOf(
        Regex("(?:لدى|من حساب|من طرف|إلى|الى|عند)\\s+([A-Za-z0-9\\u0600-\\u06FF][A-Za-z0-9\\u0600-\\u06FF &'._\\-]{1,36})"),
        Regex("\\b(?:at|to|from|merchant)\\s+([A-Za-z0-9\\u0600-\\u06FF][A-Za-z0-9\\u0600-\\u06FF &'._\\-]{1,36})", RegexOption.IGNORE_CASE)
    )

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
                    in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
                    '٫' -> '.'
                    '٬' -> ','
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun parse(
        sender: String,
        body: String,
        timestampEpochMs: Long
    ): ParsedTransaction? {
        val normalizedBody = normalizeDigits(body.trim())
        if (normalizedBody.isEmpty()) return null

        // Strict negative filter rejection first
        if (negativePatterns.any { it.containsMatchIn(normalizedBody) }) return null

        val lowerBody = normalizedBody.lowercase(Locale.ROOT)
        val hasTxVerb = transactionVerbHints.any { lowerBody.contains(it) }
        val isBalanceOnly = balanceOnlyHints.any { it.containsMatchIn(normalizedBody) }
        if (isBalanceOnly || !hasTxVerb) return null

        val source = detectSource(sender, normalizedBody)
        if (source == FinanceSource.UNKNOWN) return null

        val amountMinorUnits = extractMinorUnits(normalizedBody) ?: return null
        if (amountMinorUnits <= 0L) return null

        val direction = if (creditHints.any { lowerBody.contains(it) }) {
            TransactionDirection.CREDIT
        } else {
            TransactionDirection.DEBIT
        }

        val merchant = extractMerchant(normalizedBody, source)
        val currency = "EGP"
        val dedupHash = FinanceDeduplicator.computeDedupHash(
            source = source,
            direction = direction,
            amountMinorUnits = amountMinorUnits,
            currency = currency,
            merchantOrCounterparty = merchant,
            timestampEpochMs = timestampEpochMs
        )

        return ParsedTransaction(
            amountMinorUnits = amountMinorUnits,
            currency = currency,
            direction = direction,
            source = source,
            merchantOrCounterparty = merchant,
            timestampEpochMs = timestampEpochMs,
            dedupHash = dedupHash
        )
    }

    fun detectSource(sender: String, normalizedBody: String): FinanceSource {
        val s = sender.trim().lowercase(Locale.ROOT)
        val b = normalizedBody.lowercase(Locale.ROOT)
        return when {
            s.contains("instapay") || b.contains("instapay") || b.contains("instant payment") || b.contains("إنستاباي") || b.contains("انستاباي") ->
                FinanceSource.INSTAPAY
            s.contains("telda") || b.contains("telda") ->
                FinanceSource.TELDA
            s.contains("nbe") || s.contains("phonecash") || s.contains("phone cash") || b.contains("phone cash") || b.contains("فون كاش") || b.contains("الأهلي") ->
                FinanceSource.NBE_PHONE_CASH
            s.contains("mycib") || b.contains("mycib") ->
                FinanceSource.MY_CIB
            s.contains("cib") && (b.contains("تم خصم") || b.contains("تم إضافة") || b.contains("تم اضافة") || b.contains("تم إيداع") || b.contains("جنيه") || b.contains("بطاقة")) ->
                FinanceSource.CIB_ARABIC
            s.contains("cib") || b.contains("cib") ->
                FinanceSource.MY_CIB
            b.contains("تم خصم") || b.contains("تم إضافة") || b.contains("تم إيداع") ->
                FinanceSource.CIB_ARABIC
            else -> FinanceSource.UNKNOWN
        }
    }

    /**
     * Exact integer parsing of decimal amounts into minor units (piasters) without Double/Float.
     * Supports both US ("1,250.50") and EU/comma-decimal ("250,50") styles.
     */
    internal fun extractMinorUnits(normalizedText: String): Long? {
        val rawNumber = amountWithCurrencyPatterns
            .firstNotNullOfOrNull { it.find(normalizedText)?.groupValues?.getOrNull(1) }
            ?: return null
        return parseDecimalToMinorUnits(rawNumber)
    }

    internal fun parseDecimalToMinorUnits(raw: String): Long? {
        val cleaned = raw.trim().trimEnd('.', ',')
        if (cleaned.isEmpty()) return null

        val lastDot = cleaned.lastIndexOf('.')
        val lastComma = cleaned.lastIndexOf(',')

        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) {
                    // 1,234.56
                    cleaned.replace(",", "")
                } else {
                    // 1.234,56
                    cleaned.replace(".", "").replace(',', '.')
                }
            }
            lastComma >= 0 -> {
                val digitsAfter = cleaned.length - lastComma - 1
                if (digitsAfter in 1..2) cleaned.replace(',', '.') else cleaned.replace(",", "")
            }
            else -> cleaned
        }

        val parts = normalized.split('.')
        if (parts.size > 2) return null
        val whole = parts[0].toLongOrNull() ?: return null
        val fracStr = when {
            parts.size == 1 -> "00"
            parts[1].length == 1 -> parts[1] + "0"
            parts[1].length >= 2 -> parts[1].substring(0, 2)
            else -> "00"
        }
        val frac = fracStr.toLongOrNull() ?: return null
        return Math.addExact(Math.multiplyExact(whole, 100L), frac)
    }

    private fun extractMerchant(normalizedText: String, source: FinanceSource): String {
        for (pattern in merchantPatterns) {
            val match = pattern.find(normalizedText)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank()) {
                val cleaned = match
                    .replace(Regex("\\s+(on|ref|bal|balance|using|via|بطاقة|مرجع|بتاريخ|الرصيد).*$", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .trimEnd('.', ',', ';', ':')
                if (cleaned.isNotEmpty()) return cleaned.take(40)
            }
        }
        return when (source) {
            FinanceSource.INSTAPAY -> "InstaPay Transfer"
            FinanceSource.TELDA -> "Telda Card"
            FinanceSource.NBE_PHONE_CASH -> "NBE Phone Cash"
            FinanceSource.MY_CIB -> "myCIB"
            FinanceSource.CIB_ARABIC -> "CIB Debit"
            FinanceSource.UNKNOWN -> "Unknown"
        }
    }
}
