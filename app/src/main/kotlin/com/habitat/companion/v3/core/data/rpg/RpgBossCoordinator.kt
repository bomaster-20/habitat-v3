package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.friction.FrictionRepository
import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.friction.FrictionGateSession
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.friction.FrictionSeverity
import com.habitat.companion.v3.core.domain.friction.RuleBreakRecord
import com.habitat.companion.v3.core.domain.rpg.ActiveBossState
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.BossDamageOutcome
import com.habitat.companion.v3.core.domain.rpg.BossDamageRecord
import com.habitat.companion.v3.core.domain.rpg.BossDamageSource
import com.habitat.companion.v3.core.domain.rpg.BossDeleteResult
import com.habitat.companion.v3.core.domain.rpg.BossEngine
import com.habitat.companion.v3.core.domain.rpg.BossRetaliationOutcome
import com.habitat.companion.v3.core.domain.rpg.BossRosterSnapshot
import com.habitat.companion.v3.core.domain.rpg.BossStatus
import com.habitat.companion.v3.core.domain.rpg.BossStoryPackParser
import com.habitat.companion.v3.core.domain.rpg.DefaultBossCatalog
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.StoryPackImportResult
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/**
 * Process-scoped Wave 10B Boss Coordinator subscribing directly to [HabitatEventBus]
 * (zero edits to `HabitatSpokeCoordinator` or `RpgCoreCoordinator`).
 *
 * Guarantees:
 * - **Opt-In Gate:** Strictly no-ops while `HabitatModuleId.RPG_ENGINE` is `false`.
 * - **Idempotent Dual Bounties:** Credits `BOSS_DEFEAT_REWARD` via `RpgCoreCoordinator.awardCustom`
 *   and `BOSS_DEFEAT_EARN` via `TimeBankRepository.earn` strictly once per boss ID / cycle.
 * - **Friction-Gated Deletion:** Deleting/skipping an active boss requires a verified
 *   `FrictionRuleId.DELETE_BOSS` (`SEVERE`) [RuleBreakRecord].
 * - **Loop-Free:** Emits `BossDamaged` / `BossDefeated` only; never re-emits source spoke events.
 */
class RpgBossCoordinator(
    private val preferencesStore: BossPreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val timeBankRepository: TimeBankRepository,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    private val frictionRepository: FrictionRepository? = null,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    autoStartListener: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val effectiveBossConfigProvider: (BossConfig) -> BossConfig = { it }
) {
    private val actionMutex = Mutex()

    val snapshot: StateFlow<BossRosterSnapshot> = preferencesStore.state
        .map { persisted ->
            BossEngine.buildSnapshot(
                pack = persisted.effectivePack(),
                activeBoss = persisted.activeBossState,
                defeatedBossIds = persisted.defeatedBossIds,
                prestigeCycle = persisted.prestigeCycle,
                lastRetaliationDateIso = persisted.lastRetaliationDateIso,
                recentDamageLog = persisted.recentDamageLog
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = BossEngine.buildSnapshot(
                pack = DefaultBossCatalog.defaultPack,
                activeBoss = null,
                defeatedBossIds = emptySet(),
                prestigeCycle = 0,
                lastRetaliationDateIso = null,
                recentDamageLog = emptyList()
            )
        )

    val syntheticSnapshot: StateFlow<BossRosterSnapshot> = preferencesStore.syntheticState
        .map { persisted ->
            BossEngine.buildSnapshot(
                pack = persisted.effectivePack(),
                activeBoss = persisted.activeBossState,
                defeatedBossIds = persisted.defeatedBossIds,
                prestigeCycle = persisted.prestigeCycle,
                lastRetaliationDateIso = persisted.lastRetaliationDateIso,
                recentDamageLog = persisted.recentDamageLog
            )
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = BossEngine.buildSnapshot(
                pack = DefaultBossCatalog.defaultPack,
                activeBoss = null,
                defeatedBossIds = emptySet(),
                prestigeCycle = 0,
                lastRetaliationDateIso = null,
                recentDamageLog = emptyList()
            )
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

    suspend fun ensureRosterInitialized(nowEpochMs: Long = nowEpochMsProvider()): ActiveBossState? =
        actionMutex.withLock {
            if (!isRpgEnabledProvider()) return@withLock null
            preferencesStore.mutateAtomically { current ->
                if (current.activeBossState != null) {
                    current to current.activeBossState
                } else {
                    val initialized = BossEngine.initializeRoster(
                        pack = current.effectivePack(),
                        nowEpochMs = nowEpochMs,
                        prestigeCycle = current.prestigeCycle,
                        config = current.config
                    )
                    current.copy(activeBossState = initialized) to initialized
                }
            }
        }

    /**
     * Handles incoming [HabitatEvent]s deterministically. Strictly no-ops when `RPG_ENGINE` is OFF.
     */
    suspend fun handleEvent(event: HabitatEvent): BossDamageOutcome {
        if (!isRpgEnabledProvider()) return BossDamageOutcome.NoActiveBoss
        val zoneId = zoneIdProvider()
        val localDateIso = localDateIsoFor(event.timestampEpochMs, zoneId)

        return when (event) {
            is HabitatEvent.TaskCompleted -> applyDamageFromSource(
                source = BossDamageSource.TASK_COMPLETE,
                referenceId = "task:${event.taskId}",
                note = "Task completed",
                nowEpochMs = event.timestampEpochMs,
                zoneId = zoneId
            )

            is HabitatEvent.StudyProofEvaluated -> {
                if (!event.approved) return BossDamageOutcome.IgnoredInvalid
                val key = event.taskId?.takeIf { it.isNotBlank() } ?: event.timestampEpochMs.toString()
                applyDamageFromSource(
                    source = BossDamageSource.STUDY_PROOF_PASS,
                    referenceId = "study_proof:$key",
                    note = "Study proof passed",
                    nowEpochMs = event.timestampEpochMs,
                    zoneId = zoneId
                )
            }

            is HabitatEvent.AnkiStageCleared -> {
                val normalized = event.stageId.trim().uppercase()
                val source = when (normalized) {
                    "S1", "1", "STAGE1", "STAGE_1" -> BossDamageSource.ANKI_STAGE1
                    "S2", "2", "STAGE2", "STAGE_2" -> BossDamageSource.ANKI_STAGE2
                    else -> return BossDamageOutcome.IgnoredInvalid
                }
                val suffix = if (source == BossDamageSource.ANKI_STAGE1) "s1" else "s2"
                applyDamageFromSource(
                    source = source,
                    referenceId = "anki:$localDateIso:$suffix",
                    note = "Anki $suffix cleared (${event.reviewsCount})",
                    nowEpochMs = event.timestampEpochMs,
                    zoneId = zoneId
                )
            }

            is HabitatEvent.WorkoutSynced -> applyDamageFromSource(
                source = BossDamageSource.WORKOUT_SYNC,
                referenceId = "workout:${event.sessionId}",
                note = "Workout synced",
                nowEpochMs = event.timestampEpochMs,
                zoneId = zoneId
            )

            is HabitatEvent.GymPrLogged -> applyDamageFromSource(
                source = BossDamageSource.GYM_PR,
                referenceId = "gym_pr:${event.sessionId}",
                note = "Gym PR logged (count=${event.prCount})",
                nowEpochMs = event.timestampEpochMs,
                zoneId = zoneId
            )

            is HabitatEvent.CronometerTargetReached -> applyDamageFromSource(
                source = BossDamageSource.CRONOMETER_TARGET,
                referenceId = "cronometer:$localDateIso:${event.targetKey}",
                note = "Cronometer target (${event.targetKey})",
                nowEpochMs = event.timestampEpochMs,
                zoneId = zoneId
            )

            is HabitatEvent.ExamWindowChanged -> {
                if (event.active) {
                    val windowKey = event.label?.trim()?.takeIf { it.isNotEmpty() } ?: "exam_$localDateIso"
                    promoteActiveBossForExamWeek(windowKey, event.timestampEpochMs)
                }
                BossDamageOutcome.IgnoredInvalid
            }

            else -> BossDamageOutcome.IgnoredInvalid
        }
    }

    suspend fun applyDamageFromSource(
        source: BossDamageSource,
        referenceId: String,
        note: String = "",
        damageOverride: Int? = null,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): BossDamageOutcome = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock BossDamageOutcome.NoActiveBoss

        var prestigeCycleSnapshot = 0
        val outcome = preferencesStore.mutateAtomically { current ->
            prestigeCycleSnapshot = current.prestigeCycle
            val active = current.activeBossState ?: BossEngine.initializeRoster(
                pack = current.effectivePack(),
                nowEpochMs = nowEpochMs,
                prestigeCycle = current.prestigeCycle,
                config = current.config
            )
            if (active == null) return@mutateAtomically current to BossDamageOutcome.NoActiveBoss

            val effectiveCfg = effectiveBossConfigProvider(current.config)
            val dmg = (damageOverride ?: BossEngine.damageForSource(source, effectiveCfg)).coerceAtLeast(0)
            val result = BossEngine.applyDamage(
                state = active,
                seenDamageRefs = current.seenDamageRefs,
                source = source,
                rawDamage = dmg,
                referenceId = referenceId,
                nowEpochMs = nowEpochMs,
                config = effectiveCfg
            )
            if (result is BossDamageOutcome.Damaged) {
                val logEntry = BossDamageRecord(
                    referenceId = referenceId.trim(),
                    source = source,
                    damageAmount = result.appliedDamage,
                    epochMs = nowEpochMs,
                    note = note
                )
                val next = current.copy(
                    activeBossState = result.state,
                    recentDamageLog = current.recentDamageLog + logEntry,
                    seenDamageRefs = current.seenDamageRefs + referenceId.trim()
                )
                next to result
            } else {
                current to result
            }
        }

        if (outcome is BossDamageOutcome.Damaged) {
            eventBus.tryEmit(
                HabitatEvent.BossDamaged(
                    bossId = outcome.state.bossId,
                    damageDealt = outcome.appliedDamage,
                    remainingHp = outcome.newHp,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
            if (outcome.defeatedNow || outcome.state.status == BossStatus.DEFEATED) {
                settleDefeatBountiesAndAdvanceLocked(
                    defeatedState = outcome.state,
                    prestigeCycle = prestigeCycleSnapshot,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId
                )
            }
        }
        outcome
    }

    suspend fun promoteActiveBossForExamWeek(
        examWindowKey: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): Boolean = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock false
        preferencesStore.mutateAtomically { current ->
            if (!current.config.autoPromoteMegaBossOnExamWeek) {
                return@mutateAtomically current to false
            }
            val active = current.activeBossState ?: BossEngine.initializeRoster(
                pack = current.effectivePack(),
                nowEpochMs = nowEpochMs,
                prestigeCycle = current.prestigeCycle,
                config = current.config
            ) ?: return@mutateAtomically current to false

            val promo = BossEngine.promoteToMegaBoss(
                state = active,
                examWindowKey = examWindowKey,
                prestigeCycle = current.prestigeCycle,
                config = current.config
            ) ?: return@mutateAtomically current to false

            if (promo.promotedNow) {
                current.copy(activeBossState = promo.state) to true
            } else {
                current to false
            }
        }
    }

    /**
     * Once-per-local-day missed-habit retaliation dealing HP damage only (ZERO Time Bank penalty).
     */
    suspend fun evaluateMissedHabitRetaliation(
        missedHabitCount: Int,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): BossRetaliationOutcome = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock BossRetaliationOutcome.SkippedZeroMissed
        val todayIso = localDateIsoFor(nowEpochMs, zoneId)
        val current = preferencesStore.currentState()
        val outcome = BossEngine.evaluateMissedHabitRetaliation(
            missedHabitCount = missedHabitCount,
            lastRetaliationDateIso = current.lastRetaliationDateIso,
            todayDateIso = todayIso,
            config = current.config
        )
        if (outcome is BossRetaliationOutcome.Applied) {
            val award = rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.HP_DAMAGE,
                baseXp = 0,
                baseGold = 0,
                hpDelta = -outcome.hpDamage,
                manaDelta = 0,
                referenceId = "habit_retaliation:$todayIso",
                note = "Missed habit retaliation (${outcome.missedCount} missed)",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (award is RpgAwardResult.Applied || award is RpgAwardResult.SkippedDuplicate) {
                preferencesStore.mutateAtomically { latest ->
                    latest.copy(lastRetaliationDateIso = todayIso) to Unit
                }
            }
        }
        outcome
    }

    /** Starts the mandatory Wave 1B `SEVERE` `DELETE_BOSS` Friction Gate session. */
    suspend fun requestDeleteActiveBossCheck(
        nowEpochMs: Long = nowEpochMsProvider(),
        seed: Long = nowEpochMs
    ): FrictionGateSession {
        val repo = frictionRepository
            ?: error("FrictionRepository is required to start the DELETE_BOSS friction gate.")
        return repo.startGateSession(
            ruleId = FrictionRuleId.DELETE_BOSS,
            severity = FrictionSeverity.SEVERE,
            nowEpochMs = nowEpochMs,
            seed = seed
        )
    }

    /**
     * Deletes/skips the active boss ONLY when supplied a verified `SEVERE` `DELETE_BOSS`
     * [RuleBreakRecord] with a typed verifier confession. Zero silent skip/delete exists.
     */
    suspend fun confirmDeleteActiveBossWithFrictionRecord(
        record: RuleBreakRecord,
        nowEpochMs: Long = nowEpochMsProvider()
    ): BossDeleteResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) {
            return@withLock BossDeleteResult.Rejected("RPG_ENGINE is disabled.")
        }
        if (record.ruleId != FrictionRuleId.DELETE_BOSS || record.severity != FrictionSeverity.SEVERE) {
            return@withLock BossDeleteResult.Rejected("Active boss deletion requires a SEVERE DELETE_BOSS friction record.")
        }
        if (record.typedQuoteUsed.isNullOrBlank()) {
            return@withLock BossDeleteResult.Rejected("DELETE_BOSS requires a verified typed confession.")
        }
        preferencesStore.mutateAtomically { current ->
            val active = current.activeBossState
                ?: return@mutateAtomically current to BossDeleteResult.Rejected("No active boss to delete.")
            val nextActive = BossEngine.advanceAfterDefeat(
                pack = current.effectivePack(),
                defeatedBossId = active.bossId,
                defeatedIds = current.defeatedBossIds,
                prestigeCycle = current.prestigeCycle,
                nowEpochMs = nowEpochMs,
                config = current.config
            )
            val updatedDefeated = current.defeatedBossIds + active.bossId
            val allCleared = nextActive == null
            val nextState = current.copy(
                activeBossState = nextActive,
                defeatedBossIds = updatedDefeated
            )
            nextState to BossDeleteResult.Deleted(
                deletedBossId = active.bossId,
                nextActiveBoss = nextActive,
                allBossesCompleted = allCleared
            )
        }
    }

    suspend fun importStoryPackJson(
        rawJson: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): StoryPackImportResult = actionMutex.withLock {
        val parsed = BossStoryPackParser.parse(rawJson)
        if (parsed is StoryPackImportResult.Valid) {
            preferencesStore.mutateAtomically { current ->
                val freshBoss = BossEngine.initializeRoster(
                    pack = parsed.pack,
                    nowEpochMs = nowEpochMs,
                    prestigeCycle = 0,
                    config = current.config
                )
                current.copy(
                    customStoryPack = parsed.pack,
                    activeBossState = freshBoss,
                    defeatedBossIds = emptySet(),
                    prestigeCycle = 0,
                    recentDamageLog = emptyList(),
                    seenDamageRefs = emptySet()
                ) to Unit
            }
        }
        parsed
    }

    suspend fun resetToDefaultCatalog(nowEpochMs: Long = nowEpochMsProvider()) = actionMutex.withLock {
        preferencesStore.mutateAtomically { current ->
            val freshBoss = BossEngine.initializeRoster(
                pack = DefaultBossCatalog.defaultPack,
                nowEpochMs = nowEpochMs,
                prestigeCycle = 0,
                config = current.config
            )
            current.copy(
                customStoryPack = null,
                activeBossState = freshBoss,
                defeatedBossIds = emptySet(),
                prestigeCycle = 0,
                recentDamageLog = emptyList(),
                seenDamageRefs = emptySet()
            ) to Unit
        }
    }

    suspend fun startNextPrestigeCycle(nowEpochMs: Long = nowEpochMsProvider()): ActiveBossState? =
        actionMutex.withLock {
            preferencesStore.mutateAtomically { current ->
                val (nextCycle, firstBoss) = BossEngine.startNextPrestigeCycle(
                    pack = current.effectivePack(),
                    currentPrestigeCycle = current.prestigeCycle,
                    nowEpochMs = nowEpochMs,
                    config = current.config
                )
                current.copy(
                    prestigeCycle = nextCycle,
                    activeBossState = firstBoss,
                    defeatedBossIds = emptySet()
                ) to firstBoss
            }
        }

    suspend fun updateConfig(config: BossConfig) {
        preferencesStore.updateConfig(config)
    }

    suspend fun resetBossProgress(nowEpochMs: Long = nowEpochMsProvider()) {
        preferencesStore.resetBossProgress(nowEpochMs)
    }

    // --- Isolated in-memory Dev Lab helpers (zero real boss, RPG, or Time Bank mutation) ---

    suspend fun simulateBossDamage(
        source: BossDamageSource = BossDamageSource.MANUAL_DEV,
        damageOverride: Int? = null,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val outcome = preferencesStore.mutateSynthetic { current ->
            val active = current.activeBossState ?: BossEngine.initializeRoster(
                pack = current.effectivePack(),
                nowEpochMs = nowEpochMs,
                prestigeCycle = current.prestigeCycle,
                config = current.config
            ) ?: return@mutateSynthetic current to BossDamageOutcome.NoActiveBoss

            val dmg = (damageOverride ?: BossEngine.damageForSource(source, current.config)).coerceAtLeast(1)
            val ref = "devlab:boss:dmg:$nowEpochMs:${current.recentDamageLog.size}"
            val res = BossEngine.applyDamage(active, current.seenDamageRefs, source, dmg, ref, nowEpochMs, current.config)
            if (res is BossDamageOutcome.Damaged) {
                val nextActive = if (res.defeatedNow) {
                    BossEngine.advanceAfterDefeat(
                        pack = current.effectivePack(),
                        defeatedBossId = res.state.bossId,
                        defeatedIds = current.defeatedBossIds,
                        prestigeCycle = current.prestigeCycle,
                        nowEpochMs = nowEpochMs,
                        config = current.config
                    )
                } else {
                    res.state
                }
                val nextDefeated = if (res.defeatedNow) current.defeatedBossIds + res.state.bossId else current.defeatedBossIds
                val logEntry = BossDamageRecord(ref, source, res.appliedDamage, nowEpochMs, "Dev Lab synthetic")
                current.copy(
                    activeBossState = nextActive,
                    defeatedBossIds = nextDefeated,
                    recentDamageLog = current.recentDamageLog + logEntry,
                    seenDamageRefs = current.seenDamageRefs + ref
                ) to res
            } else {
                current to res
            }
        }
        return when (outcome) {
            is BossDamageOutcome.Damaged -> DevLabActionResult.Success(
                summary = "Synthetic boss hit (${outcome.appliedDamage} dmg): ${outcome.state.definition.name} ${outcome.newHp}/${outcome.state.effectiveMaxHp} (defeated=${outcome.defeatedNow})",
                details = mapOf(
                    "bossId" to outcome.state.bossId,
                    "appliedDamage" to outcome.appliedDamage.toString(),
                    "remainingHp" to outcome.newHp.toString(),
                    "defeatedNow" to outcome.defeatedNow.toString()
                )
            )
            else -> DevLabActionResult.Failed("No synthetic boss available.")
        }
    }

    suspend fun simulateMegaBossPromotion(
        examWindowKey: String = "devlab_exam_week",
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val result = preferencesStore.mutateSynthetic { current ->
            val active = current.activeBossState ?: BossEngine.initializeRoster(
                pack = current.effectivePack(),
                nowEpochMs = nowEpochMs,
                prestigeCycle = current.prestigeCycle,
                config = current.config
            ) ?: return@mutateSynthetic current to null
            val promo = BossEngine.promoteToMegaBoss(active, examWindowKey, current.prestigeCycle, current.config)
                ?: return@mutateSynthetic current to null
            current.copy(activeBossState = promo.state) to promo
        } ?: return DevLabActionResult.Failed("Unable to promote synthetic boss.")
        return DevLabActionResult.Success(
            summary = "Synthetic Mega-Boss promo (promotedNow=${result.promotedNow}): ${result.state.currentHp}/${result.state.effectiveMaxHp} HP, TB=${result.state.effectiveTimeBankRewardMinutes}m",
            details = mapOf(
                "promotedNow" to result.promotedNow.toString(),
                "effectiveTier" to result.state.effectiveTier.name,
                "effectiveMaxHp" to result.state.effectiveMaxHp.toString(),
                "currentHp" to result.state.currentHp.toString(),
                "timeBankRewardMinutes" to result.state.effectiveTimeBankRewardMinutes.toString()
            )
        )
    }

    suspend fun simulateStoryPackImport(
        sampleJson: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult = when (val parsed = BossStoryPackParser.parse(sampleJson)) {
        is StoryPackImportResult.Valid -> {
            preferencesStore.mutateSynthetic { current ->
                val fresh = BossEngine.initializeRoster(parsed.pack, nowEpochMs, 0, current.config)
                current.copy(customStoryPack = parsed.pack, activeBossState = fresh, defeatedBossIds = emptySet()) to Unit
            }
            DevLabActionResult.Success(
                summary = "Validated synthetic pack '${parsed.pack.packTitle}' (${parsed.pack.bosses.size} boss(es), ${parsed.warnings.size} warning(s))",
                details = mapOf(
                    "packId" to parsed.pack.packId,
                    "bossCount" to parsed.pack.bosses.size.toString(),
                    "warningsCount" to parsed.warnings.size.toString()
                )
            )
        }
        is StoryPackImportResult.Invalid -> DevLabActionResult.Failed(parsed.reason)
    }

    suspend fun simulateMissedHabitRetaliation(
        missedCount: Int = 3,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val todayIso = localDateIsoFor(nowEpochMs, zoneId)
        val outcome = preferencesStore.mutateSynthetic { current ->
            val res = BossEngine.evaluateMissedHabitRetaliation(
                missedHabitCount = missedCount,
                lastRetaliationDateIso = current.lastRetaliationDateIso,
                todayDateIso = todayIso,
                config = current.config
            )
            val next = if (res is BossRetaliationOutcome.Applied) current.copy(lastRetaliationDateIso = todayIso) else current
            next to res
        }
        return when (outcome) {
            is BossRetaliationOutcome.Applied -> DevLabActionResult.Success(
                summary = "Synthetic retaliation: ${outcome.missedCount} missed -> -${outcome.hpDamage} HP (capped at 25/day, zero Time Bank penalty)",
                details = mapOf(
                    "missedCount" to outcome.missedCount.toString(),
                    "hpDamage" to outcome.hpDamage.toString(),
                    "localDateIso" to outcome.localDateIso
                )
            )
            BossRetaliationOutcome.SkippedAlreadyRetaliatedToday ->
                DevLabActionResult.Success("Already retaliated today ($todayIso).", mapOf("skipped" to "already_today"))
            BossRetaliationOutcome.SkippedZeroMissed ->
                DevLabActionResult.Success("Zero missed habits — zero retaliation.", mapOf("skipped" to "zero_missed"))
        }
    }

    suspend fun clearSyntheticBossState(): Int = preferencesStore.clearSyntheticBossState()

    private suspend fun settleDefeatBountiesAndAdvanceLocked(
        defeatedState: ActiveBossState,
        prestigeCycle: Int,
        nowEpochMs: Long,
        zoneId: ZoneId
    ) {
        val rpgRef = BossEngine.bountyRpgReferenceId(defeatedState.bossId, prestigeCycle)
        val tbRef = BossEngine.bountyTimeBankReferenceId(defeatedState.bossId, prestigeCycle)

        var rpgAwarded = defeatedState.bountyRpgAwarded
        if (!rpgAwarded) {
            val rpgResult = rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.BOSS_DEFEAT_REWARD,
                baseXp = defeatedState.effectiveXpReward,
                baseGold = defeatedState.effectiveGoldReward,
                referenceId = rpgRef,
                note = "Defeated ${defeatedState.definition.name}",
                applyMultipliers = true,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (rpgResult is RpgAwardResult.Applied || rpgResult is RpgAwardResult.SkippedDuplicate) {
                rpgAwarded = true
            }
        }

        var tbAwarded = defeatedState.bountyTimeBankAwarded
        val tbMinutes = defeatedState.effectiveTimeBankRewardMinutes
        if (!tbAwarded && tbMinutes > 0) {
            val existingTbEntries = timeBankRepository.observeEntries().first()
            val alreadyInTb = existingTbEntries.any { it.referenceId == tbRef && !it.isSyntheticDev }
            if (!alreadyInTb) {
                timeBankRepository.earn(
                    type = TimeBankEntryType.BOSS_DEFEAT_EARN,
                    category = TimeBankCategory.BOSS,
                    requestedMinutes = tbMinutes,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId,
                    note = "Boss defeated: ${defeatedState.definition.name}",
                    referenceId = tbRef,
                    isSyntheticDev = false
                )
            }
            tbAwarded = true
        }

        preferencesStore.mutateAtomically { current ->
            val updatedDefeatedIds = current.defeatedBossIds + defeatedState.bossId
            val nextBoss = BossEngine.advanceAfterDefeat(
                pack = current.effectivePack(),
                defeatedBossId = defeatedState.bossId,
                defeatedIds = current.defeatedBossIds,
                prestigeCycle = current.prestigeCycle,
                nowEpochMs = nowEpochMs,
                config = current.config
            )
            current.copy(
                activeBossState = nextBoss,
                defeatedBossIds = updatedDefeatedIds
            ) to Unit
        }

        eventBus.tryEmit(
            HabitatEvent.BossDefeated(
                bossId = defeatedState.bossId,
                bossName = defeatedState.definition.name,
                unlockedThemeIds = emptySet(),
                timestampEpochMs = nowEpochMs,
                source = EventSource.RPG
            )
        )
    }

    private fun localDateIsoFor(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
}
