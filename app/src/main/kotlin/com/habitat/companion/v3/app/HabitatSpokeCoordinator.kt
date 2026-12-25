package com.habitat.companion.v3.app

import android.net.Uri
import com.habitat.companion.v3.core.data.ai.GeminiApiClient
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.data.friction.FrictionRepository
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import com.habitat.companion.v3.core.domain.friction.FrictionGateEngine
import com.habitat.companion.v3.core.domain.friction.FrictionGateSession
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.AnkiReviewDeltaCalculator
import com.habitat.companion.v3.core.domain.integration.HealthDeltaCalculator
import com.habitat.companion.v3.core.domain.integration.TasksDeltaCalculator
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.integration.anki.AnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiSyncCoordinator
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarSyncCoordinator
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxStartResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxTamperWatcher
import com.habitat.companion.v3.core.domain.calendar.AutoPassWindow
import com.habitat.companion.v3.integration.financealerts.AndroidFinanceSmsScanner
import com.habitat.companion.v3.integration.financealerts.FinanceAlertsSyncCoordinator
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.core.domain.fitness.FitnessDomainEngine
import com.habitat.companion.v3.integration.fitness.FitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessImportResult
import com.habitat.companion.v3.integration.fitness.FitnessSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import com.habitat.companion.v3.core.domain.ai.ParsedVoiceTaskBatch
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteResult
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskWriteResult
import com.habitat.companion.v3.core.domain.tasks.TasksDomainEngine
import com.habitat.companion.v3.integration.tasks.TasksGateway
import com.habitat.companion.v3.integration.tasks.TasksPreferencesStore
import com.habitat.companion.v3.integration.tasks.TasksSyncResult
import com.habitat.companion.v3.ui.SpokeDashboardState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class SpokeSyncOutcome(
    val dashboardState: SpokeDashboardState,
    val lastUnlockedRelic: RelicReward? = null,
    val bossDefeatedNow: Boolean = false,
    val newlyUnlockedThemes: Set<String> = emptySet(),
    val eventSeedMs: Long = 0L
)

data class OpenGymImportOutcome(
    val statusMessage: String,
    val lastUnlockedRelic: RelicReward? = null,
    val bossDefeatedNow: Boolean = false,
    val newlyUnlockedThemes: Set<String> = emptySet(),
    val eventSeedMs: Long = 0L
)

/**
 * Coordinates foreground-only spoke synchronization and publishes typed [HabitatEvent]
 * notifications on [eventBus] without altering individual spoke gateway implementations.
 */
class HabitatSpokeCoordinator(
    private val repository: HabitatRepository,
    private val eventBus: HabitatEventBus,
    private val curboxGateway: CurboxGateway,
    private val ankiGateway: AnkiGateway,
    private val tasksGateway: TasksGateway,
    private val calendarGateway: CalendarGateway,
    private val fitnessGateway: FitnessGateway,
    private val healthConnectGateway: HealthConnectGateway,
    private val financeSmsScanner: AndroidFinanceSmsScanner,
    private val curboxTamperWatcher: CurboxTamperWatcher? = null,
    private val frictionRepository: FrictionRepository? = null,
    private val geminiApiClient: GeminiApiClient? = null,
    private val tasksPreferencesStore: TasksPreferencesStore? = null,
    private val calendarSyncCoordinator: CalendarSyncCoordinator? = null,
    private val ankiSyncCoordinator: AnkiSyncCoordinator? = null,
    private val healthConnectSyncCoordinator: HealthConnectSyncCoordinator? = null,
    private val fitnessSyncCoordinator: FitnessSyncCoordinator? = null,
    private val financeAlertsSyncCoordinator: FinanceAlertsSyncCoordinator? = null
) {
    @Volatile
    private var lastExamModuleCodes: Set<String> = emptySet()
    @Volatile
    private var lastAutoPassWindows: List<AutoPassWindow> = emptyList()
    suspend fun syncEnabledSpokes(
        currentState: SpokeDashboardState,
        enabledSpokes: Set<IntegrationId>,
        selectedCurboxPackage: String?,
        financeSmsScanEnabled: Boolean,
        activeBossId: String?,
        nowMs: Long = System.currentTimeMillis()
    ): SpokeSyncOutcome {
        if (enabledSpokes.isEmpty()) return SpokeSyncOutcome(currentState)

        val todayEpochDay = LocalDate.now().toEpochDay()
        val zone = ZoneId.systemDefault()
        val startOfDayMs = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDayMs = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

        var next = currentState.copy(isSyncing = false)
        var lastRelic: RelicReward? = null
        var bossDefeated = false
        val unlockedThemes = mutableSetOf<String>()

        if (IntegrationId.CURBOX in enabledSpokes) {
            val installs = curboxGateway.discoverInstallations()
            val chosenPkg = selectedCurboxPackage
                ?.takeIf { sel -> installs.any { it.packageName == sel } }
                ?: installs.firstOrNull()?.packageName
            val result = if (chosenPkg != null) {
                curboxGateway.fetchStatus(chosenPkg)
            } else {
                CurboxSyncResult.NotInstalled()
            }
            if (chosenPkg != null && result is CurboxSyncResult.Connected) {
                curboxTamperWatcher?.checkNow(
                    packageName = chosenPkg,
                    nowEpochMs = nowMs,
                    focusLockExpectedActive = result.focus?.active == true
                )
                eventBus.tryEmit(
                    HabitatEvent.CurboxFocusChanged(
                        packageName = chosenPkg,
                        active = result.focus?.active == true,
                        remainingMinutes = result.focus?.remainingMinutes ?: 0,
                        timestampEpochMs = nowMs
                    )
                )
            }
            next = next.copy(
                curboxInstallations = installs,
                selectedCurboxPackage = chosenPkg,
                curboxResult = result
            )
        }

        if (IntegrationId.ANKI in enabledSpokes) {
            val ankiResult = ankiGateway.pullReadOnlySnapshot()
            var deltaToday = next.ankiDeltaToday
            if (ankiResult is AnkiSyncResult.Success) {
                val prev = repository.getSpokeSyncState(AnkiReviewDeltaCalculator.SPOKE_ID)
                val computed = AnkiReviewDeltaCalculator.computeDelta(
                    previous = prev,
                    currentCumulativeReps = ankiResult.snapshot.totalCumulativeReps,
                    todayEpochDay = todayEpochDay,
                    nowEpochMs = nowMs
                )
                deltaToday = computed.updatedState.appliedDeltaToday
                if (computed.delta > 0L) {
                    val damage = AnkiReviewDeltaCalculator.bossDamageForDelta(computed.delta)
                    val event = ActivityEvent(
                        id = "anki_${todayEpochDay}_${ankiResult.snapshot.totalCumulativeReps}",
                        source = AnkiReviewDeltaCalculator.SPOKE_ID,
                        epochDay = todayEpochDay,
                        count = 1,
                        recordedAtEpochMs = nowMs
                    )
                    repository.recordSpokeActivityAndDamageBoss(
                        event = event,
                        updatedSyncState = computed.updatedState,
                        damageAmount = damage,
                        bossId = activeBossId
                    ).onSuccess { outcome ->
                        if (outcome.unlockedRelic != null) lastRelic = outcome.unlockedRelic
                        if (outcome.bossDefeatedNow) bossDefeated = true
                        unlockedThemes += outcome.newlyUnlockedThemes
                    }
                } else {
                    repository.saveSpokeSyncState(computed.updatedState)
                }
                eventBus.tryEmit(
                    HabitatEvent.AnkiSyncCompleted(
                        cumulativeReps = ankiResult.snapshot.totalCumulativeReps,
                        deltaReps = computed.delta,
                        timestampEpochMs = nowMs
                    )
                )
                ankiSyncCoordinator?.syncAndEvaluate(
                    activeModuleCodes = lastExamModuleCodes,
                    nowEpochMs = nowMs,
                    zoneId = zone
                )
            }
            next = next.copy(ankiResult = ankiResult, ankiDeltaToday = deltaToday)
        }

        if (IntegrationId.TASKS in enabledSpokes) {
            val tasksResult = tasksGateway.pullReadOnlyTasks()
            if (tasksResult is TasksSyncResult.Success) {
                val prev = repository.getSpokeSyncState(TasksDeltaCalculator.SPOKE_ID)
                val computed = TasksDeltaCalculator.computeDelta(
                    previous = prev,
                    currentCompletedCount = tasksResult.completedCount,
                    todayEpochDay = todayEpochDay,
                    nowEpochMs = nowMs
                )
                if (computed.delta > 0L) {
                    val damage = TasksDeltaCalculator.bossDamageForDelta(computed.delta)
                    val event = ActivityEvent(
                        id = "tasks_${todayEpochDay}_${tasksResult.completedCount}",
                        source = TasksDeltaCalculator.SPOKE_ID,
                        epochDay = todayEpochDay,
                        count = computed.delta.toInt().coerceAtLeast(1),
                        recordedAtEpochMs = nowMs
                    )
                    repository.recordSpokeActivityAndDamageBoss(
                        event = event,
                        updatedSyncState = computed.updatedState,
                        damageAmount = damage,
                        bossId = activeBossId
                    ).onSuccess { outcome ->
                        if (outcome.unlockedRelic != null) lastRelic = outcome.unlockedRelic
                        if (outcome.bossDefeatedNow) bossDefeated = true
                        unlockedThemes += outcome.newlyUnlockedThemes
                    }
                } else {
                    repository.saveSpokeSyncState(computed.updatedState)
                }

                // Wave 4 grouped sync + daily-reset check with deduped TaskCompleted events
                val tasksStore = tasksPreferencesStore
                if (tasksStore != null) {
                    val grouped = tasksGateway.syncGroupedTasks(
                        currentLocalDate = LocalDate.now(zone),
                        zoneId = zone,
                        nowEpochMs = nowMs
                    )
                    val prevCompleted = tasksStore.lastKnownCompletedIds.first()
                    val newlyCompleted = TasksDomainEngine.findNewlyCompletedTaskKeys(prevCompleted, grouped)
                    newlyCompleted.forEach { taskKey ->
                        eventBus.tryEmit(
                            HabitatEvent.TaskCompleted(
                                taskId = taskKey,
                                damageDealt = 10,
                                stepsAwarded = 1,
                                timestampEpochMs = nowMs
                            )
                        )
                    }
                    val currentCompleted = grouped.allTasks
                        .filter { it.isCompletedToday }
                        .map { it.taskKey }
                        .toSet()
                    tasksStore.recordSync(nowMs, currentCompleted)
                }
            }
            next = next.copy(tasksResult = tasksResult)
        }

        if (IntegrationId.CALENDAR in enabledSpokes) {
            val calResult = calendarGateway.fetchTodayAgenda(startOfDayMs, endOfDayMs)
            val coordinator = calendarSyncCoordinator
            if (coordinator != null) {
                val calSnapshot = coordinator.syncAndEmitEvents(nowEpochMs = nowMs, zoneId = zone)
                lastExamModuleCodes = calSnapshot.examWindow.activeModuleCodes
                lastAutoPassWindows = calSnapshot.autoPassWindows
                financeAlertsSyncCoordinator?.updateCachedAutoPassWindows(calSnapshot.autoPassWindows)
            } else if (calResult is CalendarSyncResult.Success) {
                eventBus.tryEmit(
                    HabitatEvent.CalendarEventsSynced(
                        eventCount = calResult.items.size,
                        timestampEpochMs = nowMs
                    )
                )
            }
            next = next.copy(calendarResult = calResult)
        }

        if (IntegrationId.HEALTH_CONNECT in enabledSpokes) {
            val hcResult = healthConnectGateway.readTodaySummary(
                startOfDayEpochMs = startOfDayMs,
                endOfDayEpochMs = endOfDayMs,
                epochDay = todayEpochDay,
                nowEpochMs = nowMs
            )
            if (hcResult is HealthConnectSyncResult.Success) {
                val prev = repository.getSpokeSyncState(HealthDeltaCalculator.SPOKE_ID)
                val computed = HealthDeltaCalculator.computeStepDelta(
                    previous = prev,
                    todaySteps = hcResult.summary.steps,
                    todayEpochDay = todayEpochDay,
                    nowEpochMs = nowMs
                )
                if (computed.delta > 0L) {
                    val damage = HealthDeltaCalculator.bossDamageForMilestones(computed.delta)
                    val event = ActivityEvent(
                        id = "hc_steps_${todayEpochDay}_${hcResult.summary.steps / HealthDeltaCalculator.STEPS_PER_MILESTONE}",
                        source = HealthDeltaCalculator.SPOKE_ID,
                        epochDay = todayEpochDay,
                        count = computed.delta.toInt().coerceAtLeast(1),
                        recordedAtEpochMs = nowMs
                    )
                    repository.recordSpokeActivityAndDamageBoss(
                        event = event,
                        updatedSyncState = computed.updatedState,
                        damageAmount = damage,
                        bossId = activeBossId
                    ).onSuccess { outcome ->
                        if (outcome.unlockedRelic != null) lastRelic = outcome.unlockedRelic
                        if (outcome.bossDefeatedNow) bossDefeated = true
                        unlockedThemes += outcome.newlyUnlockedThemes
                    }
                } else {
                    repository.saveSpokeSyncState(computed.updatedState)
                }
                val hcCoordinator = healthConnectSyncCoordinator
                if (hcCoordinator != null) {
                    hcCoordinator.syncToday(nowEpochMs = nowMs, zoneId = zone)
                } else {
                    eventBus.tryEmit(
                        HabitatEvent.HealthSnapshotSynced(
                            steps = hcResult.summary.steps,
                            stepMilestonesDelta = computed.delta,
                            timestampEpochMs = nowMs
                        )
                    )
                }
            }
            next = next.copy(healthResult = hcResult)
        }

        if (IntegrationId.FINANCE_ALERTS in enabledSpokes && financeSmsScanEnabled) {
            val smsRes = financeAlertsSyncCoordinator?.scanSmsIfOptedIn(lastAutoPassWindows, nowMs, zone, true)
                ?: financeSmsScanner.scanRecentInbox(repository, nowMs).also { emitFinanceScanEvent(it, nowMs) }
            next = next.copy(lastFinanceSmsResult = smsRes)
        }

        return SpokeSyncOutcome(
            dashboardState = next,
            lastUnlockedRelic = lastRelic,
            bossDefeatedNow = bossDefeated,
            newlyUnlockedThemes = unlockedThemes,
            eventSeedMs = nowMs
        )
    }

    suspend fun startCurboxFocus(
        pkg: String,
        groupId: String,
        minutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): CurboxStartResult {
        val res = curboxGateway.startFocusSession(pkg, groupId, minutes)
        if (res is CurboxStartResult.Started) {
            repository.recordFocusSessionStep(
                eventId = "curbox_${groupId}_${nowMs / 60_000L}",
                epochDay = LocalDate.now().toEpochDay(),
                recordedAtEpochMs = nowMs
            )
            eventBus.tryEmit(
                HabitatEvent.FocusSessionStarted(
                    sessionId = "curbox_${groupId}_${nowMs / 60_000L}",
                    plannedMinutes = res.minutes,
                    timestampEpochMs = nowMs
                )
            )
        }
        return res
    }

    fun startCurboxListener(packageName: String, scope: CoroutineScope): Boolean {
        val watcher = curboxTamperWatcher ?: return false
        return curboxGateway.attachListener(packageName) { _ ->
            scope.launch {
                watcher.checkNow(packageName = packageName)
            }
        }
    }

    fun detachCurboxListener() {
        curboxGateway.detachListener()
    }

    /**
     * Disabling Curbox check MUST route through the Anti-Bum Friction Gate (`DISABLE_SPOKE`).
     * Never silently disables Curbox.
     */
    suspend fun requestDisableCurboxCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? {
        val repo = frictionRepository ?: return null
        val ruleId = FrictionRuleId.DISABLE_SPOKE
        return repo.startGateSession(
            ruleId = ruleId,
            severity = FrictionGateEngine.classifyRuleChange(ruleId),
            nowEpochMs = nowEpochMs,
            seed = nowEpochMs
        )
    }

    /**
     * Disabling AI Study Proof MUST route through the SEVERE Anti-Bum Friction Gate
     * (`DISABLE_AI_PROOF` — 20s countdown + typed verifier).
     */
    suspend fun requestDisableAiProofCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? {
        val repo = frictionRepository ?: return null
        val ruleId = FrictionRuleId.DISABLE_AI_PROOF
        return repo.startGateSession(
            ruleId = ruleId,
            severity = FrictionGateEngine.classifyRuleChange(ruleId),
            nowEpochMs = nowEpochMs,
            seed = nowEpochMs
        )
    }

    suspend fun purgeExpiredAiProofDrafts(nowEpochMs: Long = System.currentTimeMillis()): Int =
        geminiApiClient?.purgeExpiredDrafts(nowEpochMs) ?: 0

    /**
     * Ingests Wave 3 [ParsedVoiceTaskBatch] into Tasks.org (when opted in & granted)
     * or safely persists into `habitat_tasks` DataStore local STT fallback.
     */
    suspend fun ingestVoiceTaskBatch(
        batch: ParsedVoiceTaskBatch,
        currentLocalDate: LocalDate = LocalDate.now(),
        nowMs: Long = System.currentTimeMillis()
    ): List<TaskWriteResult> {
        val mapped = TasksDomainEngine.fromParsedVoiceBatch(batch, currentLocalDate)
        val results = tasksGateway.createTasksFromVoiceBatch(batch, currentLocalDate, nowMs)
        mapped.requests.forEachIndexed { idx, req ->
            val res = results.getOrNull(idx)
            if (res !is TaskWriteResult.DuplicateSkipped) {
                val taskId = (res as? TaskWriteResult.Created)?.localTaskKey ?: req.metadata.taskKey
                eventBus.tryEmit(
                    HabitatEvent.TaskCreated(
                        taskId = taskId,
                        tag = req.metadata.timeBankCategory.name,
                        isFrog = req.metadata.taskKindOverride == TaskBucketKind.GOAL_HIGH_LEVERAGE,
                        isPr = false,
                        timestampEpochMs = nowMs
                    )
                )
            }
        }
        return results
    }

    /**
     * Disabling Tasks.org spoke check routes through the Anti-Bum Friction Gate (`DISABLE_SPOKE`).
     */
    suspend fun requestDisableTasksSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    suspend fun scheduleTaskBlock(
        task: NormalizedHabitatTask,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): CalendarWriteResult = calendarGateway.scheduleTaskBlock(task, zoneId, nowMs)

    suspend fun requestDisableCalendarSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    suspend fun requestDisableAnkiSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    suspend fun requestDisableHealthConnectSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    suspend fun requestDisableOpenGymSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    suspend fun requestDisableFinanceSpokeCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): FrictionGateSession? = startDisableSpokeGate(nowEpochMs)

    private suspend fun startDisableSpokeGate(nowEpochMs: Long): FrictionGateSession? {
        val repo = frictionRepository ?: return null
        val ruleId = FrictionRuleId.DISABLE_SPOKE
        return repo.startGateSession(ruleId, FrictionGateEngine.classifyRuleChange(ruleId), nowEpochMs, nowEpochMs)
    }

    suspend fun scanFinanceSmsNow(nowMs: Long = System.currentTimeMillis()): FinanceSmsScanResult =
        financeAlertsSyncCoordinator?.scanSmsIfOptedIn(lastAutoPassWindows, nowMs, ZoneId.systemDefault(), true)
            ?: financeSmsScanner.scanRecentInbox(repository, nowMs).also { emitFinanceScanEvent(it, nowMs) }

    suspend fun importOpenGymFromUri(
        uri: Uri,
        activeBossId: String?,
        nowMs: Long = System.currentTimeMillis()
    ): OpenGymImportOutcome {
        val todayEpochDay = LocalDate.now().toEpochDay()
        val coordinator = fitnessSyncCoordinator
        if (coordinator != null) {
            val res = coordinator.importFromSafUri(uri, nowMs)
            if (res.skippedDuplicateFile) return OpenGymImportOutcome("Skipped duplicate openGym export (already imported).", eventSeedMs = nowMs)
            if (res.errorReason != null) return OpenGymImportOutcome(statusMessage = res.errorReason)
            var importedNew = 0
            var prCrits = 0
            var lastRelic: RelicReward? = null
            var bossDefeated = false
            val unlockedThemes = mutableSetOf<String>()
            for (workout in res.importedSessions) {
                val prCount = res.newPersonalRecords.count { it.workoutKey == workout.workoutKey }
                val summary = FitnessDomainEngine.toLegacySummary(workout, prCount, nowMs)
                val damage = OpenGymBackupParser.bossDamageForWorkout(summary)
                val event = ActivityEvent("workout_${summary.id}", OpenGymBackupParser.SPOKE_ID, runCatching { LocalDate.parse(summary.dateIso).toEpochDay() }.getOrDefault(todayEpochDay), 1, summary.startedAtEpochMs)
                repository.recordWorkoutSessionAndDamageBoss(summary, event, damage, activeBossId).onSuccess { outcome ->
                    if (outcome.recordedActivity) { importedNew++; if (prCount > 0) prCrits++ }
                    if (outcome.unlockedRelic != null) lastRelic = outcome.unlockedRelic
                    if (outcome.bossDefeatedNow) bossDefeated = true
                    unlockedThemes += outcome.newlyUnlockedThemes
                }
            }
            return OpenGymImportOutcome("Imported $importedNew new / ${res.importedSessions.size} workouts ($prCrits PR crits).", lastRelic, bossDefeated, unlockedThemes, nowMs)
        }
        return when (val res = fitnessGateway.importFromDocumentUri(uri, nowMs)) {
            is FitnessImportResult.Error -> OpenGymImportOutcome(statusMessage = res.message)
            is FitnessImportResult.Success -> {
                var importedNew = 0
                var prCrits = 0
                var lastRelic: RelicReward? = null
                var bossDefeated = false
                val unlockedThemes = mutableSetOf<String>()

                for (session in res.sessions) {
                    val damage = OpenGymBackupParser.bossDamageForWorkout(session)
                    val event = ActivityEvent(
                        id = "workout_${session.id}",
                        source = OpenGymBackupParser.SPOKE_ID,
                        epochDay = runCatching { LocalDate.parse(session.dateIso).toEpochDay() }
                            .getOrDefault(todayEpochDay),
                        count = 1,
                        recordedAtEpochMs = session.startedAtEpochMs
                    )
                    repository.recordWorkoutSessionAndDamageBoss(
                        session = session,
                        event = event,
                        damageAmount = damage,
                        bossId = activeBossId
                    ).onSuccess { outcome ->
                        if (outcome.recordedActivity) {
                            importedNew++
                            if (session.prCount > 0) {
                                prCrits++
                                eventBus.tryEmit(
                                    HabitatEvent.GymPrLogged(
                                        sessionId = session.id,
                                        prCount = session.prCount,
                                        timestampEpochMs = nowMs
                                    )
                                )
                            }
                            eventBus.tryEmit(
                                HabitatEvent.WorkoutSynced(
                                    sessionId = session.id,
                                    prCount = session.prCount,
                                    timestampEpochMs = nowMs
                                )
                            )
                        }
                        if (outcome.unlockedRelic != null) lastRelic = outcome.unlockedRelic
                        if (outcome.bossDefeatedNow) bossDefeated = true
                        unlockedThemes += outcome.newlyUnlockedThemes
                    }
                }
                OpenGymImportOutcome(
                    statusMessage = "Imported $importedNew new / ${res.sessions.size} workouts ($prCrits PR crits).",
                    lastUnlockedRelic = lastRelic,
                    bossDefeatedNow = bossDefeated,
                    newlyUnlockedThemes = unlockedThemes,
                    eventSeedMs = nowMs
                )
            }
        }
    }

    private fun emitFinanceScanEvent(result: FinanceSmsScanResult, nowMs: Long) {
        if (result is FinanceSmsScanResult.Success && result.insertedCount > 0) {
            eventBus.tryEmit(
                HabitatEvent.FinanceLedgerUpdated(
                    insertedCount = result.insertedCount,
                    netDeltaMinorUnits = 0L,
                    currencyCode = "EGP",
                    timestampEpochMs = nowMs
                )
            )
        }
    }
}
