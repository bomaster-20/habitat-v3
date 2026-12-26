package com.habitat.companion.v3.feature.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HighlightableSetting
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroCatalog
import com.habitat.companion.v3.core.domain.shell.HabitatModuleControlCatalog
import com.habitat.companion.v3.core.domain.shell.ModuleControlGroup
import com.habitat.companion.v3.core.domain.shell.QuickCreateActionCatalog
import com.habitat.companion.v3.core.domain.shell.QuickCreateActionId
import com.habitat.companion.v3.core.domain.ui.SetupChecklistSnapshot
import com.habitat.companion.v3.core.domain.ui.SpokeLiveStatus
import com.habitat.companion.v3.feature.hub.SpokeStatusDot
import com.habitat.companion.v3.feature.hub.spokeStatusColor
import com.habitat.companion.v3.integration.ExternalAppLauncher
import java.util.Locale

@Composable
internal fun ControlShellModulesSection(
    enabledModules: Set<HabitatModuleId>,
    gamblingEnabled: Boolean,
    setupSnapshot: SetupChecklistSnapshot,
    activeHighlightKey: String?,
    onHighlightConsumed: () -> Unit,
    onSetModuleEnabled: (HabitatModuleId, Boolean) -> Unit,
    onRequestGamblingOptIn: () -> Unit,
    onOpenWizard: (IntegrationId) -> Unit,
    onOpenSetupChecklist: () -> Unit,
    onOpenSynergyOverview: () -> Unit,
    onReopenSetupBanner: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HighlightableSetting("setup_checklist_card", activeHighlightKey, modifier = Modifier.weight(1f), onHighlightConsumed = onHighlightConsumed) {
                HabitatExpressiveButton(
                    onClick = onOpenSetupChecklist,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "integrations_open_checklist_button"
                ) { Text("Setup Checklist") }
            }
            HighlightableSetting("synergy_overview_card", activeHighlightKey, modifier = Modifier.weight(1f), onHighlightConsumed = onHighlightConsumed) {
                HabitatExpressiveButton(
                    onClick = onOpenSynergyOverview,
                    outlined = true,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "open_synergy_overview_card"
                ) { Text("Synergy Map", color = MaterialTheme.colorScheme.onSurface) }
            }
        }

        TextButton(
            onClick = onReopenSetupBanner,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text("Restore \"New Unified Shell\" upgrade banner", style = MaterialTheme.typography.labelMedium, color = colors.gold)
        }

        ModuleControlGroup.entries.forEach { group ->
            val modules = HabitatModuleControlCatalog.byGroup(group)
            Text(
                text = group.label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                color = colors.gold,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                modules.forEachIndexed { idx, spec ->
                    val isEnabled = if (spec.moduleId == HabitatModuleId.GAMBLING_STAKES) {
                        gamblingEnabled
                    } else {
                        spec.moduleId in enabledModules
                    }
                    val spokeSummary = spec.integrationId?.let { id ->
                        setupSnapshot.spokeSummaries.firstOrNull { it.id == id }
                    }
                    val highlightKey = spec.integrationId?.let { "spoke_${it.name.lowercase()}" }
                        ?: "module_${spec.moduleId.name.lowercase()}"

                    HighlightableSetting(highlightKey, activeHighlightKey, onHighlightConsumed = onHighlightConsumed) {
                        HabitatSegmentedCard(
                            position = SegmentPosition.of(idx, modules.size),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("control_module_row_${spec.moduleId.name.lowercase()}")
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
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (spokeSummary != null) {
                                            SpokeStatusDot(color = spokeStatusColor(spokeSummary.status))
                                        }
                                        Column {
                                            Text(spec.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                            Text(spec.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    HabitatExpressiveToggle(
                                        checked = isEnabled,
                                        onCheckedChange = { enable ->
                                            if (spec.moduleId == HabitatModuleId.GAMBLING_STAKES && enable) {
                                                onRequestGamblingOptIn()
                                            } else {
                                                onSetModuleEnabled(spec.moduleId, enable)
                                            }
                                        },
                                        testTag = "module_toggle_${spec.moduleId.name.lowercase()}",
                                        semanticsLabel = "Toggle ${spec.title}"
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val statusText = when {
                                        spokeSummary != null -> spokeSummary.statusLabel
                                        spec.requiresExplicitOptIn && !isEnabled -> "OPT-IN REQUIRED"
                                        isEnabled -> "ON"
                                        else -> "OFF"
                                    }
                                    val statusColor = when {
                                        spokeSummary != null -> spokeStatusColor(spokeSummary.status)
                                        isEnabled -> colors.positive
                                        spec.requiresExplicitOptIn -> colors.gold
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    BadgePill(statusText, statusColor)
                                    if (spec.requiresPermissions) {
                                        BadgePill("PERMISSION", MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    BadgePill(spec.deviceRoleHint.name.replace("_", " "), MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                spokeSummary?.let { summary ->
                                    Text(
                                        text = summary.nextActionLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (spec.integrationId != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (spokeSummary?.status == SpokeLiveStatus.APP_MISSING && spokeSummary.hasInstallLink) {
                                            OutlinedButton(
                                                onClick = {
                                                    val ok = ExternalAppLauncher.openInstallLink(context, spec.integrationId)
                                                    if (!ok) onShowMessage("No browser or store found for ${spec.title}.")
                                                },
                                                border = tokens.borderStroke(colors.gold.copy(alpha = 0.65f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = colors.gold, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Install", color = colors.gold)
                                            }
                                        }
                                        if (spec.hasStandaloneWizard) {
                                            HabitatExpressiveButton(
                                                onClick = { onOpenWizard(spec.integrationId) },
                                                outlined = spokeSummary?.status == SpokeLiveStatus.READY,
                                                modifier = Modifier.weight(1.2f),
                                                testTag = "module_wizard_${spec.moduleId.name.lowercase()}"
                                            ) {
                                                Text(if (spokeSummary?.status == SpokeLiveStatus.READY) "Manage Wizard" else "Setup Wizard")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ControlShellToursAndCreateSection(
    enabledModules: Set<HabitatModuleId>,
    onRunSetup: () -> Unit,
    onReplayWalkthrough: () -> Unit,
    onQuickCreate: (QuickCreateActionId) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var expandedIntroId by remember { mutableStateOf<HabitatModuleId?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)) {
        // Onboarding Replay Card
        HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Setup & Walkthrough", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Re-run module setup or tour Habitat anytime without wiping saved data or settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitatExpressiveButton(
                        onClick = onRunSetup,
                        modifier = Modifier.weight(1f),
                        testTag = "tours_run_setup_button"
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Full Setup")
                    }
                    HabitatExpressiveButton(
                        onClick = onReplayWalkthrough,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                        testTag = "tours_replay_walkthrough_button"
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Walkthrough", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // Verified Quick Create Actions (8 backend-backed actions ONLY)
        Text(
            text = "VERIFIED QUICK CREATE (${QuickCreateActionCatalog.all.size})",
            style = MaterialTheme.typography.labelSmall,
            color = colors.gold,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            QuickCreateActionCatalog.all.forEachIndexed { idx, action ->
                val required = action.requiredModule
                val ready = required == null || required in enabledModules
                HabitatSegmentedCard(
                    position = SegmentPosition.of(idx, QuickCreateActionCatalog.all.size),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_create_${action.id.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clickable { onQuickCreate(action.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = if (ready) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(action.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(action.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BadgePill(
                            text = if (ready) "READY" else "ENABLE ${required?.name?.replace("_", " ")}",
                            color = if (ready) colors.positive else colors.gold
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(
                text = "Habit, Routine, Quest, and manual Workout creation do not have Room/coordinator backends yet and are intentionally not stubbed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Full IntegrationIntroCatalog Browser (all 11 modules)
        Text(
            text = "MODULE INTRO GUIDE (${IntegrationIntroCatalog.all.size})",
            style = MaterialTheme.typography.labelSmall,
            color = colors.gold,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            IntegrationIntroCatalog.all.forEachIndexed { idx, intro ->
                val expanded = expandedIntroId == intro.moduleId
                HabitatSegmentedCard(
                    position = SegmentPosition.of(idx, IntegrationIntroCatalog.all.size),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intro_guide_${intro.moduleId.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedIntroId = if (expanded) null else intro.moduleId }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(intro.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(intro.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (expanded) "Collapse ${intro.title}" else "Expand ${intro.title}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(intro.whatItDoes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Privacy: ${intro.howItActsAndPrivacy}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                intro.whatItAddsToHabitat.forEach { bullet ->
                                    Text("• $bullet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    BadgePill(intro.deviceRoleHint.name.replace("_", " "), colors.gold)
                                    if (intro.requiresPermissions) {
                                        BadgePill("REQUIRES PERMISSION", MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        BadgePill("NO RUNTIME PERMISSION", colors.positive)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgePill(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
