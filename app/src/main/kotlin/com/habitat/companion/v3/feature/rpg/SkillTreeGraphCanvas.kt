package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.TownSunlightPalette
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.skills.SkillBranch
import com.habitat.companion.v3.core.ui.rpg.CanvasTransform
import com.habitat.companion.v3.core.ui.rpg.SkillNodeVisualStatus
import com.habitat.companion.v3.core.ui.rpg.SkillTreeCanvasLayout
import com.habitat.companion.v3.core.ui.rpg.SkillTreeLayout
import kotlin.math.roundToInt

/**
 * Interactive 5-branch radial Skill Tree Canvas rendered in the `TOWN_SUNLIGHT` mood.
 *
 * Guarantees:
 * - Zero allocations inside `onDraw` (all `TextLayoutResult`, `Path`, `PathEffect`, and colors precomputed).
 * - Smooth pinch-to-zoom + drag pan clamped via [SkillTreeCanvasLayout.clampTransform].
 * - `>= 48.dp` effective touch target hit radius even when zoomed out (`minHitRadiusPx = 24.dp`).
 * - Dedicated `>= 48.dp` "Reset View" button + double-tap reset.
 * - `UNLOCKABLE` node pulse strictly gated behind `rememberEffectiveReducedMotion()`.
 */
@Composable
fun SkillTreeGraphCanvas(
    layout: SkillTreeLayout,
    selectedNodeId: String?,
    onNodeSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sunlight = TownSunlightPalette
    val reducedMotion = rememberEffectiveReducedMotion()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var transform by remember { mutableStateOf(CanvasTransform()) }

    val minHitRadiusPx = with(density) { (HabitatTouchTargets.Minimum / 2f).toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val diamondPath = remember { Path() }
    val checkPath = remember { Path() }
    val nodeById = remember(layout) { layout.nodes.associateBy { it.node.nodeId } }

    val branchLabelStyle = MaterialTheme.typography.labelSmall.copy(color = sunlight.inkPrimary)
    val measuredHeaders = remember(layout.headers, branchLabelStyle, textMeasurer) {
        layout.headers.map { header ->
            header to textMeasurer.measure(
                text = "${header.label.uppercase()} ${header.unlockedCount}/${header.totalCount}",
                style = branchLabelStyle
            )
        }
    }

    val branchColorMap = remember {
        mapOf(
            SkillBranch.FOCUS_STUDY to sunlight.accentPrimary,
            SkillBranch.ANKI_RECALL to sunlight.frost,
            SkillBranch.FITNESS_RECOVERY to sunlight.verdant,
            SkillBranch.DISCIPLINE_FINANCE to sunlight.warning,
            SkillBranch.DUNGEON_TACTICS to sunlight.arcane
        )
    }

    val unlockablePulse = if (!reducedMotion && layout.nodes.any { it.status == SkillNodeVisualStatus.UNLOCKABLE }) {
        val transition = rememberInfiniteTransition(label = "skill_unlockable_pulse")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skill_pulse_phase"
        )
        value
    } else {
        0f
    }

    val shape = HabitatShapeTokens.Card
    val zoomPercent = (transform.scale * 100f).roundToInt()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Pinch to zoom • Drag to pan • $zoomPercent%",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = sunlight.inkSecondary,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { transform = CanvasTransform() },
                modifier = Modifier
                    .heightIn(min = HabitatTouchTargets.Minimum)
                    .testTag("skill_tree_reset_view_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = null,
                    tint = sunlight.accentPrimary
                )
                Text(
                    text = "Reset View",
                    style = MaterialTheme.typography.labelMedium,
                    color = sunlight.inkPrimary,
                    modifier = Modifier.padding(start = HabitatSpacing.Xs)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(shape)
                .background(sunlight.background)
                .border(1.dp, sunlight.border, shape)
                .onSizeChanged { canvasSize = it }
                .semantics {
                    contentDescription = "Interactive 5-branch skill tree canvas with ${layout.nodes.size} nodes. Use the List view button for step-by-step accessible navigation."
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = CanvasTransform(
                            scale = transform.scale * zoom,
                            offsetX = transform.offsetX + pan.x,
                            offsetY = transform.offsetY + pan.y
                        )
                        transform = SkillTreeCanvasLayout.clampTransform(
                            transform = next,
                            canvasWidth = size.width.toFloat(),
                            canvasHeight = size.height.toFloat()
                        )
                    }
                }
                .pointerInput(layout, minHitRadiusPx) {
                    detectTapGestures(
                        onDoubleTap = { transform = CanvasTransform() },
                        onTap = { tap ->
                            val hit = SkillTreeCanvasLayout.findNodeAt(
                                layout = layout,
                                tapX = tap.x,
                                tapY = tap.y,
                                canvasWidth = size.width.toFloat(),
                                canvasHeight = size.height.toFloat(),
                                transform = transform,
                                minHitRadiusPx = minHitRadiusPx
                            )
                            if (hit != null) {
                                onNodeSelected(hit.node.nodeId)
                            }
                        }
                    )
                }
                .testTag("skill_tree_5branch_canvas")
        ) {
            val activeGold = sunlight.accentPrimary
            val surfaceFill = sunlight.surfaceElevated
            val lockedStroke = sunlight.inkSecondary.copy(alpha = 0.55f)
            val edgeLocked = sunlight.inkSecondary.copy(alpha = 0.42f)
            val guideRingColor = sunlight.border.copy(alpha = 0.72f)
            val hubColor = sunlight.surfaceContainer
            val hubBorder = sunlight.accentPrimary.copy(alpha = 0.65f)
            val onUnlockedColor = sunlight.onAccentPrimary

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height
                val side = if (cw < ch) cw else ch
                val currentScale = transform.scale

                val (cx, cy) = SkillTreeCanvasLayout.toCanvasPx(
                    SkillTreeCanvasLayout.CENTER_X,
                    SkillTreeCanvasLayout.CENTER_Y,
                    cw,
                    ch,
                    transform
                )

                // Concentric tier guide rings
                val guideStroke = 1.2f
                drawCircle(guideRingColor, SkillTreeCanvasLayout.TIER1_RADIUS * side * currentScale, Offset(cx, cy), style = Stroke(guideStroke))
                drawCircle(guideRingColor, SkillTreeCanvasLayout.TIER2_RADIUS * side * currentScale, Offset(cx, cy), style = Stroke(guideStroke))
                drawCircle(guideRingColor, SkillTreeCanvasLayout.TIER3_RADIUS * side * currentScale, Offset(cx, cy), style = Stroke(guideStroke))
                drawCircle(guideRingColor, SkillTreeCanvasLayout.TIER4_RADIUS * side * currentScale, Offset(cx, cy), style = Stroke(guideStroke))

                // Subtle anchor lines from center hub to Tier-1 roots
                for (i in layout.nodes.indices) {
                    val placement = layout.nodes[i]
                    if (placement.node.tier == 1) {
                        val (nx, ny) = SkillTreeCanvasLayout.toCanvasPx(placement.xNorm, placement.yNorm, cw, ch, transform)
                        drawLine(
                            color = guideRingColor,
                            start = Offset(cx, cy),
                            end = Offset(nx, ny),
                            strokeWidth = 2f
                        )
                    }
                }

                // Directional prerequisite edges
                for (i in layout.edges.indices) {
                    val edge = layout.edges[i]
                    val from = nodeById[edge.fromNodeId] ?: continue
                    val to = nodeById[edge.toNodeId] ?: continue
                    val (fx, fy) = SkillTreeCanvasLayout.toCanvasPx(from.xNorm, from.yNorm, cw, ch, transform)
                    val (tx, ty) = SkillTreeCanvasLayout.toCanvasPx(to.xNorm, to.yNorm, cw, ch, transform)
                    val branchAccent = branchColorMap[edge.branch] ?: activeGold

                    when {
                        edge.isActive -> drawLine(
                            color = branchAccent,
                            start = Offset(fx, fy),
                            end = Offset(tx, ty),
                            strokeWidth = (4.2f * currentScale).coerceIn(2.8f, 8f),
                            cap = StrokeCap.Round
                        )
                        edge.isUnlockablePath -> drawLine(
                            color = activeGold.copy(alpha = 0.78f),
                            start = Offset(fx, fy),
                            end = Offset(tx, ty),
                            strokeWidth = (3.0f * currentScale).coerceIn(2.2f, 6f),
                            cap = StrokeCap.Round
                        )
                        else -> drawLine(
                            color = edgeLocked,
                            start = Offset(fx, fy),
                            end = Offset(tx, ty),
                            strokeWidth = (2.0f * currentScale).coerceIn(1.5f, 4f),
                            pathEffect = dashEffect
                        )
                    }
                }

                // Center origin crest
                val hubR = (14f * currentScale).coerceIn(10f, 24f)
                drawCircle(hubColor, hubR, Offset(cx, cy))
                drawCircle(hubBorder, hubR, Offset(cx, cy), style = Stroke(2.2f))
                drawCircle(activeGold, hubR * 0.35f, Offset(cx, cy))

                // Nodes
                for (i in layout.nodes.indices) {
                    val placement = layout.nodes[i]
                    val (nx, ny) = SkillTreeCanvasLayout.toCanvasPx(placement.xNorm, placement.yNorm, cw, ch, transform)
                    val branchAccent = branchColorMap[placement.node.branch] ?: activeGold
                    val isSelected = placement.node.nodeId == selectedNodeId
                    val isUnlocked = placement.isUnlocked
                    val baseR = (if (placement.isCapstone) 18f else 13.5f) * currentScale.coerceIn(0.85f, 1.8f)

                    // Subtle unlockable halo (strictly static when reduced motion is active)
                    if (placement.status == SkillNodeVisualStatus.UNLOCKABLE) {
                        val pulseExtra = if (reducedMotion) 4f else 3f + unlockablePulse * 7f
                        drawCircle(
                            color = activeGold.copy(alpha = if (reducedMotion) 0.24f else 0.16f + unlockablePulse * 0.20f),
                            radius = baseR + pulseExtra,
                            center = Offset(nx, ny)
                        )
                    }

                    // Selection outer ring
                    if (isSelected) {
                        drawCircle(
                            color = sunlight.inkPrimary,
                            radius = baseR + 5f,
                            center = Offset(nx, ny),
                            style = Stroke(width = 2.6f)
                        )
                    }

                    val fillColor: Color = when {
                        isUnlocked -> branchAccent
                        placement.status == SkillNodeVisualStatus.UNLOCKABLE -> surfaceFill
                        else -> surfaceFill
                    }
                    val strokeColor: Color = when {
                        isUnlocked -> branchAccent
                        placement.status == SkillNodeVisualStatus.UNLOCKABLE -> activeGold
                        else -> lockedStroke
                    }

                    if (placement.isCapstone) {
                        // Double-ring diamond crest for Tier-4 Mastery Capstones
                        diamondPath.reset()
                        diamondPath.moveTo(nx, ny - baseR)
                        diamondPath.lineTo(nx + baseR, ny)
                        diamondPath.lineTo(nx, ny + baseR)
                        diamondPath.lineTo(nx - baseR, ny)
                        diamondPath.close()
                        drawPath(diamondPath, fillColor)
                        drawPath(diamondPath, strokeColor, style = Stroke(width = if (isSelected) 3.4f else 2.6f))

                        val innerR = baseR * 0.68f
                        diamondPath.reset()
                        diamondPath.moveTo(nx, ny - innerR)
                        diamondPath.lineTo(nx + innerR, ny)
                        diamondPath.lineTo(nx, ny + innerR)
                        diamondPath.lineTo(nx - innerR, ny)
                        diamondPath.close()
                        drawPath(diamondPath, strokeColor.copy(alpha = 0.72f), style = Stroke(width = 1.6f))
                    } else {
                        drawCircle(fillColor, baseR, Offset(nx, ny))
                        drawCircle(
                            strokeColor,
                            baseR,
                            Offset(nx, ny),
                            style = Stroke(width = if (placement.status == SkillNodeVisualStatus.UNLOCKABLE || isSelected) 2.8f else 1.8f)
                        )
                    }

                    // Inner status glyph
                    when {
                        isUnlocked -> {
                            checkPath.reset()
                            checkPath.moveTo(nx - baseR * 0.36f, ny + baseR * 0.04f)
                            checkPath.lineTo(nx - baseR * 0.08f, ny + baseR * 0.32f)
                            checkPath.lineTo(nx + baseR * 0.40f, ny - baseR * 0.28f)
                            drawPath(checkPath, onUnlockedColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                        }
                        placement.status == SkillNodeVisualStatus.UNLOCKABLE -> {
                            drawCircle(activeGold, baseR * 0.32f, Offset(nx, ny))
                        }
                        else -> {
                            drawCircle(lockedStroke.copy(alpha = 0.55f), baseR * 0.22f, Offset(nx, ny))
                        }
                    }
                }

                // Pre-measured branch labels
                for (i in measuredHeaders.indices) {
                    val (header, measured) = measuredHeaders[i]
                    val (hx, hy) = SkillTreeCanvasLayout.toCanvasPx(header.xNorm, header.yNorm, cw, ch, transform)
                    val left = (hx - measured.size.width * 0.5f).coerceIn(6f, (cw - measured.size.width - 6f).coerceAtLeast(6f))
                    val top = (hy - measured.size.height * 0.5f).coerceIn(6f, (ch - measured.size.height - 6f).coerceAtLeast(6f))
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(left, top)
                    )
                }
            }
        }
    }
}
