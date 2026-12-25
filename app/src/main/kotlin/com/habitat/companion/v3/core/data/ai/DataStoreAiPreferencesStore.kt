package com.habitat.companion.v3.core.data.ai

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.ai.AiErrorKind
import com.habitat.companion.v3.core.domain.ai.AiRuntimeConfig
import com.habitat.companion.v3.core.domain.ai.PendingProofDraft
import com.habitat.companion.v3.core.domain.ai.StudyProofPolicy
import com.habitat.companion.v3.core.domain.ai.VerifiedImageHashRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.habitatAiDataStore by preferencesDataStore(name = "habitat_ai")

/**
 * Dedicated `habitat_ai` DataStore repository keeping HabitatDatabase frozen at v6.
 * Draft image bytes live in `context.cacheDir/habitat_proof_drafts/` (never base64 inside DataStore).
 * Synthetic Dev Lab drafts stay strictly in memory so cleanup never touches user drafts.
 */
class DataStoreAiPreferencesStore(
    private val context: Context
) : AiPreferencesStore {

    private object Keys {
        val RUNTIME_CONFIG_JSON = stringPreferencesKey("ai_runtime_config_json")
        val PENDING_DRAFTS_JSON = stringPreferencesKey("pending_proof_drafts_json")
        val VERIFIED_HASHES_JSON = stringPreferencesKey("verified_image_hashes_json")
        val LAST_ERROR_KIND = stringPreferencesKey("last_error_kind")
        val LAST_STATUS_EPOCH_MS = longPreferencesKey("last_status_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val syntheticDrafts = MutableStateFlow<List<PendingProofDraft>>(emptyList())

    private val draftsDir: File
        get() = File(context.cacheDir, DRAFTS_CACHE_DIR_NAME)

    override val runtimeConfig: Flow<AiRuntimeConfig> =
        context.habitatAiDataStore.data.map { prefs ->
            decodeConfig(prefs[Keys.RUNTIME_CONFIG_JSON]).sanitized()
        }

    override val pendingProofDrafts: Flow<List<PendingProofDraft>> = combine(
        context.habitatAiDataStore.data,
        syntheticDrafts
    ) { prefs, devDrafts ->
        decodeDrafts(prefs[Keys.PENDING_DRAFTS_JSON]) + devDrafts
    }

    override val recentVerifiedImageHashes: Flow<List<VerifiedImageHashRecord>> =
        context.habitatAiDataStore.data.map { prefs ->
            decodeHashes(prefs[Keys.VERIFIED_HASHES_JSON])
        }

    override val lastErrorKind: Flow<AiErrorKind?> =
        context.habitatAiDataStore.data.map { prefs ->
            prefs[Keys.LAST_ERROR_KIND]?.let { name ->
                AiErrorKind.entries.firstOrNull { it.name == name }
            }
        }

    override val lastStatusEpochMs: Flow<Long?> =
        context.habitatAiDataStore.data.map { prefs ->
            prefs[Keys.LAST_STATUS_EPOCH_MS]
        }

    override suspend fun updateRuntimeConfig(config: AiRuntimeConfig) {
        val sanitized = config.sanitized()
        context.habitatAiDataStore.edit { prefs ->
            prefs[Keys.RUNTIME_CONFIG_JSON] = json.encodeToString(sanitized)
        }
    }

    override suspend fun recordStatus(errorKind: AiErrorKind?, epochMs: Long) {
        context.habitatAiDataStore.edit { prefs ->
            if (errorKind == null) {
                prefs.remove(Keys.LAST_ERROR_KIND)
            } else {
                prefs[Keys.LAST_ERROR_KIND] = errorKind.name
            }
            prefs[Keys.LAST_STATUS_EPOCH_MS] = epochMs
        }
    }

    override suspend fun saveDraft(draft: PendingProofDraft, imageBytes: ByteArray?) {
        if (draft.isSyntheticDev) {
            enqueueSyntheticDraft(draft)
            return
        }
        val safeFileName = sanitizeDraftFileName(draft.localDraftRef.ifBlank { "${draft.draftId}.jpg" })
        if (imageBytes != null && imageBytes.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                draftsDir.mkdirs()
                File(draftsDir, safeFileName).writeBytes(imageBytes)
            }
        }
        val persistedDraft = draft.copy(localDraftRef = safeFileName)
        mutex.withLock {
            context.habitatAiDataStore.edit { prefs ->
                val existing = decodeDrafts(prefs[Keys.PENDING_DRAFTS_JSON])
                val updated = (existing.filterNot { it.draftId == persistedDraft.draftId } + persistedDraft)
                    .takeLast(MAX_PENDING_DRAFTS)
                prefs[Keys.PENDING_DRAFTS_JSON] = json.encodeToString(updated)
            }
        }
    }

    override suspend fun enqueueSyntheticDraft(draft: PendingProofDraft) {
        syntheticDrafts.update { current ->
            (current.filterNot { it.draftId == draft.draftId } + draft.copy(isSyntheticDev = true))
                .takeLast(MAX_PENDING_DRAFTS)
        }
    }

    override suspend fun readDraftBytes(localDraftRef: String): ByteArray? = withContext(Dispatchers.IO) {
        val safeFileName = sanitizeDraftFileName(localDraftRef)
        val file = File(draftsDir, safeFileName)
        if (!file.exists() || !file.canonicalPath.startsWith(draftsDir.canonicalPath)) {
            return@withContext null
        }
        runCatching { file.readBytes() }.getOrNull()
    }

    override suspend fun removeDraft(draftId: String) {
        var removedSynthetic = false
        syntheticDrafts.update { current ->
            val next = current.filterNot { it.draftId == draftId }
            removedSynthetic = next.size != current.size
            next
        }
        if (removedSynthetic) return

        var refToDelete: String? = null
        mutex.withLock {
            context.habitatAiDataStore.edit { prefs ->
                val existing = decodeDrafts(prefs[Keys.PENDING_DRAFTS_JSON])
                refToDelete = existing.firstOrNull { it.draftId == draftId }?.localDraftRef
                val updated = existing.filterNot { it.draftId == draftId }
                prefs[Keys.PENDING_DRAFTS_JSON] = json.encodeToString(updated)
            }
        }
        refToDelete?.let { deleteCacheFile(it) }
    }

    override suspend fun recordVerifiedImageHash(sha256: String, verifiedAtEpochMs: Long) {
        val normalized = sha256.trim().lowercase()
        if (normalized.isEmpty()) return
        mutex.withLock {
            context.habitatAiDataStore.edit { prefs ->
                val existing = decodeHashes(prefs[Keys.VERIFIED_HASHES_JSON])
                val pruned = StudyProofPolicy.pruneRecentHashes(
                    recentHashes = existing + VerifiedImageHashRecord(normalized, verifiedAtEpochMs),
                    nowEpochMs = verifiedAtEpochMs
                )
                prefs[Keys.VERIFIED_HASHES_JSON] = json.encodeToString(pruned)
            }
        }
    }

    override suspend fun purgeExpiredDrafts(nowEpochMs: Long): Int {
        var purgedCount = 0
        val refsToDelete = mutableListOf<String>()

        syntheticDrafts.update { current ->
            val active = current.filter { StudyProofPolicy.isGraceWindowActive(it, nowEpochMs) }
            purgedCount += (current.size - active.size)
            active
        }

        mutex.withLock {
            context.habitatAiDataStore.edit { prefs ->
                val existing = decodeDrafts(prefs[Keys.PENDING_DRAFTS_JSON])
                val (active, expired) = existing.partition { StudyProofPolicy.isGraceWindowActive(it, nowEpochMs) }
                purgedCount += expired.size
                expired.forEach { refsToDelete += it.localDraftRef }
                prefs[Keys.PENDING_DRAFTS_JSON] = json.encodeToString(active)
            }
        }

        val activeRefs = runCatching {
            pendingProofDrafts.first().map { sanitizeDraftFileName(it.localDraftRef) }.toSet()
        }.getOrDefault(emptySet())

        withContext(Dispatchers.IO) {
            refsToDelete.forEach { deleteCacheFile(it) }
            // Also clean any orphaned cache files left after crashes.
            if (draftsDir.exists()) {
                draftsDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name !in activeRefs) {
                        runCatching { file.delete() }
                    }
                }
            }
        }
        return purgedCount
    }

    override suspend fun clearSyntheticDrafts(): Int {
        var removed = 0
        syntheticDrafts.update { current ->
            removed = current.size
            emptyList()
        }
        return removed
    }

    private suspend fun deleteCacheFile(localDraftRef: String) = withContext(Dispatchers.IO) {
        val safeFileName = sanitizeDraftFileName(localDraftRef)
        val file = File(draftsDir, safeFileName)
        if (file.exists() && file.canonicalPath.startsWith(draftsDir.canonicalPath)) {
            runCatching { file.delete() }
        }
    }

    private fun sanitizeDraftFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val safe = base.map { ch ->
            if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.') ch else '_'
        }.joinToString("").take(80)
        return if (safe.isBlank() || safe == "." || safe == "..") "proof_draft.jpg" else safe
    }

    private fun decodeConfig(raw: String?): AiRuntimeConfig {
        if (raw.isNullOrBlank()) return AiRuntimeConfig()
        return runCatching { json.decodeFromString<AiRuntimeConfig>(raw) }.getOrDefault(AiRuntimeConfig())
    }

    private fun decodeDrafts(raw: String?): List<PendingProofDraft> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<PendingProofDraft>>(raw) }.getOrDefault(emptyList())
    }

    private fun decodeHashes(raw: String?): List<VerifiedImageHashRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<VerifiedImageHashRecord>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        const val DRAFTS_CACHE_DIR_NAME = "habitat_proof_drafts"
        const val MAX_PENDING_DRAFTS = 25
    }
}
