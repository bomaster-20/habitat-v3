package com.habitat.companion.v3.feature.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatExpressiveSlider
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HighlightableSetting
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.resolveIsDark
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.HabitatInfo
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.BorderStyle
import com.habitat.companion.v3.core.domain.ui.FontMood
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.HubCategoryId
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.SetupChecklistSnapshot
import com.habitat.companion.v3.core.domain.ui.SpokeLiveStatus
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.feature.budget.BackupBannerState
import com.habitat.companion.v3.feature.budget.DeclarativeExtensionsCard
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import com.habitat.companion.v3.feature.budget.FinanceBudgetLedgerCard
import com.habitat.companion.v3.feature.studio.HexColorEditorRow
import com.habitat.companion.v3.feature.studio.NavigationBuilderSectionContent
import com.habitat.companion.v3.feature.studio.StudioPlaygroundContent
import com.habitat.companion.v3.feature.studio.WcagContrastBadge
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import java.util.Locale

/**
 * Clean drill-down category sub-screens for the reorganized 7-category Hub IA (Slice 5D).
 * Reuses `HabitatSegmentedCard`, `HabitatExpressiveControls`, `HabitatExpressiveDropdown`,
 * and `HighlightableSetting` consistently with zero duplicated entry points.
 */
@Composable
fun HubCategoryDetailScreen(
    category: HubCategoryId,
    activeHighlightKey: String?,
    onHighlightConsumed: () -> Unit,
    uiConfig: HabitatUiConfig,
    systemDark: Boolean,
    enabledSpokes: Set<IntegrationId>,
    setupSnapshot: SetupChecklistSnapshot,
    presetStatusBanner: String?,
    backupBanner: BackupBannerState,
    extensionBanner: ExtensionValidationBanner,
    financeSmsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    geminiRewardsEnabled: Boolean,
    geminiModelId: String,
    maskedGeminiKeyPreview: String?,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onExportPresetJson: () -> Unit,
    onImportPresetJson: () -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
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
    onOpenWizard: (IntegrationId) -> Unit,
    onOpenSynergyOverview: () -> Unit,
    onOpenSetupChecklist: () -> Unit,
    onReopenSetupBanner: () -> Unit,
    onOpenJourneyMap: () -> Unit,
    onOpenJourneySkillTree: () -> Unit,
    onShowMessage: (String) -> Unit,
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var previousConfigForUndo by remember { mutableStateOf<HabitatUiConfig?>(null) }
    var rerollSeed by rememberSaveable { mutableLongStateOf(20270101L) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }

    val resetSection: () -> Unit = {
        val defaults = HabitatUiConfig()
        val updated = when (category) {
            HubCategoryId.APPEARANCE -> uiConfig.copy(
                simpleMode = defaults.simpleMode,
                paletteMode = defaults.paletteMode,
                backgroundStyle = defaults.backgroundStyle,
                vibrancy = defaults.vibrancy,
                stippleOpacity = defaults.stippleOpacity,
                gradientSpeed = defaults.gradientSpeed,
                accentHex = defaults.accentHex,
                secondaryHex = defaults.secondaryHex,
                backgroundHex = defaults.backgroundHex,
                surfaceHex = defaults.surfaceHex,
                activePresetId = defaults.activePresetId
            )
            HubCategoryId.LAYOUT -> uiConfig.copy(
                borderStyle = defaults.borderStyle,
                borderWidthDp = defaults.borderWidthDp,
                cardCornerRadiusDp = defaults.cardCornerRadiusDp,
                segmentedListEnabled = defaults.segmentedListEnabled,
                rpgPixelShapesEnabled = defaults.rpgPixelShapesEnabled,
                contentPaddingDp = defaults.contentPaddingDp,
                itemGapDp = defaults.itemGapDp,
                maxContentWidthDp = defaults.maxContentWidthDp,
                tabletColumns = defaults.tabletColumns,
                fontMood = defaults.fontMood,
                fontScale = defaults.fontScale
            )
            HubCategoryId.MOTION -> uiConfig.copy(
                motionScale = defaults.motionScale,
                buttonExpressiveness = defaults.buttonExpressiveness,
                hapticsEnabled = defaults.hapticsEnabled
            )
            HubCategoryId.NAVIGATION -> uiConfig.copy(
                navChromeStyle = defaults.navChromeStyle,
                navLabelMode = defaults.navLabelMode,
                navDestinations = defaults.navDestinations,
                startDestination = defaults.startDestination
            )
            else -> uiConfig
        }
        onUpdateUiConfig(updated.sanitized())
        onShowMessage("Reset ${category.shortTitle} to defaults")
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("hub_category_screen_${category.name.lowercase()}"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)
    ) {
        // Consistent Drill-Down Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("hub_category_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Hub",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "HUB • SETTINGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (category.supportsReset) {
                    TextButton(
                        onClick = resetSection,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hub_category_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = "Reset section",
                            tint = colors.gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = colors.gold)
                    }
                }
            }
        }

        when (category) {
            HubCategoryId.APPEARANCE -> {
                item {
                    HighlightableSetting("simple_mode", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (uiConfig.simpleMode) "Simple Mode (Calm Flat)" else "Simple Mode",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Flattens springs & chrome without overwriting saved sliders.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                HabitatExpressiveToggle(
                                    checked = uiConfig.simpleMode,
                                    onCheckedChange = { onUpdateUiConfig(uiConfig.copy(simpleMode = it)) },
                                    testTag = "studio_simple_mode_toggle"
                                )
                            }
                        }
                    }
                }

                item {
                    HighlightableSetting("theme_reroll", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Theme Reroll", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Generates a seeded harmonious palette guaranteed >= 4.5:1 WCAG AA contrast.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    HabitatExpressiveButton(
                                        onClick = {
                                            previousConfigForUndo = uiConfig
                                            rerollSeed = (rerollSeed * 6364136223846793005L) + 1442695040888963407L
                                            val pal = ThemeRerollEngine.reroll(
                                                seed = rerollSeed,
                                                preferDark = uiConfig.resolveIsDark(systemDark),
                                                amoledBackground = uiConfig.paletteMode == ThemePaletteMode.AMOLED_DARK
                                            )
                                            onUpdateUiConfig(
                                                uiConfig.copy(
                                                    paletteMode = ThemePaletteMode.CUSTOM_DIY,
                                                    accentHex = pal.accentHex,
                                                    secondaryHex = pal.secondaryHex,
                                                    backgroundHex = pal.backgroundHex,
                                                    surfaceHex = pal.surfaceHex,
                                                    activePresetId = "reroll_${pal.scheme.name.lowercase()}"
                                                )
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        testTag = "studio_theme_reroll_button"
                                    ) {
                                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reroll Theme")
                                    }
                                    if (previousConfigForUndo != null) {
                                        HabitatExpressiveButton(
                                            onClick = {
                                                previousConfigForUndo?.let(onUpdateUiConfig)
                                                previousConfigForUndo = null
                                            },
                                            outlined = true,
                                            testTag = "studio_undo_reroll_button"
                                        ) {
                                            Icon(Icons.Rounded.Undo, contentDescription = "Undo", tint = colors.gold, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Undo", color = colors.gold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    HighlightableSetting("built_in_presets", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Presets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    TextButton(
                                        onClick = { showSavePresetDialog = true },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("studio_save_preset_button")
                                    ) {
                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = colors.gold, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save Current", color = colors.gold)
                                    }
                                }
                                HabitatBuiltInPresets.all.chunked(2).forEach { rowPresets ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rowPresets.forEach { preset ->
                                            val isActive = uiConfig.activePresetId == preset.id
                                            Surface(
                                                onClick = {
                                                    previousConfigForUndo = uiConfig
                                                    onUpdateUiConfig(
                                                        preset.config.copy(
                                                            customPresets = uiConfig.customPresets,
                                                            unlockedBossThemeIds = uiConfig.unlockedBossThemeIds,
                                                            navDestinations = uiConfig.navDestinations,
                                                            startDestination = uiConfig.startDestination
                                                        ).sanitized()
                                                    )
                                                },
                                                shape = tokens.cardShape(14.dp),
                                                color = if (isActive) colors.gold.copy(alpha = 0.16f) else colors.elevated,
                                                border = tokens.borderStroke(
                                                    defaultBorder = colors.border,
                                                    accentBorder = if (isActive) colors.gold else colors.border
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 64.dp)
                                                    .testTag("studio_preset_${preset.id}")
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(preset.name, style = MaterialTheme.typography.titleSmall, color = if (isActive) colors.gold else MaterialTheme.colorScheme.onSurface)
                                                    Text(preset.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                                if (uiConfig.customPresets.isNotEmpty()) {
                                    HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                                    uiConfig.customPresets.forEach { saved ->
                                        Surface(
                                            onClick = {
                                                onUpdateUiConfig(
                                                    saved.config.copy(
                                                        activePresetId = saved.id,
                                                        customPresets = uiConfig.customPresets,
                                                        unlockedBossThemeIds = uiConfig.unlockedBossThemeIds,
                                                        navDestinations = uiConfig.navDestinations,
                                                        startDestination = uiConfig.startDestination
                                                    ).sanitized()
                                                )
                                            },
                                            shape = tokens.cardShape(12.dp),
                                            color = colors.elevated,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(saved.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text("Apply", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    HighlightableSetting("boss_theme_slots", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Boss Theme Unlocks (${uiConfig.unlockedBossThemeIds.size}/2)", style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                                HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                                    val unlocked = slot.id in uiConfig.unlockedBossThemeIds
                                    Surface(
                                        onClick = {
                                            if (unlocked) {
                                                onUpdateUiConfig(
                                                    uiConfig.copy(
                                                        paletteMode = ThemePaletteMode.BOSS_UNLOCKED,
                                                        activePresetId = slot.id
                                                    )
                                                )
                                            }
                                        },
                                        enabled = unlocked,
                                        shape = tokens.cardShape(12.dp),
                                        color = colors.elevated.copy(alpha = if (unlocked) 1f else 0.65f),
                                        modifier = Modifier.fillMaxWidth().testTag("studio_boss_theme_${slot.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(slot.previewAccentHex))
                                                    .border(2.dp, Color(slot.previewBackgroundHex), CircleShape)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(slot.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text(
                                                    text = if (unlocked) "Unlocked — tap to equip" else slot.unlockHint,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (!unlocked) {
                                                Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HighlightableSetting("palette_mode", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveDropdown(
                                    label = "Palette mode",
                                    options = listOf(
                                        ThemePaletteMode.SYSTEM,
                                        ThemePaletteMode.AMOLED_DARK,
                                        ThemePaletteMode.WARM_PAPER,
                                        ThemePaletteMode.DYNAMIC_WALLPAPER,
                                        ThemePaletteMode.CUSTOM_DIY
                                    ),
                                    selected = if (uiConfig.paletteMode == ThemePaletteMode.BOSS_UNLOCKED) ThemePaletteMode.CUSTOM_DIY else uiConfig.paletteMode,
                                    optionLabel = {
                                        when (it) {
                                            ThemePaletteMode.SYSTEM -> "System"
                                            ThemePaletteMode.AMOLED_DARK -> "AMOLED Dark (#000000)"
                                            ThemePaletteMode.WARM_PAPER -> "Warm Paper (PaperMatte)"
                                            ThemePaletteMode.DYNAMIC_WALLPAPER -> "Dynamic Wallpaper (API 31+)"
                                            ThemePaletteMode.CUSTOM_DIY -> "Custom DIY Hex"
                                            ThemePaletteMode.BOSS_UNLOCKED -> "Boss Unlocked"
                                        }
                                    },
                                    onSelected = { onUpdateUiConfig(uiConfig.copy(paletteMode = it)) },
                                    testTag = "studio_palette_dropdown"
                                )
                            }

                            HighlightableSetting("diy_hex_colors", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    WcagContrastBadge(uiConfig.backgroundHex, uiConfig.surfaceHex, uiConfig.accentHex)
                                    HexColorEditorRow("Accent Hex", uiConfig.accentHex, { onUpdateUiConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, accentHex = it)) }, "studio_hex_accent")
                                    HexColorEditorRow("Secondary Hex", uiConfig.secondaryHex, { onUpdateUiConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, secondaryHex = it)) }, "studio_hex_secondary")
                                    HexColorEditorRow("Background Hex", uiConfig.backgroundHex, { onUpdateUiConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, backgroundHex = it)) }, "studio_hex_bg")
                                    HexColorEditorRow("Surface Hex", uiConfig.surfaceHex, { onUpdateUiConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, surfaceHex = it)) }, "studio_hex_surface")
                                }
                            }

                            HighlightableSetting("background_style", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveDropdown(
                                    label = "Background style",
                                    options = BackgroundStyle.entries,
                                    selected = uiConfig.backgroundStyle,
                                    optionLabel = {
                                        when (it) {
                                            BackgroundStyle.SOLID -> "Solid"
                                            BackgroundStyle.TINTED -> "Tinted Gradient"
                                            BackgroundStyle.ANIMATED_LIQUID_GRADIENT -> "Animated Liquid Gradient"
                                        }
                                    },
                                    onSelected = { onUpdateUiConfig(uiConfig.copy(backgroundStyle = it)) },
                                    testTag = "studio_bg_style_dropdown"
                                )
                            }

                            HighlightableSetting("vibrancy", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Vibrancy", uiConfig.vibrancy, 0.2f..1.4f, { onUpdateUiConfig(uiConfig.copy(vibrancy = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.vibrancy))
                            }
                            HighlightableSetting("stipple_opacity", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Stipple opacity", uiConfig.stippleOpacity, 0f..1f, { onUpdateUiConfig(uiConfig.copy(stippleOpacity = it)) }, "${(uiConfig.stippleOpacity * 100).toInt()}%")
                            }
                            HighlightableSetting("gradient_speed", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Gradient speed", uiConfig.gradientSpeed, 0f..2f, { onUpdateUiConfig(uiConfig.copy(gradientSpeed = it)) }, String.format(Locale.ROOT, "%.1fx", uiConfig.gradientSpeed))
                            }
                        }
                    }
                }
            }

            HubCategoryId.LAYOUT -> {
                item {
                    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HighlightableSetting("border_style_width", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HabitatExpressiveDropdown(
                                        label = "Border style",
                                        options = BorderStyle.entries,
                                        selected = uiConfig.borderStyle,
                                        optionLabel = {
                                            when (it) {
                                                BorderStyle.NONE -> "None"
                                                BorderStyle.HAIRLINE -> "Hairline"
                                                BorderStyle.ACCENT -> "Accent"
                                            }
                                        },
                                        onSelected = { onUpdateUiConfig(uiConfig.copy(borderStyle = it)) },
                                        testTag = "studio_border_dropdown"
                                    )
                                    HabitatExpressiveSlider("Border width", uiConfig.borderWidthDp, 0f..3f, { onUpdateUiConfig(uiConfig.copy(borderWidthDp = it)) }, String.format(Locale.ROOT, "%.1f dp", uiConfig.borderWidthDp))
                                }
                            }
                            HighlightableSetting("corner_radius", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Corner radius", uiConfig.cardCornerRadiusDp, 0f..28f, { onUpdateUiConfig(uiConfig.copy(cardCornerRadiusDp = it)) }, "${uiConfig.cardCornerRadiusDp.toInt()} dp")
                            }
                            HighlightableSetting("segmented_lists", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Animated segmented lists", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    HabitatExpressiveToggle(uiConfig.segmentedListEnabled, { onUpdateUiConfig(uiConfig.copy(segmentedListEnabled = it)) }, testTag = "studio_segmented_toggle")
                                }
                            }
                            HighlightableSetting("rpg_pixel_shapes", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Pixelated RPG shapes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text("Crisp 2D stepped cards & dungeon node sigils", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    HabitatExpressiveToggle(uiConfig.rpgPixelShapesEnabled, { onUpdateUiConfig(uiConfig.copy(rpgPixelShapesEnabled = it)) }, testTag = "studio_rpg_shapes_toggle")
                                }
                            }
                            HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                            HighlightableSetting("spacing_grid", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HabitatExpressiveSlider("Content padding", uiConfig.contentPaddingDp, 8f..24f, { onUpdateUiConfig(uiConfig.copy(contentPaddingDp = it)) }, "${uiConfig.contentPaddingDp.toInt()} dp")
                                    HabitatExpressiveSlider("Item gap", uiConfig.itemGapDp, 4f..18f, { onUpdateUiConfig(uiConfig.copy(itemGapDp = it)) }, "${uiConfig.itemGapDp.toInt()} dp")
                                    HabitatExpressiveSlider("Max content width", uiConfig.maxContentWidthDp, 480f..1200f, { onUpdateUiConfig(uiConfig.copy(maxContentWidthDp = it)) }, "${uiConfig.maxContentWidthDp.toInt()} dp")
                                    HabitatExpressiveSlider("Honor Pad columns", uiConfig.tabletColumns.toFloat(), 1f..3f, { onUpdateUiConfig(uiConfig.copy(tabletColumns = it.toInt().coerceIn(1, 3))) }, "${uiConfig.tabletColumns} col", steps = 1)
                                }
                            }
                            HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                            HighlightableSetting("font_mood_scale", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HabitatExpressiveDropdown(
                                        label = "Font mood",
                                        options = FontMood.entries,
                                        selected = uiConfig.fontMood,
                                        optionLabel = {
                                            when (it) {
                                                FontMood.SYSTEM -> "System (Space Grotesk + Inter)"
                                                FontMood.GEOMETRIC -> "Geometric"
                                                FontMood.MONO_ACCENT -> "Mono Accent"
                                            }
                                        },
                                        onSelected = { onUpdateUiConfig(uiConfig.copy(fontMood = it)) },
                                        testTag = "studio_font_mood_dropdown"
                                    )
                                    HabitatExpressiveSlider("Font scale", uiConfig.fontScale, 0.85f..1.25f, { onUpdateUiConfig(uiConfig.copy(fontScale = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.fontScale))
                                }
                            }
                        }
                    }
                }
            }

            HubCategoryId.MOTION -> {
                item {
                    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HighlightableSetting("motion_scale", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Motion scale", uiConfig.motionScale, 0f..1.5f, { onUpdateUiConfig(uiConfig.copy(motionScale = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.motionScale), testTag = "studio_motion_slider")
                            }
                            HighlightableSetting("button_expressiveness", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                HabitatExpressiveSlider("Button expressiveness", uiConfig.buttonExpressiveness, 0f..1.5f, { onUpdateUiConfig(uiConfig.copy(buttonExpressiveness = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.buttonExpressiveness), testTag = "studio_expressiveness_slider")
                            }
                            HighlightableSetting("tactile_haptics", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Tactile haptics", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                    HabitatExpressiveToggle(uiConfig.hapticsEnabled, { onUpdateUiConfig(uiConfig.copy(hapticsEnabled = it)) }, testTag = "studio_haptics_toggle")
                                }
                            }
                        }
                    }
                }
                item {
                    HighlightableSetting("physics_playground", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.padding(12.dp)) {
                                StudioPlaygroundContent()
                            }
                        }
                    }
                }
            }

            HubCategoryId.NAVIGATION -> {
                item {
                    HighlightableSetting("nav_tab_builder", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                NavigationBuilderSectionContent(
                                    uiConfig = uiConfig,
                                    enabledSpokes = enabledSpokes,
                                    onUpdateConfig = onUpdateUiConfig
                                )
                            }
                        }
                    }
                }
            }

            HubCategoryId.INTEGRATIONS -> {
                item {
                    val context = LocalContext.current
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HighlightableSetting(
                            highlightKey = "setup_checklist_card",
                            activeHighlightKey = activeHighlightKey,
                            onHighlightConsumed = onHighlightConsumed,
                            modifier = Modifier.weight(1f)
                        ) {
                            HabitatExpressiveButton(
                                onClick = onOpenSetupChecklist,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "integrations_open_checklist_button"
                            ) {
                                Text("Setup Checklist")
                            }
                        }
                        HighlightableSetting(
                            highlightKey = "synergy_overview_card",
                            activeHighlightKey = activeHighlightKey,
                            onHighlightConsumed = onHighlightConsumed,
                            modifier = Modifier.weight(1f)
                        ) {
                            HabitatExpressiveButton(
                                onClick = onOpenSynergyOverview,
                                outlined = true,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "open_synergy_overview_card"
                            ) {
                                Text("Synergy Map", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    TextButton(
                        onClick = onReopenSetupBanner,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Show \"Get Habitat Ready\" banner on Hub home", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        setupSnapshot.spokeSummaries.forEachIndexed { idx, spoke ->
                            val statusColor = spokeStatusColor(spoke.status)
                            HighlightableSetting(
                                highlightKey = "spoke_${spoke.id.name.lowercase()}",
                                activeHighlightKey = activeHighlightKey,
                                onHighlightConsumed = onHighlightConsumed
                            ) {
                                HabitatSegmentedCard(
                                    position = SegmentPosition.of(idx, setupSnapshot.spokeSummaries.size),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("spoke_row_${spoke.id.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                                SpokeStatusDot(color = statusColor)
                                                Text(spoke.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                            }
                                            Text(spoke.statusLabel, style = MaterialTheme.typography.labelSmall, color = statusColor)
                                        }
                                        Text(spoke.nextActionLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (spoke.status == SpokeLiveStatus.APP_MISSING && spoke.hasInstallLink) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val ok = ExternalAppLauncher.openInstallLink(context, spoke.id)
                                                        if (!ok) onShowMessage("No browser or store found for ${spoke.displayName}.")
                                                    },
                                                    border = tokens.borderStroke(colors.gold.copy(alpha = 0.65f)),
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = colors.gold, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Install", color = colors.gold)
                                                }
                                            }
                                            HabitatExpressiveButton(
                                                onClick = { onOpenWizard(spoke.id) },
                                                outlined = spoke.status == SpokeLiveStatus.READY,
                                                modifier = Modifier.weight(1.2f)
                                            ) {
                                                Text(if (spoke.status == SpokeLiveStatus.READY) "Manage Wizard" else "Setup Wizard")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HubCategoryId.RPG -> {
                item {
                    val journeyPinned = UiDestinationId.JOURNEY in uiConfig.navDestinations
                    HighlightableSetting("rpg_journey_pin", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Pin Journey Tab", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Keep 2D Dungeon Map & Bosses directly in your nav bar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                HabitatExpressiveToggle(
                                    checked = journeyPinned,
                                    onCheckedChange = { enable ->
                                        val nextNav = NavigationFilterResolver.toggleDestination(uiConfig.navDestinations, UiDestinationId.JOURNEY, enable)
                                        val nextStart = NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, nextNav)
                                        onUpdateUiConfig(uiConfig.copy(navDestinations = nextNav, startDestination = nextStart))
                                    },
                                    testTag = "rpg_journey_pin_toggle"
                                )
                            }
                        }
                    }
                }
                item {
                    HighlightableSetting("rpg_pixel_shortcut", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("RPG Pixel Accents", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Crisp 2D stepped sigils & chamfered cards.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                HabitatExpressiveToggle(
                                    checked = uiConfig.rpgPixelShapesEnabled,
                                    onCheckedChange = { onUpdateUiConfig(uiConfig.copy(rpgPixelShapesEnabled = it)) },
                                    testTag = "rpg_pixel_shortcut_toggle"
                                )
                            }
                        }
                    }
                }
                item {
                    HighlightableSetting("rpg_boss_themes", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Boss Theme Progress (${uiConfig.unlockedBossThemeIds.size}/2)", style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                                Text("Defeat real Weekly Bosses to unlock Obsidian Ember (1) and Linen Sage (2).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                                    val unlocked = slot.id in uiConfig.unlockedBossThemeIds
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(Color(slot.previewAccentHex))
                                        )
                                        Text(slot.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                        Text(if (unlocked) "UNLOCKED" else "LOCKED", style = MaterialTheme.typography.labelSmall, color = if (unlocked) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    HighlightableSetting("rpg_exam_reset", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Exam-Week Soft Reset", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "During heavy exam weeks, use the Soft Reset button on the active Weekly Boss inside Journey. Your progress, relics, boons, and unlocked themes are never punished or wiped.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HabitatExpressiveButton(
                            onClick = onOpenJourneyMap,
                            modifier = Modifier.weight(1f),
                            testTag = "rpg_open_map_button"
                        ) { Text("Open Map") }
                        HabitatExpressiveButton(
                            onClick = onOpenJourneySkillTree,
                            outlined = true,
                            modifier = Modifier.weight(1f),
                            testTag = "rpg_open_skills_button"
                        ) { Text("Skill Tree", color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }

            HubCategoryId.PRIVACY_AI -> {
                item {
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
                }
                item {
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
                }
                item {
                    HighlightableSetting("tier2_extensions", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        DeclarativeExtensionsCard(
                            banner = extensionBanner,
                            onImportManifestFile = onImportExtensionManifestFile,
                            onValidateManifestJson = onValidateExtensionManifestJson
                        )
                    }
                }
                item {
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
                }
                item {
                    HighlightableSetting("saf_ui_preset", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("UI Preset JSON", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                presetStatusBanner?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.positive)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HabitatExpressiveButton(
                                        onClick = onExportPresetJson,
                                        outlined = true,
                                        modifier = Modifier.weight(1f),
                                        testTag = "studio_export_preset_button"
                                    ) { Text("Export Preset", color = MaterialTheme.colorScheme.onSurface) }
                                    HabitatExpressiveButton(
                                        onClick = onImportPresetJson,
                                        outlined = true,
                                        modifier = Modifier.weight(1f),
                                        testTag = "studio_import_preset_button"
                                    ) { Text("Import Preset", color = MaterialTheme.colorScheme.onSurface) }
                                }
                            }
                        }
                    }
                }
                item {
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
                }
                item {
                    HighlightableSetting("encrypted_hbtenc_backup", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        EncryptedBackupCard(
                            statusBanner = encryptedBackupBanner,
                            onRequestExportEncrypted = onRequestExportEncryptedBackup,
                            onRequestImportEncrypted = onRequestImportEncryptedBackup
                        )
                    }
                }
                item {
                    HighlightableSetting("google_drive_appdata", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        DriveAppDataCard()
                    }
                }
                item {
                    HighlightableSetting("licenses_version", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("About & Licenses", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(HabitatInfo.APP_NAME, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("${HabitatInfo.PACKAGE_ID} • ${HabitatInfo.VERSION_LABEL}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
                                Text("AGPL-3.0-or-later • Room v5 • Zero Firebase/Analytics/Ads", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSavePresetDialog) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = colors.elevated,
            title = { Text("Save Custom Preset", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_preset_name_input")
                )
            },
            confirmButton = {
                HabitatExpressiveButton(
                    onClick = {
                        val clean = name.trim()
                        if (clean.isNotEmpty()) {
                            val id = "custom_${System.currentTimeMillis()}"
                            val saved = NamedUiPreset(id = id, name = clean, config = uiConfig.withoutNestedPresets().copy(activePresetId = id))
                            onUpdateUiConfig(
                                uiConfig.copy(
                                    activePresetId = id,
                                    customPresets = (listOf(saved) + uiConfig.customPresets).take(HabitatUiConfig.MAX_CUSTOM_PRESETS)
                                )
                            )
                            showSavePresetDialog = false
                        }
                    },
                    enabled = name.trim().isNotEmpty(),
                    testTag = "studio_confirm_save_preset"
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") } }
        )
    }
}
