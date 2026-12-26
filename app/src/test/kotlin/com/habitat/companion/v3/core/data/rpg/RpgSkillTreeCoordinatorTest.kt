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
import com.habitat.companion.v3.core.domain.rpg.skills.SkillRespecResult
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import com.habitat.companion.v3.core.domain.rpg.skills.SkillUnlockResult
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeSkillTreePreferencesStore : SkillTreePreferencesStore {
    private val persisted = MutableStateFlow(SkillTreePersistedState())
    private val synthetic = MutableStateFlow(SkillTreePersistedState())
    override val state: Flow<SkillTreePersistedState> = persisted
    override val syntheticState: StateFlow<SkillTreePersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): SkillTreePersistedState = persisted.value
    override suspend fun updateConfig(config: SkillTreeConfig) {
        persisted.value = persisted.value.copy(config = config.sanitized())
    }
    override suspend fun <T> mutateAtomically(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T {
        val (next, out) = transform(persisted.value)
        persisted.value = next
        return out
    }
    override suspend fun resetSkillTreeProgress() {
        persisted.value = SkillTreePersistedState(config = persisted.value.config)
    }
    override suspend fun replaceFromBackup(restored: SkillTreePersistedState) {
        persisted.value = restored
    }
    override suspend fun <T> mutateSynthetic(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T {
        val (next, out) = transform(synthetic.value)
        synthetic.value = next
        return out
    }
    override suspend fun clearSyntheticSkillTreeState(): Int {
        synthetic.value = SkillTreePersistedState()
        return 1
    }
}

private class SkillTestRpgStore : RpgPreferencesStore {
    private val persisted = MutableStateFlow(RpgPersistedState())
    private val synthetic = MutableStateFlow(RpgPersistedState())
    override val state: Flow<RpgPersistedState> = persisted
    override val syntheticState: StateFlow<RpgPersistedState> = synthetic.asStateFlow()
    override suspend fun currentState(): RpgPersistedState = persisted.value
    override suspend fun updateRewardConfig(config: RpgRewardConfig) {
        persisted.value = persisted.value.copy(rewardConfig = config.sanitized())
    }
    override suspend fun applyAwardAtomically(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult {
        val cur = persisted.value
        val res = builder(cur)
        if (res is RpgAwardResult.Applied && !res.entry.isSyntheticDev) {
            persisted.value = cur.copy(
                ledgerEntries = cur.ledgerEntries + res.entry,
                seenReferenceIds = cur.seenReferenceIds + res.entry.referenceId
            )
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

private class SkillTestTimeBankRepo : TimeBankRepository {
    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> = emptyFlow()
    override fun observeEntries(): Flow<List<TimeBankEntry>> = MutableStateFlow(emptyList())
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit
    override suspend fun earn(type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?, routeToDebtFirst: Boolean, debtPaydownMultiplier: Double, routeToPiggyBank: Boolean, isSyntheticDev: Boolean): EarnOutcome = error("Time Bank must NOT be touched by Wave 10E!")
    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) = Unit
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgSkillTreeCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L

    private data class Harness(
        val enabledFlow: MutableStateFlow<Boolean>,
        val bus: DefaultHabitatEventBus,
        val skillStore: FakeSkillTreePreferencesStore,
        val rpgStore: SkillTestRpgStore,
        val rpgCoordinator: RpgCoreCoordinator,
        val skillCoordinator: RpgSkillTreeCoordinator
    )

    private fun createHarness(enabled: Boolean, scope: CoroutineScope): Harness {
        val enabledFlow = MutableStateFlow(enabled)
        val bus = DefaultHabitatEventBus()
        val skillStore = FakeSkillTreePreferencesStore()
        val rpgStore = SkillTestRpgStore()
        val ids = AtomicInteger(0)
        val rpgCoordinator = RpgCoreCoordinator(
            preferencesStore = rpgStore,
            eventBus = bus,
            isRpgEnabledProvider = { enabledFlow.value },
            timeBankRepository = SkillTestTimeBankRepo(),
            frictionConsequencePolicyProvider = { FrictionConsequencePolicy() },
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            entryIdGenerator = { "id_${ids.incrementAndGet()}" },
            autoStartListener = false,
            scope = scope
        )
        val skillCoordinator = RpgSkillTreeCoordinator(
            preferencesStore = skillStore,
            rpgCoreCoordinator = rpgCoordinator,
            eventBus = bus,
            isRpgEnabledProvider = { enabledFlow.value },
            isRpgEnabledFlow = enabledFlow,
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            scope = scope
        )
        return Harness(enabledFlow, bus, skillStore, rpgStore, rpgCoordinator, skillCoordinator)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun disabledRpgEngine_rejectsUnlocksAndRespecs_andExposesNeutralModifiers() = runTest {
        val h = createHarness(enabled = false, scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        assertTrue(h.skillCoordinator.unlockNode("focus_t1_anchor", nowMs) is SkillUnlockResult.Disabled)
        assertTrue(h.skillCoordinator.respec(nowMs, cairo) is SkillRespecResult.Disabled)
        assertEquals(1.0, h.skillCoordinator.effectiveRewardConfig(RpgRewardConfig()).xpMultiplier, 1e-9)
        assertFalse(h.skillCoordinator.shouldRevealFullMapForScout())
        assertTrue(h.skillStore.currentState().unlockedNodeIds.isEmpty())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun unlocksFullBranchWithEvents_thenRespecValidatesGoldAndDebitsAtomically() = runTest {
        val h = createHarness(enabled = true, scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        val events = mutableListOf<HabitatEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            h.bus.events.collect { events += it }
        }

        // Grant enough XP to reach Level 7+ (6 SP) and 40 Gold (below 50 Gold respec fee!).
        h.rpgCoordinator.awardCustom(
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            baseXp = 2_000,
            baseGold = 40,
            referenceId = "setup:xp_gold",
            applyMultipliers = false,
            nowEpochMs = nowMs,
            zoneId = cairo
        )
        withTimeout(2_000L) {
            h.rpgCoordinator.snapshot.first { it.level >= 7 && it.goldBalance == 40 }
        }

        // Unlock full FOCUS_STUDY branch (1 + 1 + 1 + 1 + 2 = 6 SP).
        val path = listOf(
            "focus_t1_anchor",
            "focus_t2_deep_block",
            "focus_t2_proof_rigor",
            "focus_t3_flow_cadence",
            "focus_t4_iron_monk"
        )
        path.forEachIndexed { idx, nodeId ->
            val res = h.skillCoordinator.unlockNode(nodeId, nowMs + idx * 1000L)
            assertTrue("Expected $nodeId to unlock, got $res", res is SkillUnlockResult.Unlocked)
        }
        withTimeout(2_000L) {
            h.skillCoordinator.snapshot.first { it.unlockedNodeIds.size == 5 }
        }
        assertTrue(h.skillCoordinator.effectiveRewardConfig(RpgRewardConfig()).xpMultiplier > 1.30)

        // Insufficient Gold (40 < 50) -> respec fails cleanly without clearing skills!
        val failedRespec = h.skillCoordinator.respec(nowMs + 10_000L, cairo)
        assertTrue(failedRespec is SkillRespecResult.InsufficientGold)
        assertEquals(5, h.skillStore.currentState().unlockedNodeIds.size)

        // Grant +20 Gold -> balance 60 -> respec debits exactly 50 Gold and refunds all 6 SP.
        h.rpgCoordinator.awardCustom(
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            baseXp = 0,
            baseGold = 20,
            referenceId = "setup:gold_topup",
            applyMultipliers = false,
            nowEpochMs = nowMs + 11_000L,
            zoneId = cairo
        )
        withTimeout(2_000L) {
            h.rpgCoordinator.snapshot.first { it.goldBalance == 60 }
        }

        val okRespec = h.skillCoordinator.respec(nowMs + 12_000L, cairo)
        assertTrue(okRespec is SkillRespecResult.Respecced)
        val respecced = okRespec as SkillRespecResult.Respecced
        assertEquals(6, respecced.refundedPoints)
        assertEquals(50, respecced.goldSpent)
        assertEquals(1, respecced.newSnapshot.respecCount)
        assertTrue(h.skillStore.currentState().unlockedNodeIds.isEmpty())

        val afterSnap = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(10, afterSnap.goldBalance)
        assertTrue(h.rpgStore.currentState().ledgerEntries.any { it.type == RpgLedgerEntryType.SKILL_RESPEC && it.goldDelta == -50 })

        assertTrue(events.any { it is HabitatEvent.SkillNodeUnlocked && it.nodeId == "focus_t4_iron_monk" })
        assertTrue(events.any { it is HabitatEvent.SkillTreeRespecced && it.refundedPoints == 6 && it.goldSpent == 50 })
        collectJob.cancel()
    }
}
