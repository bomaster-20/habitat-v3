package com.habitat.companion.v3.core.domain.ai

import kotlinx.serialization.Serializable

/**
 * Configurable BYOK Gemini model preset metadata and safe runtime configuration.
 * Replaces deprecated `gemini-2.5-*` defaults with active late-2026 presets.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
data class AiModelPreset(
    val id: String,
    val displayName: String,
    val description: String,
    val isDefault: Boolean = false,
    val countsThinkingTokensInBudget: Boolean = false
)

object AiModelPresets {
    const val MODEL_FLASH_LITE: String = "gemini-3.5-flash-lite"
    const val MODEL_FLASH: String = "gemini-3.8-flash"
    const val MODEL_GEMINI_4: String = "gemini-4-hydrogen"

    const val DEFAULT_MODEL_ID: String = MODEL_FLASH_LITE

    val PRESETS: List<AiModelPreset> = listOf(
        AiModelPreset(
            id = MODEL_FLASH_LITE,
            displayName = "Gemini 3.5 Flash-Lite",
            description = "Default fast multimodal verification for study proof & voice task parsing.",
            isDefault = true
        ),
        AiModelPreset(
            id = MODEL_FLASH,
            displayName = "Gemini 3.8 Flash",
            description = "Stronger reasoning fallback for harder proofs and exam gap filling."
        ),
        AiModelPreset(
            id = MODEL_GEMINI_4,
            displayName = "Gemini 4 Hydrogen",
            description = "Thinking-enabled Gemini 4 option (shares maxOutputTokens with thinking).",
            countsThinkingTokensInBudget = true
        )
    )

    val PRESET_IDS: List<String> = PRESETS.map { it.id }
}

@Serializable
data class AiRuntimeConfig(
    val selectedModelId: String = AiModelPresets.DEFAULT_MODEL_ID,
    val allowCustomModelId: Boolean = true,
    val requestTimeoutMs: Long = DEFAULT_REQUEST_TIMEOUT_MS,
    val graceWindowMs: Long = DEFAULT_GRACE_WINDOW_MS,
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    val maxImageDimensionPx: Int = DEFAULT_MAX_IMAGE_DIMENSION_PX,
    val maxImageBytes: Int = DEFAULT_MAX_IMAGE_BYTES
) {
    fun sanitized(): AiRuntimeConfig = copy(
        selectedModelId = TaskRewardEngine.sanitizeModelId(selectedModelId),
        requestTimeoutMs = requestTimeoutMs.coerceIn(3_000L, 60_000L),
        graceWindowMs = graceWindowMs.coerceIn(60_000L, 60L * 60L * 1000L),
        maxOutputTokens = maxOutputTokens.coerceIn(MIN_OUTPUT_TOKENS, 8192),
        maxImageDimensionPx = maxImageDimensionPx.coerceIn(256, 2048),
        maxImageBytes = maxImageBytes.coerceIn(32_000, 2_000_000)
    )

    companion object {
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 20_000L
        const val DEFAULT_GRACE_WINDOW_MS: Long = 10L * 60L * 1000L
        const val MIN_OUTPUT_TOKENS: Int = 2048
        const val DEFAULT_MAX_OUTPUT_TOKENS: Int = 2048
        const val DEFAULT_MAX_IMAGE_DIMENSION_PX: Int = 1024
        const val DEFAULT_MAX_IMAGE_BYTES: Int = 512_000
    }
}

@Serializable
enum class AiErrorKind {
    MISSING_API_KEY,
    INVALID_API_KEY,
    RATE_LIMITED_429,
    OFFLINE_OR_TIMEOUT,
    SERVER_5XX,
    MODEL_DEPRECATED_OR_404,
    SCHEMA_MISMATCH,
    PAYLOAD_TOO_LARGE,
    EMPTY_OR_TRUNCATED_OUTPUT,
    SAFETY_BLOCKED,
    UNKNOWN
}

/**
 * Strips API keys, `AIza...` tokens, and `key=...` query substrings from error strings
 * before logging, queueing, or surfacing messages to callers.
 */
object AiKeyRedactor {
    private const val REDACTED = "[REDACTED]"
    private const val MAX_MESSAGE_LENGTH = 300

    private val aizaRegex = Regex("""AIza[0-9A-Za-z_\-]{8,}""")
    private val keyQueryRegex = Regex("""(?i)\bkey=[^&\s"']+""")
    private val apiKeyHeaderRegex = Regex("""(?i)x-goog-api-key\s*[:=]\s*[^\s"',}]+""")

    fun sanitizeErrorMessage(raw: String, apiKey: String? = null): String {
        var result = raw
        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.length >= 4) {
            result = result.replace(cleanKey, REDACTED)
        }
        result = aizaRegex.replace(result, REDACTED)
        result = keyQueryRegex.replace(result, "key=$REDACTED")
        result = apiKeyHeaderRegex.replace(result, "x-goog-api-key: $REDACTED")
        return result.trim().take(MAX_MESSAGE_LENGTH)
    }

    fun httpCodeToErrorKind(statusCode: Int): AiErrorKind = when (statusCode) {
        401, 403 -> AiErrorKind.INVALID_API_KEY
        404 -> AiErrorKind.MODEL_DEPRECATED_OR_404
        413 -> AiErrorKind.PAYLOAD_TOO_LARGE
        429 -> AiErrorKind.RATE_LIMITED_429
        in 500..599 -> AiErrorKind.SERVER_5XX
        else -> AiErrorKind.UNKNOWN
    }
}
