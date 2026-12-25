package com.habitat.companion.v3

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.v3.core.data.ai.GeminiRewardEvaluator
import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.BackupException
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.data.db.RoomHabitatRepository
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.data.preferences.DataStoreAppPreferencesRepository
import com.habitat.companion.v3.core.data.security.LocalSecretVault
import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.data.ui.UiConfigException
import com.habitat.companion.v3.core.design.components.HabitatFloatingPillNavBar
import com.habitat.companion.v3.core.design.components.HabitatLiquidBackground
import com.habitat.companion.v3.core.design.components.HabitatNavItemSpec
import com.habitat.companion.v3.core.design.components.HabitatShortNavigationBar
import com.habitat.companion.v3.core.design.components.HabitatWideNavigationRail
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.HabitatTheme
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.resolveIsDark
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.AnkiReviewDeltaCalculator
import com.habitat.companion.v3.core.domain.integration.TasksDeltaCalculator
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BoonDefinition
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.feature.budget.BackupBannerState
import com.habitat.companion.v3.feature.budget.HubScreen
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SynergyOverviewScreen
import com.habitat.companion.v3.feature.pulse.PulseScreen
import com.habitat.companion.v3.feature.rpg.JourneyScreen
import com.habitat.companion.v3.feature.rpg.JourneyTab
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.anki.AndroidAnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiGateway
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.calendar.AndroidCalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.curbox.AndroidCurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxContract
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxStartResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.tasks.AndroidTasksGateway
import com.habitat.companion.v3.integration.tasks.TasksGateway
import com.habitat.companion.v3.integration.tasks.TasksSyncResult
import com.habitat.companion.v3.ui.SpokeDashboardState
import com.habitat.companion.v3.ui.StandaloneAnkiScreen
import com.habitat.companion.v3.ui.StandaloneBudgetScreen
import com.habitat.companion.v3.ui.StandaloneFitnessScreen
import com.habitat.companion.v3.ui.StandaloneHealthScreen
import com.habitat.companion.v3.ui.TodayScreen
import com.ichi2.anki.HabitatFlashCardsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.provider.Settings
import androidx.health.connect.client.PermissionController
import com.habitat.companion.v3.core.data.hub.ExtensionManifestValidator
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationException
import com.habitat.companion.v3.core.domain.integration.HealthDeltaCalculator
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.integration.financealerts.AndroidFinanceSmsScanner
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.integration.fitness.AndroidFitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessGateway
import com.habitat.companion.v3.integration.fitness.FitnessImportResult
import com.habitat.companion.v3.integration.healthconnect.AndroidHealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var preferencesRepository: AppPreferencesRepository
    private lateinit var habitatRepository: HabitatRepository
    private lateinit var secretVault: LocalSecretVault
    private lateinit var geminiRewardEvaluator: GeminiRewardEvaluator
    private lateinit var curboxGateway: CurboxGateway
    private lateinit var ankiGateway: AnkiGateway
    private lateinit var tasksGateway: TasksGateway
    private lateinit var calendarGateway: CalendarGateway
    private lateinit var fitnessGateway: FitnessGateway
    private lateinit var healthConnectGateway: HealthConnectGateway
    private lateinit var financeSmsScanner: AndroidFinanceSmsScanner
    private val pendingDeepLinkState = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        capturePairingDeepLink(intent)
    }

    private fun capturePairingDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "habitatv3" && data.host == "pair") {
            pendingDeepLinkState.value = data.toString()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        capturePairingDeepLink(intent)
        preferencesRepository = DataStoreAppPreferencesRepository(applicationContext)
        val database = HabitatDatabase.getInstance(applicationContext)
        habitatRepository = RoomHabitatRepository(database, preferencesRepository)
        secretVault = LocalSecretVault(applicationContext)
        geminiRewardEvaluator = GeminiRewardEvaluator()

        curboxGateway = AndroidCurboxGateway(applicationContext)
        ankiGateway = AndroidAnkiGateway(applicationContext)
        tasksGateway = AndroidTasksGateway(applicationContext)
        calendarGateway = AndroidCalendarGateway(applicationContext)
        fitnessGateway = AndroidFitnessGateway(applicationContext)
        healthConnectGateway = AndroidHealthConnectGateway(applicationContext)
        financeSmsScanner = AndroidFinanceSmsScanner(applicationContext)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val themeMode by preferencesRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.AMOLED_DARK)
            val uiConfig by preferencesRepository.uiConfig
                .collectAsStateWithLifecycle(initialValue = HabitatUiConfig())
            val enabledSpokes by preferencesRepository.enabledSpokes
                .collectAsStateWithLifecycle(initialValue = emptySet())
            val selectedCurboxPkg by preferencesRepository.selectedCurboxPackage
                .collectAsStateWithLifecycle(initialValue = null)
            val financeSmsScanEnabled by preferencesRepository.financeSmsScanEnabled
                .collectAsStateWithLifecycle(initialValue = false)
            val geminiRewardsEnabled by preferencesRepository.geminiRewardsEnabled
                .collectAsStateWithLifecycle(initialValue = false)
            val geminiModelId by preferencesRepository.geminiModelId
                .collectAsStateWithLifecycle(initialValue = TaskRewardEngine.DEFAULT_MODEL)
            val setupBannerDismissed by preferencesRepository.setupBannerDismissed
                .collectAsStateWithLifecycle(initialValue = false)
            val hasExportedBackup by preferencesRepository.hasExportedBackup
                .collectAsStateWithLifecycle(initialValue = false)
            val savedDeviceId by preferencesRepository.localDeviceId
                .collectAsStateWithLifecycle(initialValue = null)
            val pairedDevices by preferencesRepository.pairedDevices
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val seenPairingNonces by preferencesRepository.seenPairingNonces
                .collectAsStateWithLifecycle(initialValue = emptySet())
            val pendingPairingDeepLinkUri by pendingDeepLinkState
            val resolvedDeviceId = savedDeviceId ?: remember { UUID.randomUUID().toString() }
            LaunchedEffect(savedDeviceId) {
                if (savedDeviceId.isNullOrBlank()) {
                    preferencesRepository.setLocalDeviceId(resolvedDeviceId)
                }
            }
            var maskedGeminiKeyPreview by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                maskedGeminiKeyPreview = secretVault.getMaskedPreview()
            }
            val systemDark = isSystemInDarkTheme()
            val scope = rememberCoroutineScope()

            val useDark = uiConfig.resolveIsDark(systemDark)
            LaunchedEffect(useDark) {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            HabitatTheme(uiConfig = uiConfig) {
                HabitatLiquidBackground {
                    HabitatAppShell(
                        themeMode = themeMode,
                        uiConfig = uiConfig,
                        systemDark = systemDark,
                        enabledSpokes = enabledSpokes,
                        selectedCurboxPackage = selectedCurboxPkg,
                        financeSmsScanEnabled = financeSmsScanEnabled,
                        geminiRewardsEnabled = geminiRewardsEnabled,
                        geminiModelId = geminiModelId,
                        setupBannerDismissed = setupBannerDismissed,
                        hasExportedBackup = hasExportedBackup,
                        localDeviceId = resolvedDeviceId,
                        pairedDevices = pairedDevices,
                        seenPairingNonces = seenPairingNonces,
                        pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                        onClearPendingPairingDeepLink = { pendingDeepLinkState.value = null },
                        maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                        secretVault = secretVault,
                        geminiRewardEvaluator = geminiRewardEvaluator,
                        repository = habitatRepository,
                        curboxGateway = curboxGateway,
                        ankiGateway = ankiGateway,
                        tasksGateway = tasksGateway,
                        calendarGateway = calendarGateway,
                        fitnessGateway = fitnessGateway,
                        healthConnectGateway = healthConnectGateway,
                        financeSmsScanner = financeSmsScanner,
                        onThemeSelected = { selected ->
                            scope.launch { preferencesRepository.setThemeMode(selected) }
                        },
                        onUpdateUiConfig = { next ->
                            scope.launch { preferencesRepository.setUiConfig(next) }
                        },
                        onSetSpokeEnabled = { id, enabled ->
                            scope.launch { preferencesRepository.setSpokeEnabled(id, enabled) }
                        },
                        onSelectCurboxPackage = { pkg ->
                            scope.launch { preferencesRepository.setSelectedCurboxPackage(pkg) }
                        },
                        onSetFinanceSmsScanEnabled = { enabled ->
                            scope.launch { preferencesRepository.setFinanceSmsScanEnabled(enabled) }
                        },
                        onSetGeminiRewardsEnabled = { enabled ->
                            scope.launch { preferencesRepository.setGeminiRewardsEnabled(enabled) }
                        },
                        onSetGeminiModelId = { modelId ->
                            scope.launch { preferencesRepository.setGeminiModelId(modelId) }
                        },
                        onSetSetupBannerDismissed = { dismissed ->
                            scope.launch { preferencesRepository.setSetupBannerDismissed(dismissed) }
                        },
                        onSetHasExportedBackup = { exported ->
                            scope.launch { preferencesRepository.setHasExportedBackup(exported) }
                        },
                        onSaveGeminiApiKey = { rawKey ->
                            scope.launch {
                                secretVault.saveGeminiApiKey(rawKey)
                                maskedGeminiKeyPreview = secretVault.getMaskedPreview()
                            }
                        },
                        onClearGeminiApiKey = {
                            scope.launch {
                                secretVault.clearGeminiApiKey()
                                maskedGeminiKeyPreview = null
                                preferencesRepository.setGeminiRewardsEnabled(false)
                            }
                        },
                        onSetPairedDevices = { next ->
                            scope.launch { preferencesRepository.setPairedDevices(next) }
                        },
                        onAddSeenPairingNonce = { nonce ->
                            scope.launch { preferencesRepository.addSeenPairingNonce(nonce) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitatAppShell(
    themeMode: ThemeMode,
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
    secretVault: LocalSecretVault,
    geminiRewardEvaluator: GeminiRewardEvaluator,
    repository: HabitatRepository,
    curboxGateway: CurboxGateway,
    ankiGateway: AnkiGateway,
    tasksGateway: TasksGateway,
    calendarGateway: CalendarGateway,
    fitnessGateway: FitnessGateway,
    healthConnectGateway: HealthConnectGateway,
    financeSmsScanner: AndroidFinanceSmsScanner,
    onThemeSelected: (ThemeMode) -> Unit,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onSetSpokeEnabled: (IntegrationId, Boolean) -> Unit,
    onSelectCurboxPackage: (String) -> Unit,
    onSetFinanceSmsScanEnabled: (Boolean) -> Unit,
    onSetGeminiRewardsEnabled: (Boolean) -> Unit,
    onSetGeminiModelId: (String) -> Unit,
    onSetSetupBannerDismissed: (Boolean) -> Unit,
    onSetHasExportedBackup: (Boolean) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    localDeviceId: String = "",
    pairedDevices: List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord> = emptyList(),
    seenPairingNonces: Set<String> = emptySet(),
    pendingPairingDeepLinkUri: String? = null,
    onClearPendingPairingDeepLink: () -> Unit = {},
    onSetPairedDevices: (List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>) -> Unit = {},
    onAddSeenPairingNonce: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val reducedMotion = HabitatMotion.isReducedMotion()
    val styleTokens = LocalHabitatStyleTokens.current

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
    var initialJourneyTab by remember { mutableStateOf<JourneyTab?>(null) }
    var synergyWizardSpoke by remember { mutableStateOf<IntegrationId?>(null) }
    var presetStatusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visibleDestinations) {
        if (currentDest !in visibleDestinations) {
            currentDest = NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, visibleDestinations)
        }
    }

    var selectedBossId by rememberSaveable { mutableStateOf<String?>(null) }
    var burstKey by remember { mutableIntStateOf(0) }
    var lastHitDamage by remember { mutableIntStateOf(0) }
    var lastUnlockedRelic by remember { mutableStateOf<RelicReward?>(null) }
    var pendingBoonChoices by remember { mutableStateOf<List<BoonDefinition>>(emptyList()) }
    var newlyUnlockedThemeId by remember { mutableStateOf<String?>(null) }
    var backupBanner by remember { mutableStateOf<BackupBannerState>(BackupBannerState.Idle) }
    var encryptedBackupBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var pendingEncryptedPassphrase by remember { mutableStateOf<String?>(null) }
    var extensionBanner by remember { mutableStateOf<ExtensionValidationBanner>(ExtensionValidationBanner.Idle) }
    var pendingImportDto by remember { mutableStateOf<HabitatBackupDto?>(null) }
    var spokeState by remember { mutableStateOf(SpokeDashboardState()) }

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
        spokeState = spokeState.copy(workoutSessions = workoutSessions)
    }

    val activeBoss = remember(bosses, selectedBossId) {
        bosses.firstOrNull { it.id == selectedBossId }
            ?: bosses.firstOrNull { !it.defeated }
            ?: bosses.firstOrNull()
    }
    val activeRun = remember(dungeonRuns) {
        dungeonRuns.firstOrNull { !it.isBossDefeated } ?: dungeonRuns.firstOrNull()
    }
    val curboxFocusActive = (spokeState.curboxResult as? CurboxSyncResult.Connected)?.focus?.active == true
    val activeModifiers = remember(unlockedSkillIds, ownedBoonIds) {
        (SkillTreeCatalog.aggregateModifiers(unlockedSkillIds) + StoryAndBoonCatalog.aggregateBoonModifiers(ownedBoonIds)).clamped()
    }
    val activeDungeonCurrentLayer = remember(activeRun) {
        val run = activeRun ?: return@remember 0
        val graph = run.graphJson?.let { raw ->
            runCatching {
                kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                    .decodeFromString(DungeonMapGraph.serializer(), raw)
            }.getOrNull()
        } ?: DungeonMapGenerator.generate(run.seed)
        graph.nodeById(run.currentNodeId)?.layer ?: 0
    }

    LaunchedEffect(activeBoss?.id) {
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
            if (choices.isNotEmpty()) pendingBoonChoices = choices
            val freshTheme = unlockedThemes.firstOrNull { it !in uiConfig.unlockedBossThemeIds }
                ?: unlockedThemes.lastOrNull()
            if (freshTheme != null) newlyUnlockedThemeId = freshTheme
        }
    }

    val refreshEnabledSpokes: () -> Unit = {
        scope.launch {
            if (enabledSpokes.isEmpty()) return@launch
            spokeState = spokeState.copy(isSyncing = true)
            val nowMs = System.currentTimeMillis()
            val todayEpochDay = LocalDate.now().toEpochDay()
            val zone = ZoneId.systemDefault()
            val startOfDayMs = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val endOfDayMs = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

            var next = spokeState.copy(isSyncing = false)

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
                            bossId = activeBoss?.id
                        ).onSuccess { outcome ->
                            if (outcome.unlockedRelic != null) lastUnlockedRelic = outcome.unlockedRelic
                            handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, nowMs)
                        }
                    } else {
                        repository.saveSpokeSyncState(computed.updatedState)
                    }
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
                            bossId = activeBoss?.id
                        ).onSuccess { outcome ->
                            if (outcome.unlockedRelic != null) lastUnlockedRelic = outcome.unlockedRelic
                            handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, nowMs)
                        }
                    } else {
                        repository.saveSpokeSyncState(computed.updatedState)
                    }
                }
                next = next.copy(tasksResult = tasksResult)
            }

            if (IntegrationId.CALENDAR in enabledSpokes) {
                val calResult = calendarGateway.fetchTodayAgenda(startOfDayMs, endOfDayMs)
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
                            bossId = activeBoss?.id
                        ).onSuccess { outcome ->
                            if (outcome.unlockedRelic != null) lastUnlockedRelic = outcome.unlockedRelic
                            handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, nowMs)
                        }
                    } else {
                        repository.saveSpokeSyncState(computed.updatedState)
                    }
                }
                next = next.copy(healthResult = hcResult)
            }

            if (IntegrationId.FINANCE_ALERTS in enabledSpokes && financeSmsScanEnabled) {
                val smsRes = financeSmsScanner.scanRecentInbox(repository, nowMs)
                next = next.copy(lastFinanceSmsResult = smsRes)
            }

            spokeState = next
        }
    }

    // Foreground-only resume sync (ZERO background services, BroadcastReceivers, or WorkManager)
    DisposableEffect(lifecycleOwner, enabledSpokes, selectedCurboxPackage) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && enabledSpokes.isNotEmpty()) {
                refreshEnabledSpokes()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(enabledSpokes, selectedCurboxPackage) {
        if (enabledSpokes.isNotEmpty()) refreshEnabledSpokes()
    }

    // Activation-time runtime permission launchers (NEVER requested on cold launch)
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (!granted) {
                snackbarHostState.showSnackbar("Calendar read access denied — Agenda card stays empty.")
            }
            refreshEnabledSpokes()
        }
    }

    val ankiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (!granted) {
                snackbarHostState.showSnackbar("AnkiDroid read access denied.")
            }
            refreshEnabledSpokes()
        }
    }

    val tasksPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (!granted) {
                snackbarHostState.showSnackbar("Tasks.org READ_TASKS denied.")
            }
            refreshEnabledSpokes()
        }
    }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            if (granted.isEmpty()) {
                snackbarHostState.showSnackbar("Health Connect read access denied.")
            }
            refreshEnabledSpokes()
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (granted) {
                onSetFinanceSmsScanEnabled(true)
                val res = financeSmsScanner.scanRecentInbox(repository)
                spokeState = spokeState.copy(lastFinanceSmsResult = res)
            } else {
                onSetFinanceSmsScanEnabled(false)
                snackbarHostState.showSnackbar("READ_SMS denied — you can still use Notification Access or Dry-Run Paste.")
            }
        }
    }

    val openGymImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val nowMs = System.currentTimeMillis()
            val todayEpochDay = LocalDate.now().toEpochDay()
            when (val res = fitnessGateway.importFromDocumentUri(uri, nowMs)) {
                is FitnessImportResult.Error -> {
                    spokeState = spokeState.copy(lastWorkoutImportStatus = res.message)
                    snackbarHostState.showSnackbar(res.message)
                }
                is FitnessImportResult.Success -> {
                    var importedNew = 0
                    var prCrits = 0
                    for (session in res.sessions) {
                        val damage = OpenGymBackupParser.bossDamageForWorkout(session)
                        val event = ActivityEvent(
                            id = "workout_${session.id}",
                            source = OpenGymBackupParser.SPOKE_ID,
                            epochDay = runCatching { LocalDate.parse(session.dateIso).toEpochDay() }.getOrDefault(todayEpochDay),
                            count = 1,
                            recordedAtEpochMs = session.startedAtEpochMs
                        )
                        repository.recordWorkoutSessionAndDamageBoss(
                            session = session,
                            event = event,
                            damageAmount = damage,
                            bossId = activeBoss?.id
                        ).onSuccess { outcome ->
                            if (outcome.recordedActivity) {
                                importedNew++
                                if (session.prCount > 0) prCrits++
                            }
                            if (outcome.unlockedRelic != null) lastUnlockedRelic = outcome.unlockedRelic
                            handleBossDefeatSignals(outcome.bossDefeatedNow, outcome.newlyUnlockedThemes, nowMs)
                        }
                    }
                    val msg = "Imported $importedNew new / ${res.sessions.size} workouts ($prCrits PR crits)."
                    spokeState = spokeState.copy(lastWorkoutImportStatus = msg)
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }
    }

    val extensionManifestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
                        ?: error("Unable to read manifest file")
                }
            }.getOrElse { err ->
                extensionBanner = ExtensionValidationBanner.Rejected(err.message ?: "Unable to read manifest")
                return@launch
            }
            ExtensionManifestValidator.validate(raw)
                .onSuccess { manifest -> extensionBanner = ExtensionValidationBanner.Verified(manifest) }
                .onFailure { err ->
                    extensionBanner = ExtensionValidationBanner.Rejected(
                        if (err is ExtensionValidationException) err.error.message else err.message ?: "Invalid manifest"
                    )
                }
        }
    }

    val curboxPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshEnabledSpokes()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val dto = repository.exportCurrentBackup()
                val jsonText = BackupCodec.exportToJson(dto)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
                dto
            }.onSuccess { dto ->
                onSetHasExportedBackup(true)
                backupBanner = BackupBannerState.Success(
                    "Exported v${dto.schemaVersion} backup (${dto.tasks.size} tasks, ${dto.bossStates.size} bosses, ${dto.relicRewards.size} relics)."
                )
            }.onFailure { err ->
                backupBanner = BackupBannerState.Error(
                    if (err is BackupException) err.error.message else err.message ?: "Export failed"
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to read selected file")
                }
            }.getOrElse { err ->
                backupBanner = BackupBannerState.Error(err.message ?: "Unable to read backup file")
                return@launch
            }

            BackupCodec.importFromJson(raw)
                .onSuccess { dto ->
                    pendingImportDto = dto
                    backupBanner = BackupBannerState.Idle
                }
                .onFailure { err ->
                    backupBanner = BackupBannerState.Error(
                        if (err is BackupException) err.error.message else err.message ?: "Invalid backup JSON"
                    )
                }
        }
    }

    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val passphrase = pendingEncryptedPassphrase
        pendingEncryptedPassphrase = null
        if (uri == null || passphrase.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val dto = repository.exportCurrentBackup()
                val sealed = withContext(Dispatchers.Default) {
                    com.habitat.companion.v3.core.data.backup.EncryptedBackupEnvelope.encrypt(dto, passphrase).getOrThrow()
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(sealed)
                    } ?: error("Unable to open encrypted backup destination")
                }
                dto to sealed.size
            }.onSuccess { (dto, sizeBytes) ->
                onSetHasExportedBackup(true)
                encryptedBackupBanner = true to "Exported encrypted .hbtenc (${sizeBytes / 1024 + 1} KB, ${dto.tasks.size} tasks)."
            }.onFailure { err ->
                encryptedBackupBanner = false to (err.message ?: "Encrypted backup export failed")
            }
        }
    }

    val importEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val passphrase = pendingEncryptedPassphrase
        pendingEncryptedPassphrase = null
        if (uri == null || passphrase.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val rawBytes = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Unable to read encrypted backup file")
                }
            }.getOrElse { err ->
                encryptedBackupBanner = false to (err.message ?: "Unable to read .hbtenc file")
                return@launch
            }
            val result = withContext(Dispatchers.Default) {
                com.habitat.companion.v3.core.data.backup.EncryptedBackupEnvelope.decrypt(rawBytes, passphrase)
            }
            result.onSuccess { dto ->
                pendingImportDto = dto
                encryptedBackupBanner = true to "Unlocked verified .hbtenc backup — confirm overwrite below."
            }.onFailure { err ->
                encryptedBackupBanner = false to (err.message ?: "Wrong passphrase or tampered .hbtenc file.")
            }
        }
    }

    val exportPresetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val preset = NamedUiPreset(
                    id = uiConfig.activePresetId,
                    name = HabitatBuiltInPresets.byId(uiConfig.activePresetId)?.name
                        ?: uiConfig.customPresets.firstOrNull { it.id == uiConfig.activePresetId }?.name
                        ?: "Habitat Preset",
                    config = uiConfig.withoutNestedPresets()
                )
                val encoded = HabitatUiConfigCodec.encodePreset(preset)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                        ?: error("Unable to open preset destination")
                }
                preset
            }.onSuccess { preset ->
                presetStatusBanner = "Exported preset \"${preset.name}\" via SAF."
            }.onFailure { err ->
                presetStatusBanner = if (err is UiConfigException) err.error.message else err.message ?: "Preset export failed"
            }
        }
    }

    val importPresetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
                        ?: error("Unable to read preset file")
                }
            }.getOrElse { err ->
                presetStatusBanner = err.message ?: "Unable to read preset file"
                return@launch
            }
            HabitatUiConfigCodec.decodePreset(raw)
                .onSuccess { imported ->
                    val mergedPresets = (listOf(imported) + uiConfig.customPresets.filterNot { it.id == imported.id })
                        .take(HabitatUiConfig.MAX_CUSTOM_PRESETS)
                    onUpdateUiConfig(
                        imported.config.copy(
                            activePresetId = imported.id,
                            customPresets = mergedPresets,
                            unlockedBossThemeIds = uiConfig.unlockedBossThemeIds
                        ).sanitized()
                    )
                    presetStatusBanner = "Imported preset \"${imported.name}\"."
                }
                .onFailure { err ->
                    presetStatusBanner = if (err is UiConfigException) err.error.message else err.message ?: "Invalid preset JSON"
                }
        }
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

    val launchCurboxApproval: (String) -> Unit = { pkg ->
        runCatching {
            curboxPermissionLauncher.launch(
                Intent(CurboxContract.ACTION_REQUEST_PERMISSION).setPackage(pkg)
            )
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Unable to launch Curbox approval screen") }
        }
    }

    val onOpenNotificationAccess: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Unable to open Notification Access settings") }
        }
    }
    val onToggleSmsScanAction: (Boolean) -> Unit = { enable ->
        if (enable) smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
        else onSetFinanceSmsScanEnabled(false)
    }
    val onRunSmsScanNowAction: () -> Unit = {
        scope.launch {
            val res = financeSmsScanner.scanRecentInbox(repository)
            spokeState = spokeState.copy(lastFinanceSmsResult = res)
            if (res is FinanceSmsScanResult.PermissionDenied) {
                smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
            }
        }
    }
    val onSaveParsedTxAction: (com.habitat.companion.v3.core.domain.finance.ParsedTransaction) -> Unit = { tx ->
        scope.launch {
            val saved = repository.saveTransactionIfUnique(tx)
            snackbarHostState.showSnackbar(
                if (saved) "Saved parsed transaction locally."
                else "Duplicate collapsed by 10-min sliding-window dedup."
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp
        val effectiveChrome = styleTokens.navChromeStyle
        val useWideRail = isWideScreen && effectiveChrome == NavChromeStyle.TABLET_RAIL_AUTO
        val useFloatingPill = !useWideRail && effectiveChrome != NavChromeStyle.DOCKED_BAR

        val triggerSpokePermissionOrAction: (IntegrationId) -> Unit = { id ->
            when (id) {
                IntegrationId.CALENDAR -> calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                IntegrationId.ANKI -> ankiPermissionLauncher.launch(HabitatFlashCardsContract.READ_WRITE_PERMISSION)
                IntegrationId.TASKS -> tasksPermissionLauncher.launch("org.tasks.permission.READ_TASKS")
                IntegrationId.HEALTH_CONNECT -> healthPermissionLauncher.launch(AndroidHealthConnectGateway.READ_PERMISSIONS)
                IntegrationId.FITNESS_OPENGYM -> openGymImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                IntegrationId.FINANCE_ALERTS -> onOpenNotificationAccess()
                IntegrationId.CURBOX -> {
                    val installs = curboxGateway.discoverInstallations()
                    if (installs.isNotEmpty()) {
                        val pkg = installs.first().packageName
                        onSelectCurboxPackage(pkg)
                        launchCurboxApproval(pkg)
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("Install Curbox first to connect AIDL v7.") }
                    }
                }
            }
        }

        val activeRouteKey = when {
            showSynergyOverlay -> "SYNERGY_OVERLAY"
            showBossesOverlay -> "BOSSES_OVERLAY"
            else -> currentDest.name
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
                            (fadeIn(tween(180)) + slideInHorizontally { it / 16 }) togetherWith
                                (fadeOut(tween(120)) + slideOutHorizontally { -it / 20 })
                        }
                    },
                    label = "slice5a_route_transition",
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = styleTokens.maxContentWidthDp)
                ) { route ->
                    when (route) {

                        "SYNERGY_OVERLAY" -> SynergyOverviewScreen(
                            enabledSpokes = enabledSpokes,
                            onOpenWizard = { spokeId -> synergyWizardSpoke = spokeId },
                            onInstallLinkFailed = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            onBack = { showSynergyOverlay = false }
                        )

                        "BOSSES_OVERLAY", UiDestinationId.JOURNEY.name -> {
                            if (route == "BOSSES_OVERLAY") {
                                BackHandler { showBossesOverlay = false }
                            }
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
                                pendingBoonChoices = pendingBoonChoices,
                                newlyUnlockedThemeId = newlyUnlockedThemeId,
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
                                        repository.advanceDungeonNode(runId, nodeId, System.currentTimeMillis())
                                            .onSuccess { move ->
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
                                        pendingBoonChoices = emptyList()
                                        if (saved) {
                                            val name = StoryAndBoonCatalog.boonById(boonId)?.name ?: "Boon"
                                            snackbarHostState.showSnackbar("Drafted $name")
                                        }
                                    }
                                },
                                onDismissBoonDraft = { pendingBoonChoices = emptyList() },
                                onApplyBossTheme = { themeId ->
                                    if (themeId in uiConfig.unlockedBossThemeIds) {
                                        onUpdateUiConfig(
                                            uiConfig.copy(
                                                paletteMode = ThemePaletteMode.BOSS_UNLOCKED,
                                                activePresetId = themeId
                                            )
                                        )
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Equipped Boss Theme")
                                        }
                                    }
                                },
                                onDismissUnlockedThemeBanner = { newlyUnlockedThemeId = null },
                                initialTab = initialJourneyTab
                            )
                        }

                        UiDestinationId.PULSE.name -> PulseScreen(
                            tasks = tasks,
                            activityEvents = activityEvents,
                            enabledSpokes = enabledSpokes,
                            spokeState = spokeState,
                            financeSmsScanEnabled = financeSmsScanEnabled,
                            transactions = transactions,
                            onImportOpenGymJson = { openGymImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            onRequestHealthPermissions = { healthPermissionLauncher.launch(AndroidHealthConnectGateway.READ_PERMISSIONS) },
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
                            lastSmsScanResult = spokeState.lastFinanceSmsResult,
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
                            state = spokeState,
                            onImportJson = { openGymImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.HEALTH.name -> StandaloneHealthScreen(
                            enabled = IntegrationId.HEALTH_CONNECT in enabledSpokes,
                            state = spokeState,
                            onRequestPermissions = { healthPermissionLauncher.launch(AndroidHealthConnectGateway.READ_PERMISSIONS) },
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.ANKI.name -> StandaloneAnkiScreen(
                            enabled = IntegrationId.ANKI in enabledSpokes,
                            state = spokeState,
                            onRequestPermission = { ankiPermissionLauncher.launch(HabitatFlashCardsContract.READ_WRITE_PERMISSION) },
                            onOpenHub = { currentDest = UiDestinationId.HUB }
                        )

                        UiDestinationId.TODAY.name, UiDestinationId.TASKS.name -> TodayScreen(
                            tasks = tasks,
                            activityEvents = activityEvents,
                            activeBoss = activeBoss,
                            enabledSpokes = enabledSpokes,
                            spokeState = spokeState,
                            onRefreshSpokes = refreshEnabledSpokes,
                            onRequestCurboxPermission = launchCurboxApproval,
                            onSelectCurboxPackage = { pkg -> onSelectCurboxPackage(pkg) },
                            onStartCurboxFocus = { pkg, groupId, minutes ->
                                scope.launch {
                                    when (val res = curboxGateway.startFocusSession(pkg, groupId, minutes)) {
                                        is CurboxStartResult.Started -> {
                                            val nowMs = System.currentTimeMillis()
                                            repository.recordFocusSessionStep(
                                                eventId = "curbox_${groupId}_${nowMs / 60_000L}",
                                                epochDay = LocalDate.now().toEpochDay(),
                                                recordedAtEpochMs = nowMs
                                            )
                                            snackbarHostState.showSnackbar("Started ${res.minutes}-min Curbox focus session (+1 step)")
                                            refreshEnabledSpokes()
                                        }
                                        is CurboxStartResult.Denied -> snackbarHostState.showSnackbar(res.reason)
                                        is CurboxStartResult.Failed -> snackbarHostState.showSnackbar(res.reason)
                                    }
                                }
                            },
                            onRequestAnkiPermission = {
                                ankiPermissionLauncher.launch(HabitatFlashCardsContract.READ_WRITE_PERMISSION)
                            },
                            onRequestTasksPermission = {
                                tasksPermissionLauncher.launch("org.tasks.permission.READ_TASKS")
                            },
                            onRequestCalendarPermission = {
                                calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            },
                            onImportOpenGymJson = {
                                openGymImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onRequestHealthPermissions = {
                                healthPermissionLauncher.launch(AndroidHealthConnectGateway.READ_PERMISSIONS)
                            },
                            onAddTask = { title, tag, isFrog, isPr, subtaskTitles, evaluatedDmg, evaluatedXp, evalReason ->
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
                                    repository.upsertTask(
                                        HabitatTask(
                                            id = UUID.randomUUID().toString(),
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
                                }
                            },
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
                                calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            },
                            geminiRewardsEnabled = geminiRewardsEnabled,
                            geminiKeyConfigured = maskedGeminiKeyPreview != null,
                            onEvaluateTaskRewards = { req ->
                                geminiRewardEvaluator.evaluate(
                                    request = req,
                                    enabled = geminiRewardsEnabled,
                                    apiKey = secretVault.getGeminiApiKey(),
                                    modelId = geminiModelId
                                )
                            },
                            onCompleteTask = { task ->
                                scope.launch {
                                    val nowMs = System.currentTimeMillis()
                                    repository.completeTaskAndDamageBoss(
                                        taskId = task.id,
                                        bossId = activeBoss?.id,
                                        completedAtEpochMs = nowMs
                                    ).onSuccess { outcome ->
                                        lastHitDamage = outcome.damageDealt
                                        burstKey++
                                        if (outcome.unlockedRelic != null) {
                                            lastUnlockedRelic = outcome.unlockedRelic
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
                            },
                            onDeleteTask = { taskId ->
                                scope.launch { repository.deleteTask(taskId) }
                            },
                            lastUnlockedRelic = lastUnlockedRelic,
                            onDismissRelicDialog = { lastUnlockedRelic = null },
                            burstKey = burstKey,
                            dungeonCurrentLayer = activeDungeonCurrentLayer,
                            dungeonLayerCount = DungeonMapGenerator.LAYER_COUNT,
                            dungeonStepsReady = activeRun?.availableSteps ?: 0,
                            curboxFocusActive = curboxFocusActive,
                            onOpenBosses = {
                                if (UiDestinationId.JOURNEY in visibleDestinations) {
                                    currentDest = UiDestinationId.JOURNEY
                                } else {
                                    showBossesOverlay = true
                                }
                            }
                        )

                        UiDestinationId.HUB.name -> {
                            val spokePermissionsGranted = remember(enabledSpokes, spokeState, financeSmsScanEnabled, context) {
                                val notifEnabled = androidx.core.app.NotificationManagerCompat
                                    .getEnabledListenerPackages(context)
                                    .contains(context.packageName)
                                val hasPerm: (String) -> Boolean = { perm ->
                                    androidx.core.content.ContextCompat.checkSelfPermission(
                                        context,
                                        perm
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                }
                                mapOf(
                                    IntegrationId.CURBOX to ((spokeState.curboxResult as? CurboxSyncResult.Connected)?.isGranted == true),
                                    IntegrationId.ANKI to (
                                        hasPerm("com.ichi2.anki.permission.READ_WRITE_DATABASE") &&
                                            spokeState.ankiResult !is AnkiSyncResult.PermissionDenied &&
                                            spokeState.ankiResult !is AnkiSyncResult.ApiDisabledOrUninitialized
                                        ),
                                    IntegrationId.TASKS to hasPerm("org.tasks.permission.READ_TASKS"),
                                    IntegrationId.CALENDAR to hasPerm(Manifest.permission.READ_CALENDAR),
                                    IntegrationId.FITNESS_OPENGYM to true,
                                    IntegrationId.HEALTH_CONNECT to (spokeState.healthResult is com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult.Success),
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
                                lastSmsScanResult = spokeState.lastFinanceSmsResult,
                                extensionBanner = extensionBanner,
                                backupBanner = backupBanner,
                                presetStatusBanner = presetStatusBanner,
                                pendingImportDto = pendingImportDto,
                                onUpdateUiConfig = onUpdateUiConfig,
                                onDismissSetupBanner = { onSetSetupBannerDismissed(true) },
                                onReopenSetupBanner = { onSetSetupBannerDismissed(false) },
                                onActivateSpoke = { id ->
                                    onSetSpokeEnabled(id, true)
                                    if (id != IntegrationId.FITNESS_OPENGYM && id != IntegrationId.FINANCE_ALERTS) {
                                        triggerSpokePermissionOrAction(id)
                                    }
                                },
                                onDeactivateSpoke = { id ->
                                    onSetSpokeEnabled(id, false)
                                    if (id == IntegrationId.FINANCE_ALERTS) {
                                        onSetFinanceSmsScanEnabled(false)
                                    }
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
                                onOpenNotificationAccessSettings = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    }.onFailure {
                                        scope.launch { snackbarHostState.showSnackbar("Unable to open Notification Access settings") }
                                    }
                                },
                                onToggleFinanceSmsScan = { enable ->
                                    if (enable) {
                                        smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                                    } else {
                                        onSetFinanceSmsScanEnabled(false)
                                    }
                                },
                                onRunFinanceSmsScanNow = {
                                    scope.launch {
                                        val res = financeSmsScanner.scanRecentInbox(repository)
                                        spokeState = spokeState.copy(lastFinanceSmsResult = res)
                                        if (res is FinanceSmsScanResult.PermissionDenied) {
                                            smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
                                        }
                                    }
                                },
                                onDeleteTransaction = { hash ->
                                    scope.launch { repository.deleteTransaction(hash) }
                                },
                                onClearAllTransactions = {
                                    scope.launch { repository.clearAllTransactions() }
                                },
                                onSaveParsedTransaction = { tx ->
                                    scope.launch {
                                        val saved = repository.saveTransactionIfUnique(tx)
                                        snackbarHostState.showSnackbar(
                                            if (saved) "Saved parsed transaction locally."
                                            else "Duplicate collapsed by 10-min sliding-window dedup."
                                        )
                                    }
                                },
                                onImportExtensionManifestFile = {
                                    extensionManifestLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onValidateExtensionManifestJson = { rawJson ->
                                    ExtensionManifestValidator.validate(rawJson)
                                        .onSuccess { manifest -> extensionBanner = ExtensionValidationBanner.Verified(manifest) }
                                        .onFailure { err ->
                                            extensionBanner = ExtensionValidationBanner.Rejected(
                                                if (err is ExtensionValidationException) err.error.message else err.message ?: "Invalid manifest"
                                            )
                                        }
                                },
                                onExportBackupClick = {
                                    exportLauncher.launch("habitat-backup-${LocalDate.now()}.json")
                                },
                                onImportBackupClick = {
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onExportPresetJson = {
                                    exportPresetLauncher.launch("habitat-preset-${uiConfig.activePresetId}.json")
                                },
                                onImportPresetJson = {
                                    importPresetLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onConfirmImportOverwrite = { dto ->
                                    pendingImportDto = null
                                    scope.launch {
                                        runCatching {
                                            repository.replaceAllFromBackup(dto)
                                        }.onSuccess {
                                            backupBanner = BackupBannerState.Success(
                                                "Imported ${dto.tasks.size} tasks, ${dto.bossStates.size} bosses, and ${dto.relicRewards.size} relics."
                                            )
                                        }.onFailure { err ->
                                            backupBanner = BackupBannerState.Error(err.message ?: "Import failed")
                                        }
                                    }
                                },
                                onCancelImportOverwrite = { pendingImportDto = null },
                                activePresetName = activePresetName,
                                localDeviceId = localDeviceId,
                                pairedDevices = pairedDevices,
                                seenPairingNonces = seenPairingNonces,
                                pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                                onClearPendingPairingDeepLink = onClearPendingPairingDeepLink,
                                onExportCurrentSnapshot = { repository.exportCurrentBackup() },
                                onApplyMergedSync = { outcome ->
                                    repository.replaceAllFromBackup(outcome.mergeResult.merged)
                                    val updatedDevices = com.habitat.companion.v3.core.domain.sync.LanPairingGuard
                                        .registerPairedDevice(pairedDevices, outcome.updatedPairingPayload, System.currentTimeMillis())
                                    onSetPairedDevices(updatedDevices)
                                    onAddSeenPairingNonce(outcome.updatedPairingPayload.oneTimeNonce)
                                    snackbarHostState.showSnackbar("LAN sync complete with ${outcome.peerLabel}.")
                                },
                                onRevokePairedDevice = { deviceId ->
                                    onSetPairedDevices(
                                        com.habitat.companion.v3.core.domain.sync.LanPairingGuard
                                            .revokeDevice(pairedDevices, deviceId)
                                    )
                                },
                                encryptedBackupBanner = encryptedBackupBanner,
                                onRequestExportEncryptedBackup = { passphrase ->
                                    pendingEncryptedPassphrase = passphrase
                                    exportEncryptedLauncher.launch("habitat-backup-${LocalDate.now()}.hbtenc")
                                },
                                onRequestImportEncryptedBackup = { passphrase ->
                                    pendingEncryptedPassphrase = passphrase
                                    importEncryptedLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                }
                            )
                        }
                    }
                }
            }
        }

        val onSelectNav: (String) -> Unit = { id ->
            showSynergyOverlay = false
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

        if (useWideRail) {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    HabitatWideNavigationRail(
                        items = navItems,
                        selectedId = currentDest.name,
                        labelMode = styleTokens.navLabelMode,
                        onSelect = onSelectNav
                    )
                    mainContent(Modifier.weight(1f))
                }
            }
        } else if (useFloatingPill) {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    mainContent(Modifier.padding(innerPadding))
                    HabitatFloatingPillNavBar(
                        items = navItems,
                        selectedId = currentDest.name,
                        labelMode = styleTokens.navLabelMode,
                        onSelect = onSelectNav,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    HabitatShortNavigationBar(
                        items = navItems,
                        selectedId = currentDest.name,
                        labelMode = styleTokens.navLabelMode,
                        onSelect = onSelectNav
                    )
                }
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
