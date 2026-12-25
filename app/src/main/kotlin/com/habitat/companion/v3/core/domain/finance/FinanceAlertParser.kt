package com.habitat.companion.v3.core.domain.finance

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Wave 9 pure-Kotlin bilingual (EN + AR) on-device finance alert parser.
 *
 * Guarantees:
 * - Zero `android.*` imports, zero network calls, zero LLM calls.
 * - Zero ambient wall-clock or timezone calls (caller injects `timestampEpochMs` and `zoneId`).
 * - Strictly `Long` minor-unit arithmetic via `BigDecimal` decimal string parsing (zero binary floating-point math).
 * - Never retains raw message bodies, sender phone numbers, IBANs, OTP codes, or card digits.
 */
object FinanceAlertParser {

    const val FIVE_MINUTES_MS: Long = 5L * 60L * 1000L
    const val MAX_AMOUNT_MINOR: Long = 100_000_000_00L // 100,000,000.00 max sanity cap
    const val MAX_MERCHANT_LENGTH: Int = 48

    private val bidiControlRegex = Regex("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val whitespaceRegex = Regex("\\s+")

    private val otpSecurityPatterns = listOf(
        Regex("\\botp\\b", RegexOption.IGNORE_CASE),
        Regex("one[- ]?time", RegexOption.IGNORE_CASE),
        Regex("\\bpasscode\\b", RegexOption.IGNORE_CASE),
        Regex("\\bpassword\\b", RegexOption.IGNORE_CASE),
        Regex("\\bverification(?:\\s+code)?\\b", RegexOption.IGNORE_CASE),
        Regex("\\bverify\\b", RegexOption.IGNORE_CASE),
        Regex("\\b3d[- ]?secure\\b", RegexOption.IGNORE_CASE),
        Regex("\\b3ds\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsecurity\\s+code\\b", RegexOption.IGNORE_CASE),
        Regex("\\bactivation\\s+code\\b", RegexOption.IGNORE_CASE),
        Regex("\\blogin\\s+(?:alert|code|attempt)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsign[- ]?in\\s+(?:alert|code)\\b", RegexOption.IGNORE_CASE),
        Regex("كود"),
        Regex("رمز"),
        Regex("تحقق"),
        Regex("الرقم السري"),
        Regex("رمز التفعيل")
    )

    private val insufficientBalancePatterns = listOf(
        Regex("insufficient\\s+funds?", RegexOption.IGNORE_CASE),
        Regex("insufficient\\s+balance", RegexOption.IGNORE_CASE),
        Regex("not\\s+enough\\s+(?:funds?|balance)", RegexOption.IGNORE_CASE),
        Regex("غير\\s+كاف"),
        Regex("الرصيد\\s+غير\\s+كاف")
    )

    private val declinedOrFailedPatterns = listOf(
        Regex("\\bdeclined\\b", RegexOption.IGNORE_CASE),
        Regex("\\bfailed\\b", RegexOption.IGNORE_CASE),
        Regex("\\brejected\\b", RegexOption.IGNORE_CASE),
        Regex("\\bunsuccessful\\b", RegexOption.IGNORE_CASE),
        Regex("not\\s+been\\s+charged", RegexOption.IGNORE_CASE),
        Regex("could\\s+not\\s+be\\s+completed", RegexOption.IGNORE_CASE),
        Regex("مرفوض"),
        Regex("تم\\s+رفض"),
        Regex("فشلت"),
        Regex("فشل\\s+ال")
    )

    private val promotionalPatterns = listOf(
        Regex("\\bpromo(?:tion(?:al)?)?\\b", RegexOption.IGNORE_CASE),
        Regex("\\bspecial\\s+offer\\b", RegexOption.IGNORE_CASE),
        Regex("\\boffer\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcashback\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdiscount\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsurvey\\b", RegexOption.IGNORE_CASE),
        Regex("\\bwin\\s+(?:up\\s+to|a)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bspecial\\s+deal\\b", RegexOption.IGNORE_CASE),
        Regex("عرض\\s+خاص"),
        Regex("كاش\\s+باك"),
        Regex("استمتع\\s+ب"),
        Regex("اربح")
    )

    private val balanceOnlyPatterns = listOf(
        Regex("balance\\s+inquiry", RegexOption.IGNORE_CASE),
        Regex("available\\s+balance\\s+is", RegexOption.IGNORE_CASE),
        Regex("your\\s+current\\s+balance\\s+is", RegexOption.IGNORE_CASE),
        Regex("استعلام\\s+عن\\s+الرصيد"),
        Regex("رصيدك\\s+المتاح\\s+هو")
    )

    private val refundKeywords = listOf(
        "refund", "refunded", "reversal", "chargeback", "credited back",
        "استرداد", "تم رد", "مرتجع"
    )

    private val internalTransferKeywords = listOf(
        "own account", "same account", "to self", "between your accounts",
        "wallet top-up", "wallet top up", "top-up to your wallet",
        "تحويل لحسابك", "بين حساباتك", "شحن محفظتك"
    )

    private val incomeKeywords = listOf(
        "received", "deposited", "credited", "salary", "incoming",
        "added to", "transfer from", "تم إضافة", "تم اضافة", "تم إيداع",
        "تم ايداع", "تم استلام", "إضافة مبلغ", "تحويل وارد", "إيداع", "راتب"
    )

    private val expenseKeywords = listOf(
        "paid", "purchase", "purchased", "charged", "debited", "spent",
        "withdrawn", "sent", "transferred", "payment", "instant payment",
        "تم خصم", "خصم مبلغ", "تم دفع", "تم شراء", "سحب مبلغ",
        "تم تحويل", "خصم", "دفع", "شراء", "سحب", "تحويل"
    )

    private val amountWithCurrencyPatterns = listOf(
        Regex("(EGP|USD|SAR|EUR|AED|LE|L\\.E\\.|\\$|€)\\s*([0-9][0-9.,]*)", RegexOption.IGNORE_CASE),
        Regex("([0-9][0-9.,]*)\\s*(EGP|USD|SAR|EUR|AED|LE|L\\.E\\.|ج\\.م|جنيه(?:ا|اً| مصري)?|ريال|ر\\.س|درهم|د\\.إ|\\$|€)", RegexOption.IGNORE_CASE)
    )

    private val trailingBalanceOrFeeRegex = Regex(
        "(?:\\b(?:avail(?:able)?\\s+bal(?:ance)?|new\\s+bal(?:ance)?|current\\s+bal(?:ance)?|bal(?:ance)?|fee|fees)\\b|الرصيد(?:\\s+المتاح)?|رسوم).*$",
        RegexOption.IGNORE_CASE
    )

    private val merchantPatterns = listOf(
        Regex("(?:لدى|من حساب|من طرف|إلى|الى|عند)\\s+([^.,;\\n\\r]+)"),
        Regex("\\b(?:at|to|from|merchant)\\s+([^.,;\\n\\r]+)", RegexOption.IGNORE_CASE)
    )

    private val ibanRegex = Regex("\\b[A-Z]{2}[0-9]{2}[A-Z0-9]{10,30}\\b", RegexOption.IGNORE_CASE)
    private val cardTailRegex = Regex(
        "(?:ending\\s+in|card\\s*#?|بطاقة|كارت)\\s*[*xX•\\-]*[0-9]{3,16}|[*xX•]{2,}[0-9]{2,8}",
        RegexOption.IGNORE_CASE
    )
    private val phoneRegex = Regex("\\+?[0-9][0-9\\s\\-()]{6,}[0-9]")
    private val refNumberRegex = Regex(
        "\\b(?:ref(?:erence)?|trx|txn|auth|id|order)\\s*[:#\\-]?\\s*[A-Za-z0-9\\-]{3,}|مرجع\\s*[:#\\-]?\\s*[A-Za-z0-9\\-]+",
        RegexOption.IGNORE_CASE
    )
    private val paymobPrefixRegex = Regex("\\bPAYMOB[\\-_\\s]*", RegexOption.IGNORE_CASE)
    private val longDigitsRegex = Regex("[0-9]{4,}")
    private val merchantNoiseTailRegex = Regex(
        "\\s+(?:on|using|via|ref|reference|bal|balance|card|ending|available|بتاريخ|مرجع|بطاقة|الرصيد|يوم)(?:\\b|$).*$",
        RegexOption.IGNORE_CASE
    )
    private val leadingDayNoiseRegex = Regex("^\\s*[0-9]{1,2}\\s*(?:يوم|day|days)\\s*", RegexOption.IGNORE_CASE)

    private val categoryRules: List<Pair<FinanceCategory, List<String>>> = listOf(
        FinanceCategory.FOOD_DELIVERY to listOf("talabat", "elmenus", "rabbit", "breadfast", "uber eats", "delivery", "طلبات"),
        FinanceCategory.DINING_CAFE to listOf("cafe", "coffee", "espresso", "starbucks", "costa", "restaurant", "burger", "pizza", "bistro", "bakery", "قهوة", "مطعم", "كافيه"),
        FinanceCategory.GROCERIES to listOf("carrefour", "metro", "seoudi", "spinneys", "market", "supermarket", "grocery", "groceries", "hyper", "سوبر ماركت", "ماركت"),
        FinanceCategory.TRANSPORT_RIDESHARE to listOf("uber", "careem", "indrive", "didi", "swvl", "metro ticket", "fuel", "petrol", "gas station", "total", "chillout", "وقود", "بنزين"),
        FinanceCategory.CINEMA_ENTERTAINMENT to listOf("cinema", "vox", "imax", "movie", "ticket", "tickets", "tazkarti", "theatre", "theater", "concert", "سينما", "تذاكر"),
        FinanceCategory.HEALTH_GYM to listOf("pharmacy", "el ezaby", "ezaby", "gym", "fitness", "clinic", "hospital", "medical", "doctor", "صيدلية", "مستشفى", "عيادة", "جيم"),
        FinanceCategory.EDUCATION_STUDY to listOf("bookshop", "bookstore", "udemy", "coursera", "university", "tuition", "course", "books", "stationery", "مكتبة", "جامعة", "كورس"),
        FinanceCategory.UTILITIES_BILLS to listOf("electricity", "water", "gas bill", "internet", "telecom", "vodafone", "orange", "etisalat", "we ", "fawry", "bill", "فاتورة", "كهرباء", "مياه", "غاز"),
        FinanceCategory.SUBSCRIPTIONS to listOf("netflix", "spotify", "youtube", "apple", "google play", "icloud", "subscription", "patreon", "اشتراك"),
        FinanceCategory.SHOPPING to listOf("amazon", "noon", "jumia", "store", "shop", "mall", "zara", "h&m", "ikea", "متجر", "مول")
    )

    fun stripBidiAndNormalizeDigits(input: String): String {
        val stripped = bidiControlRegex.replace(input, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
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
        return whitespaceRegex.replace(sb.toString().trim(), " ")
    }

    fun parse(
        senderOrPackage: String,
        rawText: String,
        sourceChannel: FinanceSourceChannel,
        occurredAtEpochMs: Long,
        zoneId: ZoneId
    ): FinanceParseOutcome {
        val normalizedBody = stripBidiAndNormalizeDigits(rawText)
        val normalizedSender = stripBidiAndNormalizeDigits(senderOrPackage)
        if (normalizedBody.isEmpty()) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.NO_MONETARY_AMOUNT)
        }

        // Step 1: Hard-skip security / OTP / declined / promo / balance-only alerts BEFORE amount parsing.
        if (otpSecurityPatterns.any { it.containsMatchIn(normalizedBody) }) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.OTP_OR_SECURITY_ALERT)
        }
        if (insufficientBalancePatterns.any { it.containsMatchIn(normalizedBody) }) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.INSUFFICIENT_BALANCE_NOTICE)
        }
        if (declinedOrFailedPatterns.any { it.containsMatchIn(normalizedBody) }) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.DECLINED_OR_FAILED)
        }
        if (promotionalPatterns.any { it.containsMatchIn(normalizedBody) }) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.PROMOTIONAL_NOISE)
        }
        val lowerBody = normalizedBody.lowercase(Locale.ROOT)
        val classifiedDirection = classifyDirection(lowerBody)
        if (balanceOnlyPatterns.any { it.containsMatchIn(normalizedBody) } && classifiedDirection == null) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.NO_MONETARY_AMOUNT)
        }

        // Step 2: Exact minor-unit amount extraction (strip trailing balance/fee clauses first when needed).
        val amountCandidateText = stripTrailingBalanceOrFee(normalizedBody)
        val extracted = extractAmountAndCurrency(amountCandidateText)
            ?: extractAmountAndCurrency(normalizedBody)
            ?: return FinanceParseOutcome.Skipped(FinanceSkipReason.NO_MONETARY_AMOUNT)

        val (amountMinor, currencyCode) = extracted
        if (amountMinor <= 0L || amountMinor > MAX_AMOUNT_MINOR) {
            return FinanceParseOutcome.Skipped(FinanceSkipReason.ZERO_OR_INVALID_AMOUNT)
        }

        // Step 3: Direction classification.
        val direction = classifiedDirection
            ?: return FinanceParseOutcome.Skipped(FinanceSkipReason.NO_MONETARY_AMOUNT)

        // Step 4: Sanitization, provider label, category inference, and canonical fingerprint.
        val providerLabel = inferProviderLabel(normalizedSender, lowerBody)
        val sanitizedMerchant = sanitizeMerchantLabel(extractRawMerchant(normalizedBody), providerLabel)
        val category = inferCategory(direction, sanitizedMerchant, lowerBody)
        val localDateIso = Instant.ofEpochMilli(occurredAtEpochMs).atZone(zoneId).toLocalDate().toString()
        val fingerprint = computeFingerprintSha256(
            occurredAtEpochMs = occurredAtEpochMs,
            localDateIso = localDateIso,
            currencyCode = currencyCode,
            amountMinor = amountMinor,
            direction = direction,
            sanitizedMerchantLabel = sanitizedMerchant
        )

        return FinanceParseOutcome.Parsed(
            ParsedFinanceTransaction(
                fingerprintSha256 = fingerprint,
                occurredAtEpochMs = occurredAtEpochMs,
                localDateIso = localDateIso,
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                direction = direction,
                category = category,
                sanitizedMerchantLabel = sanitizedMerchant,
                providerLabel = providerLabel,
                sourceChannel = sourceChannel,
                mergedSources = setOf(sourceChannel)
            )
        )
    }

    fun computeFingerprintSha256(
        occurredAtEpochMs: Long,
        localDateIso: String,
        currencyCode: String,
        amountMinor: Long,
        direction: FinanceDirection,
        sanitizedMerchantLabel: String
    ): String {
        val fiveMinuteBucket = occurredAtEpochMs / FIVE_MINUTES_MS
        val merchantToken = normalizeMerchantToken(sanitizedMerchantLabel)
        val canonical = buildString {
            append(localDateIso)
            append(':')
            append(fiveMinuteBucket)
            append('|')
            append(currencyCode.trim().uppercase(Locale.ROOT))
            append('|')
            append(amountMinor)
            append('|')
            append(direction.name)
            append('|')
            append(merchantToken)
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeMerchantToken(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), " ")
            .trim()

    fun sanitizeMerchantLabel(rawMerchant: String?, fallbackLabel: String): String {
        if (rawMerchant.isNullOrBlank()) return fallbackLabel.take(MAX_MERCHANT_LENGTH)
        var cleaned = stripBidiAndNormalizeDigits(rawMerchant)
        cleaned = paymobPrefixRegex.replace(cleaned, "")
        cleaned = merchantNoiseTailRegex.replace(cleaned, "")
        cleaned = leadingDayNoiseRegex.replace(cleaned, "")
        cleaned = ibanRegex.replace(cleaned, "")
        cleaned = cardTailRegex.replace(cleaned, "")
        cleaned = refNumberRegex.replace(cleaned, "")
        cleaned = phoneRegex.replace(cleaned, "")
        cleaned = longDigitsRegex.replace(cleaned, "")
        cleaned = cleaned
            .replace(Regex("[*_•]+"), " ")
            .replace(whitespaceRegex, " ")
            .trim()
            .trimEnd('.', ',', ';', ':', '-', '/')
        return if (cleaned.length < 2) {
            fallbackLabel.take(MAX_MERCHANT_LENGTH)
        } else {
            cleaned.take(MAX_MERCHANT_LENGTH)
        }
    }

    internal fun parseDecimalToMinorUnits(raw: String): Long? {
        val cleaned = raw.trim().trimEnd('.', ',')
        if (cleaned.isEmpty()) return null
        val lastDot = cleaned.lastIndexOf('.')
        val lastComma = cleaned.lastIndexOf(',')
        val normalized = when {
            lastDot >= 0 && lastComma >= 0 -> {
                if (lastDot > lastComma) cleaned.replace(",", "")
                else cleaned.replace(".", "").replace(',', '.')
            }
            lastComma >= 0 -> {
                val digitsAfter = cleaned.length - lastComma - 1
                if (digitsAfter in 1..2) cleaned.replace(',', '.') else cleaned.replace(",", "")
            }
            else -> cleaned
        }
        return runCatching {
            val decimal = BigDecimal(normalized)
            if (decimal <= BigDecimal.ZERO) return@runCatching null
            val scaled = decimal.setScale(2, RoundingMode.DOWN)
            val minor = scaled.movePointRight(2).longValueExact()
            if (minor in 1L..MAX_AMOUNT_MINOR) minor else null
        }.getOrNull()
    }

    private fun stripTrailingBalanceOrFee(normalizedBody: String): String {
        val stripped = trailingBalanceOrFeeRegex.replace(normalizedBody, "").trim()
        return if (stripped.isNotEmpty() && extractAmountAndCurrency(stripped) != null) {
            stripped
        } else {
            normalizedBody
        }
    }

    private fun extractAmountAndCurrency(text: String): Pair<Long, String>? {
        val prefixMatch = amountWithCurrencyPatterns[0].find(text)
        if (prefixMatch != null) {
            val currency = normalizeCurrencyCode(prefixMatch.groupValues[1])
            val amount = parseDecimalToMinorUnits(prefixMatch.groupValues[2])
            if (amount != null) return amount to currency
        }
        val suffixMatch = amountWithCurrencyPatterns[1].find(text)
        if (suffixMatch != null) {
            val amount = parseDecimalToMinorUnits(suffixMatch.groupValues[1])
            val currency = normalizeCurrencyCode(suffixMatch.groupValues[2])
            if (amount != null) return amount to currency
        }
        return null
    }

    private fun normalizeCurrencyCode(rawToken: String): String =
        when (rawToken.trim().uppercase(Locale.ROOT)) {
            "EGP", "LE", "L.E.", "ج.م", "جنيه", "جنيها", "جنيهاً", "جنيه مصري" -> "EGP"
            "USD", "$" -> "USD"
            "SAR", "ر.س", "ريال" -> "SAR"
            "EUR", "€" -> "EUR"
            "AED", "د.إ", "درهم" -> "AED"
            else -> rawToken.trim().uppercase(Locale.ROOT).take(3).ifEmpty { "EGP" }
        }

    private fun classifyDirection(lowerBody: String): FinanceDirection? = when {
        refundKeywords.any { lowerBody.contains(it) } -> FinanceDirection.REFUND_REVERSAL
        internalTransferKeywords.any { lowerBody.contains(it) } -> FinanceDirection.TRANSFER_INTERNAL
        incomeKeywords.any { lowerBody.contains(it) } -> FinanceDirection.INCOME
        expenseKeywords.any { lowerBody.contains(it) } -> FinanceDirection.EXPENSE
        else -> null
    }

    private fun inferProviderLabel(normalizedSender: String, lowerBody: String): String {
        val s = normalizedSender.lowercase(Locale.ROOT)
        return when {
            s.contains("instapay") || lowerBody.contains("instapay") || lowerBody.contains("instant payment") || lowerBody.contains("إنستاباي") || lowerBody.contains("انستاباي") -> "Instant Transfer"
            s.contains("telda") || lowerBody.contains("telda") || lowerBody.contains("prepaid") -> "Prepaid Card"
            s.contains("wallet") || s.contains("phonecash") || s.contains("phone cash") || lowerBody.contains("wallet") || lowerBody.contains("فون كاش") || lowerBody.contains("محفظة") -> "Mobile Wallet"
            else -> "Bank"
        }
    }

    private fun extractRawMerchant(normalizedText: String): String? {
        for (pattern in merchantPatterns) {
            val match = pattern.find(normalizedText)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun inferCategory(
        direction: FinanceDirection,
        sanitizedMerchant: String,
        lowerBody: String
    ): FinanceCategory {
        if (direction == FinanceDirection.TRANSFER_INTERNAL) return FinanceCategory.TRANSFER
        if (direction == FinanceDirection.INCOME) return FinanceCategory.INCOME_GENERAL
        val haystack = "${sanitizedMerchant.lowercase(Locale.ROOT)} $lowerBody"
        for ((category, tokens) in categoryRules) {
            if (tokens.any { haystack.contains(it) }) return category
        }
        return FinanceCategory.UNCATEGORIZED
    }
}
