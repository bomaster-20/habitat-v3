package com.habitat.companion.v3.feature.rpg

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.SkillBranch
import com.habitat.companion.v3.core.domain.rpg.SkillNodeDefinition
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.SkillUnlockCheck
import kotlin.math.hypot

enum class SkillTreeViewMode(val label: String) {
    GRAPH("Visual Tree View"),
    LIST("Structured List View")
}

/**
 * Dual-view Skill Tree (Slice 5C):
 * Supports switching seamlessly between an interactive 2D node-graph Canvas and a structured grouped list.
 * Zero pre-unlocked nodes; Skill Points come strictly from defeated Weekly Bosses & Loot Cache milestones.
 */
@Composable
fun SkillTreeContent(
    unlockedSkillIds: Set<String>,
    totalEarnedPoints: Int,
    onUnlockSkill: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val availablePoints = remember(totalEarnedPoints, unlockedSkillIds) {
        SkillTreeCatalog.availablePoints(totalEarnedPoints, unlockedSkillIds)
    }
    var viewMode by rememberSaveable { mutableStateOf(SkillTreeViewMode.GRAPH) }
    var selectedNodeId by rememberSaveable { mutableStateOf(SkillTreeCatalog.nodes.first().id) }
    val selectedNode = remember(selectedNodeId) {
        SkillTreeCatalog.byId(selectedNodeId) ?: SkillTreeCatalog.nodes.first()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("skill_tree_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Skill Point summary header
        HabitatSegmentedCard(
            position = SegmentPosition.SINGLE,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "SKILL POINTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                    Text(
                        text = "$availablePoints available • $totalEarnedPoints earned",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${unlockedSkillIds.size} / ${SkillTreeCatalog.nodes.size} unlocked • Earned via Bosses & Loot Caches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (viewMode == SkillTreeViewMode.GRAPH) Icons.Rounded.AccountTree else Icons.Rounded.FormatListBulleted,
                    contentDescription = null,
                    tint = colors.gold,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Expressive view mode switcher
        HabitatExpressiveDropdown(
            label = "Skill Tree Layout",
            options = SkillTreeViewMode.entries,
            selected = viewMode,
            optionLabel = { it.label },
            optionSubtitle = {
                when (it) {
                    SkillTreeViewMode.GRAPH -> "Interactive 2D node graph across 3 branches"
                    SkillTreeViewMode.LIST -> "Grouped prerequisite checklist & unlock buttons"
                }
            },
            onSelected = { viewMode = it },
            testTag = "skill_tree_view_mode_dropdown"
        )

        if (viewMode == SkillTreeViewMode.GRAPH) {
            SkillTreeGraphCard(
                unlockedIds = unlockedSkillIds,
                availablePoints = availablePoints,
                selectedNodeId = selectedNode.id,
                onSelectNode = { selectedNodeId = it.id }
            )
            SkillNodeDetailCard(
                node = selectedNode,
                unlockedIds = unlockedSkillIds,
                availablePoints = availablePoints,
                onUnlock = { onUnlockSkill(selectedNode.id) }
            )
        } else {
            SkillBranch.entries.forEach { branch ->
                val branchNodes = remember(branch) { SkillTreeCatalog.nodesForBranch(branch) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = branch.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.gold
                            )
                            Text(
                                text = branch.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val unlockedInBranch = branchNodes.count { it.id in unlockedSkillIds }
                        Text(
                            text = "$unlockedInBranch/${branchNodes.size}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    branchNodes.forEachIndexed { idx, node ->
                        val check = SkillTreeCatalog.checkUnlock(node.id, unlockedSkillIds, availablePoints)
                        val isUnlocked = check is SkillUnlockCheck.AlreadyUnlocked
                        val canUnlock = check is SkillUnlockCheck.Ready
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
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isUnlocked) colors.positive else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = node.effectSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val prereqLabel = when (check) {
                                        SkillUnlockCheck.AlreadyUnlocked -> "Unlocked"
                                        SkillUnlockCheck.Ready -> "Cost: ${node.cost} SP"
                                        is SkillUnlockCheck.MissingPrerequisites -> {
                                            val names = check.missingIds.mapNotNull { SkillTreeCatalog.byId(it)?.name }
                                            "Requires: ${names.joinToString(", ")}"
                                        }
                                        is SkillUnlockCheck.InsufficientPoints -> "Need ${check.required} SP (have ${check.available})"
                                        SkillUnlockCheck.UnknownNode -> ""
                                    }
                                    Text(
                                        text = prereqLabel,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = if (isUnlocked) colors.positive else if (canUnlock) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
}

@Composable
private fun SkillTreeGraphCard(
    unlockedIds: Set<String>,
    availablePoints: Int,
    selectedNodeId: String,
    onSelectNode: (SkillNodeDefinition) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val pixelMode = tokens.rpgPixelShapesEnabled
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val bgSurface = MaterialTheme.colorScheme.surfaceVariant
    val scroll = rememberScrollState()

    val branchOrder = remember { SkillBranch.entries }
    val nodePositions = remember {
        buildMap<String, Offset> {
            branchOrder.forEachIndexed { bIdx, branch ->
                val y = when (bIdx) {
                    0 -> 0.22f
                    1 -> 0.50f
                    else -> 0.78f
                }
                SkillTreeCatalog.nodesForBranch(branch).forEach { node ->
                    val x = when (node.id) {
                        "res_02_cache" -> 0.44f
                        "res_03_endure" -> 0.62f
                        else -> 0.14f + (node.tier.toFloat() / 3f) * 0.72f
                    }
                    put(node.id, Offset(x, y))
                }
            }
        }
    }

    Surface(
        shape = tokens.cardShape(),
        color = bgSurface,
        border = BorderStroke(tokens.borderWidthDp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("skill_tree_graph_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Branch labels row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                branchOrder.forEach { b ->
                    Text(
                        text = b.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll)
            ) {
                val canvasWidth = 420.dp
                val canvasHeight = 220.dp
                Canvas(
                    modifier = Modifier
                        .width(canvasWidth)
                        .height(canvasHeight)
                        .pointerInput(unlockedIds, availablePoints) {
                            detectTapGestures { offset ->
                                val hitRadius = 32.dp.toPx()
                                val padX = 28.dp.toPx()
                                val padY = 20.dp.toPx()
                                val w = (size.width - padX * 2f).coerceAtLeast(1f)
                                val h = (size.height - padY * 2f).coerceAtLeast(1f)
                                val hit = SkillTreeCatalog.nodes.minByOrNull { node ->
                                    val np = nodePositions[node.id] ?: return@minByOrNull Float.MAX_VALUE
                                    val pt = Offset(padX + np.x * w, padY + np.y * h)
                                    hypot(offset.x - pt.x, offset.y - pt.y)
                                }
                                if (hit != null) {
                                    val np = nodePositions[hit.id]!!
                                    val pt = Offset(padX + np.x * w, padY + np.y * h)
                                    if (hypot(offset.x - pt.x, offset.y - pt.y) <= hitRadius) {
                                        onSelectNode(hit)
                                    }
                                }
                            }
                        }
                ) {
                    val padX = 28.dp.toPx()
                    val padY = 20.dp.toPx()
                    val innerW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val innerH = (size.height - padY * 2f).coerceAtLeast(1f)
                    fun ptOf(id: String): Offset {
                        val norm = nodePositions[id] ?: Offset(0.5f, 0.5f)
                        return Offset(padX + norm.x * innerW, padY + norm.y * innerH)
                    }

                    // Draw prerequisite edges
                    for (node in SkillTreeCatalog.nodes) {
                        val end = ptOf(node.id)
                        val nodeUnlocked = node.id in unlockedIds
                        val check = SkillTreeCatalog.checkUnlock(node.id, unlockedIds, availablePoints)
                        for (preId in node.prerequisiteIds) {
                            val start = ptOf(preId)
                            val lineColor = when {
                                nodeUnlocked -> colors.positive.copy(alpha = 0.85f)
                                check is SkillUnlockCheck.Ready -> colors.gold.copy(alpha = 0.72f)
                                preId in unlockedIds -> colors.gold.copy(alpha = 0.35f)
                                else -> colors.border.copy(alpha = 0.7f)
                            }
                            drawLine(
                                color = lineColor,
                                start = start,
                                end = end,
                                strokeWidth = if (nodeUnlocked || check is SkillUnlockCheck.Ready) 2.4.dp.toPx() else 1.2.dp.toPx()
                            )
                        }
                    }

                    // Draw nodes
                    for (node in SkillTreeCatalog.nodes) {
                        val center = ptOf(node.id)
                        val check = SkillTreeCatalog.checkUnlock(node.id, unlockedIds, availablePoints)
                        val isUnlocked = check is SkillUnlockCheck.AlreadyUnlocked
                        val isReady = check is SkillUnlockCheck.Ready
                        val isSelected = node.id == selectedNodeId
                        val r = if (isSelected) 16.dp.toPx() else 13.dp.toPx()
                        val fill = when {
                            isUnlocked -> colors.positive.copy(alpha = 0.22f)
                            isReady -> colors.gold.copy(alpha = 0.20f)
                            else -> colors.elevated
                        }
                        val stroke = when {
                            isSelected -> colors.gold
                            isUnlocked -> colors.positive
                            isReady -> colors.gold.copy(alpha = 0.85f)
                            else -> colors.border
                        }

                        if (pixelMode) {
                            drawRect(fill, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f))
                            drawRect(stroke, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f), style = Stroke(if (isSelected) 2.2.dp.toPx() else 1.4.dp.toPx()))
                        } else {
                            drawCircle(fill, r, center)
                            drawCircle(stroke, r, center, style = Stroke(if (isSelected) 2.2.dp.toPx() else 1.4.dp.toPx()))
                        }

                        val coreColor = when {
                            isUnlocked -> colors.positive
                            isReady -> colors.gold
                            else -> onSurfaceVariant.copy(alpha = 0.55f)
                        }
                        val core = if (isUnlocked) 5.dp.toPx() else 3.2.dp.toPx()
                        if (pixelMode) {
                            drawRect(coreColor, Offset(center.x - core, center.y - core), Size(core * 2f, core * 2f))
                        } else {
                            drawCircle(coreColor, core, center)
                        }
                        if (isSelected) {
                            val ringR = r + 5.dp.toPx()
                            if (pixelMode) {
                                drawRect(onSurface.copy(alpha = 0.25f), Offset(center.x - ringR, center.y - ringR), Size(ringR * 2f, ringR * 2f), style = Stroke(1.dp.toPx()))
                            } else {
                                drawCircle(onSurface.copy(alpha = 0.25f), ringR, center, style = Stroke(1.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillNodeDetailCard(
    node: SkillNodeDefinition,
    unlockedIds: Set<String>,
    availablePoints: Int,
    onUnlock: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val check = SkillTreeCatalog.checkUnlock(node.id, unlockedIds, availablePoints)
    val isUnlocked = check is SkillUnlockCheck.AlreadyUnlocked
    val canUnlock = check is SkillUnlockCheck.Ready

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("skill_node_detail_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "${node.branch.label.uppercase()} • TIER ${node.tier + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.gold
                )
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = node.effectSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val statusMsg = when (check) {
                    SkillUnlockCheck.AlreadyUnlocked -> "Unlocked & active"
                    SkillUnlockCheck.Ready -> "Ready to unlock for ${node.cost} SP"
                    is SkillUnlockCheck.MissingPrerequisites -> {
                        val names = check.missingIds.mapNotNull { SkillTreeCatalog.byId(it)?.name }
                        "Locked • Requires ${names.joinToString(" + ")}"
                    }
                    is SkillUnlockCheck.InsufficientPoints -> "Need ${check.required} SP (have ${check.available})"
                    SkillUnlockCheck.UnknownNode -> ""
                }
                Text(
                    text = statusMsg,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (isUnlocked) colors.positive else if (canUnlock) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            if (isUnlocked) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.positive.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.positive, modifier = Modifier.size(16.dp))
                        Text("Active", style = MaterialTheme.typography.labelMedium, color = colors.positive)
                    }
                }
            } else {
                Button(
                    onClick = onUnlock,
                    enabled = canUnlock,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("skill_detail_unlock_button")
                ) {
                    Text("Unlock (${node.cost})", style = MaterialTheme.typography.labelMedium.tabular())
                }
            }
        }
    }
}
