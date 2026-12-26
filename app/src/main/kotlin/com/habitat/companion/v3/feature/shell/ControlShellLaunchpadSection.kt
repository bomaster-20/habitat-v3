package com.habitat.companion.v3.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HighlightableSetting
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.shell.ControlShellSection
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets

private data class LaunchpadTileSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: String,
    val badgeIsPositive: Boolean,
    val badgeIsAccent: Boolean = false,
    val onClick: () -> Unit
)

@Composable
internal fun ControlShellLaunchpadSection(
    uiConfig: HabitatUiConfig,
    enabledModules: Set<HabitatModuleId>,
    rpgEngineEnabled: Boolean,
    gamblingEnabled: Boolean,
    activeHighlightKey: String?,
    onHighlightConsumed: () -> Unit,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onEnableRpgEngine: () -> Unit,
    onOpenJourneyMap: () -> Unit,
    onOpenCombatArena: () -> Unit,
    onOpenSkillTree: () -> Unit,
    onOpenShopForge: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenSynergyDiscovery: () -> Unit,
    onOpenGambling: () -> Unit,
    onRequestEnableRpgAndOpen: (label: String, onConfirmed: () -> Unit) -> Unit,
    onRequestGamblingOptIn: () -> Unit,
    onRunSetup: () -> Unit,
    onReplayWalkthrough: () -> Unit,
    onJumpToSection: (ControlShellSection) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val activeModuleCount = enabledModules.size
    val totalModuleCount = HabitatModuleId.entries.size

    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)) {
        // Hero Live Status Strip
        HabitatSegmentedCard(
            position = SegmentPosition.SINGLE,
            containerColor = colors.gold.copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("launchpad_hero_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CONTROL SHELL V2",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.gold
                        )
                        Text(
                            text = "$activeModuleCount / $totalModuleCount modules active",
                            style = MaterialTheme.typography.titleLarge.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (rpgEngineEnabled) colors.positive.copy(alpha = 0.18f) else colors.elevated
                    ) {
                        Text(
                            text = if (rpgEngineEnabled) "RPG ON" else "RPG OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (rpgEngineEnabled) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusChip(
                        label = if (gamblingEnabled) "Fair Play: OPT-IN ON" else "Fair Play: OFF",
                        accent = if (gamblingEnabled) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusChip(
                        label = if (uiConfig.simpleMode) "Simple Mode" else "Expressive M3E",
                        accent = if (uiConfig.simpleMode) MaterialTheme.colorScheme.onSurfaceVariant else colors.gold
                    )
                    StatusChip(
                        label = "Tabs: ${uiConfig.navDestinations.size}",
                        accent = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitatExpressiveButton(
                        onClick = onRunSetup,
                        modifier = Modifier.weight(1f),
                        testTag = "launchpad_run_setup_button"
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Run Setup")
                    }
                    HabitatExpressiveButton(
                        onClick = onReplayWalkthrough,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "launchpad_replay_walkthrough_button"
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Walkthrough", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Primary 1-Tap Launchpad Tiles
        val tiles = listOf(
            LaunchpadTileSpec(
                id = "journey",
                title = "Journey",
                subtitle = "Dungeon map, weekly bosses & relics",
                icon = Icons.Rounded.Explore,
                badge = if (rpgEngineEnabled) "ON" else "OFF",
                badgeIsPositive = rpgEngineEnabled,
                onClick = {
                    if (rpgEngineEnabled) onOpenJourneyMap()
                    else onRequestEnableRpgAndOpen("Journey", onOpenJourneyMap)
                }
            ),
            LaunchpadTileSpec(
                id = "combat_arena",
                title = "Combat Arena",
                subtitle = "Active turn-based encounters",
                icon = Icons.Rounded.SportsMma,
                badge = if (rpgEngineEnabled) "ON" else "OFF",
                badgeIsPositive = rpgEngineEnabled,
                onClick = {
                    if (rpgEngineEnabled) onOpenCombatArena()
                    else onRequestEnableRpgAndOpen("Combat Arena", onOpenCombatArena)
                }
            ),
            LaunchpadTileSpec(
                id = "skill_tree",
                title = "Skill Tree",
                subtitle = "5-branch canonical progression DAG",
                icon = Icons.Rounded.AccountTree,
                badge = if (rpgEngineEnabled) "NEW" else "OFF",
                badgeIsPositive = rpgEngineEnabled,
                badgeIsAccent = rpgEngineEnabled,
                onClick = {
                    if (rpgEngineEnabled) onOpenSkillTree()
                    else onRequestEnableRpgAndOpen("Skill Tree", onOpenSkillTree)
                }
            ),
            LaunchpadTileSpec(
                id = "shop_forge",
                title = "Shop & Forge",
                subtitle = "Gold gear, shard upgrades & relics",
                icon = Icons.Rounded.Storefront,
                badge = if (rpgEngineEnabled) "ON" else "OFF",
                badgeIsPositive = rpgEngineEnabled,
                onClick = {
                    if (rpgEngineEnabled) onOpenShopForge()
                    else onRequestEnableRpgAndOpen("Shop & Forge", onOpenShopForge)
                }
            ),
            LaunchpadTileSpec(
                id = "wrapped",
                title = "Wrapped",
                subtitle = "Local weekly & yearly recap",
                icon = Icons.Rounded.AutoAwesome,
                badge = "ON",
                badgeIsPositive = true,
                onClick = onOpenWrapped
            ),
            LaunchpadTileSpec(
                id = "synergy",
                title = "Synergy Board",
                subtitle = "Active cross-module buffs & pairings",
                icon = Icons.Rounded.Hub,
                badge = "ON",
                badgeIsPositive = true,
                onClick = onOpenSynergyDiscovery
            ),
            LaunchpadTileSpec(
                id = "gambling",
                title = "Gambling Fair Play",
                subtitle = "Virtual RTP corner (multipliers OFF)",
                icon = Icons.Rounded.Casino,
                badge = if (gamblingEnabled) "ON" else "OPT-IN",
                badgeIsPositive = gamblingEnabled,
                badgeIsAccent = !gamblingEnabled,
                onClick = {
                    if (gamblingEnabled) onOpenGambling()
                    else onRequestGamblingOptIn()
                }
            ),
            LaunchpadTileSpec(
                id = "quick_create",
                title = "Quick Create",
                subtitle = "8 verified create & import flows",
                icon = Icons.Rounded.AddCircle,
                badge = "NEW",
                badgeIsPositive = false,
                badgeIsAccent = true,
                onClick = { onJumpToSection(ControlShellSection.TOURS_AND_CREATE) }
            )
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = if (maxWidth >= 560.dp) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp)) {
                tiles.chunked(cols).forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(tokens.itemGapDp)
                    ) {
                        rowTiles.forEach { tile ->
                            LaunchpadTileCard(
                                spec = tile,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (cols == 2 && rowTiles.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Carried-over RPG Settings (Journey pin, pixel accents, boss themes, exam reset note)
        Text(
            text = "RPG SHORTCUTS & SAFEGUARDS",
            style = MaterialTheme.typography.labelSmall,
            color = colors.gold,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
        )

        HighlightableSetting("rpg_journey_pin", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            val journeyPinned = UiDestinationId.JOURNEY in uiConfig.navDestinations
            HabitatSegmentedCard(position = SegmentPosition.FIRST, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pin Journey Tab", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = if (rpgEngineEnabled) "Keep Journey in your navigation bar." else "Pinning automatically enables RPG Engine.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HabitatExpressiveToggle(
                        checked = journeyPinned,
                        onCheckedChange = { enable ->
                            val outcome = NavigationFilterResolver.toggleDestinationWithModuleEffect(
                                uiConfig.navDestinations,
                                UiDestinationId.JOURNEY,
                                enable
                            )
                            if (outcome.enableRpgEngine) onEnableRpgEngine()
                            val nextStart = NavigationFilterResolver.resolveStartDestination(
                                uiConfig.startDestination,
                                outcome.updatedDestinations
                            )
                            onUpdateUiConfig(uiConfig.copy(navDestinations = outcome.updatedDestinations, startDestination = nextStart))
                        },
                        testTag = "rpg_journey_pin_toggle",
                        semanticsLabel = "Pin Journey tab in navigation bar"
                    )
                }
            }
        }

        HighlightableSetting("rpg_pixel_shortcut", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.MIDDLE, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        testTag = "rpg_pixel_shortcut_toggle",
                        semanticsLabel = "Toggle RPG pixel accents"
                    )
                }
            }
        }

        HighlightableSetting("rpg_boss_themes", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.MIDDLE, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = colors.gold, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Boss Theme Progress (${uiConfig.unlockedBossThemeIds.size}/2)",
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    HabitatBuiltInPresets.bossThemeSlots.forEach { slot ->
                        val unlocked = slot.id in uiConfig.unlockedBossThemeIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(slot.previewAccentHex))
                            )
                            Text(slot.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            Text(
                                text = if (unlocked) "UNLOCKED" else "LOCKED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (unlocked) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        HighlightableSetting("rpg_exam_reset", activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
            HabitatSegmentedCard(position = SegmentPosition.LAST, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Exam-Week Soft Reset", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "Use Soft Reset inside Journey during heavy exam weeks. Progress, relics, boons, and unlocked themes are never punished or wiped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LaunchpadTileCard(
    spec: LaunchpadTileSpec,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val interaction = remember { MutableInteractionSource() }
    val badgeColor = when {
        spec.badgeIsPositive -> colors.positive
        spec.badgeIsAccent -> colors.gold
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = modifier
            .expressivePressScale(interaction, pressedScale = 0.97f)
            .testTag("launchpad_tile_${spec.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp)
                .clickable(interactionSource = interaction, indication = null, onClick = spec.onClick)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.gold.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(spec.icon, contentDescription = null, tint = colors.gold, modifier = Modifier.size(20.dp))
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = spec.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(spec.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(spec.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
