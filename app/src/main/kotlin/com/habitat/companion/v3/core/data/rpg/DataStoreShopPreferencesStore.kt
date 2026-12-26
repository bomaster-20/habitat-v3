package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.shop.OwnedRelic
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicConfig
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

private val Context.habitatRpgShopDataStore by preferencesDataStore(name = "habitat_rpg_shop")

/**
 * DataStore-backed implementation of [ShopPreferencesStore] using pure-Kotlin
 * `kotlinx.serialization.json` (zero `org.json`). Keeps `HabitatDatabase` frozen at v6.
 */
class DataStoreShopPreferencesStore(
    private val context: Context
) : ShopPreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("shop_config_json")
        val RELIC_SHARDS_BALANCE = intPreferencesKey("shop_relic_shards_balance")
        val LAST_SEEN_COMBAT_BANK = intPreferencesKey("shop_last_seen_combat_bank")
        val INVENTORY_JSON = stringPreferencesKey("shop_inventory_json")
        val OWNED_RELICS_JSON = stringPreferencesKey("shop_owned_relics_json")
        val EQUIPPED_RELIC_IDS_JSON = stringPreferencesKey("shop_equipped_relic_ids_json")
        val SCOUT_CHARGES_ACTIVE = booleanPreferencesKey("shop_scout_charges_active")
        val COMBAT_TONIC_CHARGES = intPreferencesKey("shop_combat_tonic_charges")
        val CLAIMED_CHEST_REFS_JSON = stringPreferencesKey("shop_claimed_chest_refs_json")
        val TOTAL_PURCHASES = intPreferencesKey("shop_total_purchases")
        val TOTAL_FORGES = intPreferencesKey("shop_total_forges")
        val TOTAL_SALVAGES = intPreferencesKey("shop_total_salvages")
        val LAST_UPDATED_EPOCH_MS = longPreferencesKey("shop_last_updated_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val inventorySerializer = MapSerializer(String.serializer(), Int.serializer())
    private val ownedRelicSerializer = MapSerializer(String.serializer(), OwnedRelic.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(ShopPersistedState())
    override val syntheticState: StateFlow<ShopPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<ShopPersistedState> = context.habitatRpgShopDataStore.data.map { prefs ->
        ShopPersistedState(
            config = prefs[Keys.CONFIG_JSON]?.let {
                runCatching { json.decodeFromString(ShopAndRelicConfig.serializer(), it).sanitized() }.getOrNull()
            } ?: ShopAndRelicConfig(),
            relicShardsBalance = (prefs[Keys.RELIC_SHARDS_BALANCE] ?: 0).coerceAtLeast(0),
            lastSeenCombatShardBank = (prefs[Keys.LAST_SEEN_COMBAT_BANK] ?: 0).coerceAtLeast(0),
            inventoryByItemId = prefs[Keys.INVENTORY_JSON]?.let {
                runCatching { json.decodeFromString(inventorySerializer, it) }.getOrNull()
            } ?: emptyMap(),
            ownedRelics = prefs[Keys.OWNED_RELICS_JSON]?.let {
                runCatching { json.decodeFromString(ownedRelicSerializer, it) }.getOrNull()
            } ?: emptyMap(),
            equippedRelicIds = prefs[Keys.EQUIPPED_RELIC_IDS_JSON]?.let {
                runCatching { json.decodeFromString(stringListSerializer, it).toSet() }.getOrNull()
            } ?: emptySet(),
            scoutChargesActive = prefs[Keys.SCOUT_CHARGES_ACTIVE] ?: false,
            combatTonicCharges = (prefs[Keys.COMBAT_TONIC_CHARGES] ?: 0).coerceAtLeast(0),
            claimedChestRefs = prefs[Keys.CLAIMED_CHEST_REFS_JSON]?.let {
                runCatching { json.decodeFromString(stringListSerializer, it).toSet() }.getOrNull()
            } ?: emptySet(),
            totalPurchasesCount = (prefs[Keys.TOTAL_PURCHASES] ?: 0).coerceAtLeast(0),
            totalForgesCount = (prefs[Keys.TOTAL_FORGES] ?: 0).coerceAtLeast(0),
            totalSalvagesCount = (prefs[Keys.TOTAL_SALVAGES] ?: 0).coerceAtLeast(0),
            lastUpdatedEpochMs = prefs[Keys.LAST_UPDATED_EPOCH_MS]
        )
    }

    override suspend fun currentState(): ShopPersistedState = state.first()

    override suspend fun updateConfig(config: ShopAndRelicConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgShopDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(ShopAndRelicConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetShopProgress() {
        writeMutex.withLock {
            val current = currentState()
            writeStateLocked(ShopPersistedState(config = current.config.sanitized()))
        }
    }

    override suspend fun replaceFromBackup(restored: ShopPersistedState) {
        writeMutex.withLock {
            writeStateLocked(boundState(restored))
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>
    ): T = syntheticMutex.withLock {
        val (nextRaw, output) = transform(_syntheticState.value)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticShopState(): Int = syntheticMutex.withLock {
        val s = _syntheticState.value
        val hadData = s.relicShardsBalance > 0 || s.inventoryByItemId.isNotEmpty() || s.ownedRelics.isNotEmpty()
        _syntheticState.value = ShopPersistedState()
        if (hadData) 1 else 0
    }

    private fun boundState(raw: ShopPersistedState): ShopPersistedState {
        val cleanCfg = raw.config.sanitized()
        val trimmedRefs = if (raw.claimedChestRefs.size > ShopPreferencesStore.MAX_CLAIMED_CHEST_REFS) {
            raw.claimedChestRefs.toList().takeLast(ShopPreferencesStore.MAX_CLAIMED_CHEST_REFS).toSet()
        } else raw.claimedChestRefs
        return raw.copy(
            config = cleanCfg,
            relicShardsBalance = raw.relicShardsBalance.coerceAtLeast(0),
            lastSeenCombatShardBank = raw.lastSeenCombatShardBank.coerceAtLeast(0),
            inventoryByItemId = raw.inventoryByItemId.filterValues { it > 0 },
            equippedRelicIds = raw.equippedRelicIds.intersect(raw.ownedRelics.keys).take(cleanCfg.maxEquippedRelics).toSet(),
            combatTonicCharges = raw.combatTonicCharges.coerceIn(0, cleanCfg.activeCombatTonicChargesCap),
            claimedChestRefs = trimmedRefs,
            totalPurchasesCount = raw.totalPurchasesCount.coerceAtLeast(0),
            totalForgesCount = raw.totalForgesCount.coerceAtLeast(0),
            totalSalvagesCount = raw.totalSalvagesCount.coerceAtLeast(0)
        )
    }

    private suspend fun writeStateLocked(clean: ShopPersistedState) {
        context.habitatRpgShopDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(ShopAndRelicConfig.serializer(), clean.config)
            prefs[Keys.RELIC_SHARDS_BALANCE] = clean.relicShardsBalance
            prefs[Keys.LAST_SEEN_COMBAT_BANK] = clean.lastSeenCombatShardBank
            prefs[Keys.INVENTORY_JSON] = json.encodeToString(inventorySerializer, clean.inventoryByItemId)
            prefs[Keys.OWNED_RELICS_JSON] = json.encodeToString(ownedRelicSerializer, clean.ownedRelics)
            prefs[Keys.EQUIPPED_RELIC_IDS_JSON] = json.encodeToString(stringListSerializer, clean.equippedRelicIds.sorted())
            prefs[Keys.SCOUT_CHARGES_ACTIVE] = clean.scoutChargesActive
            prefs[Keys.COMBAT_TONIC_CHARGES] = clean.combatTonicCharges
            prefs[Keys.CLAIMED_CHEST_REFS_JSON] = json.encodeToString(stringListSerializer, clean.claimedChestRefs.toList())
            prefs[Keys.TOTAL_PURCHASES] = clean.totalPurchasesCount
            prefs[Keys.TOTAL_FORGES] = clean.totalForgesCount
            prefs[Keys.TOTAL_SALVAGES] = clean.totalSalvagesCount
            if (clean.lastUpdatedEpochMs != null) {
                prefs[Keys.LAST_UPDATED_EPOCH_MS] = clean.lastUpdatedEpochMs
            } else {
                prefs.remove(Keys.LAST_UPDATED_EPOCH_MS)
            }
        }
    }
}
