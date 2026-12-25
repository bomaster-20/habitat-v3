package com.habitat.companion.v3.core.data.ai

import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.ai.TaskRewardEvaluation
import com.habitat.companion.v3.core.domain.ai.TaskRewardRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight, zero-SDK HTTPS evaluator for optional user-initiated BYOK Gemini task scoring.
 *
 * Security & privacy invariants:
 * - Uses java.net.HttpURLConnection strictly over HTTPS to generativelanguage.googleapis.com.
 * - Never follows redirects, never logs API keys or raw HTTP headers.
 * - Sends ONLY task title, optional tag, frog/PR flags, and subtask titles.
 * - Falls back seamlessly to TaskRewardEngine.evaluateOffline() when disabled, keyless, offline,
 *   or on any HTTP/parse failure.
 */
data class RewardEvaluatorResult(
    val evaluation: TaskRewardEvaluation,
    val note: String? = null
)

class GeminiRewardEvaluator {

    suspend fun evaluate(
        request: TaskRewardRequest,
        enabled: Boolean,
        apiKey: String?,
        modelId: String
    ): RewardEvaluatorResult = withContext(Dispatchers.IO) {
        if (!enabled) {
            return@withContext RewardEvaluatorResult(
                evaluation = TaskRewardEngine.evaluateOffline(request),
                note = "BYOK Gemini is OFF — used offline estimate."
            )
        }
        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.isEmpty()) {
            return@withContext RewardEvaluatorResult(
                evaluation = TaskRewardEngine.evaluateOffline(request),
                note = "No API key saved — used offline estimate."
            )
        }

        val endpoint = TaskRewardEngine.buildEndpointUrl(modelId)
        val url = URL(endpoint)
        if (!url.protocol.equals("https", ignoreCase = true) ||
            !url.host.equals("generativelanguage.googleapis.com", ignoreCase = true)
        ) {
            return@withContext RewardEvaluatorResult(
                evaluation = TaskRewardEngine.evaluateOffline(request),
                note = "Blocked unexpected endpoint — used offline estimate."
            )
        }

        val requestBody = TaskRewardEngine.buildGeminiRequestBody(request)
        var connection: HttpURLConnection? = null
        try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 10_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", cleanKey)
            }
            connection.outputStream.use { out ->
                out.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext RewardEvaluatorResult(
                    evaluation = TaskRewardEngine.evaluateOffline(request),
                    note = "Gemini HTTP $code — fell back to offline estimate."
                )
            }

            val responseText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = TaskRewardEngine.parseGeminiResponse(responseText)
            parsed.fold(
                onSuccess = { eval ->
                    RewardEvaluatorResult(evaluation = eval, note = "Evaluated via BYOK Gemini ($modelId).")
                },
                onFailure = {
                    RewardEvaluatorResult(
                        evaluation = TaskRewardEngine.evaluateOffline(request),
                        note = "Malformed AI reply — fell back to offline estimate."
                    )
                }
            )
        } catch (_: Exception) {
            RewardEvaluatorResult(
                evaluation = TaskRewardEngine.evaluateOffline(request),
                note = "Offline or network error — fell back to local estimate."
            )
        } finally {
            connection?.disconnect()
        }
    }
}
