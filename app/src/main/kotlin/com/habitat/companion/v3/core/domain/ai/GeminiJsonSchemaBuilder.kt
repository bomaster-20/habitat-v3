package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Builds Gemini Developer API `generateContent` JSON request bodies using BOTH
 * `responseMimeType = "application/json"` and strict OpenAPI-subset `responseSchema`.
 * Never duplicates JSON schema definitions inside prompt prose.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object GeminiJsonSchemaBuilder {

    fun buildStudyProofRequestBody(
        request: StudyProofRequest,
        imageBase64: String,
        config: AiRuntimeConfig = AiRuntimeConfig()
    ): String {
        val safeConfig = config.sanitized()
        val prompt = StudyProofPolicy.buildStudyProofPrompt(request)
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("verdict") {
                    put("type", "STRING")
                    putJsonArray("enum") {
                        add(kotlinx.serialization.json.JsonPrimitive("PASS"))
                        add(kotlinx.serialization.json.JsonPrimitive("FAIL"))
                    }
                }
                putJsonObject("confidence") {
                    put("type", "NUMBER")
                }
                putJsonObject("reason") {
                    put("type", "STRING")
                }
                putJsonObject("antiCheatFlags") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "STRING")
                        putJsonArray("enum") {
                            StudyProofAntiCheatFlag.entries.forEach { flag ->
                                add(kotlinx.serialization.json.JsonPrimitive(flag.name))
                            }
                        }
                    }
                }
            }
            putJsonArray("required") {
                add(kotlinx.serialization.json.JsonPrimitive("verdict"))
                add(kotlinx.serialization.json.JsonPrimitive("confidence"))
                add(kotlinx.serialization.json.JsonPrimitive("reason"))
                add(kotlinx.serialization.json.JsonPrimitive("antiCheatFlags"))
            }
        }

        val payload = buildJsonObject {
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", prompt) })
                            add(
                                buildJsonObject {
                                    putJsonObject("inline_data") {
                                        put("mime_type", request.mimeType.ifBlank { "image/jpeg" })
                                        put("data", imageBase64)
                                    }
                                }
                            )
                        }
                    }
                )
            }
            putGenerationConfig(safeConfig, temperature = 0.1, schema = schema)
        }
        return payload.toString()
    }

    fun buildNonStudyEstimateRequestBody(
        request: NonStudyAiEstimateRequest,
        config: AiRuntimeConfig = AiRuntimeConfig()
    ): String {
        val safeConfig = config.sanitized()
        val prompt = buildString {
            appendLine("Estimate realistic duration and modest reward minutes for a personal non-study task.")
            appendLine("Task: ${request.title.trim().take(160)}")
            if (!request.presetId.isNullOrBlank()) appendLine("Preset hint: ${request.presetId.trim().take(40)}")
            if (request.notes.isNotBlank()) appendLine("Notes: ${request.notes.trim().take(240)}")
            appendLine("Keep reward minutes modest (0..15) and duration realistic (5..240).")
        }
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("durationMinutes") { put("type", "INTEGER") }
                putJsonObject("suggestedRewardMinutes") { put("type", "INTEGER") }
                putJsonObject("reason") { put("type", "STRING") }
            }
            putJsonArray("required") {
                add(kotlinx.serialization.json.JsonPrimitive("durationMinutes"))
                add(kotlinx.serialization.json.JsonPrimitive("suggestedRewardMinutes"))
                add(kotlinx.serialization.json.JsonPrimitive("reason"))
            }
        }
        return buildTextOnlyPayload(prompt, safeConfig, temperature = 0.2, schema = schema)
    }

    fun buildVoiceTaskParseRequestBody(
        transcript: String,
        config: AiRuntimeConfig = AiRuntimeConfig()
    ): String {
        val safeConfig = config.sanitized()
        val prompt = buildString {
            appendLine("Extract actionable personal tasks from this spoken transcript.")
            appendLine("Include a concise proofContextTag when studyProofRequired is true so photo proof checks the exact topic.")
            appendLine("Return at most ${VoiceTaskValidator.MAX_TASKS_PER_BATCH} tasks.")
            appendLine("Transcript: \"${transcript.trim().take(1800)}\"")
        }
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("tasks") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("title") { put("type", "STRING") }
                            putJsonObject("estimatedMinutes") { put("type", "INTEGER") }
                            putJsonObject("timeBankCategory") {
                                put("type", "STRING")
                                putJsonArray("enum") {
                                    listOf(
                                        TimeBankCategory.LABS,
                                        TimeBankCategory.LECTURES,
                                        TimeBankCategory.TASKS_MISC,
                                        TimeBankCategory.ANKI
                                    ).forEach { cat ->
                                        add(kotlinx.serialization.json.JsonPrimitive(cat.name))
                                    }
                                }
                            }
                            putJsonObject("recurrenceRule") {
                                put("type", "STRING")
                                putJsonArray("enum") {
                                    VoiceTaskValidator.ALLOWED_RECURRENCE_RULES.forEach { rule ->
                                        add(kotlinx.serialization.json.JsonPrimitive(rule))
                                    }
                                }
                            }
                            putJsonObject("studyProofRequired") { put("type", "BOOLEAN") }
                            putJsonObject("proofContextTag") { put("type", "STRING") }
                            putJsonObject("calendarStartIsoHint") { put("type", "STRING") }
                            putJsonObject("calendarDurationMinutes") { put("type", "INTEGER") }
                            putJsonObject("confidence") { put("type", "NUMBER") }
                        }
                        putJsonArray("required") {
                            add(kotlinx.serialization.json.JsonPrimitive("title"))
                            add(kotlinx.serialization.json.JsonPrimitive("timeBankCategory"))
                            add(kotlinx.serialization.json.JsonPrimitive("studyProofRequired"))
                        }
                    }
                }
                putJsonObject("warnings") {
                    put("type", "ARRAY")
                    putJsonObject("items") { put("type", "STRING") }
                }
            }
            putJsonArray("required") {
                add(kotlinx.serialization.json.JsonPrimitive("tasks"))
            }
        }
        return buildTextOnlyPayload(prompt, safeConfig, temperature = 0.2, schema = schema)
    }

    fun buildExamGapFillRequestBody(
        knownModules: List<KnownExamModule>,
        targetActCount: Int,
        config: AiRuntimeConfig = AiRuntimeConfig()
    ): String {
        val safeConfig = config.sanitized()
        val safeTarget = targetActCount.coerceIn(1, ExamGapFillerValidator.MAX_SUGGESTIONS)
        val prompt = buildString {
            appendLine("Suggest missing study review checkpoints / Acts to fill gaps in an exam schedule.")
            appendLine("Target Act count: $safeTarget")
            if (knownModules.isEmpty()) {
                appendLine("Known modules: none supplied.")
            } else {
                appendLine("Known modules:")
                knownModules.take(20).forEach { mod ->
                    appendLine("- ${mod.name.trim().take(80)} (act=${mod.actIndex ?: "?"}, examDate=${mod.examDateIso ?: "unknown"})")
                }
            }
            appendLine("Use ISO YYYY-MM-DD dates when proposing suggestedReviewDateIso, or omit if uncertain.")
        }
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("suggestions") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("title") { put("type", "STRING") }
                            putJsonObject("actIndex") { put("type", "INTEGER") }
                            putJsonObject("suggestedReviewDateIso") { put("type", "STRING") }
                            putJsonObject("rationale") { put("type", "STRING") }
                        }
                        putJsonArray("required") {
                            add(kotlinx.serialization.json.JsonPrimitive("title"))
                            add(kotlinx.serialization.json.JsonPrimitive("actIndex"))
                            add(kotlinx.serialization.json.JsonPrimitive("rationale"))
                        }
                    }
                }
                putJsonObject("warnings") {
                    put("type", "ARRAY")
                    putJsonObject("items") { put("type", "STRING") }
                }
            }
            putJsonArray("required") {
                add(kotlinx.serialization.json.JsonPrimitive("suggestions"))
            }
        }
        return buildTextOnlyPayload(prompt, safeConfig, temperature = 0.25, schema = schema)
    }

    fun buildPingRequestBody(config: AiRuntimeConfig = AiRuntimeConfig()): String {
        val safeConfig = config.sanitized()
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("ok") { put("type", "BOOLEAN") }
            }
            putJsonArray("required") {
                add(kotlinx.serialization.json.JsonPrimitive("ok"))
            }
        }
        return buildTextOnlyPayload(
            prompt = "Confirm connectivity by replying ok=true.",
            config = safeConfig,
            temperature = 0.0,
            schema = schema
        )
    }

    private fun buildTextOnlyPayload(
        prompt: String,
        config: AiRuntimeConfig,
        temperature: Double,
        schema: JsonObject
    ): String = buildJsonObject {
        putJsonArray("contents") {
            add(
                buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", prompt) })
                    }
                }
            )
        }
        putGenerationConfig(config, temperature, schema)
    }.toString()

    private fun kotlinx.serialization.json.JsonObjectBuilder.putGenerationConfig(
        config: AiRuntimeConfig,
        temperature: Double,
        schema: JsonObject
    ) {
        putJsonObject("generationConfig") {
            put("temperature", temperature)
            put("maxOutputTokens", config.maxOutputTokens.coerceAtLeast(AiRuntimeConfig.MIN_OUTPUT_TOKENS))
            put("responseMimeType", "application/json")
            put("responseSchema", schema)
        }
    }
}
