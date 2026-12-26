package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatHistoryRecord
import com.habitat.companion.v3.core.domain.rpg.combat.CombatSessionState
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state backed by the isolated `habitat_rpg_combat` DataStore
 * (keeps `HabitatDatabase` frozen at `version = 6` and leaves `habitat_rpg`,
 * `habitat_rpg_boss`, and `habitat_rpg_dungeon` untouched).
 */
data class CombatPersistedState(
    val config: CombatConfig = CombatConfig(),
    val activeSession: CombatSessionState? = null,
    val permadeathSnapshot: PermadeathSnapshot = PermadeathSnapshot(),
    val pendingRelicShardsBanked: Int = 0,
    val recentHistory: List<CombatHistoryRecord> = emptyList(),
    val seenCombatRefs: Set<String> = emptySet(),
    val seenRecoveryRefs: Set<String> = emptySet()
)

/**
 * Isolated persistence contract for Wave 10D combat, critters, pending shard hints,
 * and 48h permadeath recovery state. Synthetic Dev Lab state stays strictly in memory.
 */
interface CombatPreferencesStore {
    val state: Flow<CombatPersistedState>
    val syntheticState: StateFlow<CombatPersistedState>

    suspend fun currentState(): CombatPersistedState

    suspend fun updateConfig(config: CombatConfig)

    suspend fun <T> mutateAtomically(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T

    suspend fun resetCombatProgress()

    suspend fun replaceFromBackup(restored: CombatPersistedState)

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun <T> mutateSynthetic(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T

    suspend fun clearSyntheticCombatState(): Int

    companion object {
        const val MAX_RECENT_HISTORY: Int = 50
        const val MAX_SEEN_COMBAT_REFS: Int = 500
        const val MAX_SEEN_RECOVERY_REFS: Int = 500
    }
}
