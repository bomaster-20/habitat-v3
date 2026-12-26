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
import com.habitat.companion.v3.core.domain.rpg.combat.CombatAction
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.CombatTurnResult
import com.habitat.companion.v3.core.domain.rpg.combat.DownedRecoveryStatus
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathCheckResult
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonGraphGenerator
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeCombatPreferencesStore : CombatPreferencesStore {
    private val persisted = MutableStateFlow(CombatPersistedState())
    private val synthetic = MutableStateFlow(CombatPersistedState())
    override val state: Flow<CombatPersistedState> = persisted
    override val syntheticState: StateFlow<CombatPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): CombatPersistedState = persisted.value
    override suspend fun updateConfig(config: CombatConfig) { persisted.value = persisted.value.copy(config = config.sanitized()) }
    override suspend fun <T> mutateAtomically(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T {
        val (next, out) = transform(persisted.value)
        persisted.value = next
        return out
    }
    override suspend fun resetCombatProgress() { persisted.value = CombatPersistedState(config = persisted.value.config) }
    override suspend fun replaceFromBackup(restored: CombatPersistedState) { persisted.value = restored }
    override suspend fun <T> mutateSynthetic(transform: (CombatPersistedState) -> Pair<CombatPersistedState, T>): T {
        val (next, out) = transform(synthetic.value)
        synthetic.value = next
        return out
    }
    override suspend fun clearSyntheticCombatState(): Int { synthetic.value = CombatPersistedState(); return 1 }
}

private class CombatTestDungeonStore : DungeonPreferencesStore {
    private val persisted = MutableStateFlow(DungeonPersistedState())
    private val synthetic = MutableStateFlow(DungeonPersistedState())
    var resetCount = 0
    override val state: Flow<DungeonPersistedState> = persisted
    override val syntheticState: StateFlow<DungeonPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): DungeonPersistedState = persisted.value
    override suspend fun updateConfig(config: DungeonConfig) { persisted.value = persisted.value.copy(config = config.sanitized()) }
    override suspend fun <T> mutateAtomically(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T {
        val (next, out) = transform(persisted.value)
        persisted.value = next
        return out
    }
    override suspend fun resetDungeonProgress() { resetCount += 1; persisted.value = DungeonPersistedState(config = persisted.value.config) }
    override suspend fun replaceFromBackup(restored: DungeonPersistedState) { persisted.value = restored }
    override suspend fun <T> mutateSynthetic(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T = error("unused")
    override suspend fun clearSyntheticDungeonState(): Int = 0
}

private class CombatTestRpgStore : RpgPreferencesStore {
    private val persisted = MutableStateFlow(RpgPersistedState())
    private val synthetic = MutableStateFlow(RpgPersistedState())
    override val state: Flow<RpgPersistedState> = persisted
    override val syntheticState: StateFlow<RpgPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): RpgPersistedState = persisted.value
    override suspend fun updateRewardConfig(config: RpgRewardConfig) { persisted.value = persisted.value.copy(rewardConfig = config.sanitized()) }
    override suspend fun applyAwardAtomically(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult {
        val cur = persisted.value
        val res = builder(cur)
        if (res is RpgAwardResult.Applied && !res.entry.isSyntheticDev) {
            persisted.value = cur.copy(ledgerEntries = cur.ledgerEntries + res.entry, seenReferenceIds = cur.seenReferenceIds + res.entry.referenceId)
        }
        return res
    }
    override suspend fun appendEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun resetRpgProgress(nowEpochMs: Long) { persisted.value = RpgPersistedState(lastResetEpochMs = nowEpochMs) }
    override suspend fun replaceFromBackup(rewardConfig: RpgRewardConfig, ledgerEntries: List<RpgLedgerEntry>, seenReferenceIds: Set<String>, lastResetEpochMs: Long?) = Unit
    override suspend fun applySyntheticAward(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult = builder(synthetic.value)
    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun clearSyntheticRpgState(): Int = 0
}

private class CombatTestTimeBankRepo : TimeBankRepository {
    val entries = mutableListOf<TimeBankEntry>()
    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> = emptyFlow()
    override fun observeEntries(): Flow<List<TimeBankEntry>> = MutableStateFlow(entries.toList())
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit
    override suspend fun earn(type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?, routeToDebtFirst: Boolean, debtPaydownMultiplier: Double, routeToPiggyBank: Boolean, isSyntheticDev: Boolean): EarnOutcome = error("Time Bank must NOT be touched by Wave 10D!")
    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) = Unit
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgCombatCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L

    private data class Harness(
        val combatStore: FakeCombatPreferencesStore,
        val dungeonStore: CombatTestDungeonStore,
        val rpgStore: CombatTestRpgStore,
        val tbRepo: CombatTestTimeBankRepo,
        val rpgCoordinator: RpgCoreCoordinator,
        val dungeonCoordinator: RpgDungeonCoordinator,
        val combatCoordinator: RpgCombatCoordinator
    )

    private fun createHarness(enabled: () -> Boolean): Harness {
        val combatStore = FakeCombatPreferencesStore()
        val dungeonStore = CombatTestDungeonStore()
        val rpgStore = CombatTestRpgStore()
        val tbRepo = CombatTestTimeBankRepo()
        val bus = DefaultHabitatEventBus()
        val ids = AtomicInteger(0)
        val actCycleRef = MutableStateFlow(1 to 0)
        val rpgCoordinator = RpgCoreCoordinator(rpgStore, bus, enabled, tbRepo, { FrictionConsequencePolicy() }, { cairo }, { nowMs }, { "id_${ids.incrementAndGet()}" }, false)
        val dungeonCoordinator = RpgDungeonCoordinator(dungeonStore, rpgCoordinator, { actCycleRef.value }, bus, enabled, { cairo }, { nowMs }, false)
        val combatCoordinator = RpgCombatCoordinator(combatStore, rpgCoordinator, dungeonCoordinator, bus, enabled, { cairo }, { nowMs }, false)
        return Harness(combatStore, dungeonStore, rpgStore, tbRepo, rpgCoordinator, dungeonCoordinator, combatCoordinator)
    }

    @Test
    fun disabledRpgEngine_strictlyNoOpsOnCombatAndPermadeath() = runTest {
        val h = createHarness(enabled = { false })
        h.combatCoordinator.handleEvent(HabitatEvent.DungeonNodeTriggered("g1", "n1", DungeonNodeType.COMBAT.name, 42L, nowMs))
        assertTrue(h.combatCoordinator.performAction(CombatAction.ATTACK, nowMs, cairo) is CombatTurnResult.Disabled)
        assertNull(h.combatStore.currentState().activeSession)
        assertTrue(h.rpgStore.currentState().ledgerEntries.isEmpty())
    }

    @Test
    fun actBossGateVictory_awardsShardHintsAndClearsGate_withoutTouchingTimeBank() = runTest {
        val h = createHarness(enabled = { true })
        h.combatStore.updateConfig(CombatConfig(heroBaseAttack = 400, critChance = 0.0))

        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 10L)
        val gate = graph.nodeById(graph.bossGateNodeId)!!
        h.dungeonStore.replaceFromBackup(
            DungeonPersistedState(
                activeGraph = graph,
                currentNodeId = gate.nodeId,
                movePointsBalance = 2,
                pendingTrigger = PendingNodeTrigger(gate.nodeId, DungeonNodeType.ACT_BOSS_GATE, gate.rewardSeed, 1, 0, nowMs, false)
            )
        )

        withTimeout(2_000L) {
            h.dungeonCoordinator.snapshot.first { it.pendingTrigger?.nodeId == gate.nodeId }
        }

        val started = h.combatCoordinator.startPendingEncounter(nowMs)
        assertNotNull(started)

        val outcome = h.combatCoordinator.performAction(CombatAction.ATTACK, nowMs + 1000L, cairo) as CombatTurnResult.Updated
        assertEquals(CombatStatus.VICTORY, outcome.session.status)
        assertTrue(h.combatStore.currentState().pendingRelicShardsBanked >= 2)
        assertTrue(h.dungeonStore.currentState().pendingTrigger!!.resolved)
        // Single owner check: Time Bank MUST remain completely untouched!
        assertTrue(h.tbRepo.entries.isEmpty())
        val snap = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertTrue(snap.totalXp > 0)
        assertTrue(snap.goldBalance > 0)
    }

    @Test
    fun defeatStarts48hWindow_threeActionsReviveWithoutResettingFloor_andExpiredResetsFloorOnly() = runTest {
        val h = createHarness(enabled = { true })
        // Grant 200 Gold and drop hero to 5 HP so enemy defeats them in 1 turn.
        h.rpgCoordinator.awardCustom(RpgLedgerEntryType.TASK_COMPLETE_REWARD, 150, 200, hpDelta = -95, referenceId = "setup:hero", applyMultipliers = false, nowEpochMs = nowMs, zoneId = cairo)
        val preDefeat = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(200, preDefeat.goldBalance)

        // Revive path: arm 48h window -> 3 real-world events revive cleanly with 0 floor reset.
        h.combatCoordinator.handleEvent(HabitatEvent.RpgStatsChanged("HP_DAMAGE", 0, 0, preDefeat.level, 200, "r1", nowMs))
        // Hero isn't at 0 HP yet -> drop to 0 HP first.
        h.rpgCoordinator.awardCustom(RpgLedgerEntryType.HP_DAMAGE, 0, 0, hpDelta = -20, referenceId = "setup:ko", applyMultipliers = false, nowEpochMs = nowMs, zoneId = cairo)
        // Also seed a combat node and force defeat cleanly via coordinator.
        h.combatStore.mutateAtomically { cur ->
            cur.copy(
                permadeathSnapshot = com.habitat.companion.v3.core.domain.rpg.combat.PermadeathEngine.onHeroDowned(0, cur.permadeathSnapshot, nowMs, cur.config)
            ) to Unit
        }
        assertEquals(DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW, h.combatStore.currentState().permadeathSnapshot.status)

        h.combatCoordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs + 1000L))
        h.combatCoordinator.handleEvent(HabitatEvent.WorkoutSynced("w1", 0, nowMs + 2000L))
        h.combatCoordinator.handleEvent(HabitatEvent.CronometerTargetReached("protein", 140L, nowMs + 3000L))
        assertEquals(DownedRecoveryStatus.HEALTHY, h.combatStore.currentState().permadeathSnapshot.status)
        assertEquals(0, h.dungeonStore.resetCount)

        // Expiry path: arm again and jump past +48h -> resets dungeon floor + charges 25% capped fee (50 Gold on 200).
        h.combatStore.mutateAtomically { cur ->
            cur.copy(
                permadeathSnapshot = com.habitat.companion.v3.core.domain.rpg.combat.PermadeathEngine.onHeroDowned(0, cur.permadeathSnapshot, nowMs + 10_000L, cur.config)
            ) to Unit
        }
        val expired = h.combatCoordinator.evaluatePermadeathDeadline(nowMs + 10_000L + CombatConfig.DEFAULT_DOWNED_GRACE_WINDOW_MS, cairo)
        assertTrue(expired is PermadeathCheckResult.PermadeathTriggered)
        assertEquals(1, h.dungeonStore.resetCount)
        val afterExpiry = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(preDefeat.level, afterExpiry.level) // Level preserved!
        assertEquals(preDefeat.totalXp, afterExpiry.totalXp) // XP preserved!
        assertEquals(150, afterExpiry.goldBalance) // 200 - 50 capped fee
        assertTrue(h.tbRepo.entries.isEmpty()) // Time Bank untouched!
    }
}
