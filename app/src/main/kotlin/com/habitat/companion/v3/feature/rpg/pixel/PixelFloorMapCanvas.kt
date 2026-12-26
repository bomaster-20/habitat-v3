package com.habitat.companion.v3.feature.rpg.pixel

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.TorchstoneCavernPalette
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.DungeonNode
import com.habitat.companion.v3.core.domain.rpg.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.ui.rpg.pixel.DungeonNodeVisibility
import com.habitat.companion.v3.core.ui.rpg.pixel.DungeonZoomMapSpec
import com.habitat.companion.v3.core.ui.rpg.pixel.HabitatPixelSpriteAtlas
import com.habitat.companion.v3.core.ui.rpg.pixel.MapTransformState
import com.habitat.companion.v3.core.ui.rpg.pixel.PositionedDungeonNode
import kotlin.math.roundToInt

private const val SPRITE_SRC_PX = 16

/**
 * Zoomable & pannable pixel-art floor map overview for Wave 12G.
 *
 * Guarantees:
 * - Strict fog-of-war: deep unrevealed rooms render `TILE_FOG_SHROUD` with zero spoiler icons or accents.
 * - Nearest-neighbor (`FilterQuality.None`) pixel sprites for every revealed node.
 * - `>= 48.dp` effective touch targets enforced via [DungeonZoomMapSpec.findDungeonNodeAt].
 * - Zero `onDraw` allocations (bitmaps, scratch path, and dash effect prepared outside `onDraw`).
 * - Reduced-motion pauses all pulsing halos cleanly.
 */
@Composable
fun PixelFloorMapCanvas(
    graph: DungeonMapGraph,
    run: DungeonRunState,
    currentNode: DungeonNode,
    reachableIds: Set<String>,
    selectedNodeId: String?,
    curboxFocusActive: Boolean,
    transform: MapTransformState,
    onTransformChange: (MapTransformState) -> Unit,
    onResetTransform: () -> Unit,
    onNodeTapped: (DungeonNode) -> Unit,
    modifier: Modifier = Modifier,
    cache: PixelSpriteCache = PixelSpriteCache.shared
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val tokens = LocalHabitatStyleTokens.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cavern = TorchstoneCavernPalette

    val visitedSet = remember(run.visitedNodeIds) { run.visitedSet }
    val nodeMap = remember(graph) { graph.nodes.associateBy { it.id } }

    val visibilityById = remember(graph, currentNode, visitedSet, reachableIds) {
        graph.nodes.associate { node ->
            node.id to DungeonZoomMapSpec.resolveNodeVisibility(
                nodeId = node.id,
                nodeLayer = node.layer,
                currentNodeId = currentNode.id,
                currentLayer = currentNode.layer,
                visitedIds = visitedSet,
                reachableIds = reachableIds
            )
        }
    }

    val fogBitmap = remember(cache) { cache.getOrRasterize("TILE_FOG_SHROUD", frameIndex = 0) }
    val heroBitmap = remember(cache) { cache.getOrRasterize("HERO_DOWN", frameIndex = 0) }
    val stairsBitmap = remember(cache) { cache.getOrRasterize("TILE_STAIRS_DOWN", frameIndex = 0) }

    val nodeBitmaps: Map<String, ImageBitmap?> = remember(graph, run.isBossDefeated, cache) {
        graph.nodes.associate { node ->
            val spriteId = if (node.type == DungeonNodeType.WEEKLY_BOSS && run.isBossDefeated) {
                "TILE_STAIRS_DOWN"
            } else {
                val canonical = DungeonZoomMapSpec.toCanonicalNodeType(node.type)
                HabitatPixelSpriteAtlas.spriteIdForNodeType(canonical)
            }
            node.id to cache.getOrRasterize(spriteId, frameIndex = 0)
        }
    }

    val scratchEdgePath = remember { Path() }
    val fogDashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())) }
    }
    val layerDashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx())) }
    }

    val allowMotion = !reducedMotion && !tokens.simpleMode && tokens.motionScale > 0.05f
    val pulsePhase = if (allowMotion && (reachableIds.isNotEmpty() || curboxFocusActive)) {
        val infinite = rememberInfiniteTransition(label = "floor_map_pulse")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (curboxFocusActive) 2200 else 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "floor_map_pulse_val"
        ).value
    } else {
        0.35f
    }

    var viewportW by remember { mutableIntStateOf(1) }
    var viewportH by remember { mutableIntStateOf(1) }
    var tappedRippleNode by remember { mutableStateOf<String?>(null) }

    val padXPx = remember(density) { with(density) { 28.dp.toPx() } }
    val padYPx = remember(density) { with(density) { 28.dp.toPx() } }
    val minHitRadiusPx = remember(density) { with(density) { 24.dp.toPx() } } // >= 48.dp diameter
    val nodeSpritePx = remember(density) {
        val raw = with(density) { 32.dp.roundToPx() }
        val scale = (raw / SPRITE_SRC_PX).coerceAtLeast(1)
        SPRITE_SRC_PX * scale
    }
    val srcSize = remember { IntSize(SPRITE_SRC_PX, SPRITE_SRC_PX) }

    val positionedNodes = remember(graph, viewportW, viewportH, transform, padXPx, padYPx) {
        val w = viewportW.toFloat().coerceAtLeast(1f)
        val h = viewportH.toFloat().coerceAtLeast(1f)
        val innerW = (w - padXPx * 2f).coerceAtLeast(1f)
        val innerH = (h - padYPx * 2f).coerceAtLeast(1f)
        val cx = w / 2f
        val cy = h / 2f
        graph.nodes.map { node ->
            val baseX = padXPx + node.normX * innerW
            val baseY = padYPx + node.normY * innerH
            PositionedDungeonNode(
                nodeId = node.id,
                centerX = cx + (baseX - cx) * transform.zoom + transform.panX,
                centerY = cy + (baseY - cy) * transform.zoom + transform.panY
            )
        }
    }
    val positionedById = remember(positionedNodes) { positionedNodes.associateBy { it.nodeId } }

    val hiddenCount = remember(visibilityById) {
        visibilityById.values.count { it == DungeonNodeVisibility.FOG_SHROUDED }
    }
    val floorSummary = remember(currentNode.layer, graph.layerCount, reachableIds.size, hiddenCount) {
        "Dungeon floor map. Layer ${currentNode.layer + 1} of ${graph.layerCount}. " +
            "${reachableIds.size} reachable next room(s). $hiddenCount fog-shrouded room(s)."
    }

    val goldColor = cavern.accentPrimary
    val positiveColor = cavern.verdant
    val borderColor = cavern.border
    val bgColor = cavern.background
    val plateBg = cavern.surfaceContainer
    val fogBg = cavern.surface
    val dangerColor = cavern.ember

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .onSizeChanged { size ->
                viewportW = size.width
                viewportH = size.height
            }
            .semantics { contentDescription = floorSummary }
            .testTag("pixel_floor_map_canvas")
            .pointerInput(viewportW, viewportH, transform) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val next = DungeonZoomMapSpec.clampTransform(
                        zoom = transform.zoom * zoomChange,
                        panX = transform.panX + pan.x,
                        panY = transform.panY + pan.y,
                        viewportWidthPx = viewportW.toFloat(),
                        viewportHeightPx = viewportH.toFloat()
                    )
                    onTransformChange(next)
                }
            }
            .pointerInput(positionedNodes, nodeMap, visibilityById, minHitRadiusPx) {
                detectTapGestures(
                    onDoubleTap = { onResetTransform() },
                    onTap = { tap ->
                        val hit = DungeonZoomMapSpec.findDungeonNodeAt(
                            tapX = tap.x,
                            tapY = tap.y,
                            positions = positionedNodes,
                            minHitRadiusPx = minHitRadiusPx
                        ) ?: return@detectTapGestures
                        val vis = visibilityById[hit.nodeId] ?: DungeonNodeVisibility.FOG_SHROUDED
                        if (vis == DungeonNodeVisibility.FOG_SHROUDED) return@detectTapGestures
                        val node = nodeMap[hit.nodeId] ?: return@detectTapGestures
                        if (tokens.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        tappedRippleNode = node.id
                        onNodeTapped(node)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val innerW = (w - padXPx * 2f).coerceAtLeast(1f)
        val layerCountSafe = (graph.layerCount - 1).coerceAtLeast(1)

        // 1. Subtle cartographic layer guide ticks
        for (layer in 0 until graph.layerCount) {
            val baseX = padXPx + (0.08f + (layer.toFloat() / layerCountSafe.toFloat()) * 0.84f) * innerW
            val lx = cx + (baseX - cx) * transform.zoom + transform.panX
            if (lx in -8f..(w + 8f)) {
                drawLine(
                    color = borderColor.copy(alpha = 0.22f),
                    start = Offset(lx, 8.dp.toPx()),
                    end = Offset(lx, h - 8.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = layerDashEffect
                )
            }
        }

        // 2. Stepped pixel corridors (fog-aware: never reveal edge paths deep inside fog)
        val reachableAlpha = 0.58f + 0.34f * kotlin.math.sin(pulsePhase * Math.PI * 2.0).toFloat().coerceAtLeast(0f)
        val corridorWReachable = 2.6.dp.toPx()
        val corridorWTraversed = 2.2.dp.toPx()
        val corridorWMuted = 1.3.dp.toPx()

        for (i in graph.edges.indices) {
            val edge = graph.edges[i]
            val fromVis = visibilityById[edge.fromId] ?: DungeonNodeVisibility.FOG_SHROUDED
            val toVis = visibilityById[edge.toId] ?: DungeonNodeVisibility.FOG_SHROUDED
            if (fromVis == DungeonNodeVisibility.FOG_SHROUDED && toVis == DungeonNodeVisibility.FOG_SHROUDED) {
                continue
            }
            val p1Pos = positionedById[edge.fromId] ?: continue
            val p2Pos = positionedById[edge.toId] ?: continue
            val isTraversed = edge.fromId in visitedSet && edge.toId in visitedSet
            val isReachable = edge.fromId == currentNode.id && edge.toId in reachableIds
            val isFogEdge = toVis == DungeonNodeVisibility.FOG_SHROUDED || fromVis == DungeonNodeVisibility.FOG_SHROUDED

            val edgeColor = when {
                isReachable -> goldColor.copy(alpha = reachableAlpha)
                isTraversed -> positiveColor.copy(alpha = 0.78f)
                isFogEdge -> borderColor.copy(alpha = 0.35f)
                else -> borderColor.copy(alpha = 0.65f)
            }
            val strokeW = when {
                isReachable -> corridorWReachable
                isTraversed -> corridorWTraversed
                else -> corridorWMuted
            }
            scratchEdgePath.reset()
            val midX = (p1Pos.centerX + p2Pos.centerX) / 2f
            scratchEdgePath.moveTo(p1Pos.centerX, p1Pos.centerY)
            scratchEdgePath.lineTo(midX, p1Pos.centerY)
            scratchEdgePath.lineTo(midX, p2Pos.centerY)
            scratchEdgePath.lineTo(p2Pos.centerX, p2Pos.centerY)
            drawPath(
                path = scratchEdgePath,
                color = edgeColor,
                style = Stroke(
                    width = strokeW,
                    cap = StrokeCap.Square,
                    pathEffect = if (isFogEdge) fogDashEffect else null
                )
            )
        }

        // 3. Node frames & FilterQuality.None pixel icons (strict fog-of-war on deep rooms)
        val spriteScale = ((nodeSpritePx * transform.zoom.coerceIn(0.85f, 1.5f)) / SPRITE_SRC_PX)
            .toInt()
            .coerceIn(1, 3)
        val drawPx = SPRITE_SRC_PX * spriteScale
        val halfDraw = drawPx / 2f
        val dstSize = IntSize(drawPx, drawPx)
        val framePad = 3.dp.toPx()
        val frameStroke = 1.6.dp.toPx()

        for (i in graph.nodes.indices) {
            val node = graph.nodes[i]
            val pos = positionedById[node.id] ?: continue
            val vis = visibilityById[node.id] ?: DungeonNodeVisibility.FOG_SHROUDED
            val isSelected = node.id == selectedNodeId || node.id == tappedRippleNode

            val left = (pos.centerX - halfDraw).roundToInt()
            val top = (pos.centerY - halfDraw).roundToInt()

            if (vis == DungeonNodeVisibility.FOG_SHROUDED) {
                drawRect(
                    color = fogBg,
                    topLeft = Offset(left - framePad, top - framePad),
                    size = Size(drawPx + framePad * 2f, drawPx + framePad * 2f)
                )
                if (fogBitmap != null) {
                    drawImage(
                        image = fogBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = srcSize,
                        dstOffset = IntOffset(left, top),
                        dstSize = dstSize,
                        filterQuality = FilterQuality.None
                    )
                }
                drawRect(
                    color = borderColor.copy(alpha = 0.42f),
                    topLeft = Offset(left - framePad, top - framePad),
                    size = Size(drawPx + framePad * 2f, drawPx + framePad * 2f),
                    style = Stroke(width = 1.dp.toPx())
                )
                continue
            }

            // Reachable pulsing square beacon
            if (vis == DungeonNodeVisibility.REACHABLE) {
                val expand = framePad + 3.dp.toPx() + 6.dp.toPx() * pulsePhase
                val ringAlpha = (1f - pulsePhase).coerceIn(0.18f, 0.72f)
                drawRect(
                    color = goldColor.copy(alpha = ringAlpha),
                    topLeft = Offset(left - expand, top - expand),
                    size = Size(drawPx + expand * 2f, drawPx + expand * 2f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // Curbox calm focus frame around current node
            if (vis == DungeonNodeVisibility.CURRENT && curboxFocusActive) {
                val expand = framePad + 4.dp.toPx() + 5.dp.toPx() * pulsePhase
                drawRect(
                    color = positiveColor.copy(alpha = (1f - pulsePhase).coerceIn(0.15f, 0.65f)),
                    topLeft = Offset(left - expand, top - expand),
                    size = Size(drawPx + expand * 2f, drawPx + expand * 2f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            val plateBorder = when {
                vis == DungeonNodeVisibility.CURRENT || isSelected -> goldColor
                vis == DungeonNodeVisibility.REACHABLE -> goldColor.copy(alpha = 0.90f)
                vis == DungeonNodeVisibility.VISITED -> positiveColor.copy(alpha = 0.85f)
                node.type == DungeonNodeType.WEEKLY_BOSS && !run.isBossDefeated -> dangerColor.copy(alpha = 0.82f)
                else -> borderColor
            }
            val plateFill = when (vis) {
                DungeonNodeVisibility.CURRENT -> goldColor.copy(alpha = 0.22f)
                DungeonNodeVisibility.VISITED -> positiveColor.copy(alpha = 0.14f)
                DungeonNodeVisibility.REACHABLE -> goldColor.copy(alpha = 0.12f)
                else -> plateBg
            }

            drawRect(
                color = plateFill,
                topLeft = Offset(left - framePad, top - framePad),
                size = Size(drawPx + framePad * 2f, drawPx + framePad * 2f)
            )
            drawRect(
                color = plateBorder,
                topLeft = Offset(left - framePad, top - framePad),
                size = Size(drawPx + framePad * 2f, drawPx + framePad * 2f),
                style = Stroke(width = if (vis == DungeonNodeVisibility.CURRENT) frameStroke * 1.4f else frameStroke)
            )

            val spriteBmp = when {
                vis == DungeonNodeVisibility.CURRENT && heroBitmap != null -> heroBitmap
                node.type == DungeonNodeType.WEEKLY_BOSS && run.isBossDefeated && stairsBitmap != null -> stairsBitmap
                else -> nodeBitmaps[node.id]
            }
            if (spriteBmp != null) {
                val spriteAlpha = if (vis == DungeonNodeVisibility.LOCKED_VISIBLE) 0.65f else 1f
                drawImage(
                    image = spriteBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = srcSize,
                    dstOffset = IntOffset(left, top),
                    dstSize = dstSize,
                    alpha = spriteAlpha,
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}
