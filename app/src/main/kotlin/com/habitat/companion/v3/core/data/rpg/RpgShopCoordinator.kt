package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import com.habitat.companion.v3.core.domain.rpg.shop.ChestClaimResult
import com.habitat.companion.v3.core.domain.rpg.shop.ConsumableUseResult
import com.habitat.companion.v3.core.domain.rpg.shop.DefaultShopAndRelicCatalog
import com.habitat.companion.v3.core.domain.rpg.shop.RelicDef
import com.habitat.companion.v3.core.domain.rpg.shop.RelicEquipResult
import com.habitat.companion.v3.core.domain.rpg.shop.RelicForgeResult
import com.habitat.companion.v3.core.domain.rpg.shop.RpgCombinedModifierSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.RpgRelicModifierSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicConfig
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicEngine
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.ShopItemDef
import com.habitat.companion.v3.core.domain.rpg.shop.ShopItemKind
import com.habitat.companion.v3.core.domain.rpg.shop.ShopPurchaseResult
import com.habitat.companion.v3.core.domain.rpg.skills.RpgSkillModifierSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/**
 * Process-scoped Wave 10F Shop, Relic Shards, Treasure Chests & Forging Coordinator.
 *
 * Architectural guarantees:
 * - **Zero edits** to any prior coordinator (`RpgCoreCoordinator`, `RpgBossCoordinator`,
 *   `RpgDungeonCoordinator`, `RpgCombatCoordinator`, `RpgSkillTreeCoordinator`, `HabitatSpokeCoordinator`).
 * - **Monotonic Watermark Sync:** Observes `CombatPreferencesStore.state.pendingRelicShardsBanked`
 *   read-only; never mutates Wave 10D combat state and never loses forged shards on combat reset.
 * - **Strict Opt-In Gate:** When `HabitatModuleId.RPG_ENGINE` is `false`, all mutators return
 *   `Disabled` and modifiers stay strictly neutral (`1.0x` / `false`).
 * - **Anti-Compound Pure Composition:** `combinedModifiers()` / `effective*Config(base)` NEVER
 *   write multiplied configs back into another coordinator's persisted base config.
 */
class RpgShopCoordinator(
    private val preferencesStore: ShopPreferencesStore,
    private val combatPreferencesStore: CombatPreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val rpgDungeonCoordinator: RpgDungeonCoordinator,
    private val rpgSkillTreeCoordinator: RpgSkillTreeCoordinator,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    isRpgEnabledFlow: Flow<Boolean> = flowOf(true),
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    private val shopCatalog: List<ShopItemDef> = DefaultShopAndRelicCatalog.shopItems,
    private val relicCatalog: List<RelicDef> = DefaultShopAndRelicCatalog.relics,
    autoStartListeners: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val actionMutex = Mutex()

    val snapshot: StateFlow<ShopAndRelicSnapshot> = combine(
        preferencesStore.state,
        isRpgEnabledFlow.distinctUntilChanged()
    ) { persisted, flowEnabled ->
        val enabled = flowEnabled && isRpgEnabledProvider()
        buildSnapshot(persisted, enabled)
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = buildSnapshot(ShopPersistedState(), isRpgEnabledProvider())
    )

    val combinedModifiers: StateFlow<RpgCombinedModifierSnapshot> = combine(
        preferencesStore.state,
        rpgSkillTreeCoordinator.snapshot.map { it.modifiers }.distinctUntilChanged(),
        isRpgEnabledFlow.distinctUntilChanged()
    ) { persisted, skillMods, flowEnabled ->
        val enabled = flowEnabled && isRpgEnabledProvider()
        if (!enabled) {
            RpgCombinedModifierSnapshot.neutral(persisted.config)
        } else {
            val relicMods = ShopAndRelicEngine.composeRelicModifiers(
                ownedRelics = persisted.ownedRelics,
                equippedRelicIds = persisted.equippedRelicIds,
                relics = relicCatalog,
                config = persisted.config
            )
            ShopAndRelicEngine.composeCombinedModifiers(
                skillModifiers = skillMods,
                relicModifiers = relicMods,
                config = persisted.config,
                scoutChargeActive = persisted.scoutChargesActive
            )
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = RpgCombinedModifierSnapshot.neutral()
    )

    init {
        if (autoStartListeners) {
            scope.launch {
                combatPreferencesStore.state
                    .map { it.pendingRelicShardsBanked }
                    .distinctUntilChanged()
                    .collect { bank ->
                        if (isRpgEnabledProvider()) {
                            syncCombatShardsNow(bank)
                        }
                    }
            }
        }
    }

    // --- Pure Anti-Compound Read Helpers (Ready for Wave 11 Glue) ---

    fun combinedModifiersFor(skillModifiers: RpgSkillModifierSnapshot): RpgCombinedModifierSnapshot {
        if (!isRpgEnabledProvider()) return RpgCombinedModifierSnapshot.neutral()
        val snap = snapshot.value
        return ShopAndRelicEngine.composeCombinedModifiers(
            skillModifiers = skillModifiers,
            relicModifiers = snap.relicModifiers,
            config = ShopAndRelicConfig(maxEquippedRelics = snap.maxEquippedRelics),
            scoutChargeActive = snap.scoutChargesActive
        )
    }

    fun effectiveRewardConfig(base: RpgRewardConfig): RpgRewardConfig =
        if (!isRpgEnabledProvider()) base.sanitized() else combinedModifiers.value.applyToRewardConfig(base)

    fun effectiveBossConfig(base: BossConfig): BossConfig =
        if (!isRpgEnabledProvider()) base.sanitized() else combinedModifiers.value.applyToBossConfig(base)

    fun effectiveDungeonConfig(base: DungeonConfig): DungeonConfig =
        if (!isRpgEnabledProvider()) base.sanitized() else combinedModifiers.value.applyToDungeonConfig(base)

    fun effectiveCombatConfig(base: CombatConfig): CombatConfig =
        if (!isRpgEnabledProvider()) base.sanitized() else combinedModifiers.value.applyToCombatConfig(base)

    // --- Watermark Shard Sync ---

    suspend fun syncCombatShardsNow(
        combatBankOverride: Int? = null,
        nowEpochMs: Long = nowEpochMsProvider()
    ): Int = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock 0
        val currentBank = combatBankOverride ?: combatPreferencesStore.currentState().pendingRelicShardsBanked
        val delta = preferencesStore.mutateAtomically { current ->
            val (nextBalance, nextWatermark) = ShopAndRelicEngine.syncCombatShardWatermark(
                currentCombatBank = currentBank,
                lastSeenWatermark = current.lastSeenCombatShardBank,
                currentShardBalance = current.relicShardsBalance
            )
            val added = (nextBalance - current.relicShardsBalance).coerceAtLeast(0)
            if (nextBalance == current.relicShardsBalance && nextWatermark == current.lastSeenCombatShardBank) {
                current to 0
            } else {
                current.copy(
                    relicShardsBalance = nextBalance,
                    lastSeenCombatShardBank = nextWatermark,
                    lastUpdatedEpochMs = nowEpochMs
                ) to added
            }
        }
        if (delta > 0) {
            eventBus.tryEmit(
                HabitatEvent.RelicShardEarned(
                    amount = delta.toLong(),
                    reason = "combat_bank_sync",
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.SHOP
                )
            )
        }
        delta
    }

    // --- Shop Purchase (Atomic Gold-Debit-Before-Grant) ---

    suspend fun purchaseItem(
        itemId: String,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): ShopPurchaseResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock ShopPurchaseResult.Disabled
        val item = shopCatalog.firstOrNull { it.itemId == itemId.trim() }
            ?: return@withLock ShopPurchaseResult.ItemNotFound
        val current = preferencesStore.currentState()
        val isShardBundle = item.kind == ShopItemKind.RELIC_SHARD_BUNDLE
        val ownedQty = current.inventoryByItemId[item.itemId] ?: 0
        if (!isShardBundle && ownedQty >= item.maxOwned) {
            return@withLock ShopPurchaseResult.InventoryFull(item.maxOwned)
        }
        val heroGold = rpgCoreCoordinator.snapshot.value.goldBalance
        if (heroGold < item.goldCost) {
            return@withLock ShopPurchaseResult.InsufficientGold(heroGold.coerceAtLeast(0), item.goldCost)
        }

        val purchaseSeq = current.totalPurchasesCount + 1
        val debit = rpgCoreCoordinator.awardCustom(
            type = RpgLedgerEntryType.SHOP_PURCHASE,
            baseXp = 0,
            baseGold = -item.goldCost,
            referenceId = "shop_buy:${item.itemId}:$purchaseSeq:$nowEpochMs",
            note = "Purchased ${item.name}",
            applyMultipliers = false,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        if (debit !is RpgAwardResult.Applied) {
            return@withLock ShopPurchaseResult.InsufficientGold(heroGold.coerceAtLeast(0), item.goldCost)
        }

        val newQty = preferencesStore.mutateAtomically { latest ->
            if (isShardBundle) {
                latest.copy(
                    relicShardsBalance = latest.relicShardsBalance + item.effectValue,
                    totalPurchasesCount = latest.totalPurchasesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to 0
            } else {
                val updatedQty = ((latest.inventoryByItemId[item.itemId] ?: 0) + 1).coerceAtMost(item.maxOwned)
                latest.copy(
                    inventoryByItemId = latest.inventoryByItemId + (item.itemId to updatedQty),
                    totalPurchasesCount = latest.totalPurchasesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to updatedQty
            }
        }
        eventBus.tryEmit(
            HabitatEvent.ShopItemPurchased(
                itemId = item.itemId,
                goldSpent = item.goldCost,
                newQuantity = newQty,
                isShardBundleCredited = isShardBundle,
                timestampEpochMs = nowEpochMs,
                source = EventSource.SHOP
            )
        )
        if (isShardBundle) {
            eventBus.tryEmit(
                HabitatEvent.RelicShardEarned(
                    amount = item.effectValue.toLong(),
                    reason = "shop_shard_pouch",
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.SHOP
                )
            )
        }
        ShopPurchaseResult.Purchased(
            itemId = item.itemId,
            goldSpent = item.goldCost,
            newQuantity = newQty,
            isShardBundleCredited = isShardBundle
        )
    }

    // --- Consumable Usage ---

    suspend fun useConsumable(
        itemId: String,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): ConsumableUseResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock ConsumableUseResult.Disabled
        val item = shopCatalog.firstOrNull { it.itemId == itemId.trim() }
            ?: return@withLock ConsumableUseResult.ItemNotUsable
        val current = preferencesStore.currentState()
        val owned = current.inventoryByItemId[item.itemId] ?: 0
        if (owned <= 0) return@withLock ConsumableUseResult.NotOwned(item.itemId)

        val hero = rpgCoreCoordinator.snapshot.value
        val effect = ShopAndRelicEngine.computeConsumableEffect(
            item = item,
            heroCurrentHp = hero.currentHp,
            heroMaxHp = hero.maxHp,
            heroCurrentMana = hero.currentMana,
            heroMaxMana = hero.maxMana,
            scoutAlreadyActive = current.scoutChargesActive,
            currentTonicCharges = current.combatTonicCharges,
            config = current.config
        ).getOrElse { ex ->
            return@withLock ConsumableUseResult.NoEffectNeeded(ex.message ?: "No effect needed.")
        }

        if (effect.hpToRestore > 0 || effect.manaToRestore > 0) {
            val type = if (effect.hpToRestore > 0) RpgLedgerEntryType.HP_HEAL else RpgLedgerEntryType.MANA_RESTORE
            val applied = rpgCoreCoordinator.awardCustom(
                type = type,
                baseXp = 0,
                baseGold = 0,
                hpDelta = effect.hpToRestore,
                manaDelta = effect.manaToRestore,
                referenceId = "shop_use:${item.itemId}:$nowEpochMs",
                note = "Used ${item.name}",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (applied !is RpgAwardResult.Applied) {
                return@withLock ConsumableUseResult.NoEffectNeeded("Could not apply consumable restore.")
            }
        }

        val remaining = preferencesStore.mutateAtomically { latest ->
            val rem = ((latest.inventoryByItemId[item.itemId] ?: 1) - 1).coerceAtLeast(0)
            val nextInv = if (rem == 0) latest.inventoryByItemId - item.itemId else latest.inventoryByItemId + (item.itemId to rem)
            latest.copy(
                inventoryByItemId = nextInv,
                scoutChargesActive = latest.scoutChargesActive || effect.activatesScout,
                combatTonicCharges = if (effect.addsCombatTonicCharge) {
                    (latest.combatTonicCharges + 1).coerceAtMost(latest.config.sanitized().activeCombatTonicChargesCap)
                } else latest.combatTonicCharges,
                lastUpdatedEpochMs = nowEpochMs
            ) to rem
        }
        ConsumableUseResult.Used(
            itemId = item.itemId,
            hpRestored = effect.hpToRestore,
            manaRestored = effect.manaToRestore,
            scoutActivated = effect.activatesScout,
            tonicCharged = effect.addsCombatTonicCharge,
            remainingQuantity = remaining
        )
    }

    // --- Treasure Chest Claim ---

    suspend fun claimTreasureChest(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): ChestClaimResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock ChestClaimResult.Disabled
        val dungeonSnap = rpgDungeonCoordinator.snapshot.value
        val graph = dungeonSnap.graph ?: return@withLock ChestClaimResult.InvalidNodeType
        val trigger = dungeonSnap.pendingTrigger ?: return@withLock ChestClaimResult.InvalidNodeType
        if (trigger.nodeType != DungeonNodeType.TREASURE_CHEST) return@withLock ChestClaimResult.InvalidNodeType
        val refId = "chest:${graph.graphId}:${trigger.nodeId}"
        val current = preferencesStore.currentState()
        if (trigger.resolved || refId in current.claimedChestRefs) {
            return@withLock ChestClaimResult.AlreadyClaimed(refId)
        }

        val loot = ShopAndRelicEngine.rollChestLoot(trigger, graph.graphId, trigger.prestigeCycle, shopCatalog)
            ?: return@withLock ChestClaimResult.InvalidNodeType

        rpgCoreCoordinator.awardCustom(
            type = RpgLedgerEntryType.CHEST_REWARD,
            baseXp = loot.xpBonus,
            baseGold = loot.goldBonus,
            referenceId = loot.referenceId,
            note = "Dungeon treasure chest (${loot.nodeId})",
            applyMultipliers = true,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )

        preferencesStore.mutateAtomically { latest ->
            val nextInv = loot.bonusItemId?.let { itemId ->
                val def = shopCatalog.firstOrNull { it.itemId == itemId }
                val cap = def?.maxOwned ?: latest.config.sanitized().maxCombinedShopStockLimit
                val nextQty = ((latest.inventoryByItemId[itemId] ?: 0) + 1).coerceAtMost(cap)
                latest.inventoryByItemId + (itemId to nextQty)
            } ?: latest.inventoryByItemId
            latest.copy(
                relicShardsBalance = latest.relicShardsBalance + loot.relicShardsBonus,
                inventoryByItemId = nextInv,
                claimedChestRefs = latest.claimedChestRefs + loot.referenceId,
                lastUpdatedEpochMs = nowEpochMs
            ) to Unit
        }
        rpgDungeonCoordinator.resolvePendingRoomHook()
        eventBus.tryEmit(
            HabitatEvent.ChestClaimed(
                graphId = loot.graphId,
                nodeId = loot.nodeId,
                xpBonus = loot.xpBonus,
                goldBonus = loot.goldBonus,
                relicShardsBonus = loot.relicShardsBonus,
                bonusItemId = loot.bonusItemId,
                timestampEpochMs = nowEpochMs,
                source = EventSource.DUNGEON
            )
        )
        if (loot.relicShardsBonus > 0) {
            eventBus.tryEmit(
                HabitatEvent.RelicShardEarned(
                    amount = loot.relicShardsBonus.toLong(),
                    reason = "treasure_chest",
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
        }
        ChestClaimResult.Claimed(loot)
    }

    // --- Relic Forging & Equip ---

    suspend fun forgeRelic(
        relicId: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): RelicForgeResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock RelicForgeResult.Disabled
        val outcome = preferencesStore.mutateAtomically { current ->
            val (res, updatedOwned) = ShopAndRelicEngine.planDirectedForge(
                relicId = relicId.trim(),
                ownedRelics = current.ownedRelics,
                shardBalance = current.relicShardsBalance,
                nowEpochMs = nowEpochMs,
                relics = relicCatalog,
                config = current.config
            )
            when (res) {
                is RelicForgeResult.ForgedNew -> current.copy(
                    relicShardsBalance = res.newShardBalance,
                    ownedRelics = current.ownedRelics + (res.relicId to updatedOwned!!),
                    totalForgesCount = current.totalForgesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to res
                is RelicForgeResult.Upgraded -> current.copy(
                    relicShardsBalance = res.newShardBalance,
                    ownedRelics = current.ownedRelics + (res.relicId to updatedOwned!!),
                    totalForgesCount = current.totalForgesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to res
                else -> current to res
            }
        }
        emitForgeEventIfNeeded(outcome, nowEpochMs)
        outcome
    }

    suspend fun forgeMysteryRelic(
        seed: Long,
        nowEpochMs: Long = nowEpochMsProvider()
    ): RelicForgeResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock RelicForgeResult.Disabled
        val outcome = preferencesStore.mutateAtomically { current ->
            val (res, updatedOwned) = ShopAndRelicEngine.planMysteryForge(
                seed = seed,
                ownedRelics = current.ownedRelics,
                shardBalance = current.relicShardsBalance,
                nowEpochMs = nowEpochMs,
                relics = relicCatalog,
                config = current.config
            )
            when (res) {
                is RelicForgeResult.ForgedNew -> current.copy(
                    relicShardsBalance = res.newShardBalance,
                    ownedRelics = current.ownedRelics + (res.relicId to updatedOwned!!),
                    totalForgesCount = current.totalForgesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to res
                is RelicForgeResult.Upgraded -> current.copy(
                    relicShardsBalance = res.newShardBalance,
                    ownedRelics = current.ownedRelics + (res.relicId to updatedOwned!!),
                    totalForgesCount = current.totalForgesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to res
                is RelicForgeResult.SalvagedMaxTier -> current.copy(
                    relicShardsBalance = res.newShardBalance,
                    totalSalvagesCount = current.totalSalvagesCount + 1,
                    lastUpdatedEpochMs = nowEpochMs
                ) to res
                else -> current to res
            }
        }
        emitForgeEventIfNeeded(outcome, nowEpochMs)
        outcome
    }

    suspend fun toggleEquipRelic(
        relicId: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): RelicEquipResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock RelicEquipResult.Disabled
        val cleanId = relicId.trim()
        preferencesStore.mutateAtomically { current ->
            if (cleanId !in current.ownedRelics) {
                return@mutateAtomically current to RelicEquipResult.NotOwned(cleanId)
            }
            if (cleanId in current.equippedRelicIds) {
                val next = current.equippedRelicIds - cleanId
                current.copy(equippedRelicIds = next, lastUpdatedEpochMs = nowEpochMs) to
                    RelicEquipResult.Unequipped(cleanId, next)
            } else {
                val maxSlots = current.config.sanitized().maxEquippedRelics
                if (current.equippedRelicIds.size >= maxSlots) {
                    current to RelicEquipResult.SlotsFull(maxSlots)
                } else {
                    val next = current.equippedRelicIds + cleanId
                    current.copy(equippedRelicIds = next, lastUpdatedEpochMs = nowEpochMs) to
                        RelicEquipResult.Equipped(cleanId, next)
                }
            }
        }
    }

    // --- Isolated Dev Lab Helpers (never write real DataStore) ---

    suspend fun simulateShopBuyItem(itemId: String, nowEpochMs: Long = nowEpochMsProvider()): DevLabActionResult {
        val item = shopCatalog.firstOrNull { it.itemId == itemId.trim() }
            ?: return DevLabActionResult.Failed("Unknown shop item: $itemId")
        val nextQty = preferencesStore.mutateSynthetic { cur ->
            if (item.kind == ShopItemKind.RELIC_SHARD_BUNDLE) {
                cur.copy(relicShardsBalance = cur.relicShardsBalance + item.effectValue, totalPurchasesCount = cur.totalPurchasesCount + 1, lastUpdatedEpochMs = nowEpochMs) to 0
            } else {
                val q = ((cur.inventoryByItemId[item.itemId] ?: 0) + 1).coerceAtMost(item.maxOwned)
                cur.copy(inventoryByItemId = cur.inventoryByItemId + (item.itemId to q), totalPurchasesCount = cur.totalPurchasesCount + 1, lastUpdatedEpochMs = nowEpochMs) to q
            }
        }
        return DevLabActionResult.Success(
            summary = "Synthetic shop purchase: ${item.name}",
            details = mapOf("itemId" to item.itemId, "newQty" to nextQty.toString())
        )
    }

    suspend fun simulateChestClaim(nowEpochMs: Long = nowEpochMsProvider()): DevLabActionResult {
        val trigger = PendingNodeTrigger("dev_chest", DungeonNodeType.TREASURE_CHEST, nowEpochMs, 1, 0, nowEpochMs)
        val loot = ShopAndRelicEngine.rollChestLoot(trigger, "dev_graph", 0, shopCatalog)
            ?: return DevLabActionResult.Failed("Failed to roll chest loot")
        preferencesStore.mutateSynthetic { cur ->
            cur.copy(relicShardsBalance = cur.relicShardsBalance + loot.relicShardsBonus, lastUpdatedEpochMs = nowEpochMs) to Unit
        }
        return DevLabActionResult.Success(
            summary = "Synthetic chest claimed (+${loot.xpBonus} XP, +${loot.goldBonus} Gold, +${loot.relicShardsBonus} Shards)",
            details = mapOf("bonusItem" to (loot.bonusItemId ?: "none"))
        )
    }

    suspend fun simulateRelicForge(relicId: String? = null, nowEpochMs: Long = nowEpochMsProvider()): DevLabActionResult {
        val outcome = preferencesStore.mutateSynthetic { cur ->
            val seeded = cur.copy(relicShardsBalance = maxOf(cur.relicShardsBalance, 12))
            val (res, updated) = if (relicId.isNullOrBlank()) {
                ShopAndRelicEngine.planMysteryForge(nowEpochMs, seeded.ownedRelics, seeded.relicShardsBalance, nowEpochMs, relicCatalog, seeded.config)
            } else {
                ShopAndRelicEngine.planDirectedForge(relicId.trim(), seeded.ownedRelics, seeded.relicShardsBalance, nowEpochMs, relicCatalog, seeded.config)
            }
            when (res) {
                is RelicForgeResult.ForgedNew -> seeded.copy(relicShardsBalance = res.newShardBalance, ownedRelics = seeded.ownedRelics + (res.relicId to updated!!), totalForgesCount = seeded.totalForgesCount + 1) to res
                is RelicForgeResult.Upgraded -> seeded.copy(relicShardsBalance = res.newShardBalance, ownedRelics = seeded.ownedRelics + (res.relicId to updated!!), totalForgesCount = seeded.totalForgesCount + 1) to res
                is RelicForgeResult.SalvagedMaxTier -> seeded.copy(relicShardsBalance = res.newShardBalance, totalSalvagesCount = seeded.totalSalvagesCount + 1) to res
                else -> cur to res
            }
        }
        return DevLabActionResult.Success("Synthetic relic forge result: $outcome")
    }

    suspend fun simulateRelicEquipToggle(relicId: String): DevLabActionResult {
        val outcome = preferencesStore.mutateSynthetic { cur ->
            if (relicId !in cur.ownedRelics) return@mutateSynthetic cur to "not_owned"
            if (relicId in cur.equippedRelicIds) {
                cur.copy(equippedRelicIds = cur.equippedRelicIds - relicId) to "unequipped"
            } else if (cur.equippedRelicIds.size >= cur.config.maxEquippedRelics) {
                cur to "slots_full"
            } else {
                cur.copy(equippedRelicIds = cur.equippedRelicIds + relicId) to "equipped"
            }
        }
        return DevLabActionResult.Success("Synthetic relic equip toggle ($relicId): $outcome")
    }

    suspend fun clearSyntheticShopState(): Int = preferencesStore.clearSyntheticShopState()

    private fun emitForgeEventIfNeeded(outcome: RelicForgeResult, nowEpochMs: Long) {
        val forgedId = when (outcome) {
            is RelicForgeResult.ForgedNew -> outcome.relicId
            is RelicForgeResult.Upgraded -> outcome.relicId
            else -> null
        } ?: return
        val rarity = relicCatalog.firstOrNull { it.relicId == forgedId }?.rarity?.name ?: "COMMON"
        eventBus.tryEmit(
            HabitatEvent.RelicForged(
                relicId = forgedId,
                rarityName = rarity,
                timestampEpochMs = nowEpochMs,
                source = EventSource.SHOP
            )
        )
    }

    private fun buildSnapshot(persisted: ShopPersistedState, enabled: Boolean): ShopAndRelicSnapshot =
        ShopAndRelicSnapshot(
            relicShardsBalance = persisted.relicShardsBalance,
            lastSeenCombatShardBank = persisted.lastSeenCombatShardBank,
            inventoryByItemId = persisted.inventoryByItemId,
            ownedRelics = persisted.ownedRelics,
            equippedRelicIds = persisted.equippedRelicIds,
            maxEquippedRelics = persisted.config.sanitized().maxEquippedRelics,
            scoutChargesActive = persisted.scoutChargesActive,
            combatTonicCharges = persisted.combatTonicCharges,
            openedChestRefs = persisted.claimedChestRefs.size,
            totalPurchasesCount = persisted.totalPurchasesCount,
            totalForgesCount = persisted.totalForgesCount,
            totalSalvagesCount = persisted.totalSalvagesCount,
            relicModifiers = if (enabled) {
                ShopAndRelicEngine.composeRelicModifiers(
                    ownedRelics = persisted.ownedRelics,
                    equippedRelicIds = persisted.equippedRelicIds,
                    relics = relicCatalog,
                    config = persisted.config
                )
            } else RpgRelicModifierSnapshot.NEUTRAL
        )
}
