package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.DefaultHabitatEventBus
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackAction
import com.habitat.companion.v3.core.domain.rpg.gambling.CoinFlipChoice
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingEngine
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingOutcome
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingPlayResult
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.timebank.EarnOutcome
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEngine
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.core.domain.timebank.TimeBankSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

private class InMemoryGamblingStore : GamblingPreferencesStore {
    private val _state = MutableStateFlow(GamblingPersistedState())
    override val state: Flow<GamblingPersistedState> = _state.asStateFlow()
    private val _syn = MutableStateFlow(GamblingPersistedState())
    override val syntheticState: StateFlow<GamblingPersistedState> = _syn.asStateFlow()
    private val mutex = Mutex()

    override suspend fun currentState(): GamblingPersistedState = _state.value
    override suspend fun updateConfig(config: com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig) {
        mutex.withLock { _state.value = _state.value.copy(config = config.sanitized()) }
    }
    override suspend fun <T> mutateAtomically(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T = mutex.withLock {
        val (next, out) = transform(_state.value)
        _state.value = next
        out
    }
    override suspend fun resetGamblingStats() {
        mutex.withLock {
            _state.value = GamblingPersistedState(
                config = _state.value.config,
                pausedUntilEpochMs = _state.value.pausedUntilEpochMs
            )
        }
    }
    override suspend fun replaceFromBackup(restored: GamblingPersistedState) {
        mutex.withLock { _state.value = restored }
    }
    override suspend fun <T> mutateSynthetic(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T {
        val (next, out) = transform(_syn.value)
        _syn.value = next
        return out
    }
    override suspend fun clearSyntheticGamblingState(): Int {
        _syn.value = GamblingPersistedState()
        return 1
    }
}

private class InMemoryRpgStoreForGambling(initialGold: Int = 200, goldMult: Double = 1.80) : RpgPreferencesStore {
    private val initialState = RpgPersistedState(
        rewardConfig = RpgRewardConfig(goldMultiplier = goldMult),
        ledgerEntries = if (initialGold > 0) listOf(
            RpgLedgerEntry(
                id = "seed",
                epochMs = 1_766_664_000_000L,
                localDateIso = "2026-12-25",
                type = RpgLedgerEntryType.MANUAL_ADJUSTMENT_DEV,
                goldDelta = initialGold,
                referenceId = "seed_gold"
            )
        ) else emptyList(),
        seenReferenceIds = if (initialGold > 0) setOf("seed_gold") else emptySet()
    )
    private val _state = MutableStateFlow(initialState)
    override val state: Flow<RpgPersistedState> = _state.asStateFlow()
    private val _syn = MutableStateFlow(RpgPersistedState())
    override val syntheticState: StateFlow<RpgPersistedState> = _syn.asStateFlow()

    override suspend fun currentState(): RpgPersistedState = _state.value
    override suspend fun updateRewardConfig(config: RpgRewardConfig) {
        _state.value = _state.value.copy(rewardConfig = config)
    }
    override suspend fun applyAwardAtomically(
        localDateIso: String,
        builder: (RpgPersistedState) -> com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
    ): com.habitat.companion.v3.core.domain.rpg.RpgAwardResult {
        val res = builder(_state.value)
        if (res is com.habitat.companion.v3.core.domain.rpg.RpgAwardResult.Applied) {
            _state.value = _state.value.copy(
                ledgerEntries = _state.value.ledgerEntries + res.entry,
                seenReferenceIds = _state.value.seenReferenceIds + res.entry.referenceId
            )
        }
        return res
    }
    override suspend fun appendEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean {
        if (entry.referenceId in _state.value.seenReferenceIds) return false
        _state.value = _state.value.copy(
            ledgerEntries = _state.value.ledgerEntries + entry,
            seenReferenceIds = _state.value.seenReferenceIds + entry.referenceId
        )
        return true
    }
    override suspend fun resetRpgProgress(nowEpochMs: Long) { _state.value = RpgPersistedState() }
    override suspend fun replaceFromBackup(
        rewardConfig: RpgRewardConfig,
        ledgerEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String>,
        lastResetEpochMs: Long?
    ) {
        _state.value = RpgPersistedState(
            rewardConfig = rewardConfig,
            ledgerEntries = ledgerEntries,
            seenReferenceIds = seenReferenceIds,
            lastResetEpochMs = lastResetEpochMs
        )
    }
    override suspend fun applySyntheticAward(
        localDateIso: String,
        builder: (RpgPersistedState) -> com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
    ) = builder(_syn.value)
    override suspend fun appendSyntheticEntry(entry: RpgLedgerEntry, localDateIso: String): Boolean = true
    override suspend fun clearSyntheticRpgState(): Int = 0
}

private class FakeTimeBankRepoForGambling(
    private val failIfTouched: Boolean,
    initialMinutes: Int = 30
) : TimeBankRepository {
    val entries = MutableStateFlow<List<TimeBankEntry>>(
        if (initialMinutes > 0) listOf(
            TimeBankEntry(
                id = "seed_tb",
                epochMs = 1_766_664_000_000L,
                localDateIso = java.time.Instant.ofEpochMilli(1_766_664_000_000L)
                    .atZone(ZoneId.of("UTC")).toLocalDate().toString(),
                type = TimeBankEntryType.FOCUS_EARN,
                category = TimeBankCategory.FOCUS,
                deltaMinutes = initialMinutes,
                referenceId = "seed_tb"
            )
        ) else emptyList()
    )
    var touchCount: Int = 0

    override val config: Flow<TimeBankConfig> = MutableStateFlow(TimeBankConfig())
    override fun observeSnapshot(nowEpochMsProvider: () -> Long, zoneId: ZoneId): Flow<TimeBankSnapshot> =
        entries.map { list ->
            TimeBankEngine.computeSnapshot(TimeBankConfig(), list, null, emptyList(), nowEpochMsProvider(), zoneId)
        }
    override fun observeEntries(): Flow<List<TimeBankEntry>> = entries.asStateFlow()
    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> = MutableStateFlow(emptyList())
    override suspend fun updateConfig(config: TimeBankConfig) = Unit
    override suspend fun earn(type: TimeBankEntryType, category: TimeBankCategory, requestedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, note: String, referenceId: String?, routeToDebtFirst: Boolean, debtPaydownMultiplier: Double, routeToPiggyBank: Boolean, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun earnFromFocus(completedFocusMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, referenceId: String?, isSyntheticDev: Boolean): EarnOutcome = error("unused")
    override suspend fun startBumSession(plannedMinutes: Int, nowEpochMs: Long, zoneId: ZoneId, authorizedOverride: Boolean, note: String, isSyntheticDev: Boolean): SpendOutcome = error("unused")
    override suspend fun earlyRelock(nowEpochMs: Long, zoneId: ZoneId): RelockOutcome = error("unused")
    override suspend fun grantFreeWeekdayPass(isExamWeek: Boolean, allCurrentWeekRequiredTasksDone: Boolean, hasUnresolvedRuleBreakCooldown: Boolean, source: String, nowEpochMs: Long, zoneId: ZoneId, isSyntheticDev: Boolean): FreeWeekdayEligibility = error("unused")
    override suspend fun recordRuleBreakPenalty(penaltyMinutes: Int, reason: String, referenceId: String?, nowEpochMs: Long, zoneId: ZoneId, isDebt: Boolean, isSyntheticDev: Boolean): TimeBankEntry = error("unused")
    override suspend fun appendEntry(entry: TimeBankEntry) {
        if (failIfTouched) error("TimeBankRepository MUST NOT be touched when RPG_ENGINE is ON!")
        touchCount += 1
        entries.value = entries.value + entry
    }
    override suspend fun clearSyntheticDevEntries(): Int = 0
}

class RpgGamblingCoordinatorTest {

    private val now = 1_766_664_000_000L
    private val utc = ZoneId.of("UTC")

    @Test
    fun rpgOn_usesGoldOnly_excludesMultipliers_andNeverTouchesTimeBank() = runTest {
        val bus = DefaultHabitatEventBus()
        val tb = FakeTimeBankRepoForGambling(failIfTouched = true)
        val rpgStore = InMemoryRpgStoreForGambling(initialGold = 200, goldMult = 1.80)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val rpgCore = RpgCoreCoordinator(
            preferencesStore = rpgStore,
            eventBus = bus,
            isRpgEnabledProvider = { true },
            timeBankRepository = tb,
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            autoStartListener = false,
            scope = scope
        )
        val store = InMemoryGamblingStore()
        val coordinator = RpgGamblingCoordinator(
            preferencesStore = store,
            rpgCoreCoordinator = rpgCore,
            timeBankRepository = tb,
            eventBus = bus,
            isRpgEnabledProvider = { true },
            isRpgEnabledFlow = MutableStateFlow(true),
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            scope = scope
        )

        // Default OFF even with RPG ON
        assertEquals(GamblingPlayResult.Disabled, coordinator.playCoinFlip(CoinFlipChoice.HEADS, 20, "off_req", 1L, now, utc))
        coordinator.setGamblingEnabled(true)

        // Find a winning seed for Coin Flip (HEADS)
        val winSeed = (0L..50L).first {
            GamblingEngine.playCoinFlip(CoinFlipChoice.HEADS, 20, GamblingStakeCurrency.RPG_GOLD, "probe", it, now, "2026-12-25").outcome == GamblingOutcome.WIN
        }
        val res = coordinator.playCoinFlip(CoinFlipChoice.HEADS, 20, "gold_win", winSeed, now, utc) as GamblingPlayResult.Settled
        // Must be unmultiplied 1.95x -> 39 gross payout (+19 net), NOT 1.80x inflated!
        assertEquals(GamblingStakeCurrency.RPG_GOLD, res.record.currency)
        assertEquals(39, res.record.grossPayoutAmount)
        assertEquals(19, res.record.netDeltaAmount)
        withTimeout(2_000L) { rpgCore.snapshot.first { it.goldBalance == 219 } }
        assertEquals(0, tb.touchCount)
    }

    @Test
    fun rpgOff_usesBumTimeMinutesOnly_andNeverTouchesRpgCore() = runTest {
        val bus = DefaultHabitatEventBus()
        val tb = FakeTimeBankRepoForGambling(failIfTouched = false, initialMinutes = 30)
        val rpgStore = InMemoryRpgStoreForGambling(initialGold = 0)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val rpgCore = RpgCoreCoordinator(
            preferencesStore = rpgStore,
            eventBus = bus,
            isRpgEnabledProvider = { false },
            timeBankRepository = tb,
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            autoStartListener = false,
            scope = scope
        )
        val store = InMemoryGamblingStore()
        val coordinator = RpgGamblingCoordinator(
            preferencesStore = store,
            rpgCoreCoordinator = rpgCore,
            timeBankRepository = tb,
            eventBus = bus,
            isRpgEnabledProvider = { false },
            isRpgEnabledFlow = MutableStateFlow(false),
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            scope = scope
        )
        coordinator.setGamblingEnabled(true)

        val res = coordinator.playCoinFlip(CoinFlipChoice.HEADS, 10, "bum_req", 7L, now, utc) as GamblingPlayResult.Settled
        assertEquals(GamblingStakeCurrency.BUM_TIME_MINUTES, res.record.currency)
        assertTrue(tb.touchCount >= 2) // STAKE_LOCK + STAKE_WIN/STAKE_LOSS
        assertEquals(0, rpgStore.currentState().ledgerEntries.size)
        val snap = tb.observeSnapshot({ now }, utc).first()
        assertEquals(30 + res.record.netDeltaAmount, snap.todayAvailableMinutes)
    }

    @Test
    fun debitBeforeSettle_insufficientBalanceAndPersistentBlackjackAndPause() = runTest {
        val bus = DefaultHabitatEventBus()
        val tb = FakeTimeBankRepoForGambling(failIfTouched = true)
        val rpgStore = InMemoryRpgStoreForGambling(initialGold = 10)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val rpgCore = RpgCoreCoordinator(
            preferencesStore = rpgStore,
            eventBus = bus,
            isRpgEnabledProvider = { true },
            timeBankRepository = tb,
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            autoStartListener = false,
            scope = scope
        )
        val store = InMemoryGamblingStore()
        val coordinator = RpgGamblingCoordinator(
            preferencesStore = store,
            rpgCoreCoordinator = rpgCore,
            timeBankRepository = tb,
            eventBus = bus,
            isRpgEnabledProvider = { true },
            isRpgEnabledFlow = MutableStateFlow(true),
            zoneIdProvider = { utc },
            nowEpochMsProvider = { now },
            scope = scope
        )
        coordinator.setGamblingEnabled(true)

        // Insufficient balance rejects without debit
        val denied = coordinator.playCoinFlip(CoinFlipChoice.HEADS, 20, "broke", 1L, now, utc)
        assertEquals(GamblingPlayResult.InsufficientBalance(10, 20), denied)
        assertEquals(10, rpgCore.snapshot.value.goldBalance)

        // Find a non-natural Blackjack seed so hand persists mid-round
        val activeSeed = (0L..50L).first {
            GamblingEngine.dealBlackjack(10, GamblingStakeCurrency.RPG_GOLD, "p", it, now, "2026-12-25") is GamblingEngine.BlackjackStepResult.Active
        }
        val dealt = coordinator.dealBlackjack(10, "bj_persist", activeSeed, now, utc)
        assertTrue(dealt is GamblingPlayResult.BlackjackHandUpdated)
        assertEquals(0, rpgCore.snapshot.value.goldBalance) // wager debited upfront!
        assertEquals(GamblingPlayResult.ActiveHandInProgress, coordinator.dealBlackjack(10, "bj_2", activeSeed, now + 5_000L, utc))

        val settled = coordinator.actBlackjack(BlackjackAction.STAND, now + 5_000L, utc)
        assertTrue(settled is GamblingPlayResult.Settled)
        assertNull(store.currentState().activeBlackjackHand)

        // Self-exclusion pause cannot be shortened
        coordinator.pauseGamblingUntil(now + 100_000L, now)
        coordinator.pauseGamblingUntil(now + 10_000L, now)
        assertEquals(now + 100_000L, store.currentState().pausedUntilEpochMs)
        coordinator.resetGamblingStats()
        assertEquals(now + 100_000L, store.currentState().pausedUntilEpochMs)
    }
}
