package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.friction.FrictionSeverity
import com.habitat.companion.v3.core.domain.friction.RuleBreakRecord
import com.habitat.companion.v3.core.domain.rpg.BossDamageOutcome
import com.habitat.companion.v3.core.domain.rpg.BossDamageSource
import com.habitat.companion.v3.core.domain.rpg.BossDeleteResult
import com.habitat.companion.v3.core.domain.rpg.BossEngine
import com.habitat.companion.v3.core.domain.rpg.BossRetaliationOutcome
import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreEngine
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

private class FakeBossPreferencesStore : BossPreferencesStore {
    private val persisted = MutableStateFlow(BossPersistedState())
    private val synthetic = MutableStateFlow(BossPersistedState())

    override val state: Flow<BossPersistedState> = persisted
    override val syntheticState: StateFlow<BossPersistedState> = synthetic.asStateFlow()

    override suspend fun currentState(): BossPersistedState = persisted.value

    override suspend fun updateConfig(config: com.habitat.companion.v3.core.domain.rpg.BossConfig) {
        persisted.value = persisted.value.copy(config = config.sanitized())
    }

    override suspend fun <T> mutateAtomically(transform: (BossPersistedState) -> Pair<BossPersistedState, T>): T {
        val (next, result) = transform(persisted.value)
        persisted.value = next.copy(
            recentDamageLog = next.recentDamageLog.takeLast(BossPreferencesStore.MAX_RECENT_DAMAGE_LOG),
            seenDamageRefs = next.seenDamageRefs.toList().takeLast(BossPreferencesStore.MAX_SEEN_DAMAGE_REFS).toSet()
        )
        return result
    }

    override suspend fun resetBossProgress(nowEpochMs: Long) {
        val current = persisted.value
        val fresh = BossEngine.initializeRoster(current.effectivePack(), nowEpochMs, 0, current.config)
        persisted.value = current.copy(
            activeBossState = fresh,
            defeatedBossIds = emptySet(),
            prestigeCycle = 0,
            lastRetaliationDateIso = null,
            recentDamageLog = emptyList(),
            seenDamageRefs = emptySet()
        )
    }

    override suspend fun replaceFromBackup(restored: BossPersistedState) {
        persisted.value = restored
    }

    override suspend fun <T> mutateSynthetic(transform: (BossPersistedState) -> Pair<BossPersistedState, T>): T {
        val (next, result) = transform(synthetic.value)
        synthetic.value = next
        return result
    }

    override suspend fun clearSyntheticBossState(): Int {
        val count = synthetic.value.recentDamageLog.size
        synthetic.value = BossPersistedState()
        return count
    }
}

private class BossTestRpgStore : RpgPreferencesStore {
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
        persisted.value = RpgPersistedState(lastResetEpochMs = nowEpochMs)
    }

    override suspend fun replaceFromBackup(
        rewardConfig: RpgRewardConfig,
        ledgerEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String>,
        lastResetEpochMs: Long?
    ) {
        persisted.value = RpgPersistedState(rewardConfig, ledgerEntries, seenReferenceIds, lastResetEpochMs)
    }

    override suspend fun applySyntheticAward(localDateIso: String, builder: (RpgPersistedState) -> RpgAwardResult): RpgAwardResult =
        builder(synthetic.value)

    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = false

    override suspend fun clearSyntheticRpgState(): Int = 0
}

private class BossTestTimeBankRepository : TimeBankRepository {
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
        if (referenceId != null && entries.any { it.referenceId == referenceId }) {
            return EarnOutcome(0, 0, 0, 0, null, "Duplicate referenceId")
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
        return EarnOutcome(requestedMinutes, 0, 0, 0, entry)
    }

    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) { entries += entry }
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgBossCoordinatorTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val nowMs = 1_766_660_400_000L

    private data class Harness(
        val bossStore: FakeBossPreferencesStore,
        val rpgStore: BossTestRpgStore,
        val tbRepo: BossTestTimeBankRepository,
        val bossCoordinator: RpgBossCoordinator,
        val rpgCoordinator: RpgCoreCoordinator
    )

    private fun createHarness(enabled: () -> Boolean): Harness {
        val bossStore = FakeBossPreferencesStore()
        val rpgStore = BossTestRpgStore()
        val tbRepo = BossTestTimeBankRepository()
        val bus = DefaultHabitatEventBus()
        val ids = AtomicInteger(0)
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
        val bossCoordinator = RpgBossCoordinator(
            preferencesStore = bossStore,
            rpgCoreCoordinator = rpgCoordinator,
            timeBankRepository = tbRepo,
            eventBus = bus,
            isRpgEnabledProvider = enabled,
            frictionRepository = null,
            zoneIdProvider = { cairo },
            nowEpochMsProvider = { nowMs },
            autoStartListener = false
        )
        return Harness(bossStore, rpgStore, tbRepo, bossCoordinator, rpgCoordinator)
    }

    @Test
    fun disabledRpgEngine_strictlyNoOpsOnBossEventsAndRetaliation() = runTest {
        val h = createHarness(enabled = { false })

        assertTrue(h.bossCoordinator.handleEvent(HabitatEvent.TaskCompleted("t1", 10, 1, nowMs)) is BossDamageOutcome.NoActiveBoss)
        assertTrue(h.bossCoordinator.handleEvent(HabitatEvent.AnkiStageCleared("S1", 50, nowMs)) is BossDamageOutcome.NoActiveBoss)
        h.bossCoordinator.handleEvent(HabitatEvent.ExamWindowChanged(active = true, label = "Finals", timestampEpochMs = nowMs))
        val ret = h.bossCoordinator.evaluateMissedHabitRetaliation(4, nowMs, cairo)

        assertTrue(ret is BossRetaliationOutcome.SkippedZeroMissed)
        assertEquals(null, h.bossStore.currentState().activeBossState)
        assertTrue(h.rpgStore.currentState().ledgerEntries.isEmpty())
        assertTrue(h.tbRepo.entries.isEmpty())
    }

    @Test
    fun bossDefeat_creditsRpgAndTimeBankStrictlyOnce_andAdvancesToNextBoss() = runTest {
        val h = createHarness(enabled = { true })
        val first = h.bossCoordinator.ensureRosterInitialized(nowMs)!!
        assertEquals(1, first.definition.weekIndex)

        // Deal lethal hit; replay same ref should skip without double payout.
        val lethal = h.bossCoordinator.applyDamageFromSource(
            source = BossDamageSource.GOAL_HIGH_LEVERAGE,
            referenceId = "goal:kill_1",
            damageOverride = 5_000,
            nowEpochMs = nowMs,
            zoneId = cairo
        ) as BossDamageOutcome.Damaged
        assertTrue(lethal.defeatedNow)

        val replay = h.bossCoordinator.applyDamageFromSource(
            source = BossDamageSource.GOAL_HIGH_LEVERAGE,
            referenceId = "goal:kill_1",
            damageOverride = 5_000,
            nowEpochMs = nowMs + 1000L,
            zoneId = cairo
        )
        assertTrue(replay is BossDamageOutcome.SkippedDuplicate)

        // RPG ledger has exactly one BOSS_DEFEAT_REWARD for week 1.
        val bossEntries = h.rpgStore.currentState().ledgerEntries.filter { it.type == RpgLedgerEntryType.BOSS_DEFEAT_REWARD }
        assertEquals(1, bossEntries.size)
        assertEquals("boss:${first.bossId}", bossEntries.single().referenceId)

        // Time Bank has exactly one BOSS_DEFEAT_EARN entry for week 1.
        assertEquals(1, h.tbRepo.entries.size)
        val tbEntry = h.tbRepo.entries.single()
        assertEquals(TimeBankEntryType.BOSS_DEFEAT_EARN, tbEntry.type)
        assertEquals(TimeBankCategory.BOSS, tbEntry.category)
        assertEquals("boss_timebank:${first.bossId}", tbEntry.referenceId)
        assertEquals(first.effectiveTimeBankRewardMinutes, tbEntry.deltaMinutes)

        // Active boss advanced to week 2.
        val next = h.bossStore.currentState().activeBossState!!
        assertEquals(2, next.definition.weekIndex)
        assertEquals(setOf(first.bossId), h.bossStore.currentState().defeatedBossIds)
    }

    @Test
    fun examWindowChanged_promotesActiveBossToMegaBossOnce() = runTest {
        val h = createHarness(enabled = { true })
        val first = h.bossCoordinator.ensureRosterInitialized(nowMs)!!

        h.bossCoordinator.handleEvent(HabitatEvent.ExamWindowChanged(active = true, label = "Finals", timestampEpochMs = nowMs))
        val promoted = h.bossStore.currentState().activeBossState!!
        assertEquals(BossTier.MEGA_BOSS, promoted.effectiveTier)
        assertTrue(promoted.isPromotedMegaBoss)
        assertEquals("Finals", promoted.promotedExamWindowKey)
        assertTrue(promoted.effectiveMaxHp > first.effectiveMaxHp)

        // Re-emitting same window does not stack HP.
        h.bossCoordinator.handleEvent(HabitatEvent.ExamWindowChanged(active = true, label = "Finals", timestampEpochMs = nowMs + 1000L))
        assertEquals(promoted.effectiveMaxHp, h.bossStore.currentState().activeBossState!!.effectiveMaxHp)
    }

    @Test
    fun deleteBoss_requiresVerifiedSevereDeleteBossFrictionRecord() = runTest {
        val h = createHarness(enabled = { true })
        val first = h.bossCoordinator.ensureRosterInitialized(nowMs)!!

        val wrongRule = RuleBreakRecord(
            id = "rb_1",
            ruleId = FrictionRuleId.RAISE_CATEGORY_CAP,
            severity = FrictionSeverity.SEVERE,
            epochMs = nowMs,
            quoteShown = "Hold the line.",
            typedQuoteUsed = "I confess"
        )
        assertTrue(h.bossCoordinator.confirmDeleteActiveBossWithFrictionRecord(wrongRule, nowMs) is BossDeleteResult.Rejected)

        val missingQuote = RuleBreakRecord(
            id = "rb_2",
            ruleId = FrictionRuleId.DELETE_BOSS,
            severity = FrictionSeverity.SEVERE,
            epochMs = nowMs,
            quoteShown = "Hold the line.",
            typedQuoteUsed = "   "
        )
        assertTrue(h.bossCoordinator.confirmDeleteActiveBossWithFrictionRecord(missingQuote, nowMs) is BossDeleteResult.Rejected)

        // Boss still active after rejected attempts.
        assertEquals(first.bossId, h.bossStore.currentState().activeBossState!!.bossId)

        val validRecord = RuleBreakRecord(
            id = "rb_3",
            ruleId = FrictionRuleId.DELETE_BOSS,
            severity = FrictionSeverity.SEVERE,
            epochMs = nowMs,
            quoteShown = "Hold the line.",
            typedQuoteUsed = "Am I choosing to be a bum?"
        )
        val deleted = h.bossCoordinator.confirmDeleteActiveBossWithFrictionRecord(validRecord, nowMs)
        assertTrue(deleted is BossDeleteResult.Deleted)
        deleted as BossDeleteResult.Deleted
        assertEquals(first.bossId, deleted.deletedBossId)
        assertNotNull(deleted.nextActiveBoss)
        assertEquals(2, deleted.nextActiveBoss!!.definition.weekIndex)
        assertFalse(deleted.allBossesCompleted)
    }

    @Test
    fun missedHabitRetaliation_dealsHpDamageOncePerDay_withZeroTimeBankPenalty() = runTest {
        val h = createHarness(enabled = { true })
        val outcome1 = h.bossCoordinator.evaluateMissedHabitRetaliation(4, nowMs, cairo)
        assertTrue(outcome1 is BossRetaliationOutcome.Applied)
        assertEquals(20, (outcome1 as BossRetaliationOutcome.Applied).hpDamage)

        val snap = RpgCoreEngine.computeSnapshot(h.rpgStore.currentState().ledgerEntries, RpgRewardConfig(), "2025-12-25")
        assertEquals(snap.maxHp - 20, snap.currentHp)
        assertTrue(h.tbRepo.entries.isEmpty())

        val outcome2 = h.bossCoordinator.evaluateMissedHabitRetaliation(4, nowMs + 60_000L, cairo)
        assertTrue(outcome2 is BossRetaliationOutcome.SkippedAlreadyRetaliatedToday)
    }
}
