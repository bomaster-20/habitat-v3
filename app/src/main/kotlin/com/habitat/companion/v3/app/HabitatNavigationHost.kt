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
import com.habitat.companion.v3.core.design.components.HabitatWideNavigationRail
import com.habitat.companion.v3.core.design.theme.HabitatMotionPhysics
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.shell.HabitatShellNavMapper
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.rpg.BoonDefinition
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import com.habitat.companion.v3.core.domain.sync.LanPairingGuard
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.feature.budget.BackupBannerState
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.feature.budget.HubScreen
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SynergyOverviewScreen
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

    val visibleDestinations = remember(uiConfig.navDestinations, enabledSpokes) {
        NavigationFilterResolver.resolveVisibleDestinations(
            configured = uiConfig.navDestinations,
            enabledSpokes = enabledSpokes,
            filterByActiveModules = true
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
    var showWrappedOverlay by rememberSaveable { mutableStateOf(false) }
    var showGamblingOverlay by rememberSaveable { mutableStateOf(false) }
    var showSynergyDiscoveryOverlay by rememberSaveable { mutableStateOf(false) }
    var initialJourneyTab by remember { mutableStateOf<JourneyTab?>(null) }
    var synergyWizardSpoke by remember { mutableStateOf<IntegrationId?>(null) }
    var selectedBossId by rememberSaveable { mutableStateOf<String?>(null) }
    var burstKey by remember { mutableIntStateOf(0) }
    var lastHitDamage by remember { mutableIntStateOf(0) }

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
                Json { ignoreUnknownKeys = true }.decodeFromString(DungeonMapGraph.serializer(), raw)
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

    val navItems = visibleDestinations.map { dest ->
        when (dest) {
            UiDestinationId.TODAY -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_today), Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_today")
            UiDestinationId.PULSE -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_pulse), Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_tab_pulse")
            UiDestinationId.HUB -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_hub), Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_tab_hub")
            UiDestinationId.JOURNEY -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_journey), Icons.Rounded.Shield, Icons.Outlined.Shield, "nav_tab_journey")
            UiDestinationId.TASKS -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_tasks), Icons.Rounded.CheckBox, Icons.Outlined.CheckBox, "nav_tab_tasks")
            UiDestinationId.BUDGET -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_budget), Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_tab_budget")
            UiDestinationId.FITNESS -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_fitness), Icons.Rounded.FitnessCenter, Icons.Outlined.FitnessCenter, "nav_tab_fitness")
            UiDestinationId.HEALTH -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_health), Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder, "nav_tab_health")
            UiDestinationId.ANKI -> HabitatNavItemSpec(dest.name, stringResource(R.string.nav_anki), Icons.Rounded.School, Icons.Outlined.School, "nav_tab_anki")
        }
    }

    val activePresetName = remember(uiConfig.activePresetId, uiConfig.customPresets) {
        HabitatBuiltInPresets.byId(uiConfig.activePresetId)?.name
            ?: uiConfig.customPresets.firstOrNull { it.id == uiConfig.activePresetId }?.name
            ?: if (uiConfig.activePresetId.startsWith("reroll_")) "Rerolled Palette" else "Custom"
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
                activeDeepFocusSession = RpgMoodAndScreenMapper.shouldAutoHideChrome(routeKey)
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
            HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(windowMetrics.widthClass, activeContentRole)?.dp
                ?: if (activeContentRole == com.habitat.companion.v3.core.ui.layout.HabitatContentRole.MULTI_PANE_WORKSPACE) {
                    androidx.compose.ui.unit.Dp.Unspecified
                } else {
                    styleTokens.maxContentWidthDp
                }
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
                            rpgEngineEnabled = isRpgEngineEnabled(onboardingState.enabledModules),
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onBack = { showCombatArenaOverlay = false }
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
                                    onOpenSynergyBoard = { showSynergyDiscoveryOverlay = true }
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
                            HubScreen(
                                uiConfig = uiConfig,
                                systemDark = systemDark,
                                enabledSpokes = enabledSpokes,
                                spokePermissionsGranted = spokePermissionsGranted,
                                taskCount = tasks.size,
                                dungeonRunCount = dungeonRuns.size,
                                setupBannerDismissed = setupBannerDismissed,
                                hasExportedBackup = hasExportedBackup,
                                financeSmsScanEnabled = financeSmsScanEnabled,
                                transactions = transactions,
                                lastSmsScanResult = shellState.spokeState.lastFinanceSmsResult,
                                extensionBanner = shellState.extensionBanner,
                                backupBanner = shellState.backupBanner,
                                presetStatusBanner = shellState.presetStatusBanner,
                                pendingImportDto = shellState.pendingImportDto,
                                onUpdateUiConfig = onUpdateUiConfig,
                                onDismissSetupBanner = { onSetSetupBannerDismissed(true) },
                                onReopenSetupBanner = { onSetSetupBannerDismissed(false) },
                                onActivateSpoke = { id ->
                                    onSetSpokeEnabled(id, true)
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
                                    if (id == IntegrationId.FINANCE_ALERTS) onSetFinanceSmsScanEnabled(false)
                                },
                                onTriggerSpokeAction = triggerSpokePermissionOrAction,
                                onRefreshSpokes = refreshEnabledSpokes,
                                onOpenSynergyOverview = { showSynergyOverlay = true },
                                onOpenToday = { currentDest = UiDestinationId.TODAY },
                                onOpenJourneyMap = {
                                    initialJourneyTab = JourneyTab.MAP
                                    if (UiDestinationId.JOURNEY in visibleDestinations) {
                                        currentDest = UiDestinationId.JOURNEY
                                    } else {
                                        showBossesOverlay = true
                                    }
                                },
                                onOpenJourneySkillTree = {
                                    initialJourneyTab = JourneyTab.SKILL_TREE
                                    if (UiDestinationId.JOURNEY in visibleDestinations) {
                                        currentDest = UiDestinationId.JOURNEY
                                    } else {
                                        showBossesOverlay = true
                                    }
                                },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                geminiRewardsEnabled = geminiRewardsEnabled,
                                geminiModelId = geminiModelId,
                                maskedGeminiKeyPreview = maskedGeminiKeyPreview,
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
                                activePresetName = activePresetName,
                                localDeviceId = localDeviceId,
                                pairedDevices = pairedDevices,
                                seenPairingNonces = seenPairingNonces,
                                pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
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
                                encryptedBackupBanner = shellState.encryptedBackupBanner,
                                onRequestExportEncryptedBackup = { passphrase ->
                                    launchers.exportEncryptedBackup("habitat-backup-${LocalDate.now()}.hbtenc", passphrase)
                                },
                                onRequestImportEncryptedBackup = { passphrase ->
                                    launchers.importEncryptedBackup(passphrase)
                                }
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
                        selectedId = currentDest.name,
                        labelMode = styleTokens.navLabelMode,
                        forceCollapsed = forceCollapsed,
                        onSelect = onSelectNav
                    )
                }
            },
            floatingBar = {
                if (floatingTabItems.size in 3..5) {
                    HabitatFloatingNavBar(
                        items = floatingTabItems,
                        selectedId = currentDest.name,
                        onSelect = onSelectNav,
                        visible = navDecision.shouldShowNavBar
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
