package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiResponseParserTest {

    private val request = StudyProofRequest(
        draftId = "draft_1",
        taskId = "task_1",
        exactTaskTitle = "Solve 20 renal physiology MCQs",
        subjectOrModuleHint = "Renal",
        imageSha256 = "deadbeef",
        imageBytesSize = 12_000,
        capturedAtEpochMs = 5_000_000L
    )

    @Test
    fun schemaBuilder_setsResponseSchemaMimeTypeAndMinThinkingBudget() {
        val body = GeminiJsonSchemaBuilder.buildStudyProofRequestBody(
            request = request,
            imageBase64 = "AAAA",
            config = AiRuntimeConfig(maxOutputTokens = 2048)
        )
        val root = Json.parseToJsonElement(body).jsonObject
        val genCfg = root["generationConfig"]!!.jsonObject
        assertEquals("application/json", genCfg["responseMimeType"]!!.jsonPrimitive.content)
        assertNotNull(genCfg["responseSchema"])
        assertTrue(genCfg["maxOutputTokens"]!!.jsonPrimitive.int >= 2048)

        val promptText = root["contents"]!!.toString()
        assertTrue(promptText.contains("Solve 20 renal physiology MCQs"))
        assertFalse(promptText.contains("\"antiCheatFlags\""))
    }

    @Test
    fun extractAndHttpMapping_handleMaxTokensSafetyAndStatusCodes() {
        val maxTokensJson = """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"{\"verdict\":\"PA"}]}}]}"""
        val maxErr = GeminiResponseParser.extractJsonObject(maxTokensJson) as GeminiResponseParser.ExtractResult.Err
        assertEquals(AiErrorKind.EMPTY_OR_TRUNCATED_OUTPUT, maxErr.kind)

        val safetyJson = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        val safetyErr = GeminiResponseParser.extractJsonObject(safetyJson) as GeminiResponseParser.ExtractResult.Err
        assertEquals(AiErrorKind.SAFETY_BLOCKED, safetyErr.kind)

        assertEquals(AiErrorKind.INVALID_API_KEY, AiKeyRedactor.httpCodeToErrorKind(401))
        assertEquals(AiErrorKind.INVALID_API_KEY, AiKeyRedactor.httpCodeToErrorKind(403))
        assertEquals(AiErrorKind.MODEL_DEPRECATED_OR_404, AiKeyRedactor.httpCodeToErrorKind(404))
        assertEquals(AiErrorKind.RATE_LIMITED_429, AiKeyRedactor.httpCodeToErrorKind(429))
        assertEquals(AiErrorKind.SERVER_5XX, AiKeyRedactor.httpCodeToErrorKind(503))
    }

    @Test
    fun parseStudyProof_missingReasonOrMalformedNeverAutoPasses() {
        val missingReason = """{"candidates":[{"content":{"parts":[{"text":"{\"verdict\":\"PASS\",\"confidence\":0.95,\"reason\":\"\",\"antiCheatFlags\":[\"NONE\"]}"}]}}]}"""
        val eval1 = GeminiResponseParser.parseStudyProof(missingReason, request, rewardMinutes = 5, modelUsed = "gemini-3.5-flash-lite", nowEpochMs = 5_001_000L)
        assertEquals(StudyProofVerdict.DEFERRED_GRACE_WINDOW, eval1.verdict)
        assertEquals(0, eval1.payoutMinutes)
        assertEquals(AiErrorKind.SCHEMA_MISMATCH, eval1.errorKind)

        val malformed = """{"candidates":[{"content":{"parts":[{"text":"not-json"}]}}]}"""
        val eval2 = GeminiResponseParser.parseStudyProof(malformed, request, rewardMinutes = 5, modelUsed = "gemini-3.5-flash-lite", nowEpochMs = 5_001_000L)
        assertEquals(StudyProofVerdict.DEFERRED_GRACE_WINDOW, eval2.verdict)
        assertEquals(0, eval2.payoutMinutes)

        // Thinking model emitting thought part before real JSON answer part still parses PASS accurately.
        val validWithThought = """{"candidates":[{"content":{"parts":[{"thought":true,"text":"checking photo..."},{"text":"{\"verdict\":\"PASS\",\"confidence\":0.91,\"reason\":\"Handwritten renal MCQ solutions match task title.\",\"antiCheatFlags\":[\"NONE\"]}"}]}}]}"""
        val eval3 = GeminiResponseParser.parseStudyProof(validWithThought, request, rewardMinutes = 5, modelUsed = "gemini-4-hydrogen", nowEpochMs = 5_002_000L)
        assertEquals(StudyProofVerdict.PASS, eval3.verdict)
        assertEquals(5, eval3.payoutMinutes)
    }

    @Test
    fun voiceTaskValidator_capsAt12ClampsDurationsPreservesProofTagAndHandlesOfflineFallback() {
        val oversized = (1..15).map { idx ->
            ParsedVoiceTask(
                title = "Task $idx",
                estimatedMinutes = 999,
                timeBankCategory = TimeBankCategory.LECTURES,
                recurrenceRule = if (idx == 1) "DAILY" else "WEIRD_RULE",
                studyProofRequired = idx == 1,
                proofContextTag = if (idx == 1) "renal physiology MCQs" else null,
                calendarDurationMinutes = 5
            )
        }
        val batch = VoiceTaskValidator.validateAndClamp(oversized, "raw", modelUsed = "gemini-3.5-flash-lite")
        assertEquals(12, batch.tasks.size)
        assertEquals(240, batch.tasks.first().estimatedMinutes)
        assertEquals(15, batch.tasks.first().calendarDurationMinutes)
        assertEquals("DAILY", batch.tasks.first().recurrenceRule)
        assertEquals("renal physiology MCQs", batch.tasks.first().proofContextTag)
        assertEquals("NONE", batch.tasks[1].recurrenceRule)

        val offline = VoiceTaskValidator.parseOfflineBasic("1. Study renal MCQs\n- Review Anki deck, Buy groceries")
        assertTrue(offline.usedOfflineFallback)
        assertEquals(3, offline.tasks.size)
        assertTrue(offline.tasks[0].studyProofRequired)
        assertEquals(TimeBankCategory.ANKI, offline.tasks[1].timeBankCategory)
        assertFalse(offline.tasks[2].studyProofRequired)
    }

    @Test
    fun examGapFillerValidator_rejectsBadDatesCapsAndGeneratesOfflinePlaceholders() {
        val raw = (1..25).map { idx ->
            ExamGapSuggestion(
                title = "Act $idx Review",
                actIndex = idx,
                suggestedReviewDateIso = if (idx == 1) "2027-02-30" else "2027-02-15",
                rationale = "Check gap"
            )
        }
        val validated = ExamGapFillerValidator.validate(raw, modelUsed = "gemini-3.8-flash")
        assertEquals(20, validated.suggestions.size)
        assertNull(validated.suggestions.first().suggestedReviewDateIso)
        assertEquals("2027-02-15", validated.suggestions[1].suggestedReviewDateIso)
        assertTrue(validated.suggestions.all { it.needsManualConfirmation })

        val fallback = ExamGapFillerValidator.buildOfflineFallback(
            knownModules = listOf(KnownExamModule("Cardio", actIndex = 1)),
            targetActCount = 4,
            startDateIso = "2027-01-10"
        )
        assertTrue(fallback.usedOfflineFallback)
        assertEquals(listOf(2, 3, 4), fallback.suggestions.map { it.actIndex })
    }
}
