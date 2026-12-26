package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreEngine
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonGraphGenerator
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import com.habitat.companion.v3.core.domain.rpg.shop.ChestClaimResult
import com.habitat.companion.v3.core.domain.rpg.shop.ConsumableUseResult
import com.habitat.companion.v3.core.domain.rpg.shop.RelicEquipResult
import com.habitat.companion.v3.core.domain.rpg.shop.RelicForgeResult
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicConfig
import com.habitat.companion.v3.core.domain.rpg.shop.ShopPurchaseResult
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import com.habitat.companion.v3.core.domain.timebank.EarnOutcome
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.core.domain.timebank.TimeBankSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeShopStore : ShopPreferencesStore {
    private val persisted = MutableStateFlow(ShopPersistedState())
    private val synthetic = MutableStateFlow(ShopPersistedState())
    override val state: Flow<ShopPersistedState> = persisted
    override val syntheticState: StateFlow<ShopPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): ShopPersistedState = persisted.value
    override suspend fun updateConfig(config: ShopAndRelicConfig) { persisted.value = persisted.value.copy(config = config.sanitized()) }
    override suspend fun <T> mutateAtomically(transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>): T {
        val (next, out) = transform(persisted.value); persisted.value = next; return out
    }
    override suspend fun resetShopProgress() { persisted.value = ShopPersistedState(config = persisted.value.config) }
    override suspend fun replaceFromBackup(restored: ShopPersistedState) { persisted.value = restored }
    override suspend fun <T> mutateSynthetic(transform: (ShopPersistedState) -> Pair<ShopPersistedState, T>): T {
        val (next, out) = transform(synthetic.value); synthetic.value = next; return out
    }
    override suspend fun clearSyntheticShopState(): Int { synthetic.value = ShopPersistedState(); return 1 }
}

private class ShopTestCombatStore : CombatPreferencesStore {
    private val persisted = MutableStateFlow(CombatPersistedState())
    private val synthetic = MutableStateFlow(CombatPersistedState())
    override val state: Flow<CombatPersistedState> = persisted
    override val syntheticState: StateFlow<CombatPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): CombatPersistedState = persisted.value
    override suspend fun updateConfig(config: CombatConfig) { persisted.value = persisted.value.copy(config = config.sanitized()) }
    override suspend fun <T> mutateAtomically(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T {
        val (next, out) = transform(persisted.value); persisted.value = next; return out
    }
    override suspend fun resetCombatProgress() = Unit
    override suspend fun replaceFromBackup(restored: CombatPersistedState) { persisted.value = restored }
    override suspend fun <T> mutateSynthetic(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T = error("unused")
    override suspend fun clearSyntheticCombatState(): Int = 0
}

private class ShopTestDungeonStore : DungeonPreferencesStore {
    private val persisted = MutableStateFlow(DungeonPersistedState())
    private val synthetic = MutableStateFlow(DungeonPersistedState())
    override val state: Flow<DungeonPersistedState> = persisted
    override val syntheticState: StateFlow<DungeonPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): DungeonPersistedState = persisted.value
    override suspend fun updateConfig(config: DungeonConfig) = Unit
    override suspend fun <T> mutateAtomically(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T {
        val (next, out) = transform(persisted.value); persisted.value = next; return out
    }
    override suspend fun resetDungeonProgress() = Unit
    override suspend fun replaceFromBackup(restored: DungeonPersistedState) { persisted.value = restored }
    override suspend fun <T> mutateSynthetic(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T = error("unused")
    override suspend fun clearSyntheticDungeonState(): Int = 0
}

private class ShopTestSkillStore : SkillTreePreferencesStore {
    private val persisted = MutableStateFlow(SkillTreePersistedState())
    private val synthetic = MutableStateFlow(SkillTreePersistedState())
    override val state: Flow<SkillTreePersistedState> = persisted
    override val syntheticState: StateFlow<SkillTreePersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): SkillTreePersistedState = persisted.value
    override suspend fun updateConfig(config: SkillTreeConfig) = Unit
    override suspend fun <T> mutateAtomically(transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>): T = error("unused")
    override suspend fun resetSkillTreeProgress() = Unit
    override suspend fun replaceFromBackup(restored: SkillTreePersistedState) = Unit
    override suspend fun <T> mutateSynthetic(transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>): T = error("unused")
    override suspend fun clearSyntheticSkillTreeState(): Int = 0
}

private class ShopTestRpgStore : RpgPreferencesStore {
    private val persisted = MutableStateFlow(RpgPersistedState())
    private val synthetic = MutableStateFlow(RpgPersistedState())
    override val state: Flow<RpgPersistedState> = persisted
    override val syntheticState: StateFlow<RpgPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): RpgPersistedState = persisted.value
    override suspend fun updateRewardConfig(config: RpgRewardConfig) = Unit
    override suspend fun applyAwardAtomically(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult {
        val cur = persisted.value
        val res = builder(cur)
        if (res is RpgAwardResult.Applied && !res.entry.isSyntheticDev) {
            persisted.value = cur.copy(ledgerEntries = cur.ledgerEntries + res.entry, seenReferenceIds = cur.seenReferenceIds + res.entry.referenceId)
        }
        return res
    }
    override suspend fun appendEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun resetRpgProgress(nowEpochMs: Long) = Unit
    override suspend fun replaceFromBackup(rewardConfig: RpgRewardConfig, ledgerEntries: List<RpgLedgerEntry>, seenReferenceIds: Set<String>, lastResetEpochMs: Long?) = Unit
    override suspend fun applySyntheticAward(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult = builder(synthetic.value)
    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun clearSyntheticRpgState(): Int = 0
}

private class ShopTestTimeBankRepo : TimeBankRepository {
    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> = emptyFlow()
    override fun observeEntries(): Flow<List<TimeBankEntry>> = MutableStateFlow(emptyList())
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit
    override suspend fun earn(type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?, routeToDebtFirst: Boolean, debtPaydownMultiplier: Double, routeToPiggyBank: Boolean, isSyntheticDev: Boolean): EarnOutcome = error("Time Bank must NOT be touched by Wave 10F!")
    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) = Unit
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgShopCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L

    private data class Harness(
        val shopStore: FakeShopStore,
        val combatStore: ShopTestCombatStore,
        val dungeonStore: ShopTestDungeonStore,
        val rpgStore: ShopTestRpgStore,
        val rpgCoordinator: RpgCoreCoordinator,
        val dungeonCoordinator: RpgDungeonCoordinator,
        val shopCoordinator: RpgShopCoordinator
    )

    private fun createHarness(enabled: Boolean, scope: CoroutineScope): Harness {
        val enabledFlow = MutableStateFlow(enabled)
        val bus = DefaultHabitatEventBus()
        val shopStore = FakeShopStore()
        val combatStore = ShopTestCombatStore()
        val dungeonStore = ShopTestDungeonStore()
        val skillStore = ShopTestSkillStore()
        val rpgStore = ShopTestRpgStore()
        val ids = AtomicInteger(0)
        val actCycle = MutableStateFlow(1 to 0)
        val rpgCoordinator = RpgCoreCoordinator(rpgStore, bus, { enabledFlow.value }, ShopTestTimeBankRepo(), { FrictionConsequencePolicy() }, { cairo }, { nowMs }, { "id_${ids.incrementAndGet()}" }, false, scope = scope)
        val dungeonCoordinator = RpgDungeonCoordinator(dungeonStore, rpgCoordinator, { actCycle.value }, bus, { enabledFlow.value }, { cairo }, { nowMs }, false, scope = scope)
        val skillCoordinator = RpgSkillTreeCoordinator(skillStore, rpgCoordinator, bus, { enabledFlow.value }, enabledFlow, { cairo }, { nowMs }, scope = scope)
        val shopCoordinator = RpgShopCoordinator(shopStore, combatStore, rpgCoordinator, dungeonCoordinator, skillCoordinator, bus, { enabledFlow.value }, enabledFlow, { cairo }, { nowMs }, autoStartListeners = false, scope = scope)
        return Harness(shopStore, combatStore, dungeonStore, rpgStore, rpgCoordinator, dungeonCoordinator, shopCoordinator)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun disabledRpgEngine_rejectsAllMutatorsAndExposesNeutralModifiers() = runTest {
        val h = createHarness(enabled = false, scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        assertTrue(h.shopCoordinator.purchaseItem("item_hp_potion", nowMs, cairo) is ShopPurchaseResult.Disabled)
        assertTrue(h.shopCoordinator.useConsumable("item_hp_potion", nowMs, cairo) is ConsumableUseResult.Disabled)
        assertTrue(h.shopCoordinator.forgeRelic("rel_amber_vial", nowMs) is RelicForgeResult.Disabled)
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_amber_vial", nowMs) is RelicEquipResult.Disabled)
        assertTrue(h.shopCoordinator.claimTreasureChest(nowMs, cairo) is ChestClaimResult.Disabled)
        assertEquals(1.0, h.shopCoordinator.effectiveRewardConfig(RpgRewardConfig()).xpMultiplier, 1e-9)
        assertFalse(h.shopCoordinator.combinedModifiers.value.revealFullMapForScout)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun purchaseShardPouchUsePotionAndChestClaim_workAtomically() = runTest {
        val h = createHarness(enabled = true, scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        // Insufficient Gold -> fails safely with 0 items granted.
        assertTrue(h.shopCoordinator.purchaseItem("item_hp_potion", nowMs, cairo) is ShopPurchaseResult.InsufficientGold)
        assertTrue(h.shopStore.currentState().inventoryByItemId.isEmpty())

        // Grant 120 Gold and drop HP by 50 so HP Potion heals cleanly.
        h.rpgCoordinator.awardCustom(RpgLedgerEntryType.TASK_COMPLETE_REWARD, 0, 120, hpDelta = -50, referenceId = "setup:1", applyMultipliers = false, nowEpochMs = nowMs, zoneId = cairo)
        withTimeout(2_000L) { h.rpgCoordinator.snapshot.first { it.goldBalance == 120 && it.currentHp == 50 } }

        // Buy HP Potion (25 Gold) -> SHOP_PURCHASE logged once.
        val buyPotion = h.shopCoordinator.purchaseItem("item_hp_potion", nowMs + 1000L, cairo)
        assertTrue(buyPotion is ShopPurchaseResult.Purchased && buyPotion.newQuantity == 1)
        assertTrue(h.rpgStore.currentState().ledgerEntries.any { it.type == RpgLedgerEntryType.SHOP_PURCHASE && it.goldDelta == -25 })

        // Use HP Potion -> restores +40 HP and decrements inventory to 0.
        val use = h.shopCoordinator.useConsumable("item_hp_potion", nowMs + 2000L, cairo) as ConsumableUseResult.Used
        assertEquals(40, use.hpRestored)
        assertEquals(0, use.remainingQuantity)

        // Buy Raw Shard Pouch (60 Gold) -> instant +3 shards.
        val buyShards = h.shopCoordinator.purchaseItem("item_shard_pouch", nowMs + 3000L, cairo) as ShopPurchaseResult.Purchased
        assertTrue(buyShards.isShardBundleCredited)
        assertEquals(3, h.shopStore.currentState().relicShardsBalance)

        // Claim Treasure Chest once, then reject duplicate.
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 9L)
        val chestNode = graph.nodes.first { it.type == DungeonNodeType.TREASURE_CHEST }
        h.dungeonStore.replaceFromBackup(
            DungeonPersistedState(
                activeGraph = graph,
                currentNodeId = chestNode.nodeId,
                pendingTrigger = PendingNodeTrigger(chestNode.nodeId, DungeonNodeType.TREASURE_CHEST, chestNode.rewardSeed, 1, 0, nowMs, false)
            )
        )
        withTimeout(2_000L) { h.dungeonCoordinator.snapshot.first { it.pendingTrigger?.nodeId == chestNode.nodeId } }

        val claimed = h.shopCoordinator.claimTreasureChest(nowMs + 4000L, cairo)
        assertTrue(claimed is ChestClaimResult.Claimed)
        assertTrue(h.rpgStore.currentState().ledgerEntries.any { it.type == RpgLedgerEntryType.CHEST_REWARD })
        assertTrue(h.dungeonStore.currentState().pendingTrigger!!.resolved)
        assertTrue(h.shopCoordinator.claimTreasureChest(nowMs + 5000L, cairo) is ChestClaimResult.AlreadyClaimed)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun combatShardWatermarkAnd3SlotEquipCap_behaveCleanly() = runTest {
        val h = createHarness(enabled = true, scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        h.combatStore.mutateAtomically { it.copy(pendingRelicShardsBanked = 20) to Unit }
        val delta1 = h.shopCoordinator.syncCombatShardsNow(nowEpochMs = nowMs)
        assertEquals(20, delta1)
        assertEquals(0, h.shopCoordinator.syncCombatShardsNow(nowEpochMs = nowMs + 1000L))

        // Forge 4 COMMON/RARE relics (cost 4+4+4+7 = 19 shards) and verify 3-slot equip cap!
        assertTrue(h.shopCoordinator.forgeRelic("rel_amber_vial", nowMs) is RelicForgeResult.ForgedNew)
        assertTrue(h.shopCoordinator.forgeRelic("rel_steady_compass", nowMs) is RelicForgeResult.ForgedNew)
        assertTrue(h.shopCoordinator.forgeRelic("rel_ironbound_signet", nowMs) is RelicForgeResult.ForgedNew)
        assertTrue(h.shopCoordinator.forgeRelic("rel_chalk_dust_compass", nowMs) is RelicForgeResult.ForgedNew)

        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_amber_vial", nowMs) is RelicEquipResult.Equipped)
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_steady_compass", nowMs) is RelicEquipResult.Equipped)
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_ironbound_signet", nowMs) is RelicEquipResult.Equipped)
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_chalk_dust_compass", nowMs) is RelicEquipResult.SlotsFull)

        // Unequip one -> equip Chalk-Dust Compass -> revealFullMapForScout flips true!
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_amber_vial", nowMs) is RelicEquipResult.Unequipped)
        assertTrue(h.shopCoordinator.toggleEquipRelic("rel_chalk_dust_compass", nowMs) is RelicEquipResult.Equipped)
        withTimeout(2_000L) {
            h.shopCoordinator.combinedModifiers.first { it.revealFullMapForScout }
        }
        val snap = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(0, snap.goldBalance)
    }
}
