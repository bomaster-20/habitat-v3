package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonFloorGraph
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveRecord
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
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

private val Context.habitatRpgDungeonDataStore by preferencesDataStore(name = "habitat_rpg_dungeon")

/**
 * DataStore-backed implementation of [DungeonPreferencesStore] using pure-Kotlin
 * `kotlinx.serialization.json` (zero `org.json`). Keeps `HabitatDatabase` frozen at v6
 * and leaves `habitat_rpg` / `habitat_rpg_boss` untouched.
 */
class DataStoreDungeonPreferencesStore(
    private val context: Context
) : DungeonPreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("dungeon_config_json")
        val ACTIVE_GRAPH_JSON = stringPreferencesKey("dungeon_active_graph_json")
        val CURRENT_NODE_ID = stringPreferencesKey("dungeon_current_node_id")
        val MOVE_POINTS_BALANCE = intPreferencesKey("dungeon_move_points_balance")
        val PENDING_TRIGGER_JSON = stringPreferencesKey("dungeon_pending_trigger_json")
        val MOVE_HISTORY_JSON = stringPreferencesKey("dungeon_move_history_json")
        val SEEN_STAMINA_REFS_JSON = stringPreferencesKey("dungeon_seen_stamina_refs_json")
        val COMPLETED_FLOOR_KEYS_JSON = stringPreferencesKey("dungeon_completed_floor_keys_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val moveHistorySerializer = ListSerializer(DungeonMoveRecord.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(DungeonPersistedState())
    override val syntheticState: StateFlow<DungeonPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<DungeonPersistedState> = context.habitatRpgDungeonDataStore.data.map { prefs ->
        decodeState(
            configRaw = prefs[Keys.CONFIG_JSON],
            graphRaw = prefs[Keys.ACTIVE_GRAPH_JSON],
            currentNodeId = prefs[Keys.CURRENT_NODE_ID],
            movePoints = prefs[Keys.MOVE_POINTS_BALANCE] ?: 0,
            pendingRaw = prefs[Keys.PENDING_TRIGGER_JSON],
            historyRaw = prefs[Keys.MOVE_HISTORY_JSON],
            seenRefsRaw = prefs[Keys.SEEN_STAMINA_REFS_JSON],
            completedRaw = prefs[Keys.COMPLETED_FLOOR_KEYS_JSON]
        )
    }

    override suspend fun currentState(): DungeonPersistedState = state.first()

    override suspend fun updateConfig(config: DungeonConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgDungeonDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(DungeonConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetDungeonProgress() {
        writeMutex.withLock {
            val current = currentState()
            writeStateLocked(DungeonPersistedState(config = current.config))
        }
    }

    override suspend fun replaceFromBackup(restored: DungeonPersistedState) {
        writeMutex.withLock {
            writeStateLocked(boundState(restored))
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>
    ): T = syntheticMutex.withLock {
        val current = _syntheticState.value
        val (nextRaw, output) = transform(current)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticDungeonState(): Int = syntheticMutex.withLock {
        val current = _syntheticState.value
        val count = current.moveHistory.size + (if (current.activeGraph != null) 1 else 0)
        _syntheticState.value = DungeonPersistedState()
        count
    }

    private fun boundState(raw: DungeonPersistedState): DungeonPersistedState {
        val cleanConfig = raw.config.sanitized()
        val cleanSeen = trimFifoSet(raw.seenStaminaRefs, DungeonPreferencesStore.MAX_SEEN_STAMINA_REFS)
        val cleanCompleted = trimFifoSet(raw.completedFloorKeys, DungeonPreferencesStore.MAX_COMPLETED_FLOOR_KEYS)
        return raw.copy(
            config = cleanConfig,
            movePointsBalance = raw.movePointsBalance.coerceIn(0, cleanConfig.maxStoredMovePoints),
            moveHistory = raw.moveHistory.takeLast(DungeonPreferencesStore.MAX_MOVE_HISTORY),
            seenStaminaRefs = cleanSeen,
            completedFloorKeys = cleanCompleted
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

    private suspend fun writeStateLocked(state: DungeonPersistedState) {
        context.habitatRpgDungeonDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(DungeonConfig.serializer(), state.config)
            if (state.activeGraph != null) {
                prefs[Keys.ACTIVE_GRAPH_JSON] = json.encodeToString(DungeonFloorGraph.serializer(), state.activeGraph)
            } else {
                prefs.remove(Keys.ACTIVE_GRAPH_JSON)
            }
            if (state.currentNodeId != null) {
                prefs[Keys.CURRENT_NODE_ID] = state.currentNodeId
            } else {
                prefs.remove(Keys.CURRENT_NODE_ID)
            }
            prefs[Keys.MOVE_POINTS_BALANCE] = state.movePointsBalance
            if (state.pendingTrigger != null) {
                prefs[Keys.PENDING_TRIGGER_JSON] = json.encodeToString(PendingNodeTrigger.serializer(), state.pendingTrigger)
            } else {
                prefs.remove(Keys.PENDING_TRIGGER_JSON)
            }
            prefs[Keys.MOVE_HISTORY_JSON] = json.encodeToString(moveHistorySerializer, state.moveHistory)
            prefs[Keys.SEEN_STAMINA_REFS_JSON] = json.encodeToString(stringListSerializer, state.seenStaminaRefs.toList())
            prefs[Keys.COMPLETED_FLOOR_KEYS_JSON] = json.encodeToString(stringListSerializer, state.completedFloorKeys.toList())
        }
    }

    private fun decodeState(
        configRaw: String?,
        graphRaw: String?,
        currentNodeId: String?,
        movePoints: Int,
        pendingRaw: String?,
        historyRaw: String?,
        seenRefsRaw: String?,
        completedRaw: String?
    ): DungeonPersistedState {
        val config = configRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(DungeonConfig.serializer(), it).sanitized() }.getOrNull()
        } ?: DungeonConfig()
        val graph = graphRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(DungeonFloorGraph.serializer(), it) }.getOrNull()
        }
        val pending = pendingRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(PendingNodeTrigger.serializer(), it) }.getOrNull()
        }
        val history = historyRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(moveHistorySerializer, it) }.getOrNull()
        } ?: emptyList()
        val seenRefs = seenRefsRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                LinkedHashSet<String>().apply {
                    json.decodeFromString(stringListSerializer, raw).forEach { if (it.isNotBlank()) add(it) }
                }
            }.getOrNull()
        } ?: emptySet()
        val completed = completedRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                LinkedHashSet<String>().apply {
                    json.decodeFromString(stringListSerializer, raw).forEach { if (it.isNotBlank()) add(it) }
                }
            }.getOrNull()
        } ?: emptySet()
        return DungeonPersistedState(
            config = config,
            activeGraph = graph,
            currentNodeId = currentNodeId?.takeIf { it.isNotBlank() },
            movePointsBalance = movePoints.coerceIn(0, config.maxStoredMovePoints),
            pendingTrigger = pending,
            moveHistory = history,
            seenStaminaRefs = seenRefs,
            completedFloorKeys = completed
        )
    }
}
