package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatHistoryRecord
import com.habitat.companion.v3.core.domain.rpg.combat.CombatSessionState
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatRpgCombatDataStore by preferencesDataStore(name = "habitat_rpg_combat")

/**
 * DataStore-backed implementation of [CombatPreferencesStore] using pure-Kotlin
 * `kotlinx.serialization.json` (zero `org.json`). Keeps `HabitatDatabase` frozen at v6.
 */
class DataStoreCombatPreferencesStore(
    private val context: Context
) : CombatPreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("combat_config_json")
        val ACTIVE_SESSION_JSON = stringPreferencesKey("combat_active_session_json")
        val PERMADEATH_JSON = stringPreferencesKey("combat_permadeath_json")
        val PENDING_RELIC_SHARDS = intPreferencesKey("combat_pending_relic_shards")
        val RECENT_HISTORY_JSON = stringPreferencesKey("combat_recent_history_json")
        val SEEN_COMBAT_REFS_JSON = stringPreferencesKey("combat_seen_refs_json")
        val SEEN_RECOVERY_REFS_JSON = stringPreferencesKey("combat_seen_recovery_refs_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val historySerializer = ListSerializer(CombatHistoryRecord.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(CombatPersistedState())
    override val syntheticState: StateFlow<CombatPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<CombatPersistedState> = context.habitatRpgCombatDataStore.data.map { prefs ->
        decodeState(
            configRaw = prefs[Keys.CONFIG_JSON],
            sessionRaw = prefs[Keys.ACTIVE_SESSION_JSON],
            permadeathRaw = prefs[Keys.PERMADEATH_JSON],
            pendingShards = prefs[Keys.PENDING_RELIC_SHARDS] ?: 0,
            historyRaw = prefs[Keys.RECENT_HISTORY_JSON],
            seenCombatRaw = prefs[Keys.SEEN_COMBAT_REFS_JSON],
            seenRecoveryRaw = prefs[Keys.SEEN_RECOVERY_REFS_JSON]
        )
    }

    override suspend fun currentState(): CombatPersistedState = state.first()

    override suspend fun updateConfig(config: CombatConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgCombatDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(CombatConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetCombatProgress() {
        writeMutex.withLock {
            val current = currentState()
            writeStateLocked(CombatPersistedState(config = current.config))
        }
    }

    override suspend fun replaceFromBackup(restored: CombatPersistedState) {
        writeMutex.withLock {
            writeStateLocked(boundState(restored))
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>
    ): T = syntheticMutex.withLock {
        val current = _syntheticState.value
        val (nextRaw, output) = transform(current)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticCombatState(): Int = syntheticMutex.withLock {
        val current = _syntheticState.value
        val count = current.recentHistory.size + (if (current.activeSession != null) 1 else 0)
        _syntheticState.value = CombatPersistedState()
        count
    }

    private fun boundState(raw: CombatPersistedState): CombatPersistedState {
        return raw.copy(
            config = raw.config.sanitized(),
            pendingRelicShardsBanked = raw.pendingRelicShardsBanked.coerceAtLeast(0),
            recentHistory = raw.recentHistory.takeLast(CombatPreferencesStore.MAX_RECENT_HISTORY),
            seenCombatRefs = trimFifoSet(raw.seenCombatRefs, CombatPreferencesStore.MAX_SEEN_COMBAT_REFS),
            seenRecoveryRefs = trimFifoSet(raw.seenRecoveryRefs, CombatPreferencesStore.MAX_SEEN_RECOVERY_REFS)
        )
    }

    private fun trimFifoSet(source: Set<String>, maxSize: Int): Set<String> {
        val ordered = LinkedHashSet<String>()
        source.forEach { value ->
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) ordered.add(trimmed)
        }
        while (ordered.size > maxSize) {
            ordered.remove(ordered.first())
        }
        return ordered
    }

    private suspend fun writeStateLocked(state: CombatPersistedState) {
        context.habitatRpgCombatDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(CombatConfig.serializer(), state.config)
            if (state.activeSession != null) {
                prefs[Keys.ACTIVE_SESSION_JSON] = json.encodeToString(CombatSessionState.serializer(), state.activeSession)
            } else {
                prefs.remove(Keys.ACTIVE_SESSION_JSON)
            }
            prefs[Keys.PERMADEATH_JSON] = json.encodeToString(PermadeathSnapshot.serializer(), state.permadeathSnapshot)
            prefs[Keys.PENDING_RELIC_SHARDS] = state.pendingRelicShardsBanked
            prefs[Keys.RECENT_HISTORY_JSON] = json.encodeToString(historySerializer, state.recentHistory)
            prefs[Keys.SEEN_COMBAT_REFS_JSON] = json.encodeToString(stringListSerializer, state.seenCombatRefs.toList())
            prefs[Keys.SEEN_RECOVERY_REFS_JSON] = json.encodeToString(stringListSerializer, state.seenRecoveryRefs.toList())
        }
    }

    private fun decodeState(
        configRaw: String?,
        sessionRaw: String?,
        permadeathRaw: String?,
        pendingShards: Int,
        historyRaw: String?,
        seenCombatRaw: String?,
        seenRecoveryRaw: String?
    ): CombatPersistedState {
        val config = configRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(CombatConfig.serializer(), it).sanitized() }.getOrNull()
        } ?: CombatConfig()
        val session = sessionRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(CombatSessionState.serializer(), it) }.getOrNull()
        }
        val permadeath = permadeathRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(PermadeathSnapshot.serializer(), it) }.getOrNull()
        } ?: PermadeathSnapshot()
        val history = historyRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(historySerializer, it) }.getOrNull()
        } ?: emptyList()
        val seenCombat = decodeStringSet(seenCombatRaw)
        val seenRecovery = decodeStringSet(seenRecoveryRaw)
        return CombatPersistedState(
            config = config,
            activeSession = session,
            permadeathSnapshot = permadeath,
            pendingRelicShardsBanked = pendingShards.coerceAtLeast(0),
            recentHistory = history,
            seenCombatRefs = seenCombat,
            seenRecoveryRefs = seenRecovery
        )
    }

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            LinkedHashSet<String>().apply {
                json.decodeFromString(stringListSerializer, raw).forEach { if (it.isNotBlank()) add(it) }
            }
        }.getOrNull() ?: emptySet()
    }
}
