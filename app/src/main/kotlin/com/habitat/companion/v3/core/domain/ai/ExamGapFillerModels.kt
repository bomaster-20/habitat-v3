package com.habitat.companion.v3.core.domain.ai

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin contracts for exam schedule gap filling (Acts & review checkpoints).
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
@Serializable
data class KnownExamModule(
    val name: String,
    val examDateIso: String? = null,
    val actIndex: Int? = null
)

@Serializable
data class ExamGapSuggestion(
    val title: String,
    val actIndex: Int,
    val suggestedReviewDateIso: String? = null,
    val rationale: String = "",
    val needsManualConfirmation: Boolean = true
)

@Serializable
data class ExamGapFillResult(
    val suggestions: List<ExamGapSuggestion>,
    val warnings: List<String> = emptyList(),
    val modelUsed: String? = null,
    val usedOfflineFallback: Boolean = false,
    val errorKind: AiErrorKind? = null
)
