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
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonGraphGenerator
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveResult
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonRoomHookOutcome
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonStaminaGrantResult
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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeDungeonPreferencesStore : DungeonPreferencesStore {
    private val persisted = MutableStateFlow(DungeonPersistedState())
    private val synthetic = MutableStateFlow(DungeonPersistedState())

    override val state: Flow<DungeonPersistedState> = persisted
    override val syntheticState: StateFlow<DungeonPersistedState> = synthetic.asStateFlow()

    override suspend fun currentState(): DungeonPersistedState = persisted.value

    override suspend fun updateConfig(config: DungeonConfig) {
        persisted.value = persisted.value.copy(config = config.sanitized())
    }

    override suspend fun <T> mutateAtomically(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T {
        val (next, output) = transform(persisted.value)
        persisted.value = next.copy(
            moveHistory = next.moveHistory.takeLast(DungeonPreferencesStore.MAX_MOVE_HISTORY)
        )
        return output
    }

    override suspend fun resetDungeonProgress() {
        persisted.value = DungeonPersistedState(config = persisted.value.config)
    }

    override suspend fun replaceFromBackup(restored: DungeonPersistedState) {
        persisted.value = restored
    }

    override suspend fun <T> mutateSynthetic(transform: (DungeonPersistedState) -> Pair<DungeonPersistedState, T>): T {
        val (next, output) = transform(synthetic.value)
        synthetic.value = next
        return output
    }

    override suspend fun clearSyntheticDungeonState(): Int {
        synthetic.value = DungeonPersistedState()
        return 1
    }
}

private class DungeonTestRpgStore : RpgPreferencesStore {
    private val persisted = MutableStateFlow(RpgPersistedState())
    private val synthetic = MutableStateFlow(RpgPersistedState())

    override val state: Flow<RpgPersistedState> = persisted
    override val syntheticState: StateFlow<RpgPersistedState> = synthetic.asStateFlow()

    override suspend fun currentState(): RpgPersistedState = persisted.value
    override suspend fun updateRewardConfig(config: RpgRewardConfig) {
        persisted.value = persisted.value.copy(rewardConfig = config.sanitized())
    }

    override suspend fun applyAwardAtomically(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult {
        val current = persisted.value
        val result = builder(current)
        if (result is RpgAwardResult.Applied && !result.entry.isSyntheticDev) {
            persisted.value = current.copy(
                ledgerEntries = current.ledgerEntries + result.entry,
                seenReferenceIds = current.seenReferenceIds + result.entry.referenceId
            )
        }
        return result
    }

    override suspend fun appendEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun resetRpgProgress(nowEpochMs: Long) { persisted.value = RpgPersistedState(lastResetEpochMs = nowEpochMs) }
    override suspend fun replaceFromBackup(rewardConfig: RpgRewardConfig, ledgerEntries: List<RpgLedgerEntry>, seenReferenceIds: Set<String>, lastResetEpochMs: Long?) = Unit
    override suspend fun applySyntheticAward(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult = builder(synthetic.value)
    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false
    override suspend fun clearSyntheticRpgState(): Int = 0
}

private class DungeonTestTimeBankRepo : TimeBankRepository {
    val entries = mutableListOf<TimeBankEntry>()
    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> = emptyFlow()
    override fun observeEntries(): Flow<List<TimeBankEntry>> = MutableStateFlow(entries.toList())
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit
    override suspend fun earn(type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?, routeToDebtFirst: Boolean, debtPaydownMultiplier: Double, routeToPiggyBank: Boolean, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) = Unit
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgDungeonCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L

    private class Harness(
        val store: FakeDungeonPreferencesStore,
        val rpgStore: DungeonTestRpgStore,
        val tbRepo: DungeonTestTimeBankRepo,
        val rpgCoordinator: RpgCoreCoordinator,
        val dungeonCoordinator: RpgDungeonCoordinator,
        val actCycle: MutableStateFlow<Pair<Int, Int>>
    )

    private fun createHarness(enabled: () -> Boolean): Harness {
        val store = FakeDungeonPreferencesStore()
        val rpgStore = DungeonTestRpgStore()
        val tbRepo = DungeonTestTimeBankRepo()
        val bus = DefaultHabitatEventBus()
        val ids = AtomicInteger(0)
        val actCycleRef = MutableStateFlow(1 to 0)
        val rpgCoordinator = RpgCoreCoordinator(
            preferencesStore = rpgStore,
            eventBus = bus,
            isRpgEnabledProvider = enabled,
            timeBankRepository = tbRepo,
            frictionConsequencePolicyProvider = { FrictionConsequencePolicy() },
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            entryIdGenerator = { "rpg_${ids.incrementAndGet()}" },
            autoStartListener = false
        )
        val dungeonCoordinator = RpgDungeonCoordinator(
            preferencesStore = store,
            rpgCoreCoordinator = rpgCoordinator,
            bossActCycleProvider = { actCycleRef.value },
            eventBus = bus,
            isRpgEnabledProvider = enabled,
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            autoStartListener = false
        )
        return Harness(store, rpgStore, tbRepo, rpgCoordinator, dungeonCoordinator, actCycleRef)
    }

    @Test
    fun disabledRpgEngine_strictlyNoOpsOnEventsAndMoves() = runTest {
        val h = createHarness(enabled = { false })

        assertTrue(h.dungeonCoordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) is DungeonStaminaGrantResult.SkippedDisabled)
        assertTrue(h.dungeonCoordinator.moveTo("any_node", nowMs) is DungeonMoveResult.Disabled)
        assertTrue(h.dungeonCoordinator.resolveShrineRest(nowMs, cairo) is DungeonRoomHookOutcome.Disabled)
        assertEquals(null, h.store.currentState().activeGraph)
        assertEquals(0, h.store.currentState().movePointsBalance)
    }

    @Test
    fun enabledRpgEngine_awardsMovePointsIdempotently_andSkipsFailedProof() = runTest {
        val h = createHarness(enabled = { true })
        h.dungeonCoordinator.ensureFloorInitialized()
        assertEquals(2, h.store.currentState().movePointsBalance) // starter stamina

        val t1 = h.dungeonCoordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) as DungeonStaminaGrantResult.Granted
        assertEquals(1, t1.addedPoints)
        assertEquals(3, t1.newBalance)

        // Duplicate task ignored.
        val dup = h.dungeonCoordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs))
        assertTrue(dup is DungeonStaminaGrantResult.SkippedDuplicate)

        // Failed Study Proof awards 0.
        val failProof = h.dungeonCoordinator.handleEvent(HabitatEvent.StudyProofEvaluated("t2", approved = false, null, 0, nowMs))
        assertTrue(failProof is DungeonStaminaGrantResult.SkippedDisabled)

        // Passed Study Proof awards +2.
        val passProof = h.dungeonCoordinator.handleEvent(HabitatEvent.StudyProofEvaluated("t2", approved = true, null, 5, nowMs)) as DungeonStaminaGrantResult.Granted
        assertEquals(2, passProof.addedPoints)
        assertEquals(5, passProof.newBalance)

        // Zero Time Bank side effects.
        assertTrue(h.tbRepo.entries.isEmpty())
    }

    @Test
    fun shrineRestHealsOnce_andTrapHazardDealsNonLethalStingOnce() = runTest {
        val h = createHarness(enabled = { true })
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 999L)
        val shrine = graph.nodes.first { it.type == DungeonNodeType.SHRINE_REST }
        val trap = graph.nodes.first { it.type == DungeonNodeType.TRAP_HAZARD }

        // Deal 40 HP damage first so shrine heal visibly restores HP.
        h.rpgCoordinator.awardCustom(RpgLedgerEntryType.HP_DAMAGE, 0, 0, hpDelta = -40, referenceId = "setup:dmg", applyMultipliers = false, nowEpochMs = nowMs, zoneId = cairo)
        val beforeShrine = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(60, beforeShrine.currentHp)

        // Place pending SHRINE_REST trigger.
        h.store.replaceFromBackup(
            DungeonPersistedState(
                activeGraph = graph,
                currentNodeId = shrine.nodeId,
                movePointsBalance = 4,
                pendingTrigger = PendingNodeTrigger(shrine.nodeId, DungeonNodeType.SHRINE_REST, shrine.rewardSeed, 1, 0, nowMs, resolved = false)
            )
        )
        val shrineOut = h.dungeonCoordinator.resolveShrineRest(nowMs, cairo)
        assertTrue(shrineOut is DungeonRoomHookOutcome.Applied)
        assertEquals(25, (shrineOut as DungeonRoomHookOutcome.Applied).deltaHp)
        assertTrue(h.store.currentState().pendingTrigger!!.resolved)

        // Second call skipped cleanly.
        assertTrue(h.dungeonCoordinator.resolveShrineRest(nowMs, cairo) is DungeonRoomHookOutcome.Skipped)

        // Place pending TRAP_HAZARD trigger.
        h.store.replaceFromBackup(
            DungeonPersistedState(
                activeGraph = graph,
                currentNodeId = trap.nodeId,
                movePointsBalance = 4,
                pendingTrigger = PendingNodeTrigger(trap.nodeId, DungeonNodeType.TRAP_HAZARD, trap.rewardSeed, 1, 0, nowMs, resolved = false)
            )
        )
        val trapOut = h.dungeonCoordinator.resolveTrapHazard(nowMs, cairo)
        assertTrue(trapOut is DungeonRoomHookOutcome.Applied)
        assertEquals(-10, (trapOut as DungeonRoomHookOutcome.Applied).deltaHp)
        assertTrue(h.store.currentState().pendingTrigger!!.resolved)
    }

    @Test
    fun bossDefeated_preservesMidActPosition_andAdvancesOnlyWhenActChanges() = runTest {
        val h = createHarness(enabled = { true })
        val startGraph = h.dungeonCoordinator.ensureFloorInitialized()!!
        val firstStep = startGraph.nodeById(startGraph.startNodeId)!!.nextNodeIds.first()
        h.dungeonCoordinator.moveTo(firstStep, nowMs)
        val midActNodeId = h.store.currentState().currentNodeId

        // Weekly boss defeated within Act 1 -> floor and position MUST stay intact.
        h.dungeonCoordinator.handleEvent(HabitatEvent.BossDefeated("w1", "Cinder Scribe", emptySet(), nowMs))
        assertEquals(startGraph.graphId, h.store.currentState().activeGraph!!.graphId)
        assertEquals(midActNodeId, h.store.currentState().currentNodeId)

        // Act finale defeated -> boss coordinator advances to Act 2 -> dungeon generates Act 2 floor!
        h.actCycle.value = 2 to 0
        h.dungeonCoordinator.handleEvent(HabitatEvent.BossDefeated("w13", "The Inertia Colossus", emptySet(), nowMs + 1_000L))
        val newGraph = h.store.currentState().activeGraph!!
        assertNotEquals(startGraph.graphId, newGraph.graphId)
        assertEquals(2, newGraph.actIndex)
        assertEquals(newGraph.startNodeId, h.store.currentState().currentNodeId)
        assertTrue("act1_c0" in h.store.currentState().completedFloorKeys)
        assertFalse(h.store.currentState().movePointsBalance == 0)
    }
}
