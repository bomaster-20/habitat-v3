package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonFloorGraph
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveRecord
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state backed by the isolated `habitat_rpg_dungeon` DataStore
 * (keeps `HabitatDatabase` frozen at `version = 6` and `habitat_rpg` / `habitat_rpg_boss` untouched).
 */
data class DungeonPersistedState(
    val config: DungeonConfig = DungeonConfig(),
    val activeGraph: DungeonFloorGraph? = null,
    val currentNodeId: String? = null,
    val movePointsBalance: Int = 0,
    val pendingTrigger: PendingNodeTrigger? = null,
    val moveHistory: List<DungeonMoveRecord> = emptyList(),
    val seenStaminaRefs: Set<String> = emptySet(),
    val completedFloorKeys: Set<String> = emptySet()
)

/**
 * Isolated persistence contract for Wave 10C procedural dungeon graphs, stamina, and movement.
 * Synthetic Dev Lab state lives strictly in memory and never enters DataStore or backups.
 */
interface DungeonPreferencesStore {
    val state: Flow<DungeonPersistedState>
    val syntheticState: StateFlow<DungeonPersistedState>

    suspend fun currentState(): DungeonPersistedState

    suspend fun updateConfig(config: DungeonConfig)

    suspend fun <T> mutateAtomically(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T

    suspend fun resetDungeonProgress()

    suspend fun replaceFromBackup(restored: DungeonPersistedState)

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun <T> mutateSynthetic(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T

    suspend fun clearSyntheticDungeonState(): Int

    companion object {
        const val MAX_MOVE_HISTORY: Int = 50
        const val MAX_SEEN_STAMINA_REFS: Int = 500
        const val MAX_COMPLETED_FLOOR_KEYS: Int = 100
    }
}
