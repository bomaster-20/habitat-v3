package com.habitat.companion.v3.feature.rpg

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.HabitatSheetFrame
import com.habitat.companion.v3.core.design.components.HabitatTwoPaneLayout
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.TownSunlightPalette
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.SkillBranch as LegacySkillBranch
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog as LegacySkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.SkillUnlockCheck as LegacySkillUnlockCheck
import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillBranch
import com.habitat.companion.v3.core.domain.rpg.skills.SkillNodeDef
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeEngine
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeSnapshot
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.rpg.SkillTreeCanvasLayout

enum class SkillTreeViewMode(val label: String) {
    GRAPH("Canvas"),
    LIST("List")
}

data class CanonicalSkillTreeBinding(
    val snapshot: SkillTreeSnapshot,
    val rpgEngineEnabled: Boolean = true,
    val isUnlockBusy: Boolean = false,
    val lastFeedbackMessage: String? = null,
    val synergyHooksWired: Boolean = false,
    val onClearFeedback: () -> Unit = {},
    val onUnlockNode: (String) -> Unit
)

val LocalCanonicalSkillTreeBinding = compositionLocalOf<CanonicalSkillTreeBinding?> { null }

/**
 * Wave 12D/12H Dual-View 5-Branch Skill Tree Screen (`TOWN_SUNLIGHT` mood).
 * - `COMPACT`/`MEDIUM`: Canvas/List toggle + `ModalBottomSheet` inspector on tap.
 * - `EXPANDED` (Honor Pad 10 landscape): two-pane `60%` tree / `40%` persistent inline inspector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillTreeContent(
    unlockedSkillIds: Set<String>,
    totalEarnedPoints: Int,
    onUnlockSkill: (String) -> Unit,
    modifier: Modifier = Modifier,
    canonicalSnapshot: SkillTreeSnapshot? = null,
    onUnlockCanonicalNode: ((String) -> Unit)? = null
) {
    val sunlight = TownSunlightPalette
    var viewMode by rememberSaveable { mutableStateOf(SkillTreeViewMode.GRAPH) }
    var inspectedNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var showLegacyTree by rememberSaveable { mutableStateOf(false) }

    val canonicalNodes = remember { DefaultSkillTreeCatalog.nodes }
    val canonicalIdSet = remember(canonicalNodes) { canonicalNodes.map { it.nodeId }.toSet() }
    val nodeById = remember(canonicalNodes) { canonicalNodes.associateBy { it.nodeId } }

    val ambientBinding = LocalCanonicalSkillTreeBinding.current
    val resolvedCanonicalSnapshot = canonicalSnapshot ?: ambientBinding?.snapshot
    val resolvedUnlockCanonicalNode = onUnlockCanonicalNode ?: ambientBinding?.onUnlockNode
    val rpgEngineEnabled = ambientBinding?.rpgEngineEnabled ?: true
    val isUnlockBusy = ambientBinding?.isUnlockBusy == true
    val lastFeedbackMessage = ambientBinding?.lastFeedbackMessage
    val synergyHooksWired = ambientBinding?.synergyHooksWired == true

    // Never mix legacy 3-branch IDs into the canonical 5-branch DAG
    val effectiveSnapshot = remember(resolvedCanonicalSnapshot, unlockedSkillIds, totalEarnedPoints, canonicalNodes, canonicalIdSet) {
        resolvedCanonicalSnapshot ?: SkillTreeEngine.buildSnapshot(
            nodes = canonicalNodes,
            unlockedNodeIds = unlockedSkillIds.filterTo(mutableSetOf()) { it in canonicalIdSet },
            heroLevel = (totalEarnedPoints + 1).coerceAtLeast(1),
            respecCount = 0,
            enabled = true
        )
    }

    val layout = remember(canonicalNodes, effectiveSnapshot.unlockedNodeIds, effectiveSnapshot.unlockableNowNodeIds) {
        SkillTreeCanvasLayout.buildLayout(
            nodes = canonicalNodes,
            unlockedNodeIds = effectiveSnapshot.unlockedNodeIds,
            unlockableNodeIds = effectiveSnapshot.unlockableNowNodeIds
        )
    }

    val liveCanonicalHookWired = resolvedUnlockCanonicalNode != null
    val inspectedNode = inspectedNodeId?.let { nodeById[it] }
    var useInlineInspectorActive by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("skill_tree_section")
    ) {
        val metrics = remember(maxWidth, maxHeight) {
            HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
        }
        val useInlineInspector = metrics.widthClass == HabitatWindowSizeClass.EXPANDED
        useInlineInspectorActive = useInlineInspector

        val treeMainColumn: @Composable (Modifier) -> Unit = { colMod ->
            Column(
                modifier = colMod,
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
            ) {
        // TOWN_SUNLIGHT summary header (single-level card, zero nesting)
        HabitatSectionCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = sunlight.surface,
            contentColor = sunlight.inkPrimary,
            accentStripColor = sunlight.accentPrimary,
            testTag = "skill_tree_summary_card"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "5-BRANCH SKILL TREE • TOWN SUNLIGHT",
                        style = MaterialTheme.typography.labelSmall,
                        color = sunlight.accentPrimary
                    )
                    Text(
                        text = "${effectiveSnapshot.availableSkillPoints} SP available • ${effectiveSnapshot.totalSkillPointsEarned} earned",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = sunlight.inkPrimary
                    )
                    Text(
                        text = "${effectiveSnapshot.unlockedNodeIds.size} / ${canonicalNodes.size} nodes unlocked across 5 branches",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = sunlight.inkSecondary
                    )
                }
                Icon(
                    imageVector = if (viewMode == SkillTreeViewMode.GRAPH) Icons.Rounded.AccountTree else Icons.Rounded.FormatListBulleted,
                    contentDescription = null,
                    tint = sunlight.accentPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (!liveCanonicalHookWired) {
                Text(
                    text = "Read-only 5-branch DAG preview until live RpgSkillTreeCoordinator route wiring.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sunlight.warning
                )
            } else if (!rpgEngineEnabled) {
                Text(
                    text = "RPG Engine is disabled — enable it to unlock canonical 5-branch skills.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sunlight.warning
                )
            } else {
                Text(
                    text = "Live • persisted via RpgSkillTreeCoordinator (separate from Legacy 3-Branch Room unlocks).",
                    style = MaterialTheme.typography.bodySmall,
                    color = sunlight.verdant
                )
            }
            if (!lastFeedbackMessage.isNullOrBlank()) {
                Text(
                    text = lastFeedbackMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = sunlight.inkSecondary,
                    modifier = Modifier.testTag("skill_tree_feedback_text")
                )
            }
        }

        // Explicit >= 48.dp Canvas / List accessible toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
        ) {
            SkillTreeViewMode.entries.forEach { mode ->
                val active = viewMode == mode
                val label = if (mode == SkillTreeViewMode.GRAPH) "Canvas View" else "List View"
                if (active) {
                    Button(
                        onClick = { viewMode = mode },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = sunlight.accentPrimary,
                            contentColor = sunlight.onAccentPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("skill_tree_mode_${mode.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (mode == SkillTreeViewMode.GRAPH) Icons.Rounded.AccountTree else Icons.Rounded.FormatListBulleted,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(HabitatSpacing.Xs))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewMode = mode },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("skill_tree_mode_${mode.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = if (mode == SkillTreeViewMode.GRAPH) Icons.Rounded.AccountTree else Icons.Rounded.FormatListBulleted,
                            contentDescription = null,
                            tint = sunlight.inkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(HabitatSpacing.Xs))
                        Text(label, style = MaterialTheme.typography.labelLarge, color = sunlight.inkPrimary)
                    }
                }
            }
        }

        if (viewMode == SkillTreeViewMode.GRAPH) {
            SkillTreeGraphCanvas(
                layout = layout,
                selectedNodeId = inspectedNodeId,
                onNodeSelected = { inspectedNodeId = it }
            )
            Text(
                text = "Tap any node to inspect prerequisites, cost, and mastery tags.",
                style = MaterialTheme.typography.bodySmall,
                color = sunlight.inkSecondary
            )
        } else {
            // Accessible grouped List view across all 5 canonical branches
            SkillBranch.entries.forEach { branch ->
                val branchNodes = remember(canonicalNodes, branch) {
                    canonicalNodes.filter { it.branch == branch }.sortedBy { it.tier }
                }
                val unlockedInBranch = branchNodes.count { it.nodeId in effectiveSnapshot.unlockedNodeIds }
                Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HabitatSpacing.Xs, vertical = HabitatSpacing.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = SkillTreeCanvasLayout.branchFullLabel(branch).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = sunlight.accentPrimary
                        )
                        Text(
                            text = "$unlockedInBranch/${branchNodes.size}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = sunlight.inkSecondary
                        )
                    }
                    branchNodes.forEachIndexed { idx, node ->
                        val isUnlocked = node.nodeId in effectiveSnapshot.unlockedNodeIds
                        val isUnlockable = node.nodeId in effectiveSnapshot.unlockableNowNodeIds
                        HabitatSegmentedCard(
                            position = SegmentPosition.of(idx, branchNodes.size),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { inspectedNodeId = node.nodeId }
                                .testTag("skill_5branch_row_${node.nodeId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = HabitatTouchTargets.Minimum)
                                    .padding(horizontal = HabitatSpacing.Md, vertical = HabitatSpacing.Md),
                                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(HabitatShapeTokens.Compact)
                                        .background(
                                            when {
                                                isUnlocked -> sunlight.verdant.copy(alpha = 0.20f)
                                                isUnlockable -> sunlight.accentPrimary.copy(alpha = 0.16f)
                                                else -> sunlight.surfaceContainer
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isUnlocked -> Icon(Icons.Rounded.Check, contentDescription = "Unlocked", tint = sunlight.verdant, modifier = Modifier.size(18.dp))
                                        isUnlockable -> Text("${node.costSkillPoints}", style = MaterialTheme.typography.labelLarge.tabular(), color = sunlight.accentPrimary)
                                        else -> Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = sunlight.inkSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${node.name}${if (node.tier == 4) " • Capstone" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isUnlocked) sunlight.verdant else sunlight.inkPrimary
                                    )
                                    Text(
                                        text = node.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sunlight.inkSecondary
                                    )
                                    Text(
                                        text = "Tier ${node.tier} • Cost ${node.costSkillPoints} SP",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = if (isUnlockable) sunlight.accentPrimary else sunlight.inkSecondary
                                    )
                                }
                                TextButton(
                                    onClick = { inspectedNodeId = node.nodeId },
                                    modifier = Modifier
                                        .heightIn(min = HabitatTouchTargets.Minimum)
                                        .testTag("skill_inspect_${node.nodeId}")
                                ) {
                                    Text("Inspect", color = sunlight.accentPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible legacy Slice 5C 3-branch Room unlock section (zero breakage!)
        TextButton(
            onClick = { showLegacyTree = !showLegacyTree },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HabitatTouchTargets.Minimum)
                .testTag("toggle_legacy_3branch_button")
        ) {
            Text(
                text = if (showLegacyTree) "Hide Legacy 3-Branch (Room)" else "Show Legacy 3-Branch (Room)",
                style = MaterialTheme.typography.labelMedium,
                color = sunlight.inkSecondary
            )
        }
        if (showLegacyTree) {
            LegacyThreeBranchSection(
                unlockedSkillIds = unlockedSkillIds,
                totalEarnedPoints = totalEarnedPoints,
                onUnlockSkill = onUnlockSkill
            )
        }
            }
        }

        if (useInlineInspector) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Lg),
                verticalAlignment = Alignment.Top
            ) {
                treeMainColumn(Modifier.weight(0.60f))
                HabitatSectionCard(
                    modifier = Modifier
                        .weight(0.40f)
                        .testTag("skill_node_inspector_pane"),
                    containerColor = sunlight.surface,
                    contentColor = sunlight.inkPrimary,
                    accentStripColor = sunlight.accentPrimary
                ) {
                    val activeNode = inspectedNode
                    if (activeNode == null) {
                        Text(
                            text = "NODE INSPECTOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = sunlight.accentPrimary
                        )
                        Text(
                            text = "Select any node",
                            style = MaterialTheme.typography.titleMedium,
                            color = sunlight.inkPrimary
                        )
                        Text(
                            text = "Tap a node in the Canvas or List to inspect its prerequisites, SP cost, and live hook status.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sunlight.inkSecondary
                        )
                    } else {
                        val isUnlocked = activeNode.nodeId in effectiveSnapshot.unlockedNodeIds
                        val prereqsMet = SkillTreeEngine.arePrerequisitesMet(activeNode, effectiveSnapshot.unlockedNodeIds)
                        val hasEnoughPoints = effectiveSnapshot.availableSkillPoints >= activeNode.costSkillPoints
                        val canUnlock = liveCanonicalHookWired && rpgEngineEnabled && !isUnlockBusy && !isUnlocked && prereqsMet && hasEnoughPoints
                        val pendingHookNotes = remember(activeNode, synergyHooksWired) {
                            SkillTreeCanvasLayout.pendingHookNotesFor(activeNode, liveHooksWired = synergyHooksWired)
                        }
                        Text(
                            text = "${SkillTreeCanvasLayout.branchFullLabel(activeNode.branch)} • Tier ${activeNode.tier}${if (activeNode.tier == 4) " Capstone" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = sunlight.accentPrimary
                        )
                        Text(
                            text = activeNode.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = sunlight.inkPrimary
                        )
                        SkillNodeInspectorBody(
                            node = activeNode,
                            effectiveSnapshot = effectiveSnapshot,
                            nodeById = nodeById,
                            pendingHookNotes = pendingHookNotes,
                            isUnlocked = isUnlocked,
                            liveCanonicalHookWired = liveCanonicalHookWired,
                            rpgEngineEnabled = rpgEngineEnabled,
                            isUnlockBusy = isUnlockBusy,
                            prereqsMet = prereqsMet,
                            hasEnoughPoints = hasEnoughPoints,
                            accentGreen = sunlight.verdant,
                            accentWarning = sunlight.warning
                        )
                        if (!isUnlocked && liveCanonicalHookWired) {
                            Button(
                                onClick = {
                                    if (!isUnlockBusy) {
                                        resolvedUnlockCanonicalNode?.invoke(activeNode.nodeId)
                                    }
                                },
                                enabled = canUnlock,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = HabitatTouchTargets.Minimum)
                                    .testTag("skill_pane_unlock_button")
                            ) {
                                Text(if (isUnlockBusy) "Unlocking..." else "Unlock (${activeNode.costSkillPoints} SP)")
                            }
                        }
                    }
                }
            }
        } else {
            treeMainColumn(Modifier.fillMaxWidth())
        }
    }

    // Node inspection modal sheet built with HabitatSheetFrame (zero nested cards) on COMPACT / MEDIUM
    inspectedNode?.let { node ->
        val isUnlocked = node.nodeId in effectiveSnapshot.unlockedNodeIds
        val prereqsMet = SkillTreeEngine.arePrerequisitesMet(node, effectiveSnapshot.unlockedNodeIds)
        val hasEnoughPoints = effectiveSnapshot.availableSkillPoints >= node.costSkillPoints
        val canUnlock = liveCanonicalHookWired && rpgEngineEnabled && !isUnlockBusy && !isUnlocked && prereqsMet && hasEnoughPoints
        val pendingHookNotes = remember(node, synergyHooksWired) {
            SkillTreeCanvasLayout.pendingHookNotesFor(node, liveHooksWired = synergyHooksWired)
        }

        if (!useInlineInspectorActive) {
            ModalBottomSheet(onDismissRequest = { inspectedNodeId = null }) {
                HabitatSheetFrame(
                    title = node.name,
                    subtitle = "${SkillTreeCanvasLayout.branchFullLabel(node.branch)} • Tier ${node.tier}${if (node.tier == 4) " Capstone" else ""}",
                    confirmLabel = if (!isUnlocked && liveCanonicalHookWired) {
                        if (isUnlockBusy) "Unlocking..." else "Unlock (${node.costSkillPoints} SP)"
                    } else null,
                    confirmEnabled = canUnlock,
                    onConfirm = if (!isUnlocked && liveCanonicalHookWired) {
                        {
                            if (!isUnlockBusy) {
                                resolvedUnlockCanonicalNode?.invoke(node.nodeId)
                                inspectedNodeId = null
                            }
                        }
                    } else null,
                    onDismiss = { inspectedNodeId = null },
                    testTag = "skill_node_inspector_sheet"
                ) {
                    SkillNodeInspectorBody(
                        node = node,
                        effectiveSnapshot = effectiveSnapshot,
                        nodeById = nodeById,
                        pendingHookNotes = pendingHookNotes,
                        isUnlocked = isUnlocked,
                        liveCanonicalHookWired = liveCanonicalHookWired,
                        rpgEngineEnabled = rpgEngineEnabled,
                        isUnlockBusy = isUnlockBusy,
                        prereqsMet = prereqsMet,
                        hasEnoughPoints = hasEnoughPoints,
                        accentGreen = sunlight.verdant,
                        accentWarning = sunlight.warning
                    )
                    if (!isUnlocked && !liveCanonicalHookWired) {
                        OutlinedButton(
                            onClick = { inspectedNodeId = null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = HabitatTouchTargets.Minimum)
                                .testTag("skill_sheet_close_preview_button")
                        ) {
                            Text("Close Preview")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillNodeInspectorBody(
    node: SkillNodeDef,
    effectiveSnapshot: SkillTreeSnapshot,
    nodeById: Map<String, SkillNodeDef>,
    pendingHookNotes: List<String>,
    isUnlocked: Boolean,
    liveCanonicalHookWired: Boolean,
    rpgEngineEnabled: Boolean,
    isUnlockBusy: Boolean,
    prereqsMet: Boolean,
    hasEnoughPoints: Boolean,
    accentGreen: androidx.compose.ui.graphics.Color,
    accentWarning: androidx.compose.ui.graphics.Color
) {
    Text(
        text = node.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = "Cost: ${node.costSkillPoints} SP • Available: ${effectiveSnapshot.availableSkillPoints} SP",
        style = MaterialTheme.typography.labelLarge.tabular(),
        color = MaterialTheme.colorScheme.primary
    )

    // Prerequisite checklist
    if (node.prerequisiteIds.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)) {
            Text(
                text = "Prerequisites (${node.prereqMode.name})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            node.prerequisiteIds.forEach { prereqId ->
                val met = prereqId in effectiveSnapshot.unlockedNodeIds
                val label = nodeById[prereqId]?.name ?: prereqId
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
                ) {
                    Icon(
                        imageVector = if (met) Icons.Rounded.Check else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (met) "Met" else "Missing",
                        tint = if (met) accentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (met) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Honest status disclosures for mastery tags (live vs pending consumer)
    if (pendingHookNotes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)) {
            pendingHookNotes.forEach { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (note.contains("Live —")) accentGreen else accentWarning
                )
            }
        }
    }

    val unlockStatusReason = when {
        isUnlocked -> "Already unlocked."
        !liveCanonicalHookWired -> "Preview only — live unlock connects via RpgSkillTreeCoordinator."
        !rpgEngineEnabled -> "RPG Engine is disabled — enable it to unlock this node."
        isUnlockBusy -> "Unlocking node..."
        !prereqsMet -> "Complete the required prerequisites (${node.prereqMode.name}) first."
        !hasEnoughPoints -> "Need ${node.costSkillPoints} SP (have ${effectiveSnapshot.availableSkillPoints} SP)."
        else -> "Ready to unlock."
    }
    Text(
        text = unlockStatusReason,
        style = MaterialTheme.typography.labelMedium.tabular(),
        color = if (isUnlocked) accentGreen else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LegacyThreeBranchSection(
    unlockedSkillIds: Set<String>,
    totalEarnedPoints: Int,
    onUnlockSkill: (String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val availablePoints = remember(totalEarnedPoints, unlockedSkillIds) {
        LegacySkillTreeCatalog.availablePoints(totalEarnedPoints, unlockedSkillIds)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("legacy_skill_tree_section"),
        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
    ) {
        Text(
            text = "Legacy 3-Branch Room Progress • $availablePoints SP available",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LegacySkillBranch.entries.forEach { branch ->
            val branchNodes = remember(branch) { LegacySkillTreeCatalog.nodesForBranch(branch) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = branch.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.gold
                )
                branchNodes.forEachIndexed { idx, node ->
                    val check = LegacySkillTreeCatalog.checkUnlock(node.id, unlockedSkillIds, availablePoints)
                    val isUnlocked = check is LegacySkillUnlockCheck.AlreadyUnlocked
                    val canUnlock = check is LegacySkillUnlockCheck.Ready
                    HabitatSegmentedCard(
                        position = SegmentPosition.of(idx, branchNodes.size),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skill_list_row_${node.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(tokens.buttonShape(10.dp))
                                    .background(
                                        when {
                                            isUnlocked -> colors.positive.copy(alpha = 0.18f)
                                            canUnlock -> colors.gold.copy(alpha = 0.16f)
                                            else -> colors.elevated
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    isUnlocked -> Icon(Icons.Rounded.Check, contentDescription = "Unlocked", tint = colors.positive, modifier = Modifier.size(18.dp))
                                    canUnlock -> Text("${node.cost}", style = MaterialTheme.typography.labelLarge.tabular(), color = colors.gold)
                                    else -> Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(node.name, style = MaterialTheme.typography.titleSmall, color = if (isUnlocked) colors.positive else MaterialTheme.colorScheme.onSurface)
                                Text(node.effectSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!isUnlocked) {
                                Button(
                                    onClick = { onUnlockSkill(node.id) },
                                    enabled = canUnlock,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("skill_unlock_button_${node.id}")
                                ) {
                                    Text("${node.cost} SP", style = MaterialTheme.typography.labelMedium.tabular())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
