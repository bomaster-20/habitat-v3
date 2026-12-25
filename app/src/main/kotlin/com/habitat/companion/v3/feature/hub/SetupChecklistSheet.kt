package com.habitat.companion.v3.feature.hub

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatBottomSheet
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.ui.SetupChecklistSnapshot
import com.habitat.companion.v3.core.domain.ui.SpokeLiveStatus
import com.habitat.companion.v3.integration.ExternalAppLauncher

/**
 * Unified "Get Habitat Ready" Setup Checklist sheet (Slice 5D).
 * Combines real persisted Core progress with all 7 optional spokes (live status dots,
 * 1-line next action, Install App redirect, and direct Setup Wizard launch).
 */
@Composable
fun SetupChecklistSheet(
    snapshot: SetupChecklistSnapshot,
    onDismiss: () -> Unit,
    onCoreAction: (String) -> Unit,
    onOpenWizard: (IntegrationId) -> Unit,
    onOpenSynergyOverview: () -> Unit,
    onInstallLinkFailed: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    HabitatBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.contentPaddingDp)
                .padding(bottom = 28.dp)
                .testTag("setup_checklist_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "HOW TO SET EVERYTHING UP",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.gold
                )
                Text(
                    text = "Get Habitat Ready",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Core ${snapshot.coreCompletedCount}/${snapshot.coreTotalCount} complete • " +
                        "${snapshot.readySpokeCount}/${snapshot.totalSpokeCount} optional spokes ready",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Core Checklist (real persisted state only — zero fake ticks)
            Text(
                text = "CORE SETUP",
                style = MaterialTheme.typography.labelSmall,
                color = colors.gold
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                snapshot.coreItems.forEachIndexed { idx, item ->
                    HabitatSegmentedCard(
                        position = SegmentPosition.of(idx, snapshot.coreItems.size),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_core_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (item.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (item.completed) "Completed" else "Pending",
                                tint = if (item.completed) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (item.completed) colors.positive else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!item.completed) {
                                OutlinedButton(
                                    onClick = { onCoreAction(item.id) },
                                    border = tokens.borderStroke(colors.gold.copy(alpha = 0.65f)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(item.targetActionLabel, style = MaterialTheme.typography.labelMedium, color = colors.gold)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)

            // Optional Spokes Setup
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "OPTIONAL SPOKES (${snapshot.activeSpokeCount}/${snapshot.totalSpokeCount} ON)",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = colors.gold
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSynergyOverview()
                    },
                    border = tokens.borderStroke(colors.border),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Synergy Map", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                snapshot.spokeSummaries.forEachIndexed { idx, spoke ->
                    val statusColor = spokeStatusColor(spoke.status)
                    HabitatSegmentedCard(
                        position = SegmentPosition.of(idx, snapshot.spokeSummaries.size),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_spoke_${spoke.id.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                    Text(
                                        text = spoke.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = spoke.statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                            Text(
                                text = spoke.nextActionLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Ties into: ${spoke.whatItTiesInto}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.gold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (spoke.status == SpokeLiveStatus.APP_MISSING && spoke.hasInstallLink) {
                                    OutlinedButton(
                                        onClick = {
                                            val ok = ExternalAppLauncher.openInstallLink(context, spoke.id)
                                            if (!ok) onInstallLinkFailed("No browser or store found for ${spoke.displayName}.")
                                        },
                                        border = tokens.borderStroke(colors.gold.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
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
                                    Text(
                                        when (spoke.status) {
                                            SpokeLiveStatus.READY -> "Manage"
                                            SpokeLiveStatus.NEEDS_PERMISSION -> "Finish Setup"
                                            SpokeLiveStatus.APP_MISSING -> "Setup Wizard"
                                            SpokeLiveStatus.OFF -> "Enable"
                                        }
                                    )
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
fun SpokeStatusDot(
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun spokeStatusColor(status: SpokeLiveStatus): Color {
    val colors = LocalHabitatColors.current
    return when (status) {
        SpokeLiveStatus.READY -> colors.positive
        SpokeLiveStatus.NEEDS_PERMISSION -> colors.gold
        SpokeLiveStatus.APP_MISSING -> colors.danger
        SpokeLiveStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
}
