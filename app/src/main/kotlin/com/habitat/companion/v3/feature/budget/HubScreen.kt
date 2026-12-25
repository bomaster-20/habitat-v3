package com.habitat.companion.v3.feature.budget

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.design.components.HabitatBottomSheet
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.HabitatInfo
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationDescriptor
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.feature.hub.OptionalAiRewardsCard
import com.habitat.companion.v3.feature.hub.SpokeSetupWizardSheet
import com.habitat.companion.v3.feature.hub.SynergySuggestionBanner
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import kotlinx.coroutines.delay

sealed interface BackupBannerState {
    data object Idle : BackupBannerState
    data class Success(val message: String) : BackupBannerState
    data class Error(val message: String) : BackupBannerState
}

@Composable
fun HubScreen(
    themeMode: ThemeMode,
    enabledSpokes: Set<IntegrationId>,
    financeSmsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    extensionBanner: ExtensionValidationBanner,
    backupBanner: BackupBannerState,
    pendingImportDto: HabitatBackupDto?,
    onThemeSelected: (ThemeMode) -> Unit,
    onActivateSpoke: (IntegrationId) -> Unit,
    onDeactivateSpoke: (IntegrationId) -> Unit,
    onTriggerSpokeAction: (IntegrationId) -> Unit = {},
    onRefreshSpokes: () -> Unit = {},
    onOpenSynergyOverview: () -> Unit = {},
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
    onConfirmImportOverwrite: (HabitatBackupDto) -> Unit,
    onCancelImportOverwrite: () -> Unit,
    onOpenStudio: () -> Unit = {},
    simpleModeActive: Boolean = false,
    activePresetName: String = "M3E Cranked",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    var selectedDescriptor by remember { mutableStateOf<IntegrationDescriptor?>(null) }
    var recentlyActivatedSpoke by remember { mutableStateOf<IntegrationId?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hub_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 6.dp)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.slice_badge).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.gold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.hub_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Prominent Customization Studio hero entry card (Slice 5A)
        item {
            Surface(
                onClick = onOpenStudio,
                shape = tokens.cardShape(),
                color = colors.gold.copy(alpha = 0.14f),
                border = BorderStroke(tokens.borderWidthDp.coerceAtLeast(1.dp), colors.gold.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_customization_studio_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (simpleModeActive) "SIMPLE MODE ACTIVE" else "M3E CRANKED STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.gold
                        )
                        Text(
                            text = "Customization Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Preset: $activePresetName • Themes, DIY hex, spring physics, RPG shapes & module-filtered nav.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Open →",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.gold
                    )
                }
            }
        }

        // Synergy Overview entry card (Slice 5B)
        item {
            Surface(
                onClick = onOpenSynergyOverview,
                shape = tokens.cardShape(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = tokens.borderStroke(colors.border, colors.positive),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_synergy_overview_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "SYNERGY & SETUP WIZARDS",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.positive
                        )
                        Text(
                            text = "How Everything Ties Together",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${enabledSpokes.size} / ${IntegrationRegistry.all.size} spokes active • Official install links & step-by-step wizards.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Map →",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.positive
                    )
                }
            }
        }

        // Dismissible cross-module suggestion prompt shown right after activating a spoke
        recentlyActivatedSpoke?.let { activatedId ->
            item {
                SynergySuggestionBanner(
                    activatedSpokeId = activatedId,
                    enabledSpokes = enabledSpokes,
                    onOpenWizard = { peerId ->
                        recentlyActivatedSpoke = null
                        selectedDescriptor = IntegrationRegistry.descriptorFor(peerId)
                    },
                    onDismiss = { recentlyActivatedSpoke = null }
                )
            }
        }

        // Theme selector: SYSTEM / AMOLED_DARK / WARM_PAPER
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadiusDp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(tokens.borderWidthDp, colors.border)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.hub_appearance),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val options = listOf(
                        Triple(ThemeMode.SYSTEM, stringResource(R.string.theme_system), "theme_toggle_system"),
                        Triple(ThemeMode.AMOLED_DARK, stringResource(R.string.theme_amoled), "theme_toggle_amoled"),
                        Triple(ThemeMode.WARM_PAPER, stringResource(R.string.theme_paper), "theme_toggle_warm_paper")
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { index, (mode, label, tag) ->
                            val selected = themeMode == mode
                            SegmentedButton(
                                selected = selected,
                                onClick = { onThemeSelected(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = options.size
                                ),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = colors.gold.copy(alpha = 0.18f),
                                    activeContentColor = colors.gold,
                                    activeBorderColor = colors.gold,
                                    inactiveContainerColor = colors.elevated,
                                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    inactiveBorderColor = colors.border
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(tag)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Reduced Motion",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (reducedMotion) "ON (System)" else "OFF (Expressive)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (reducedMotion) colors.gold else colors.positive,
                            modifier = Modifier.testTag("reduced_motion_status")
                        )
                    }
                }
            }
        }

        // Toggleable Tier-1 Spokes Registry (ADR-0003)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.hub_integrations),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.hub_integrations_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadiusDp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(tokens.borderWidthDp, colors.border)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    IntegrationRegistry.all.forEachIndexed { index, descriptor ->
                        val isEnabled = enabledSpokes.contains(descriptor.id)
                        val isActiveTier = descriptor.isActive
                        val badgeText = when {
                            !isActiveTier -> "SOON"
                            isEnabled -> "ACTIVE"
                            else -> "OFF"
                        }
                        val badgeColor = when {
                            !isActiveTier -> MaterialTheme.colorScheme.onSurfaceVariant
                            isEnabled -> colors.positive
                            else -> colors.gold
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clickable(enabled = isActiveTier) {
                                    selectedDescriptor = descriptor
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("spoke_row_${descriptor.id.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = descriptor.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isActiveTier) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (descriptor.isImmutableLock) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Immutable lock",
                                            tint = colors.gold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else if (descriptor.isReadOnly && isActiveTier) {
                                        Icon(
                                            imageVector = Icons.Rounded.Visibility,
                                            contentDescription = "Read-only",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${descriptor.packagePath} • ${descriptor.whatItTiesInto}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isEnabled && isActiveTier) colors.positive.copy(alpha = 0.16f)
                                        else colors.elevated
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    maxLines = 1
                                )
                            }
                        }
                        if (index < IntegrationRegistry.all.lastIndex) {
                            HorizontalDivider(
                                color = colors.border,
                                thickness = tokens.borderWidthDp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Local Backup & Restore via SAF JSON
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadiusDp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(tokens.borderWidthDp, colors.border)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Local JSON Backup",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Allow-list schema v${HabitatBackupDto.CURRENT_SCHEMA_VERSION} with strict secret poison-key rejection. Stored wherever you pick via Android SAF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportBackupClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.gold,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Export", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onImportBackupClick,
                            border = BorderStroke(tokens.borderWidthDp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Import",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    when (backupBanner) {
                        is BackupBannerState.Idle -> Unit
                        is BackupBannerState.Success -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colors.positive.copy(alpha = 0.14f),
                                border = BorderStroke(tokens.borderWidthDp, colors.positive.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_success_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.positive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = backupBanner.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        is BackupBannerState.Error -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colors.danger.copy(alpha = 0.14f),
                                border = BorderStroke(tokens.borderWidthDp, colors.danger.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = colors.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = backupBanner.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Optional BYOK Gemini Task Reward Evaluator (Slice 5B)
        item {
            OptionalAiRewardsCard(
                geminiEnabled = geminiRewardsEnabled,
                modelId = geminiModelId,
                maskedKeyPreview = maskedGeminiKeyPreview,
                onToggleEnabled = onToggleGeminiRewards,
                onSelectModelId = onSelectGeminiModelId,
                onSaveApiKey = onSaveGeminiApiKey,
                onClearApiKey = onClearGeminiApiKey
            )
        }

        // Tier-2 Declarative Extensions Hub (Offline-validated, zero dynamic DEX)
        item {
            DeclarativeExtensionsCard(
                banner = extensionBanner,
                onImportManifestFile = onImportExtensionManifestFile,
                onValidateManifestJson = onValidateExtensionManifestJson
            )
        }

        // Tokenized Budget / Finance Ledger Card
        item {
            FinanceBudgetLedgerCard(
                financeSpokeEnabled = IntegrationId.FINANCE_ALERTS in enabledSpokes,
                smsScanEnabled = financeSmsScanEnabled,
                transactions = transactions,
                lastSmsScanResult = lastSmsScanResult,
                onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                onToggleSmsScan = onToggleFinanceSmsScan,
                onRunSmsScanNow = onRunFinanceSmsScanNow,
                onDeleteTransaction = onDeleteTransaction,
                onClearAllTransactions = onClearAllTransactions,
                onSaveParsedTransaction = onSaveParsedTransaction
            )
        }

        // App identity footer
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = HabitatInfo.APP_NAME,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = HabitatInfo.PACKAGE_ID,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = HabitatInfo.VERSION_LABEL,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.gold
                )
            }
        }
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
            title = {
                Text(
                    text = "Replace Local Data?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_import_overwrite_button")
                ) {
                    Text("Replace")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelImportOverwrite,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

