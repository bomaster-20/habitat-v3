package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Persisted state backing the isolated `habitat_rpg_skills` DataStore (Wave 10E).
 * Keeps `HabitatDatabase` frozen at v6 and all prior RPG DataStores untouched.
 */
@Serializable
data class SkillTreePersistedState(
    val config: SkillTreeConfig = SkillTreeConfig(),
    val unlockedNodeIds: Set<String> = emptySet(),
    val respecCount: Int = 0,
    val lastUpdatedEpochMs: Long? = null
)

interface SkillTreePreferencesStore {
    val state: Flow<SkillTreePersistedState>
    val syntheticState: StateFlow<SkillTreePersistedState>

    suspend fun currentState(): SkillTreePersistedState
    suspend fun updateConfig(config: SkillTreeConfig)
    suspend fun <T> mutateAtomically(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T
    suspend fun resetSkillTreeProgress()
    suspend fun replaceFromBackup(restored: SkillTreePersistedState)

    // Isolated in-memory Dev Lab sandbox (never writes to DataStore)
    suspend fun <T> mutateSynthetic(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T
    suspend fun clearSyntheticSkillTreeState(): Int
}
