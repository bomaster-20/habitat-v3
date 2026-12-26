package com.habitat.companion.v3.feature.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.app.BackupBannerState
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.sync.LanSyncOutcome
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HabitatTwoPaneLayout
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationDescriptor
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.shell.ControlShellSection
import com.habitat.companion.v3.core.domain.shell.QuickCreateActionId
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.SearchTargetAction
import com.habitat.companion.v3.core.domain.ui.SettingsSearchCatalog
import com.habitat.companion.v3.core.domain.ui.SettingsSearchEngine
import com.habitat.companion.v3.core.domain.ui.SetupStatusResolver
import com.habitat.companion.v3.core.domain.ui.SpokeProbeInput
import com.habitat.companion.v3.core.domain.ui.targetShellSection
import com.habitat.companion.v3.core.ui.layout.HabitatPaneAllocation
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.feature.hub.SetupChecklistSheet
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SpokeStatusDot
import com.habitat.companion.v3.feature.hub.spokeStatusColor
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import java.util.Locale

@Composable
fun ControlShellScreen(
    uiConfig: HabitatUiConfig,
    systemDark: Boolean,
    enabledModules: Set<HabitatModuleId>,
    enabledSpokes: Set<IntegrationId>,
    spokePermissionsGranted: Map<IntegrationId, Boolean>,
    rpgEngineEnabled: Boolean,
    gamblingEnabled: Boolean,
    taskCount: Int,
    dungeonRunCount: Int,
    hasSeenShellOverhaulBanner: Boolean,
    hasExportedBackup: Boolean,
    financeSmsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    extensionBanner: ExtensionValidationBanner,
    backupBanner: BackupBannerState,
    presetStatusBanner: String?,
    pendingImportDto: HabitatBackupDto?,
    geminiRewardsEnabled: Boolean,
    geminiModelId: String,
    maskedGeminiKeyPreview: String?,
    localDeviceId: String,
    pairedDevices: List<PairedDeviceRecord>,
    seenPairingNonces: Set<String>,
    pendingPairingDeepLinkUri: String?,
    encryptedBackupBanner: Pair<Boolean, String>?,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onDismissShellOverhaulBanner: () -> Unit,
    onReopenShellOverhaulBanner: () -> Unit,
    onResetUiAndNavToDefaults: () -> Unit,
    onSetModuleEnabled: (HabitatModuleId, Boolean) -> Unit,
    onConfirmGamblingOptIn: () -> Unit,
    onActivateSpoke: (IntegrationId) -> Unit,
    onDeactivateSpoke: (IntegrationId) -> Unit,
    onTriggerSpokeAction: (IntegrationId) -> Unit,
    onRefreshSpokes: () -> Unit,
    onOpenSynergyOverview: () -> Unit,
    onOpenSynergyDiscovery: () -> Unit,
    onOpenToday: () -> Unit,
    onOpenJourneyMap: () -> Unit,
    onOpenCombatArena: () -> Unit,
    onOpenSkillTree: () -> Unit,
    onOpenShopForge: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenGambling: () -> Unit,
    onRunSetup: () -> Unit,
    onReplayWalkthrough: () -> Unit,
    onQuickCreate: (QuickCreateActionId) -> Unit,
    onToggleGeminiRewards: (Boolean) -> Unit,
    onSelectGeminiModelId: (String) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleFinanceSmsScan: (Boolean) -> Unit,
    onRunFinanceSmsScanNow: () -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onClearAllTransactions: () -> Unit,
    onSaveParsedTransaction: (ParsedTransaction) -> Unit,
    onImportExtensionManifestFile: () -> Unit,
    onValidateExtensionManifestJson: (String) -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onExportPresetJson: () -> Unit,
    onImportPresetJson: () -> Unit,
    onConfirmImportOverwrite: (HabitatBackupDto) -> Unit,
    onCancelImportOverwrite: () -> Unit,
    onClearPendingPairingDeepLink: () -> Unit,
    onExportCurrentSnapshot: suspend () -> HabitatBackupDto,
    onApplyMergedSync: suspend (LanSyncOutcome.Success) -> Unit,
    onRevokePairedDevice: (String) -> Unit,
    onRequestExportEncryptedBackup: (String) -> Unit,
    onRequestImportEncryptedBackup: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    initialSection: ControlShellSection = ControlShellSection.LAUNCHPAD,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = rememberEffectiveReducedMotion()

    var selectedSection by rememberSaveable { mutableStateOf(initialSection) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeHighlightKey by remember { mutableStateOf<String?>(null) }
    var selectedDescriptor by remember { mutableStateOf<IntegrationDescriptor?>(null) }
    var showSetupChecklist by rememberSaveable { mutableStateOf(false) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }
    var showGamblingOptInDialog by rememberSaveable { mutableStateOf(false) }
    var showResetConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var pendingEnableRpgAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    LaunchedEffect(pendingPairingDeepLinkUri) {
        if (!pendingPairingDeepLinkUri.isNullOrBlank()) {
            selectedSection = ControlShellSection.SYSTEM_AND_DIAGNOSTICS
            activeHighlightKey = "lan_qr_sync"
        }
    }

    val spokeProbes = remember(enabledSpokes, spokePermissionsGranted, context) {
        IntegrationRegistry.all.map { desc ->
            SpokeProbeInput(
                id = desc.id,
                enabled = desc.id in enabledSpokes,
                appInstalled = ExternalAppLauncher.isInstalled(context, desc.id),
                permissionGranted = spokePermissionsGranted[desc.id] ?: false
            )
        }
    }
    val setupSnapshot = remember(taskCount, dungeonRunCount, uiConfig, hasExportedBackup, spokeProbes) {
        SetupStatusResolver.resolve(
            taskCount = taskCount,
            dungeonRunCount = dungeonRunCount,
            uiCustomized = SetupStatusResolver.isUiCustomized(uiConfig),
            hasExportedBackup = hasExportedBackup,
            spokeProbes = spokeProbes
        )
    }
    val searchResults = remember(searchQuery) { SettingsSearchEngine.search(searchQuery) }
    val isSearching = searchQuery.isNotBlank()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("control_shell_screen")
    ) {
        val metrics = remember(maxWidth, maxHeight) {
            HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
        }
        val allocation = remember(metrics) {
            HabitatWindowLayoutSpec.computePaneLayout(
                widthDp = metrics.widthDp,
                heightDp = metrics.heightDp,
                primaryWeight = 0.34f,
                secondaryWeight = 0.66f,
                enableOnMedium = true
            )
        }
        val isTwoPane = allocation is HabitatPaneAllocation.TwoPane

        val searchBar: @Composable () -> Unit = {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search modules, style, nav, backups…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.gold) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = tokens.buttonShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.gold,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("control_shell_search_input")
            )
        }

        val upgradeBanner: @Composable () -> Unit = {
            if (!hasSeenShellOverhaulBanner) {
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    containerColor = colors.gold.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shell_overhaul_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.gold, modifier = Modifier.size(18.dp))
                            Text("New Unified Shell Ready", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                        Text(
                            text = "All 5 control sections, Wave 12 overlays, setup replay, and verified create flows now live in one M3E Hub.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HabitatExpressiveButton(
                                onClick = {
                                    onDismissShellOverhaulBanner()
                                    onRunSetup()
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "shell_banner_run_setup"
                            ) { Text("Run Setup") }
                            HabitatExpressiveButton(
                                onClick = onDismissShellOverhaulBanner,
                                outlined = true,
                                modifier = Modifier.weight(1f),
                                testTag = "shell_banner_got_it"
                            ) { Text("Got It", color = MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
            }
        }

        val searchResultsContent: @Composable () -> Unit = {
            if (searchResults.isEmpty()) {
                HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                        Text("No matching settings found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsSearchCatalog.quickSuggestions.forEach { chip ->
                                OutlinedButton(onClick = { searchQuery = chip }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(chip, color = colors.gold)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    searchResults.forEachIndexed { idx, result ->
                        val entry = result.entry
                        val targetSection = entry.targetShellSection()
                        val spokeSummary = entry.spokeId?.let { id -> setupSnapshot.spokeSummaries.firstOrNull { it.id == id } }
                        HabitatSegmentedCard(
                            position = SegmentPosition.of(idx, searchResults.size),
                            modifier = Modifier.fillMaxWidth().testTag("search_result_${entry.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable {
                                        searchQuery = ""
                                        when (entry.action) {
                                            SearchTargetAction.SPOKE_WIZARD -> {
                                                selectedSection = ControlShellSection.MODULES
                                                activeHighlightKey = entry.targetHighlightKey
                                                entry.spokeId?.let { selectedDescriptor = IntegrationRegistry.descriptorFor(it) }
                                            }
                                            SearchTargetAction.SYNERGY_MAP -> onOpenSynergyOverview()
                                            SearchTargetAction.SETUP_CHECKLIST -> showSetupChecklist = true
                                            SearchTargetAction.JOURNEY_MAP -> {
                                                if (rpgEngineEnabled) onOpenJourneyMap()
                                                else pendingEnableRpgAction = "Journey" to onOpenJourneyMap
                                            }
                                            SearchTargetAction.JOURNEY_SKILL_TREE -> {
                                                if (rpgEngineEnabled) onOpenSkillTree()
                                                else pendingEnableRpgAction = "Skill Tree" to onOpenSkillTree
                                            }
                                            SearchTargetAction.DRY_RUN_PARSER,
                                            SearchTargetAction.CATEGORY -> {
                                                selectedSection = targetSection
                                                activeHighlightKey = entry.targetHighlightKey
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text("${targetSection.shortTitle} • ${entry.subtitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                if (spokeSummary != null) {
                                    SpokeStatusDot(color = spokeStatusColor(spokeSummary.status))
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        val activeSectionBody: @Composable () -> Unit = {
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = {
                    if (reducedMotion || tokens.simpleMode) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else fadeIn(tween(180)) togetherWith fadeOut(tween(100))
                },
                label = "control_shell_section"
            ) { section ->
                when (section) {
                    ControlShellSection.LAUNCHPAD -> ControlShellLaunchpadSection(
                        uiConfig = uiConfig,
                        enabledModules = enabledModules,
                        rpgEngineEnabled = rpgEngineEnabled,
                        gamblingEnabled = gamblingEnabled,
                        activeHighlightKey = activeHighlightKey,
                        onHighlightConsumed = { activeHighlightKey = null },
                        onUpdateUiConfig = onUpdateUiConfig,
                        onEnableRpgEngine = { onSetModuleEnabled(HabitatModuleId.RPG_ENGINE, true) },
                        onOpenJourneyMap = onOpenJourneyMap,
                        onOpenCombatArena = onOpenCombatArena,
                        onOpenSkillTree = onOpenSkillTree,
                        onOpenShopForge = onOpenShopForge,
                        onOpenWrapped = onOpenWrapped,
                        onOpenSynergyDiscovery = onOpenSynergyDiscovery,
                        onOpenGambling = onOpenGambling,
                        onRequestEnableRpgAndOpen = { label, open -> pendingEnableRpgAction = label to open },
                        onRequestGamblingOptIn = { showGamblingOptInDialog = true },
                        onRunSetup = onRunSetup,
                        onReplayWalkthrough = onReplayWalkthrough,
                        onJumpToSection = { selectedSection = it }
                    )
                    ControlShellSection.MODULES -> ControlShellModulesSection(
                        enabledModules = enabledModules,
                        gamblingEnabled = gamblingEnabled,
                        setupSnapshot = setupSnapshot,
                        activeHighlightKey = activeHighlightKey,
                        onHighlightConsumed = { activeHighlightKey = null },
                        onSetModuleEnabled = onSetModuleEnabled,
                        onRequestGamblingOptIn = { showGamblingOptInDialog = true },
                        onOpenWizard = { id -> selectedDescriptor = IntegrationRegistry.descriptorFor(id) },
                        onOpenSetupChecklist = { showSetupChecklist = true },
                        onOpenSynergyOverview = onOpenSynergyOverview,
                        onReopenSetupBanner = {
                            onReopenShellOverhaulBanner()
                            onShowMessage("Upgrade banner restored")
                        },
                        onShowMessage = onShowMessage
                    )
                    ControlShellSection.APPEARANCE -> ControlShellAppearanceSection(
                        uiConfig = uiConfig,
                        systemDark = systemDark,
                        enabledSpokes = enabledSpokes,
                        rpgEngineEnabled = rpgEngineEnabled,
                        activeHighlightKey = activeHighlightKey,
                        onHighlightConsumed = { activeHighlightKey = null },
                        onUpdateUiConfig = onUpdateUiConfig,
                        onEnableRpgEngine = { onSetModuleEnabled(HabitatModuleId.RPG_ENGINE, true) },
                        onOpenSavePresetDialog = { showSavePresetDialog = true },
                        onShowMessage = onShowMessage
                    )
                    ControlShellSection.TOURS_AND_CREATE -> ControlShellToursAndCreateSection(
                        enabledModules = enabledModules,
                        onRunSetup = onRunSetup,
                        onReplayWalkthrough = onReplayWalkthrough,
                        onQuickCreate = onQuickCreate
                    )
                    ControlShellSection.SYSTEM_AND_DIAGNOSTICS -> ControlShellSystemSection(
                        uiConfig = uiConfig,
                        windowWidthClassLabel = metrics.widthClass.name,
                        rpgEngineEnabled = rpgEngineEnabled,
                        gamblingEnabled = gamblingEnabled,
                        enabledSpokes = enabledSpokes,
                        financeSmsScanEnabled = financeSmsScanEnabled,
                        transactions = transactions,
                        lastSmsScanResult = lastSmsScanResult,
                        geminiRewardsEnabled = geminiRewardsEnabled,
                        geminiModelId = geminiModelId,
                        maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                        extensionBanner = extensionBanner,
                        backupBanner = backupBanner,
                        presetStatusBanner = presetStatusBanner,
                        encryptedBackupBanner = encryptedBackupBanner,
                        localDeviceId = localDeviceId,
                        pairedDevices = pairedDevices,
                        seenPairingNonces = seenPairingNonces,
                        pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                        activeHighlightKey = activeHighlightKey,
                        onHighlightConsumed = { activeHighlightKey = null },
                        onToggleGeminiRewards = onToggleGeminiRewards,
                        onSelectGeminiModelId = onSelectGeminiModelId,
                        onSaveGeminiApiKey = onSaveGeminiApiKey,
                        onClearGeminiApiKey = onClearGeminiApiKey,
                        onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                        onToggleFinanceSmsScan = onToggleFinanceSmsScan,
                        onRunFinanceSmsScanNow = onRunFinanceSmsScanNow,
                        onDeleteTransaction = onDeleteTransaction,
                        onClearAllTransactions = onClearAllTransactions,
                        onSaveParsedTransaction = onSaveParsedTransaction,
                        onImportExtensionManifestFile = onImportExtensionManifestFile,
                        onValidateExtensionManifestJson = onValidateExtensionManifestJson,
                        onExportBackupClick = onExportBackupClick,
                        onImportBackupClick = onImportBackupClick,
                        onExportPresetJson = onExportPresetJson,
                        onImportPresetJson = onImportPresetJson,
                        onClearPendingPairingDeepLink = onClearPendingPairingDeepLink,
                        onExportCurrentSnapshot = onExportCurrentSnapshot,
                        onApplyMergedSync = onApplyMergedSync,
                        onRevokePairedDevice = onRevokePairedDevice,
                        onRequestExportEncryptedBackup = onRequestExportEncryptedBackup,
                        onRequestImportEncryptedBackup = onRequestImportEncryptedBackup,
                        onRequestResetUiAndNav = { showResetConfirmDialog = true },
                        onReplayUpgradeBanner = {
                            onReopenShellOverhaulBanner()
                            onShowMessage("Upgrade banner restored on Hub")
                        },
                        onShowMessage = onShowMessage
                    )
                }
            }
        }

        if (isTwoPane) {
            HabitatTwoPaneLayout(
                metrics = metrics,
                primaryWeight = 0.34f,
                secondaryWeight = 0.66f,
                enableOnMedium = true,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = tokens.contentPaddingDp),
                primary = { pMod ->
                    LazyColumn(
                        modifier = pMod,
                        contentPadding = PaddingValues(top = tokens.contentPaddingDp, bottom = tokens.contentPaddingDp + 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Column {
                                Text("UNIFIED CONTROL SHELL", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                                Text("Hub & Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                        item { searchBar() }
                        item { upgradeBanner() }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                ControlShellSection.entries.forEachIndexed { idx, section ->
                                    val selected = section == selectedSection && !isSearching
                                    HabitatSegmentedCard(
                                        position = SegmentPosition.of(idx, ControlShellSection.entries.size),
                                        containerColor = if (selected) colors.gold.copy(alpha = 0.16f) else colors.elevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("shell_section_nav_${section.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 60.dp)
                                                .clickable {
                                                    searchQuery = ""
                                                    selectedSection = section
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = sectionIcon(section),
                                                contentDescription = null,
                                                tint = if (selected) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(section.shortTitle, style = MaterialTheme.typography.titleSmall, color = if (selected) colors.gold else MaterialTheme.colorScheme.onSurface)
                                                Text(section.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                secondary = { sMod ->
                    LazyColumn(
                        modifier = sMod,
                        contentPadding = PaddingValues(top = tokens.contentPaddingDp, bottom = tokens.contentPaddingDp + 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isSearching) {
                            item { searchResultsContent() }
                        } else {
                            item {
                                Column {
                                    Text(selectedSection.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                                    Text(selectedSection.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            item { activeSectionBody() }
                        }
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = tokens.contentPaddingDp,
                    end = tokens.contentPaddingDp,
                    top = tokens.contentPaddingDp,
                    bottom = tokens.contentPaddingDp + 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)
            ) {
                item {
                    Column {
                        Text("UNIFIED CONTROL SHELL", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                        Spacer(Modifier.height(2.dp))
                        Text("Hub & Settings", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
                item { searchBar() }
                item { upgradeBanner() }
                if (isSearching) {
                    item { searchResultsContent() }
                } else {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ControlShellSection.entries.forEach { section ->
                                val selected = section == selectedSection
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedSection = section },
                                    label = { Text(section.shortTitle, maxLines = 1) },
                                    leadingIcon = {
                                        Icon(sectionIcon(section), contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.gold.copy(alpha = 0.18f),
                                        selectedLabelColor = colors.gold,
                                        selectedLeadingIconColor = colors.gold
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("shell_chip_${section.name.lowercase()}")
                                )
                            }
                        }
                    }
                    item { activeSectionBody() }
                }
            }
        }
    }

    if (showSetupChecklist) {
        SetupChecklistSheet(
            snapshot = setupSnapshot,
            onDismiss = { showSetupChecklist = false },
            onCoreAction = { coreId ->
                showSetupChecklist = false
                when (coreId) {
                    "core_first_task" -> onOpenToday()
                    "core_first_boss_run" -> {
                        if (rpgEngineEnabled) onOpenJourneyMap()
                        else pendingEnableRpgAction = "Journey" to onOpenJourneyMap
                    }
                    "core_customize_theme" -> selectedSection = ControlShellSection.APPEARANCE
                    "core_export_backup" -> selectedSection = ControlShellSection.SYSTEM_AND_DIAGNOSTICS
                }
            },
            onOpenWizard = { spokeId ->
                showSetupChecklist = false
                selectedDescriptor = IntegrationRegistry.descriptorFor(spokeId)
            },
            onOpenSynergyOverview = onOpenSynergyOverview,
            onInstallLinkFailed = onShowMessage
        )
    }

    selectedDescriptor?.let { descriptor ->
        val isInstalled = remember(descriptor.id) { ExternalAppLauncher.isInstalled(context, descriptor.id) }
        SpokeSetupWizardSheet(
            descriptor = descriptor,
            isEnabled = descriptor.id in enabledSpokes,
            isExternalAppInstalled = isInstalled,
            onDismiss = { selectedDescriptor = null },
            onActivateSpoke = {
                selectedDescriptor = null
                onActivateSpoke(descriptor.id)
            },
            onDeactivateSpoke = {
                selectedDescriptor = null
                onDeactivateSpoke(descriptor.id)
            },
            onGrantOrPick = { onTriggerSpokeAction(descriptor.id) },
            onRefreshStatus = onRefreshSpokes,
            onOpenInstallFailed = onShowMessage
        )
    }

    if (showSavePresetDialog) {
        SaveUiPresetDialog(
            uiConfig = uiConfig,
            onUpdateUiConfig = onUpdateUiConfig,
            onDismiss = { showSavePresetDialog = false }
        )
    }

    if (showGamblingOptInDialog) {
        GamblingOptInDialog(
            onConfirmOptIn = {
                showGamblingOptInDialog = false
                onConfirmGamblingOptIn()
                onOpenGambling()
            },
            onDismiss = { showGamblingOptInDialog = false }
        )
    }

    pendingEnableRpgAction?.let { (label, openAction) ->
        EnableModuleAndOpenDialog(
            featureLabel = label,
            moduleLabel = "RPG Engine",
            onConfirm = {
                pendingEnableRpgAction = null
                onSetModuleEnabled(HabitatModuleId.RPG_ENGINE, true)
                openAction()
            },
            onDismiss = { pendingEnableRpgAction = null }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = colors.elevated,
            title = { Text("Reset UI & Nav to Defaults?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "This restores the new M3E theme, motion, width, and nav tabs. Room database data, backups, enabled modules, and API keys stay untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                HabitatExpressiveButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetUiAndNavToDefaults()
                    },
                    testTag = "confirm_reset_ui_nav_button"
                ) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirmDialog = false }) { Text("Cancel") } }
        )
    }

    pendingImportDto?.let { dto ->
        AlertDialog(
            onDismissRequest = onCancelImportOverwrite,
            containerColor = colors.elevated,
            title = { Text("Replace Local Data?", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "This validated backup (schema v${dto.schemaVersion}) contains " +
                        "${dto.tasks.size} tasks, ${dto.bossStates.size} bosses, " +
                        "${dto.relicRewards.size} relics, and ${dto.parsedTransactions.size} transactions. " +
                        "Importing will atomically replace current local data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmImportOverwrite(dto) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_import_overwrite_button")
                ) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = onCancelImportOverwrite, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

private fun sectionIcon(section: ControlShellSection): ImageVector = when (section) {
    ControlShellSection.LAUNCHPAD -> Icons.Outlined.RocketLaunch
    ControlShellSection.MODULES -> Icons.Outlined.Extension
    ControlShellSection.APPEARANCE -> Icons.Outlined.Palette
    ControlShellSection.TOURS_AND_CREATE -> Icons.Outlined.PlayCircle
    ControlShellSection.SYSTEM_AND_DIAGNOSTICS -> Icons.Outlined.Security
}
