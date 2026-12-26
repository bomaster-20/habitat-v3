package com.habitat.companion.v3.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.design.components.HabitatAdaptiveScaffold
import com.habitat.companion.v3.core.design.components.HabitatFloatingNavBar
import com.habitat.companion.v3.core.design.components.HabitatFloatingTabItem
import com.habitat.companion.v3.core.design.components.HabitatNavItemSpec
import com.habitat.companion.v3.core.design.components.HabitatShortNavigationBar
import com.habitat.companion.v3.core.design.components.HabitatWideNavigationRail
import com.habitat.companion.v3.core.design.theme.HabitatMotionPhysics
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.shell.CompactNavBarMode
import com.habitat.companion.v3.core.ui.shell.HabitatShellNavMapper
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.OnboardingReplayRequest
import com.habitat.companion.v3.core.domain.rpg.BoonDefinition
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import com.habitat.companion.v3.core.domain.shell.QuickCreateActionId
import com.habitat.companion.v3.core.domain.sync.LanPairingGuard
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SynergyOverviewScreen
import com.habitat.companion.v3.feature.shell.ControlShellScreen
import com.habitat.companion.v3.feature.shell.HabitatFullSetupDialog
import com.habitat.companion.v3.feature.shell.HabitatWalkthroughDialog
import com.habitat.companion.v3.feature.shell.QuickCreateBossDialog
import com.habitat.companion.v3.feature.shell.QuickCreateSubtaskDialog
import com.habitat.companion.v3.feature.shell.QuickStartCurboxFocusDialog
import com.habitat.companion.v3.feature.pulse.PulseScreen
import com.habitat.companion.v3.core.ui.rpg.RpgMoodAndScreenMapper
import com.habitat.companion.v3.feature.rpg.JourneyScreen
import com.habitat.companion.v3.feature.rpg.JourneyTab
import com.habitat.companion.v3.feature.tasks.TasksScreen
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxStartResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import com.habitat.companion.v3.ui.SpokeDashboardState
import com.habitat.companion.v3.ui.StandaloneAnkiScreen
import com.habitat.companion.v3.ui.StandaloneBudgetScreen
import com.habitat.companion.v3.ui.StandaloneFitnessScreen
import com.habitat.companion.v3.ui.StandaloneHealthScreen
import com.habitat.companion.v3.ui.TodayScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

private val dungeonGraphJson = Json { ignoreUnknownKeys = true }

/**
 * Callback bundle passed from `MainActivity` so `ActivityResultLauncher` registration
 * stays cleanly tied to the ComponentActivity lifecycle.
 */
data class HabitatLaunchers(
    val requestCalendarPermission: () -> Unit,
    val requestAnkiPermission: () -> Unit,
    val requestTasksPermission: () -> Unit,
    val requestHealthPermissions: () -> Unit,
    val requestSmsPermission: () -> Unit,
    val launchCurboxApproval: (String) -> Unit,
    val openGymImportPicker: () -> Unit,
    val openExtensionManifestPicker: () -> Unit,
    val exportJsonBackup: (String) -> Unit,
    val importJsonBackup: () -> Unit,
    val exportEncryptedBackup: (suggestedName: String, passphrase: String) -> Unit,
    val importEncryptedBackup: (passphrase: String) -> Unit,
    val exportPreset: (String) -> Unit,
    val importPreset: () -> Unit
)

/**
 * Shared transient UI state coordinated between `MainActivity` launcher callbacks
 * and `HabitatNavigationHost`.
 */
class HabitatShellState {
    var backupBanner by mutableStateOf<BackupBannerState>(BackupBannerState.Idle)
    var encryptedBackupBanner by mutableStateOf<Pair<Boolean, String>?>(null)
    var extensionBanner by mutableStateOf<ExtensionValidationBanner>(ExtensionValidationBanner.Idle)
    var presetStatusBanner by mutableStateOf<String?>(null)
    var pendingImportDto by mutableStateOf<HabitatBackupDto?>(null)
    var spokeState by mutableStateOf(SpokeDashboardState())
    var lastUnlockedRelic by mutableStateOf<RelicReward?>(null)
    var pendingBoonChoices by mutableStateOf<List<BoonDefinition>>(emptyList())
    var newlyUnlockedThemeId by mutableStateOf<String?>(null)
    var activeBossId by mutableStateOf<String?>(null)
    var pendingBossDefeatSignal by mutableStateOf<Pair<Set<String>, Long>?>(null)
}

@Composable
fun HabitatNavigationHost(
    container: HabitatAppContainer,
    shellState: HabitatShellState,
    launchers: HabitatLaunchers,
    snackbarHostState: SnackbarHostState,
    uiConfig: HabitatUiConfig,
    systemDark: Boolean,
    enabledSpokes: Set<IntegrationId>,
    selectedCurboxPackage: String?,
    financeSmsScanEnabled: Boolean,
    geminiRewardsEnabled: Boolean,
    geminiModelId: String,
    setupBannerDismissed: Boolean,
    hasSeenShellOverhaulBanner: Boolean,
    hasExportedBackup: Boolean,
    maskedGeminiKeyPreview: String?,
    localDeviceId: String,
    pairedDevices: List<PairedDeviceRecord>,
    seenPairingNonces: Set<String>,
    pendingPairingDeepLinkUri: String?,
    onClearPendingPairingDeepLink: () -> Unit,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onSetSpokeEnabled: (IntegrationId, Boolean) -> Unit,
    onSelectCurboxPackage: (String) -> Unit,
    onSetFinanceSmsScanEnabled: (Boolean) -> Unit,
    onSetGeminiRewardsEnabled: (Boolean) -> Unit,
    onSetGeminiModelId: (String) -> Unit,
    onSetSetupBannerDismissed: (Boolean) -> Unit,
    onSetHasSeenShellOverhaulBanner: (Boolean) -> Unit,
    onResetUiAndNavToDefaults: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    onSetPairedDevices: (List<PairedDeviceRecord>) -> Unit,
    onAddSeenPairingNonce: (String) -> Unit,
    refreshTriggerKey: Int
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberEffectiveReducedMotion()
    val styleTokens = LocalHabitatStyleTokens.current
    val repository = container.habitatRepository
    val eventBus = container.eventBus
    val onboardingState by container.onboardingCoordinator.state.collectAsStateWithLifecycle()
    val synergySnapshot by container.habitatSynergyCoordinator.snapshot.collectAsStateWithLifecycle()
    val gamblingSnapshot by container.rpgGamblingCoordinator.snapshot.collectAsStateWithLifecycle()
    val rpgCoreSnapshot by container.rpgCoreCoordinator.snapshot.collectAsStateWithLifecycle()
    val rpgEngineEnabled = isRpgEngineEnabled(onboardingState.enabledModules)

    val visibleDestinations = remember(uiConfig.navDestinations, enabledSpokes, rpgEngineEnabled) {
        NavigationFilterResolver.resolveVisibleDestinations(
            configured = uiConfig.navDestinations,
            enabledSpokes = enabledSpokes,
            filterByActiveModules = true,
            rpgEngineEnabled = rpgEngineEnabled
        )
    }

    var currentDest by rememberSaveable {
        mutableStateOf(
            NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, visibleDestinations)
        )
    }
    var showBossesOverlay by rememberSaveable { mutableStateOf(false) }
    var showSynergyOverlay by rememberSaveable { mutableStateOf(false) }
    var showShopForgeOverlay by rememberSaveable { mutableStateOf(false) }
    var showCombatArenaOverlay by rememberSaveable { mutableStateOf(false) }
    var showSkillTreeOverlay by rememberSaveable { mutableStateOf(false) }
    var showWrappedOverlay by rememberSaveable { mutableStateOf(false) }
    var showGamblingOverlay by rememberSaveable { mutableStateOf(false) }
    var showSynergyDiscoveryOverlay by rememberSaveable { mutableStateOf(false) }
    var showSetupDialog by rememberSaveable { mutableStateOf(false) }
    var showWalkthroughDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickSubtaskDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickBossDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickCurboxDialog by rememberSaveable { mutableStateOf(false) }
    var initialJourneyTab by remember { mutableStateOf<JourneyTab?>(null) }
    var synergyWizardSpoke by remember { mutableStateOf<IntegrationId?>(null) }
    var selectedBossId by rememberSaveable { mutableStateOf<String?>(null) }
    var burstKey by remember { mutableIntStateOf(0) }
    var lastHitDamage by remember { mutableIntStateOf(0) }

    LaunchedEffect(onboardingState.pendingReplayRequest) {
        when (onboardingState.pendingReplayRequest) {
            OnboardingReplayRequest.SETUP -> showSetupDialog = true
            OnboardingReplayRequest.WALKTHROUGH -> showWalkthroughDialog = true
            OnboardingReplayRequest.NONE -> Unit
        }
    }

    LaunchedEffect(visibleDestinations) {
        if (currentDest !in visibleDestinations) {
            currentDest = NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, visibleDestinations)
        }
    }

    LaunchedEffect(pendingPairingDeepLinkUri) {
        if (!pendingPairingDeepLinkUri.isNullOrBlank()) {
            currentDest = UiDestinationId.HUB
        }
    }

    val tasks by repository.observeTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    val bosses by repository.observeBossStates().collectAsStateWithLifecycle(initialValue = emptyList())
    val relics by repository.observeRelicRewards().collectAsStateWithLifecycle(initialValue = emptyList())
    val transactions by repository.observeTransactions().collectAsStateWithLifecycle(initialValue = emptyList())
    val activityEvents by repository.observeActivityEvents().collectAsStateWithLifecycle(initialValue = emptyList())
    val workoutSessions by repository.observeWorkoutSessions().collectAsStateWithLifecycle(initialValue = emptyList())
    val dungeonRuns by repository.observeDungeonRuns().collectAsStateWithLifecycle(initialValue = emptyList())
    val unlockedSkillIds by repository.observeUnlockedSkillIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val unlockedStoryIds by repository.observeUnlockedStoryIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val ownedBoonIds by repository.observeOwnedBoonIds().collectAsStateWithLifecycle(initialValue = emptySet())

    LaunchedEffect(workoutSessions) {
        shellState.spokeState = shellState.spokeState.copy(workoutSessions = workoutSessions)
    }

    val activeBoss = remember(bosses, selectedBossId) {
        bosses.firstOrNull { it.id == selectedBossId }
            ?: bosses.firstOrNull { !it.defeated }
            ?: bosses.firstOrNull()
    }
    val activeRun = remember(dungeonRuns) {
        dungeonRuns.firstOrNull { !it.isBossDefeated } ?: dungeonRuns.firstOrNull()
    }
    val curboxFocusActive = (shellState.spokeState.curboxResult as? CurboxSyncResult.Connected)?.focus?.active == true
    val activeModifiers = remember(unlockedSkillIds, ownedBoonIds) {
        (SkillTreeCatalog.aggregateModifiers(unlockedSkillIds) + StoryAndBoonCatalog.aggregateBoonModifiers(ownedBoonIds)).clamped()
    }
    val activeDungeonCurrentLayer = remember(activeRun) {
        val run = activeRun ?: return@remember 0
        val graph = run.graphJson?.let { raw ->
            runCatching {
                dungeonGraphJson.decodeFromString(DungeonMapGraph.serializer(), raw)
            }.getOrNull()
        } ?: DungeonMapGenerator.generate(run.seed)
        graph.nodeById(run.currentNodeId)?.layer ?: 0
    }

    LaunchedEffect(activeBoss?.id) {
        shellState.activeBossId = activeBoss?.id
        if (dungeonRuns.isEmpty()) {
            repository.ensureActiveDungeonRun(
                bossId = activeBoss?.id,
                bossName = activeBoss?.name,
                nowEpochMs = System.currentTimeMillis()
            )
        }
    }

    val handleBossDefeatSignals: (Boolean, Set<String>, Long) -> Unit = { defeatedNow, unlockedThemes, seedMs ->
        if (defeatedNow) {
            val choices = StoryAndBoonCatalog.pickThreeBoonChoices(seed = seedMs, ownedIds = ownedBoonIds)
            if (choices.isNotEmpty()) shellState.pendingBoonChoices = choices
            val freshTheme = unlockedThemes.firstOrNull { it !in uiConfig.unlockedBossThemeIds }
                ?: unlockedThemes.lastOrNull()
            if (freshTheme != null) shellState.newlyUnlockedThemeId = freshTheme
            activeBoss?.let { boss ->
                eventBus.tryEmit(
                    HabitatEvent.BossDefeated(
                        bossId = boss.id,
                        bossName = boss.name,
                        unlockedThemeIds = unlockedThemes,
                        timestampEpochMs = seedMs
                    )
                )
            }
        }
    }

    LaunchedEffect(shellState.pendingBossDefeatSignal) {
        shellState.pendingBossDefeatSignal?.let { (themes, seedMs) ->
            shellState.pendingBossDefeatSignal = null
            handleBossDefeatSignals(true, themes, seedMs)
        }
    }

    val refreshEnabledSpokes: () -> Unit = {
        scope.launch {
            if (enabledSpokes.isEmpty()) return@launch
            shellState.spokeState = shellState.spokeState.copy(isSyncing = true)
            val outcome = container.spokeCoordinator.syncEnabledSpokes(
                currentState = shellState.spokeState,
                enabledSpokes = enabledSpokes,
                selectedCurboxPackage = selectedCurboxPackage,
                financeSmsScanEnabled = financeSmsScanEnabled,
                activeBossId = activeBoss?.id
            )
            shellState.spokeState = outcome.dashboardState
            if (outcome.lastUnlockedRelic != null) shellState.lastUnlockedRelic = outcome.lastUnlockedRelic
            handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, outcome.eventSeedMs)
        }
    }

    // Foreground-only resume sync (zero background daemons or WorkManager)
    DisposableEffect(lifecycleOwner, enabledSpokes, selectedCurboxPackage) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && enabledSpokes.isNotEmpty()) {
                refreshEnabledSpokes()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(enabledSpokes, selectedCurboxPackage, refreshTriggerKey) {
        if (enabledSpokes.isNotEmpty()) refreshEnabledSpokes()
    }

    val onOpenNotificationAccess: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Unable to open Notification Access settings") }
        }
    }
    val onToggleSmsScanAction: (Boolean) -> Unit = { enable ->
        if (enable) launchers.requestSmsPermission()
        else onSetFinanceSmsScanEnabled(false)
    }
    val onRunSmsScanNowAction: () -> Unit = {
        scope.launch {
            val res = container.spokeCoordinator.scanFinanceSmsNow()
            shellState.spokeState = shellState.spokeState.copy(lastFinanceSmsResult = res)
            if (res is FinanceSmsScanResult.PermissionDenied) {
                launchers.requestSmsPermission()
            }
        }
    }
    val onSaveParsedTxAction: (ParsedTransaction) -> Unit = { tx ->
        scope.launch {
            val saved = repository.saveTransactionIfUnique(tx)
            if (saved) {
                eventBus.tryEmit(
                    HabitatEvent.FinanceLedgerUpdated(
                        insertedCount = 1,
                        netDeltaMinorUnits = tx.amountMinorUnits,
                        currencyCode = tx.currency,
                        timestampEpochMs = System.currentTimeMillis()
                    )
                )
            }
            snackbarHostState.showSnackbar(
                if (saved) "Saved parsed transaction locally."
                else "Duplicate collapsed by 10-min sliding-window dedup."
            )
        }
    }

    val onAddTaskAction: (String, String, Boolean, Boolean, List<String>, Int?, Int?, String?) -> Unit =
        { title, tag, isFrog, isPr, subtaskTitles, evaluatedDmg, evaluatedXp, evalReason ->
            scope.launch {
                val nowMs = System.currentTimeMillis()
                val starterSubtasks = subtaskTitles
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { subTitle ->
                        TaskSubtask(
                            id = UUID.randomUUID().toString(),
                            title = subTitle,
                            isCompleted = false,
                            completedAtEpochMs = null
                        )
                    }
                val newTaskId = UUID.randomUUID().toString()
                repository.upsertTask(
                    HabitatTask(
                        id = newTaskId,
                        title = title,
                        tag = tag,
                        isFrog = isFrog,
                        isPr = isPr,
                        completed = false,
                        createdAtEpochMs = nowMs,
                        subtasks = starterSubtasks,
                        evaluatedDamageOverride = evaluatedDmg,
                        evaluatedXp = evaluatedXp,
                        evaluationReason = evalReason
                    )
                )
                eventBus.tryEmit(
                    HabitatEvent.TaskCreated(
                        taskId = newTaskId,
                        tag = tag,
                        isFrog = isFrog,
                        isPr = isPr,
                        timestampEpochMs = nowMs
                    )
                )
            }
        }

    val onCompleteTaskAction: (HabitatTask) -> Unit = { task ->
        scope.launch {
            val nowMs = System.currentTimeMillis()
            repository.completeTaskAndDamageBoss(
                taskId = task.id,
                bossId = activeBoss?.id,
                completedAtEpochMs = nowMs
            ).onSuccess { outcome ->
                lastHitDamage = outcome.damageDealt
                burstKey++
                eventBus.tryEmit(
                    HabitatEvent.TaskCompleted(
                        taskId = task.id,
                        damageDealt = outcome.damageDealt,
                        stepsAwarded = outcome.stepsAwarded,
                        timestampEpochMs = nowMs
                    )
                )
                if (outcome.damageDealt > 0 && outcome.updatedBoss != null) {
                    eventBus.tryEmit(
                        HabitatEvent.BossDamaged(
                            bossId = outcome.updatedBoss.id,
                            damageDealt = outcome.damageDealt,
                            remainingHp = outcome.updatedBoss.currentHp,
                            timestampEpochMs = nowMs
                        )
                    )
                }
                if (outcome.unlockedRelic != null) {
                    shellState.lastUnlockedRelic = outcome.unlockedRelic
                } else if (outcome.damageDealt > 0 && outcome.updatedBoss != null) {
                    val stepNote = if (outcome.stepsAwarded > 0) " • +${outcome.stepsAwarded} step" else ""
                    snackbarHostState.showSnackbar(
                        "Dealt ${outcome.damageDealt} HP to ${outcome.updatedBoss.name}$stepNote"
                    )
                }
                handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, nowMs)
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Could not complete task")
            }
        }
    }

    val onDeleteTaskAction: (String) -> Unit = { taskId ->
        scope.launch {
            repository.deleteTask(taskId)
            eventBus.tryEmit(HabitatEvent.TaskDeleted(taskId = taskId, timestampEpochMs = System.currentTimeMillis()))
        }
    }

    val onEvaluateTaskRewards: suspend (com.habitat.companion.v3.core.domain.ai.TaskRewardRequest) ->
        com.habitat.companion.v3.core.data.ai.RewardEvaluatorResult = { req ->
        container.geminiRewardEvaluator.evaluate(
            request = req,
            enabled = geminiRewardsEnabled,
            apiKey = container.secretVault.getGeminiApiKey(),
            modelId = geminiModelId
        )
    }

    val navLabelToday = stringResource(R.string.nav_today)
    val navLabelPulse = stringResource(R.string.nav_pulse)
    val navLabelHub = stringResource(R.string.nav_hub)
    val navLabelJourney = stringResource(R.string.nav_journey)
    val navLabelTasks = stringResource(R.string.nav_tasks)
    val navLabelBudget = stringResource(R.string.nav_budget)
    val navLabelFitness = stringResource(R.string.nav_fitness)
    val navLabelHealth = stringResource(R.string.nav_health)
    val navLabelAnki = stringResource(R.string.nav_anki)
    val navItems = remember(
        visibleDestinations,
        navLabelToday, navLabelPulse, navLabelHub, navLabelJourney,
        navLabelTasks, navLabelBudget, navLabelFitness, navLabelHealth, navLabelAnki
    ) {
        visibleDestinations.map { dest ->
            when (dest) {
                UiDestinationId.TODAY -> HabitatNavItemSpec(dest.name, navLabelToday, Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_today")
                UiDestinationId.PULSE -> HabitatNavItemSpec(dest.name, navLabelPulse, Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_tab_pulse")
                UiDestinationId.HUB -> HabitatNavItemSpec(dest.name, navLabelHub, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_tab_hub")
                UiDestinationId.JOURNEY -> HabitatNavItemSpec(dest.name, navLabelJourney, Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_journey")
                UiDestinationId.TASKS -> HabitatNavItemSpec(dest.name, navLabelTasks, Icons.Rounded.CheckBox, Icons.Outlined.CheckBox, "nav_tab_tasks")
                UiDestinationId.BUDGET -> HabitatNavItemSpec(dest.name, navLabelBudget, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_tab_budget")
                UiDestinationId.FITNESS -> HabitatNavItemSpec(dest.name, navLabelFitness, Icons.Rounded.FitnessCenter, Icons.Outlined.FitnessCenter, "nav_tab_fitness")
                UiDestinationId.HEALTH -> HabitatNavItemSpec(dest.name, navLabelHealth, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder, "nav_tab_health")
                UiDestinationId.ANKI -> HabitatNavItemSpec(dest.name, navLabelAnki, Icons.Rounded.School, Icons.Outlined.School, "nav_tab_anki")
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val navDecision = remember(
            visibleDestinations,
            onboardingState.enabledModules,
            gamblingSnapshot.gamblingEnabled,
            showSynergyOverlay,
            showBossesOverlay,
            showShopForgeOverlay,
            showCombatArenaOverlay,
            showSkillTreeOverlay,
            showWrappedOverlay,
            showGamblingOverlay,
            showSynergyDiscoveryOverlay,
            currentDest,
            maxWidth
        ) {
            val routeKey = when {
                showSynergyOverlay -> "SYNERGY_OVERLAY"
                showSynergyDiscoveryOverlay -> "SYNERGY_DISCOVERY_OVERLAY"
                showShopForgeOverlay -> "SHOP_FORGE_OVERLAY"
                showCombatArenaOverlay -> "COMBAT_ARENA_OVERLAY"
                showSkillTreeOverlay -> "SKILL_TREE_OVERLAY"
                showWrappedOverlay -> "WRAPPED_OVERLAY"
                showGamblingOverlay -> "GAMBLING_OVERLAY"
                showBossesOverlay -> "BOSSES_OVERLAY"
                else -> currentDest.name
            }
            HabitatShellNavMapper.resolveShellNav(
                configured = visibleDestinations,
                enabledModules = onboardingState.enabledModules,
                gamblingEnabled = gamblingSnapshot.gamblingEnabled,
                currentRouteKey = routeKey,
                widthDp = maxWidth.value.toInt(),
                activeDeepFocusSession = RpgMoodAndScreenMapper.shouldAutoHideChrome(routeKey) || routeKey == "SKILL_TREE_OVERLAY"
            )
        }
        val compactNavItems = remember(navDecision.visibleTopLevelIds, navItems) {
            val byId = navItems.associateBy { it.id }
            navDecision.visibleTopLevelIds.mapNotNull { byId[it.name] }
        }
        val floatingTabItems = remember(compactNavItems) {
            compactNavItems.map { item ->
                HabitatFloatingTabItem(
                    id = item.id,
                    label = item.label,
                    selectedIcon = item.selectedIcon,
                    unselectedIcon = item.unselectedIcon,
                    testTag = item.testTag
                )
            }
        }

        val triggerSpokePermissionOrAction: (IntegrationId) -> Unit = { id ->
            when (id) {
                IntegrationId.CALENDAR -> launchers.requestCalendarPermission()
                IntegrationId.ANKI -> launchers.requestAnkiPermission()
                IntegrationId.TASKS -> launchers.requestTasksPermission()
                IntegrationId.HEALTH_CONNECT -> launchers.requestHealthPermissions()
                IntegrationId.FITNESS_OPENGYM -> launchers.openGymImportPicker()
                IntegrationId.FINANCE_ALERTS -> onOpenNotificationAccess()
                IntegrationId.CURBOX -> {
                    val installs = container.curboxGateway.discoverInstallations()
                    if (installs.isNotEmpty()) {
                        val pkg = installs.first().packageName
                        onSelectCurboxPackage(pkg)
                        launchers.launchCurboxApproval(pkg)
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("Install Curbox first to connect AIDL v7.") }
                    }
                }
            }
        }

        val activeRouteKey = when {
            showSynergyOverlay -> "SYNERGY_OVERLAY"
            showSynergyDiscoveryOverlay -> "SYNERGY_DISCOVERY_OVERLAY"
            showShopForgeOverlay -> "SHOP_FORGE_OVERLAY"
            showCombatArenaOverlay -> "COMBAT_ARENA_OVERLAY"
            showSkillTreeOverlay -> "SKILL_TREE_OVERLAY"
            showWrappedOverlay -> "WRAPPED_OVERLAY"
            showGamblingOverlay -> "GAMBLING_OVERLAY"
            showBossesOverlay -> "BOSSES_OVERLAY"
            else -> currentDest.name
        }

        val windowMetrics = remember(maxWidth, maxHeight) {
            HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
        }
        val activeContentRole = remember(activeRouteKey) {
            HabitatWindowLayoutSpec.contentRoleForRoute(activeRouteKey)
        }
        val routeMaxWidthDp = remember(windowMetrics.widthClass, activeContentRole, styleTokens.maxContentWidthDp) {
            HabitatWindowLayoutSpec.resolveRouteMaxWidthDp(
                widthClass = windowMetrics.widthClass,
                contentRole = activeContentRole,
                userMaxContentWidthDp = styleTokens.maxContentWidthDp.value.toInt()
            )?.dp ?: androidx.compose.ui.unit.Dp.Unspecified
        }
        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(
                modifier = contentModifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedContent(
                    targetState = activeRouteKey,
                    transitionSpec = {
                        if (reducedMotion || styleTokens.simpleMode || styleTokens.motionScale <= 0.01f) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (fadeIn(tween(180)) + slideInHorizontally {
                                (it * HabitatMotionPhysics.SWIPE_BACK_PARALLAX_FRACTION * 0.25f).toInt()
                            }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally {
                                (-it * HabitatMotionPhysics.SWIPE_BACK_PARALLAX_FRACTION).toInt()
                            })
                        }
                    },
                    label = "route_transition",
                    modifier = if (routeMaxWidthDp == androidx.compose.ui.unit.Dp.Unspecified) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = routeMaxWidthDp)
                    }
                ) { route ->
                    when (route) {
                        "SYNERGY_OVERLAY" -> SynergyOverviewScreen(
                            enabledSpokes = enabledSpokes,
                            onOpenWizard = { spokeId -> synergyWizardSpoke = spokeId },
                            onInstallLinkFailed = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            onBack = { showSynergyOverlay = false }
                        )

                        "SYNERGY_DISCOVERY_OVERLAY" -> SynergyDiscoveryRoute(
                            container = container,
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showSynergyDiscoveryOverlay = false }
                        )

                        "SHOP_FORGE_OVERLAY" -> ShopAndForgeRoute(
                            container = container,
                            rpgEngineEnabled = isRpgEngineEnabled(onboardingState.enabledModules),
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showShopForgeOverlay = false }
                        )

                        "COMBAT_ARENA_OVERLAY" -> CombatArenaRoute(
                            container = container,
                            rpgEngineEnabled = rpgEngineEnabled,
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showCombatArenaOverlay = false }
                        )

                        "SKILL_TREE_OVERLAY" -> SkillTreeOverlayRoute(
                            container = container,
                            unlockedLegacySkillIds = unlockedSkillIds,
                            totalLegacyPoints = maxOf(dungeonRuns.sumOf { it.skillPointsEarned }, bosses.count { it.defeated }),
                            onUnlockLegacySkill = { skillId ->
                                scope.launch {
                                    repository.unlockSkillNode(skillId, System.currentTimeMillis())
                                        .onSuccess { outcome ->
                                            if (outcome.newlyUnlocked) {
                                                snackbarHostState.showSnackbar("Skill unlocked • ${outcome.remainingPoints} SP left")
                                            }
                                        }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "Could not unlock skill")
                                        }
                                }
                            },
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showSkillTreeOverlay = false }
                        )

                        "WRAPPED_OVERLAY" -> WrappedViewerRoute(
                            container = container,
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showWrappedOverlay = false }
                        )

                        "GAMBLING_OVERLAY" -> GamblingFairPlayRoute(
                            container = container,
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showGamblingOverlay = false }
                        )

                        "BOSSES_OVERLAY", UiDestinationId.JOURNEY.name -> {
                            if (route == "BOSSES_OVERLAY") {
                                BackHandler { showBossesOverlay = false }
                            }
                            ProvideCanonicalSkillTreeBinding(
                                container = container,
                                scope = scope,
                                snackbarHostState = snackbarHostState
                            ) {
                                JourneyScreen(
                                    bosses = bosses,
                                    activeBossId = activeBoss?.id,
                                    relics = relics,
                                    tasks = tasks,
                                    activityEvents = activityEvents,
                                    workouts = workoutSessions,
                                    transactions = transactions,
                                    dungeonRuns = dungeonRuns,
                                    unlockedSkillIds = unlockedSkillIds,
                                    unlockedStoryIds = unlockedStoryIds,
                                    ownedBoonIds = ownedBoonIds,
                                    unlockedBossThemeIds = uiConfig.unlockedBossThemeIds,
                                    curboxFocusActive = curboxFocusActive,
                                    lastHitKey = burstKey,
                                    lastHitDamage = lastHitDamage,
                                    pendingBoonChoices = shellState.pendingBoonChoices,
                                    newlyUnlockedThemeId = shellState.newlyUnlockedThemeId,
                                    onSelectActiveBoss = { bossId -> selectedBossId = bossId },
                                    onCreateBoss = { name, maxHp ->
                                        scope.launch {
                                            val nowMs = System.currentTimeMillis()
                                            val newBoss = BossState(
                                                id = UUID.randomUUID().toString(),
                                                name = name,
                                                weekStartEpochDay = LocalDate.now().toEpochDay(),
                                                maxHp = maxHp,
                                                currentHp = maxHp,
                                                defeated = false,
                                                resetCount = 0,
                                                startDateEpochMs = nowMs
                                            )
                                            repository.upsertBoss(newBoss)
                                            selectedBossId = newBoss.id
                                            if (dungeonRuns.isEmpty()) {
                                                repository.ensureActiveDungeonRun(newBoss.id, newBoss.name, nowMs)
                                            }
                                        }
                                    },
                                    onExamWeekReset = { bossId ->
                                        scope.launch {
                                            repository.resetBossZeroPunishment(
                                                bossId = bossId,
                                                clearDefeatedFlag = true,
                                                newWeekStartEpochDay = LocalDate.now().toEpochDay(),
                                                newStartDateEpochMs = System.currentTimeMillis()
                                            ).onSuccess { boss ->
                                                snackbarHostState.showSnackbar("${boss.name} reset kindly to ${boss.maxHp} HP")
                                            }
                                        }
                                    },
                                    onAdvanceToNode = { runId, nodeId ->
                                        scope.launch {
                                            val nowMs = System.currentTimeMillis()
                                            repository.advanceDungeonNode(runId, nodeId, nowMs)
                                                .onSuccess { move ->
                                                    eventBus.tryEmit(
                                                        HabitatEvent.DungeonStepTaken(
                                                            runId = runId,
                                                            nodeId = move.enteredNode.id,
                                                            nodeTypeName = move.enteredNode.type.name,
                                                            timestampEpochMs = nowMs
                                                        )
                                                    )
                                                    val msg = when {
                                                        move.lootAwarded -> "Loot Cache: +${move.bonusSkillPointAwarded} Skill Point"
                                                        move.unlockedStoryBeacon -> "Story Beacon unlocked a Chronicle chapter"
                                                        else -> "Advanced to ${move.enteredNode.title}"
                                                    }
                                                    snackbarHostState.showSnackbar(msg)
                                                }
                                                .onFailure { err ->
                                                    snackbarHostState.showSnackbar(err.message ?: "Unable to advance")
                                                }
                                        }
                                    },
                                    onStartNextRun = {
                                        scope.launch {
                                            val nextRun = repository.startNextDungeonRun(
                                                bossId = activeBoss?.id,
                                                bossName = activeBoss?.name,
                                                nowEpochMs = System.currentTimeMillis()
                                            )
                                            snackbarHostState.showSnackbar("Started Week ${nextRun.weekIndex} procedural run")
                                        }
                                    },
                                    onUnlockSkill = { skillId ->
                                        scope.launch {
                                            repository.unlockSkillNode(skillId, System.currentTimeMillis())
                                                .onSuccess { outcome ->
                                                    if (outcome.newlyUnlocked) {
                                                        snackbarHostState.showSnackbar("Skill unlocked • ${outcome.remainingPoints} SP left")
                                                    }
                                                }
                                                .onFailure { err ->
                                                    snackbarHostState.showSnackbar(err.message ?: "Could not unlock skill")
                                                }
                                        }
                                    },
                                    onPickBoon = { boonId ->
                                        scope.launch {
                                            val saved = repository.draftBoon(boonId, activeRun?.runId, System.currentTimeMillis())
                                            shellState.pendingBoonChoices = emptyList()
                                            if (saved) {
                                                val name = StoryAndBoonCatalog.boonById(boonId)?.name ?: "Boon"
                                                snackbarHostState.showSnackbar("Drafted $name")
                                            }
                                        }
                                    },
                                    onDismissBoonDraft = { shellState.pendingBoonChoices = emptyList() },
                                    onApplyBossTheme = { themeId ->
                                        if (themeId in uiConfig.unlockedBossThemeIds) {
                                            onUpdateUiConfig(
                                                uiConfig.copy(
                                                    paletteMode = ThemePaletteMode.BOSS_UNLOCKED,
                                                    activePresetId = themeId
                                                )
                                            )
                                            scope.launch { snackbarHostState.showSnackbar("Equipped Boss Theme") }
                                        }
                                    },
                                    onDismissUnlockedThemeBanner = { shellState.newlyUnlockedThemeId = null },
                                    initialTab = initialJourneyTab,
                                    rpgEngineEnabled = isRpgEngineEnabled(onboardingState.enabledModules),
                                    rpgCoreSnapshot = rpgCoreSnapshot,
                                    synergyBuffs = synergySnapshot.activeBuffs,
                                    onOpenShopForge = { showShopForgeOverlay = true },
                                    onOpenCombatArena = { showCombatArenaOverlay = true },
                                    onOpenWrapped = { showWrappedOverlay = true },
                                    onOpenSynergyBoard = { showSynergyDiscoveryOverlay = true },
                                    onEnableRpgEngine = {
                                        scope.launch {
                                            container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.RPG_ENGINE, true)
                                            snackbarHostState.showSnackbar("RPG Engine enabled.")
                                        }
                                    }
                                )
                            }
                        }

                        UiDestinationId.PULSE.name -> PulseScreen(
                            tasks = tasks,
                            activityEvents = activityEvents,
                            enabledSpokes = enabledSpokes,
                            spokeState = shellState.spokeState,
                            financeSmsScanEnabled = financeSmsScanEnabled,
                            transactions = transactions,
                            onImportOpenGymJson = launchers.openGymImportPicker,
                            onRequestHealthPermissions = launchers.requestHealthPermissions,
                            onOpenNotificationAccessSettings = onOpenNotificationAccess,
                            onToggleFinanceSmsScan = onToggleSmsScanAction,
                            onRunFinanceSmsScanNow = onRunSmsScanNowAction,
                            onDeleteTransaction = { hash -> scope.launch { repository.deleteTransaction(hash) } },
                            onClearAllTransactions = { scope.launch { repository.clearAllTransactions() } },
                            onSaveParsedTransaction = onSaveParsedTxAction,
                            onOpenHubSpokes = { currentDest = UiDestinationId.HUB },
                            activeRun = activeRun,
                            relics = relics,
                            ownedBoonCount = ownedBoonIds.size,
                            modifiers = activeModifiers
                        )

                        UiDestinationId.BUDGET.name -> StandaloneBudgetScreen(
                            financeSpokeEnabled = IntegrationId.FINANCE_ALERTS in enabledSpokes,
                            smsScanEnabled = financeSmsScanEnabled,
                            transactions = transactions,
                            lastSmsScanResult = shellState.spokeState.lastFinanceSmsResult,
                            onOpenNotificationAccessSettings = onOpenNotificationAccess,
                            onToggleSmsScan = onToggleSmsScanAction,
                            onRunSmsScanNow = onRunSmsScanNowAction,
                            onDeleteTransaction = { hash -> scope.launch { repository.deleteTransaction(hash) } },
                            onClearAllTransactions = { scope.launch { repository.clearAllTransactions() } },
                            onSaveParsedTransaction = onSaveParsedTxAction,
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.FITNESS.name -> StandaloneFitnessScreen(
                            enabled = IntegrationId.FITNESS_OPENGYM in enabledSpokes,
                            state = shellState.spokeState,
                            onImportJson = launchers.openGymImportPicker,
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.HEALTH.name -> StandaloneHealthScreen(
                            enabled = IntegrationId.HEALTH_CONNECT in enabledSpokes,
                            state = shellState.spokeState,
                            onRequestPermissions = launchers.requestHealthPermissions,
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.ANKI.name -> StandaloneAnkiScreen(
                            enabled = IntegrationId.ANKI in enabledSpokes,
                            state = shellState.spokeState,
                            onRequestPermission = launchers.requestAnkiPermission,
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.TASKS.name -> TasksScreen(
                            tasks = tasks,
                            geminiRewardsEnabled = geminiRewardsEnabled,
                            geminiKeyConfigured = maskedGeminiKeyPreview != null,
                            onEvaluateTaskRewards = onEvaluateTaskRewards,
                            onAddTask = onAddTaskAction,
                            onAddSubtask = { taskId, subTitle ->
                                scope.launch { repository.addSubtask(taskId, subTitle) }
                            },
                            onToggleSubtask = { subtaskId, completed ->
                                scope.launch {
                                    repository.toggleSubtask(subtaskId, completed, System.currentTimeMillis())
                                }
                            },
                            onDeleteSubtask = { subtaskId ->
                                scope.launch { repository.deleteSubtask(subtaskId) }
                            },
                            onCompleteTask = onCompleteTaskAction,
                            onDeleteTask = onDeleteTaskAction
                        )

                        UiDestinationId.TODAY.name -> TodayScreen(
                            tasks = tasks,
                            activityEvents = activityEvents,
                            activeBoss = activeBoss,
                            enabledSpokes = enabledSpokes,
                            spokeState = shellState.spokeState,
                            onRefreshSpokes = refreshEnabledSpokes,
                            onRequestCurboxPermission = launchers.launchCurboxApproval,
                            onSelectCurboxPackage = onSelectCurboxPackage,
                            onStartCurboxFocus = { pkg, groupId, minutes ->
                                scope.launch {
                                    when (val res = container.spokeCoordinator.startCurboxFocus(pkg, groupId, minutes)) {
                                        is CurboxStartResult.Started -> {
                                            snackbarHostState.showSnackbar("Started ${res.minutes}-min Curbox focus session (+1 step)")
                                            refreshEnabledSpokes()
                                        }
                                        is CurboxStartResult.Denied -> snackbarHostState.showSnackbar(res.reason)
                                        is CurboxStartResult.Failed -> snackbarHostState.showSnackbar(res.reason)
                                    }
                                }
                            },
                            onRequestAnkiPermission = launchers.requestAnkiPermission,
                            onRequestTasksPermission = launchers.requestTasksPermission,
                            onRequestCalendarPermission = launchers.requestCalendarPermission,
                            onImportOpenGymJson = launchers.openGymImportPicker,
                            onRequestHealthPermissions = launchers.requestHealthPermissions,
                            onAddTask = onAddTaskAction,
                            onAddSubtask = { taskId, subTitle ->
                                scope.launch { repository.addSubtask(taskId, subTitle) }
                            },
                            onToggleSubtask = { subtaskId, completed ->
                                scope.launch {
                                    repository.toggleSubtask(subtaskId, completed, System.currentTimeMillis())
                                }
                            },
                            onDeleteSubtask = { subtaskId ->
                                scope.launch { repository.deleteSubtask(subtaskId) }
                            },
                            onActivateCalendarSpoke = {
                                onSetSpokeEnabled(IntegrationId.CALENDAR, true)
                                launchers.requestCalendarPermission()
                            },
                            geminiRewardsEnabled = geminiRewardsEnabled,
                            geminiKeyConfigured = maskedGeminiKeyPreview != null,
                            onEvaluateTaskRewards = onEvaluateTaskRewards,
                            onCompleteTask = onCompleteTaskAction,
                            onDeleteTask = onDeleteTaskAction,
                            lastUnlockedRelic = shellState.lastUnlockedRelic,
                            onDismissRelicDialog = { shellState.lastUnlockedRelic = null },
                            burstKey = burstKey,
                            dungeonCurrentLayer = activeDungeonCurrentLayer,
                            dungeonLayerCount = DungeonMapGenerator.LAYER_COUNT,
                            dungeonStepsReady = activeRun?.availableSteps ?: 0,
                            curboxFocusActive = curboxFocusActive,
                            examLockdownRecommended = synergySnapshot.activeBuffs.examLockdownRecommended,
                            examWindowLabel = synergySnapshot.activeBuffs.examWindowLabel,
                            reviewShieldActive = synergySnapshot.activeBuffs.reviewShieldActive,
                            stagedVoiceDraftCount = synergySnapshot.stagedVoiceCandidates.size,
                            warRoomSplitActive = synergySnapshot.activeBuffs.warRoomSplitActive,
                            onOpenAnki = {
                                if (UiDestinationId.ANKI in visibleDestinations) currentDest = UiDestinationId.ANKI
                                else currentDest = UiDestinationId.HUB
                            },
                            onOpenBosses = {
                                if (UiDestinationId.JOURNEY in visibleDestinations) {
                                    currentDest = UiDestinationId.JOURNEY
                                } else {
                                    showBossesOverlay = true
                                }
                            }
                        )

                        UiDestinationId.HUB.name -> {
                            val spokePermissionsGranted = remember(enabledSpokes, shellState.spokeState, financeSmsScanEnabled, context) {
                                val notifEnabled = NotificationManagerCompat
                                    .getEnabledListenerPackages(context)
                                    .contains(context.packageName)
                                val hasPerm: (String) -> Boolean = { perm ->
                                    ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                                }
                                mapOf(
                                    IntegrationId.CURBOX to ((shellState.spokeState.curboxResult as? CurboxSyncResult.Connected)?.isGranted == true),
                                    IntegrationId.ANKI to (
                                        hasPerm("com.ichi2.anki.permission.READ_WRITE_DATABASE") &&
                                            shellState.spokeState.ankiResult !is AnkiSyncResult.PermissionDenied &&
                                            shellState.spokeState.ankiResult !is AnkiSyncResult.ApiDisabledOrUninitialized
                                        ),
                                    IntegrationId.TASKS to hasPerm("org.tasks.permission.READ_TASKS"),
                                    IntegrationId.CALENDAR to hasPerm(Manifest.permission.READ_CALENDAR),
                                    IntegrationId.FITNESS_OPENGYM to true,
                                    IntegrationId.HEALTH_CONNECT to (shellState.spokeState.healthResult is HealthConnectSyncResult.Success),
                                    IntegrationId.FINANCE_ALERTS to (notifEnabled || (financeSmsScanEnabled && hasPerm(Manifest.permission.READ_SMS)))
                                )
                            }
                            ControlShellScreen(
                                uiConfig = uiConfig,
                                systemDark = systemDark,
                                enabledModules = onboardingState.enabledModules,
                                enabledSpokes = enabledSpokes,
                                spokePermissionsGranted = spokePermissionsGranted,
                                rpgEngineEnabled = rpgEngineEnabled,
                                gamblingEnabled = gamblingSnapshot.gamblingEnabled,
                                taskCount = tasks.size,
                                dungeonRunCount = dungeonRuns.size,
                                hasSeenShellOverhaulBanner = hasSeenShellOverhaulBanner,
                                hasExportedBackup = hasExportedBackup,
                                financeSmsScanEnabled = financeSmsScanEnabled,
                                transactions = transactions,
                                lastSmsScanResult = shellState.spokeState.lastFinanceSmsResult,
                                extensionBanner = shellState.extensionBanner,
                                backupBanner = shellState.backupBanner,
                                presetStatusBanner = shellState.presetStatusBanner,
                                pendingImportDto = shellState.pendingImportDto,
                                geminiRewardsEnabled = geminiRewardsEnabled,
                                geminiModelId = geminiModelId,
                                maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                                localDeviceId = localDeviceId,
                                pairedDevices = pairedDevices,
                                seenPairingNonces = seenPairingNonces,
                                pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                                encryptedBackupBanner = shellState.encryptedBackupBanner,
                                onUpdateUiConfig = onUpdateUiConfig,
                                onDismissShellOverhaulBanner = { onSetHasSeenShellOverhaulBanner(true) },
                                onReopenShellOverhaulBanner = { onSetHasSeenShellOverhaulBanner(false) },
                                onResetUiAndNavToDefaults = onResetUiAndNavToDefaults,
                                onSetModuleEnabled = { moduleId, enable ->
                                    scope.launch {
                                        if (moduleId == HabitatModuleId.GAMBLING_STAKES) {
                                            container.rpgGamblingCoordinator.setGamblingEnabled(enable)
                                        }
                                        container.onboardingCoordinator.setModuleEnabled(moduleId, enable)
                                        moduleId.toIntegrationIdOrNull()?.let { spokeId ->
                                            onSetSpokeEnabled(spokeId, enable)
                                            if (enable) {
                                                eventBus.tryEmit(
                                                    HabitatEvent.IntegrationActivated(
                                                        integrationId = spokeId.name,
                                                        timestampEpochMs = System.currentTimeMillis()
                                                    )
                                                )
                                            } else if (spokeId == IntegrationId.FINANCE_ALERTS) {
                                                onSetFinanceSmsScanEnabled(false)
                                            }
                                        }
                                        if (moduleId == HabitatModuleId.GEMINI_AI) {
                                            onSetGeminiRewardsEnabled(enable)
                                        }
                                    }
                                },
                                onConfirmGamblingOptIn = {
                                    scope.launch {
                                        container.rpgGamblingCoordinator.setGamblingEnabled(true)
                                        container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.GAMBLING_STAKES, true)
                                        snackbarHostState.showSnackbar("Fair-Play Corner enabled (applyMultipliers = false).")
                                    }
                                },
                                onActivateSpoke = { id ->
                                    onSetSpokeEnabled(id, true)
                                    scope.launch {
                                        container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.fromIntegrationId(id), true)
                                    }
                                    eventBus.tryEmit(
                                        HabitatEvent.IntegrationActivated(
                                            integrationId = id.name,
                                            timestampEpochMs = System.currentTimeMillis()
                                        )
                                    )
                                    if (id != IntegrationId.FITNESS_OPENGYM && id != IntegrationId.FINANCE_ALERTS) {
                                        triggerSpokePermissionOrAction(id)
                                    }
                                },
                                onDeactivateSpoke = { id ->
                                    onSetSpokeEnabled(id, false)
                                    scope.launch {
                                        container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.fromIntegrationId(id), false)
                                    }
                                    if (id == IntegrationId.FINANCE_ALERTS) onSetFinanceSmsScanEnabled(false)
                                },
                                onTriggerSpokeAction = triggerSpokePermissionOrAction,
                                onRefreshSpokes = refreshEnabledSpokes,
                                onOpenSynergyOverview = { showSynergyOverlay = true },
                                onOpenSynergyDiscovery = { showSynergyDiscoveryOverlay = true },
                                onOpenToday = { currentDest = UiDestinationId.TODAY },
                                onOpenJourneyMap = {
                                    initialJourneyTab = JourneyTab.MAP
                                    if (UiDestinationId.JOURNEY in visibleDestinations) {
                                        currentDest = UiDestinationId.JOURNEY
                                    } else {
                                        showBossesOverlay = true
                                    }
                                },
                                onOpenCombatArena = { showCombatArenaOverlay = true },
                                onOpenSkillTree = { showSkillTreeOverlay = true },
                                onOpenShopForge = { showShopForgeOverlay = true },
                                onOpenWrapped = { showWrappedOverlay = true },
                                onOpenGambling = { showGamblingOverlay = true },
                                onRunSetup = {
                                    scope.launch { container.onboardingCoordinator.requestSetupReplay() }
                                },
                                onReplayWalkthrough = {
                                    scope.launch { container.onboardingCoordinator.requestWalkthroughReplay() }
                                },
                                onQuickCreate = { actionId ->
                                    when (actionId) {
                                        QuickCreateActionId.NEW_TASK -> {
                                            currentDest = if (UiDestinationId.TASKS in visibleDestinations) UiDestinationId.TASKS else UiDestinationId.TODAY
                                        }
                                        QuickCreateActionId.NEW_SUBTASK -> showQuickSubtaskDialog = true
                                        QuickCreateActionId.NEW_BOSS -> showQuickBossDialog = true
                                        QuickCreateActionId.NEW_DUNGEON_RUN -> {
                                            scope.launch {
                                                container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.RPG_ENGINE, true)
                                                val nextRun = repository.startNextDungeonRun(
                                                    bossId = activeBoss?.id,
                                                    bossName = activeBoss?.name,
                                                    nowEpochMs = System.currentTimeMillis()
                                                )
                                                snackbarHostState.showSnackbar("Started Week ${nextRun.weekIndex} dungeon run")
                                                showBossesOverlay = true
                                            }
                                        }
                                        QuickCreateActionId.SAVE_UI_PRESET -> {
                                            launchers.exportPreset("habitat-preset-${uiConfig.activePresetId}.json")
                                        }
                                        QuickCreateActionId.IMPORT_OPENGYM_WORKOUT -> launchers.openGymImportPicker()
                                        QuickCreateActionId.PASTE_FINANCE_TRANSACTION -> {
                                            if (UiDestinationId.BUDGET in visibleDestinations) {
                                                currentDest = UiDestinationId.BUDGET
                                            } else {
                                                currentDest = UiDestinationId.PULSE
                                            }
                                        }
                                        QuickCreateActionId.START_CURBOX_FOCUS -> showQuickCurboxDialog = true
                                    }
                                },
                                onToggleGeminiRewards = onSetGeminiRewardsEnabled,
                                onSelectGeminiModelId = onSetGeminiModelId,
                                onSaveGeminiApiKey = { key ->
                                    onSaveGeminiApiKey(key)
                                    scope.launch { snackbarHostState.showSnackbar("Saved Gemini key encrypted in AndroidKeyStore.") }
                                },
                                onClearGeminiApiKey = {
                                    onClearGeminiApiKey()
                                    scope.launch { snackbarHostState.showSnackbar("Removed Gemini API key.") }
                                },
                                onOpenNotificationAccessSettings = onOpenNotificationAccess,
                                onToggleFinanceSmsScan = onToggleSmsScanAction,
                                onRunFinanceSmsScanNow = onRunSmsScanNowAction,
                                onDeleteTransaction = { hash -> scope.launch { repository.deleteTransaction(hash) } },
                                onClearAllTransactions = { scope.launch { repository.clearAllTransactions() } },
                                onSaveParsedTransaction = onSaveParsedTxAction,
                                onImportExtensionManifestFile = launchers.openExtensionManifestPicker,
                                onValidateExtensionManifestJson = { rawJson ->
                                    shellState.extensionBanner = container.backupCoordinator.validateExtensionManifestRaw(rawJson)
                                },
                                onExportBackupClick = { launchers.exportJsonBackup("habitat-backup-${LocalDate.now()}.json") },
                                onImportBackupClick = launchers.importJsonBackup,
                                onExportPresetJson = { launchers.exportPreset("habitat-preset-${uiConfig.activePresetId}.json") },
                                onImportPresetJson = launchers.importPreset,
                                onConfirmImportOverwrite = { dto ->
                                    shellState.pendingImportDto = null
                                    scope.launch {
                                        runCatching { repository.replaceAllFromBackup(dto) }
                                            .onSuccess {
                                                shellState.backupBanner = BackupBannerState.Success(
                                                    "Imported ${dto.tasks.size} tasks, ${dto.bossStates.size} bosses, and ${dto.relicRewards.size} relics."
                                                )
                                            }
                                            .onFailure { err ->
                                                shellState.backupBanner = BackupBannerState.Error(err.message ?: "Import failed")
                                            }
                                    }
                                },
                                onCancelImportOverwrite = { shellState.pendingImportDto = null },
                                onClearPendingPairingDeepLink = onClearPendingPairingDeepLink,
                                onExportCurrentSnapshot = { repository.exportCurrentBackup() },
                                onApplyMergedSync = { outcome ->
                                    val nowMs = System.currentTimeMillis()
                                    repository.replaceAllFromBackup(outcome.mergeResult.merged)
                                    val updatedDevices = LanPairingGuard
                                        .registerPairedDevice(pairedDevices, outcome.updatedPairingPayload, nowMs)
                                    onSetPairedDevices(updatedDevices)
                                    onAddSeenPairingNonce(outcome.updatedPairingPayload.oneTimeNonce)
                                    eventBus.tryEmit(
                                        HabitatEvent.LanSyncMerged(
                                            peerDeviceId = outcome.updatedPairingPayload.deviceId,
                                            peerLabel = outcome.peerLabel,
                                            timestampEpochMs = nowMs
                                        )
                                    )
                                    snackbarHostState.showSnackbar("LAN sync complete with ${outcome.peerLabel}.")
                                },
                                onRevokePairedDevice = { deviceId ->
                                    onSetPairedDevices(LanPairingGuard.revokeDevice(pairedDevices, deviceId))
                                },
                                onRequestExportEncryptedBackup = { passphrase ->
                                    launchers.exportEncryptedBackup("habitat-backup-${LocalDate.now()}.hbtenc", passphrase)
                                },
                                onRequestImportEncryptedBackup = { passphrase ->
                                    launchers.importEncryptedBackup(passphrase)
                                },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                    }
                }
            }
        }

        val onSelectNav: (String) -> Unit = { id ->
            showSynergyOverlay = false
            showSynergyDiscoveryOverlay = false
            showShopForgeOverlay = false
            showCombatArenaOverlay = false
            showSkillTreeOverlay = false
            showWrappedOverlay = false
            showGamblingOverlay = false
            showBossesOverlay = false
            initialJourneyTab = null
            currentDest = UiDestinationId.valueOf(id)
        }

        synergyWizardSpoke?.let { spokeId ->
            val descriptor = remember(spokeId) { IntegrationRegistry.descriptorFor(spokeId) }
            val installed = remember(spokeId) { ExternalAppLauncher.isInstalled(context, spokeId) }
            SpokeSetupWizardSheet(
                descriptor = descriptor,
                isEnabled = spokeId in enabledSpokes,
                isExternalAppInstalled = installed,
                onDismiss = { synergyWizardSpoke = null },
                onActivateSpoke = {
                    synergyWizardSpoke = null
                    onSetSpokeEnabled(spokeId, true)
                    eventBus.tryEmit(
                        HabitatEvent.IntegrationActivated(
                            integrationId = spokeId.name,
                            timestampEpochMs = System.currentTimeMillis()
                        )
                    )
                    if (spokeId != IntegrationId.FITNESS_OPENGYM && spokeId != IntegrationId.FINANCE_ALERTS) {
                        triggerSpokePermissionOrAction(spokeId)
                    }
                },
                onDeactivateSpoke = {
                    synergyWizardSpoke = null
                    onSetSpokeEnabled(spokeId, false)
                    if (spokeId == IntegrationId.FINANCE_ALERTS) onSetFinanceSmsScanEnabled(false)
                },
                onGrantOrPick = { triggerSpokePermissionOrAction(spokeId) },
                onRefreshStatus = refreshEnabledSpokes,
                onOpenInstallFailed = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
            )
        }

        if (showSetupDialog) {
            HabitatFullSetupDialog(
                enabledModules = onboardingState.enabledModules,
                onToggleModule = { moduleId, enable ->
                    scope.launch {
                        container.onboardingCoordinator.setModuleEnabled(moduleId, enable)
                        moduleId.toIntegrationIdOrNull()?.let { spokeId -> onSetSpokeEnabled(spokeId, enable) }
                        if (moduleId == HabitatModuleId.GEMINI_AI) onSetGeminiRewardsEnabled(enable)
                    }
                },
                onComplete = {
                    showSetupDialog = false
                    scope.launch {
                        container.onboardingCoordinator.markSetupCompleted(true)
                        container.onboardingCoordinator.clearReplayRequest()
                        snackbarHostState.showSnackbar("Setup complete — all settings stay editable in Hub.")
                    }
                },
                onDismiss = {
                    showSetupDialog = false
                    scope.launch { container.onboardingCoordinator.clearReplayRequest() }
                }
            )
        }

        if (showWalkthroughDialog) {
            HabitatWalkthroughDialog(
                onComplete = {
                    showWalkthroughDialog = false
                    scope.launch {
                        container.onboardingCoordinator.markWalkthroughCompleted(true)
                        container.onboardingCoordinator.clearReplayRequest()
                        snackbarHostState.showSnackbar("Walkthrough complete.")
                    }
                },
                onDismiss = {
                    showWalkthroughDialog = false
                    scope.launch { container.onboardingCoordinator.clearReplayRequest() }
                }
            )
        }

        if (showQuickSubtaskDialog) {
            QuickCreateSubtaskDialog(
                tasks = tasks,
                onAddSubtask = { taskId, title ->
                    scope.launch {
                        repository.addSubtask(taskId, title)
                        snackbarHostState.showSnackbar("Added subtask \"$title\".")
                    }
                },
                onDismiss = { showQuickSubtaskDialog = false }
            )
        }

        if (showQuickBossDialog) {
            QuickCreateBossDialog(
                onCreateBoss = { name, maxHp ->
                    scope.launch {
                        container.onboardingCoordinator.setModuleEnabled(HabitatModuleId.RPG_ENGINE, true)
                        val nowMs = System.currentTimeMillis()
                        val newBoss = BossState(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            weekStartEpochDay = LocalDate.now().toEpochDay(),
                            maxHp = maxHp,
                            currentHp = maxHp,
                            defeated = false,
                            resetCount = 0,
                            startDateEpochMs = nowMs
                        )
                        repository.upsertBoss(newBoss)
                        selectedBossId = newBoss.id
                        snackbarHostState.showSnackbar("Created boss \"$name\" ($maxHp HP).")
                    }
                },
                onDismiss = { showQuickBossDialog = false }
            )
        }

        if (showQuickCurboxDialog) {
            QuickStartCurboxFocusDialog(
                defaultPackage = selectedCurboxPackage,
                onStartFocus = { pkg, groupId, minutes ->
                    scope.launch {
                        when (val res = container.spokeCoordinator.startCurboxFocus(pkg, groupId, minutes)) {
                            is CurboxStartResult.Started -> {
                                snackbarHostState.showSnackbar("Started ${res.minutes}-min Curbox focus session (+1 step)")
                                refreshEnabledSpokes()
                            }
                            is CurboxStartResult.Denied -> snackbarHostState.showSnackbar(res.reason)
                            is CurboxStartResult.Failed -> snackbarHostState.showSnackbar(res.reason)
                        }
                    }
                },
                onDismiss = { showQuickCurboxDialog = false }
            )
        }

        val selectedNavId = when {
            showBossesOverlay && compactNavItems.any { it.id == UiDestinationId.JOURNEY.name } -> UiDestinationId.JOURNEY.name
            else -> currentDest.name
        }
        val compactBarMode = HabitatShellNavMapper.resolveCompactNavBarMode(
            tabCount = compactNavItems.size,
            preferredChromeStyle = uiConfig.navChromeStyle,
            simpleMode = styleTokens.simpleMode
        )

        HabitatAdaptiveScaffold(
            containerColor = Color.Transparent,
            allowFullWidthContent = true,
            navigationRail = {
                if (navDecision.shouldShowNavBar) {
                    val forceCollapsed = HabitatWindowLayoutSpec.shouldCollapseNavRail(
                        widthClass = windowMetrics.widthClass,
                        labelModeAllowsExpanded = styleTokens.navLabelMode != com.habitat.companion.v3.core.domain.ui.NavLabelMode.ICON_ONLY
                    )
                    HabitatWideNavigationRail(
                        items = compactNavItems,
                        selectedId = selectedNavId,
                        labelMode = styleTokens.navLabelMode,
                        forceCollapsed = forceCollapsed,
                        onSelect = onSelectNav
                    )
                }
            },
            floatingBar = {
                if (compactBarMode == CompactNavBarMode.FLOATING_PILL && floatingTabItems.size in 3..5) {
                    HabitatFloatingNavBar(
                        items = floatingTabItems,
                        selectedId = selectedNavId,
                        onSelect = onSelectNav,
                        visible = navDecision.shouldShowNavBar,
                        labelMode = styleTokens.navLabelMode
                    )
                } else if (navDecision.shouldShowNavBar && compactNavItems.isNotEmpty()) {
                    HabitatShortNavigationBar(
                        items = compactNavItems,
                        selectedId = selectedNavId,
                        labelMode = styleTokens.navLabelMode,
                        onSelect = onSelectNav
                    )
                }
            }
        ) { _ ->
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
