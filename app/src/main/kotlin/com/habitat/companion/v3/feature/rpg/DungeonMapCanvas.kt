package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.TorchstoneCavernPalette
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.DungeonNode
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.ui.rpg.pixel.DungeonDisplayMode
import com.habitat.companion.v3.core.ui.rpg.pixel.DungeonZoomMapSpec
import com.habitat.companion.v3.core.ui.rpg.pixel.HeroFacing
import com.habitat.companion.v3.core.ui.rpg.pixel.MapTransformState
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelDungeonRoomLayoutGenerator
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelRoomTransitionSpec
import com.habitat.companion.v3.core.ui.rpg.pixel.RoomDirection
import com.habitat.companion.v3.core.ui.rpg.pixel.RoomWipePattern
import com.habitat.companion.v3.core.ui.rpg.pixel.RoomWipePhase
import com.habitat.companion.v3.feature.rpg.pixel.PixelDungeonRoomCanvas
import com.habitat.companion.v3.feature.rpg.pixel.PixelFloorMapCanvas
import com.habitat.companion.v3.feature.rpg.pixel.PixelRoomWipeOverlay

/**
 * Wave 12G Pixel Dungeon Canvas hosting two seamless views while preserving Slice 5C's exact
 * public signature so `JourneyScreen.kt` remains untouched:
 * 1. `ROOM_VIEW`: Deterministic `11×9` stone-brick framed room with `FilterQuality.None` sprites,
 *    flanking animated torches, hero facing, and blocky pixel-grid room wipe transitions (`<= 450 ms`).
 * 2. `FLOOR_MAP_OVERVIEW`: Zoomable/pannable floor graph with strict `TILE_FOG_SHROUD` fog-of-war
 *    and `>= 48.dp` accessible tap targets.
 */
@Composable
fun DungeonMapCanvas(
    graph: DungeonMapGraph,
    run: DungeonRunState,
    selectedNodeId: String?,
    curboxFocusActive: Boolean,
    onNodeTapped: (DungeonNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val cavern = TorchstoneCavernPalette

    var displayMode by rememberSaveable(run.runId) { mutableStateOf(DungeonDisplayMode.ROOM_VIEW) }
    var mapTransform by remember(run.runId) {
        mutableStateOf(MapTransformState(zoom = 1f, panX = 0f, panY = 0f))
    }

    // Track displayed room node separately so room-transition wipe can swap content strictly at midpoint.
    var displayedNodeId by remember(run.runId) { mutableStateOf(run.currentNodeId) }
    var wipeProgress by remember(run.runId) { mutableFloatStateOf(0f) }

    val targetNodeId = run.currentNodeId
    LaunchedEffect(targetNodeId, reducedMotion) {
        if (targetNodeId == displayedNodeId) {
            wipeProgress = 0f
            return@LaunchedEffect
        }
        val durationMs = PixelRoomTransitionSpec.effectiveDurationMs(reducedMotion = reducedMotion)
        if (durationMs <= 0L) {
            displayedNodeId = targetNodeId
            wipeProgress = 0f
            return@LaunchedEffect
        }
        // Wave 12H QA fix: if a second node is tapped mid-wipe, resume smoothly from the current
        // covering/reveal phase instead of snapping wipeProgress back to 0f (eliminates flash).
        val resumeProgress = wipeProgress.coerceIn(0f, 0.99f)
        val initialOffsetMs = if (resumeProgress > 0f && resumeProgress < 0.5f) {
            (resumeProgress * durationMs).toLong()
        } else {
            0L
        }
        val alreadyPastMidpoint = resumeProgress >= 0.5f
        if (alreadyPastMidpoint) {
            displayedNodeId = targetNodeId
        }
        val startNanos = withFrameNanos { it }
        var prevPhase = if (initialOffsetMs > 0L) {
            PixelRoomTransitionSpec.resolveWipePhase(initialOffsetMs, durationMs, reducedMotion = false)
        } else {
            RoomWipePhase.IDLE
        }
        var swapped = alreadyPastMidpoint
        val remainingFromMs = if (alreadyPastMidpoint) (0.5f * durationMs).toLong() else initialOffsetMs
        while (true) {
            val elapsedMs = remainingFromMs + (withFrameNanos { it } - startNanos) / 1_000_000L
            if (elapsedMs >= durationMs) {
                if (!swapped) {
                    displayedNodeId = targetNodeId
                }
                wipeProgress = 0f
                break
            }
            val currentPhase = PixelRoomTransitionSpec.resolveWipePhase(elapsedMs, durationMs, reducedMotion = false)
            if (!swapped && PixelRoomTransitionSpec.shouldSwapRoomContent(prevPhase, currentPhase)) {
                displayedNodeId = targetNodeId
                swapped = true
            }
            prevPhase = currentPhase
            wipeProgress = PixelRoomTransitionSpec.wipeProgress(elapsedMs, durationMs, reducedMotion = false)
        }
    }

    val currentNode = remember(graph, run.currentNodeId) {
        graph.nodeById(run.currentNodeId) ?: graph.startNode()
    }
    val displayedNode = remember(graph, displayedNodeId) {
        graph.nodeById(displayedNodeId) ?: currentNode
    }
    val reachableIds = remember(graph, run, currentNode) {
        graph.outgoingNodes(currentNode.id)
            .filter { DungeonMapGenerator.canMoveTo(run, graph, it.id) }
            .map { it.id }
            .toSet()
    }
    val displayedOutgoing = remember(graph, displayedNode) {
        graph.outgoingNodes(displayedNode.id)
    }

    val connectedDirections = remember(displayedNode, displayedOutgoing) {
        buildSet {
            if (displayedNode.incomingCount > 0 || displayedNode.layer > 0) {
                add(RoomDirection.WEST)
            }
            when {
                displayedOutgoing.size >= 3 -> {
                    add(RoomDirection.NORTH)
                    add(RoomDirection.EAST)
                    add(RoomDirection.SOUTH)
                }
                displayedOutgoing.size == 2 -> {
                    add(RoomDirection.NORTH)
                    add(RoomDirection.EAST)
                }
                displayedOutgoing.size == 1 -> {
                    add(RoomDirection.EAST)
                }
            }
        }
    }

    val isDisplayedCleared = remember(displayedNode, run.visitedNodeIds, run.currentNodeId, run.isBossDefeated) {
        when {
            displayedNode.id == graph.bossNode().id -> run.isBossDefeated
            displayedNode.id != run.currentNodeId && displayedNode.id in run.visitedSet -> true
            else -> false
        }
    }

    val roomLayout = remember(run.seed, displayedNode, connectedDirections, isDisplayedCleared, reachableIds) {
        val canonicalType = DungeonZoomMapSpec.toCanonicalNodeType(displayedNode.type)
        val facing = when {
            RoomDirection.EAST in connectedDirections -> HeroFacing.RIGHT
            RoomDirection.NORTH in connectedDirections -> HeroFacing.UP
            else -> HeroFacing.DOWN
        }
        PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = run.seed,
            nodeId = displayedNode.id,
            nodeType = canonicalType,
            connectedDirections = connectedDirections,
            isCleared = isDisplayedCleared,
            heroFacing = facing,
            doorsUnlocked = reachableIds.isNotEmpty() || displayedNode.layer > 0
        )
    }

    val modeTransitionMs = DungeonZoomMapSpec.effectiveTransitionMs(reducedMotion).toInt()
    val viewportShape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dungeon_map_canvas"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Compact control bar (>= 48.dp touch targets, calm Torchstone Cavern palette)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (displayMode == DungeonDisplayMode.ROOM_VIEW) {
                    "Layer ${displayedNode.layer + 1}/${graph.layerCount} · ${displayedNode.title}"
                } else {
                    "Floor Map · Layer ${currentNode.layer + 1}/${graph.layerCount}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = cavern.inkPrimary,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (displayMode == DungeonDisplayMode.FLOOR_MAP_OVERVIEW) {
                    TextButton(
                        onClick = { mapTransform = MapTransformState(zoom = 1f, panX = 0f, panY = 0f) },
                        colors = ButtonDefaults.textButtonColors(contentColor = cavern.inkSecondary),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dungeon_map_reset_button")
                    ) {
                        Text("Reset")
                    }
                }
                TextButton(
                    onClick = { displayMode = DungeonZoomMapSpec.toggleMode(displayMode) },
                    colors = ButtonDefaults.textButtonColors(contentColor = cavern.accentPrimary),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dungeon_view_mode_toggle")
                ) {
                    Text(
                        if (displayMode == DungeonDisplayMode.ROOM_VIEW) "Floor Map" else "Room View"
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(viewportShape)
                .background(cavern.background)
                .border(1.dp, cavern.border.copy(alpha = 0.7f), viewportShape)
        ) {
            AnimatedContent(
                targetState = displayMode,
                transitionSpec = {
                    fadeIn(animationSpec = tween(modeTransitionMs)) togetherWith
                        fadeOut(animationSpec = tween(modeTransitionMs))
                },
                label = "dungeon_view_mode"
            ) { mode ->
                when (mode) {
                    DungeonDisplayMode.ROOM_VIEW -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PixelDungeonRoomCanvas(
                                layout = roomLayout,
                                curboxFocusActive = curboxFocusActive,
                                onDoorTapped = { direction ->
                                    val candidate = when (direction) {
                                        RoomDirection.NORTH -> displayedOutgoing.getOrNull(1) ?: displayedOutgoing.firstOrNull()
                                        RoomDirection.EAST -> displayedOutgoing.firstOrNull()
                                        RoomDirection.SOUTH -> displayedOutgoing.getOrNull(2) ?: displayedOutgoing.lastOrNull()
                                        RoomDirection.WEST -> {
                                            graph.nodes.firstOrNull { displayedNode.id in it.nextNodeIds && it.id in run.visitedSet }
                                        }
                                    }
                                    if (candidate != null) {
                                        onNodeTapped(candidate)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            PixelRoomWipeOverlay(
                                progress = wipeProgress,
                                cols = roomLayout.cols,
                                rows = roomLayout.rows,
                                wipeColor = cavern.background,
                                pattern = RoomWipePattern.CHECKER_BAND,
                                reducedMotion = reducedMotion,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    DungeonDisplayMode.FLOOR_MAP_OVERVIEW -> {
                        PixelFloorMapCanvas(
                            graph = graph,
                            run = run,
                            currentNode = currentNode,
                            reachableIds = reachableIds,
                            selectedNodeId = selectedNodeId,
                            curboxFocusActive = curboxFocusActive,
                            transform = mapTransform,
                            onTransformChange = { mapTransform = it },
                            onResetTransform = {
                                mapTransform = MapTransformState(zoom = 1f, panX = 0f, panY = 0f)
                            },
                            onNodeTapped = onNodeTapped,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact 2D mini path strip used inside Today's Dungeon Peek Card and Compact Map mode.
 */
@Composable
fun DungeonMiniPathBar(
    layerCount: Int,
    currentLayer: Int,
    bossDefeated: Boolean,
    curboxFocusActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val pixelMode = tokens.rpgPixelShapesEnabled
    val trackColor = colors.border
    val accent = if (bossDefeated) colors.positive else colors.gold
    val safeLayers = layerCount.coerceAtLeast(2)
    val clampedLayer = currentLayer.coerceIn(0, safeLayers - 1)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val pad = 8.dp.toPx()
        val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
        val cy = size.height / 2f

        // Connecting hairline
        drawLine(
            color = trackColor,
            start = Offset(pad, cy),
            end = Offset(size.width - pad, cy),
            strokeWidth = 1.2.dp.toPx()
        )
        val activeEndX = pad + (clampedLayer.toFloat() / (safeLayers - 1).toFloat()) * usableW
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(pad, cy),
            end = Offset(activeEndX, cy),
            strokeWidth = 2.dp.toPx()
        )

        for (i in 0 until safeLayers) {
            val x = pad + (i.toFloat() / (safeLayers - 1).toFloat()) * usableW
            val isCurrent = i == clampedLayer
            val isDone = i < clampedLayer || (bossDefeated && i == safeLayers - 1)
            val isBoss = i == safeLayers - 1
            val r = when {
                isCurrent -> 5.dp.toPx()
                isBoss -> 4.2.dp.toPx()
                else -> 2.8.dp.toPx()
            }
            val dotColor = when {
                isCurrent || isDone -> accent
                isBoss -> colors.danger.copy(alpha = 0.8f)
                else -> trackColor
            }
            if (isCurrent && curboxFocusActive) {
                drawCircle(
                    color = colors.positive.copy(alpha = 0.55f),
                    radius = 8.dp.toPx(),
                    center = Offset(x, cy),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
            if (pixelMode) {
                drawRect(
                    color = dotColor,
                    topLeft = Offset(x - r, cy - r),
                    size = Size(r * 2f, r * 2f)
                )
            } else {
                drawCircle(color = dotColor, radius = r, center = Offset(x, cy))
            }
        }
    }
}
