package com.habitat.companion.v3.feature.hub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatBottomSheet
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.integration.ExternalAppLinks
import com.habitat.companion.v3.core.domain.integration.SpokeSetupWizardRegistry
import com.habitat.companion.v3.core.domain.integration.SpokeSynergyGraph
import com.habitat.companion.v3.core.domain.integration.WizardStepAction
import com.habitat.companion.v3.core.domain.model.IntegrationDescriptor
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.integration.ExternalAppLauncher

/**
 * Kinematic step-by-step Setup Wizard tailored to each of the 7 Tier-1 spokes (Slice 5B).
 * Includes verified HTTPS Install App redirects, app/OS setting guidance, activation-time
 * permission/SAF triggers, and live status verification.
 */
@Composable
fun SpokeSetupWizardSheet(
    descriptor: IntegrationDescriptor,
    isEnabled: Boolean,
    isExternalAppInstalled: Boolean,
    onDismiss: () -> Unit,
    onActivateSpoke: () -> Unit,
    onDeactivateSpoke: () -> Unit,
    onGrantOrPick: () -> Unit,
    onRefreshStatus: () -> Unit,
    onOpenInstallFailed: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val steps = remember(descriptor.id) { SpokeSetupWizardRegistry.stepsFor(descriptor.id) }
    val installLink = remember(descriptor.id) { ExternalAppLinks.forSpoke(descriptor.id) }
    var stepIndex by rememberSaveable(descriptor.id) {
        mutableIntStateOf(if (isEnabled && isExternalAppInstalled) steps.lastIndex else 0)
    }
    val currentStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    HabitatBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.contentPaddingDp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${descriptor.displayName} Setup Wizard",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Step ${currentStep.number} of ${steps.size} • ${
                            if (isEnabled) "ACTIVE" else "OFF"
                        }",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (isEnabled) colors.positive else colors.gold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (descriptor.isImmutableLock) colors.gold.copy(alpha = 0.18f)
                            else colors.positive.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (descriptor.isImmutableLock) Icons.Rounded.Lock else Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = if (descriptor.isImmutableLock) colors.gold else colors.positive,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (descriptor.isImmutableLock) "IMMUTABLE" else "READ-ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (descriptor.isImmutableLock) colors.gold else colors.positive
                        )
                    }
                }
            }

            // Step indicator pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                steps.forEachIndexed { idx, _ ->
                    val active = idx == stepIndex
                    val done = idx < stepIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                when {
                                    active -> colors.gold
                                    done -> colors.positive
                                    else -> colors.border
                                }
                            )
                    )
                }
            }

            // Live app detection + Install App shortcut when missing
            if (installLink != null && !isExternalAppInstalled) {
                Surface(
                    shape = tokens.cardShape(14.dp),
                    color = colors.gold.copy(alpha = 0.12f),
                    border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${installLink.appName} not detected",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.gold
                            )
                            Text(
                                text = "Official source: ${installLink.sourceLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val ok = ExternalAppLauncher.openInstallLink(context, descriptor.id)
                                if (!ok) onOpenInstallFailed("No browser or store found for ${installLink.appName}.")
                            },
                            border = BorderStroke(tokens.borderWidthDp, colors.gold),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("wizard_install_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = colors.gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Install App", color = colors.gold)
                        }
                    }
                }
            } else if (installLink != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.positive,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${installLink.appName} detected on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.positive
                    )
                }
            }

            // Animated current step card
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    if (reducedMotion || tokens.simpleMode) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(160)) + slideInHorizontally { it / 12 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally { -it / 16 })
                    }
                },
                label = "wizard_step_transition"
            ) { step ->
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = step.instruction,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                        Text(
                            text = descriptor.whatItTiesInto,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.gold
                        )
                        OutlinedButton(
                            onClick = {
                                when (step.action) {
                                    WizardStepAction.OPEN_INSTALL_LINK -> {
                                        val ok = ExternalAppLauncher.openInstallLink(context, descriptor.id)
                                        if (!ok) onOpenInstallFailed("Unable to open official link.")
                                    }
                                    WizardStepAction.OPEN_APP_OR_SETTINGS -> {
                                        val ok = ExternalAppLauncher.openExternalAppOrSettings(context, descriptor.id)
                                        if (!ok) onOpenInstallFailed("Unable to open app settings.")
                                    }
                                    WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE -> onGrantOrPick()
                                    WizardStepAction.REFRESH_STATUS -> onRefreshStatus()
                                }
                            },
                            border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("wizard_step_action_button")
                        ) {
                            Text(step.actionLabel, color = colors.gold)
                        }
                    }
                }
            }

            // Step navigation buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { if (stepIndex > 0) stepIndex-- else onDismiss() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (stepIndex > 0) "← Back" else "Close")
                }
                if (stepIndex < steps.lastIndex) {
                    HabitatExpressiveButton(
                        onClick = { stepIndex++ },
                        testTag = "wizard_next_step_button"
                    ) {
                        Text("Next Step →")
                    }
                } else if (!isEnabled) {
                    HabitatExpressiveButton(
                        onClick = onActivateSpoke,
                        testTag = "activate_spoke_button"
                    ) {
                        Text("Activate Module")
                    }
                } else {
                    OutlinedButton(
                        onClick = onDeactivateSpoke,
                        border = BorderStroke(tokens.borderWidthDp, colors.danger.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("deactivate_spoke_button")
                    ) {
                        Text("Deactivate", color = colors.danger)
                    }
                }
            }

            if (isEnabled) {
                Text(
                    text = descriptor.deactivationNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Subtle dismissible cross-module prompt card shown right after activating a spoke.
 */
@Composable
fun SynergySuggestionBanner(
    activatedSpokeId: IntegrationId,
    enabledSpokes: Set<IntegrationId>,
    onOpenWizard: (IntegrationId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val peers = remember(activatedSpokeId, enabledSpokes) {
        SpokeSynergyGraph.suggestedInactivePeers(activatedSpokeId, enabledSpokes)
    }
    if (peers.isEmpty()) return

    val node = remember(activatedSpokeId) { SpokeSynergyGraph.nodeFor(activatedSpokeId) }
    val activatedName = remember(activatedSpokeId) { IntegrationRegistry.descriptorFor(activatedSpokeId).displayName }

    Surface(
        shape = tokens.cardShape((tokens.cardCornerRadiusDp - 2.dp).coerceAtLeast(10.dp)),
        color = colors.positive.copy(alpha = 0.12f),
        border = BorderStroke(tokens.borderWidthDp, colors.positive.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("synergy_suggestion_banner")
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.positive,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$activatedName completes the loop with…",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.positive
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss synergy suggestion",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = node.suggestionReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                peers.forEach { peerId ->
                    val peerName = IntegrationRegistry.descriptorFor(peerId).displayName
                    OutlinedButton(
                        onClick = { onOpenWizard(peerId) },
                        border = BorderStroke(tokens.borderWidthDp, colors.positive.copy(alpha = 0.6f)),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Set up $peerName", color = colors.positive)
                    }
                }
            }
        }
    }
}
