package com.habitat.companion.v3.feature.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.integration.ExternalAppLinks
import com.habitat.companion.v3.core.domain.integration.SpokeSynergyGraph
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.integration.ExternalAppLauncher

/**
 * Dedicated "How Everything Ties Together" Synergy Overview screen (Slice 5B).
 * Displays all 7 spokes, their role categories, connection flow, active status,
 * Install App links when missing, and one-tap Setup Wizard launchers.
 */
@Composable
fun SynergyOverviewScreen(
    enabledSpokes: Set<IntegrationId>,
    onOpenWizard: (IntegrationId) -> Unit,
    onInstallLinkFailed: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val nodes = remember { SpokeSynergyGraph.allNodes }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("synergy_overview_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 2.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("synergy_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Hub",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SYNERGY MAP",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                    Text(
                        text = "How Everything Ties Together",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Core flow summary card
        item {
            HabitatSegmentedCard(
                position = SegmentPosition.SINGLE,
                containerColor = colors.gold.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${enabledSpokes.size} / ${nodes.size} spokes active",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = colors.gold
                    )
                    Text(
                        text = "Focus → Boss Damage  •  Study & Workouts → Heatmap & PR Crits  •  Tasks + Calendar → Today Timeline  •  Finance → Local EGP Ledger",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        itemsIndexed(nodes, key = { _, n -> n.spokeId.name }) { index, node ->
            val descriptor = IntegrationRegistry.descriptorFor(node.spokeId)
            val isEnabled = node.spokeId in enabledSpokes
            val installLink = ExternalAppLinks.forSpoke(node.spokeId)
            val installed = remember(node.spokeId) { ExternalAppLauncher.isInstalled(context, node.spokeId) }

            HabitatSegmentedCard(
                position = SegmentPosition.of(index, nodes.size),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("synergy_node_${node.spokeId.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = descriptor.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (descriptor.isImmutableLock) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Immutable lock",
                                    tint = colors.gold,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isEnabled) colors.positive.copy(alpha = 0.16f) else colors.elevated)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isEnabled) "ACTIVE" else "OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isEnabled) colors.positive else colors.gold
                            )
                        }
                    }

                    Text(
                        text = "${node.roleCategory.uppercase()} → ${node.feedsInto}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                    Text(
                        text = node.loopBenefit,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val peerNames = node.suggestedPeers.joinToString(", ") {
                        IntegrationRegistry.descriptorFor(it).displayName
                    }
                    Text(
                        text = "Pairs with: $peerNames",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (installLink != null && !installed) {
                            OutlinedButton(
                                onClick = {
                                    val ok = ExternalAppLauncher.openInstallLink(context, node.spokeId)
                                    if (!ok) onInstallLinkFailed("No browser or store found for ${installLink.appName}.")
                                },
                                border = BorderStroke(tokens.borderWidthDp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("synergy_install_${node.spokeId.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = colors.gold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Install", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        HabitatExpressiveButton(
                            onClick = { onOpenWizard(node.spokeId) },
                            outlined = isEnabled,
                            testTag = "synergy_wizard_${node.spokeId.name.lowercase()}",
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(if (isEnabled) "Manage Wizard" else "Setup Wizard")
                        }
                    }
                }
            }
        }
    }
}
