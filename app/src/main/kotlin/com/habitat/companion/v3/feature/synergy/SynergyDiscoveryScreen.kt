package com.habitat.companion.v3.feature.synergy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.habitat.companion.v3.core.design.components.HabitatResponsiveCardGrid
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergySnapshot
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.synergy.SynergyBoardMapper

/**
 * Wave 12C/12H Read-Only Synergy Discovery & 7-Card Infographic Screen.
 * Scales cleanly across `1` (`COMPACT`), `2` (`MEDIUM`), and `3` (`EXPANDED`) columns while
 * preserving `LIVE_HOOK_NOTICE`, `PENDING_CONSUMER_MASTERY_NOTICE`, manual-proof, and advisory
 * disclaimers without clipping at `1.3x–1.5x` font scales.
 */
@Composable
fun SynergyDiscoveryScreen(
    snapshot: SynergySnapshot,
    onRefreshNow: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    liveHooksWired: Boolean = false
) {
    BackHandler(onBack = onBack)

    val board = remember(snapshot, liveHooksWired) {
        SynergyBoardMapper.buildBoardState(snapshot, liveHooksWired = liveHooksWired)
    }
    val progressFrac = if (board.totalCount > 0) {
        (board.discoveredCount.toFloat() / board.totalCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("synergy_discovery_screen"),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("synergy_discovery_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("CROSS-MODULE GLUE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Synergy Discovery", style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onRefreshNow, modifier = Modifier.testTag("synergy_discovery_refresh_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Evaluate synergies")
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val cardColumns = HabitatWindowLayoutSpec.resolveGridColumns(
                    widthDp = maxWidth.value.toInt(),
                    minCardWidthDp = 280,
                    maxColumns = 3
                )
                val advisoryColumns = HabitatWindowLayoutSpec.resolveGridColumns(
                    widthDp = maxWidth.value.toInt(),
                    minCardWidthDp = 320,
                    maxColumns = 2
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(HabitatSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                ) {
                    item(key = "synergy_progress") {
                        HabitatSectionCard(
                            accentStripColor = MaterialTheme.colorScheme.primary,
                            testTag = "synergy_progress_card"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Discovery Progress", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = board.progressLabel,
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progressFrac },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = board.unwiredBuffNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (board.advisories.isNotEmpty()) {
                        item(key = "synergy_advisories_grid") {
                            HabitatResponsiveCardGrid(
                                items = board.advisories,
                                columns = advisoryColumns
                            ) { advisory, cardMod ->
                                HabitatSectionCard(
                                    modifier = cardMod,
                                    accentStripColor = MaterialTheme.colorScheme.secondary,
                                    testTag = "synergy_advisory_${advisory.id}"
                                ) {
                                    Text(advisory.badgeLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    Text(advisory.title, style = MaterialTheme.typography.titleSmall)
                                    Text(advisory.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    item(key = "synergy_cards_grid") {
                        HabitatResponsiveCardGrid(
                            items = board.cards,
                            columns = cardColumns
                        ) { card, cardMod ->
                            val statusColor = when (card.status) {
                                SynergyRuntimeStatus.ACTIVE -> MaterialTheme.colorScheme.primary
                                SynergyRuntimeStatus.STANDBY -> MaterialTheme.colorScheme.secondary
                                SynergyRuntimeStatus.COOLDOWN -> MaterialTheme.colorScheme.tertiary
                                SynergyRuntimeStatus.MODULE_DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            HabitatSectionCard(
                                modifier = cardMod,
                                accentStripColor = statusColor,
                                testTag = "synergy_card_${card.synergyId.name.lowercase()}"
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = card.statusLabel.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (card.isDiscovered) "${card.activationCount} triggers" else "Undiscovered",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(card.title, style = MaterialTheme.typography.titleMedium)
                                Text(card.metricLine, style = MaterialTheme.typography.labelLarge.tabular(), color = statusColor)
                                Text(card.explanationLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!card.isDiscovered) {
                                    Text(
                                        text = "Hint: ${card.discoveryHint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
