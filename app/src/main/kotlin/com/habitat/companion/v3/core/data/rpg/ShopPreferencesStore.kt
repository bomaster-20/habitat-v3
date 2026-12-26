package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.shop.OwnedRelic
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Persisted state backing the isolated `habitat_rpg_shop` DataStore (Wave 10F).
 * Keeps `HabitatDatabase` frozen at v6 and all 5 prior RPG DataStores untouched.
 */
@Serializable
data class ShopPersistedState(
    val config: ShopAndRelicConfig = ShopAndRelicConfig(),
    val relicShardsBalance: Int = 0,
    val lastSeenCombatShardBank: Int = 0,
    val inventoryByItemId: Map<String, Int> = emptyMap(),
    val ownedRelics: Map<String, OwnedRelic> = emptyMap(),
    val equippedRelicIds: Set<String> = emptySet(),
    val scoutChargesActive: Boolean = false,
    val combatTonicCharges: Int = 0,
    val claimedChestRefs: Set<String> = emptySet(),
    val totalPurchasesCount: Int = 0,
    val totalForgesCount: Int = 0,
    val totalSalvagesCount: Int = 0,
    val lastUpdatedEpochMs: Long? = null
)

interface ShopPreferencesStore {
    val state: Flow<ShopPersistedState>
    val syntheticState: StateFlow<ShopPersistedState>

    suspend fun currentState(): ShopPersistedState
    suspend fun updateConfig(config: ShopAndRelicConfig)
    suspend fun <T> mutateAtomically(
        transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>
    ): T
    suspend fun resetShopProgress()
    suspend fun replaceFromBackup(restored: ShopPersistedState)

    // Strictly in-memory synthetic Dev Lab sandbox (never writes to DataStore)
    suspend fun <T> mutateSynthetic(
        transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>
    ): T
    suspend fun clearSyntheticShopState(): Int

    companion object {
        const val MAX_CLAIMED_CHEST_REFS: Int = 500
    }
}
