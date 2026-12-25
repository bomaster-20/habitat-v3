package com.habitat.companion.v3.app

import android.net.Uri
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.AnkiReviewDeltaCalculator
import com.habitat.companion.v3.core.domain.integration.HealthDeltaCalculator
import com.habitat.companion.v3.core.domain.integration.TasksDeltaCalculator
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.integration.anki.AnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxStartResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.financealerts.AndroidFinanceSmsScanner
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.integration.fitness.FitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessImportResult
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import com.habitat.companion.v3.integration.tasks.TasksGateway
import com.habitat.companion.v3.integration.tasks.TasksSyncResult
import com.habitat.companion.v3.ui.SpokeDashboardState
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
    private val financeSmsScanner: AndroidFinanceSmsScanner
) {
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
            }
            next = next.copy(tasksResult = tasksResult)
        }

        if (IntegrationId.CALENDAR in enabledSpokes) {
            val calResult = calendarGateway.fetchTodayAgenda(startOfDayMs, endOfDayMs)
            if (calResult is CalendarSyncResult.Success) {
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
                eventBus.tryEmit(
                    HabitatEvent.HealthSnapshotSynced(
                        steps = hcResult.summary.steps,
                        stepMilestonesDelta = computed.delta,
                        timestampEpochMs = nowMs
                    )
                )
            }
            next = next.copy(healthResult = hcResult)
        }

        if (IntegrationId.FINANCE_ALERTS in enabledSpokes && financeSmsScanEnabled) {
            val smsRes = financeSmsScanner.scanRecentInbox(repository, nowMs)
            emitFinanceScanEvent(smsRes, nowMs)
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

    suspend fun scanFinanceSmsNow(nowMs: Long = System.currentTimeMillis()): FinanceSmsScanResult {
        val res = financeSmsScanner.scanRecentInbox(repository, nowMs)
        emitFinanceScanEvent(res, nowMs)
        return res
    }

    suspend fun importOpenGymFromUri(
        uri: Uri,
        activeBossId: String?,
        nowMs: Long = System.currentTimeMillis()
    ): OpenGymImportOutcome {
        val todayEpochDay = LocalDate.now().toEpochDay()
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
