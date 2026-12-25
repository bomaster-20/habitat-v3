package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Strict validator, clamper, and deterministic offline fallback parser for "Yap My Tasks".
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object VoiceTaskValidator {
    const val MAX_TASKS_PER_BATCH: Int = 12
    const val MAX_TITLE_LENGTH: Int = 120
    const val MAX_PROOF_CONTEXT_LENGTH: Int = 80
    const val MIN_TASK_MINUTES: Int = 5
    const val MAX_TASK_MINUTES: Int = 240
    const val MIN_CALENDAR_MINUTES: Int = 15
    const val MAX_CALENDAR_MINUTES: Int = 240

    val ALLOWED_RECURRENCE_RULES: Set<String> = setOf(
        "NONE",
        "DAILY",
        "WEEKDAYS",
        "WEEKENDS",
        "WEEKLY",
        "CUSTOM"
    )

    private val leadingBulletRegex = Regex("""^\s*([-*•]|\d+[.)])\s+""")
    private val splitRegex = Regex("""[\n;]+|,\s+""")
    private val studyKeywords = listOf(
        "study", "mcq", "mcqs", "lecture", "lab", "exam", "chapter",
        "anatomy", "physiology", "pathology", "pharmacology", "notes", "quiz", "anki"
    )

    fun validateAndClamp(
        rawTasks: List<ParsedVoiceTask>,
        rawTranscript: String,
        modelUsed: String?,
        warnings: List<String> = emptyList(),
        usedOfflineFallback: Boolean = false,
        errorKind: AiErrorKind? = null
    ): ParsedVoiceTaskBatch {
        val nextWarnings = warnings.toMutableList()
        val cleaned = rawTasks.mapNotNull { task ->
            val title = task.title.trim().replace(Regex("""\s+"""), " ").take(MAX_TITLE_LENGTH)
            if (title.isEmpty()) return@mapNotNull null

            val recurrence = task.recurrenceRule.trim().uppercase().let { rule ->
                if (rule in ALLOWED_RECURRENCE_RULES) rule else "NONE"
            }
            val safeEst = task.estimatedMinutes?.coerceIn(MIN_TASK_MINUTES, MAX_TASK_MINUTES)
            val safeCalDuration = task.calendarDurationMinutes?.coerceIn(MIN_CALENDAR_MINUTES, MAX_CALENDAR_MINUTES)
            val safeCalStart = sanitizeIsoHint(task.calendarStartIsoHint)
            val safeProofTag = task.proofContextTag
                ?.trim()
                ?.take(MAX_PROOF_CONTEXT_LENGTH)
                ?.ifEmpty { null }
                ?: if (task.studyProofRequired) title.take(MAX_PROOF_CONTEXT_LENGTH) else null

            ParsedVoiceTask(
                title = title,
                estimatedMinutes = safeEst,
                timeBankCategory = task.timeBankCategory,
                recurrenceRule = recurrence,
                studyProofRequired = task.studyProofRequired,
                proofContextTag = safeProofTag,
                calendarStartIsoHint = safeCalStart,
                calendarDurationMinutes = safeCalDuration,
                confidence = task.confidence.coerceIn(0.0, 1.0)
            )
        }

        if (cleaned.size > MAX_TASKS_PER_BATCH) {
            nextWarnings += "Capped batch to $MAX_TASKS_PER_BATCH tasks (dropped ${cleaned.size - MAX_TASKS_PER_BATCH})."
        }

        return ParsedVoiceTaskBatch(
            rawTranscript = rawTranscript.trim().take(2_000),
            tasks = cleaned.take(MAX_TASKS_PER_BATCH),
            warnings = nextWarnings,
            modelUsed = modelUsed,
            usedOfflineFallback = usedOfflineFallback,
            errorKind = errorKind
        )
    }

    /**
     * Zero-network basic fallback splitting simple newline/semicolon/comma-separated spoken items.
     */
    fun parseOfflineBasic(
        transcript: String,
        errorKind: AiErrorKind? = null,
        warningNote: String? = null
    ): ParsedVoiceTaskBatch {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) {
            return ParsedVoiceTaskBatch(
                rawTranscript = "",
                tasks = emptyList(),
                warnings = listOfNotNull(warningNote ?: "Empty transcript — nothing to parse."),
                usedOfflineFallback = true,
                errorKind = errorKind
            )
        }

        val rawItems = trimmed.split(splitRegex)
            .map { it.replace(leadingBulletRegex, "").trim() }
            .filter { it.isNotEmpty() }

        val parsed = rawItems.map { item ->
            val lower = item.lowercase()
            val isStudy = studyKeywords.any { lower.contains(it) }
            val category = when {
                "anki" in lower -> TimeBankCategory.ANKI
                "lecture" in lower -> TimeBankCategory.LECTURES
                "lab" in lower -> TimeBankCategory.LABS
                else -> TimeBankCategory.TASKS_MISC
            }
            ParsedVoiceTask(
                title = item.take(MAX_TITLE_LENGTH),
                estimatedMinutes = if (isStudy) 30 else null,
                timeBankCategory = category,
                recurrenceRule = "NONE",
                studyProofRequired = isStudy,
                proofContextTag = if (isStudy) item.take(MAX_PROOF_CONTEXT_LENGTH) else null,
                confidence = 0.55
            )
        }

        val warnings = buildList {
            if (!warningNote.isNullOrBlank()) add(warningNote)
            add("Parsed offline using basic delimiter splitter — review task fields before saving.")
        }
        return validateAndClamp(
            rawTasks = parsed,
            rawTranscript = trimmed,
            modelUsed = null,
            warnings = warnings,
            usedOfflineFallback = true,
            errorKind = errorKind
        )
    }

    private fun sanitizeIsoHint(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return when {
            runCatching { Instant.parse(cleaned) }.isSuccess -> cleaned
            runCatching { LocalDateTime.parse(cleaned) }.isSuccess -> cleaned
            runCatching { LocalDate.parse(cleaned) }.isSuccess -> cleaned
            else -> null
        }
    }
}
