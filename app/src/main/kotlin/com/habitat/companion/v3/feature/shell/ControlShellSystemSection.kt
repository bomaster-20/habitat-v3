package com.habitat.companion.v3.feature.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.BuildConfig
import com.habitat.companion.v3.app.BackupBannerState
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.sync.LanSyncOutcome
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HighlightableSetting
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.feature.budget.DeclarativeExtensionsCard
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.feature.budget.FinanceBudgetLedgerCard
import com.habitat.companion.v3.feature.hub.DriveAppDataCard
import com.habitat.companion.v3.feature.hub.EncryptedBackupCard
import com.habitat.companion.v3.feature.hub.LanQrPairingCard
import com.habitat.companion.v3.feature.hub.OptionalAiRewardsCard
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult

@Composable
internal fun ControlShellSystemSection(
    uiConfig: HabitatUiConfig,
    windowWidthClassLabel: String,
    rpgEngineEnabled: Boolean,
    gamblingEnabled: Boolean,
    enabledSpokes: Set<IntegrationId>,
    financeSmsScanEnabled: Boolean,
    transactions: List<com.habitat.companion.v3.core.domain.finance.ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    geminiRewardsEnabled: Boolean,
    geminiModelId: String,
    maskedGeminiKeyPreview: String?,
    extensionBanner: ExtensionValidationBanner,
    backupBanner: BackupBannerState,
    presetStatusBanner: String?,
    encryptedBackupBanner: Pair<Boolean, String>?,
    localDeviceId: String,
    pairedDevices: List<PairedDeviceRecord>,
    seenPairingNonces: Set<String>,
    pendingPairingDeepLinkUri: String?,
    activeHighlightKey: String?,
    onHighlightConsumed: () -> Unit,
    onToggleGeminiRewards: (Boolean) -> Unit,
    onSelectGeminiModelId: (String) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleFinanceSmsScan: (Boolean) -> Unit,
    onRunFinanceSmsScanNow: () -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onClearAllTransactions: () -> Unit,
    onSaveParsedTransaction: (com.habitat.companion.v3.core.domain.finance.ParsedTransaction) -> Unit,
    onImportExtensionManifestFile: () -> Unit,
    onValidateExtensionManifestJson: (String) -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onExportPresetJson: () -> Unit,
    onImportPresetJson: () -> Unit,
    onClearPendingPairingDeepLink: () -> Unit,
    onExportCurrentSnapshot: suspend () -> HabitatBackupDto,
    onApplyMergedSync: suspend (LanSyncOutcome.Success) -> Unit,
    onRevokePairedDevice: (String) -> Unit,
    onRequestExportEncryptedBackup: (String) -> Unit,
    onRequestImportEncryptedBackup: (String) -> Unit,
    onRequestResetUiAndNav: () -> Unit,
    onReplayUpgradeBanner: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)) {
        HighlightableSetting("ai_byok_gemini", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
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
        HighlightableSetting("finance_dry_run_parser", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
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
        HighlightableSetting("tier2_extensions", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            DeclarativeExtensionsCard(
                banner = extensionBanner,
                onImportManifestFile = onImportExtensionManifestFile,
                onValidateManifestJson = onValidateExtensionManifestJson
            )
        }
        HighlightableSetting("saf_app_backup", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local JSON Backup", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "Allow-list schema v${HabitatBackupDto.CURRENT_SCHEMA_VERSION} via Android SAF. Secrets & API keys are never exported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HabitatExpressiveButton(
                            onClick = onExportBackupClick,
                            modifier = Modifier.weight(1f),
                            testTag = "export_backup_button"
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        HabitatExpressiveButton(
                            onClick = onImportBackupClick,
                            outlined = true,
                            modifier = Modifier.weight(1f),
                            testTag = "import_backup_button"
                        ) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    when (backupBanner) {
                        is BackupBannerState.Idle -> Unit
                        is BackupBannerState.Success -> {
                            Surface(shape = tokens.cardShape(12.dp), color = colors.positive.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("backup_success_banner")) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.positive, modifier = Modifier.size(18.dp))
                                    Text(backupBanner.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        is BackupBannerState.Error -> {
                            Surface(shape = tokens.cardShape(12.dp), color = colors.danger.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("backup_error_banner")) {
                                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                                    Text(backupBanner.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
        HighlightableSetting("saf_ui_preset", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("UI Preset JSON", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    presetStatusBanner?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.positive) }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HabitatExpressiveButton(onClick = onExportPresetJson, outlined = true, modifier = Modifier.weight(1f), testTag = "studio_export_preset_button") {
                            Text("Export Preset", color = MaterialTheme.colorScheme.onSurface)
                        }
                        HabitatExpressiveButton(onClick = onImportPresetJson, outlined = true, modifier = Modifier.weight(1f), testTag = "studio_import_preset_button") {
                            Text("Import Preset", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        HighlightableSetting("lan_qr_sync", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            LanQrPairingCard(
                localDeviceId = localDeviceId,
                pairedDevices = pairedDevices,
                seenNonces = seenPairingNonces,
                pendingDeepLinkUri = pendingPairingDeepLinkUri,
                onClearPendingDeepLink = onClearPendingPairingDeepLink,
                onExportCurrentSnapshot = onExportCurrentSnapshot,
                onApplyMergedSync = onApplyMergedSync,
                onRevokeDevice = onRevokePairedDevice,
                onShowMessage = onShowMessage
            )
        }
        HighlightableSetting("encrypted_hbtenc_backup", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            EncryptedBackupCard(
                statusBanner = encryptedBackupBanner,
                onRequestExportEncrypted = onRequestExportEncryptedBackup,
                onRequestImportEncrypted = onRequestImportEncryptedBackup
            )
        }
        HighlightableSetting("google_drive_appdata", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            DriveAppDataCard()
        }

        // Control Shell Reset & Banner Tools
        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Shell Reset & Defaults", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Resets theme, motion, width, and nav tabs back to the new M3E defaults. Never touches Room DB, backups, module toggles, or API keys.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitatExpressiveButton(
                        onClick = onRequestResetUiAndNav,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "system_reset_ui_nav_button"
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = colors.gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset UI & Nav", color = colors.gold)
                    }
                    HabitatExpressiveButton(
                        onClick = onReplayUpgradeBanner,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "system_replay_banner_button"
                    ) {
                        Text("Show Banner", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Live Diagnostics Footer
        HighlightableSetting("licenses_version", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Live Diagnostics & About", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "${BuildConfig.APPLICATION_ID} • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = colors.gold
                    )
                    Text(
                        text = "uiShellVersion=${uiConfig.uiShellVersion} • widthClass=$windowWidthClassLabel • maxWidth=${uiConfig.maxContentWidthDp.toInt()}dp",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "rpg=$rpgEngineEnabled • gambling=$gamblingEnabled • simpleMode=${uiConfig.simpleMode}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "chrome=${uiConfig.navChromeStyle.name} • labels=${uiConfig.navLabelMode.name}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "AGPL-3.0-or-later • Room v6 • Zero Firebase/Analytics/Ads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
