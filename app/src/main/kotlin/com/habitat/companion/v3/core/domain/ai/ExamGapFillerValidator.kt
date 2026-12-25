package com.habitat.companion.v3.core.domain.ai

import java.time.LocalDate

/**
 * Strict validator and deterministic offline placeholder generator for exam schedule gap filling.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object ExamGapFillerValidator {
    const val MAX_SUGGESTIONS: Int = 20
    const val MAX_TITLE_LENGTH: Int = 100
    const val MAX_RATIONALE_LENGTH: Int = 180

    fun validate(
        rawSuggestions: List<ExamGapSuggestion>,
        modelUsed: String?,
        warnings: List<String> = emptyList(),
        usedOfflineFallback: Boolean = false,
        errorKind: AiErrorKind? = null
    ): ExamGapFillResult {
        val nextWarnings = warnings.toMutableList()
        var droppedInvalidDates = 0
        val cleaned = rawSuggestions.mapNotNull { item ->
            val title = item.title.trim().take(MAX_TITLE_LENGTH)
            if (title.isEmpty()) return@mapNotNull null

            val rawDate = item.suggestedReviewDateIso?.trim().orEmpty()
            val validDate = if (rawDate.isEmpty()) {
                null
            } else {
                val ok = runCatching { LocalDate.parse(rawDate) }.isSuccess
                if (ok) {
                    rawDate
                } else {
                    droppedInvalidDates++
                    null
                }
            }

            ExamGapSuggestion(
                title = title,
                actIndex = item.actIndex.coerceIn(1, 52),
                suggestedReviewDateIso = validDate,
                rationale = item.rationale.trim().take(MAX_RATIONALE_LENGTH),
                needsManualConfirmation = true
            )
        }

        if (droppedInvalidDates > 0) {
            nextWarnings += "Cleared $droppedInvalidDates invalid ISO date suggestion(s)."
        }
        if (cleaned.size > MAX_SUGGESTIONS) {
            nextWarnings += "Capped exam gap suggestions to $MAX_SUGGESTIONS."
        }

        return ExamGapFillResult(
            suggestions = cleaned.take(MAX_SUGGESTIONS),
            warnings = nextWarnings,
            modelUsed = modelUsed,
            usedOfflineFallback = usedOfflineFallback,
            errorKind = errorKind
        )
    }

    /**
     * Produces evenly spaced generic Act placeholders marked `needsManualConfirmation = true`.
     */
    fun buildOfflineFallback(
        knownModules: List<KnownExamModule>,
        targetActCount: Int,
        startDateIso: String? = null,
        errorKind: AiErrorKind? = null,
        noteOverride: String? = null
    ): ExamGapFillResult {
        val safeTarget = targetActCount.coerceIn(1, MAX_SUGGESTIONS)
        val occupiedActs = knownModules.mapNotNull { it.actIndex }.toSet()
        val baseDate = startDateIso?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val placeholders = mutableListOf<ExamGapSuggestion>()

        for (act in 1..safeTarget) {
            if (act in occupiedActs) continue
            val reviewDate = baseDate?.plusWeeks((act - 1).toLong() * 2L)?.toString()
            placeholders += ExamGapSuggestion(
                title = "Review Checkpoint — Act $act",
                actIndex = act,
                suggestedReviewDateIso = reviewDate,
                rationale = "Offline placeholder for unfilled Act $act. Confirm module and date manually.",
                needsManualConfirmation = true
            )
        }

        return validate(
            rawSuggestions = placeholders,
            modelUsed = null,
            warnings = listOfNotNull(
                noteOverride ?: "Generated offline Act placeholders — review and confirm dates manually."
            ),
            usedOfflineFallback = true,
            errorKind = errorKind
        )
    }
}
