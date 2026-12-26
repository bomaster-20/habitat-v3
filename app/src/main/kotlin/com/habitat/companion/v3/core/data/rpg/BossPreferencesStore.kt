package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.ActiveBossState
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.BossDamageRecord
import com.habitat.companion.v3.core.domain.rpg.BossStoryPack
import com.habitat.companion.v3.core.domain.rpg.DefaultBossCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state backed by the isolated `habitat_rpg_boss` DataStore
 * (keeps `HabitatDatabase` frozen at `version = 6` and `habitat_rpg` untouched).
 */
data class BossPersistedState(
    val config: BossConfig = BossConfig(),
    val customStoryPack: BossStoryPack? = null,
    val activeBossState: ActiveBossState? = null,
    val defeatedBossIds: Set<String> = emptySet(),
    val prestigeCycle: Int = 0,
    val lastRetaliationDateIso: String? = null,
    val recentDamageLog: List<BossDamageRecord> = emptyList(),
    val seenDamageRefs: Set<String> = emptySet()
) {
    fun effectivePack(): BossStoryPack = customStoryPack ?: DefaultBossCatalog.defaultPack
}

/**
 * Isolated persistence contract for Wave 10B 52-Boss roster, story packs, damage log, and retaliation.
 * Synthetic Dev Lab state lives strictly in memory and never enters DataStore or backups.
 */
interface BossPreferencesStore {
    val state: Flow<BossPersistedState>
    val syntheticState: StateFlow<BossPersistedState>

    suspend fun currentState(): BossPersistedState

    suspend fun updateConfig(config: BossConfig)

    suspend fun <T> mutateAtomically(transform: (BossPersistedState) -> Pair<BossPersistedState, T>): T

    suspend fun resetBossProgress(nowEpochMs: Long)

    suspend fun replaceFromBackup(restored: BossPersistedState)

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun <T> mutateSynthetic(transform: (BossPersistedState) -> Pair<BossPersistedState, T>): T

    suspend fun clearSyntheticBossState(): Int

    companion object {
        const val MAX_RECENT_DAMAGE_LOG: Int = 100
        const val MAX_SEEN_DAMAGE_REFS: Int = 500
    }
}
