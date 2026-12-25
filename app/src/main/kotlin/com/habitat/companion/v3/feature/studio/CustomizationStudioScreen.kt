package com.habitat.companion.v3.feature.studio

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatExpressiveSlider
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.resolveIsDark
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.BorderStyle
import com.habitat.companion.v3.core.domain.ui.FontMood
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine
import java.util.Locale

@Composable
fun CustomizationStudioScreen(
    uiConfig: HabitatUiConfig,
    enabledSpokes: Set<IntegrationId>,
    systemDark: Boolean,
    presetStatusBanner: String?,
    onUpdateConfig: (HabitatUiConfig) -> Unit,
    onExportPresetJson: () -> Unit,
    onImportPresetJson: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    var expandedSection by rememberSaveable { mutableStateOf(0) }
    var previousConfigForUndo by remember { mutableStateOf<HabitatUiConfig?>(null) }
    var rerollSeed by rememberSaveable { mutableLongStateOf(20270101L) }
    var showSavePresetDialog by rememberSaveable { mutableStateOf(false) }

    val applyPreset: (HabitatUiConfig) -> Unit = { preset ->
        previousConfigForUndo = uiConfig
        // Preserve user's unlocked boss themes, custom presets, and configured nav destinations
        onUpdateConfig(
            preset.copy(
                customPresets = uiConfig.customPresets,
                unlockedBossThemeIds = uiConfig.unlockedBossThemeIds,
                navDestinations = uiConfig.navDestinations,
                startDestination = uiConfig.startDestination
            ).sanitized()
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("customization_studio_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp)
    ) {
        // Header with Back button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("studio_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SLICE 5A • M3E STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Quick Simple Mode <-> M3E Cranked switch bar
        item {
            HabitatSegmentedCard(
                position = SegmentPosition.SINGLE,
                containerColor = if (uiConfig.simpleMode) colors.elevated else colors.gold.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (uiConfig.simpleMode) "Simple Mode (Calm Flat)" else "M3E Cranked to 11",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (uiConfig.simpleMode) {
                                "Flattens springs & chrome without overwriting your saved sliders."
                            } else {
                                "Full kinematic springs, floating pill, and segmented card morphing."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    HabitatExpressiveToggle(
                        checked = uiConfig.simpleMode,
                        onCheckedChange = { onUpdateConfig(uiConfig.copy(simpleMode = it)) },
                        testTag = "studio_simple_mode_toggle"
                    )
                }
            }
        }

        presetStatusBanner?.let { msg ->
            item {
                Surface(
                    shape = tokens.cardShape(12.dp),
                    color = colors.positive.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("studio_preset_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.positive, modifier = Modifier.size(18.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Section 1: Mode & Theme Tools
        item {
            StudioAccordionSection(
                title = "Mode & Theme Tools",
                subtitle = "Built-in presets, Theme Reroll, Boss slots, SAF JSON",
                expanded = expandedSection == 0,
                onToggle = { expandedSection = if (expandedSection == 0) -1 else 0 },
                position = SegmentPosition.FIRST,
                testTag = "studio_section_presets"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitatExpressiveButton(
                        onClick = {
                            previousConfigForUndo = uiConfig
                            rerollSeed = (rerollSeed * 6364136223846793005L) + 1442695040888963407L
                            val pal = ThemeRerollEngine.reroll(
                                seed = rerollSeed,
                                preferDark = uiConfig.resolveIsDark(systemDark),
                                amoledBackground = uiConfig.paletteMode == ThemePaletteMode.AMOLED_DARK
                            )
                            onUpdateConfig(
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
                        Text("Reroll Theme", style = MaterialTheme.typography.labelLarge)
                    }
                    if (previousConfigForUndo != null) {
                        HabitatExpressiveButton(
                            onClick = {
                                previousConfigForUndo?.let(onUpdateConfig)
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

                Text("Built-In Presets", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                HabitatBuiltInPresets.all.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val isActive = uiConfig.activePresetId == preset.id
                            Surface(
                                onClick = { applyPreset(preset.config) },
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
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isActive) colors.gold else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiConfig.customPresets.isNotEmpty()) {
                    Text("Saved Custom Presets", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                    uiConfig.customPresets.forEach { saved ->
                        Surface(
                            onClick = { applyPreset(saved.config.copy(activePresetId = saved.id)) },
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

                Text("Boss Themes (Slice 5C Rewards)", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                    val unlocked = slot.id in uiConfig.unlockedBossThemeIds
                    Surface(
                        onClick = {
                            if (unlocked) {
                                onUpdateConfig(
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitatExpressiveButton(
                        onClick = { showSavePresetDialog = true },
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "studio_save_preset_button"
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.gold)
                        Spacer(Modifier.width(4.dp))
                        Text("Save", color = MaterialTheme.colorScheme.onSurface)
                    }
                    HabitatExpressiveButton(
                        onClick = onExportPresetJson,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "studio_export_preset_button"
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.gold)
                        Spacer(Modifier.width(4.dp))
                        Text("Export", color = MaterialTheme.colorScheme.onSurface)
                    }
                    HabitatExpressiveButton(
                        onClick = onImportPresetJson,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "studio_import_preset_button"
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.gold)
                        Spacer(Modifier.width(4.dp))
                        Text("Import", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Section 2: DIY Theme Maker
        item {
            StudioAccordionSection(
                title = "DIY Theme Maker",
                subtitle = "Palette mode, #RRGGBB hex, WCAG check, background",
                expanded = expandedSection == 1,
                onToggle = { expandedSection = if (expandedSection == 1) -1 else 1 },
                position = SegmentPosition.MIDDLE,
                testTag = "studio_section_diy"
            ) {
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
                    onSelected = { onUpdateConfig(uiConfig.copy(paletteMode = it)) },
                    testTag = "studio_palette_dropdown"
                )

                WcagContrastBadge(
                    backgroundHex = uiConfig.backgroundHex,
                    surfaceHex = uiConfig.surfaceHex,
                    accentHex = uiConfig.accentHex
                )

                HexColorEditorRow("Accent Hex", uiConfig.accentHex, { onUpdateConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, accentHex = it)) }, "studio_hex_accent")
                HexColorEditorRow("Secondary Hex", uiConfig.secondaryHex, { onUpdateConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, secondaryHex = it)) }, "studio_hex_secondary")
                HexColorEditorRow("Background Hex", uiConfig.backgroundHex, { onUpdateConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, backgroundHex = it)) }, "studio_hex_bg")
                HexColorEditorRow("Surface Hex", uiConfig.surfaceHex, { onUpdateConfig(uiConfig.copy(paletteMode = ThemePaletteMode.CUSTOM_DIY, surfaceHex = it)) }, "studio_hex_surface")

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
                    onSelected = { onUpdateConfig(uiConfig.copy(backgroundStyle = it)) },
                    testTag = "studio_bg_style_dropdown"
                )

                HabitatExpressiveSlider("Vibrancy", uiConfig.vibrancy, 0.2f..1.4f, { onUpdateConfig(uiConfig.copy(vibrancy = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.vibrancy))
                HabitatExpressiveSlider("Stipple opacity", uiConfig.stippleOpacity, 0f..1f, { onUpdateConfig(uiConfig.copy(stippleOpacity = it)) }, "${(uiConfig.stippleOpacity * 100).toInt()}%")
                HabitatExpressiveSlider("Gradient speed", uiConfig.gradientSpeed, 0f..2f, { onUpdateConfig(uiConfig.copy(gradientSpeed = it)) }, String.format(Locale.ROOT, "%.1fx", uiConfig.gradientSpeed))
            }
        }

        // Section 3: Geometry, Shapes & Type
        item {
            StudioAccordionSection(
                title = "Geometry, Shapes & Type",
                subtitle = "Borders, corners, RPG pixel shapes, font mood",
                expanded = expandedSection == 2,
                onToggle = { expandedSection = if (expandedSection == 2) -1 else 2 },
                position = SegmentPosition.MIDDLE,
                testTag = "studio_section_geometry"
            ) {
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
                    onSelected = { onUpdateConfig(uiConfig.copy(borderStyle = it)) },
                    testTag = "studio_border_dropdown"
                )
                HabitatExpressiveSlider("Border width", uiConfig.borderWidthDp, 0f..3f, { onUpdateConfig(uiConfig.copy(borderWidthDp = it)) }, String.format(Locale.ROOT, "%.1f dp", uiConfig.borderWidthDp))
                HabitatExpressiveSlider("Corner radius", uiConfig.cardCornerRadiusDp, 0f..28f, { onUpdateConfig(uiConfig.copy(cardCornerRadiusDp = it)) }, "${uiConfig.cardCornerRadiusDp.toInt()} dp")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Animated segmented lists", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    HabitatExpressiveToggle(uiConfig.segmentedListEnabled, { onUpdateConfig(uiConfig.copy(segmentedListEnabled = it)) }, testTag = "studio_segmented_toggle")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pixelated RPG shapes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    HabitatExpressiveToggle(uiConfig.rpgPixelShapesEnabled, { onUpdateConfig(uiConfig.copy(rpgPixelShapesEnabled = it)) }, testTag = "studio_rpg_shapes_toggle")
                }
                HabitatExpressiveSlider("Content padding", uiConfig.contentPaddingDp, 8f..24f, { onUpdateConfig(uiConfig.copy(contentPaddingDp = it)) }, "${uiConfig.contentPaddingDp.toInt()} dp")
                HabitatExpressiveSlider("Item gap", uiConfig.itemGapDp, 4f..18f, { onUpdateConfig(uiConfig.copy(itemGapDp = it)) }, "${uiConfig.itemGapDp.toInt()} dp")
                HabitatExpressiveSlider("Max content width", uiConfig.maxContentWidthDp, 480f..1200f, { onUpdateConfig(uiConfig.copy(maxContentWidthDp = it)) }, "${uiConfig.maxContentWidthDp.toInt()} dp")
                HabitatExpressiveSlider("Honor Pad columns", uiConfig.tabletColumns.toFloat(), 1f..3f, { onUpdateConfig(uiConfig.copy(tabletColumns = it.toInt().coerceIn(1, 3))) }, "${uiConfig.tabletColumns} col", steps = 1)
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
                    onSelected = { onUpdateConfig(uiConfig.copy(fontMood = it)) },
                    testTag = "studio_font_mood_dropdown"
                )
                HabitatExpressiveSlider("Font scale", uiConfig.fontScale, 0.85f..1.25f, { onUpdateConfig(uiConfig.copy(fontScale = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.fontScale))
            }
        }

        // Section 4: Kinematic Physics & Playground
        item {
            StudioAccordionSection(
                title = "Kinematic Physics & Playground",
                subtitle = "Motion scale, button bounce, haptics, live sandbox",
                expanded = expandedSection == 3,
                onToggle = { expandedSection = if (expandedSection == 3) -1 else 3 },
                position = SegmentPosition.MIDDLE,
                testTag = "studio_section_physics"
            ) {
                HabitatExpressiveSlider("Motion scale", uiConfig.motionScale, 0f..1.5f, { onUpdateConfig(uiConfig.copy(motionScale = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.motionScale), testTag = "studio_motion_slider")
                HabitatExpressiveSlider("Button expressiveness", uiConfig.buttonExpressiveness, 0f..1.5f, { onUpdateConfig(uiConfig.copy(buttonExpressiveness = it)) }, String.format(Locale.ROOT, "%.2fx", uiConfig.buttonExpressiveness), testTag = "studio_expressiveness_slider")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tactile haptics", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    HabitatExpressiveToggle(uiConfig.hapticsEnabled, { onUpdateConfig(uiConfig.copy(hapticsEnabled = it)) }, testTag = "studio_haptics_toggle")
                }
                StudioPlaygroundContent()
            }
        }

        // Section 5: Navigation Builder (Module-Filtered)
        item {
            StudioAccordionSection(
                title = "Navigation Builder",
                subtitle = "Chrome style, label mode, reorder & module filter",
                expanded = expandedSection == 4,
                onToggle = { expandedSection = if (expandedSection == 4) -1 else 4 },
                position = SegmentPosition.LAST,
                testTag = "studio_section_nav"
            ) {
                NavigationBuilderSectionContent(
                    uiConfig = uiConfig,
                    enabledSpokes = enabledSpokes,
                    onUpdateConfig = onUpdateConfig
                )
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
                            onUpdateConfig(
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
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }
}
