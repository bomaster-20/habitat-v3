package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreEngine
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatRpgDataStore by preferencesDataStore(name = "habitat_rpg")

/**
 * DataStore-backed implementation of [RpgPreferencesStore] keeping `HabitatDatabase` frozen at v6.
 * Uses pure-Kotlin `kotlinx.serialization.json` with FIFO-bounded idempotency ring & compaction.
 * Synthetic Dev Lab entries stay strictly in memory and never enter DataStore or backups.
 */
class DataStoreRpgPreferencesStore(
    private val context: Context
) : RpgPreferencesStore {

    private object Keys {
        val REWARD_CONFIG_JSON = stringPreferencesKey("rpg_reward_config_json")
        val LEDGER_ENTRIES_JSON = stringPreferencesKey("rpg_ledger_entries_json")
        val SEEN_REFERENCE_IDS_JSON = stringPreferencesKey("rpg_seen_reference_ids_json")
        val LAST_RESET_EPOCH_MS = longPreferencesKey("rpg_last_reset_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val entriesSerializer = ListSerializer(RpgLedgerEntry.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(RpgPersistedState())
    override val syntheticState: StateFlow<RpgPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<RpgPersistedState> = context.habitatRpgDataStore.data.map { prefs ->
        decodeState(
            configRaw = prefs[Keys.REWARD_CONFIG_JSON],
            entriesRaw = prefs[Keys.LEDGER_ENTRIES_JSON],
            seenRaw = prefs[Keys.SEEN_REFERENCE_IDS_JSON],
            lastResetEpochMs = prefs[Keys.LAST_RESET_EPOCH_MS]
        )
    }.flowOn(Dispatchers.Default)

    override suspend fun currentState(): RpgPersistedState = state.first()

    override suspend fun updateRewardConfig(config: RpgRewardConfig) {
        val encoded = withContext(Dispatchers.Default) {
            json.encodeToString(RpgRewardConfig.serializer(), config.sanitized())
        }
        writeMutex.withLock {
            context.habitatRpgDataStore.edit { prefs ->
                prefs[Keys.REWARD_CONFIG_JSON] = encoded
            }
        }
    }

    override suspend fun applyAwardAtomically(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult = writeMutex.withLock {
        val current = currentState()
        val result = builder(current)
        if (result is RpgAwardResult.Applied && !result.entry.isSyntheticDev) {
            commitEntryLocked(current, result.entry, localDateIso)
        }
        result
    }

    override suspend fun appendEntry(
        entry: RpgLedgerEntry,
        localDateIso: String
    ): Boolean = writeMutex.withLock {
        if (entry.isSyntheticDev) return@withLock false
        val current = currentState()
        val cleanRef = entry.referenceId.trim()
        if (cleanRef.isNotEmpty() && (cleanRef in current.seenReferenceIds || current.ledgerEntries.any { it.referenceId == cleanRef })) {
            return@withLock false
        }
        commitEntryLocked(current, entry, localDateIso)
        true
    }

    override suspend fun resetRpgProgress(nowEpochMs: Long) {
        writeMutex.withLock {
            context.habitatRpgDataStore.edit { prefs ->
                prefs[Keys.LEDGER_ENTRIES_JSON] = "[]"
                prefs[Keys.SEEN_REFERENCE_IDS_JSON] = "[]"
                prefs[Keys.LAST_RESET_EPOCH_MS] = nowEpochMs
            }
        }
    }

    override suspend fun replaceFromBackup(
        rewardConfig: RpgRewardConfig,
        ledgerEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String>,
        lastResetEpochMs: Long?
    ) {
        val realEntries = ledgerEntries.filterNot { it.isSyntheticDev }
        val cleanConfig = rewardConfig.sanitized()
        val boundedSeen = seenReferenceIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(RpgPreferencesStore.MAX_SEEN_REFERENCE_IDS)
        val encodedTriple = withContext(Dispatchers.Default) {
            Triple(
                json.encodeToString(RpgRewardConfig.serializer(), cleanConfig),
                json.encodeToString(entriesSerializer, realEntries),
                json.encodeToString(stringListSerializer, boundedSeen)
            )
        }
        writeMutex.withLock {
            context.habitatRpgDataStore.edit { prefs ->
                prefs[Keys.REWARD_CONFIG_JSON] = encodedTriple.first
                prefs[Keys.LEDGER_ENTRIES_JSON] = encodedTriple.second
                prefs[Keys.SEEN_REFERENCE_IDS_JSON] = encodedTriple.third
                if (lastResetEpochMs != null) {
                    prefs[Keys.LAST_RESET_EPOCH_MS] = lastResetEpochMs
                } else {
                    prefs.remove(Keys.LAST_RESET_EPOCH_MS)
                }
            }
        }
    }

    override suspend fun applySyntheticAward(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult = syntheticMutex.withLock {
        val current = _syntheticState.value
        val result = builder(current)
        if (result is RpgAwardResult.Applied) {
            val compacted = RpgCoreEngine.compactEntriesIfNeeded(
                entries = current.ledgerEntries + result.entry,
                config = current.rewardConfig,
                localDateIso = localDateIso,
                maxEntries = RpgPreferencesStore.MAX_LEDGER_ENTRIES
            )
            val nextSeen = appendSeenBounded(current.seenReferenceIds, result.entry.referenceId)
            _syntheticState.value = current.copy(
                ledgerEntries = compacted,
                seenReferenceIds = nextSeen
            )
        }
        result
    }

    override suspend fun appendSyntheticEntry(
        entry: RpgLedgerEntry,
        localDateIso: String
    ): Boolean = syntheticMutex.withLock {
        val current = _syntheticState.value
        val cleanRef = entry.referenceId.trim()
        if (cleanRef.isNotEmpty() && (cleanRef in current.seenReferenceIds || current.ledgerEntries.any { it.referenceId == cleanRef })) {
            return@withLock false
        }
        val compacted = RpgCoreEngine.compactEntriesIfNeeded(
            entries = current.ledgerEntries + entry.copy(isSyntheticDev = true),
            config = current.rewardConfig,
            localDateIso = localDateIso,
            maxEntries = RpgPreferencesStore.MAX_LEDGER_ENTRIES
        )
        _syntheticState.value = current.copy(
            ledgerEntries = compacted,
            seenReferenceIds = appendSeenBounded(current.seenReferenceIds, cleanRef)
        )
        true
    }

    override suspend fun clearSyntheticRpgState(): Int = syntheticMutex.withLock {
        val count = _syntheticState.value.ledgerEntries.size
        _syntheticState.value = RpgPersistedState()
        count
    }

    private suspend fun commitEntryLocked(
        current: RpgPersistedState,
        entry: RpgLedgerEntry,
        localDateIso: String
    ) {
        val compacted = RpgCoreEngine.compactEntriesIfNeeded(
            entries = current.ledgerEntries + entry,
            config = current.rewardConfig,
            localDateIso = localDateIso,
            maxEntries = RpgPreferencesStore.MAX_LEDGER_ENTRIES
        )
        val nextSeen = appendSeenBounded(current.seenReferenceIds, entry.referenceId).toList()
        val (entriesJson, seenJson) = withContext(Dispatchers.Default) {
            json.encodeToString(entriesSerializer, compacted) to
                json.encodeToString(stringListSerializer, nextSeen)
        }
        context.habitatRpgDataStore.edit { prefs ->
            prefs[Keys.LEDGER_ENTRIES_JSON] = entriesJson
            prefs[Keys.SEEN_REFERENCE_IDS_JSON] = seenJson
        }
    }

    private fun appendSeenBounded(existing: Set<String>, referenceId: String): Set<String> {
        val clean = referenceId.trim()
        if (clean.isEmpty()) return existing
        val ordered = LinkedHashSet<String>(existing.size + 1)
        ordered.addAll(existing)
        ordered.remove(clean)
        ordered.add(clean)
        while (ordered.size > RpgPreferencesStore.MAX_SEEN_REFERENCE_IDS) {
            val first = ordered.iterator().next()
            ordered.remove(first)
        }
        return ordered
    }

    private fun decodeState(
        configRaw: String?,
        entriesRaw: String?,
        seenRaw: String?,
        lastResetEpochMs: Long?
    ): RpgPersistedState {
        val config = configRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString(RpgRewardConfig.serializer(), raw).sanitized() }
                .onFailure { err -> Log.w(TAG, "Failed to decode rpg_reward_config_json; using defaults", err) }
                .getOrNull()
        } ?: RpgRewardConfig()
        val entries = entriesRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString(entriesSerializer, raw) }
                .onFailure { err -> Log.w(TAG, "Failed to decode rpg_ledger_entries_json; using empty list", err) }
                .getOrNull()
        } ?: emptyList()
        val seenList = seenRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString(stringListSerializer, raw) }
                .onFailure { err -> Log.w(TAG, "Failed to decode rpg_seen_reference_ids_json; using empty list", err) }
                .getOrNull()
        } ?: emptyList()
        val seen = LinkedHashSet<String>(seenList.size).apply {
            seenList.forEach { if (it.isNotBlank()) add(it) }
        }
        return RpgPersistedState(
            rewardConfig = config,
            ledgerEntries = entries,
            seenReferenceIds = seen,
            lastResetEpochMs = lastResetEpochMs
        )
    }

    private companion object {
        const val TAG = "RpgPrefsStore"
    }
}
