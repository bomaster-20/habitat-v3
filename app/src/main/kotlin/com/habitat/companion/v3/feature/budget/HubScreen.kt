package com.habitat.companion.v3.feature.budget

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.HabitatInfo
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationDescriptor
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.HubCategoryId
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.SearchTargetAction
import com.habitat.companion.v3.core.domain.ui.SettingsSearchCatalog
import com.habitat.companion.v3.core.domain.ui.SettingsSearchEngine
import com.habitat.companion.v3.core.domain.ui.SetupChecklistSnapshot
import com.habitat.companion.v3.core.domain.ui.SetupStatusResolver
import com.habitat.companion.v3.core.domain.ui.SpokeProbeInput
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.feature.hub.HubCategoryDetailScreen
import com.habitat.companion.v3.feature.hub.SetupChecklistSheet
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SpokeStatusDot
import com.habitat.companion.v3.feature.hub.SynergySuggestionBanner
import com.habitat.companion.v3.feature.hub.spokeStatusColor
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import java.util.Locale

sealed interface BackupBannerState {
    data object Idle : BackupBannerState
    data class Success(val message: String) : BackupBannerState
    data class Error(val message: String) : BackupBannerState
}

/**
 * Reorganized Pixel / Metrolist-grade Hub Home (Slice 5D):
 * - Single Instant Global Search Bar pinned at top
 * - Dismissible "Get Habitat Ready" banner driven by real persisted state
 * - 7 crisp drill-down category cards with live 1-line previews & smooth transitions
 * - Responsive multi-column layout on Honor Pad 10 / Expanded screens
 */
@Composable
fun HubScreen(
    uiConfig: HabitatUiConfig,
    systemDark: Boolean,
    enabledSpokes: Set<IntegrationId>,
    spokePermissionsGranted: Map<IntegrationId, Boolean>,
    taskCount: Int,
    dungeonRunCount: Int,
    setupBannerDismissed: Boolean,
    hasExportedBackup: Boolean,
    financeSmsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    extensionBanner: ExtensionValidationBanner,
    backupBanner: BackupBannerState,
    presetStatusBanner: String?,
    pendingImportDto: HabitatBackupDto?,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onDismissSetupBanner: () -> Unit,
    onReopenSetupBanner: () -> Unit,
    onActivateSpoke: (IntegrationId) -> Unit,
    onDeactivateSpoke: (IntegrationId) -> Unit,
    onTriggerSpokeAction: (IntegrationId) -> Unit = {},
    onRefreshSpokes: () -> Unit = {},
    onOpenSynergyOverview: () -> Unit = {},
    onOpenToday: () -> Unit = {},
    onOpenJourneyMap: () -> Unit = {},
    onOpenJourneySkillTree: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    geminiRewardsEnabled: Boolean = false,
    geminiModelId: String = TaskRewardEngine.DEFAULT_MODEL,
    maskedGeminiKeyPreview: String? = null,
    onToggleGeminiRewards: (Boolean) -> Unit = {},
    onSelectGeminiModelId: (String) -> Unit = {},
    onSaveGeminiApiKey: (String) -> Unit = {},
    onClearGeminiApiKey: () -> Unit = {},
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
    onExportPresetJson: () -> Unit = {},
    onImportPresetJson: () -> Unit = {},
    onConfirmImportOverwrite: (HabitatBackupDto) -> Unit,
    onCancelImportOverwrite: () -> Unit,
    activePresetName: String = "M3E Cranked",
    localDeviceId: String = "",
    pairedDevices: List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord> = emptyList(),
    seenPairingNonces: Set<String> = emptySet(),
    pendingPairingDeepLinkUri: String? = null,
    onClearPendingPairingDeepLink: () -> Unit = {},
    onExportCurrentSnapshot: suspend () -> HabitatBackupDto = { HabitatBackupDto() },
    onApplyMergedSync: suspend (com.habitat.companion.v3.core.data.sync.LanSyncOutcome.Success) -> Unit = {},
    onRevokePairedDevice: (String) -> Unit = {},
    encryptedBackupBanner: Pair<Boolean, String>? = null,
    onRequestExportEncryptedBackup: (String) -> Unit = {},
    onRequestImportEncryptedBackup: (String) -> Unit = {},
    initialCategory: HubCategoryId? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()

    var activeCategory by rememberSaveable { mutableStateOf(initialCategory) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeHighlightKey by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(pendingPairingDeepLinkUri) {
        if (!pendingPairingDeepLinkUri.isNullOrBlank()) {
            activeCategory = HubCategoryId.PRIVACY_AI
            activeHighlightKey = "lan_qr_sync"
        }
    }
    var selectedDescriptor by remember { mutableStateOf<IntegrationDescriptor?>(null) }
    var recentlyActivatedSpoke by remember { mutableStateOf<IntegrationId?>(null) }
    var showSetupSheet by rememberSaveable { mutableStateOf(false) }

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

    val searchResults = remember(searchQuery) {
        SettingsSearchEngine.search(searchQuery)
    }

    AnimatedContent(
        targetState = activeCategory,
        contentKey = { it?.name ?: "HOME" },
        transitionSpec = {
            if (reducedMotion || tokens.simpleMode || tokens.motionScale <= 0.05f) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else if (targetState != null) {
                (fadeIn(tween(180)) + slideInHorizontally { it / 10 }) togetherWith
                    (fadeOut(tween(120)) + slideOutHorizontally { -it / 14 })
            } else {
                (fadeIn(tween(180)) + slideInHorizontally { -it / 10 }) togetherWith
                    (fadeOut(tween(120)) + slideOutHorizontally { it / 14 })
            }
        },
        label = "hub_category_transition",
        modifier = modifier.fillMaxSize()
    ) { category ->
        if (category != null) {
            HubCategoryDetailScreen(
                category = category,
                activeHighlightKey = activeHighlightKey,
                onHighlightConsumed = { activeHighlightKey = null },
                uiConfig = uiConfig,
                systemDark = systemDark,
                enabledSpokes = enabledSpokes,
                setupSnapshot = setupSnapshot,
                presetStatusBanner = presetStatusBanner,
                backupBanner = backupBanner,
                extensionBanner = extensionBanner,
                financeSmsScanEnabled = financeSmsScanEnabled,
                transactions = transactions,
                lastSmsScanResult = lastSmsScanResult,
                geminiRewardsEnabled = geminiRewardsEnabled,
                geminiModelId = geminiModelId,
                maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                onUpdateUiConfig = onUpdateUiConfig,
                onExportPresetJson = onExportPresetJson,
                onImportPresetJson = onImportPresetJson,
                onExportBackupClick = onExportBackupClick,
                onImportBackupClick = onImportBackupClick,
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
                onOpenWizard = { spokeId -> selectedDescriptor = IntegrationRegistry.descriptorFor(spokeId) },
                onOpenSynergyOverview = onOpenSynergyOverview,
                onOpenSetupChecklist = { showSetupSheet = true },
                onReopenSetupBanner = {
                    onReopenSetupBanner()
                    onShowMessage("Setup checklist banner restored on Hub home")
                },
                onOpenJourneyMap = onOpenJourneyMap,
                onOpenJourneySkillTree = onOpenJourneySkillTree,
                onShowMessage = onShowMessage,
                localDeviceId = localDeviceId,
                pairedDevices = pairedDevices,
                seenPairingNonces = seenPairingNonces,
                pendingPairingDeepLinkUri = pendingPairingDeepLinkUri,
                onClearPendingPairingDeepLink = onClearPendingPairingDeepLink,
                onExportCurrentSnapshot = onExportCurrentSnapshot,
                onApplyMergedSync = onApplyMergedSync,
                onRevokePairedDevice = onRevokePairedDevice,
                encryptedBackupBanner = encryptedBackupBanner,
                onRequestExportEncryptedBackup = onRequestExportEncryptedBackup,
                onRequestImportEncryptedBackup = onRequestImportEncryptedBackup,
                onBack = {
                    activeHighlightKey = null
                    activeCategory = null
                }
            )
        } else {
            HubHomeContent(
                uiConfig = uiConfig,
                activePresetName = activePresetName,
                setupSnapshot = setupSnapshot,
                setupBannerDismissed = setupBannerDismissed,
                recentlyActivatedSpoke = recentlyActivatedSpoke,
                enabledSpokes = enabledSpokes,
                geminiRewardsEnabled = geminiRewardsEnabled,
                maskedGeminiKeyPreview = maskedGeminiKeyPreview,
                searchQuery = searchQuery,
                searchResults = searchResults.map { it.entry },
                onSearchQueryChange = { searchQuery = it },
                onSelectCategory = { cat ->
                    activeHighlightKey = null
                    activeCategory = cat
                },
                onSearchResultClick = { entry ->
                    when (entry.action) {
                        SearchTargetAction.SPOKE_WIZARD -> {
                            activeCategory = HubCategoryId.INTEGRATIONS
                            activeHighlightKey = entry.targetHighlightKey
                            entry.spokeId?.let { selectedDescriptor = IntegrationRegistry.descriptorFor(it) }
                        }
                        SearchTargetAction.SYNERGY_MAP -> onOpenSynergyOverview()
                        SearchTargetAction.SETUP_CHECKLIST -> showSetupSheet = true
                        SearchTargetAction.JOURNEY_MAP -> onOpenJourneyMap()
                        SearchTargetAction.JOURNEY_SKILL_TREE -> onOpenJourneySkillTree()
                        SearchTargetAction.DRY_RUN_PARSER,
                        SearchTargetAction.CATEGORY -> {
                            activeCategory = entry.category
                            activeHighlightKey = entry.targetHighlightKey
                        }
                    }
                },
                onOpenSetupChecklist = { showSetupSheet = true },
                onDismissSetupBanner = onDismissSetupBanner,
                onOpenWizard = { spokeId ->
                    recentlyActivatedSpoke = null
                    selectedDescriptor = IntegrationRegistry.descriptorFor(spokeId)
                },
                onDismissSynergyBanner = { recentlyActivatedSpoke = null }
            )
        }
    }

    if (showSetupSheet) {
        SetupChecklistSheet(
            snapshot = setupSnapshot,
            onDismiss = { showSetupSheet = false },
            onCoreAction = { coreId ->
                showSetupSheet = false
                when (coreId) {
                    "core_first_task" -> onOpenToday()
                    "core_first_boss_run" -> onOpenJourneyMap()
                    "core_customize_theme" -> activeCategory = HubCategoryId.APPEARANCE
                    "core_export_backup" -> activeCategory = HubCategoryId.PRIVACY_AI
                }
            },
            onOpenWizard = { spokeId ->
                showSetupSheet = false
                selectedDescriptor = IntegrationRegistry.descriptorFor(spokeId)
            },
            onOpenSynergyOverview = onOpenSynergyOverview,
            onInstallLinkFailed = onShowMessage
        )
    }

    selectedDescriptor?.let { descriptor ->
        val isInstalled = remember(descriptor.id) {
            ExternalAppLauncher.isInstalled(context, descriptor.id)
        }
        SpokeSetupWizardSheet(
            descriptor = descriptor,
            isEnabled = enabledSpokes.contains(descriptor.id),
            isExternalAppInstalled = isInstalled,
            onDismiss = { selectedDescriptor = null },
            onActivateSpoke = {
                selectedDescriptor = null
                recentlyActivatedSpoke = descriptor.id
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
                TextButton(onClick = onCancelImportOverwrite, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HubHomeContent(
    uiConfig: HabitatUiConfig,
    activePresetName: String,
    setupSnapshot: SetupChecklistSnapshot,
    setupBannerDismissed: Boolean,
    recentlyActivatedSpoke: IntegrationId?,
    enabledSpokes: Set<IntegrationId>,
    geminiRewardsEnabled: Boolean,
    maskedGeminiKeyPreview: String?,
    searchQuery: String,
    searchResults: List<com.habitat.companion.v3.core.domain.ui.SettingsSearchEntry>,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (HubCategoryId) -> Unit,
    onSearchResultClick: (com.habitat.companion.v3.core.domain.ui.SettingsSearchEntry) -> Unit,
    onOpenSetupChecklist: () -> Unit,
    onDismissSetupBanner: () -> Unit,
    onOpenWizard: (IntegrationId) -> Unit,
    onDismissSynergyBanner: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val isSearching = searchQuery.isNotBlank()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("hub_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)
    ) {
        // Header
        item {
            Column {
                Text(
                    text = stringResource(R.string.slice_badge).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.gold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.hub_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Single pinned Instant Global Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search settings, spokes, hex, setup, FAQs…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.gold) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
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
                    .testTag("hub_global_search_input")
            )
        }

        if (isSearching) {
            if (searchResults.isEmpty()) {
                item {
                    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                            Text("No matching settings found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Try one of these quick topics:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SettingsSearchCatalog.quickSuggestions.forEach { chip ->
                                    OutlinedButton(
                                        onClick = { onSearchQueryChange(chip) },
                                        border = tokens.borderStroke(colors.border),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(chip, color = colors.gold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val grouped = searchResults.groupBy { it.category }
                grouped.forEach { (cat, entries) ->
                    item(key = "search_hdr_${cat.name}") {
                        Text(
                            text = cat.title.uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.gold,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    item(key = "search_grp_${cat.name}") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            entries.forEachIndexed { idx, entry ->
                                val spokeSummary = entry.spokeId?.let { id ->
                                    setupSnapshot.spokeSummaries.firstOrNull { it.id == id }
                                }
                                HabitatSegmentedCard(
                                    position = SegmentPosition.of(idx, entries.size),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("search_result_${entry.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp)
                                            .clickable { onSearchResultClick(entry) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(entry.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                        }
                                        if (spokeSummary != null) {
                                            val dotColor = spokeStatusColor(spokeSummary.status)
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                SpokeStatusDot(color = dotColor)
                                                Text(spokeSummary.statusLabel, style = MaterialTheme.typography.labelSmall, color = dotColor)
                                            }
                                        } else {
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Optional dismissible "Get Habitat Ready" compact checklist banner
            if (!setupBannerDismissed) {
                item {
                    HabitatSegmentedCard(
                        position = SegmentPosition.SINGLE,
                        containerColor = colors.gold.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_setup_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (setupSnapshot.allCoreCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = colors.gold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text("Get Habitat Ready", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(
                                    onClick = onDismissSetupBanner,
                                    modifier = Modifier.testTag("dismiss_setup_banner_button")
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Dismiss setup banner", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(
                                text = "Core ${setupSnapshot.coreCompletedCount}/${setupSnapshot.coreTotalCount} complete • " +
                                    "${setupSnapshot.activeSpokeCount}/${setupSnapshot.totalSpokeCount} optional spokes active",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HabitatExpressiveButton(
                                onClick = onOpenSetupChecklist,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "open_setup_checklist_button"
                            ) {
                                Text("Open Setup Guide")
                            }
                        }
                    }
                }
            }

            // Dismissible synergy prompt right after enabling a spoke
            recentlyActivatedSpoke?.let { activatedId ->
                item {
                    SynergySuggestionBanner(
                        activatedSpokeId = activatedId,
                        enabledSpokes = enabledSpokes,
                        onOpenWizard = onOpenWizard,
                        onDismiss = onDismissSynergyBanner
                    )
                }
            }

            // 7 Crisp Grouped Categories (responsive 2-column grid on Honor Pad / Expanded screens)
            item {
                val previews = remember(uiConfig, activePresetName, setupSnapshot, geminiRewardsEnabled, maskedGeminiKeyPreview) {
                    mapOf(
                        HubCategoryId.APPEARANCE to (
                            if (uiConfig.simpleMode) "Simple Mode • $activePresetName"
                            else "$activePresetName • ${uiConfig.paletteMode.prettyLabel()}"
                        ),
                        HubCategoryId.LAYOUT to "${uiConfig.cardCornerRadiusDp.toInt()} dp • ${uiConfig.fontMood.name.lowercase().replaceFirstChar { it.uppercase() }}" +
                            if (uiConfig.rpgPixelShapesEnabled) " • Pixel RPG" else "",
                        HubCategoryId.MOTION to String.format(Locale.ROOT, "%.1fx motion • %.1fx bounce", uiConfig.motionScale, uiConfig.buttonExpressiveness),
                        HubCategoryId.NAVIGATION to "${uiConfig.navChromeStyle.prettyLabel()} • ${uiConfig.navDestinations.size} tabs",
                        HubCategoryId.INTEGRATIONS to "${setupSnapshot.readySpokeCount}/${setupSnapshot.totalSpokeCount} ready • ${setupSnapshot.activeSpokeCount} ON",
                        HubCategoryId.RPG to "Boss themes ${uiConfig.unlockedBossThemeIds.size}/2 • Soft reset safe",
                        HubCategoryId.PRIVACY_AI to (
                            if (geminiRewardsEnabled) "BYOK ON • ${if (maskedGeminiKeyPreview != null) "Vault set" else "No key"}"
                            else "Offline-first • Local JSON backup"
                        )
                    )
                }
                val categories = HubCategoryId.entries

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val useTwoCols = maxWidth >= 680.dp && tokens.tabletColumns >= 2
                    if (useTwoCols) {
                        Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp)) {
                            categories.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(tokens.itemGapDp)
                                ) {
                                    pair.forEach { cat ->
                                        HubCategoryRowCard(
                                            category = cat,
                                            preview = previews[cat].orEmpty(),
                                            position = SegmentPosition.SINGLE,
                                            onClick = { onSelectCategory(cat) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            categories.forEachIndexed { idx, cat ->
                                HubCategoryRowCard(
                                    category = cat,
                                    preview = previews[cat].orEmpty(),
                                    position = SegmentPosition.of(idx, categories.size),
                                    onClick = { onSelectCategory(cat) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Clean Version Footer
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(HabitatInfo.APP_NAME, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(HabitatInfo.PACKAGE_ID, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(HabitatInfo.VERSION_LABEL, style = MaterialTheme.typography.labelSmall.tabular(), color = colors.gold)
                }
            }
        }
    }
}

@Composable
private fun HubCategoryRowCard(
    category: HubCategoryId,
    preview: String,
    position: SegmentPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val interaction = remember { MutableInteractionSource() }
    val icon: ImageVector = when (category) {
        HubCategoryId.APPEARANCE -> Icons.Outlined.Palette
        HubCategoryId.LAYOUT -> Icons.Outlined.GridView
        HubCategoryId.MOTION -> Icons.Outlined.Speed
        HubCategoryId.NAVIGATION -> Icons.Outlined.Explore
        HubCategoryId.INTEGRATIONS -> Icons.Outlined.Extension
        HubCategoryId.RPG -> Icons.Outlined.Shield
        HubCategoryId.PRIVACY_AI -> Icons.Outlined.Security
    }

    HabitatSegmentedCard(
        position = position,
        modifier = modifier
            .expressivePressScale(interaction, pressedScale = 0.98f)
            .testTag("hub_category_row_${category.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.gold.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(category.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open ${category.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun ThemePaletteMode.prettyLabel(): String = when (this) {
    ThemePaletteMode.SYSTEM -> "System"
    ThemePaletteMode.AMOLED_DARK -> "AMOLED Dark"
    ThemePaletteMode.WARM_PAPER -> "Warm Paper"
    ThemePaletteMode.DYNAMIC_WALLPAPER -> "Dynamic"
    ThemePaletteMode.CUSTOM_DIY -> "Custom Hex"
    ThemePaletteMode.BOSS_UNLOCKED -> "Boss Theme"
}

private fun NavChromeStyle.prettyLabel(): String = when (this) {
    NavChromeStyle.DOCKED_BAR -> "Docked Bar"
    NavChromeStyle.FLOATING_PILL -> "Floating Pill"
    NavChromeStyle.TABLET_RAIL_AUTO -> "Tablet Rail"
}
