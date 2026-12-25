package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Pure-Kotlin request/response models, strict parser, and offline deterministic fallback
 * for the optional BYOK Gemini Task/Subtask Reward Evaluator (Slice 5B).
 *
 * ZERO android.* imports.
 */
enum class RewardEvaluationSource {
    GEMINI_BYOK,
    LOCAL_OFFLINE
}

data class TaskRewardRequest(
    val title: String,
    val tag: String = "",
    val isFrog: Boolean = false,
    val isPr: Boolean = false,
    val subtaskTitles: List<String> = emptyList()
)

data class TaskRewardEvaluation(
    val suggestedDamage: Int,
    val suggestedXp: Int,
    val suggestFrog: Boolean,
    val suggestPr: Boolean,
    val reason: String,
    val source: RewardEvaluationSource
) {
    fun clamped(): TaskRewardEvaluation = copy(
        suggestedDamage = BossDamageEngine.clampEvaluatedDamage(suggestedDamage),
        suggestedXp = BossDamageEngine.clampEvaluatedXp(suggestedXp),
        reason = BossDamageEngine.sanitizeReason(reason) ?: "Balanced local effort estimate."
    )
}

@Serializable
data class RawGeminiRewardPayload(
    @SerialName("suggestedDamage") val suggestedDamage: Int? = null,
    @SerialName("suggestedXp") val suggestedXp: Int? = null,
    @SerialName("suggestFrog") val suggestFrog: Boolean? = null,
    @SerialName("suggestPr") val suggestPr: Boolean? = null,
    @SerialName("reason") val reason: String? = null
)

object TaskRewardEngine {
    const val DEFAULT_MODEL: String = "gemini-2.5-flash"
    const val GEMINI_API_BASE_URL: String = "https://generativelanguage.googleapis.com/v1beta/models"

    val ALLOWED_MODELS: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.5-pro"
    )

    private val strictJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /**
     * Validates a model identifier to prevent URL injection or accidental malformed paths.
     */
    fun sanitizeModelId(input: String?): String {
        val cleaned = input?.trim().orEmpty()
        if (cleaned.isEmpty()) return DEFAULT_MODEL
        val safe = cleaned.all { it.isLetterOrDigit() || it == '-' || it == '.' || it == '_' }
        return if (safe && cleaned.length <= 64) cleaned else DEFAULT_MODEL
    }

    /**
     * Builds the strict HTTPS endpoint URL for generativelanguage.googleapis.com.
     * Note: the API key is transmitted ONLY via the x-goog-api-key header, never in logs or URLs.
     */
    fun buildEndpointUrl(modelId: String): String {
        val safeModel = sanitizeModelId(modelId)
        return "$GEMINI_API_BASE_URL/$safeModel:generateContent"
    }

    /**
     * Builds the minimal Gemini REST JSON body.
     * Privacy invariant: ONLY task title, optional tag, frog/PR flags, and subtask titles are included.
     * ZERO SMS, bank, health, calendar, Curbox, or personal identifiers are ever sent.
     */
    fun buildGeminiRequestBody(request: TaskRewardRequest): String {
        val cleanTitle = request.title.trim().take(160)
        val cleanTag = request.tag.trim().take(24)
        val cleanSubtasks = request.subtaskTitles
            .map { it.trim().take(120) }
            .filter { it.isNotEmpty() }
            .take(12)

        val promptLines = buildString {
            appendLine("Estimate fair RPG boss damage and XP for this personal task.")
            appendLine("Respond ONLY with strict JSON matching:")
            appendLine("""{"suggestedDamage": integer 5..45, "suggestedXp": integer 5..80, "suggestFrog": boolean, "suggestPr": boolean, "reason": "short <= 120 chars"}""")
            appendLine("Task: $cleanTitle")
            if (cleanTag.isNotEmpty()) appendLine("Tag: $cleanTag")
            appendLine("Current flags: frog=${request.isFrog}, pr=${request.isPr}")
            if (cleanSubtasks.isNotEmpty()) {
                appendLine("Subtasks (${cleanSubtasks.size}):")
                cleanSubtasks.forEachIndexed { idx, sub -> appendLine("${idx + 1}. $sub") }
            }
        }

        val payload = buildJsonObject {
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", promptLines) })
                        }
                    }
                )
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.2)
                put("maxOutputTokens", 220)
                put("responseMimeType", "application/json")
            }
        }
        return payload.toString()
    }

    /**
     * Strictly parses either a full Gemini generateContent response envelope
     * OR a direct reward JSON object (for unit tests), clamping all values safely.
     */
    fun parseGeminiResponse(rawResponseJson: String): Result<TaskRewardEvaluation> = runCatching {
        require(rawResponseJson.isNotBlank()) { "Empty AI response body" }
        val root = strictJson.parseToJsonElement(rawResponseJson) as? JsonObject
            ?: error("Response root must be a JSON object")

        val innerJsonObject: JsonObject = if ("candidates" in root) {
            val candidates = root["candidates"] as? JsonArray ?: error("Missing candidates array")
            val first = candidates.firstOrNull()?.jsonObject ?: error("No response candidates")
            val content = first["content"]?.jsonObject ?: error("Missing candidate content")
            val parts = content["parts"]?.jsonArray ?: error("Missing content parts")
            val rawText = parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                ?: error("Missing text part")
            val unwrapped = stripMarkdownCodeFences(rawText)
            strictJson.parseToJsonElement(unwrapped) as? JsonObject
                ?: error("Model output is not a JSON object")
        } else {
            root
        }

        val damage = innerJsonObject["suggestedDamage"]?.jsonPrimitive?.intOrNull
            ?: error("Missing integer 'suggestedDamage'")
        val xp = innerJsonObject["suggestedXp"]?.jsonPrimitive?.intOrNull
            ?: error("Missing integer 'suggestedXp'")
        val suggestFrog = innerJsonObject["suggestFrog"]?.jsonPrimitive?.booleanOrNull ?: false
        val suggestPr = innerJsonObject["suggestPr"]?.jsonPrimitive?.booleanOrNull ?: false
        val reason = innerJsonObject["reason"]?.jsonPrimitive?.contentOrNull
            ?: "Evaluated by Gemini."

        TaskRewardEvaluation(
            suggestedDamage = damage,
            suggestedXp = xp,
            suggestFrog = suggestFrog,
            suggestPr = suggestPr,
            reason = reason,
            source = RewardEvaluationSource.GEMINI_BYOK
        ).clamped()
    }

    /**
     * Deterministic, zero-network offline fallback evaluator used whenever BYOK Gemini is OFF,
     * keyless, offline, or returns an HTTP/parse error.
     */
    fun evaluateOffline(request: TaskRewardRequest): TaskRewardEvaluation {
        val baseTask = HabitatTask(
            id = "",
            title = request.title,
            tag = request.tag,
            isFrog = request.isFrog,
            isPr = request.isPr
        )
        val baseDamage = BossDamageEngine.calculateStandardDamage(baseTask)
        val subtaskCount = request.subtaskTitles.count { it.isNotBlank() }
        val subtaskBonus = (subtaskCount * 3).coerceAtMost(12)
        val lengthBonus = when {
            request.title.trim().length >= 50 -> 3
            request.title.trim().length >= 28 -> 2
            else -> 0
        }
        val lowered = request.title.lowercase()
        val suggestFrog = request.isFrog || lowered.contains("exam") || lowered.contains("deadline") || subtaskCount >= 4
        val suggestPr = request.isPr || lowered.contains("pr") || lowered.contains("milestone") || lowered.contains("release")

        val damage = BossDamageEngine.clampEvaluatedDamage(baseDamage + subtaskBonus + lengthBonus)
        val xp = BossDamageEngine.clampEvaluatedXp(damage * 2 - 5 + if (subtaskCount > 0) 5 else 0)
        val reason = when {
            subtaskCount > 0 -> "Offline estimate: base ${baseDamage} HP + ${subtaskBonus} from $subtaskCount subtasks."
            suggestFrog && !request.isFrog -> "Offline estimate: flagged as high-impact Frog candidate."
            else -> "Offline estimate based on task flags & scope."
        }

        return TaskRewardEvaluation(
            suggestedDamage = damage,
            suggestedXp = xp,
            suggestFrog = suggestFrog,
            suggestPr = suggestPr,
            reason = reason,
            source = RewardEvaluationSource.LOCAL_OFFLINE
        ).clamped()
    }

    private fun stripMarkdownCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val withoutOpening = trimmed.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trimStart()
        return if (withoutOpening.endsWith("```")) {
            withoutOpening.removeSuffix("```").trim()
        } else {
            withoutOpening.trim()
        }
    }
}
