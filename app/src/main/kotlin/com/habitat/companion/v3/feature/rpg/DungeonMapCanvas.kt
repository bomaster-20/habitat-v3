package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.StippleCanvas
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.DungeonNode
import com.habitat.companion.v3.core.domain.rpg.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import kotlin.math.hypot

/**
 * Pure Compose 2D procedural dungeon map Canvas (Slice 5C).
 * - ZERO cartoon hero sprites: you are a clean glowing/accent dot traveling along diverging paths.
 * - Switches smoothly between Bezier hairline geometry and crisp stepped/pixel geometry when
 *   `LocalHabitatStyleTokens.current.rpgPixelShapesEnabled` is enabled.
 * - Displays a calm pulse ring around your dot while a Curbox focus session is active (zero lock controls).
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
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val haptic = LocalHapticFeedback.current
    val pixelMode = tokens.rpgPixelShapesEnabled
    val allowMotion = !reducedMotion && !tokens.simpleMode && tokens.motionScale > 0.05f

    val currentNode = remember(graph, run.currentNodeId) {
        graph.nodeById(run.currentNodeId) ?: graph.startNode()
    }
    val reachableIds = remember(graph, run) {
        graph.outgoingNodes(currentNode.id)
            .filter { DungeonMapGenerator.canMoveTo(run, graph, it.id) }
            .map { it.id }
            .toSet()
    }

    val dotX by animateFloatAsState(
        targetValue = currentNode.normX,
        animationSpec = if (allowMotion) {
            tween((380 / tokens.motionScale.coerceIn(0.4f, 1.5f)).toInt().coerceIn(180, 520), easing = FastOutSlowInEasing)
        } else {
            tween(0)
        },
        label = "player_dot_x"
    )
    val dotY by animateFloatAsState(
        targetValue = currentNode.normY,
        animationSpec = if (allowMotion) {
            tween((380 / tokens.motionScale.coerceIn(0.4f, 1.5f)).toInt().coerceIn(180, 520), easing = FastOutSlowInEasing)
        } else {
            tween(0)
        },
        label = "player_dot_y"
    )

    // Gentle pulse for reachable edges and Curbox focus halo (paused under reduced motion / Simple Mode).
    val pulsePhase = if (allowMotion && (reachableIds.isNotEmpty() || curboxFocusActive)) {
        val infinite = rememberInfiniteTransition(label = "dungeon_pulse")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (curboxFocusActive) 2200 else 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dungeon_pulse_val"
        ).value
    } else {
        0.4f
    }

    var lastCanvasW by remember { mutableFloatStateOf(1f) }
    var lastCanvasH by remember { mutableFloatStateOf(1f) }
    var tappedRippleNode by remember { mutableStateOf<String?>(null) }

    val visitedSet = remember(run.visitedNodeIds) { run.visitedSet }
    val nodeMap = remember(graph) { graph.nodes.associateBy { it.id } }
    val scratchEdgePath = remember { Path() }
    val scratchSigilPath = remember { Path() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val layerDashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx())) }
    }
    val surfaceLine = colors.border
    val goldColor = colors.gold
    val positiveColor = colors.positive
    val dangerColor = colors.danger
    val onSurface = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
    val bgSurface = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .testTag("dungeon_map_canvas")
    ) {
        if (tokens.stippleOpacity > 0.02f) {
            StippleCanvas(
                primaryColor = goldColor.copy(alpha = (tokens.stippleOpacity * 0.45f).coerceIn(0f, 0.35f)),
                secondaryColor = onSurfaceVariant.copy(alpha = (tokens.stippleOpacity * 0.45f).coerceIn(0f, 0.3f)),
                seed = (run.seed and 0x7FFF).toInt(),
                dotCount = 120,
                modifier = Modifier.fillMaxSize()
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(graph, run) {
                    detectTapGestures { tapOffset ->
                        val padX = 24.dp.toPx()
                        val padY = 24.dp.toPx()
                        val innerW = (lastCanvasW - padX * 2f).coerceAtLeast(1f)
                        val innerH = (lastCanvasH - padY * 2f).coerceAtLeast(1f)
                        val hitRadius = 32.dp.toPx()
                        val nearest = graph.nodes.minByOrNull { node ->
                            val pt = Offset(padX + node.normX * innerW, padY + node.normY * innerH)
                            hypot(tapOffset.x - pt.x, tapOffset.y - pt.y)
                        }
                        if (nearest != null) {
                            val pt = Offset(padX + nearest.normX * innerW, padY + nearest.normY * innerH)
                            if (hypot(tapOffset.x - pt.x, tapOffset.y - pt.y) <= hitRadius) {
                                if (tokens.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                tappedRippleNode = nearest.id
                                onNodeTapped(nearest)
                            }
                        }
                    }
                }
        ) {
            lastCanvasW = size.width
            lastCanvasH = size.height

            val padX = 24.dp.toPx()
            val padY = 24.dp.toPx()
            val innerW = (size.width - padX * 2f).coerceAtLeast(1f)
            val innerH = (size.height - padY * 2f).coerceAtLeast(1f)

            fun posOf(node: DungeonNode): Offset =
                Offset(padX + node.normX * innerW, padY + node.normY * innerH)

            // 1. Subtle layer guide hairlines (cartographic blueprint feel, cached PathEffect)
            for (layer in 0 until graph.layerCount) {
                val lx = padX + (0.08f + (layer.toFloat() / (graph.layerCount - 1).toFloat()) * 0.84f) * innerW
                drawLine(
                    color = surfaceLine.copy(alpha = 0.28f),
                    start = Offset(lx, padY * 0.6f),
                    end = Offset(lx, size.height - padY * 0.6f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = layerDashEffect
                )
            }

            // 2. Diverging edges (reusing remembered nodeMap & scratchEdgePath)
            val reachableAlpha = 0.55f + 0.35f * kotlin.math.sin(pulsePhase * Math.PI * 2.0).toFloat().coerceAtLeast(0f)
            for (edge in graph.edges) {
                val from = nodeMap[edge.fromId] ?: continue
                val to = nodeMap[edge.toId] ?: continue
                val p1 = posOf(from)
                val p2 = posOf(to)
                val isTraversed = from.id in visitedSet && to.id in visitedSet
                val isReachableEdge = from.id == currentNode.id && to.id in reachableIds
                val edgeColor = when {
                    isReachableEdge -> goldColor.copy(alpha = reachableAlpha)
                    isTraversed -> positiveColor.copy(alpha = 0.72f)
                    from.id == currentNode.id -> goldColor.copy(alpha = 0.30f)
                    else -> surfaceLine.copy(alpha = 0.62f)
                }
                val strokeW = when {
                    isReachableEdge -> 2.4.dp.toPx()
                    isTraversed -> 2.dp.toPx()
                    else -> 1.15.dp.toPx()
                }
                drawDungeonEdge(
                    path = scratchEdgePath,
                    start = p1,
                    end = p2,
                    color = edgeColor,
                    strokeWidth = strokeW,
                    pixelMode = pixelMode
                )
            }

            // 3. Node sigils (monochrome / active-theme geometric or crisp stepped pixel shapes)
            for (node in graph.nodes) {
                val center = posOf(node)
                val isCurrent = node.id == currentNode.id
                val isVisited = node.id in visitedSet
                val isReachable = node.id in reachableIds
                val isSelected = node.id == selectedNodeId || node.id == tappedRippleNode

                val accent = when (node.type) {
                    DungeonNodeType.WEEKLY_BOSS -> if (run.isBossDefeated) positiveColor else dangerColor
                    DungeonNodeType.LOOT_CACHE -> goldColor
                    DungeonNodeType.CRIT_SHRINE -> dangerColor.copy(alpha = 0.9f)
                    DungeonNodeType.STORY_BEACON -> onSurface
                    DungeonNodeType.REST_CAMP -> positiveColor
                    DungeonNodeType.START -> positiveColor
                    DungeonNodeType.TASK_ROOM -> onSurfaceVariant
                }

                // Subtle reachable halo ring
                if (isReachable) {
                    val ringScale = 1f + 0.25f * pulsePhase
                    val ringAlpha = (1f - pulsePhase).coerceIn(0.15f, 0.7f)
                    if (pixelMode) {
                        val half = 15.dp.toPx() * ringScale
                        drawRect(
                            color = goldColor.copy(alpha = ringAlpha * 0.6f),
                            topLeft = Offset(center.x - half, center.y - half),
                            size = Size(half * 2f, half * 2f),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    } else {
                        drawCircle(
                            color = goldColor.copy(alpha = ringAlpha * 0.6f),
                            radius = 15.dp.toPx() * ringScale,
                            center = center,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }

                // Node plate
                val baseRadius = when (node.type) {
                    DungeonNodeType.WEEKLY_BOSS -> 15.dp.toPx()
                    DungeonNodeType.START -> 10.dp.toPx()
                    else -> 11.dp.toPx()
                }
                val plateFill = when {
                    isVisited -> accent.copy(alpha = 0.18f)
                    isReachable -> goldColor.copy(alpha = 0.14f)
                    else -> bgSurface
                }
                val plateStroke = when {
                    isCurrent || isSelected -> goldColor
                    isReachable -> goldColor.copy(alpha = 0.85f)
                    isVisited -> positiveColor.copy(alpha = 0.7f)
                    node.type == DungeonNodeType.WEEKLY_BOSS -> accent.copy(alpha = 0.8f)
                    else -> surfaceLine
                }

                drawNodeSigil(
                    sigilPath = scratchSigilPath,
                    center = center,
                    radius = baseRadius,
                    type = node.type,
                    fillColor = plateFill,
                    strokeColor = plateStroke,
                    accentColor = accent,
                    pixelMode = pixelMode
                )
            }

            // 4. Player indicator: minimal glowing/accent dot smoothly traveling along the path
            val playerCenter = Offset(padX + dotX * innerW, padY + dotY * innerH)

            if (curboxFocusActive) {
                // Subtle calm breathing halo when a Curbox focus session is active (zero bypass controls).
                val calmR = 16.dp.toPx() + 8.dp.toPx() * pulsePhase
                val calmAlpha = ((1f - pulsePhase) * 0.55f).coerceIn(0.08f, 0.55f)
                drawCircle(
                    color = positiveColor.copy(alpha = calmAlpha),
                    radius = calmR,
                    center = playerCenter,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }

            // Soft outer glow
            if (pixelMode) {
                val gs = 10.dp.toPx()
                drawRect(
                    color = goldColor.copy(alpha = 0.25f),
                    topLeft = Offset(playerCenter.x - gs, playerCenter.y - gs),
                    size = Size(gs * 2f, gs * 2f)
                )
                val ds = 5.dp.toPx()
                drawRect(
                    color = goldColor,
                    topLeft = Offset(playerCenter.x - ds, playerCenter.y - ds),
                    size = Size(ds * 2f, ds * 2f)
                )
            } else {
                drawCircle(
                    color = goldColor.copy(alpha = 0.28f),
                    radius = 11.dp.toPx(),
                    center = playerCenter
                )
                drawCircle(
                    color = goldColor,
                    radius = 5.5.dp.toPx(),
                    center = playerCenter
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 2.dp.toPx(),
                    center = playerCenter
                )
            }
        }
    }
}

private fun DrawScope.drawDungeonEdge(
    path: Path,
    start: Offset,
    end: Offset,
    color: Color,
    strokeWidth: Float,
    pixelMode: Boolean
) {
    path.reset()
    path.moveTo(start.x, start.y)
    if (pixelMode) {
        val midX = (start.x + end.x) / 2f
        path.lineTo(midX, start.y)
        path.lineTo(midX, end.y)
        path.lineTo(end.x, end.y)
    } else {
        val cx = (start.x + end.x) / 2f
        path.cubicTo(cx, start.y, cx, end.y, end.x, end.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = if (pixelMode) StrokeCap.Square else StrokeCap.Round)
    )
}

private fun DrawScope.drawNodeSigil(
    sigilPath: Path,
    center: Offset,
    radius: Float,
    type: DungeonNodeType,
    fillColor: Color,
    strokeColor: Color,
    accentColor: Color,
    pixelMode: Boolean
) {
    val strokeW = 1.5.dp.toPx()
    if (pixelMode) {
        val half = radius * 0.88f
        drawRect(
            color = fillColor,
            topLeft = Offset(center.x - half, center.y - half),
            size = Size(half * 2f, half * 2f)
        )
        drawRect(
            color = strokeColor,
            topLeft = Offset(center.x - half, center.y - half),
            size = Size(half * 2f, half * 2f),
            style = Stroke(width = strokeW)
        )
    } else {
        drawCircle(color = fillColor, radius = radius, center = center)
        drawCircle(color = strokeColor, radius = radius, center = center, style = Stroke(width = strokeW))
    }

    // Minimalist inner geometric sigil per node type (zero cartoon icons)
    val s = radius * 0.44f
    when (type) {
        DungeonNodeType.START -> {
            drawCircle(color = accentColor, radius = s * 0.55f, center = center)
        }
        DungeonNodeType.LOOT_CACHE -> {
            // Crisp diamond cache mark (reusing scratch sigilPath)
            sigilPath.reset()
            sigilPath.moveTo(center.x, center.y - s)
            sigilPath.lineTo(center.x + s, center.y)
            sigilPath.lineTo(center.x, center.y + s)
            sigilPath.lineTo(center.x - s, center.y)
            sigilPath.close()
            drawPath(sigilPath, color = accentColor, style = Stroke(width = 1.5.dp.toPx()))
        }
        DungeonNodeType.CRIT_SHRINE -> {
            // Sharp upward chevron / edge (reusing scratch sigilPath)
            sigilPath.reset()
            sigilPath.moveTo(center.x, center.y - s)
            sigilPath.lineTo(center.x + s * 0.85f, center.y + s * 0.7f)
            sigilPath.lineTo(center.x - s * 0.85f, center.y + s * 0.7f)
            sigilPath.close()
            drawPath(sigilPath, color = accentColor, style = Stroke(width = 1.5.dp.toPx()))
        }
        DungeonNodeType.REST_CAMP -> {
            // Calm horizontal bar
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(center.x - s, center.y - 1.5.dp.toPx()),
                size = Size(s * 2f, 3.dp.toPx()),
                cornerRadius = if (pixelMode) CornerRadius.Zero else CornerRadius(2.dp.toPx())
            )
        }
        DungeonNodeType.STORY_BEACON -> {
            // Minimal folio crosshair
            drawLine(accentColor, Offset(center.x, center.y - s), Offset(center.x, center.y + s), 1.4.dp.toPx())
            drawLine(accentColor, Offset(center.x - s * 0.7f, center.y), Offset(center.x + s * 0.7f, center.y), 1.4.dp.toPx())
        }
        DungeonNodeType.WEEKLY_BOSS -> {
            // Double-ring / stepped boss sigil
            if (pixelMode) {
                val inner = s * 0.9f
                drawRect(accentColor, Offset(center.x - inner, center.y - inner), Size(inner * 2f, inner * 2f), style = Stroke(2.dp.toPx()))
                val core = s * 0.35f
                drawRect(accentColor, Offset(center.x - core, center.y - core), Size(core * 2f, core * 2f))
            } else {
                drawCircle(accentColor, radius = s * 0.95f, center = center, style = Stroke(width = 1.8.dp.toPx()))
                drawCircle(accentColor, radius = s * 0.36f, center = center)
            }
        }
        DungeonNodeType.TASK_ROOM -> {
            val dot = s * 0.42f
            if (pixelMode) {
                drawRect(accentColor, Offset(center.x - dot, center.y - dot), Size(dot * 2f, dot * 2f))
            } else {
                drawCircle(accentColor, radius = dot, center = center)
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
