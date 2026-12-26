package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreEngine
import com.habitat.companion.v3.core.domain.rpg.RpgGoldExchangeResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeRpgPreferencesStore : RpgPreferencesStore {
    private val persisted = MutableStateFlow(RpgPersistedState())
    private val synthetic = MutableStateFlow(RpgPersistedState())

    override val state: Flow<RpgPersistedState> = persisted
    override val syntheticState: StateFlow<RpgPersistedState> = synthetic.asStateFlow()

    override suspend fun currentState(): RpgPersistedState = persisted.value

    override suspend fun updateRewardConfig(config: RpgRewardConfig) {
        persisted.value = persisted.value.copy(rewardConfig = config.sanitized())
    }

    override suspend fun applyAwardAtomically(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult {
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

    override suspend fun appendEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean {
        val current = persisted.value
        if (entry.referenceId in current.seenReferenceIds) return false
        persisted.value = current.copy(
            ledgerEntries = current.ledgerEntries + entry,
            seenReferenceIds = current.seenReferenceIds + entry.referenceId
        )
        return true
    }

    override suspend fun resetRpgProgress(nowEpochMs: Long) {
        persisted.value = persisted.value.copy(
            ledgerEntries = emptyList(),
            seenReferenceIds = emptySet(),
            lastResetEpochMs = nowEpochMs
        )
    }

    override suspend fun replaceFromBackup(
        rewardConfig: RpgRewardConfig,
        ledgerEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String>,
        lastResetEpochMs: Long?
    ) {
        persisted.value = RpgPersistedState(rewardConfig, ledgerEntries.filterNot { it.isSyntheticDev }, seenReferenceIds, lastResetEpochMs)
    }

    override suspend fun applySyntheticAward(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult {
        val current = synthetic.value
        val result = builder(current)
        if (result is RpgAwardResult.Applied) {
            synthetic.value = current.copy(
                ledgerEntries = current.ledgerEntries + result.entry,
                seenReferenceIds = current.seenReferenceIds + result.entry.referenceId
            )
        }
        return result
    }

    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean {
        val current = synthetic.value
        if (entry.referenceId in current.seenReferenceIds) return false
        synthetic.value = current.copy(
            ledgerEntries = current.ledgerEntries + entry.copy(isSyntheticDev = true),
            seenReferenceIds = current.seenReferenceIds + entry.referenceId
        )
        return true
    }

    override suspend fun clearSyntheticRpgState(): Int {
        val count = synthetic.value.ledgerEntries.size
        synthetic.value = RpgPersistedState()
        return count
    }
}

private class FakeTimeBankRepository(
    var shouldReject: Boolean = false
) : TimeBankRepository {
    val entries = mutableListOf<TimeBankEntry>()
    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())

    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> = emptyFlow()
    override fun observeEntries(): Flow<List<TimeBankEntry>> = MutableStateFlow(entries.toList())
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit

    override suspend fun earn(
        type: TimeBankEntryType,
        category: TimeBankCategory,
        requestedMinutes: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        note: String,
        referenceId: String?,
        routeToDebtFirst: Boolean,
        debtPaydownMultiplier: Double,
        routeToPiggyBank: Boolean,
        isSyntheticDev: Boolean
    ): EarnOutcome {
        if (shouldReject) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = 0,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Simulated rejection"
            )
        }
        if (referenceId != null && entries.any { it.referenceId == referenceId }) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = 0,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Duplicate referenceId"
            )
        }
        val entry = TimeBankEntry(
            id = "tb_${entries.size + 1}",
            epochMs = nowEpochMs,
            localDateIso = "2026-12-25",
            type = type,
            category = category,
            deltaMinutes = requestedMinutes,
            note = note,
            referenceId = referenceId,
            isSyntheticDev = isSyntheticDev
        )
        entries += entry
        return EarnOutcome(
            creditedMinutes = requestedMinutes,
            cappedOutMinutes = 0,
            debtRepaidMinutes = 0,
            piggyDepositedMinutes = 0,
            newEntry = entry
        )
    }

    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome =
        error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome =
        error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility =
        error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry =
        error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) { entries += entry }
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgCoreCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L // 2025-12-25T11:00Z approx; deterministic fixed epoch

    private fun buildCoordinator(
        enabled: () -> Boolean,
        store: FakeRpgPreferencesStore = FakeRpgPreferencesStore(),
        tb: FakeTimeBankRepository = FakeTimeBankRepository(),
        bus: DefaultHabitatEventBus = DefaultHabitatEventBus()
    ): RpgCoreCoordinator {
        val idCounter = AtomicInteger(0)
        return RpgCoreCoordinator(
            preferencesStore = store,
            eventBus = bus,
            isRpgEnabledProvider = enabled,
            timeBankRepository = tb,
            frictionConsequencePolicyProvider = { FrictionConsequencePolicy(rpgGoldPenaltySuggested = 25) },
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            entryIdGenerator = { "id_${idCounter.incrementAndGet()}" },
            autoStartListener = false
        )
    }

    @Test
    fun disabledRpgEngine_strictlyNoOpsOnIncomingEventsAndExchange() = runTest {
        val store = FakeRpgPreferencesStore()
        val tb = FakeTimeBankRepository()
        val coordinator = buildCoordinator(enabled = { false }, store = store, tb = tb)

        assertTrue(coordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) is RpgAwardResult.SkippedDisabled)
        assertTrue(coordinator.handleEvent(HabitatEvent.AnkiStageCleared("S1", 50, nowMs)) is RpgAwardResult.SkippedDisabled)
        assertTrue(coordinator.handleEvent(HabitatEvent.WorkoutSynced("w1", 1, nowMs)) is RpgAwardResult.SkippedDisabled)
        assertTrue(coordinator.exchangeGoldForBumMinutes("ex1", nowMs, cairo) is RpgGoldExchangeResult.Disabled)

        val snap = RpgCoreEngine.computeSnapshot(store.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(0, snap.totalXp)
        assertEquals(0, snap.goldBalance)
        assertTrue(tb.entries.isEmpty())
    }

    @Test
    fun enabledRpgEngine_awardsOncePerRef_skipsFailedProof_andAppliesFrictionPenalties() = runTest {
        val store = FakeRpgPreferencesStore()
        val tb = FakeTimeBankRepository()
        val coordinator = buildCoordinator(enabled = { true }, store = store, tb = tb)

        // Task awarded once; duplicate skipped.
        assertTrue(coordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) is RpgAwardResult.Applied)
        assertTrue(coordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) is RpgAwardResult.SkippedDuplicate)

        // Failed Study Proof strictly ignored.
        assertTrue(
            coordinator.handleEvent(HabitatEvent.StudyProofEvaluated("t2", approved = false, null, 0, nowMs)) is RpgAwardResult.SkippedDisabled
        )
        // Passed Study Proof uses RpgRewardConfig (30 XP, 15 Gold), NOT placeholder payoutMinutes (5).
        val proofRes = coordinator.handleEvent(
            HabitatEvent.StudyProofEvaluated("t2", approved = true, null, 5, nowMs)
        ) as RpgAwardResult.Applied
        assertEquals(30, proofRes.entry.xpDelta)
        assertEquals(15, proofRes.entry.goldDelta)

        // Anki S1 & S2.
        assertTrue(coordinator.handleEvent(HabitatEvent.AnkiStageCleared("S1", 50, nowMs)) is RpgAwardResult.Applied)
        assertTrue(coordinator.handleEvent(HabitatEvent.AnkiStageCleared("S2", 80, nowMs)) is RpgAwardResult.Applied)

        // Workout + Gym PR + Cronometer.
        assertTrue(coordinator.handleEvent(HabitatEvent.WorkoutSynced("w1", 1, nowMs)) is RpgAwardResult.Applied)
        assertTrue(coordinator.handleEvent(HabitatEvent.GymPrLogged("w1", 1, nowMs)) is RpgAwardResult.Applied)
        assertTrue(coordinator.handleEvent(HabitatEvent.CronometerTargetReached("daily_both", 140L, nowMs)) is RpgAwardResult.Applied)

        val beforePenalty = RpgCoreEngine.computeSnapshot(store.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(20 + 30 + 35 + 25 + 40 + 25 + 20, beforePenalty.totalXp)
        assertEquals(10 + 15 + 15 + 12 + 20 + 15 + 10, beforePenalty.goldBalance)

        // FrictionGateBypassed & EmergencyOverrideUsed deduct suggested Gold (25 each).
        assertTrue(coordinator.handleEvent(HabitatEvent.FrictionGateBypassed(10L, "RAISE_CAP", nowMs)) is RpgAwardResult.Applied)
        assertTrue(coordinator.handleEvent(HabitatEvent.EmergencyOverrideUsed("SCOPE_A", "Urgent", nowMs)) is RpgAwardResult.Applied)

        val afterPenalty = RpgCoreEngine.computeSnapshot(store.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(beforePenalty.goldBalance - 50, afterPenalty.goldBalance)
        assertEquals(2, afterPenalty.lifetimePenaltiesCount)
    }

    @Test
    fun atomicGoldExchange_preventsDoubleSpendAndProtectsAgainstTimeBankRejection() = runTest {
        val store = FakeRpgPreferencesStore()
        val tb = FakeTimeBankRepository(shouldReject = true)
        val coordinator = buildCoordinator(enabled = { true }, store = store, tb = tb)

        // Earn 40 Gold via workout + workout2.
        coordinator.handleEvent(HabitatEvent.WorkoutSynced("w1", 0, nowMs))
        coordinator.handleEvent(HabitatEvent.WorkoutSynced("w2", 0, nowMs))

        // Rejection MUST NOT debit Gold.
        val rejected = coordinator.exchangeGoldForBumMinutes("req_fail", nowMs, cairo)
        assertTrue(rejected is RpgGoldExchangeResult.TimeBankRejected)
        assertEquals(40, RpgCoreEngine.computeSnapshot(store.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25").goldBalance)

        // Allow Time Bank credit, fire concurrent duplicate requestIds -> exactly one succeeds.
        tb.shouldReject = false
        val results = listOf(
            async { coordinator.exchangeGoldForBumMinutes("req_once", nowMs, cairo) },
            async { coordinator.exchangeGoldForBumMinutes("req_once", nowMs, cairo) }
        ).awaitAll()

        assertEquals(1, results.count { it is RpgGoldExchangeResult.Exchanged })
        assertEquals(1, results.count { it is RpgGoldExchangeResult.TimeBankRejected })
        assertEquals(1, tb.entries.size)
        assertEquals("rpg:gold_exchange:req_once", tb.entries.single().referenceId)
        assertEquals(10, tb.entries.single().deltaMinutes)
        assertEquals(10, RpgCoreEngine.computeSnapshot(store.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25").goldBalance)

        // Reset wipes ONLY RPG state, never Time Bank.
        coordinator.resetRpgProgress(nowMs + 10_000L)
        assertTrue(store.currentState().ledgerEntries.isEmpty())
        assertEquals(1, tb.entries.size)
    }
}
