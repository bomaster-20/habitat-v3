package com.habitat.companion.v3.core.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.habitat.companion.v3.core.data.security.LocalSecretVault
import com.habitat.companion.v3.core.domain.ai.AiErrorKind
import com.habitat.companion.v3.core.domain.ai.AiKeyRedactor
import com.habitat.companion.v3.core.domain.ai.AiRuntimeConfig
import com.habitat.companion.v3.core.domain.ai.ExamGapFillResult
import com.habitat.companion.v3.core.domain.ai.ExamGapFillerValidator
import com.habitat.companion.v3.core.domain.ai.GeminiJsonSchemaBuilder
import com.habitat.companion.v3.core.domain.ai.GeminiResponseParser
import com.habitat.companion.v3.core.domain.ai.KnownExamModule
import com.habitat.companion.v3.core.domain.ai.NonStudyAiEstimateRequest
import com.habitat.companion.v3.core.domain.ai.NonStudyAiEstimateResult
import com.habitat.companion.v3.core.domain.ai.NonStudyEstimator
import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.ai.StudyProofAntiCheatFlag
import com.habitat.companion.v3.core.domain.ai.StudyProofEvaluation
import com.habitat.companion.v3.core.domain.ai.StudyProofPolicy
import com.habitat.companion.v3.core.domain.ai.StudyProofRequest
import com.habitat.companion.v3.core.domain.ai.StudyProofVerdict
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.ai.VoiceTaskValidator
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

data class AiKeyValidationResult(
    val ok: Boolean,
    val modelId: String,
    val errorKind: AiErrorKind? = null,
    val message: String
)

/**
 * Hardened Wave 3 BYOK Gemini HTTPS REST client (`generativelanguage.googleapis.com`).
 *
 * Security invariants:
 * - Reads API key exclusively from [LocalSecretVault] (AndroidKeyStore AES-256-GCM).
 * - Transmits key exclusively via `x-goog-api-key` HTTP header (never query params or logs).
 * - Pins HTTPS host strictly to `generativelanguage.googleapis.com`, `instanceFollowRedirects = false`.
 * - Scrubs every error string via [AiKeyRedactor.sanitizeErrorMessage].
 * - Zero silent auto-pass: failures pay `0m` and queue into the 10-minute retry grace window.
 */
class GeminiApiClient(
    private val secretVault: LocalSecretVault,
    private val aiStore: AiPreferencesStore,
    private val eventBus: HabitatEventBus? = null
) {
    private val activationEmitted = AtomicBoolean(false)

    suspend fun evaluateStudyProof(
        request: StudyProofRequest,
        imageBytes: ByteArray,
        rewardMinutes: Int = StudyProofPolicy.DEFAULT_REWARD_MINUTES,
        nowEpochMs: Long = System.currentTimeMillis()
    ): StudyProofEvaluation {
        val config = aiStore.runtimeConfig.first().sanitized()
        val recentHashes = aiStore.recentVerifiedImageHashes.first()
        val preparedBytes = downscaleIfNeeded(imageBytes, config.maxImageDimensionPx, config.maxImageBytes)
        val computedHash = request.imageSha256.ifBlank { StudyProofPolicy.sha256Hex(preparedBytes) }
        val normalizedRequest = request.copy(
            imageSha256 = computedHash,
            imageBytesSize = preparedBytes.size
        )

        // Anti-duplicate check runs before spending an API call.
        if (StudyProofPolicy.isDuplicateHash(computedHash, recentHashes, nowEpochMs)) {
            val dup = StudyProofPolicy.buildDuplicateRejection(normalizedRequest, nowEpochMs)
            emitProofEvent(dup)
            return dup
        }

        if (preparedBytes.isEmpty()) {
            val fail = StudyProofEvaluation(
                draftId = normalizedRequest.draftId,
                taskId = normalizedRequest.taskId,
                verdict = StudyProofVerdict.FAIL,
                payoutMinutes = 0,
                confidence = 1.0,
                reason = "Image data was empty or unreadable (0m awarded).",
                antiCheatFlags = listOf(StudyProofAntiCheatFlag.BLANK_OR_BLURRY),
                evaluatedAtEpochMs = nowEpochMs
            )
            emitProofEvent(fail)
            return fail
        }

        if (preparedBytes.size > config.maxImageBytes) {
            return deferToGraceWindow(
                request = normalizedRequest,
                imageBytes = null,
                errorKind = AiErrorKind.PAYLOAD_TOO_LARGE,
                reason = "Photo exceeds max ${config.maxImageBytes / 1000} KB after compression — capture a smaller shot (0m awarded).",
                modelUsed = config.selectedModelId,
                nowEpochMs = nowEpochMs,
                graceWindowMs = config.graceWindowMs,
                saveDraft = false
            )
        }

        val apiKey = secretVault.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return deferToGraceWindow(
                request = normalizedRequest,
                imageBytes = preparedBytes,
                errorKind = AiErrorKind.MISSING_API_KEY,
                reason = "No Gemini API key saved in vault — queued for 10-minute retry (0m awarded).",
                modelUsed = config.selectedModelId,
                nowEpochMs = nowEpochMs,
                graceWindowMs = config.graceWindowMs
            )
        }

        val b64 = Base64.encodeToString(preparedBytes, Base64.NO_WRAP)
        val body = GeminiJsonSchemaBuilder.buildStudyProofRequestBody(normalizedRequest, b64, config)
        return when (val resp = postGenerateContent(config.selectedModelId, apiKey, body, config.requestTimeoutMs)) {
            is HttpOutcome.Success -> {
                val evaluation = GeminiResponseParser.parseStudyProof(
                    rawResponseJson = resp.body,
                    request = normalizedRequest,
                    rewardMinutes = rewardMinutes,
                    modelUsed = config.selectedModelId,
                    nowEpochMs = nowEpochMs,
                    graceWindowMs = config.graceWindowMs
                )
                aiStore.recordStatus(evaluation.errorKind, nowEpochMs)
                if (evaluation.verdict == StudyProofVerdict.PASS) {
                    emitActivatedOnce(nowEpochMs)
                    aiStore.recordVerifiedImageHash(computedHash, nowEpochMs)
                    aiStore.removeDraft(normalizedRequest.draftId)
                } else if (evaluation.verdict == StudyProofVerdict.FAIL) {
                    aiStore.removeDraft(normalizedRequest.draftId)
                } else {
                    val draft = StudyProofPolicy.createPendingDraft(
                        request = normalizedRequest,
                        localDraftRef = "${normalizedRequest.draftId}.jpg",
                        errorKind = evaluation.errorKind ?: AiErrorKind.SCHEMA_MISMATCH,
                        reason = evaluation.reason,
                        graceWindowMs = config.graceWindowMs
                    )
                    aiStore.saveDraft(draft, preparedBytes)
                }
                emitProofEvent(evaluation)
                evaluation
            }
            is HttpOutcome.Failure -> {
                deferToGraceWindow(
                    request = normalizedRequest,
                    imageBytes = preparedBytes,
                    errorKind = resp.errorKind,
                    reason = resp.message,
                    modelUsed = config.selectedModelId,
                    nowEpochMs = nowEpochMs,
                    graceWindowMs = config.graceWindowMs
                )
            }
        }
    }

    suspend fun retryPendingProof(
        draftId: String,
        rewardMinutes: Int = StudyProofPolicy.DEFAULT_REWARD_MINUTES,
        nowEpochMs: Long = System.currentTimeMillis()
    ): StudyProofEvaluation {
        val draft = aiStore.pendingProofDrafts.first().firstOrNull { it.draftId == draftId }
            ?: return StudyProofEvaluation(
                draftId = draftId,
                taskId = "",
                verdict = StudyProofVerdict.FAIL,
                payoutMinutes = 0,
                confidence = 0.0,
                reason = "Queued proof draft not found or already cleared (0m awarded).",
                evaluatedAtEpochMs = nowEpochMs
            )

        if (!StudyProofPolicy.isGraceWindowActive(draft, nowEpochMs)) {
            aiStore.removeDraft(draft.draftId)
            val expired = StudyProofPolicy.buildGraceExpiredEvaluation(draft, nowEpochMs)
            emitProofEvent(expired)
            return expired
        }

        val bytes = aiStore.readDraftBytes(draft.localDraftRef)
        if (bytes == null || bytes.isEmpty()) {
            aiStore.removeDraft(draft.draftId)
            val missing = StudyProofEvaluation(
                draftId = draft.draftId,
                taskId = draft.taskId,
                verdict = StudyProofVerdict.FAIL,
                payoutMinutes = 0,
                confidence = 0.0,
                reason = "Cached proof image was cleared by OS — please capture a fresh photo (0m awarded).",
                antiCheatFlags = listOf(StudyProofAntiCheatFlag.BLANK_OR_BLURRY),
                evaluatedAtEpochMs = nowEpochMs
            )
            emitProofEvent(missing)
            return missing
        }

        val request = StudyProofRequest(
            draftId = draft.draftId,
            taskId = draft.taskId,
            exactTaskTitle = draft.exactTaskTitle,
            subjectOrModuleHint = draft.subjectOrModuleHint,
            imageSha256 = draft.imageSha256,
            mimeType = draft.mimeType,
            imageBytesSize = bytes.size,
            capturedAtEpochMs = draft.capturedAtEpochMs
        )
        return evaluateStudyProof(request, bytes, rewardMinutes, nowEpochMs)
    }

    suspend fun estimateNonStudyTask(
        request: NonStudyAiEstimateRequest,
        nowEpochMs: Long = System.currentTimeMillis()
    ): NonStudyAiEstimateResult {
        val config = aiStore.runtimeConfig.first().sanitized()
        val apiKey = secretVault.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return NonStudyEstimator.estimateOffline(
                request = request,
                errorKind = AiErrorKind.MISSING_API_KEY,
                noteOverride = "No API key saved — used preset/default estimate."
            )
        }
        val body = GeminiJsonSchemaBuilder.buildNonStudyEstimateRequestBody(request, config)
        return when (val resp = postGenerateContent(config.selectedModelId, apiKey, body, config.requestTimeoutMs)) {
            is HttpOutcome.Success -> {
                val parsed = GeminiResponseParser.parseNonStudyEstimate(resp.body, request, config.selectedModelId)
                aiStore.recordStatus(parsed.errorKind, nowEpochMs)
                if (!parsed.usedOfflineFallback) emitActivatedOnce(nowEpochMs)
                parsed
            }
            is HttpOutcome.Failure -> {
                aiStore.recordStatus(resp.errorKind, nowEpochMs)
                NonStudyEstimator.estimateOffline(
                    request = request,
                    errorKind = resp.errorKind,
                    noteOverride = "Gemini unavailable (${resp.errorKind.name}) — used preset/default estimate."
                )
            }
        }
    }

    suspend fun parseVoiceTasks(
        transcript: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ParsedVoiceTaskBatch {
        val config = aiStore.runtimeConfig.first().sanitized()
        val apiKey = secretVault.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return VoiceTaskValidator.parseOfflineBasic(
                transcript = transcript,
                errorKind = AiErrorKind.MISSING_API_KEY,
                warningNote = "No API key saved — parsed offline with basic splitter."
            )
        }
        val body = GeminiJsonSchemaBuilder.buildVoiceTaskParseRequestBody(transcript, config)
        return when (val resp = postGenerateContent(config.selectedModelId, apiKey, body, config.requestTimeoutMs)) {
            is HttpOutcome.Success -> {
                val parsed = GeminiResponseParser.parseVoiceTasks(resp.body, transcript, config.selectedModelId)
                aiStore.recordStatus(parsed.errorKind, nowEpochMs)
                if (!parsed.usedOfflineFallback) emitActivatedOnce(nowEpochMs)
                parsed
            }
            is HttpOutcome.Failure -> {
                aiStore.recordStatus(resp.errorKind, nowEpochMs)
                VoiceTaskValidator.parseOfflineBasic(
                    transcript = transcript,
                    errorKind = resp.errorKind,
                    warningNote = "Gemini unavailable (${resp.errorKind.name}) — parsed offline."
                )
            }
        }
    }

    suspend fun fillExamScheduleGaps(
        knownModules: List<KnownExamModule>,
        targetActCount: Int,
        startDateIso: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ExamGapFillResult {
        val config = aiStore.runtimeConfig.first().sanitized()
        val apiKey = secretVault.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return ExamGapFillerValidator.buildOfflineFallback(
                knownModules = knownModules,
                targetActCount = targetActCount,
                startDateIso = startDateIso,
                errorKind = AiErrorKind.MISSING_API_KEY,
                noteOverride = "No API key saved — generated offline Act placeholders."
            )
        }
        val body = GeminiJsonSchemaBuilder.buildExamGapFillRequestBody(knownModules, targetActCount, config)
        return when (val resp = postGenerateContent(config.selectedModelId, apiKey, body, config.requestTimeoutMs)) {
            is HttpOutcome.Success -> {
                val parsed = GeminiResponseParser.parseExamGapFill(
                    rawResponseJson = resp.body,
                    knownModules = knownModules,
                    targetActCount = targetActCount,
                    startDateIso = startDateIso,
                    modelUsed = config.selectedModelId
                )
                aiStore.recordStatus(parsed.errorKind, nowEpochMs)
                if (!parsed.usedOfflineFallback) emitActivatedOnce(nowEpochMs)
                parsed
            }
            is HttpOutcome.Failure -> {
                aiStore.recordStatus(resp.errorKind, nowEpochMs)
                ExamGapFillerValidator.buildOfflineFallback(
                    knownModules = knownModules,
                    targetActCount = targetActCount,
                    startDateIso = startDateIso,
                    errorKind = resp.errorKind,
                    noteOverride = "Gemini unavailable (${resp.errorKind.name}) — generated offline placeholders."
                )
            }
        }
    }

    suspend fun validateKeyAndModel(
        nowEpochMs: Long = System.currentTimeMillis()
    ): AiKeyValidationResult {
        val config = aiStore.runtimeConfig.first().sanitized()
        val apiKey = secretVault.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return AiKeyValidationResult(
                ok = false,
                modelId = config.selectedModelId,
                errorKind = AiErrorKind.MISSING_API_KEY,
                message = "No Gemini API key stored in LocalSecretVault."
            )
        }
        val body = GeminiJsonSchemaBuilder.buildPingRequestBody(config)
        return when (val resp = postGenerateContent(config.selectedModelId, apiKey, body, config.requestTimeoutMs)) {
            is HttpOutcome.Success -> {
                aiStore.recordStatus(null, nowEpochMs)
                emitActivatedOnce(nowEpochMs)
                AiKeyValidationResult(
                    ok = true,
                    modelId = config.selectedModelId,
                    message = "Key and model '${config.selectedModelId}' verified."
                )
            }
            is HttpOutcome.Failure -> {
                aiStore.recordStatus(resp.errorKind, nowEpochMs)
                val hint = if (resp.errorKind == AiErrorKind.MODEL_DEPRECATED_OR_404) {
                    " Model '${config.selectedModelId}' returned 404/deprecated — switch to a newer preset."
                } else {
                    ""
                }
                AiKeyValidationResult(
                    ok = false,
                    modelId = config.selectedModelId,
                    errorKind = resp.errorKind,
                    message = "${resp.message}$hint"
                )
            }
        }
    }

    suspend fun purgeExpiredDrafts(nowEpochMs: Long = System.currentTimeMillis()): Int =
        aiStore.purgeExpiredDrafts(nowEpochMs)

    suspend fun emitSyntheticStudyProof(
        taskTitle: String,
        verdict: StudyProofVerdict,
        reason: String,
        rewardMinutes: Int = StudyProofPolicy.DEFAULT_REWARD_MINUTES,
        nowEpochMs: Long = System.currentTimeMillis()
    ): StudyProofEvaluation {
        val draftId = "devlab_proof_${verdict.name.lowercase()}_$nowEpochMs"
        val taskId = "devlab_task_$nowEpochMs"
        val evaluation = StudyProofEvaluation(
            draftId = draftId,
            taskId = taskId,
            verdict = verdict,
            payoutMinutes = StudyProofPolicy.resolvePayoutMinutes(verdict, rewardMinutes),
            confidence = if (verdict == StudyProofVerdict.DEFERRED_GRACE_WINDOW) 0.0 else 0.92,
            reason = reason.trim().take(240),
            antiCheatFlags = if (verdict == StudyProofVerdict.FAIL) {
                listOf(StudyProofAntiCheatFlag.TASK_TITLE_MISMATCH)
            } else {
                listOf(StudyProofAntiCheatFlag.NONE)
            },
            modelUsed = "devlab-synthetic",
            errorKind = if (verdict == StudyProofVerdict.DEFERRED_GRACE_WINDOW) {
                AiErrorKind.OFFLINE_OR_TIMEOUT
            } else {
                null
            },
            graceExpiresAtEpochMs = if (verdict == StudyProofVerdict.DEFERRED_GRACE_WINDOW) {
                nowEpochMs + StudyProofPolicy.DEFAULT_GRACE_WINDOW_MS
            } else {
                null
            },
            evaluatedAtEpochMs = nowEpochMs,
            isSyntheticDev = true
        )
        if (verdict == StudyProofVerdict.DEFERRED_GRACE_WINDOW) {
            val request = StudyProofRequest(
                draftId = draftId,
                taskId = taskId,
                exactTaskTitle = taskTitle,
                imageSha256 = "devlab_synthetic_hash_$nowEpochMs",
                imageBytesSize = 0,
                capturedAtEpochMs = nowEpochMs
            )
            val draft = StudyProofPolicy.createPendingDraft(
                request = request,
                localDraftRef = "$draftId.jpg",
                errorKind = AiErrorKind.OFFLINE_OR_TIMEOUT,
                reason = evaluation.reason,
                graceWindowMs = StudyProofPolicy.DEFAULT_GRACE_WINDOW_MS
            ).copy(isSyntheticDev = true)
            aiStore.enqueueSyntheticDraft(draft)
        }
        emitProofEvent(evaluation)
        return evaluation
    }

    private suspend fun deferToGraceWindow(
        request: StudyProofRequest,
        imageBytes: ByteArray?,
        errorKind: AiErrorKind,
        reason: String,
        modelUsed: String?,
        nowEpochMs: Long,
        graceWindowMs: Long,
        saveDraft: Boolean = true
    ): StudyProofEvaluation {
        aiStore.recordStatus(errorKind, nowEpochMs)
        val evaluation = StudyProofPolicy.buildDeferredGraceEvaluation(
            request = request,
            errorKind = errorKind,
            reason = reason,
            modelUsed = modelUsed,
            nowEpochMs = nowEpochMs,
            graceWindowMs = graceWindowMs
        )
        if (saveDraft && imageBytes != null) {
            val draft = StudyProofPolicy.createPendingDraft(
                request = request,
                localDraftRef = "${request.draftId}.jpg",
                errorKind = errorKind,
                reason = evaluation.reason,
                graceWindowMs = graceWindowMs
            )
            aiStore.saveDraft(draft, imageBytes)
        }
        emitProofEvent(evaluation)
        return evaluation
    }

    private fun emitProofEvent(evaluation: StudyProofEvaluation) {
        val bus = eventBus ?: return
        bus.tryEmit(
            HabitatEvent.StudyProofEvaluated(
                taskId = evaluation.taskId.ifBlank { null },
                approved = evaluation.verdict == StudyProofVerdict.PASS,
                damageOverride = null,
                xpAwarded = if (evaluation.verdict == StudyProofVerdict.PASS) evaluation.payoutMinutes else 0,
                timestampEpochMs = evaluation.evaluatedAtEpochMs
            )
        )
    }

    private fun emitActivatedOnce(nowEpochMs: Long) {
        val bus = eventBus ?: return
        if (activationEmitted.compareAndSet(false, true)) {
            bus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.GEMINI_AI.name,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
    }

    private sealed interface HttpOutcome {
        data class Success(val body: String) : HttpOutcome
        data class Failure(val errorKind: AiErrorKind, val message: String) : HttpOutcome
    }

    private suspend fun postGenerateContent(
        modelId: String,
        apiKey: String,
        requestBody: String,
        timeoutMs: Long
    ): HttpOutcome = withContext(Dispatchers.IO) {
        val endpoint = TaskRewardEngine.buildEndpointUrl(modelId)
        val url = URL(endpoint)
        if (!url.protocol.equals("https", ignoreCase = true) ||
            !url.host.equals("generativelanguage.googleapis.com", ignoreCase = true)
        ) {
            return@withContext HttpOutcome.Failure(
                AiErrorKind.UNKNOWN,
                "Blocked unexpected AI endpoint host."
            )
        }

        var connection: HttpURLConnection? = null
        try {
            val safeTimeout = timeoutMs.toInt().coerceIn(3_000, 60_000)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = safeTimeout.coerceAtMost(12_000)
                readTimeout = safeTimeout
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            connection.outputStream.use { out ->
                out.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                val errKind = AiKeyRedactor.httpCodeToErrorKind(code)
                val rawErr = runCatching {
                    connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull().orEmpty()
                val scrubbed = AiKeyRedactor.sanitizeErrorMessage(
                    raw = "Gemini HTTP $code ${rawErr.take(180)}",
                    apiKey = apiKey
                )
                return@withContext HttpOutcome.Failure(errKind, scrubbed)
            }

            val responseText = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            HttpOutcome.Success(responseText)
        } catch (ex: Exception) {
            val msg = AiKeyRedactor.sanitizeErrorMessage(
                raw = ex.message ?: ex::class.java.simpleName,
                apiKey = apiKey
            )
            HttpOutcome.Failure(AiErrorKind.OFFLINE_OR_TIMEOUT, "Network/timeout error: $msg")
        } finally {
            connection?.disconnect()
        }
    }

    private fun downscaleIfNeeded(
        rawBytes: ByteArray,
        maxDimensionPx: Int,
        maxBytes: Int
    ): ByteArray {
        if (rawBytes.isEmpty()) return rawBytes
        if (rawBytes.size <= maxBytes) return rawBytes
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return rawBytes

            val sampleSize = computeSampleSize(srcW, srcH, maxDimensionPx)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return rawBytes
            val scaled = scaleToMaxDimension(bitmap, maxDimensionPx)
            val out = ByteArrayOutputStream()
            var quality = 85
            do {
                out.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                quality -= 10
            } while (out.size() > maxBytes && quality >= 35)
            if (scaled !== bitmap) bitmap.recycle()
            scaled.recycle()
            out.toByteArray()
        }.getOrDefault(rawBytes)
    }

    private fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = maxOf(width, height)
        while ((largest / sample) > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
