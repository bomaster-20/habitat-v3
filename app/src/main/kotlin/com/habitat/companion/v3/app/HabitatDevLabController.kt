package com.habitat.companion.v3.app

import com.habitat.companion.v3.core.data.ai.AiPreferencesStore
import com.habitat.companion.v3.core.data.ai.GeminiApiClient
import com.habitat.companion.v3.core.data.friction.FrictionRepository
import com.habitat.companion.v3.core.data.onboarding.OnboardingRepository
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.data.rpg.RpgBossCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCombatCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgCoreCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgDungeonCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgGamblingCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgShopCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgSkillTreeCoordinator
import com.habitat.companion.v3.core.data.rpg.RpgWrappedCoordinator
import com.habitat.companion.v3.core.data.synergy.HabitatSynergyCoordinator
import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.rpg.BossDamageSource
import com.habitat.companion.v3.core.domain.rpg.combat.CombatAction
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackAction
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.ai.ExamGapFillerValidator
import com.habitat.companion.v3.core.domain.ai.KnownExamModule
import com.habitat.companion.v3.core.domain.ai.StudyProofVerdict
import com.habitat.companion.v3.core.domain.ai.VoiceTaskValidator
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.friction.FrictionGateEngine
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.onboarding.CelebrationEventKind
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroCatalog
import com.habitat.companion.v3.core.domain.onboarding.OnboardingEngine
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyRegistry
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import com.habitat.companion.v3.core.domain.tasks.TaskBucketKind
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import com.habitat.companion.v3.core.domain.tasks.TaskSourceOrigin
import com.habitat.companion.v3.core.domain.tasks.TasksDomainEngine
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankEngine
import com.habitat.companion.v3.integration.anki.AnkiPreferencesStore
import com.habitat.companion.v3.integration.anki.AnkiSyncCoordinator
import com.habitat.companion.v3.integration.calendar.CalendarPreferencesStore
import com.habitat.companion.v3.integration.calendar.CalendarSyncCoordinator
import com.habitat.companion.v3.integration.curbox.CurboxPreferencesStore
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.integration.curbox.CurboxTamperWatcher
import com.habitat.companion.v3.integration.financealerts.FinanceAlertsSyncCoordinator
import com.habitat.companion.v3.integration.financealerts.FinancePreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessPreferencesStore
import com.habitat.companion.v3.integration.fitness.FitnessSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncCoordinator
import com.habitat.companion.v3.integration.healthconnect.HealthPreferencesStore
import com.habitat.companion.v3.integration.tasks.TasksPreferencesStore
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

/**
 * Headless Dev Lab trigger controller (UI ships in Wave 12C).
 * Every action is strictly gated by [AppPreferencesRepository.devLabEnabled] (default `false`),
 * and synthetic writes are tagged `isSyntheticDev = true` so cleanup NEVER touches user data.
 */
class HabitatDevLabController(
    private val preferences: AppPreferencesRepository,
    private val timeBankRepository: TimeBankRepository,
    private val frictionRepository: FrictionRepository,
    private val onboardingRepository: OnboardingRepository,
    private val curboxTamperWatcher: CurboxTamperWatcher? = null,
    private val curboxPreferencesStore: CurboxPreferencesStore? = null,
    private val geminiApiClient: GeminiApiClient? = null,
    private val aiPreferencesStore: AiPreferencesStore? = null,
    private val tasksPreferencesStore: TasksPreferencesStore? = null,
    private val calendarPreferencesStore: CalendarPreferencesStore? = null,
    private val calendarSyncCoordinator: CalendarSyncCoordinator? = null,
    private val ankiPreferencesStore: AnkiPreferencesStore? = null,
    private val ankiSyncCoordinator: AnkiSyncCoordinator? = null,
    private val healthPreferencesStore: HealthPreferencesStore? = null,
    private val healthConnectSyncCoordinator: HealthConnectSyncCoordinator? = null,
    private val fitnessPreferencesStore: FitnessPreferencesStore? = null,
    private val fitnessSyncCoordinator: FitnessSyncCoordinator? = null,
    private val financePreferencesStore: FinancePreferencesStore? = null,
    private val financeAlertsSyncCoordinator: FinanceAlertsSyncCoordinator? = null,
    private val rpgCoreCoordinator: RpgCoreCoordinator? = null,
    private val rpgBossCoordinator: RpgBossCoordinator? = null,
    private val rpgDungeonCoordinator: RpgDungeonCoordinator? = null,
    private val rpgCombatCoordinator: RpgCombatCoordinator? = null,
    private val rpgSkillTreeCoordinator: RpgSkillTreeCoordinator? = null,
    private val rpgShopCoordinator: RpgShopCoordinator? = null,
    private val rpgGamblingCoordinator: RpgGamblingCoordinator? = null,
    private val rpgWrappedCoordinator: RpgWrappedCoordinator? = null,
    private val habitatSynergyCoordinator: HabitatSynergyCoordinator? = null
) {
    val devLabEnabled = preferences.devLabEnabled

    suspend fun setDevLabEnabled(enabled: Boolean) {
        preferences.setDevLabEnabled(enabled)
    }

    suspend fun simulateFocusEarn(
        focusMinutes: Int = 25,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val outcome = timeBankRepository.earnFromFocus(
            completedFocusMinutes = focusMinutes,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            referenceId = "devlab_focus_$nowEpochMs",
            isSyntheticDev = true
        )
        return DevLabActionResult.Success(
            summary = "Simulated ${focusMinutes}m focus -> +${outcome.creditedMinutes}m Bum Time",
            details = mapOf(
                "creditedMinutes" to outcome.creditedMinutes.toString(),
                "debtRepaidMinutes" to outcome.debtRepaidMinutes.toString(),
                "cappedOutMinutes" to outcome.cappedOutMinutes.toString()
            )
        )
    }

    suspend fun simulateBumSpendAndEarlyRelock(
        spendMinutes: Int = 10,
        elapsedSeconds: Long = 60L,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()

        val spendResult = timeBankRepository.startBumSession(
            plannedMinutes = spendMinutes,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            authorizedOverride = true,
            note = "Dev Lab synthetic spend",
            isSyntheticDev = true
        )
        if (spendResult is SpendOutcome.Denied) {
            return DevLabActionResult.Failed(spendResult.message)
        }

        val relockResult = timeBankRepository.earlyRelock(
            nowEpochMs = nowEpochMs + elapsedSeconds.coerceAtLeast(0L) * 1000L,
            zoneId = zoneId
        )
        return when (relockResult) {
            is RelockOutcome.Success -> DevLabActionResult.Success(
                summary = "Spent ${spendMinutes}m, re-locked at ${relockResult.elapsedSeconds}s -> refunded +${relockResult.refundMinutes}m",
                details = mapOf(
                    "spentMinutes" to spendMinutes.toString(),
                    "elapsedSeconds" to relockResult.elapsedSeconds.toString(),
                    "refundMinutes" to relockResult.refundMinutes.toString()
                )
            )
            is RelockOutcome.Denied -> DevLabActionResult.Failed(relockResult.message)
        }
    }

    suspend fun simulateFrictionGateTrigger(
        ruleId: FrictionRuleId = FrictionRuleId.RAISE_CATEGORY_CAP,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val severity = FrictionGateEngine.classifyRuleChange(ruleId)
        val session = frictionRepository.startGateSession(
            ruleId = ruleId,
            severity = severity,
            nowEpochMs = nowEpochMs,
            seed = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Triggered ${session.severity.name} friction gate for ${ruleId.name}",
            details = mapOf(
                "sessionId" to session.sessionId,
                "countdownSeconds" to session.requiredCountdownSeconds.toString(),
                "realityQuote" to session.realityCheckQuote.text,
                "verifierQuote" to session.requiredVerifierQuote?.text.orEmpty()
            )
        )
    }

    suspend fun simulateCurboxTamperAlert(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val callout = frictionRepository.emitCurboxTamperAlert(
            groupId = "devlab_curbox_group",
            changeKind = "SYNTHETIC_REMOVED_PACKAGE",
            exactDiffAvailable = true,
            nowEpochMs = nowEpochMs,
            seed = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Emitted synthetic Curbox tamper alert",
            details = mapOf(
                "calloutId" to callout.id,
                "calloutText" to callout.text
            )
        )
    }

    suspend fun simulateCurboxTamperFullFlow(
        exactDiffAvailable: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val watcher = curboxTamperWatcher
            ?: return DevLabActionResult.Failed("CurboxTamperWatcher is not configured")
        val alert = watcher.emitSyntheticTamperAlert(
            exactDiffAvailable = exactDiffAvailable,
            nowEpochMs = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Simulated full Curbox tamper flow (exactDiff=$exactDiffAvailable, notified=${alert.deliveredAsNotification})",
            details = mapOf(
                "alertId" to alert.id,
                "exactDiffAvailable" to alert.tamperEvent.exactDiffAvailable.toString(),
                "deliveredAsNotification" to alert.deliveredAsNotification.toString(),
                "calloutText" to alert.calloutText,
                "detailSummary" to alert.tamperEvent.detailSummary
            )
        )
    }

    suspend fun simulateFreeWeekdayCheck(
        isExamWeek: Boolean,
        allTasksDone: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val cfg = preferences.timeBankConfig.first()
        val snapshot = timeBankRepository.observeSnapshot(
            nowEpochMsProvider = { nowEpochMs },
            zoneId = zoneId
        ).first()
        val hasCooldown = frictionRepository.hasActiveCooldown(nowEpochMs)
        val result = TimeBankEngine.evaluateFreeWeekdayEligibility(
            isExamWeek = isExamWeek,
            allCurrentWeekRequiredTasksDone = allTasksDone,
            hasUnresolvedRuleBreakCooldown = hasCooldown,
            passesUsedThisMonth = snapshot.freeWeekdaysUsedThisMonth,
            isAlreadyWeekendOrActive = snapshot.isWeekendToday,
            debtMinutes = snapshot.debtMinutes,
            config = cfg
        )
        return when (result) {
            FreeWeekdayEligibility.Eligible -> DevLabActionResult.Success(
                summary = "Free Weekday Pass is ELIGIBLE",
                details = mapOf("eligible" to "true")
            )
            is FreeWeekdayEligibility.Denied -> DevLabActionResult.Success(
                summary = "Free Weekday Pass DENIED: ${result.reason.name}",
                details = mapOf(
                    "eligible" to "false",
                    "reason" to result.reason.name,
                    "message" to result.message
                )
            )
        }
    }

    suspend fun simulateIntegrationIntro(
        moduleId: HabitatModuleId,
        reducedMotionEnabled: Boolean = false
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val spec = IntegrationIntroCatalog.specFor(moduleId)
        val plan = OnboardingEngine.buildActivationPlan(moduleId, reducedMotionEnabled)
        return DevLabActionResult.Success(
            summary = "Loaded intro spec for ${spec.title} (${plan.steps.size} step(s), ${plan.totalDurationMs}ms)",
            details = mapOf(
                "moduleId" to moduleId.name,
                "title" to spec.title,
                "tagline" to spec.tagline,
                "stepCount" to plan.steps.size.toString(),
                "totalDurationMs" to plan.totalDurationMs.toString()
            )
        )
    }

    suspend fun simulateIntegrationCelebration(
        moduleId: HabitatModuleId,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val spec = IntegrationIntroCatalog.specFor(moduleId)
        onboardingRepository.enqueueSyntheticCelebration(
            kind = CelebrationEventKind.INTEGRATION_ACTIVATED,
            title = "${spec.title} Activated (Dev)",
            subtitle = spec.tagline,
            moduleId = moduleId,
            nowEpochMs = nowEpochMs,
            id = "devlab:integration:${moduleId.name}:$nowEpochMs"
        )
        return DevLabActionResult.Success(
            summary = "Queued synthetic integration celebration for ${spec.title}",
            details = mapOf("moduleId" to moduleId.name)
        )
    }

    suspend fun simulateSynergyCelebration(
        synergyId: SynergyId,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val spec = SynergyRegistry.specFor(synergyId)
        onboardingRepository.enqueueSyntheticCelebration(
            kind = CelebrationEventKind.SYNERGY_UNLOCKED,
            title = "Synergy Unlocked: ${spec.shortBadge} (Dev)",
            subtitle = spec.celebrationSubtitle,
            synergyId = synergyId,
            nowEpochMs = nowEpochMs,
            id = "devlab:synergy:${synergyId.name}:$nowEpochMs"
        )
        return DevLabActionResult.Success(
            summary = "Queued synthetic synergy celebration for ${spec.shortBadge}",
            details = mapOf("synergyId" to synergyId.name)
        )
    }

    suspend fun simulateRpgCelebration(
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        onboardingRepository.enqueueSyntheticCelebration(
            kind = kind,
            title = title,
            subtitle = subtitle,
            nowEpochMs = nowEpochMs,
            id = "devlab:rpg:${kind.name}:$nowEpochMs"
        )
        return DevLabActionResult.Success(
            summary = "Queued synthetic RPG celebration (${kind.name})",
            details = mapOf("kind" to kind.name, "title" to title)
        )
    }

    suspend fun simulateStudyProofPass(
        taskTitle: String = "Solve 20 renal physiology MCQs",
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val client = geminiApiClient ?: return DevLabActionResult.Failed("GeminiApiClient is not configured")
        val eval = client.emitSyntheticStudyProof(
            taskTitle = taskTitle,
            verdict = StudyProofVerdict.PASS,
            reason = "Synthetic PASS: visible worked notes matching '$taskTitle'.",
            nowEpochMs = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Simulated Study Proof PASS (+${eval.payoutMinutes}m)",
            details = mapOf(
                "draftId" to eval.draftId,
                "verdict" to eval.verdict.name,
                "payoutMinutes" to eval.payoutMinutes.toString(),
                "reason" to eval.reason
            )
        )
    }

    suspend fun simulateStudyProofFail(
        taskTitle: String = "Solve 20 renal physiology MCQs",
        reason: String = "Synthetic FAIL: blank desk photo does not show matching work.",
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val client = geminiApiClient ?: return DevLabActionResult.Failed("GeminiApiClient is not configured")
        val eval = client.emitSyntheticStudyProof(
            taskTitle = taskTitle,
            verdict = StudyProofVerdict.FAIL,
            reason = reason,
            nowEpochMs = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Simulated Study Proof FAIL (${eval.payoutMinutes}m)",
            details = mapOf(
                "draftId" to eval.draftId,
                "verdict" to eval.verdict.name,
                "payoutMinutes" to eval.payoutMinutes.toString(),
                "reason" to eval.reason
            )
        )
    }

    suspend fun simulateStudyProofGraceQueue(
        taskTitle: String = "Solve 20 renal physiology MCQs",
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val client = geminiApiClient ?: return DevLabActionResult.Failed("GeminiApiClient is not configured")
        val eval = client.emitSyntheticStudyProof(
            taskTitle = taskTitle,
            verdict = StudyProofVerdict.DEFERRED_GRACE_WINDOW,
            reason = "Synthetic offline deferral: queued for 10-minute retry (0m awarded).",
            nowEpochMs = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Simulated Study Proof 10-min grace queue (${eval.payoutMinutes}m)",
            details = mapOf(
                "draftId" to eval.draftId,
                "verdict" to eval.verdict.name,
                "payoutMinutes" to eval.payoutMinutes.toString(),
                "graceExpiresAtEpochMs" to (eval.graceExpiresAtEpochMs?.toString().orEmpty())
            )
        )
    }

    suspend fun simulateVoiceTaskParse(
        transcript: String = "Finish renal physiology MCQs, review Anki deck, buy groceries"
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val batch = VoiceTaskValidator.parseOfflineBasic(transcript)
        return DevLabActionResult.Success(
            summary = "Parsed ${batch.tasks.size} task(s) offline via VoiceTaskValidator",
            details = mapOf(
                "taskCount" to batch.tasks.size.toString(),
                "titles" to batch.tasks.joinToString(" | ") { it.title },
                "usedOfflineFallback" to batch.usedOfflineFallback.toString()
            )
        )
    }

    suspend fun simulateExamGapFill(
        knownModules: List<KnownExamModule> = listOf(KnownExamModule("Cardio Block", actIndex = 1)),
        targetActCount: Int = 4,
        startDateIso: String? = "2027-01-10"
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val result = ExamGapFillerValidator.buildOfflineFallback(
            knownModules = knownModules,
            targetActCount = targetActCount,
            startDateIso = startDateIso
        )
        return DevLabActionResult.Success(
            summary = "Generated ${result.suggestions.size} offline exam gap placeholder(s)",
            details = mapOf(
                "suggestionCount" to result.suggestions.size.toString(),
                "acts" to result.suggestions.joinToString(",") { it.actIndex.toString() }
            )
        )
    }

    suspend fun simulateTasksVoiceBatchImport(
        transcript: String = "Solve 20 renal physiology MCQs, review Anki daily, buy groceries",
        currentLocalDate: LocalDate = LocalDate.now()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val store = tasksPreferencesStore
            ?: return DevLabActionResult.Failed("TasksPreferencesStore is not configured")
        val batch = VoiceTaskValidator.parseOfflineBasic(transcript)
        val mapped = TasksDomainEngine.fromParsedVoiceBatch(batch, currentLocalDate)
        mapped.requests.forEach { req ->
            val syntheticKey = "devlab_task:${req.metadata.idempotencyKey}"
            store.enqueueSyntheticTask(
                NormalizedHabitatTask(
                    taskKey = syntheticKey,
                    title = req.title,
                    notes = req.notes,
                    dueDateIso = req.dueDateIso,
                    rrule = req.rrule,
                    effectiveBucket = req.metadata.taskKindOverride ?: TaskBucketKind.ONE_OFF_TASK,
                    effectiveRecurrence = TasksDomainEngine.parseRecurrence(req.rrule),
                    timeBankCategory = req.metadata.timeBankCategory,
                    estimatedMinutes = req.metadata.estimatedMinutes,
                    studyProofRequired = req.metadata.studyProofRequired,
                    proofContextTag = req.metadata.proofContextTag,
                    dailyResetEnabled = req.metadata.dailyResetEnabled,
                    isDueToday = true,
                    isCompletedToday = false,
                    sourceOrigin = TaskSourceOrigin.VOICE_STT,
                    idempotencyKey = req.metadata.idempotencyKey
                )
            )
        }
        return DevLabActionResult.Success(
            summary = "Queued ${mapped.requests.size} synthetic STT task(s) into isolated Dev Lab memory",
            details = mapOf(
                "taskCount" to mapped.requests.size.toString(),
                "titles" to mapped.requests.joinToString(" | ") { it.title }
            )
        )
    }

    suspend fun simulateTasksDailyResetRollover(
        currentLocalDate: LocalDate = LocalDate.of(2026, 12, 26)
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val yesterdayIso = currentLocalDate.minusDays(1).toString()
        val task = NormalizedHabitatTask(
            taskKey = "devlab_habit_reset",
            title = "Daily Mobility Routine",
            effectiveBucket = TaskBucketKind.DAILY_HABIT,
            effectiveRecurrence = TaskRecurrenceKind.DAILY,
            dailyResetEnabled = true,
            lastDailyResetDateIso = yesterdayIso,
            isDueToday = true,
            isCompletedToday = true,
            sourceOrigin = TaskSourceOrigin.HABITAT_LOCAL
        )
        val eval = TasksDomainEngine.evaluateDailyResets(
            tasks = listOf(task),
            metadataByKey = emptyMap(),
            currentLocalDate = currentLocalDate
        )
        val resetTask = eval.resetNeededTasks.firstOrNull()
        return DevLabActionResult.Success(
            summary = "Daily rollover $yesterdayIso -> $currentLocalDate: isCompletedToday=${resetTask?.isCompletedToday}",
            details = mapOf(
                "resetCount" to eval.resetNeededTasks.size.toString(),
                "isCompletedToday" to (resetTask?.isCompletedToday?.toString().orEmpty()),
                "lastDailyResetDateIso" to (resetTask?.lastDailyResetDateIso.orEmpty())
            )
        )
    }

    suspend fun simulateTaskStudyProofBinding(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val task = NormalizedHabitatTask(
            taskKey = "devlab_proof_task",
            title = "Solve 20 renal physiology MCQs",
            effectiveBucket = TaskBucketKind.GOAL_HIGH_LEVERAGE,
            effectiveRecurrence = TaskRecurrenceKind.NONE,
            studyProofRequired = true,
            proofContextTag = "renal physiology MCQs",
            sourceOrigin = TaskSourceOrigin.VOICE_STT
        )
        val req = TasksDomainEngine.buildStudyProofRequest(
            task = task,
            draftId = "devlab_proof_draft_$nowEpochMs",
            imageSha256 = "devlab_sha256",
            imageBytesSize = 1024,
            capturedAtEpochMs = nowEpochMs
        )
        return DevLabActionResult.Success(
            summary = "Built StudyProofRequest preserving exactTitle='${req.exactTaskTitle}' and hint='${req.subjectOrModuleHint}'",
            details = mapOf(
                "taskId" to req.taskId,
                "exactTaskTitle" to req.exactTaskTitle,
                "subjectOrModuleHint" to req.subjectOrModuleHint.orEmpty()
            )
        )
    }

    suspend fun simulateCalendarMovieAutoPass(
        title: String = "Interstellar IMAX Screening",
        offsetMinutes: Int = 30,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return calendarSyncCoordinator?.simulateMovieAutoPass(title, offsetMinutes, nowEpochMs)
            ?: DevLabActionResult.Failed("CalendarSyncCoordinator is not configured")
    }

    suspend fun simulateCalendarExamWindowImport(
        sampleContent: String = "title,module,date,start,end\nNeuroanatomy Midterm,NEU205,2026-12-28,09:00,11:00",
        fileName: String = "exams.csv",
        zoneId: ZoneId = ZoneId.systemDefault(),
        currentLocalDate: LocalDate = LocalDate.now(zoneId)
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return calendarSyncCoordinator?.simulateExamWindowImport(sampleContent, fileName, zoneId, currentLocalDate)
            ?: DevLabActionResult.Failed("CalendarSyncCoordinator is not configured")
    }

    suspend fun simulateCalendarTaskBlockWrite(
        taskTitle: String = "Review renal physiology lecture",
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return calendarSyncCoordinator?.simulateTaskBlockWrite(taskTitle, zoneId, nowEpochMs)
            ?: DevLabActionResult.Failed("CalendarSyncCoordinator is not configured")
    }

    suspend fun simulateAnkiNestedDeckSync(): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return ankiSyncCoordinator?.simulateNestedDeckSync()
            ?: DevLabActionResult.Failed("AnkiSyncCoordinator is not configured")
    }

    suspend fun simulateAnkiStageClear(
        stage: Int = 1,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return ankiSyncCoordinator?.simulateStageClear(stage, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("AnkiSyncCoordinator is not configured")
    }

    suspend fun simulateAnkiExamModuleMatch(
        activeModuleCodes: Set<String> = setOf("NEU205", "PAT210")
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return ankiSyncCoordinator?.simulateExamModuleMatch(activeModuleCodes)
            ?: DevLabActionResult.Failed("AnkiSyncCoordinator is not configured")
    }

    suspend fun simulateHealthSnapshot(
        steps: Long = 9_200L,
        sleepMinutes: Int = 450,
        caloriesKcal: Double = 2_450.0,
        proteinGrams: Double = 148.0,
        includeWorkout: Boolean = true,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return healthConnectSyncCoordinator?.simulateHealthSnapshot(
            steps, sleepMinutes, caloriesKcal, proteinGrams, includeWorkout, nowEpochMs, zoneId
        ) ?: DevLabActionResult.Failed("HealthConnectSyncCoordinator is not configured")
    }

    suspend fun simulateHealthSdkStatusMatrix(): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return healthConnectSyncCoordinator?.simulateHealthSdkStatusMatrix()
            ?: DevLabActionResult.Failed("HealthConnectSyncCoordinator is not configured")
    }

    suspend fun simulateOpenGymImport(
        format: OpenGymImportFormat = OpenGymImportFormat.JSON,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return fitnessSyncCoordinator?.simulateOpenGymImport(format, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("FitnessSyncCoordinator is not configured")
    }

    suspend fun simulateOpenGymHealthConnectMerge(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        return fitnessSyncCoordinator?.simulateOpenGymHealthConnectMerge(nowEpochMs)
            ?: DevLabActionResult.Failed("FitnessSyncCoordinator is not configured")
    }

    suspend fun simulateFinanceAlertParse(
        syntheticSampleKind: String = "DUAL_CHANNEL_CINEMA",
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else financeAlertsSyncCoordinator?.simulateFinanceAlertParse(syntheticSampleKind, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("FinanceAlertsSyncCoordinator is not configured")

    suspend fun simulateFinanceBudgetCheck(
        dailyCapMinor: Long = 500_00L,
        monthlyCapMinor: Long = 5_000_00L,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else financeAlertsSyncCoordinator?.simulateFinanceBudgetCheck(dailyCapMinor, monthlyCapMinor, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("FinanceAlertsSyncCoordinator is not configured")

    suspend fun simulateRpgXpBurst(
        amount: Int = 150,
        gold: Int = 45,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCoreCoordinator?.simulateRpgXpBurst(amount, gold, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgCoreCoordinator is not configured")

    suspend fun simulateRpgGoldExchange(
        requestId: String = "devlab_exchange_${System.currentTimeMillis()}",
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCoreCoordinator?.simulateRpgGoldExchange(requestId, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgCoreCoordinator is not configured")

    suspend fun simulateRpgFrictionPenalty(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCoreCoordinator?.simulateRpgFrictionPenalty(nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgCoreCoordinator is not configured")

    suspend fun simulateBossDamage(
        source: BossDamageSource = BossDamageSource.MANUAL_DEV,
        damageOverride: Int? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgBossCoordinator?.simulateBossDamage(source, damageOverride, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgBossCoordinator is not configured")

    suspend fun simulateMegaBossPromotion(
        examWindowKey: String = "devlab_exam_week",
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgBossCoordinator?.simulateMegaBossPromotion(examWindowKey, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgBossCoordinator is not configured")

    suspend fun simulateStoryPackImport(
        sampleJson: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgBossCoordinator?.simulateStoryPackImport(sampleJson, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgBossCoordinator is not configured")

    suspend fun simulateMissedHabitRetaliation(
        missedCount: Int = 3,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgBossCoordinator?.simulateMissedHabitRetaliation(missedCount, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgBossCoordinator is not configured")

    suspend fun simulateDungeonGenerate(
        actIndex: Int = 1,
        prestigeCycle: Int = 0
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgDungeonCoordinator?.simulateDungeonGenerate(actIndex, prestigeCycle)
            ?: DevLabActionResult.Failed("RpgDungeonCoordinator is not configured")

    suspend fun simulateDungeonGrantMovePoints(
        points: Int = 3,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgDungeonCoordinator?.simulateDungeonGrantMovePoints(points, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgDungeonCoordinator is not configured")

    suspend fun simulateDungeonStep(
        targetNodeId: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgDungeonCoordinator?.simulateDungeonStep(targetNodeId, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgDungeonCoordinator is not configured")

    suspend fun simulateDungeonResolvePendingRoom(): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgDungeonCoordinator?.simulateDungeonResolvePendingRoom()
            ?: DevLabActionResult.Failed("RpgDungeonCoordinator is not configured")

    suspend fun simulateCombatStart(
        nodeType: DungeonNodeType = DungeonNodeType.COMBAT,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCombatCoordinator?.simulateCombatStart(nodeType, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgCombatCoordinator is not configured")

    suspend fun simulateCombatTurn(
        action: CombatAction = CombatAction.ATTACK,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCombatCoordinator?.simulateCombatTurn(action, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgCombatCoordinator is not configured")

    suspend fun simulateDownedRecoveryWindow(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCombatCoordinator?.simulateDownedRecoveryWindow(nowEpochMs)
            ?: DevLabActionResult.Failed("RpgCombatCoordinator is not configured")

    suspend fun simulatePermadeathDeadlineCheck(
        advanceMs: Long = CombatConfig.DEFAULT_DOWNED_GRACE_WINDOW_MS + 1_000L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgCombatCoordinator?.simulatePermadeathDeadlineCheck(advanceMs, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgCombatCoordinator is not configured")

    suspend fun simulateSkillUnlock(
        nodeId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgSkillTreeCoordinator?.simulateSkillUnlock(nodeId, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgSkillTreeCoordinator is not configured")

    suspend fun simulateSkillRespec(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgSkillTreeCoordinator?.simulateSkillRespec(nowEpochMs)
            ?: DevLabActionResult.Failed("RpgSkillTreeCoordinator is not configured")

    suspend fun simulateSkillModifierPreview(): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgSkillTreeCoordinator?.simulateSkillModifierPreview()
            ?: DevLabActionResult.Failed("RpgSkillTreeCoordinator is not configured")

    suspend fun simulateShopBuyItem(
        itemId: String = "item_hp_potion",
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgShopCoordinator?.simulateShopBuyItem(itemId, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgShopCoordinator is not configured")

    suspend fun simulateChestClaim(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgShopCoordinator?.simulateChestClaim(nowEpochMs)
            ?: DevLabActionResult.Failed("RpgShopCoordinator is not configured")

    suspend fun simulateRelicForge(
        relicId: String? = null,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgShopCoordinator?.simulateRelicForge(relicId, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgShopCoordinator is not configured")

    suspend fun simulateRelicEquipToggle(
        relicId: String
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgShopCoordinator?.simulateRelicEquipToggle(relicId)
            ?: DevLabActionResult.Failed("RpgShopCoordinator is not configured")

    suspend fun simulateGamblingRound(
        mode: GamblingMode = GamblingMode.COIN_FLIP,
        wager: Int = 10,
        seed: Long = 42L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgGamblingCoordinator?.simulateGamblingRound(mode, wager, seed, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgGamblingCoordinator is not configured")

    suspend fun simulateBlackjackHand(
        action: BlackjackAction = BlackjackAction.STAND,
        seed: Long = 99L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgGamblingCoordinator?.simulateBlackjackHand(action, seed, nowEpochMs)
            ?: DevLabActionResult.Failed("RpgGamblingCoordinator is not configured")

    suspend fun simulateGamblingSafetyCapCheck(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgGamblingCoordinator?.simulateGamblingSafetyCapCheck(nowEpochMs)
            ?: DevLabActionResult.Failed("RpgGamblingCoordinator is not configured")

    suspend fun simulateWeeklyWrapped(
        sparse: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgWrappedCoordinator?.simulateWeeklyWrapped(sparse, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgWrappedCoordinator is not configured")

    suspend fun simulateYearlyWrapped(
        year: Int = LocalDate.now(ZoneId.systemDefault()).year,
        sparse: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else rpgWrappedCoordinator?.simulateYearlyWrapped(year, sparse, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("RpgWrappedCoordinator is not configured")

    suspend fun simulateSynergyEvaluation(
        scenario: String = "ALL_ACTIVE",
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else habitatSynergyCoordinator?.simulateSynergyEvaluation(scenario, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("HabitatSynergyCoordinator is not configured")

    suspend fun simulateVoiceToProofDraft(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else habitatSynergyCoordinator?.simulateVoiceToProofDraft(nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("HabitatSynergyCoordinator is not configured")

    suspend fun simulateExamWeekLockdown(
        daysRemaining: Int = 3,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult =
        if (!preferences.devLabEnabled.first()) DevLabActionResult.Disabled()
        else habitatSynergyCoordinator?.simulateExamWeekLockdown(daysRemaining, nowEpochMs, zoneId)
            ?: DevLabActionResult.Failed("HabitatSynergyCoordinator is not configured")

    suspend fun resetSyntheticDevData(): DevLabActionResult {
        if (!preferences.devLabEnabled.first()) return DevLabActionResult.Disabled()
        val timeBankDeleted = timeBankRepository.clearSyntheticDevEntries()
        val frictionDeleted = frictionRepository.clearSyntheticDevRecords()
        val celebrationsDeleted = onboardingRepository.resetSyntheticCelebrations()
        val curboxAlertsDeleted = curboxPreferencesStore?.clearSyntheticAlerts() ?: 0
        val aiDraftsDeleted = aiPreferencesStore?.clearSyntheticDrafts() ?: 0
        val tasksDeleted = tasksPreferencesStore?.clearSyntheticTasks() ?: 0
        val calendarCleared = calendarPreferencesStore?.clearSyntheticCalendarState() ?: 0
        val ankiCleared = ankiPreferencesStore?.clearSyntheticAnkiState() ?: 0
        val healthCleared = healthPreferencesStore?.clearSyntheticHealthState() ?: 0
        val fitnessCleared = fitnessPreferencesStore?.clearSyntheticFitnessState() ?: 0
        val financeCleared = financePreferencesStore?.clearSyntheticFinanceState() ?: 0
        val rpgCleared = rpgCoreCoordinator?.clearSyntheticRpgState() ?: 0
        val bossCleared = rpgBossCoordinator?.clearSyntheticBossState() ?: 0
        val dungeonCleared = rpgDungeonCoordinator?.clearSyntheticDungeonState() ?: 0
        val combatCleared = rpgCombatCoordinator?.clearSyntheticCombatState() ?: 0
        val skillsCleared = rpgSkillTreeCoordinator?.clearSyntheticSkillTreeState() ?: 0
        val shopCleared = rpgShopCoordinator?.clearSyntheticShopState() ?: 0
        val gamblingCleared = rpgGamblingCoordinator?.clearSyntheticGamblingState() ?: 0
        val wrappedCleared = rpgWrappedCoordinator?.clearSyntheticWrappedState() ?: 0
        val synergyCleared = habitatSynergyCoordinator?.clearSyntheticSynergyState() ?: 0
        return DevLabActionResult.Success(
            summary = "Cleared synthetic Dev Lab rows, celebrations, Curbox, AI, tasks, calendar, Anki, Health, Fitness, Finance, RPG, Boss, Dungeon, Combat, Skills, Shop, Gambling, Wrapped & Synergy only",
            details = mapOf(
                "timeBankRowsDeleted" to timeBankDeleted.toString(),
                "frictionRowsDeleted" to frictionDeleted.toString(),
                "celebrationsCleared" to celebrationsDeleted.toString(),
                "curboxAlertsCleared" to curboxAlertsDeleted.toString(),
                "aiDraftsCleared" to aiDraftsDeleted.toString(),
                "tasksCleared" to tasksDeleted.toString(),
                "calendarCleared" to calendarCleared.toString(),
                "ankiCleared" to ankiCleared.toString(),
                "healthCleared" to healthCleared.toString(),
                "fitnessCleared" to fitnessCleared.toString(),
                "financeCleared" to financeCleared.toString(),
                "rpgCleared" to rpgCleared.toString(),
                "bossCleared" to bossCleared.toString(),
                "dungeonCleared" to dungeonCleared.toString(),
                "combatCleared" to combatCleared.toString(),
                "skillsCleared" to skillsCleared.toString(),
                "shopCleared" to shopCleared.toString(),
                "gamblingCleared" to gamblingCleared.toString(),
                "wrappedCleared" to wrappedCleared.toString(),
                "synergyCleared" to synergyCleared.toString()
            )
        )
    }
}
