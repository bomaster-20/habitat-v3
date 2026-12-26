package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackAction
import com.habitat.companion.v3.core.domain.rpg.gambling.CoinFlipChoice
import com.habitat.companion.v3.core.domain.rpg.gambling.DiceOverUnderChoice
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingEngine
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingModeCatalog
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingOutcome
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingPlayResult
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import com.habitat.companion.v3.core.domain.rpg.gambling.HighLowChoice
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Process-scoped Wave 10G Isolated Virtual Gambling coordinator.
 *
 * Strict invariants:
 * - **Opt-In OFF by default:** `gamblingEnabled == false` even when `RPG_ENGINE` is ON.
 * - **Strict dual-currency isolation:**
 *   - `RPG_ENGINE == true`  -> `RPG_GOLD` ONLY (never touches `TimeBankRepository`).
 *   - `RPG_ENGINE == false` -> `BUM_TIME_MINUTES` ONLY (never touches `RpgCoreCoordinator`).
 * - **Anti-exploit multiplier exclusion:** ALL debits & payouts pass `applyMultipliers = false`.
 * - **Debit-before-settle:** wager is deducted first; payouts credit only on `WIN`/`PUSH`.
 * - Reuses existing `HabitatEvent.GambleResolved` verbatim; keeps all prior coordinators untouched.
 */
class RpgGamblingCoordinator(
    private val preferencesStore: GamblingPreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val timeBankRepository: TimeBankRepository,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    isRpgEnabledFlow: Flow<Boolean> = flowOf(isRpgEnabledProvider()),
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    private val seedProvider: () -> Long = { UUID.randomUUID().mostSignificantBits xor System.nanoTime() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val playMutex = Mutex()

    val snapshot: StateFlow<GamblingStatsSnapshot> = combine(
        preferencesStore.state,
        isRpgEnabledFlow
    ) { persisted, rpgEnabled ->
        buildSnapshot(persisted, rpgEnabled)
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = buildSnapshot(GamblingPersistedState(), isRpgEnabledProvider())
    )

    suspend fun setGamblingEnabled(enabled: Boolean) {
        val current = preferencesStore.currentState().config
        preferencesStore.updateConfig(current.copy(gamblingEnabled = enabled))
    }

    suspend fun updateConfig(config: GamblingConfig) {
        preferencesStore.updateConfig(config.sanitized())
    }

    /**
     * Activates or extends self-exclusion pause. Cannot shorten an existing active pause.
     */
    suspend fun pauseGamblingUntil(untilEpochMs: Long, nowEpochMs: Long = nowEpochMsProvider()) {
        playMutex.withLock {
            preferencesStore.mutateAtomically { current ->
                val existing = current.pausedUntilEpochMs
                val effectiveUntil = if (existing != null && existing > nowEpochMs) {
                    maxOf(existing, untilEpochMs)
                } else {
                    maxOf(nowEpochMs, untilEpochMs)
                }
                current.copy(
                    pausedUntilEpochMs = effectiveUntil,
                    lastUpdatedEpochMs = nowEpochMs
                ) to Unit
            }
        }
    }

    suspend fun resetGamblingStats() {
        playMutex.withLock { preferencesStore.resetGamblingStats() }
    }

    suspend fun playCoinFlip(
        choice: CoinFlipChoice,
        wager: Int,
        requestId: String = UUID.randomUUID().toString(),
        seed: Long = seedProvider(),
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = executeSingleRound(
        mode = GamblingMode.COIN_FLIP,
        wager = wager,
        requestId = requestId,
        nowEpochMs = nowEpochMs,
        zoneId = zoneId
    ) { currency, cleanReq, localDateIso, _ ->
        Result.success(
            GamblingEngine.playCoinFlip(
                choice = choice,
                wager = wager,
                currency = currency,
                requestId = cleanReq,
                seed = seed,
                nowEpochMs = nowEpochMs,
                localDateIso = localDateIso
            )
        )
    }

    suspend fun playDiceOverUnder(
        choice: DiceOverUnderChoice,
        wager: Int,
        requestId: String = UUID.randomUUID().toString(),
        seed: Long = seedProvider(),
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = executeSingleRound(
        mode = GamblingMode.DICE_OVER_UNDER,
        wager = wager,
        requestId = requestId,
        nowEpochMs = nowEpochMs,
        zoneId = zoneId
    ) { currency, cleanReq, localDateIso, cfg ->
        GamblingEngine.playDiceOverUnder(
            choice = choice,
            wager = wager,
            currency = currency,
            requestId = cleanReq,
            seed = seed,
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            houseEdgeRatio = cfg.houseEdgeRatio
        )
    }

    suspend fun playHighLowCard(
        guess: HighLowChoice,
        wager: Int,
        requestId: String = UUID.randomUUID().toString(),
        seed: Long = seedProvider(),
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = executeSingleRound(
        mode = GamblingMode.HIGH_LOW_CARD,
        wager = wager,
        requestId = requestId,
        nowEpochMs = nowEpochMs,
        zoneId = zoneId
    ) { currency, cleanReq, localDateIso, cfg ->
        Result.success(
            GamblingEngine.playHighLowCard(
                guess = guess,
                wager = wager,
                currency = currency,
                requestId = cleanReq,
                seed = seed,
                nowEpochMs = nowEpochMs,
                localDateIso = localDateIso,
                houseEdgeRatio = cfg.houseEdgeRatio
            )
        )
    }

    suspend fun playLootWheel(
        wager: Int,
        requestId: String = UUID.randomUUID().toString(),
        seed: Long = seedProvider(),
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = executeSingleRound(
        mode = GamblingMode.LOOT_WHEEL,
        wager = wager,
        requestId = requestId,
        nowEpochMs = nowEpochMs,
        zoneId = zoneId
    ) { currency, cleanReq, localDateIso, _ ->
        Result.success(
            GamblingEngine.playLootWheel(
                wager = wager,
                currency = currency,
                requestId = cleanReq,
                seed = seed,
                nowEpochMs = nowEpochMs,
                localDateIso = localDateIso
            )
        )
    }

    suspend fun dealBlackjack(
        wager: Int,
        requestId: String = UUID.randomUUID().toString(),
        seed: Long = seedProvider(),
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = playMutex.withLock {
        val persisted = preferencesStore.currentState()
        if (persisted.activeBlackjackHand != null) {
            return@withLock GamblingPlayResult.ActiveHandInProgress
        }
        val currency = activeCurrency()
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val cleanReq = requestId.trim()
        val balance = readAvailableBalance(currency, nowEpochMs, zoneId)

        val denial = GamblingEngine.validateRoundEligibility(
            config = persisted.config,
            pausedUntilEpochMs = persisted.pausedUntilEpochMs,
            dailyCounters = persisted.dailyCounters,
            requestId = cleanReq,
            seenRequestIds = persisted.seenRequestIds,
            mode = GamblingMode.BLACKJACK,
            currency = currency,
            wager = wager,
            availableBalance = balance,
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso
        )
        if (denial != null) return@withLock denial

        // Debit wager FIRST before dealing cards (zero free payouts, zero unowned wagers).
        val debitFailure = debitWager(currency, wager, cleanReq, GamblingMode.BLACKJACK, nowEpochMs, zoneId)
        if (debitFailure != null) return@withLock debitFailure

        when (val step = GamblingEngine.dealBlackjack(wager, currency, cleanReq, seed, nowEpochMs, localDateIso)) {
            is GamblingEngine.BlackjackStepResult.Active -> {
                preferencesStore.mutateAtomically { current ->
                    current.copy(
                        activeBlackjackHand = step.hand,
                        seenRequestIds = current.seenRequestIds + cleanReq,
                        lastUpdatedEpochMs = nowEpochMs
                    ) to Unit
                }
                GamblingPlayResult.BlackjackHandUpdated(step.hand)
            }
            is GamblingEngine.BlackjackStepResult.Finished ->
                settleCompletedRecord(step.record, nowEpochMs, zoneId, clearBlackjackHand = true)
        }
    }

    suspend fun actBlackjack(
        action: BlackjackAction,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): GamblingPlayResult = playMutex.withLock {
        val persisted = preferencesStore.currentState()
        val hand = persisted.activeBlackjackHand ?: return@withLock GamblingPlayResult.NoActiveHand
        if (!persisted.config.gamblingEnabled) return@withLock GamblingPlayResult.Disabled
        val pausedUntil = persisted.pausedUntilEpochMs
        if (pausedUntil != null && nowEpochMs < pausedUntil) {
            return@withLock GamblingPlayResult.PausedSelfExcluded(pausedUntil)
        }

        when (val step = GamblingEngine.actBlackjack(hand, action, nowEpochMs)) {
            is GamblingEngine.BlackjackStepResult.Active -> {
                preferencesStore.mutateAtomically { current ->
                    current.copy(
                        activeBlackjackHand = step.hand,
                        lastUpdatedEpochMs = nowEpochMs
                    ) to Unit
                }
                GamblingPlayResult.BlackjackHandUpdated(step.hand)
            }
            is GamblingEngine.BlackjackStepResult.Finished ->
                settleCompletedRecord(step.record, nowEpochMs, zoneId, clearBlackjackHand = true)
        }
    }

    // --- Isolated Dev Lab synthetic helpers (zero real Gold or real Time Bank mutation) ---

    suspend fun simulateGamblingRound(
        mode: GamblingMode = GamblingMode.COIN_FLIP,
        wager: Int = 10,
        seed: Long = 42L,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val currency = activeCurrency()
        val reqId = "devlab_${mode.name.lowercase()}_${seed}_$nowEpochMs"
        val cleanWager = wager.coerceIn(1, 50)
        val record = when (mode) {
            GamblingMode.COIN_FLIP -> GamblingEngine.playCoinFlip(
                CoinFlipChoice.HEADS, cleanWager.coerceAtLeast(2), currency, reqId, seed, nowEpochMs, localDateIso, true
            )
            GamblingMode.DICE_OVER_UNDER -> GamblingEngine.playDiceOverUnder(
                DiceOverUnderChoice(50, true), cleanWager, currency, reqId, seed, nowEpochMs, localDateIso, 0.03, true
            ).getOrElse { return DevLabActionResult.Failed(it.message ?: "Invalid dice choice") }
            GamblingMode.HIGH_LOW_CARD -> GamblingEngine.playHighLowCard(
                HighLowChoice.HIGHER, cleanWager, currency, reqId, seed, nowEpochMs, localDateIso, 0.03, true
            )
            GamblingMode.LOOT_WHEEL -> GamblingEngine.playLootWheel(
                cleanWager, currency, reqId, seed, nowEpochMs, localDateIso, isSyntheticDev = true
            )
            GamblingMode.BLACKJACK -> {
                val dealt = GamblingEngine.dealBlackjack(cleanWager, currency, reqId, seed, nowEpochMs, localDateIso, true)
                when (dealt) {
                    is GamblingEngine.BlackjackStepResult.Finished -> dealt.record
                    is GamblingEngine.BlackjackStepResult.Active -> {
                        preferencesStore.mutateSynthetic { s -> s.copy(activeBlackjackHand = dealt.hand) to Unit }
                        return DevLabActionResult.Success(
                            summary = "Synthetic Blackjack dealt (wager=$cleanWager $currency, cards=${dealt.hand.playerCards.joinToString(",") { it.shortLabel() }})",
                            details = mapOf("mode" to mode.name, "status" to "ACTIVE_HAND")
                        )
                    }
                }
            }
        }
        preferencesStore.mutateSynthetic { s -> applyRecordToPersisted(s, record, clearBlackjackHand = false) to Unit }
        return DevLabActionResult.Success(
            summary = "Synthetic ${mode.name}: ${record.outcome} (wager=${record.wagerAmount}, payout=${record.grossPayoutAmount}, net=${record.netDeltaAmount} $currency)",
            details = mapOf(
                "mode" to mode.name,
                "currency" to currency.name,
                "outcome" to record.outcome.name,
                "netDelta" to record.netDeltaAmount.toString()
            )
        )
    }

    suspend fun simulateBlackjackHand(
        action: BlackjackAction = BlackjackAction.STAND,
        seed: Long = 99L,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val currency = activeCurrency()
        val existing = preferencesStore.syntheticState.value.activeBlackjackHand
        val activeHand = existing ?: run {
            val dealt = GamblingEngine.dealBlackjack(10, currency, "devlab_bj_$nowEpochMs", seed, nowEpochMs, localDateIso, true)
            if (dealt is GamblingEngine.BlackjackStepResult.Finished) {
                preferencesStore.mutateSynthetic { s -> applyRecordToPersisted(s, dealt.record, clearBlackjackHand = true) to Unit }
                return DevLabActionResult.Success(
                    summary = "Synthetic Blackjack natural settle: ${dealt.record.outcome} (${dealt.record.summaryText})",
                    details = mapOf("outcome" to dealt.record.outcome.name)
                )
            }
            (dealt as GamblingEngine.BlackjackStepResult.Active).hand
        }
        return when (val step = GamblingEngine.actBlackjack(activeHand, action, nowEpochMs)) {
            is GamblingEngine.BlackjackStepResult.Active -> {
                preferencesStore.mutateSynthetic { s -> s.copy(activeBlackjackHand = step.hand) to Unit }
                DevLabActionResult.Success(
                    summary = "Synthetic Blackjack ${action.name}: hand=${step.hand.playerCards.joinToString(",") { it.shortLabel() }}",
                    details = mapOf("status" to "ACTIVE_HAND")
                )
            }
            is GamblingEngine.BlackjackStepResult.Finished -> {
                preferencesStore.mutateSynthetic { s -> applyRecordToPersisted(s, step.record, clearBlackjackHand = true) to Unit }
                DevLabActionResult.Success(
                    summary = "Synthetic Blackjack settled: ${step.record.outcome} (payout=${step.record.grossPayoutAmount})",
                    details = mapOf("outcome" to step.record.outcome.name, "payout" to step.record.grossPayoutAmount.toString())
                )
            }
        }
    }

    suspend fun simulateGamblingSafetyCapCheck(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val persisted = preferencesStore.currentState()
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val currency = activeCurrency()
        val check = GamblingEngine.validateRoundEligibility(
            config = persisted.config.copy(gamblingEnabled = true),
            pausedUntilEpochMs = persisted.pausedUntilEpochMs,
            dailyCounters = persisted.dailyCounters,
            requestId = "devlab_cap_check_$nowEpochMs",
            seenRequestIds = persisted.seenRequestIds,
            mode = GamblingMode.COIN_FLIP,
            currency = currency,
            wager = persisted.config.maxSingleWagerGold + 100,
            availableBalance = 10_000,
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso
        )
        return DevLabActionResult.Success(
            summary = "Safety cap probe: enabledDefault=${GamblingConfig().gamblingEnabled}, oversizedWagerResult=${check?.let { it::class.simpleName } ?: "ALLOWED"}",
            details = mapOf(
                "gamblingEnabled" to persisted.config.gamblingEnabled.toString(),
                "currency" to currency.name,
                "probeResult" to (check?.let { it::class.simpleName } ?: "ALLOWED")
            )
        )
    }

    suspend fun clearSyntheticGamblingState(): Int = preferencesStore.clearSyntheticGamblingState()

    private suspend fun executeSingleRound(
        mode: GamblingMode,
        wager: Int,
        requestId: String,
        nowEpochMs: Long,
        zoneId: ZoneId,
        rollBlock: (GamblingStakeCurrency, String, String, GamblingConfig) -> Result<GamblingRoundRecord>
    ): GamblingPlayResult = playMutex.withLock {
        val persisted = preferencesStore.currentState()
        val currency = activeCurrency()
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val cleanReq = requestId.trim()
        val balance = readAvailableBalance(currency, nowEpochMs, zoneId)

        val denial = GamblingEngine.validateRoundEligibility(
            config = persisted.config,
            pausedUntilEpochMs = persisted.pausedUntilEpochMs,
            dailyCounters = persisted.dailyCounters,
            requestId = cleanReq,
            seenRequestIds = persisted.seenRequestIds,
            mode = mode,
            currency = currency,
            wager = wager,
            availableBalance = balance,
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso
        )
        if (denial != null) return@withLock denial

        // Validate/roll only after eligibility checks; fail cleanly before debiting invalid mode args.
        val rolled = rollBlock(currency, cleanReq, localDateIso, persisted.config).getOrElse {
            return@withLock GamblingPlayResult.InvalidWager(it.message ?: "Invalid round parameters.")
        }

        val debitFailure = debitWager(currency, wager, cleanReq, mode, nowEpochMs, zoneId)
        if (debitFailure != null) return@withLock debitFailure

        settleCompletedRecord(rolled, nowEpochMs, zoneId, clearBlackjackHand = false)
    }

    private suspend fun settleCompletedRecord(
        record: GamblingRoundRecord,
        nowEpochMs: Long,
        zoneId: ZoneId,
        clearBlackjackHand: Boolean
    ): GamblingPlayResult {
        creditSettlementOutcome(record, nowEpochMs, zoneId)
        val newDaily = preferencesStore.mutateAtomically { current ->
            val updated = applyRecordToPersisted(current, record, clearBlackjackHand)
            updated to updated.dailyCounters
        }
        eventBus.tryEmit(
            HabitatEvent.GambleResolved(
                modeId = record.mode.name,
                won = record.outcome == GamblingOutcome.WIN,
                stakeMinorOrMinutes = record.wagerAmount.toLong(),
                payoutMinorOrMinutes = record.grossPayoutAmount.toLong(),
                usesGold = record.currency == GamblingStakeCurrency.RPG_GOLD,
                timestampEpochMs = nowEpochMs,
                source = EventSource.GAMBLING
            )
        )
        return GamblingPlayResult.Settled(record = record, newDailyCounters = newDaily)
    }

    private fun applyRecordToPersisted(
        current: GamblingPersistedState,
        record: GamblingRoundRecord,
        clearBlackjackHand: Boolean
    ): GamblingPersistedState {
        val nextDaily = GamblingEngine.applyRoundToDailyCounters(current.dailyCounters, record)
        val nextModes = current.roundsByMode.toMutableMap().apply {
            put(record.mode, (get(record.mode) ?: 0) + 1)
        }
        return current.copy(
            dailyCounters = nextDaily,
            activeBlackjackHand = if (clearBlackjackHand) null else current.activeBlackjackHand,
            recentHistory = current.recentHistory + record,
            seenRequestIds = current.seenRequestIds + record.requestId,
            lifetimeRounds = current.lifetimeRounds + 1,
            lifetimeWins = current.lifetimeWins + if (record.outcome == GamblingOutcome.WIN) 1 else 0,
            lifetimeLosses = current.lifetimeLosses + if (record.outcome == GamblingOutcome.LOSS) 1 else 0,
            lifetimePushes = current.lifetimePushes + if (record.outcome == GamblingOutcome.PUSH) 1 else 0,
            lifetimeNetGoldDelta = current.lifetimeNetGoldDelta +
                if (record.currency == GamblingStakeCurrency.RPG_GOLD) record.netDeltaAmount else 0,
            lifetimeNetMinutesDelta = current.lifetimeNetMinutesDelta +
                if (record.currency == GamblingStakeCurrency.BUM_TIME_MINUTES) record.netDeltaAmount else 0,
            roundsByMode = nextModes,
            lastUpdatedEpochMs = record.epochMs
        )
    }

    private suspend fun readAvailableBalance(
        currency: GamblingStakeCurrency,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): Int = when (currency) {
        GamblingStakeCurrency.RPG_GOLD -> rpgCoreCoordinator.snapshot.value.goldBalance
        GamblingStakeCurrency.BUM_TIME_MINUTES ->
            timeBankRepository.observeSnapshot(
                nowEpochMsProvider = { nowEpochMs },
                zoneId = zoneId
            ).first().todayAvailableMinutes
    }

    private suspend fun debitWager(
        currency: GamblingStakeCurrency,
        wager: Int,
        requestId: String,
        mode: GamblingMode,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): GamblingPlayResult? = when (currency) {
        GamblingStakeCurrency.RPG_GOLD -> {
            // CRITICAL anti-exploit rule: applyMultipliers = false!
            val res = rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.GAMBLING_WAGER,
                baseXp = 0,
                baseGold = -wager,
                referenceId = "gamble_wager:$requestId",
                note = "Virtual wager (${mode.name})",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            when (res) {
                is RpgAwardResult.Applied -> null
                is RpgAwardResult.SkippedDuplicate -> GamblingPlayResult.DuplicateRequest(requestId)
                RpgAwardResult.SkippedDisabled -> GamblingPlayResult.SettlementRejected("RPG engine disabled during Gold wager.")
            }
        }

        GamblingStakeCurrency.BUM_TIME_MINUTES -> {
            val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
            timeBankRepository.appendEntry(
                TimeBankEntry(
                    id = "gamble_wager_$requestId",
                    epochMs = nowEpochMs,
                    localDateIso = localDateIso,
                    type = TimeBankEntryType.STAKE_LOCK,
                    category = TimeBankCategory.BONUS,
                    deltaMinutes = -wager,
                    note = "Virtual Bum Time wager (${mode.name})",
                    referenceId = "gamble_wager:$requestId",
                    isSyntheticDev = false
                )
            )
            null
        }
    }

    private suspend fun creditSettlementOutcome(
        record: GamblingRoundRecord,
        nowEpochMs: Long,
        zoneId: ZoneId
    ) {
        when (record.currency) {
            GamblingStakeCurrency.RPG_GOLD -> {
                if (record.grossPayoutAmount > 0) {
                    // CRITICAL anti-exploit rule: applyMultipliers = false!
                    rpgCoreCoordinator.awardCustom(
                        type = RpgLedgerEntryType.GAMBLING_PAYOUT,
                        baseXp = 0,
                        baseGold = record.grossPayoutAmount,
                        referenceId = "gamble_payout:${record.requestId}",
                        note = "Virtual payout (${record.mode.name} ${record.outcome.name})",
                        applyMultipliers = false,
                        nowEpochMs = nowEpochMs,
                        zoneId = zoneId
                    )
                }
            }

            GamblingStakeCurrency.BUM_TIME_MINUTES -> {
                val entryType = if (record.grossPayoutAmount > 0) {
                    TimeBankEntryType.STAKE_WIN
                } else {
                    TimeBankEntryType.STAKE_LOSS
                }
                timeBankRepository.appendEntry(
                    TimeBankEntry(
                        id = "gamble_payout_${record.requestId}",
                        epochMs = nowEpochMs,
                        localDateIso = record.localDateIso,
                        type = entryType,
                        category = TimeBankCategory.BONUS,
                        // LOSS keeps 0 delta because wager was already debited via STAKE_LOCK above.
                        deltaMinutes = record.grossPayoutAmount,
                        note = "Virtual Bum Time ${record.outcome.name} (${record.mode.name})",
                        referenceId = "gamble_payout:${record.requestId}",
                        isSyntheticDev = false
                    )
                )
            }
        }
    }

    private fun activeCurrency(): GamblingStakeCurrency =
        if (isRpgEnabledProvider()) GamblingStakeCurrency.RPG_GOLD else GamblingStakeCurrency.BUM_TIME_MINUTES

    private fun buildSnapshot(
        persisted: GamblingPersistedState,
        rpgEnabled: Boolean
    ): GamblingStatsSnapshot = GamblingStatsSnapshot(
        gamblingEnabled = persisted.config.gamblingEnabled,
        activeCurrency = if (rpgEnabled) GamblingStakeCurrency.RPG_GOLD else GamblingStakeCurrency.BUM_TIME_MINUTES,
        pausedUntilEpochMs = persisted.pausedUntilEpochMs,
        dailyCounters = persisted.dailyCounters,
        lifetimeRounds = persisted.lifetimeRounds,
        lifetimeWins = persisted.lifetimeWins,
        lifetimeLosses = persisted.lifetimeLosses,
        lifetimePushes = persisted.lifetimePushes,
        lifetimeNetGoldDelta = persisted.lifetimeNetGoldDelta,
        lifetimeNetMinutesDelta = persisted.lifetimeNetMinutesDelta,
        roundsByMode = persisted.roundsByMode,
        activeBlackjackHand = persisted.activeBlackjackHand,
        recentHistory = persisted.recentHistory,
        modesMetadata = GamblingModeCatalog.modesMetadata
    )

    private fun localDateIsoFor(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
}
