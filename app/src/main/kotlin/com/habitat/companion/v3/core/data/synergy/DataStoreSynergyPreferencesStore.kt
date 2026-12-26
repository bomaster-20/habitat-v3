package com.habitat.companion.v3.core.data.synergy

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.synergy.SynergyActivationRecord
import com.habitat.companion.v3.core.domain.synergy.SynergyDiscoveryEntry
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import com.habitat.companion.v3.core.domain.synergy.VoiceProofDraftCandidate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatSynergyDataStore by preferencesDataStore(name = "habitat_synergy")

/**
 * DataStore-backed implementation of [SynergyPreferencesStore] (`habitat_synergy`).
 * Uses `kotlinx.serialization.json` (zero `org.json`). Synthetic Dev Lab state stays in memory.
 */
class DataStoreSynergyPreferencesStore(
    private val context: Context
) : SynergyPreferencesStore {

    private object Keys {
        val DISCOVERED_JSON = stringPreferencesKey("synergy_discovered_json")
        val ACTIVATIONS_JSON = stringPreferencesKey("synergy_recent_activations_json")
        val SEEN_REFS_JSON = stringPreferencesKey("synergy_seen_refs_json")
        val STAGED_VOICE_JSON = stringPreferencesKey("synergy_staged_voice_json")
        val STAGED_VOICE_COUNT = intPreferencesKey("synergy_staged_voice_count")
        val STATUSES_JSON = stringPreferencesKey("synergy_last_statuses_json")
        val BUFFS_JSON = stringPreferencesKey("synergy_last_buffs_json")
        val LAST_DIFF_KEY = stringPreferencesKey("synergy_last_diff_key")
        val LAST_EVALUATED_EPOCH_MS = longPreferencesKey("synergy_last_evaluated_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val discoveredSerializer =
        MapSerializer(String.serializer(), SynergyDiscoveryEntry.serializer())
    private val activationsSerializer =
        ListSerializer(SynergyActivationRecord.serializer())
    private val stringListSerializer =
        ListSerializer(String.serializer())
    private val voiceSerializer =
        ListSerializer(VoiceProofDraftCandidate.serializer())
    private val statusesSerializer =
        MapSerializer(String.serializer(), String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(SynergyPersistedState())
    override val syntheticState: StateFlow<SynergyPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<SynergyPersistedState> =
        context.habitatSynergyDataStore.data.map { prefs ->
            val discovered = prefs[Keys.DISCOVERED_JSON]?.let { raw ->
                runCatching { json.decodeFromString(discoveredSerializer, raw) }.getOrNull()
            }.orEmpty().mapNotNull { (k, v) ->
                SynergyId.entries.firstOrNull { it.name == k }?.let { it to v }
            }.toMap()

            val activations = prefs[Keys.ACTIVATIONS_JSON]?.let { raw ->
                runCatching { json.decodeFromString(activationsSerializer, raw) }.getOrNull()
            }.orEmpty()

            val seenRefs = prefs[Keys.SEEN_REFS_JSON]?.let { raw ->
                runCatching { json.decodeFromString(stringListSerializer, raw) }.getOrNull()
            }.orEmpty().toCollection(LinkedHashSet())

            val stagedVoice = prefs[Keys.STAGED_VOICE_JSON]?.let { raw ->
                runCatching { json.decodeFromString(voiceSerializer, raw) }.getOrNull()
            }.orEmpty()

            val statuses = prefs[Keys.STATUSES_JSON]?.let { raw ->
                runCatching { json.decodeFromString(statusesSerializer, raw) }.getOrNull()
            }.orEmpty().mapNotNull { (k, v) ->
                val id = SynergyId.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val status = SynergyRuntimeStatus.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
                id to status
            }.toMap()

            val buffs = prefs[Keys.BUFFS_JSON]?.let { raw ->
                runCatching { json.decodeFromString(SynergyTransientBuffs.serializer(), raw) }.getOrNull()
            }?.sanitized() ?: SynergyTransientBuffs()

            SynergyPersistedState(
                discoveredEntries = discovered,
                recentActivations = activations,
                seenSynergyRefs = seenRefs,
                stagedVoiceCandidates = stagedVoice,
                lastStatusesById = statuses,
                lastActiveBuffs = buffs,
                lastDiffKey = prefs[Keys.LAST_DIFF_KEY],
                lastEvaluatedEpochMs = prefs[Keys.LAST_EVALUATED_EPOCH_MS]
            )
        }

    override suspend fun currentState(): SynergyPersistedState = state.first()

    override suspend fun <T> mutateAtomically(
        transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        val bounded = nextRaw.bounded()
        if (bounded != current) {
            writeStateLocked(bounded)
        }
        output
    }

    override suspend fun resetSynergyState() {
        writeMutex.withLock {
            writeStateLocked(SynergyPersistedState())
        }
    }

    override suspend fun replaceFromBackup(restored: SynergyPersistedState) {
        writeMutex.withLock {
            writeStateLocked(restored.bounded())
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
    ): T = syntheticMutex.withLock {
        val current = _syntheticState.value
        val (nextRaw, output) = transform(current)
        _syntheticState.value = nextRaw.copy(
            recentActivations = nextRaw.recentActivations.takeLast(50),
            seenSynergyRefs = nextRaw.seenSynergyRefs.toList().takeLast(500).toCollection(LinkedHashSet()),
            stagedVoiceCandidates = nextRaw.stagedVoiceCandidates.takeLast(25)
        )
        output
    }

    override suspend fun clearSyntheticSynergyState(): Int = syntheticMutex.withLock {
        val current = _syntheticState.value
        val cleared = current.recentActivations.size +
            current.stagedVoiceCandidates.size +
            current.discoveredEntries.size
        _syntheticState.value = SynergyPersistedState()
        cleared
    }

    private suspend fun writeStateLocked(value: SynergyPersistedState) {
        val discoveredRaw = json.encodeToString(
            discoveredSerializer,
            value.discoveredEntries.mapKeys { it.key.name }
        )
        val activationsRaw = json.encodeToString(activationsSerializer, value.recentActivations)
        val seenRefsRaw = json.encodeToString(stringListSerializer, value.seenSynergyRefs.toList())
        val voiceRaw = json.encodeToString(voiceSerializer, value.stagedVoiceCandidates)
        val statusesRaw = json.encodeToString(
            statusesSerializer,
            value.lastStatusesById.mapKeys { it.key.name }.mapValues { it.value.name }
        )
        val buffsRaw = json.encodeToString(SynergyTransientBuffs.serializer(), value.lastActiveBuffs.sanitized())

        context.habitatSynergyDataStore.edit { prefs ->
            prefs[Keys.DISCOVERED_JSON] = discoveredRaw
            prefs[Keys.ACTIVATIONS_JSON] = activationsRaw
            prefs[Keys.SEEN_REFS_JSON] = seenRefsRaw
            prefs[Keys.STAGED_VOICE_JSON] = voiceRaw
            prefs[Keys.STAGED_VOICE_COUNT] = value.stagedVoiceCandidates.size
            prefs[Keys.STATUSES_JSON] = statusesRaw
            prefs[Keys.BUFFS_JSON] = buffsRaw
            val diffKey = value.lastDiffKey
            if (diffKey != null) prefs[Keys.LAST_DIFF_KEY] = diffKey else prefs.remove(Keys.LAST_DIFF_KEY)
            val evalMs = value.lastEvaluatedEpochMs
            if (evalMs != null) prefs[Keys.LAST_EVALUATED_EPOCH_MS] = evalMs else prefs.remove(Keys.LAST_EVALUATED_EPOCH_MS)
        }
    }
}
