package com.habitat.companion.v3.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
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
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.BorderStyle
import com.habitat.companion.v3.core.domain.ui.FontMood
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine
import com.habitat.companion.v3.feature.studio.HexColorEditorRow
import com.habitat.companion.v3.feature.studio.NavigationBuilderSectionContent
import com.habitat.companion.v3.feature.studio.StudioPlaygroundContent
import com.habitat.companion.v3.feature.studio.WcagContrastBadge
import java.util.Locale

@Composable
internal fun ControlShellAppearanceSection(
    uiConfig: HabitatUiConfig,
    systemDark: Boolean,
    enabledSpokes: Set<IntegrationId>,
    rpgEngineEnabled: Boolean,
    activeHighlightKey: String?,
    onHighlightConsumed: () -> Unit,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onEnableRpgEngine: () -> Unit,
    onOpenSavePresetDialog: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var previousConfigForUndo by remember { mutableStateOf<HabitatUiConfig?>(null) }
    var rerollSeed by rememberSaveable { mutableLongStateOf(20270101L) }

    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)) {
        // Live Mini Preview Card
        HabitatSegmentedCard(
            position = SegmentPosition.SINGLE,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("appearance_live_preview_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LIVE PREVIEW", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                    TextButton(
                        onClick = {
                            val d = HabitatUiConfig()
                            onUpdateUiConfig(
                                uiConfig.copy(
                                    simpleMode = d.simpleMode,
                                    paletteMode = d.paletteMode,
                                    backgroundStyle = d.backgroundStyle,
                                    vibrancy = d.vibrancy,
                                    stippleOpacity = d.stippleOpacity,
                                    gradientSpeed = d.gradientSpeed,
                                    accentHex = d.accentHex,
                                    secondaryHex = d.secondaryHex,
                                    backgroundHex = d.backgroundHex,
                                    surfaceHex = d.surfaceHex,
                                    activePresetId = d.activePresetId,
                                    borderStyle = d.borderStyle,
                                    borderWidthDp = d.borderWidthDp,
                                    cardCornerRadiusDp = d.cardCornerRadiusDp,
                                    segmentedListEnabled = d.segmentedListEnabled,
                                    rpgPixelShapesEnabled = d.rpgPixelShapesEnabled,
                                    contentPaddingDp = d.contentPaddingDp,
                                    itemGapDp = d.itemGapDp,
                                    maxContentWidthDp = d.maxContentWidthDp,
                                    tabletColumns = d.tabletColumns,
                                    fontMood = d.fontMood,
                                    fontScale = d.fontScale,
                                    motionScale = d.motionScale,
                                    buttonExpressiveness = d.buttonExpressiveness,
                                    hapticsEnabled = d.hapticsEnabled,
                                    navChromeStyle = d.navChromeStyle,
                                    navLabelMode = d.navLabelMode,
                                    navDestinations = d.navDestinations,
                                    startDestination = d.startDestination
                                ).sanitized()
                            )
                            onShowMessage("Reset style, motion, and nav controls")
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = colors.gold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset Style", color = colors.gold)
                    }
                }
                Surface(
                    shape = tokens.cardShape(),
                    color = colors.elevated,
                    border = tokens.borderStroke(colors.border, colors.gold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.gold)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${uiConfig.cardCornerRadiusDp.toInt()} dp • ${uiConfig.fontMood.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = String.format(
                                    Locale.ROOT,
                                    "%.1fx motion • Max %d dp • %s",
                                    uiConfig.motionScale,
                                    uiConfig.maxContentWidthDp.toInt(),
                                    if (uiConfig.simpleMode) "Calm Flat" else "Expressive"
                                ),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Simple Mode & Theme Reroll
        HighlightableSetting("simple_mode", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiConfig.simpleMode) "Simple Mode (Calm Flat)" else "Simple Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text("Flattens springs & chrome without overwriting saved sliders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HabitatExpressiveToggle(
                        checked = uiConfig.simpleMode,
                        onCheckedChange = { onUpdateUiConfig(uiConfig.copy(simpleMode = it)) },
                        testTag = "studio_simple_mode_toggle",
                        semanticsLabel = "Toggle Simple Mode"
                    )
                }
            }
        }

        HighlightableSetting("theme_reroll", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme Reroll", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Generates a seeded palette guaranteed >= 4.5:1 WCAG AA contrast.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = colors.gold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", color = colors.gold)
                            }
                        }
                    }
                }
            }
        }

        // Presets + Boss Themes
        HighlightableSetting("built_in_presets", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Presets", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        TextButton(onClick = onOpenSavePresetDialog, modifier = Modifier.heightIn(min = 48.dp).testTag("studio_save_preset_button")) {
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
                                    border = tokens.borderStroke(colors.border, if (isActive) colors.gold else colors.border),
                                    modifier = Modifier.weight(1f).heightIn(min = 64.dp).testTag("studio_preset_${preset.id}")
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
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(saved.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text("Apply", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                                }
                            }
                        }
                    }
                }
            }
        }

        HighlightableSetting("boss_theme_slots", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Boss Theme Unlocks (${uiConfig.unlockedBossThemeIds.size}/2)", style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                        val unlocked = slot.id in uiConfig.unlockedBossThemeIds
                        Surface(
                            onClick = {
                                if (unlocked) onUpdateUiConfig(uiConfig.copy(paletteMode = ThemePaletteMode.BOSS_UNLOCKED, activePresetId = slot.id))
                            },
                            enabled = unlocked,
                            shape = tokens.cardShape(12.dp),
                            color = colors.elevated.copy(alpha = if (unlocked) 1f else 0.65f),
                            modifier = Modifier.fillMaxWidth().testTag("studio_boss_theme_${slot.id}")
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(slot.previewAccentHex)).border(2.dp, Color(slot.previewBackgroundHex), CircleShape))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(slot.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(if (unlocked) "Unlocked — tap to equip" else slot.unlockHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!unlocked) Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Palette, Hex, Background Sliders
        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HighlightableSetting("palette_mode", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                    HabitatExpressiveDropdown(
                        label = "Palette mode",
                        options = listOf(ThemePaletteMode.SYSTEM, ThemePaletteMode.AMOLED_DARK, ThemePaletteMode.WARM_PAPER, ThemePaletteMode.DYNAMIC_WALLPAPER, ThemePaletteMode.CUSTOM_DIY),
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

        // Layout, Typography, Shape
        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HighlightableSetting("border_style_width", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HabitatExpressiveDropdown(
                            label = "Border style",
                            options = BorderStyle.entries,
                            selected = uiConfig.borderStyle,
                            optionLabel = { when (it) { BorderStyle.NONE -> "None"; BorderStyle.HAIRLINE -> "Hairline"; BorderStyle.ACCENT -> "Accent" } },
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
                        HabitatExpressiveToggle(uiConfig.segmentedListEnabled, { onUpdateUiConfig(uiConfig.copy(segmentedListEnabled = it)) }, testTag = "studio_segmented_toggle", semanticsLabel = "Toggle segmented lists")
                    }
                }
                HighlightableSetting("rpg_pixel_shapes", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Pixelated RPG shapes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        HabitatExpressiveToggle(uiConfig.rpgPixelShapesEnabled, { onUpdateUiConfig(uiConfig.copy(rpgPixelShapesEnabled = it)) }, testTag = "studio_rpg_shapes_toggle", semanticsLabel = "Toggle pixelated RPG shapes")
                    }
                }
                HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                HighlightableSetting("spacing_grid", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HabitatExpressiveSlider("Content padding", uiConfig.contentPaddingDp, 8f..24f, { onUpdateUiConfig(uiConfig.copy(contentPaddingDp = it)) }, "${uiConfig.contentPaddingDp.toInt()} dp")
                        HabitatExpressiveSlider("Item gap", uiConfig.itemGapDp, 4f..18f, { onUpdateUiConfig(uiConfig.copy(itemGapDp = it)) }, "${uiConfig.itemGapDp.toInt()} dp")
                        HabitatExpressiveSlider("Max content width", uiConfig.maxContentWidthDp, 480f..1200f, { onUpdateUiConfig(uiConfig.copy(maxContentWidthDp = it)) }, "${uiConfig.maxContentWidthDp.toInt()} dp", testTag = "studio_max_width_slider")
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

        // Motion + Physics Playground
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
                        HabitatExpressiveToggle(uiConfig.hapticsEnabled, { onUpdateUiConfig(uiConfig.copy(hapticsEnabled = it)) }, testTag = "studio_haptics_toggle", semanticsLabel = "Toggle tactile haptics")
                    }
                }
                HighlightableSetting("physics_playground", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                    StudioPlaygroundContent()
                }
            }
        }

        // Navigation Builder (with rpgEngineEnabled & automatic module sync)
        HighlightableSetting("nav_tab_builder", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Navigation Builder", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    NavigationBuilderSectionContent(
                        uiConfig = uiConfig,
                        enabledSpokes = enabledSpokes,
                        onUpdateConfig = onUpdateUiConfig,
                        rpgEngineEnabled = rpgEngineEnabled,
                        onEnableRpgEngine = onEnableRpgEngine
                    )
                }
            }
        }
    }
}
