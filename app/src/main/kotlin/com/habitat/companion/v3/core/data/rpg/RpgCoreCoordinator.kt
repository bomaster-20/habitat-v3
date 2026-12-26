package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreEngine
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgGoldExchangeBuildResult
import com.habitat.companion.v3.core.domain.rpg.RpgGoldExchangeResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.timebank.GoldExchangeOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEngine
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Process-scoped Wave 10A RPG Core Coordinator subscribing directly to [HabitatEventBus]
 * (zero extra plumbing in `HabitatSpokeCoordinator`).
 *
 * Strict invariants:
 * - **Opt-In Gate:** When [isRpgEnabledProvider] returns `false` (Wave 1C default),
 *   every incoming bus event and Gold exchange strictly no-ops (zero silent XP/Gold
 *   accumulation, zero Time Bank side effects, zero emitted RPG events).
 * - **Loop-Free:** Emits only `RpgStatsChanged` and `RpgLeveledUp`; never re-emits source events.
 * - **Atomic Gold→Bum Exchange:** Serialized by [exchangeMutex]; delegates validation to Wave 1B's
 *   [TimeBankEngine.exchangeGoldForBumMinutes] and credits [TimeBankRepository] first using
 *   idempotent `referenceId = "rpg:gold_exchange:<requestId>"` — NEVER debits Gold if Time Bank
 *   rejects or credits 0m.
 */
class RpgCoreCoordinator(
    private val preferencesStore: RpgPreferencesStore,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    private val timeBankRepository: TimeBankRepository,
    private val frictionConsequencePolicyProvider: suspend () -> FrictionConsequencePolicy = {
        FrictionConsequencePolicy()
    },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    private val entryIdGenerator: () -> String = { UUID.randomUUID().toString() },
    autoStartListener: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val effectiveRewardConfigProvider: (RpgRewardConfig) -> RpgRewardConfig = { it }
) {
    private val exchangeMutex = Mutex()

    val config: StateFlow<RpgRewardConfig> = preferencesStore.state
        .map { it.rewardConfig }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = RpgRewardConfig()
        )

    val snapshot: StateFlow<RpgCoreSnapshot> = preferencesStore.state
        .map { persisted ->
            RpgCoreEngine.computeSnapshot(
                entries = persisted.ledgerEntries,
                config = persisted.rewardConfig,
                localDateIso = localDateIsoFor(nowEpochMsProvider(), zoneIdProvider())
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = RpgCoreSnapshot.initial()
        )

    val syntheticSnapshot: StateFlow<RpgCoreSnapshot> = preferencesStore.syntheticState
        .map { persisted ->
            RpgCoreEngine.computeSnapshot(
                entries = persisted.ledgerEntries,
                config = persisted.rewardConfig,
                localDateIso = localDateIsoFor(nowEpochMsProvider(), zoneIdProvider())
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = RpgCoreSnapshot.initial()
        )

    init {
        if (autoStartListener) {
            scope.launch {
                eventBus.events.collect { event ->
                    handleEvent(event)
                }
            }
        }
    }

    /**
     * Handles a single incoming [HabitatEvent] deterministically.
     * Immediately returns [RpgAwardResult.SkippedDisabled] when `RPG_ENGINE` is OFF.
     */
    suspend fun handleEvent(event: HabitatEvent): RpgAwardResult {
        if (!isRpgEnabledProvider()) return RpgAwardResult.SkippedDisabled

        val zoneId = zoneIdProvider()
        val localDateIso = localDateIsoFor(event.timestampEpochMs, zoneId)
        val result: RpgAwardResult = when (event) {
            is HabitatEvent.TaskCompleted -> applyStandardAward(
                epochMs = event.timestampEpochMs,
                localDateIso = localDateIso,
                type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
                xpSelector = { it.taskCompleteXp },
                goldSelector = { it.taskCompleteGold },
                referenceId = "task:${event.taskId}",
                note = "Task completed"
            )

            is HabitatEvent.StudyProofEvaluated -> {
                if (!event.approved) return RpgAwardResult.SkippedDisabled
                val key = event.taskId?.takeIf { it.isNotBlank() } ?: event.timestampEpochMs.toString()
                applyStandardAward(
                    epochMs = event.timestampEpochMs,
                    localDateIso = localDateIso,
                    type = RpgLedgerEntryType.STUDY_PROOF_PASS_REWARD,
                    xpSelector = { it.studyProofPassXp },
                    goldSelector = { it.studyProofPassGold },
                    referenceId = "study_proof:$key",
                    note = "Study proof passed"
                )
            }

            is HabitatEvent.AnkiStageCleared -> {
                val normalized = event.stageId.trim().uppercase()
                when (normalized) {
                    "S1", "1", "STAGE1", "STAGE_1" -> applyStandardAward(
                        epochMs = event.timestampEpochMs,
                        localDateIso = localDateIso,
                        type = RpgLedgerEntryType.ANKI_STAGE1_REWARD,
                        xpSelector = { it.ankiStage1Xp },
                        goldSelector = { it.ankiStage1Gold },
                        referenceId = "anki:$localDateIso:s1",
                        note = "Anki Stage 1 (${event.reviewsCount} reviews)"
                    )
                    "S2", "2", "STAGE2", "STAGE_2" -> applyStandardAward(
                        epochMs = event.timestampEpochMs,
                        localDateIso = localDateIso,
                        type = RpgLedgerEntryType.ANKI_STAGE2_REWARD,
                        xpSelector = { it.ankiStage2Xp },
                        goldSelector = { it.ankiStage2Gold },
                        referenceId = "anki:$localDateIso:s2",
                        note = "Anki Stage 2 (${event.reviewsCount} reviews)"
                    )
                    else -> return RpgAwardResult.SkippedDisabled
                }
            }

            is HabitatEvent.WorkoutSynced -> applyStandardAward(
                epochMs = event.timestampEpochMs,
                localDateIso = localDateIso,
                type = RpgLedgerEntryType.WORKOUT_SYNC_REWARD,
                xpSelector = { it.workoutSyncXp },
                goldSelector = { it.workoutSyncGold },
                referenceId = "workout:${event.sessionId}",
                note = "Workout synced"
            )

            is HabitatEvent.GymPrLogged -> applyStandardAward(
                epochMs = event.timestampEpochMs,
                localDateIso = localDateIso,
                type = RpgLedgerEntryType.GYM_PR_REWARD,
                xpSelector = { it.gymPrBonusXp },
                goldSelector = { it.gymPrBonusGold },
                referenceId = "gym_pr:${event.sessionId}",
                note = "Gym PR logged (count=${event.prCount})"
            )

            is HabitatEvent.CronometerTargetReached -> applyStandardAward(
                epochMs = event.timestampEpochMs,
                localDateIso = localDateIso,
                type = RpgLedgerEntryType.CRONOMETER_TARGET_REWARD,
                xpSelector = { it.cronometerTargetXp },
                goldSelector = { it.cronometerTargetGold },
                referenceId = "cronometer:$localDateIso:${event.targetKey}",
                note = "Cronometer target reached (${event.targetKey})"
            )

            is HabitatEvent.FrictionGateBypassed -> {
                val policy = frictionConsequencePolicyProvider().sanitized()
                val refKey = "friction_bypass:${event.timestampEpochMs}:${event.reason.hashCode()}"
                preferencesStore.applyAwardAtomically(localDateIso) { state ->
                    RpgCoreEngine.buildFrictionPenaltyEntry(
                        existingEntries = state.ledgerEntries,
                        seenReferenceIds = state.seenReferenceIds,
                        config = effectiveRewardConfigProvider(state.rewardConfig),
                        entryId = entryIdGenerator(),
                        epochMs = event.timestampEpochMs,
                        localDateIso = localDateIso,
                        ruleId = event.reason.ifBlank { "FRICTION_GATE_BYPASSED" },
                        isEmergencyOverride = false,
                        suggestedGoldPenalty = policy.rpgGoldPenaltySuggested,
                        referenceId = refKey,
                        note = "Friction gate bypassed: ${event.reason}"
                    )
                }
            }

            is HabitatEvent.EmergencyOverrideUsed -> {
                val policy = frictionConsequencePolicyProvider().sanitized()
                val refKey = "emergency_override:${event.timestampEpochMs}:${event.scope}"
                preferencesStore.applyAwardAtomically(localDateIso) { state ->
                    RpgCoreEngine.buildFrictionPenaltyEntry(
                        existingEntries = state.ledgerEntries,
                        seenReferenceIds = state.seenReferenceIds,
                        config = effectiveRewardConfigProvider(state.rewardConfig),
                        entryId = entryIdGenerator(),
                        epochMs = event.timestampEpochMs,
                        localDateIso = localDateIso,
                        ruleId = event.scope.ifBlank { "EMERGENCY_OVERRIDE" },
                        isEmergencyOverride = true,
                        suggestedGoldPenalty = policy.rpgGoldPenaltySuggested,
                        referenceId = refKey,
                        note = "Emergency override: ${event.scope} (${event.reason})"
                    )
                }
            }

            else -> return RpgAwardResult.SkippedDisabled
        }

        if (result is RpgAwardResult.Applied) {
            emitRpgOutputs(result)
        }
        return result
    }

    /**
     * Explicit user-triggered atomic Gold → Bum Time exchange (`30 Gold -> +10m` default).
     * Never mints Bum Time passively; never charges Gold unless Time Bank credits successfully.
     */
    suspend fun exchangeGoldForBumMinutes(
        requestId: String,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): RpgGoldExchangeResult = exchangeMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock RpgGoldExchangeResult.Disabled
        val cleanReq = requestId.trim()
        if (cleanReq.isEmpty()) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected("Exchange requestId must not be blank.")
        }

        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val persisted = preferencesStore.currentState()
        val cfg = persisted.rewardConfig.sanitized()
        val refId = RpgCoreEngine.goldExchangeReferenceId(cleanReq)
        if (refId in persisted.seenReferenceIds || persisted.ledgerEntries.any { it.referenceId == refId }) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected("Duplicate exchange request '$cleanReq'.")
        }

        val currentSnapshot = RpgCoreEngine.computeSnapshot(persisted.ledgerEntries, cfg, localDateIso)
        val exchangePlanResult = RpgCoreEngine.buildGoldToBumExchange(
            snapshot = currentSnapshot,
            config = cfg,
            entryId = entryIdGenerator(),
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            requestId = cleanReq
        )
        val plan = when (exchangePlanResult) {
            is RpgGoldExchangeBuildResult.InsufficientGold ->
                return@withLock RpgGoldExchangeResult.InsufficientGold(
                    available = exchangePlanResult.available,
                    required = exchangePlanResult.required
                )
            is RpgGoldExchangeBuildResult.Ready -> exchangePlanResult.plan
        }

        // Delegate validation to Wave 1B TimeBankEngine.exchangeGoldForBumMinutes verbatim.
        val tbConfig = TimeBankConfig(
            goldExchangeCost = cfg.goldExchangeCost,
            goldExchangeRewardMinutes = cfg.goldExchangeRewardMinutes
        ).sanitized()
        val validation = TimeBankEngine.exchangeGoldForBumMinutes(
            goldAvailable = currentSnapshot.goldBalance,
            config = tbConfig,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            entryIdGenerator = entryIdGenerator
        )
        if (validation is GoldExchangeOutcome.Denied) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected(validation.reason)
        }
        val validated = validation as GoldExchangeOutcome.Success

        // Credit Time Bank FIRST with idempotent referenceId; debit Gold ONLY after success.
        val earnOutcome = try {
            timeBankRepository.earn(
                type = TimeBankEntryType.GOLD_EXCHANGE_EARN,
                category = TimeBankCategory.GOLD_EXCHANGE,
                requestedMinutes = validated.bumMinutesCredited,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId,
                note = validated.creditEntry.note,
                referenceId = plan.timeBankReferenceId,
                isSyntheticDev = false
            )
        } catch (ex: Exception) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected(
                ex.message ?: "Time Bank rejected Gold exchange."
            )
        }

        val totalValueDelivered =
            earnOutcome.creditedMinutes + earnOutcome.debtRepaidMinutes + earnOutcome.piggyDepositedMinutes
        if (earnOutcome.newEntry == null || totalValueDelivered <= 0) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected(
                earnOutcome.reason ?: "Time Bank credited 0m for Gold exchange."
            )
        }

        val appended = preferencesStore.appendEntry(plan.debitEntry, localDateIso)
        if (!appended) {
            return@withLock RpgGoldExchangeResult.TimeBankRejected("Duplicate exchange debit ignored.")
        }

        val nextPersisted = preferencesStore.currentState()
        val newSnapshot = RpgCoreEngine.computeSnapshot(nextPersisted.ledgerEntries, nextPersisted.rewardConfig, localDateIso)
        eventBus.tryEmit(
            HabitatEvent.RpgStatsChanged(
                entryType = plan.debitEntry.type.name,
                xpDelta = 0,
                goldDelta = plan.debitEntry.goldDelta,
                newLevel = newSnapshot.level,
                newGoldBalance = newSnapshot.goldBalance,
                referenceId = plan.timeBankReferenceId,
                timestampEpochMs = nowEpochMs,
                source = EventSource.RPG
            )
        )
        RpgGoldExchangeResult.Exchanged(
            goldSpent = plan.goldSpent,
            bumMinutesCredited = validated.bumMinutesCredited,
            timeBankReferenceId = plan.timeBankReferenceId,
            newSnapshot = newSnapshot
        )
    }

    /**
     * Clean hook for Wave 10B Boss Defeat, Wave 10C Chests, and Wave 11 Finance Dividends.
     */
    suspend fun awardCustom(
        type: RpgLedgerEntryType,
        baseXp: Int,
        baseGold: Int,
        hpDelta: Int = 0,
        manaDelta: Int = 0,
        referenceId: String,
        note: String = "",
        applyMultipliers: Boolean = true,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): RpgAwardResult {
        if (!isRpgEnabledProvider()) return RpgAwardResult.SkippedDisabled
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val result = preferencesStore.applyAwardAtomically(localDateIso) { state ->
            RpgCoreEngine.buildAwardEntry(
                existingEntries = state.ledgerEntries,
                seenReferenceIds = state.seenReferenceIds,
                config = effectiveRewardConfigProvider(state.rewardConfig),
                entryId = entryIdGenerator(),
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                type = type,
                baseXp = baseXp,
                baseGold = baseGold,
                hpDelta = hpDelta,
                manaDelta = manaDelta,
                referenceId = referenceId,
                note = note,
                applyMultipliers = applyMultipliers
            )
        }
        if (result is RpgAwardResult.Applied) emitRpgOutputs(result)
        return result
    }

    suspend fun updateRewardConfig(config: RpgRewardConfig) {
        preferencesStore.updateRewardConfig(config)
    }

    /** Resets ONLY RPG ledger state inside `habitat_rpg` DataStore. */
    suspend fun resetRpgProgress(nowEpochMs: Long = nowEpochMsProvider()) {
        preferencesStore.resetRpgProgress(nowEpochMs)
    }

    // --- Isolated Dev Lab synthetic helpers (zero real RPG or Time Bank mutation) ---

    suspend fun simulateRpgXpBurst(
        amount: Int = 150,
        gold: Int = 45,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val refId = "devlab:rpg:burst:$nowEpochMs:${entryIdGenerator()}"
        val res = preferencesStore.applySyntheticAward(localDateIso) { state ->
            RpgCoreEngine.buildAwardEntry(
                existingEntries = state.ledgerEntries,
                seenReferenceIds = state.seenReferenceIds,
                config = state.rewardConfig,
                entryId = entryIdGenerator(),
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                type = RpgLedgerEntryType.MANUAL_ADJUSTMENT_DEV,
                baseXp = amount.coerceAtLeast(0),
                baseGold = gold.coerceAtLeast(0),
                referenceId = refId,
                note = "Dev Lab synthetic XP/Gold burst",
                isSyntheticDev = true
            )
        }
        return when (res) {
            is RpgAwardResult.Applied -> DevLabActionResult.Success(
                summary = "Synthetic RPG burst: +${res.entry.xpDelta} XP, +${res.entry.goldDelta} Gold -> Lv.${res.newSnapshot.level} (${res.levelsGained} gained)",
                details = mapOf(
                    "level" to res.newSnapshot.level.toString(),
                    "levelsGained" to res.levelsGained.toString(),
                    "totalXp" to res.newSnapshot.totalXp.toString(),
                    "goldBalance" to res.newSnapshot.goldBalance.toString()
                )
            )
            is RpgAwardResult.SkippedDuplicate -> DevLabActionResult.Failed("Duplicate synthetic reference: ${res.referenceId}")
            RpgAwardResult.SkippedDisabled -> DevLabActionResult.Disabled()
        }
    }

    suspend fun simulateRpgGoldExchange(
        requestId: String = "devlab_${nowEpochMsProvider()}",
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val synthetic = preferencesStore.syntheticState.value
        val snap = RpgCoreEngine.computeSnapshot(synthetic.ledgerEntries, synthetic.rewardConfig, localDateIso)
        val build = RpgCoreEngine.buildGoldToBumExchange(
            snapshot = snap,
            config = synthetic.rewardConfig,
            entryId = entryIdGenerator(),
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            requestId = requestId,
            isSyntheticDev = true
        )
        return when (build) {
            is RpgGoldExchangeBuildResult.InsufficientGold -> DevLabActionResult.Success(
                summary = "Synthetic exchange denied: need ${build.required} Gold (have ${build.available})",
                details = mapOf(
                    "exchanged" to "false",
                    "availableGold" to build.available.toString(),
                    "requiredGold" to build.required.toString()
                )
            )
            is RpgGoldExchangeBuildResult.Ready -> {
                val ok = preferencesStore.appendSyntheticEntry(build.plan.debitEntry, localDateIso)
                if (!ok) {
                    DevLabActionResult.Failed("Duplicate synthetic exchange request '$requestId'")
                } else {
                    val updated = RpgCoreEngine.computeSnapshot(
                        preferencesStore.syntheticState.value.ledgerEntries,
                        preferencesStore.syntheticState.value.rewardConfig,
                        localDateIso
                    )
                    DevLabActionResult.Success(
                        summary = "Synthetic exchange: -${build.plan.goldSpent} Gold -> +${build.plan.bumMinutesCredited}m preview (real Time Bank untouched)",
                        details = mapOf(
                            "exchanged" to "true",
                            "goldSpent" to build.plan.goldSpent.toString(),
                            "bumMinutesPreview" to build.plan.bumMinutesCredited.toString(),
                            "remainingGold" to updated.goldBalance.toString()
                        )
                    )
                }
            }
        }
    }

    suspend fun simulateRpgFrictionPenalty(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = localDateIsoFor(nowEpochMs, zoneId)
        val policy = frictionConsequencePolicyProvider().sanitized()
        val refId = "devlab:rpg:penalty:$nowEpochMs:${entryIdGenerator()}"
        val res = preferencesStore.applySyntheticAward(localDateIso) { state ->
            RpgCoreEngine.buildFrictionPenaltyEntry(
                existingEntries = state.ledgerEntries,
                seenReferenceIds = state.seenReferenceIds,
                config = state.rewardConfig,
                entryId = entryIdGenerator(),
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                ruleId = "DEVLAB_SIMULATED_RULE_BREAK",
                isEmergencyOverride = false,
                suggestedGoldPenalty = policy.rpgGoldPenaltySuggested,
                referenceId = refId,
                note = "Dev Lab synthetic friction penalty",
                isSyntheticDev = true
            )
        }
        return when (res) {
            is RpgAwardResult.Applied -> DevLabActionResult.Success(
                summary = "Synthetic friction penalty: ${res.entry.goldDelta} Gold, ${res.entry.hpDelta} HP -> Gold=${res.newSnapshot.goldBalance}, HP=${res.newSnapshot.currentHp}/${res.newSnapshot.maxHp}",
                details = mapOf(
                    "goldDelta" to res.entry.goldDelta.toString(),
                    "hpDelta" to res.entry.hpDelta.toString(),
                    "goldBalance" to res.newSnapshot.goldBalance.toString(),
                    "currentHp" to res.newSnapshot.currentHp.toString(),
                    "isDowned" to res.newSnapshot.isDowned.toString()
                )
            )
            is RpgAwardResult.SkippedDuplicate -> DevLabActionResult.Failed("Duplicate synthetic penalty")
            RpgAwardResult.SkippedDisabled -> DevLabActionResult.Disabled()
        }
    }

    suspend fun clearSyntheticRpgState(): Int = preferencesStore.clearSyntheticRpgState()

    private suspend fun applyStandardAward(
        epochMs: Long,
        localDateIso: String,
        type: RpgLedgerEntryType,
        xpSelector: (RpgRewardConfig) -> Int,
        goldSelector: (RpgRewardConfig) -> Int,
        referenceId: String,
        note: String
    ): RpgAwardResult = preferencesStore.applyAwardAtomically(localDateIso) { state ->
        RpgCoreEngine.buildAwardEntry(
            existingEntries = state.ledgerEntries,
            seenReferenceIds = state.seenReferenceIds,
            config = effectiveRewardConfigProvider(state.rewardConfig),
            entryId = entryIdGenerator(),
            epochMs = epochMs,
            localDateIso = localDateIso,
            type = type,
            baseXp = xpSelector(state.rewardConfig),
            baseGold = goldSelector(state.rewardConfig),
            referenceId = referenceId,
            note = note
        )
    }

    private fun emitRpgOutputs(applied: RpgAwardResult.Applied) {
        eventBus.tryEmit(
            HabitatEvent.RpgStatsChanged(
                entryType = applied.entry.type.name,
                xpDelta = applied.entry.xpDelta,
                goldDelta = applied.entry.goldDelta,
                newLevel = applied.newSnapshot.level,
                newGoldBalance = applied.newSnapshot.goldBalance,
                referenceId = applied.entry.referenceId,
                timestampEpochMs = applied.entry.epochMs,
                source = EventSource.RPG
            )
        )
        if (applied.levelsGained > 0) {
            eventBus.tryEmit(
                HabitatEvent.RpgLeveledUp(
                    previousLevel = applied.previousSnapshot.level,
                    newLevel = applied.newSnapshot.level,
                    totalXp = applied.newSnapshot.totalXp,
                    timestampEpochMs = applied.entry.epochMs,
                    source = EventSource.RPG
                )
            )
        }
    }

    private fun localDateIsoFor(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
}
