package com.habitat.companion.v3.core.domain.ai

import java.security.MessageDigest

/**
 * Pure-Kotlin enforcement rules for study photo proof verification:
 * - Zero silent auto-pass: FAIL and DEFERRED_GRACE_WINDOW ALWAYS pay `0m`.
 * - Anti-duplicate SHA-256 hash check within a rolling window (default 24h / last 50 proofs).
 * - Strict 10-minute retry grace window measured against caller-injected `nowEpochMs`.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object StudyProofPolicy {
    const val DEFAULT_GRACE_WINDOW_MS: Long = 10L * 60L * 1000L
    const val DEFAULT_DUPLICATE_WINDOW_MS: Long = 24L * 60L * 60L * 1000L
    const val MAX_RECENT_HASHES: Int = 50
    const val DEFAULT_REWARD_MINUTES: Int = 5
    const val GRACE_EXPIRED_REASON: String =
        "Grace window expired (10 min). Please capture a fresh study photo — 0m awarded."

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString(separator = "") { "%02x".format(it) }
    }

    fun isDuplicateHash(
        imageSha256: String,
        recentHashes: List<VerifiedImageHashRecord>,
        nowEpochMs: Long,
        windowMs: Long = DEFAULT_DUPLICATE_WINDOW_MS
    ): Boolean {
        val target = imageSha256.trim().lowercase()
        if (target.isEmpty()) return false
        val cutoff = nowEpochMs - windowMs.coerceAtLeast(0L)
        return recentHashes.any { record ->
            record.verifiedAtEpochMs >= cutoff &&
                record.sha256.trim().lowercase() == target
        }
    }

    fun pruneRecentHashes(
        recentHashes: List<VerifiedImageHashRecord>,
        nowEpochMs: Long,
        windowMs: Long = DEFAULT_DUPLICATE_WINDOW_MS,
        maxEntries: Int = MAX_RECENT_HASHES
    ): List<VerifiedImageHashRecord> {
        val cutoff = nowEpochMs - windowMs.coerceAtLeast(0L)
        return recentHashes
            .filter { it.sha256.isNotBlank() && it.verifiedAtEpochMs >= cutoff }
            .sortedByDescending { it.verifiedAtEpochMs }
            .distinctBy { it.sha256.trim().lowercase() }
            .take(maxEntries.coerceAtLeast(1))
    }

    fun isGraceWindowActive(draft: PendingProofDraft, nowEpochMs: Long): Boolean =
        nowEpochMs < draft.expiresAtEpochMs

    fun graceStatus(draft: PendingProofDraft, nowEpochMs: Long): StudyProofGraceStatus =
        if (isGraceWindowActive(draft, nowEpochMs)) {
            StudyProofGraceStatus.ACTIVE
        } else {
            StudyProofGraceStatus.EXPIRED
        }

    /**
     * Strict payout rule: ONLY `PASS` may award Bum Time minutes.
     */
    fun resolvePayoutMinutes(verdict: StudyProofVerdict, rewardConfigMinutes: Int): Int =
        if (verdict == StudyProofVerdict.PASS) rewardConfigMinutes.coerceAtLeast(0) else 0

    fun buildDuplicateRejection(
        request: StudyProofRequest,
        nowEpochMs: Long
    ): StudyProofEvaluation = StudyProofEvaluation(
        draftId = request.draftId,
        taskId = request.taskId,
        verdict = StudyProofVerdict.FAIL,
        payoutMinutes = 0,
        confidence = 1.0,
        reason = "This photo matches a recently verified proof image. Capture new work for '${request.exactTaskTitle.trim().take(80)}'.",
        antiCheatFlags = listOf(StudyProofAntiCheatFlag.DUPLICATE_IMAGE_HASH),
        modelUsed = null,
        errorKind = null,
        graceExpiresAtEpochMs = null,
        evaluatedAtEpochMs = nowEpochMs
    )

    fun buildGraceExpiredEvaluation(
        draft: PendingProofDraft,
        nowEpochMs: Long
    ): StudyProofEvaluation = StudyProofEvaluation(
        draftId = draft.draftId,
        taskId = draft.taskId,
        verdict = StudyProofVerdict.FAIL,
        payoutMinutes = 0,
        confidence = 0.0,
        reason = GRACE_EXPIRED_REASON,
        antiCheatFlags = listOf(StudyProofAntiCheatFlag.NONE),
        modelUsed = null,
        errorKind = AiErrorKind.OFFLINE_OR_TIMEOUT,
        graceExpiresAtEpochMs = draft.expiresAtEpochMs,
        evaluatedAtEpochMs = nowEpochMs,
        isSyntheticDev = draft.isSyntheticDev
    )

    fun buildDeferredGraceEvaluation(
        request: StudyProofRequest,
        errorKind: AiErrorKind,
        reason: String,
        modelUsed: String?,
        nowEpochMs: Long,
        graceWindowMs: Long = DEFAULT_GRACE_WINDOW_MS
    ): StudyProofEvaluation {
        val expiresAt = request.capturedAtEpochMs + graceWindowMs.coerceAtLeast(60_000L)
        return StudyProofEvaluation(
            draftId = request.draftId,
            taskId = request.taskId,
            verdict = StudyProofVerdict.DEFERRED_GRACE_WINDOW,
            payoutMinutes = 0,
            confidence = 0.0,
            reason = reason.trim().ifEmpty { "Verification deferred — queued for 10-minute retry (0m awarded)." }.take(240),
            antiCheatFlags = listOf(StudyProofAntiCheatFlag.NONE),
            modelUsed = modelUsed,
            errorKind = errorKind,
            graceExpiresAtEpochMs = expiresAt,
            evaluatedAtEpochMs = nowEpochMs
        )
    }

    fun createPendingDraft(
        request: StudyProofRequest,
        localDraftRef: String,
        errorKind: AiErrorKind,
        reason: String,
        graceWindowMs: Long = DEFAULT_GRACE_WINDOW_MS,
        existingRetryCount: Int = 0
    ): PendingProofDraft = PendingProofDraft(
        draftId = request.draftId,
        taskId = request.taskId,
        exactTaskTitle = request.exactTaskTitle.trim().take(160),
        subjectOrModuleHint = request.subjectOrModuleHint?.trim()?.take(80)?.ifEmpty { null },
        imageSha256 = request.imageSha256.trim().lowercase(),
        mimeType = request.mimeType.ifBlank { "image/jpeg" },
        imageBytesSize = request.imageBytesSize.coerceAtLeast(0),
        localDraftRef = localDraftRef,
        capturedAtEpochMs = request.capturedAtEpochMs,
        expiresAtEpochMs = request.capturedAtEpochMs + graceWindowMs.coerceAtLeast(60_000L),
        retryCount = existingRetryCount,
        lastErrorKind = errorKind,
        lastReason = reason.trim().take(240)
    )

    fun buildStudyProofPrompt(request: StudyProofRequest): String = buildString {
        val title = request.exactTaskTitle.trim().take(160)
        val hint = request.subjectOrModuleHint?.trim()?.take(80).orEmpty()
        appendLine("You are verifying a student's study proof photo for a single task.")
        appendLine("Exact task title: \"$title\"")
        if (hint.isNotEmpty()) appendLine("Subject/module hint: \"$hint\"")
        appendLine("Rules:")
        appendLine("- Return PASS only if the image clearly shows genuine completed or in-progress work matching the exact task (handwritten notes, solved problems, marked textbook/MCQs, lab sheet, flashcards, or active study screen).")
        appendLine("- Return FAIL for blank desks, blurry unreadable shots, memes, unrelated subjects, generic room/selfie photos, or no visible work.")
        appendLine("- Always provide a concise, explicit reason explaining what you saw and why it passed or failed.")
    }
}
