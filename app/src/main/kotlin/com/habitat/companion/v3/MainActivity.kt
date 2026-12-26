package com.habitat.companion.v3

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.v3.app.HabitatAppContainer
import com.habitat.companion.v3.app.HabitatLaunchers
import com.habitat.companion.v3.app.HabitatNavigationHost
import com.habitat.companion.v3.app.HabitatShellState
import com.habitat.companion.v3.core.design.components.HabitatLiquidBackground
import com.habitat.companion.v3.core.design.theme.HabitatTheme
import com.habitat.companion.v3.core.design.theme.LocalReducedMotion
import com.habitat.companion.v3.core.design.theme.resolveIsDark
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.app.BackupBannerState
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.integration.curbox.CurboxContract
import com.habitat.companion.v3.integration.healthconnect.AndroidHealthConnectGateway
import com.ichi2.anki.HabitatFlashCardsContract
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Thin lifecycle, edge-to-edge, deep-link (`habitatv3://pair`), and activity-launcher host.
 * Dependencies live in [HabitatAppContainer]; coordinators and navigation live in `app/`.
 */
class MainActivity : ComponentActivity() {

    private lateinit var container: HabitatAppContainer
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
        container = HabitatAppContainer.getInstance(applicationContext)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val prefs = container.preferencesRepository
            val uiConfig by prefs.uiConfig.collectAsStateWithLifecycle(initialValue = HabitatUiConfig())
            val enabledSpokes by prefs.enabledSpokes.collectAsStateWithLifecycle(initialValue = emptySet())
            val selectedCurboxPkg by prefs.selectedCurboxPackage.collectAsStateWithLifecycle(initialValue = null)
            val financeSmsScanEnabled by prefs.financeSmsScanEnabled.collectAsStateWithLifecycle(initialValue = false)
            val geminiRewardsEnabled by prefs.geminiRewardsEnabled.collectAsStateWithLifecycle(initialValue = false)
            val geminiModelId by prefs.geminiModelId.collectAsStateWithLifecycle(initialValue = TaskRewardEngine.DEFAULT_MODEL)
            val setupBannerDismissed by prefs.setupBannerDismissed.collectAsStateWithLifecycle(initialValue = false)
            val hasSeenShellOverhaulBanner by prefs.hasSeenShellOverhaulBanner.collectAsStateWithLifecycle(initialValue = false)
            val hasExportedBackup by prefs.hasExportedBackup.collectAsStateWithLifecycle(initialValue = false)
            val savedDeviceId by prefs.localDeviceId.collectAsStateWithLifecycle(initialValue = null)
            val pairedDevices by prefs.pairedDevices.collectAsStateWithLifecycle(initialValue = emptyList())
            val seenPairingNonces by prefs.seenPairingNonces.collectAsStateWithLifecycle(initialValue = emptySet())
            val pendingPairingDeepLinkUri by pendingDeepLinkState

            val resolvedDeviceId = savedDeviceId ?: remember { UUID.randomUUID().toString() }
            LaunchedEffect(savedDeviceId) {
                if (savedDeviceId.isNullOrBlank()) {
                    prefs.setLocalDeviceId(resolvedDeviceId)
                }
            }

            var maskedGeminiKeyPreview by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                maskedGeminiKeyPreview = container.secretVault.getMaskedPreview()
            }

            val systemDark = isSystemInDarkTheme()
            val useDark = uiConfig.resolveIsDark(systemDark)
            LaunchedEffect(useDark) {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }
            val shellState = remember { HabitatShellState() }
            var refreshTriggerKey by remember { mutableIntStateOf(0) }
            var pendingEncryptedPassphrase by remember { mutableStateOf<String?>(null) }

            val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                scope.launch {
                    if (!granted) snackbarHostState.showSnackbar("Calendar read access denied — Agenda card stays empty.")
                    refreshTriggerKey++
                }
            }
            val ankiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                scope.launch {
                    if (!granted) snackbarHostState.showSnackbar("AnkiDroid read access denied.")
                    refreshTriggerKey++
                }
            }
            val tasksLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                scope.launch {
                    if (!granted) snackbarHostState.showSnackbar("Tasks.org READ_TASKS denied.")
                    refreshTriggerKey++
                }
            }
            val healthLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
                scope.launch {
                    if (granted.isEmpty()) snackbarHostState.showSnackbar("Health Connect read access denied.")
                    refreshTriggerKey++
                }
            }
            val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                scope.launch {
                    if (granted) {
                        prefs.setFinanceSmsScanEnabled(true)
                        val res = container.spokeCoordinator.scanFinanceSmsNow()
                        shellState.spokeState = shellState.spokeState.copy(lastFinanceSmsResult = res)
                    } else {
                        prefs.setFinanceSmsScanEnabled(false)
                        snackbarHostState.showSnackbar("READ_SMS denied — you can still use Notification Access or Dry-Run Paste.")
                    }
                }
            }
            val curboxApprovalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                refreshTriggerKey++
            }
            val openGymImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val outcome = container.spokeCoordinator.importOpenGymFromUri(
                        uri = uri,
                        activeBossId = shellState.activeBossId
                    )
                    shellState.spokeState = shellState.spokeState.copy(lastWorkoutImportStatus = outcome.statusMessage)
                    if (outcome.lastUnlockedRelic != null) shellState.lastUnlockedRelic = outcome.lastUnlockedRelic
                    if (outcome.bossDefeatedNow) {
                        shellState.pendingBossDefeatSignal = outcome.newlyUnlockedThemes to outcome.eventSeedMs
                    }
                    snackbarHostState.showSnackbar(outcome.statusMessage)
                }
            }
            val extensionManifestLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    shellState.extensionBanner = container.backupCoordinator.validateExtensionManifestUri(uri)
                }
            }
            val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    container.backupCoordinator.exportJsonBackup(uri)
                        .onSuccess { banner ->
                            prefs.setHasExportedBackup(true)
                            shellState.backupBanner = banner
                        }
                        .onFailure { err ->
                            shellState.backupBanner = BackupBannerState.Error(err.message ?: "Export failed")
                        }
                }
            }
            val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val (dto, banner) = container.backupCoordinator.importJsonBackup(uri)
                    if (dto != null) shellState.pendingImportDto = dto
                    shellState.backupBanner = banner
                }
            }
            val exportEncryptedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
                val passphrase = pendingEncryptedPassphrase
                pendingEncryptedPassphrase = null
                if (uri == null || passphrase.isNullOrEmpty()) return@rememberLauncherForActivityResult
                scope.launch {
                    val result = container.backupCoordinator.exportEncryptedBackup(uri, passphrase)
                    if (result.first) prefs.setHasExportedBackup(true)
                    shellState.encryptedBackupBanner = result
                }
            }
            val importEncryptedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val passphrase = pendingEncryptedPassphrase
                pendingEncryptedPassphrase = null
                if (uri == null || passphrase.isNullOrEmpty()) return@rememberLauncherForActivityResult
                scope.launch {
                    val (dto, banner) = container.backupCoordinator.importEncryptedBackup(uri, passphrase)
                    if (dto != null) shellState.pendingImportDto = dto
                    shellState.encryptedBackupBanner = banner
                }
            }
            val exportPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch { shellState.presetStatusBanner = container.backupCoordinator.exportPreset(uri, uiConfig) }
            }
            val importPresetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val (updated, status) = container.backupCoordinator.importPreset(uri, uiConfig)
                    if (updated != null) prefs.setUiConfig(updated)
                    shellState.presetStatusBanner = status
                }
            }

            val launchers = remember {
                HabitatLaunchers(
                    requestCalendarPermission = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) },
                    requestAnkiPermission = { ankiLauncher.launch(HabitatFlashCardsContract.READ_WRITE_PERMISSION) },
                    requestTasksPermission = { tasksLauncher.launch("org.tasks.permission.READ_TASKS") },
                    requestHealthPermissions = { healthLauncher.launch(AndroidHealthConnectGateway.READ_PERMISSIONS) },
                    requestSmsPermission = { smsLauncher.launch(Manifest.permission.READ_SMS) },
                    launchCurboxApproval = { pkg ->
                        runCatching {
                            curboxApprovalLauncher.launch(Intent(CurboxContract.ACTION_REQUEST_PERMISSION).setPackage(pkg))
                        }.onFailure {
                            scope.launch { snackbarHostState.showSnackbar("Unable to launch Curbox approval screen") }
                        }
                    },
                    openGymImportPicker = { openGymImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    openExtensionManifestPicker = { extensionManifestLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    exportJsonBackup = { name -> exportBackupLauncher.launch(name) },
                    importJsonBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    exportEncryptedBackup = { name, pass ->
                        pendingEncryptedPassphrase = pass
                        exportEncryptedLauncher.launch(name)
                    },
                    importEncryptedBackup = { pass ->
                        pendingEncryptedPassphrase = pass
                        importEncryptedLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                    },
                    exportPreset = { name -> exportPresetLauncher.launch(name) },
                    importPreset = { importPresetLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                )
            }

            CompositionLocalProvider(
                LocalReducedMotion provides (uiConfig.simpleMode || uiConfig.motionScale <= 0.01f)
            ) {
                HabitatTheme(uiConfig = uiConfig) {
                    HabitatLiquidBackground {
                        HabitatNavigationHost(
                        container = container,
                        shellState = shellState,
                        launchers = launchers,
                        snackbarHostState = snackbarHostState,
                        uiConfig = uiConfig,
                        systemDark = systemDark,
                        enabledSpokes = enabledSpokes,
                        selectedCurboxPackage = selectedCurboxPkg,
                        financeSmsScanEnabled = financeSmsScanEnabled,
                        geminiRewardsEnabled = geminiRewardsEnabled,
                        geminiModelId = geminiModelId,
                        setupBannerDismissed = setupBannerDismissed,
                        hasSeenShellOverhaulBanner = hasSeenShellOverhaulBanner,
                        hasExportedBackup = hasExportedBackup,
                        maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                        localDeviceId = resolvedDeviceId,
                        pairedDevices = pairedDevices,
                        seenPairingNonces = seenPairingNonces,
                        pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                        onClearPendingPairingDeepLink = { pendingDeepLinkState.value = null },
                        onUpdateUiConfig = { next -> scope.launch { prefs.setUiConfig(next) } },
                        onSetSpokeEnabled = { id, enabled -> scope.launch { prefs.setSpokeEnabled(id, enabled) } },
                        onSelectCurboxPackage = { pkg -> scope.launch { prefs.setSelectedCurboxPackage(pkg) } },
                        onSetFinanceSmsScanEnabled = { enabled -> scope.launch { prefs.setFinanceSmsScanEnabled(enabled) } },
                        onSetGeminiRewardsEnabled = { enabled -> scope.launch { prefs.setGeminiRewardsEnabled(enabled) } },
                        onSetGeminiModelId = { modelId -> scope.launch { prefs.setGeminiModelId(modelId) } },
                        onSetSetupBannerDismissed = { dismissed -> scope.launch { prefs.setSetupBannerDismissed(dismissed) } },
                        onSetHasSeenShellOverhaulBanner = { seen -> scope.launch { prefs.setHasSeenShellOverhaulBanner(seen) } },
                        onResetUiAndNavToDefaults = {
                            scope.launch {
                                prefs.resetUiAndNavToDefaults(preserveUnlockedBossThemes = true)
                                snackbarHostState.showSnackbar("Reset UI & navigation to new M3E defaults.")
                            }
                        },
                        onSaveGeminiApiKey = { rawKey ->
                            scope.launch {
                                container.secretVault.saveGeminiApiKey(rawKey)
                                maskedGeminiKeyPreview = container.secretVault.getMaskedPreview()
                            }
                        },
                        onClearGeminiApiKey = {
                            scope.launch {
                                container.secretVault.clearGeminiApiKey()
                                maskedGeminiKeyPreview = null
                                prefs.setGeminiRewardsEnabled(false)
                            }
                        },
                        onSetPairedDevices = { next -> scope.launch { prefs.setPairedDevices(next) } },
                        onAddSeenPairingNonce = { nonce -> scope.launch { prefs.addSeenPairingNonce(nonce) } },
                        refreshTriggerKey = refreshTriggerKey
                    )
                    }
                }
            }
        }
    }
}
