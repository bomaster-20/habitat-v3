package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure-JVM strict parser for Gemini `generateContent` responses.
 * Handles thinking-model parts (`thought: true`), `MAX_TOKENS`, `SAFETY_BLOCKED`,
 * markdown-fence wrapping, and strict client-side validation + clamping.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object GeminiResponseParser {

    sealed interface ExtractResult {
        data class Ok(val jsonObject: JsonObject) : ExtractResult
        data class Err(val kind: AiErrorKind, val message: String) : ExtractResult
    }

    private val strictJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun extractJsonObject(rawResponseJson: String): ExtractResult {
        if (rawResponseJson.isBlank()) {
            return ExtractResult.Err(AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT, "Empty AI response body.")
        }
        val root = runCatching { strictJson.parseToJsonElement(rawResponseJson) as? JsonObject }.getOrNull()
            ?: return ExtractResult.Err(AiErrorKind.SCHEMA_MISMATCH, "AI response root is not valid JSON.")

        val blockReason = (root["promptFeedback"] as? JsonObject)
            ?.get("blockReason")
            ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        if (!blockReason.isNullOrBlank()) {
            return ExtractResult.Err(AiErrorKind.SAFETY_BLOCKED, "Blocked by safety filter ($blockReason).")
        }

        val candidates = root["candidates"] as? JsonArray
            ?: return ExtractResult.Err(AiErrorKind.SCHEMA_MISMATCH, "Missing candidates array in AI response.")
        val first = candidates.firstOrNull()?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: return ExtractResult.Err(AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT, "AI returned no candidates.")

        val finishReason = first["finishReason"]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        when (finishReason?.uppercase()) {
            "MAX_TOKENS" -> return ExtractResult.Err(
                AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT,
                "Model hit maxOutputTokens before completing JSON."
            )
            "SAFETY", "RECITATION", "PROHIBITED_CONTENT", "SPII" -> return ExtractResult.Err(
                AiErrorKind.SAFETY_BLOCKED,
                "Output blocked by model policy ($finishReason)."
            )
        }

        val parts = (first["content"] as? JsonObject)?.get("parts") as? JsonArray
            ?: return ExtractResult.Err(AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT, "Missing response content parts.")

        // Gemini 4 thinking models may emit thought parts before the JSON answer part.
        val answerText = parts.asSequence()
            .mapNotNull { it as? JsonObject }
            .filterNot { part ->
                runCatching { part["thought"]?.jsonPrimitive?.booleanOrNull == true }.getOrDefault(false)
            }
            .mapNotNull { part ->
                runCatching { part["text"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }
            .lastOrNull { it.isNotBlank() }
            ?: return ExtractResult.Err(AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT, "Missing answer text part.")

        val unwrapped = stripMarkdownCodeFences(answerText)
        val inner = runCatching { strictJson.parseToJsonElement(unwrapped) as? JsonObject }.getOrNull()
            ?: return ExtractResult.Err(AiErrorKind.SCHEMA_MISMATCH, "Model output was not a JSON object.")
        return ExtractResult.Ok(inner)
    }

    /**
     * Parses a study photo proof response. Any missing `verdict` or blank `reason`
     * returns `DEFERRED_GRACE_WINDOW` with `SCHEMA_MISMATCH` and **strictly `0m` payout**.
     */
    fun parseStudyProof(
        rawResponseJson: String,
        request: StudyProofRequest,
        rewardMinutes: Int,
        modelUsed: String?,
        nowEpochMs: Long,
        graceWindowMs: Long = StudyProofPolicy.DEFAULT_GRACE_WINDOW_MS
    ): StudyProofEvaluation {
        val extracted = extractJsonObject(rawResponseJson)
        if (extracted is ExtractResult.Err) {
            return StudyProofPolicy.buildDeferredGraceEvaluation(
                request = request,
                errorKind = extracted.kind,
                reason = extracted.message,
                modelUsed = modelUsed,
                nowEpochMs = nowEpochMs,
                graceWindowMs = graceWindowMs
            )
        }
        val obj = (extracted as ExtractResult.Ok).jsonObject
        val verdictStr = obj.stringOrNull("verdict")?.trim()?.uppercase()
        val verdict = when (verdictStr) {
            "PASS" -> StudyProofVerdict.PASS
            "FAIL" -> StudyProofVerdict.FAIL
            else -> return StudyProofPolicy.buildDeferredGraceEvaluation(
                request = request,
                errorKind = AiErrorKind.SCHEMA_MISMATCH,
                reason = "Missing or invalid verdict in AI reply — deferred (0m awarded).",
                modelUsed = modelUsed,
                nowEpochMs = nowEpochMs,
                graceWindowMs = graceWindowMs
            )
        }
        val reason = obj.stringOrNull("reason")?.trim().orEmpty()
        if (reason.isEmpty()) {
            return StudyProofPolicy.buildDeferredGraceEvaluation(
                request = request,
                errorKind = AiErrorKind.SCHEMA_MISMATCH,
                reason = "AI reply omitted required explanation reason — deferred (0m awarded).",
                modelUsed = modelUsed,
                nowEpochMs = nowEpochMs,
                graceWindowMs = graceWindowMs
            )
        }
        val confidence = (obj.doubleOrNull("confidence") ?: 0.5).coerceIn(0.0, 1.0)
        val flags = (obj["antiCheatFlags"] as? JsonArray)
            ?.mapNotNull { elem ->
                val name = runCatching { elem.jsonPrimitive.contentOrNull?.trim()?.uppercase() }.getOrNull()
                StudyProofAntiCheatFlag.entries.firstOrNull { it.name == name }
            }
            ?.distinct()
            ?.ifEmpty { listOf(StudyProofAntiCheatFlag.NONE) }
            ?: listOf(StudyProofAntiCheatFlag.NONE)

        return StudyProofEvaluation(
            draftId = request.draftId,
            taskId = request.taskId,
            verdict = verdict,
            payoutMinutes = StudyProofPolicy.resolvePayoutMinutes(verdict, rewardMinutes),
            confidence = confidence,
            reason = reason.take(240),
            antiCheatFlags = flags,
            modelUsed = modelUsed,
            errorKind = null,
            graceExpiresAtEpochMs = null,
            evaluatedAtEpochMs = nowEpochMs
        )
    }

    fun parseNonStudyEstimate(
        rawResponseJson: String,
        request: NonStudyAiEstimateRequest,
        modelUsed: String?
    ): NonStudyAiEstimateResult {
        val extracted = extractJsonObject(rawResponseJson)
        if (extracted is ExtractResult.Err) {
            return NonStudyEstimator.estimateOffline(
                request = request,
                errorKind = extracted.kind,
                noteOverride = "AI reply invalid (${extracted.kind.name}) — used preset/default estimate."
            )
        }
        val obj = (extracted as ExtractResult.Ok).jsonObject
        val duration = obj.intOrNull("durationMinutes")
        val reward = obj.intOrNull("suggestedRewardMinutes")
        if (duration == null || reward == null) {
            return NonStudyEstimator.estimateOffline(
                request = request,
                errorKind = AiErrorKind.SCHEMA_MISMATCH,
                noteOverride = "Missing duration/reward fields — used preset/default estimate."
            )
        }
        val reason = obj.stringOrNull("reason") ?: "Estimated by Gemini ($modelUsed)."
        return NonStudyEstimator.clampEstimate(
            durationMinutes = duration,
            suggestedRewardMinutes = reward,
            category = NonStudyEstimator.presetById(request.presetId)?.category ?: TimeBankCategory.TASKS_MISC,
            reason = reason,
            modelUsed = modelUsed,
            usedOfflineFallback = false
        )
    }

    fun parseVoiceTasks(
        rawResponseJson: String,
        rawTranscript: String,
        modelUsed: String?
    ): ParsedVoiceTaskBatch {
        val extracted = extractJsonObject(rawResponseJson)
        if (extracted is ExtractResult.Err) {
            return VoiceTaskValidator.parseOfflineBasic(
                transcript = rawTranscript,
                errorKind = extracted.kind,
                warningNote = "AI parse failed (${extracted.kind.name}) — used basic offline splitter."
            )
        }
        val obj = (extracted as ExtractResult.Ok).jsonObject
        val arr = obj["tasks"] as? JsonArray
            ?: return VoiceTaskValidator.parseOfflineBasic(
                transcript = rawTranscript,
                errorKind = AiErrorKind.SCHEMA_MISMATCH,
                warningNote = "AI reply missing 'tasks' array — used basic offline splitter."
            )
        val rawWarnings = (obj["warnings"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull()?.takeIf(String::isNotEmpty) }
            .orEmpty()

        val rawTasks = arr.mapNotNull { elem ->
            val t = elem as? JsonObject ?: return@mapNotNull null
            val title = t.stringOrNull("title") ?: return@mapNotNull null
            val category = t.stringOrNull("timeBankCategory")?.uppercase()?.let { name ->
                TimeBankCategory.entries.firstOrNull { it.name == name }
            } ?: TimeBankCategory.TASKS_MISC
            ParsedVoiceTask(
                title = title,
                estimatedMinutes = t.intOrNull("estimatedMinutes"),
                timeBankCategory = category,
                recurrenceRule = t.stringOrNull("recurrenceRule") ?: "NONE",
                studyProofRequired = t.booleanOrNull("studyProofRequired") ?: false,
                proofContextTag = t.stringOrNull("proofContextTag"),
                calendarStartIsoHint = t.stringOrNull("calendarStartIsoHint"),
                calendarDurationMinutes = t.intOrNull("calendarDurationMinutes"),
                confidence = t.doubleOrNull("confidence") ?: 0.7
            )
        }
        return VoiceTaskValidator.validateAndClamp(
            rawTasks = rawTasks,
            rawTranscript = rawTranscript,
            modelUsed = modelUsed,
            warnings = rawWarnings,
            usedOfflineFallback = false
        )
    }

    fun parseExamGapFill(
        rawResponseJson: String,
        knownModules: List<KnownExamModule>,
        targetActCount: Int,
        startDateIso: String?,
        modelUsed: String?
    ): ExamGapFillResult {
        val extracted = extractJsonObject(rawResponseJson)
        if (extracted is ExtractResult.Err) {
            return ExamGapFillerValidator.buildOfflineFallback(
                knownModules = knownModules,
                targetActCount = targetActCount,
                startDateIso = startDateIso,
                errorKind = extracted.kind,
                noteOverride = "AI reply invalid (${extracted.kind.name}) — generated offline Act placeholders."
            )
        }
        val obj = (extracted as ExtractResult.Ok).jsonObject
        val arr = obj["suggestions"] as? JsonArray
            ?: return ExamGapFillerValidator.buildOfflineFallback(
                knownModules = knownModules,
                targetActCount = targetActCount,
                startDateIso = startDateIso,
                errorKind = AiErrorKind.SCHEMA_MISMATCH,
                noteOverride = "AI reply missing 'suggestions' array — generated offline placeholders."
            )
        val rawWarnings = (obj["warnings"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull()?.takeIf(String::isNotEmpty) }
            .orEmpty()

        val suggestions = arr.mapNotNull { elem ->
            val s = elem as? JsonObject ?: return@mapNotNull null
            val title = s.stringOrNull("title") ?: return@mapNotNull null
            val actIndex = s.intOrNull("actIndex") ?: return@mapNotNull null
            ExamGapSuggestion(
                title = title,
                actIndex = actIndex,
                suggestedReviewDateIso = s.stringOrNull("suggestedReviewDateIso"),
                rationale = s.stringOrNull("rationale").orEmpty(),
                needsManualConfirmation = true
            )
        }
        return ExamGapFillerValidator.validate(
            rawSuggestions = suggestions,
            modelUsed = modelUsed,
            warnings = rawWarnings,
            usedOfflineFallback = false
        )
    }

    private fun stripMarkdownCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val withoutOpening = trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .trimStart()
        return if (withoutOpening.endsWith("```")) {
            withoutOpening.removeSuffix("```").trim()
        } else {
            withoutOpening.trim()
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.intOrNull(key: String): Int? =
        runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull()

    private fun JsonObject.doubleOrNull(key: String): Double? =
        runCatching { this[key]?.jsonPrimitive?.doubleOrNull }.getOrNull()

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()
}
