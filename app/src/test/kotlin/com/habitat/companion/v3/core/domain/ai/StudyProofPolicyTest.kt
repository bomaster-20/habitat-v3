package com.habitat.companion.v3.core.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyProofPolicyTest {

    @Test
    fun resolvePayoutMinutes_awardsOnlyOnPass() {
        assertEquals(5, StudyProofPolicy.resolvePayoutMinutes(StudyProofVerdict.PASS, 5))
        assertEquals(0, StudyProofPolicy.resolvePayoutMinutes(StudyProofVerdict.FAIL, 5))
        assertEquals(0, StudyProofPolicy.resolvePayoutMinutes(StudyProofVerdict.DEFERRED_GRACE_WINDOW, 5))
    }

    @Test
    fun duplicateImageHash_rejectedWithinWindowAndAllowedAfterExpiry() {
        val nowMs = 100_000_000L
        val hash = StudyProofPolicy.sha256Hex("sample-photo-bytes".toByteArray())
        val recent = listOf(VerifiedImageHashRecord(hash, verifiedAtEpochMs = nowMs - 60_000L))
        assertTrue(StudyProofPolicy.isDuplicateHash(hash, recent, nowMs))

        val request = StudyProofRequest(
            draftId = "d1",
            taskId = "t1",
            exactTaskTitle = "Renal physiology MCQs",
            imageSha256 = hash,
            imageBytesSize = 18,
            capturedAtEpochMs = nowMs
        )
        val rejected = StudyProofPolicy.buildDuplicateRejection(request, nowMs)
        assertEquals(StudyProofVerdict.FAIL, rejected.verdict)
        assertEquals(0, rejected.payoutMinutes)
        assertTrue(StudyProofAntiCheatFlag.DUPLICATE_IMAGE_HASH in rejected.antiCheatFlags)

        val oldRecords = listOf(
            VerifiedImageHashRecord(hash, verifiedAtEpochMs = nowMs - StudyProofPolicy.DEFAULT_DUPLICATE_WINDOW_MS - 1L)
        )
        assertFalse(StudyProofPolicy.isDuplicateHash(hash, oldRecords, nowMs))
    }

    @Test
    fun graceWindow_activeBefore10mAndExpiredAt10mExact() {
        val capturedAt = 1_000_000L
        val request = StudyProofRequest(
            draftId = "d2",
            taskId = "t2",
            exactTaskTitle = "Solve 15 pharm flashcards",
            imageSha256 = "abc123",
            imageBytesSize = 1024,
            capturedAtEpochMs = capturedAt
        )
        val draft = StudyProofPolicy.createPendingDraft(
            request = request,
            localDraftRef = "d2.jpg",
            errorKind = AiErrorKind.OFFLINE_OR_TIMEOUT,
            reason = "Offline"
        )

        val almostExpired = capturedAt + 9L * 60L * 1000L + 59_000L
        assertTrue(StudyProofPolicy.isGraceWindowActive(draft, almostExpired))
        assertEquals(StudyProofGraceStatus.ACTIVE, StudyProofPolicy.graceStatus(draft, almostExpired))

        val exactExpiry = capturedAt + 10L * 60L * 1000L
        assertFalse(StudyProofPolicy.isGraceWindowActive(draft, exactExpiry))
        assertEquals(StudyProofGraceStatus.EXPIRED, StudyProofPolicy.graceStatus(draft, exactExpiry))

        val expiredEval = StudyProofPolicy.buildGraceExpiredEvaluation(draft, exactExpiry)
        assertEquals(StudyProofVerdict.FAIL, expiredEval.verdict)
        assertEquals(0, expiredEval.payoutMinutes)
    }

    @Test
    fun aiKeyRedactor_stripsRawKeyAizaTokensAndQueryParams() {
        val fakeKey = "AIzaSyFAKEKEY_1234567890_SECRET"
        val raw = "Failed calling https://example.com?key=$fakeKey with header x-goog-api-key: $fakeKey and token AIzaSyANOTHER_987654321"
        val sanitized = AiKeyRedactor.sanitizeErrorMessage(raw, apiKey = fakeKey)

        assertFalse(sanitized.contains(fakeKey))
        assertFalse(sanitized.contains("AIzaSyANOTHER"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun nonStudyEstimator_clampsHallucinationsAndFallsBackOffline() {
        val clamped = NonStudyEstimator.clampEstimate(
            durationMinutes = 500,
            suggestedRewardMinutes = 999,
            reason = "Way too high"
        )
        assertEquals(240, clamped.durationMinutes)
        assertEquals(15, clamped.suggestedRewardMinutes)

        val lowClamped = NonStudyEstimator.clampEstimate(
            durationMinutes = -5,
            suggestedRewardMinutes = -10,
            reason = "Too low"
        )
        assertEquals(5, lowClamped.durationMinutes)
        assertEquals(0, lowClamped.suggestedRewardMinutes)

        val offline = NonStudyEstimator.estimateOffline(
            NonStudyAiEstimateRequest(title = "Upper body gym workout")
        )
        assertTrue(offline.usedOfflineFallback)
        assertEquals(60, offline.durationMinutes)
        assertEquals(10, offline.suggestedRewardMinutes)
    }
}
