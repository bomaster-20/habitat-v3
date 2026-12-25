package com.habitat.companion.v3.core.domain.ai

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin models for context-aware study photo proof verification
 * and the 10-minute offline retry grace window.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
@Serializable
data class StudyProofRequest(
    val draftId: String,
    val taskId: String,
    val exactTaskTitle: String,
    val subjectOrModuleHint: String? = null,
    val imageSha256: String,
    val mimeType: String = "image/jpeg",
    val imageBytesSize: Int,
    val capturedAtEpochMs: Long
)

@Serializable
enum class StudyProofVerdict {
    PASS,
    FAIL,
    DEFERRED_GRACE_WINDOW
}

@Serializable
enum class StudyProofAntiCheatFlag {
    BLANK_OR_BLURRY,
    UNRELATED_SUBJECT,
    DUPLICATE_IMAGE_HASH,
    STOCK_OR_SCREEN_RECAPTURE_SUSPECT,
    NO_VISIBLE_WORK,
    TASK_TITLE_MISMATCH,
    NONE
}

@Serializable
data class StudyProofEvaluation(
    val draftId: String,
    val taskId: String,
    val verdict: StudyProofVerdict,
    val payoutMinutes: Int,
    val confidence: Double,
    val reason: String,
    val antiCheatFlags: List<StudyProofAntiCheatFlag> = emptyList(),
    val modelUsed: String? = null,
    val errorKind: AiErrorKind? = null,
    val graceExpiresAtEpochMs: Long? = null,
    val evaluatedAtEpochMs: Long,
    val isSyntheticDev: Boolean = false
)

@Serializable
data class PendingProofDraft(
    val draftId: String,
    val taskId: String,
    val exactTaskTitle: String,
    val subjectOrModuleHint: String? = null,
    val imageSha256: String,
    val mimeType: String = "image/jpeg",
    val imageBytesSize: Int,
    val localDraftRef: String,
    val capturedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val retryCount: Int = 0,
    val lastErrorKind: AiErrorKind? = null,
    val lastReason: String = "",
    val isSyntheticDev: Boolean = false
)

@Serializable
data class VerifiedImageHashRecord(
    val sha256: String,
    val verifiedAtEpochMs: Long
)

enum class StudyProofGraceStatus {
    ACTIVE,
    EXPIRED
}
