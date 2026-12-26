package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.FinanceCategory
import com.habitat.companion.v3.core.domain.finance.FinanceDirection
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedEngine
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedInputBundle
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedSnapshot
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedReport
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.integration.anki.AnkiPreferencesStore
import com.habitat.companion.v3.integration.calendar.CalendarPreferencesStore
import com.habitat.companion.v3.integration.financealerts.FinancePreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessPreferencesStore
import com.habitat.companion.v3.integration.healthconnect.HealthPreferencesStore
import com.habitat.companion.v3.integration.tasks.TasksPreferencesStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Wave 10H read-only Wrapped coordinator (`habitat_rpg_wrapped`).
 *
 * Strict invariants:
 * - **READ-ONLY** across all upstream repositories, stores, and RPG coordinators.
 *   Never awards XP, gold, Bum Time, shards, combat actions, or gambling rounds.
 * - Dedupes persistence and [HabitatEvent.WrappedGenerated] emissions via SHA-256 `lastDiffKey`.
 * - Synthetic Dev Lab simulations stay strictly in memory and never touch real archives.
 */
class RpgWrappedCoordinator(
    private val preferencesStore: WrappedPreferencesStore,
    private val eventBus: HabitatEventBus? = null,
    private val enabledModulesProvider: () -> Set<HabitatModuleId> = { emptySet() },
    private val timeBankRepository: TimeBankRepository? = null,
    private val tasksPreferencesStore: TasksPreferencesStore? = null,
    private val calendarPreferencesStore: CalendarPreferencesStore? = null,
    private val ankiPreferencesStore: AnkiPreferencesStore? = null,
    private val healthPreferencesStore: HealthPreferencesStore? = null,
    private val fitnessPreferencesStore: FitnessPreferencesStore? = null,
    private val financePreferencesStore: FinancePreferencesStore? = null,
    private val rpgPreferencesStore: RpgPreferencesStore? = null,
    private val rpgCoreCoordinator: RpgCoreCoordinator? = null,
    private val rpgBossCoordinator: RpgBossCoordinator? = null,
    private val rpgDungeonCoordinator: RpgDungeonCoordinator? = null,
    private val dungeonPreferencesStore: DungeonPreferencesStore? = null,
    private val rpgCombatCoordinator: RpgCombatCoordinator? = null,
    private val rpgSkillTreeCoordinator: RpgSkillTreeCoordinator? = null,
    private val rpgShopCoordinator: RpgShopCoordinator? = null,
    private val rpgGamblingCoordinator: RpgGamblingCoordinator? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val mutex = Mutex()

    val snapshot: StateFlow<WrappedSnapshot> = preferencesStore.state
        .map { persisted ->
            WrappedSnapshot(
                latestWeekly = persisted.latestWeekly,
                latestYearly = persisted.latestYearly,
                archivedWeekKeys = persisted.archivedWeekReports.keys,
                lastGeneratedEpochMs = persisted.lastGeneratedEpochMs
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, WrappedSnapshot())

    suspend fun generateWeeklyWrapped(
        weekEndDate: LocalDate = LocalDate.now(ZoneId.systemDefault()),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyWrappedReport = mutex.withLock {
        val bundle = assembleReadOnlyBundle(nowEpochMs, zoneId)
        val report = WrappedEngine.buildWeeklyReport(bundle, weekEndDate)
        val weekKey = report.weekEndIso
        val persistedResult = preferencesStore.mutateAtomically { current ->
            val newDiffKey = WrappedEngine.computeContentDiffKey(report, current.latestYearly)
            if (newDiffKey == current.lastDiffKey && current.archivedWeekReports.containsKey(weekKey)) {
                current to false
            } else {
                val nextArchive = LinkedHashMap(current.archivedWeekReports).apply {
                    put(weekKey, report)
                }
                current.copy(
                    latestWeekly = report,
                    archivedWeekReports = nextArchive,
                    lastDiffKey = newDiffKey,
                    lastGeneratedEpochMs = nowEpochMs
                ) to true
            }
        }
        if (persistedResult) {
            eventBus?.emit(
                HabitatEvent.WrappedGenerated(
                    periodKind = "WEEKLY",
                    periodKey = weekKey,
                    dataCoverageCount = report.stats.count { it.status.name == "HAS_DATA" },
                    hasAnyRealData = report.hasAnyRealData,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
        }
        report
    }

    suspend fun generateYearlyWrapped(
        year: Int = LocalDate.now(ZoneId.systemDefault()).year,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): YearlyWrappedReport = mutex.withLock {
        val bundle = assembleReadOnlyBundle(nowEpochMs, zoneId)
        val report = WrappedEngine.buildYearlyReport(bundle, year, zoneId)
        val persistedResult = preferencesStore.mutateAtomically { current ->
            val newDiffKey = WrappedEngine.computeContentDiffKey(current.latestWeekly, report)
            if (newDiffKey == current.lastDiffKey && current.latestYearly?.year == year) {
                current to false
            } else {
                current.copy(
                    latestYearly = report,
                    lastDiffKey = newDiffKey,
                    lastGeneratedEpochMs = nowEpochMs
                ) to true
            }
        }
        if (persistedResult) {
            eventBus?.emit(
                HabitatEvent.WrappedGenerated(
                    periodKind = "YEARLY",
                    periodKey = year.toString(),
                    dataCoverageCount = report.dataCoverageCount,
                    hasAnyRealData = report.hasAnyRealData,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
        }
        report
    }

    suspend fun refreshAll(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<WeeklyWrappedReport, YearlyWrappedReport> = mutex.withLock {
        val localDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val bundle = assembleReadOnlyBundle(nowEpochMs, zoneId)
        val weekly = WrappedEngine.buildWeeklyReport(bundle, localDate)
        val yearly = WrappedEngine.buildYearlyReport(bundle, localDate.year, zoneId)
        val newDiffKey = WrappedEngine.computeContentDiffKey(weekly, yearly)
        val changed = preferencesStore.mutateAtomically { current ->
            if (newDiffKey == current.lastDiffKey &&
                current.archivedWeekReports.containsKey(weekly.weekEndIso) &&
                current.latestYearly?.year == yearly.year
            ) {
                current to false
            } else {
                val nextArchive = LinkedHashMap(current.archivedWeekReports).apply {
                    put(weekly.weekEndIso, weekly)
                }
                current.copy(
                    latestWeekly = weekly,
                    latestYearly = yearly,
                    archivedWeekReports = nextArchive,
                    lastDiffKey = newDiffKey,
                    lastGeneratedEpochMs = nowEpochMs
                ) to true
            }
        }
        if (changed) {
            eventBus?.emit(
                HabitatEvent.WrappedGenerated(
                    periodKind = "WEEKLY",
                    periodKey = weekly.weekEndIso,
                    dataCoverageCount = weekly.stats.count { it.status.name == "HAS_DATA" },
                    hasAnyRealData = weekly.hasAnyRealData,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
            eventBus?.emit(
                HabitatEvent.WrappedGenerated(
                    periodKind = "YEARLY",
                    periodKey = yearly.year.toString(),
                    dataCoverageCount = yearly.dataCoverageCount,
                    hasAnyRealData = yearly.hasAnyRealData,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
        }
        weekly to yearly
    }

    suspend fun resetWrappedArchive() {
        mutex.withLock {
            preferencesStore.resetWrappedArchive()
        }
    }

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun simulateWeeklyWrapped(
        sparse: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val date = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val bundle = buildSyntheticBundle(nowEpochMs, date, sparse)
        val report = WrappedEngine.buildWeeklyReport(bundle, date)
        preferencesStore.mutateSynthetic { current ->
            val nextArchive = LinkedHashMap(current.archivedWeekReports).apply {
                put(report.weekEndIso, report)
            }
            current.copy(
                latestWeekly = report,
                archivedWeekReports = nextArchive,
                lastDiffKey = WrappedEngine.computeContentDiffKey(report, current.latestYearly),
                lastGeneratedEpochMs = nowEpochMs
            ) to Unit
        }
        return DevLabActionResult.Success(
            summary = if (sparse) "Simulated sparse Weekly Wrapped (no fabrication)" else "Simulated Weekly 7-Stat Wrapped",
            details = mapOf(
                "weekEndIso" to report.weekEndIso,
                "statCount" to report.stats.size.toString(),
                "hasAnyRealData" to report.hasAnyRealData.toString(),
                "activeDays" to report.overallActiveDaysCount.toString()
            )
        )
    }

    suspend fun simulateYearlyWrapped(
        year: Int = LocalDate.now(ZoneId.systemDefault()).year,
        sparse: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val date = LocalDate.of(year, 12, 25)
        val bundle = buildSyntheticBundle(nowEpochMs, date, sparse)
        val report = WrappedEngine.buildYearlyReport(bundle, year, zoneId)
        preferencesStore.mutateSynthetic { current ->
            current.copy(
                latestYearly = report,
                lastDiffKey = WrappedEngine.computeContentDiffKey(current.latestWeekly, report),
                lastGeneratedEpochMs = nowEpochMs
            ) to Unit
        }
        return DevLabActionResult.Success(
            summary = "Simulated Yearly 14-Page Wrapped ($year): ${report.archetypeTitle}",
            details = mapOf(
                "year" to report.year.toString(),
                "pageCount" to report.pages.size.toString(),
                "archetype" to report.archetypeTitle,
                "dataCoverageCount" to report.dataCoverageCount.toString(),
                "hasAnyRealData" to report.hasAnyRealData.toString()
            )
        )
    }

    suspend fun clearSyntheticWrappedState(): Int = preferencesStore.clearSyntheticWrappedState()

    private suspend fun assembleReadOnlyBundle(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): WrappedInputBundle {
        val localDateIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val timeBankEntries = timeBankRepository?.observeEntries()?.first()
            ?.filterNot { it.isSyntheticDev }
            ?: emptyList()
        val completedTaskCount = tasksPreferencesStore?.lastKnownCompletedIds?.first()?.size ?: 0
        val studyProofsCount = timeBankEntries.count { it.type == TimeBankEntryType.AI_PROOF_EARN }
        val ankiHistory = ankiPreferencesStore?.dailyHistory?.first() ?: emptyList()
        val healthHistory = healthPreferencesStore?.dailyHistory?.first() ?: emptyList()
        val workouts = fitnessPreferencesStore?.workoutHistory?.first() ?: emptyList()
        val exerciseBests = fitnessPreferencesStore?.exerciseBests?.first() ?: emptyMap()
        val financeTx = financePreferencesStore?.sanitizedTransactions?.first() ?: emptyList()
        val financeCfg = financePreferencesStore?.budgetConfig?.first() ?: FinanceBudgetConfig()
        val examModules = calendarPreferencesStore?.importedExamModules?.first() ?: emptyList()
        val rpgLedger = rpgPreferencesStore?.currentState()?.ledgerEntries
            ?.filterNot { it.isSyntheticDev }
            ?: emptyList()
        val completedFloors = dungeonPreferencesStore?.currentState()?.completedFloorKeys?.size ?: 0
        val combatState = rpgCombatCoordinator?.state?.value

        return WrappedInputBundle(
            generatedAtEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            enabledModules = enabledModulesProvider(),
            timeBankEntries = timeBankEntries,
            tasksCompletedCount = completedTaskCount,
            studyProofsApprovedCount = studyProofsCount,
            ankiHistory = ankiHistory,
            healthHistory = healthHistory,
            workouts = workouts,
            exerciseBests = exerciseBests,
            financeTransactions = financeTx,
            financeBudgetConfig = financeCfg,
            examModules = examModules,
            rpgCore = rpgCoreCoordinator?.snapshot?.value,
            rpgLedgerEntries = rpgLedger,
            bossRoster = rpgBossCoordinator?.snapshot?.value,
            dungeon = rpgDungeonCoordinator?.snapshot?.value,
            completedFloorCount = completedFloors,
            combatHistory = combatState?.recentHistory ?: emptyList(),
            permadeathSnapshot = combatState?.permadeathSnapshot,
            skillTree = rpgSkillTreeCoordinator?.snapshot?.value,
            shopAndRelics = rpgShopCoordinator?.snapshot?.value,
            gamblingStats = rpgGamblingCoordinator?.snapshot?.value,
            isSyntheticDev = false
        )
    }

    private fun buildSyntheticBundle(
        nowEpochMs: Long,
        date: LocalDate,
        sparse: Boolean
    ): WrappedInputBundle {
        val dateIso = date.toString()
        val disabledGambling = GamblingStatsSnapshot(
            gamblingEnabled = false,
            activeCurrency = GamblingStakeCurrency.BUM_TIME_MINUTES,
            pausedUntilEpochMs = null,
            dailyCounters = GamblingDailyCounters(),
            lifetimeRounds = 0,
            lifetimeWins = 0,
            lifetimeLosses = 0,
            lifetimePushes = 0,
            lifetimeNetGoldDelta = 0,
            lifetimeNetMinutesDelta = 0,
            roundsByMode = emptyMap(),
            activeBlackjackHand = null,
            recentHistory = emptyList(),
            modesMetadata = emptyList()
        )
        if (sparse) {
            return WrappedInputBundle(
                generatedAtEpochMs = nowEpochMs,
                localDateIso = dateIso,
                enabledModules = setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI),
                gamblingStats = disabledGambling,
                isSyntheticDev = true
            )
        }
        return WrappedInputBundle(
            generatedAtEpochMs = nowEpochMs,
            localDateIso = dateIso,
            enabledModules = HabitatModuleId.entries.toSet(),
            timeBankEntries = listOf(
                TimeBankEntry(
                    id = "syn_focus_1",
                    epochMs = nowEpochMs,
                    localDateIso = dateIso,
                    type = TimeBankEntryType.FOCUS_EARN,
                    category = TimeBankCategory.FOCUS,
                    deltaMinutes = 24,
                    note = "focus_min=120",
                    isSyntheticDev = true
                ),
                TimeBankEntry(
                    id = "syn_stake_1",
                    epochMs = nowEpochMs,
                    localDateIso = dateIso,
                    type = TimeBankEntryType.STAKE_WIN,
                    category = TimeBankCategory.SYSTEM,
                    deltaMinutes = 15,
                    note = "excluded stake win",
                    isSyntheticDev = true
                )
            ),
            tasksCompletedCount = 4,
            studyProofsApprovedCount = 2,
            ankiHistory = listOf(
                AnkiDailyHistoryEntry(
                    localDateIso = dateIso,
                    reviewedCount = 85,
                    trackedDueRemaining = 12,
                    stage1Cleared = true,
                    stage2Cleared = false
                )
            ),
            healthHistory = listOf(
                HealthDailyHistoryEntry(
                    localDateIso = dateIso,
                    stepsCount = 9_400L,
                    sleepMinutes = 450,
                    caloriesKcal = 2_150.0,
                    proteinGrams = 135.0,
                    exerciseCount = 1,
                    recoveryScore = 82,
                    cronometerTargetReached = true
                )
            ),
            workouts = listOf(
                OpenGymWorkoutSession(
                    workoutKey = "syn_gym_1",
                    remoteId = null,
                    title = "Synthetic Push Day",
                    startEpochMs = nowEpochMs - 3_300_000L,
                    endEpochMs = nowEpochMs,
                    durationMinutes = 55,
                    localDateIso = dateIso,
                    sets = emptyList(),
                    totalWorkingSets = 16,
                    totalVolumeKg = 6_400.0,
                    muscleGroups = setOf("Chest", "Shoulders"),
                    sourceFormat = OpenGymImportFormat.JSON,
                    sourcePackageName = "simulation"
                )
            ),
            financeTransactions = listOf(
                ParsedFinanceTransaction(
                    fingerprintSha256 = "syn_fin_1",
                    occurredAtEpochMs = nowEpochMs,
                    localDateIso = dateIso,
                    amountMinor = 125_050L,
                    currencyCode = "EGP",
                    direction = FinanceDirection.EXPENSE,
                    category = FinanceCategory.DINING_CAFE,
                    sanitizedMerchantLabel = "",
                    providerLabel = "SIMULATION",
                    sourceChannel = FinanceSourceChannel.MANUAL_ENTRY
                )
            ),
            financeBudgetConfig = FinanceBudgetConfig(primaryCurrencyCode = "EGP", dailyCapMinor = 25_000L),
            rpgCore = RpgCoreSnapshot.initial().copy(
                level = 4,
                totalXp = 320,
                lifetimeGoldEarned = 180,
                longestStreakDays = 7
            ),
            rpgLedgerEntries = listOf(
                RpgLedgerEntry(
                    id = "syn_rpg_1",
                    epochMs = nowEpochMs,
                    localDateIso = dateIso,
                    type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
                    xpDelta = 40,
                    goldDelta = 20,
                    referenceId = "syn:task:1",
                    isSyntheticDev = true
                )
            ),
            gamblingStats = disabledGambling,
            isSyntheticDev = true
        )
    }
}
