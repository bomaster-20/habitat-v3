package com.habitat.companion.v3.core.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRewardEngineTest {

    @Test
    fun parseGeminiResponse_parsesEnvelopeAndClampsOutOfRangeValues() {
        val longReason = "A".repeat(200)
        val rawEnvelope = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "```json\n{\"suggestedDamage\": 999, \"suggestedXp\": 0, \"suggestFrog\": true, \"suggestPr\": false, \"reason\": \"$longReason\"}\n```"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = TaskRewardEngine.parseGeminiResponse(rawEnvelope).getOrThrow()
        assertEquals(45, result.suggestedDamage)
        assertEquals(5, result.suggestedXp)
        assertTrue(result.suggestFrog)
        assertFalse(result.suggestPr)
        assertEquals(120, result.reason.length)
        assertEquals(RewardEvaluationSource.GEMINI_BYOK, result.source)

        val negativeRaw = """{"suggestedDamage": -5, "suggestedXp": 500, "suggestFrog": false, "suggestPr": true, "reason": "Big milestone"}"""
        val negParsed = TaskRewardEngine.parseGeminiResponse(negativeRaw).getOrThrow()
        assertEquals(5, negParsed.suggestedDamage)
        assertEquals(80, negParsed.suggestedXp)
    }

    @Test
    fun parseGeminiResponse_rejectsMalformedJsonCleanly() {
        assertTrue(TaskRewardEngine.parseGeminiResponse("").isFailure)
        assertTrue(TaskRewardEngine.parseGeminiResponse("not json").isFailure)
        assertTrue(TaskRewardEngine.parseGeminiResponse("""{"suggestedDamage": "high"}""").isFailure)
    }

    @Test
    fun evaluateOffline_isDeterministicAndWithinBounds() {
        val request = TaskRewardRequest(
            title = "Prepare final exam review deck and practice problems",
            tag = "MATH",
            isFrog = false,
            isPr = false,
            subtaskTitles = listOf("Ch1", "Ch2", "Ch3", "Ch4")
        )
        val eval = TaskRewardEngine.evaluateOffline(request)
        assertEquals(RewardEvaluationSource.LOCAL_OFFLINE, eval.source)
        assertTrue(eval.suggestedDamage in 5..45)
        assertTrue(eval.suggestedXp in 5..80)
        assertTrue(eval.suggestFrog)
        assertTrue(eval.reason.length <= 120)
    }

    @Test
    fun endpointAndRequestBody_enforceHttpsAndSafeModelId() {
        val sanitized = TaskRewardEngine.sanitizeModelId("../../evil?key=abc")
        assertEquals(TaskRewardEngine.DEFAULT_MODEL, sanitized)
        val url = TaskRewardEngine.buildEndpointUrl(sanitized)
        assertTrue(url.startsWith("https://generativelanguage.googleapis.com/"))
        assertFalse(url.contains("key="))

        val body = TaskRewardEngine.buildGeminiRequestBody(
            TaskRewardRequest(title = "Read paper", subtaskTitles = listOf("Intro", "Methods"))
        )
        assertTrue(body.contains("Read paper"))
        assertTrue(body.contains("Intro"))
        assertFalse(body.lowercase().contains("apikey"))
    }
}
