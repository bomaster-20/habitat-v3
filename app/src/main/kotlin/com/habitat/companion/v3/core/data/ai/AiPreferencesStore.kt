package com.habitat.companion.v3.core.data.ai

import com.habitat.companion.v3.core.domain.ai.AiErrorKind
import com.habitat.companion.v3.core.domain.ai.AiRuntimeConfig
import com.habitat.companion.v3.core.domain.ai.PendingProofDraft
import com.habitat.companion.v3.core.domain.ai.VerifiedImageHashRecord
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Wave 3 BYOK Gemini runtime config, 10-minute
 * queued proof draft metadata, recent verified image hashes, and status diagnostics
 * (`habitat_ai` DataStore + internal cache files for draft image bytes).
 *
 * Security invariant: NEVER stores the Gemini API key (lives strictly in `LocalSecretVault`).
 */
interface AiPreferencesStore {
    val runtimeConfig: Flow<AiRuntimeConfig>
    val pendingProofDrafts: Flow<List<PendingProofDraft>>
    val recentVerifiedImageHashes: Flow<List<VerifiedImageHashRecord>>
    val lastErrorKind: Flow<AiErrorKind?>
    val lastStatusEpochMs: Flow<Long?>

    suspend fun updateRuntimeConfig(config: AiRuntimeConfig)
    suspend fun recordStatus(errorKind: AiErrorKind?, epochMs: Long)

    suspend fun saveDraft(draft: PendingProofDraft, imageBytes: ByteArray? = null)
    suspend fun enqueueSyntheticDraft(draft: PendingProofDraft)
    suspend fun readDraftBytes(localDraftRef: String): ByteArray?
    suspend fun removeDraft(draftId: String)

    suspend fun recordVerifiedImageHash(sha256: String, verifiedAtEpochMs: Long)
    suspend fun purgeExpiredDrafts(nowEpochMs: Long): Int
    suspend fun clearSyntheticDrafts(): Int
}
