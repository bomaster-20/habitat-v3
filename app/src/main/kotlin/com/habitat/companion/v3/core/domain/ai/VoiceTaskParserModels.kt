package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin contracts for Speech-to-Text ("Yap My Tasks") parsing.
 * Designed for direct consumption by Wave 4 (Tasks.org) and Wave 5 (Calendar).
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
@Serializable
data class ParsedVoiceTask(
    val title: String,
    val estimatedMinutes: Int? = null,
    val timeBankCategory: TimeBankCategory = TimeBankCategory.TASKS_MISC,
    val recurrenceRule: String = "NONE",
    val studyProofRequired: Boolean = false,
    val proofContextTag: String? = null,
    val calendarStartIsoHint: String? = null,
    val calendarDurationMinutes: Int? = null,
    val confidence: Double = 0.7
)

@Serializable
data class ParsedVoiceTaskBatch(
    val rawTranscript: String,
    val tasks: List<ParsedVoiceTask>,
    val warnings: List<String> = emptyList(),
    val modelUsed: String? = null,
    val usedOfflineFallback: Boolean = false,
    val errorKind: AiErrorKind? = null
)
