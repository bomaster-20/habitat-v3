package com.habitat.companion.v3.core.data.synergy

import com.habitat.companion.v3.core.data.rpg.RpgBossCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCombatCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCoreCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgDungeonCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgShopCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgSkillTreeCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgWrappedCoordinator
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.calendar.CalendarDomainEngine
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetAndDedupEngine
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.shop.RpgCombinedModifierSnapshot
import com.habitat.companion.v3.core.domain.synergy.SynergyActivationRecord
import com.habitat.companion.v3.core.domain.synergy.SynergyDiscoveryEntry
import com.habitat.companion.v3.core.domain.synergy.SynergyEvaluationResult
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyInputSnapshot
import com.habitat.companion.v3.core.domain.synergy.SynergyLiveEvaluator
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergySnapshot
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import com.habitat.companion.v3.integration.anki.AnkiPreferencesStore
import com.habitat.companion.v3.integration.calendar.CalendarPreferencesStore
import com.habitat.companion.v3.integration.curbox.CurboxPreferencesStore
import com.habitat.companion.v3.integration.financealerts.FinancePreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessPreferencesStore
import com.habitat.companion.v3.integration.healthconnect.HealthPreferencesStore
import com.habitat.companion.v3.integration.tasks.TasksPreferencesStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Process-scoped Wave 11 Cross-Module Synergy Orchestrator (`habitat_synergy`).
 *
 * Strict architectural invariants:
 * - **1-Hop Loop Safety:** Ignores self-emitted `SynergyTriggered`, `SynergyUnlocked`, and
 *   `WrappedGenerated` events; deduplicates every activation via bounded FIFO `seenSynergyRefs` (`500`).
 * - **Dual-Endpoint Opt-In Gating:** Required modules are checked inside [SynergyLiveEvaluator]
 *   on every pass; disabled synergies emit zero rewards and zero buffs.
 * - **Anti-Compound Pure Composition:** Exposes read-only `effective*Config(base)` helpers without
 *   ever mutating any upstream coordinator's persisted base config.
 * - **Zero Gambling Coupling:** Never reads, writes, or applies multipliers to `RpgGamblingCoordinator`.
 *   All synergy XP/Gold bonuses pass `applyMultipliers = false`.
 */
class HabitatSynergyCoordinator(
    private val preferencesStore: SynergyPreferencesStore,
    private val eventBus: HabitatEventBus,
    private val enabledModulesProvider: () -> Set<HabitatModuleId>,
    private val ankiPreferencesStore: AnkiPreferencesStore? = null,
    private val calendarPreferencesStore: CalendarPreferencesStore? = null,
    private val curboxPreferencesStore: CurboxPreferencesStore? = null,
    private val tasksPreferencesStore: TasksPreferencesStore? = null,
    private val healthPreferencesStore: HealthPreferencesStore? = null,
    private val fitnessPreferencesStore: FitnessPreferencesStore? = null,
    private val financePreferencesStore: FinancePreferencesStore? = null,
    private val rpgCoreCoordinator: RpgCoreCoordinator? = null,
    private val rpgBossCoordinator: RpgBossCoordinator? = null,
    private val rpgDungeonCoordinator: RpgDungeonCoordinator? = null,
    private val rpgCombatCoordinator: RpgCombatCoordinator? = null,
    private val rpgSkillTreeCoordinator: RpgSkillTreeCoordinator? = null,
    private val rpgShopCoordinator: RpgShopCoordinator? = null,
    private val rpgWrappedCoordinator: RpgWrappedCoordinator? = null,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    autoStartListener: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val evalMutex = Mutex()
    private val liveSignals = MutableStateFlow(TransientEventSignals())

    private data class TransientEventSignals(
        val curboxFocusActive: Boolean = false,
        val lanSyncRecentMerge: Boolean = false,
        val examWindowActiveOverride: Boolean? = null,
        val examWindowLabelOverride: String? = null,
        val calendarAutoPassActive: Boolean = false,
        val gymPrCountToday: Int = 0,
        val lastPrDateIso: String? = null
    )

    private val _snapshot = MutableStateFlow(SynergySnapshot())
    val snapshot: StateFlow<SynergySnapshot> = combine(
        preferencesStore.state,
        _snapshot
    ) { persisted, live ->
        val statuses = if (persisted.lastStatusesById.isNotEmpty()) {
            SynergyId.entries.associateWith {
                persisted.lastStatusesById[it] ?: SynergyRuntimeStatus.MODULE_DISABLED
            }
        } else {
            live.statusesById
        }
        val cards = live.infographicCards.ifEmpty {
            SynergyLiveEvaluator.buildInfographicCards(
                statuses = statuses,
                buffs = persisted.lastActiveBuffs,
                input = SynergyInputSnapshot(enabledModules = enabledModulesProvider()),
                discoveredCount = persisted.discoveredEntries.size
            )
        }
        SynergySnapshot(
            statusesById = statuses,
            activeBuffs = persisted.lastActiveBuffs.sanitized(),
            discoveredCount = persisted.discoveredEntries.size,
            totalSynergies = SynergyId.entries.size,
            discoveredEntries = persisted.discoveredEntries,
            recentActivations = persisted.recentActivations,
            stagedVoiceCandidates = persisted.stagedVoiceCandidates,
            infographicCards = cards,
            lastEvaluatedEpochMs = persisted.lastEvaluatedEpochMs,
            lastDiffKey = persisted.lastDiffKey
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SynergySnapshot()
    )

    private val _syntheticCards = MutableStateFlow(emptyList<com.habitat.companion.v3.core.domain.synergy.SynergyInfographicCard>())
    val syntheticSnapshot: StateFlow<SynergySnapshot> = combine(
        preferencesStore.syntheticState,
        _syntheticCards
    ) { persisted, cards ->
        val statuses = SynergyId.entries.associateWith {
            persisted.lastStatusesById[it] ?: SynergyRuntimeStatus.MODULE_DISABLED
        }
        SynergySnapshot(
            statusesById = statuses,
            activeBuffs = persisted.lastActiveBuffs.sanitized(),
            discoveredCount = persisted.discoveredEntries.size,
            totalSynergies = SynergyId.entries.size,
            discoveredEntries = persisted.discoveredEntries,
            recentActivations = persisted.recentActivations,
            stagedVoiceCandidates = persisted.stagedVoiceCandidates,
            infographicCards = cards,
            lastEvaluatedEpochMs = persisted.lastEvaluatedEpochMs,
            lastDiffKey = persisted.lastDiffKey
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SynergySnapshot()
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
     * Handles a single [HabitatEvent] with strict 1-hop loop safety.
     * Returns `null` when ignored (self-emitted event or no state change).
     */
    suspend fun handleEvent(event: HabitatEvent): SynergyEvaluationResult? {
        if (SynergyLiveEvaluator.isSelfEmittedEvent(event)) return null
        val zoneId = zoneIdProvider()
        val localDateIso = Instant.ofEpochMilli(event.timestampEpochMs).atZone(zoneId).toLocalDate().toString()
        updateTransientSignals(event, localDateIso)
        return evaluateNow(nowEpochMs = event.timestampEpochMs, zoneId = zoneId)
    }

    private fun updateTransientSignals(event: HabitatEvent, localDateIso: String) {
        val current = liveSignals.value
        val next = when (event) {
            is HabitatEvent.CurboxFocusChanged ->
                current.copy(curboxFocusActive = event.active)
            is HabitatEvent.LanSyncMerged ->
                current.copy(lanSyncRecentMerge = true)
            is HabitatEvent.ExamWindowChanged ->
                current.copy(
                    examWindowActiveOverride = event.active,
                    examWindowLabelOverride = event.label
                )
            is HabitatEvent.MovieWindowDetected ->
                current.copy(
                    calendarAutoPassActive = event.timestampEpochMs in event.startEpochMs..event.endEpochMs
                )
            is HabitatEvent.GymPrLogged -> {
                val baseCount = if (current.lastPrDateIso == localDateIso) current.gymPrCountToday else 0
                current.copy(
                    gymPrCountToday = baseCount + event.prCount.coerceAtLeast(1),
                    lastPrDateIso = localDateIso
                )
            }
            else -> current
        }
        if (next != current) liveSignals.value = next
    }

    /**
     * Evaluates all 7 synergies against current read-only upstream snapshots.
     * Serialized by [evalMutex] and deduplicated via SHA-256 `lastDiffKey`.
     */
    suspend fun evaluateNow(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): SynergyEvaluationResult = evalMutex.withLock {
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val localDateIso = localDate.toString()
        val input = assembleReadOnlyInput(nowEpochMs, localDate, localDateIso, zoneId)

        val persisted = preferencesStore.currentState()
        val result = SynergyLiveEvaluator.evaluate(
            input = input,
            alreadyDiscovered = persisted.discoveredEntries,
            seenRefs = persisted.seenSynergyRefs,
            nowEpochMs = nowEpochMs,
            localDateIso = localDateIso
        )

        val shouldPersist = result.diffKey != persisted.lastDiffKey || result.newlyTriggeredRecords.isNotEmpty()
        if (shouldPersist) {
            val appliedAwards = applyIdempotentSynergyAwards(result.newlyTriggeredRecords, nowEpochMs, zoneId)
            preferencesStore.mutateAtomically { current ->
                val nextDiscovered = LinkedHashMap(current.discoveredEntries)
                for (id in result.newlyDiscoveredIds) {
                    if (id !in nextDiscovered) {
                        nextDiscovered[id] = SynergyDiscoveryEntry(
                            synergyId = id,
                            discoveredAtEpochMs = nowEpochMs,
                            activationCount = 0,
                            lastActivatedEpochMs = 0L
                        )
                    }
                }
                for (rec in appliedAwards) {
                    val prev = nextDiscovered[rec.synergyId]
                    nextDiscovered[rec.synergyId] = SynergyDiscoveryEntry(
                        synergyId = rec.synergyId,
                        discoveredAtEpochMs = prev?.discoveredAtEpochMs ?: nowEpochMs,
                        activationCount = (prev?.activationCount ?: 0) + 1,
                        lastActivatedEpochMs = nowEpochMs
                    )
                }
                val nextSeen = LinkedHashSet(current.seenSynergyRefs).apply {
                    appliedAwards.forEach { add(it.refKey) }
                }
                val nextActivations = current.recentActivations + appliedAwards
                val nextVoice = result.stagedVoiceCandidates
                current.copy(
                    discoveredEntries = nextDiscovered,
                    recentActivations = nextActivations,
                    seenSynergyRefs = nextSeen,
                    stagedVoiceCandidates = nextVoice,
                    lastStatusesById = result.statusesById,
                    lastActiveBuffs = result.activeBuffs,
                    lastDiffKey = result.diffKey,
                    lastEvaluatedEpochMs = nowEpochMs
                ) to Unit
            }

            _snapshot.value = _snapshot.value.copy(
                statusesById = result.statusesById,
                activeBuffs = result.activeBuffs,
                infographicCards = result.infographicCards,
                lastEvaluatedEpochMs = nowEpochMs,
                lastDiffKey = result.diffKey
            )

            appliedAwards.forEach { rec ->
                eventBus.tryEmit(
                    HabitatEvent.SynergyTriggered(
                        synergyId = rec.synergyId.name,
                        refKey = rec.refKey,
                        xpDeltaAwarded = rec.xpDeltaAwarded,
                        goldDeltaAwarded = rec.goldDeltaAwarded,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.SYNERGY
                    )
                )
            }
        } else if (_snapshot.value.infographicCards.isEmpty()) {
            _snapshot.value = _snapshot.value.copy(
                statusesById = result.statusesById,
                activeBuffs = result.activeBuffs,
                infographicCards = result.infographicCards,
                lastDiffKey = result.diffKey
            )
        }

        result
    }

    private suspend fun applyIdempotentSynergyAwards(
        records: List<SynergyActivationRecord>,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): List<SynergyActivationRecord> {
        val core = rpgCoreCoordinator
        val rpgEnabled = HabitatModuleId.RPG_ENGINE in enabledModulesProvider()
        return records.map { rec ->
            if (!rpgEnabled || core == null || (rec.xpDeltaAwarded <= 0 && rec.goldDeltaAwarded <= 0)) {
                rec.copy(xpDeltaAwarded = 0, goldDeltaAwarded = 0)
            } else {
                val entryType = when (rec.synergyId) {
                    SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN -> RpgLedgerEntryType.ANKI_STAGE1_REWARD
                    SynergyId.FITNESS_RECOVERY_COMBAT_LOOP -> RpgLedgerEntryType.WORKOUT_SYNC_REWARD
                    SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA -> RpgLedgerEntryType.FINANCE_DIVIDEND_REWARD
                    else -> RpgLedgerEntryType.HABIT_DAILY_REWARD
                }
                val awardResult = core.awardCustom(
                    type = entryType,
                    baseXp = rec.xpDeltaAwarded,
                    baseGold = rec.goldDeltaAwarded,
                    referenceId = rec.refKey,
                    note = rec.summarySanitized,
                    applyMultipliers = false,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId
                )
                if (awardResult is RpgAwardResult.Applied) rec else rec.copy(xpDeltaAwarded = 0, goldDeltaAwarded = 0)
            }
        }
    }

    private suspend fun assembleReadOnlyInput(
        nowEpochMs: Long,
        localDate: LocalDate,
        localDateIso: String,
        zoneId: ZoneId
    ): SynergyInputSnapshot {
        val enabled = enabledModulesProvider()
        val signals = liveSignals.value

        // Anki (read-only)
        val ankiS1 = ankiPreferencesStore?.lastAwardedStage1DateIso?.first() == localDateIso
        val ankiS2 = ankiPreferencesStore?.lastAwardedStage2DateIso?.first() == localDateIso
        val ankiToday = ankiPreferencesStore?.dailyHistory?.first()
            ?.firstOrNull { it.localDateIso == localDateIso }
        val ankiShieldReady = ankiS2 || (ankiToday != null && ankiToday.stage2Cleared)

        // Health (read-only)
        val healthToday = healthPreferencesStore?.dailyHistory?.first()
            ?.firstOrNull { it.localDateIso == localDateIso }

        // Fitness (read-only)
        val workoutToday = fitnessPreferencesStore?.workoutHistory?.first()
            ?.any { it.localDateIso == localDateIso } == true
        val prToday = if (signals.lastPrDateIso == localDateIso) signals.gymPrCountToday else 0

        // Finance (read-only, strictly merchant-free aggregated signals)
        val financeConfig = financePreferencesStore?.budgetConfig?.first()
        val financeTxs = financePreferencesStore?.sanitizedTransactions?.first().orEmpty()
        val financeSnap = if (financeConfig != null) {
            FinanceBudgetAndDedupEngine.computeBudgetSnapshot(
                transactions = financeTxs,
                config = financeConfig,
                localDateIso = localDateIso,
                monthKeyIso = localDateIso.take(7)
            )
        } else {
            null
        }

        // Calendar / Exam window (read-only)
        val importedExams = calendarPreferencesStore?.importedExamModules?.first().orEmpty()
        val examWindow = if (importedExams.isNotEmpty()) {
            CalendarDomainEngine.detectExamWindow(
                events = emptyList(),
                importedExams = importedExams,
                currentLocalDate = localDate,
                zoneId = zoneId
            )
        } else {
            null
        }
        val nearestExamDays = examWindow?.upcomingExams
            ?.mapNotNull { exam ->
                runCatching { LocalDate.parse(exam.examDateIso) }.getOrNull()?.let { date ->
                    ChronoUnit.DAYS.between(localDate, date).toInt()
                }
            }
            ?.filter { it >= 0 }
            ?.minOrNull()
        val examActive = signals.examWindowActiveOverride ?: (examWindow?.isExamWeekActive == true)
        val examLabel = signals.examWindowLabelOverride ?: examWindow?.activeModuleCodes?.joinToString(", ")?.takeIf { it.isNotBlank() }

        // Voice / Tasks pending local STT cues (strictly unapproved draft staging)
        val voiceTitles = tasksPreferencesStore?.pendingLocalSttTasks?.first()
            ?.map { it.title }
            .orEmpty()

        // Optional read-only RPG tags (NEVER touches RpgGamblingCoordinator)
        val rpgEnabled = HabitatModuleId.RPG_ENGINE in enabled
        val skillMods = if (rpgEnabled) rpgSkillTreeCoordinator?.snapshot?.value?.modifiers else null
        val combinedMods = if (rpgEnabled) rpgShopCoordinator?.combinedModifiers?.value else null

        return SynergyInputSnapshot(
            enabledModules = enabled,
            ankiReviewShieldReady = ankiShieldReady,
            ankiStage1ClearedToday = ankiS1,
            ankiStage2ClearedToday = ankiS2,
            ankiReviewedToday = ankiToday?.reviewedCount ?: 0,
            hasHealthData = healthToday != null,
            healthRecoveryScore = healthToday?.recoveryScore ?: 0,
            workoutSyncedToday = workoutToday,
            gymPrCountToday = prToday,
            financeDividendEligible = financeSnap?.dividendEligible == true,
            financeMatchedCinemaCount = financeSnap?.matchedCinemaEventCount ?: 0,
            financeCurrencyCode = financeSnap?.currencyCode ?: "EGP",
            examWindowActive = examActive,
            examWindowLabel = examLabel,
            examDaysRemaining = nearestExamDays,
            calendarAutoPassActive = signals.calendarAutoPassActive,
            pendingVoiceTaskTitles = voiceTitles,
            curboxFocusActive = signals.curboxFocusActive || (curboxPreferencesStore?.lastBaseline?.first() != null && signals.curboxFocusActive),
            lanSyncPeerConnected = signals.lanSyncRecentMerge,
            lanSyncRecentMerge = signals.lanSyncRecentMerge,
            ankiMasteryTag = combinedMods?.ankiMasteryTag ?: skillMods?.ankiMasteryTag ?: false,
            studyProofMasteryTag = combinedMods?.studyProofMasteryTag ?: skillMods?.studyProofMasteryTag ?: false,
            financeDividendTag = combinedMods?.financeDividendTag ?: skillMods?.financeDividendTag ?: false,
            revealFullMapForScout = combinedMods?.revealFullMapForScout ?: skillMods?.revealFullMapForScout ?: false,
            rpgLevel = rpgCoreCoordinator?.snapshot?.value?.level ?: 1,
            activeBossDefeatedCount = rpgBossCoordinator?.snapshot?.value?.defeatedCount ?: 0,
            dungeonFloorAct = rpgDungeonCoordinator?.snapshot?.value?.actIndex ?: 1,
            combatWinsCount = rpgCombatCoordinator?.state?.value?.recentHistory?.size ?: 0,
            hasWrappedData = rpgWrappedCoordinator?.snapshot?.value?.latestWeekly != null
        )
    }

    // --- Pure Anti-Compound Live Buff Read Helpers (Ready for Wave 12 UI & Future Hooks) ---

    private fun currentCombinedSkillRelic(): RpgCombinedModifierSnapshot =
        if (HabitatModuleId.RPG_ENGINE in enabledModulesProvider()) {
            rpgShopCoordinator?.combinedModifiers?.value
                ?: RpgCombinedModifierSnapshot.neutral()
        } else {
            RpgCombinedModifierSnapshot.neutral()
        }

    fun effectiveRewardConfig(base: RpgRewardConfig): RpgRewardConfig =
        if (HabitatModuleId.RPG_ENGINE !in enabledModulesProvider()) {
            base.sanitized()
        } else {
            SynergyLiveEvaluator.composeEffectiveConfigs(
                baseReward = base,
                baseBoss = BossConfig(),
                baseDungeon = DungeonConfig(),
                baseCombat = CombatConfig(),
                combinedSkillRelic = currentCombinedSkillRelic(),
                synergyBuffs = snapshot.value.activeBuffs
            ).rewardConfig
        }

    fun effectiveBossConfig(base: BossConfig): BossConfig =
        if (HabitatModuleId.RPG_ENGINE !in enabledModulesProvider()) {
            base.sanitized()
        } else {
            SynergyLiveEvaluator.composeEffectiveConfigs(
                baseReward = RpgRewardConfig(),
                baseBoss = base,
                baseDungeon = DungeonConfig(),
                baseCombat = CombatConfig(),
                combinedSkillRelic = currentCombinedSkillRelic(),
                synergyBuffs = snapshot.value.activeBuffs
            ).bossConfig
        }

    fun effectiveDungeonConfig(base: DungeonConfig): DungeonConfig =
        if (HabitatModuleId.RPG_ENGINE !in enabledModulesProvider()) {
            base.sanitized()
        } else {
            SynergyLiveEvaluator.composeEffectiveConfigs(
                baseReward = RpgRewardConfig(),
                baseBoss = BossConfig(),
                baseDungeon = base,
                baseCombat = CombatConfig(),
                combinedSkillRelic = currentCombinedSkillRelic(),
                synergyBuffs = snapshot.value.activeBuffs
            ).dungeonConfig
        }

    fun effectiveCombatConfig(base: CombatConfig): CombatConfig =
        if (HabitatModuleId.RPG_ENGINE !in enabledModulesProvider()) {
            base.sanitized()
        } else {
            SynergyLiveEvaluator.composeEffectiveConfigs(
                baseReward = RpgRewardConfig(),
                baseBoss = BossConfig(),
                baseDungeon = DungeonConfig(),
                baseCombat = base,
                combinedSkillRelic = currentCombinedSkillRelic(),
                synergyBuffs = snapshot.value.activeBuffs
            ).combatConfig
        }

    fun isReviewShieldActive(): Boolean = snapshot.value.activeBuffs.reviewShieldActive

    fun isExamLockdownRecommended(): Boolean = snapshot.value.activeBuffs.examLockdownRecommended

    fun isCinemaPassEligible(): Boolean = snapshot.value.activeBuffs.cinemaPassTokenEligible

    suspend fun resetSynergyState() {
        evalMutex.withLock {
            preferencesStore.resetSynergyState()
            _snapshot.value = SynergySnapshot()
        }
    }

    // --- Strictly In-Memory Synthetic Dev Lab Simulations ---

    suspend fun simulateSynergyEvaluation(
        scenario: String = "ALL_ACTIVE",
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val syntheticInput = when (scenario.uppercase()) {
            "REST_DAY" -> SynergyInputSnapshot(
                enabledModules = HabitatModuleId.entries.toSet(),
                hasHealthData = true,
                healthRecoveryScore = 30,
                curboxFocusActive = true
            )
            "DEFAULT_MINIMAL" -> SynergyInputSnapshot(
                enabledModules = HabitatModuleId.DEFAULT_ENABLED_MODULES
            )
            else -> SynergyInputSnapshot(
                enabledModules = HabitatModuleId.entries.toSet(),
                ankiReviewShieldReady = true,
                ankiStage1ClearedToday = true,
                ankiStage2ClearedToday = true,
                ankiReviewedToday = 120,
                hasHealthData = true,
                healthRecoveryScore = 84,
                workoutSyncedToday = true,
                gymPrCountToday = 1,
                financeDividendEligible = true,
                financeMatchedCinemaCount = 1,
                financeCurrencyCode = "EGP",
                examWindowActive = true,
                examWindowLabel = "OSCE Finals",
                examDaysRemaining = 4,
                calendarAutoPassActive = true,
                pendingVoiceTaskTitles = listOf("Review pharmacology flashcards"),
                curboxFocusActive = true,
                lanSyncPeerConnected = true,
                ankiMasteryTag = true,
                financeDividendTag = true
            )
        }
        val eval = applySyntheticEvaluation(syntheticInput, nowEpochMs, localDateIso)
        return DevLabActionResult.Success(
            summary = "Simulated synergy scenario '$scenario': ${eval.statusesById.count { it.value == SynergyRuntimeStatus.ACTIVE }}/7 active",
            details = mapOf(
                "activeCount" to eval.statusesById.count { it.value == SynergyRuntimeStatus.ACTIVE }.toString(),
                "cardsCount" to eval.infographicCards.size.toString(),
                "voiceDraftsCount" to eval.stagedVoiceCandidates.size.toString(),
                "examLockdown" to eval.activeBuffs.examLockdownRecommended.toString()
            )
        )
    }

    suspend fun simulateVoiceToProofDraft(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val input = SynergyInputSnapshot(
            enabledModules = setOf(
                HabitatModuleId.GEMINI_AI,
                HabitatModuleId.TASKS_ORG,
                HabitatModuleId.CALENDAR,
                HabitatModuleId.CURBOX
            ),
            pendingVoiceTaskTitles = listOf("Summarize renal physiology chapter 4")
        )
        val eval = applySyntheticEvaluation(input, nowEpochMs, localDateIso)
        val allUnapproved = eval.stagedVoiceCandidates.all { !it.autoApproved }
        return DevLabActionResult.Success(
            summary = "Staged ${eval.stagedVoiceCandidates.size} unapproved Voice-to-Proof draft(s)",
            details = mapOf(
                "stagedCount" to eval.stagedVoiceCandidates.size.toString(),
                "autoApprovedAny" to (!allUnapproved).toString()
            )
        )
    }

    suspend fun simulateExamWeekLockdown(
        daysRemaining: Int = 3,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DevLabActionResult {
        val cleanDays = daysRemaining.coerceAtLeast(0)
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val input = SynergyInputSnapshot(
            enabledModules = setOf(HabitatModuleId.CALENDAR, HabitatModuleId.CURBOX),
            examWindowActive = cleanDays <= SynergyLiveEvaluator.EXAM_LOCKDOWN_THRESHOLD_DAYS,
            examWindowLabel = "Synthetic Exam Window",
            examDaysRemaining = cleanDays
        )
        val eval = applySyntheticEvaluation(input, nowEpochMs, localDateIso)
        return DevLabActionResult.Success(
            summary = "Exam lockdown advisory=${eval.activeBuffs.examLockdownRecommended} (${cleanDays}d remaining; locks stay immutable)",
            details = mapOf(
                "lockdownRecommended" to eval.activeBuffs.examLockdownRecommended.toString(),
                "daysRemaining" to cleanDays.toString()
            )
        )
    }

    suspend fun clearSyntheticSynergyState(): Int {
        _syntheticCards.value = emptyList()
        return preferencesStore.clearSyntheticSynergyState()
    }

    private suspend fun applySyntheticEvaluation(
        input: SynergyInputSnapshot,
        nowEpochMs: Long,
        localDateIso: String
    ): SynergyEvaluationResult {
        val eval = preferencesStore.mutateSynthetic { current ->
            val result = SynergyLiveEvaluator.evaluate(
                input = input,
                alreadyDiscovered = current.discoveredEntries,
                seenRefs = current.seenSynergyRefs,
                nowEpochMs = nowEpochMs,
                localDateIso = localDateIso
            )
            val taggedRecords = result.newlyTriggeredRecords.map { it.copy(isSyntheticDev = true) }
            val nextDiscovered = LinkedHashMap(current.discoveredEntries)
            result.newlyDiscoveredIds.forEach { id ->
                nextDiscovered.putIfAbsent(
                    id,
                    SynergyDiscoveryEntry(id, nowEpochMs, 1, nowEpochMs)
                )
            }
            val nextSeen = LinkedHashSet(current.seenSynergyRefs).apply {
                taggedRecords.forEach { add(it.refKey) }
            }
            current.copy(
                discoveredEntries = nextDiscovered,
                recentActivations = current.recentActivations + taggedRecords,
                seenSynergyRefs = nextSeen,
                stagedVoiceCandidates = result.stagedVoiceCandidates,
                lastStatusesById = result.statusesById,
                lastActiveBuffs = result.activeBuffs,
                lastDiffKey = result.diffKey,
                lastEvaluatedEpochMs = nowEpochMs
            ) to result
        }
        _syntheticCards.value = eval.infographicCards
        return eval
    }
}
