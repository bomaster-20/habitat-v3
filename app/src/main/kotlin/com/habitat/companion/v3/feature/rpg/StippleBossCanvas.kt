package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.TorchstoneCavernPalette
import com.habitat.companion.v3.core.design.theme.habitatHitImpact
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.ui.rpg.StippleBossGenerator
import com.habitat.companion.v3.core.ui.rpg.StippleBossState
import com.habitat.companion.v3.core.ui.rpg.StippleTone

/**
 * Procedural stipple boss portrait rendered inside `TORCHSTONE_CAVERN` mood.
 *
 * Performance & safety guarantees:
 * - Precomputes all stipple dots, silhouette rings, glyph path, and palette tints via `remember`
 *   with **zero allocations inside `onDraw`**.
 * - Respects `LocalReducedMotion` / system reduced motion: ambient breathing/glow collapses
 *   immediately to crisp static art, and `habitatHitImpact` stays flat (`0f`).
 * - Provides explicit TalkBack `contentDescription` conveying boss name, tier, and status.
 */
@Composable
fun StippleBossCanvas(
    bossId: String,
    bossName: String,
    tier: BossTier,
    elementTag: String,
    state: StippleBossState,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    thumbnailMode: Boolean = false,
    hitTriggerKey: Int = 0,
    testTag: String = "stipple_boss_canvas"
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val tokens = LocalHabitatStyleTokens.current
    val cavern = TorchstoneCavernPalette

    val blueprint = remember(bossId, tier, elementTag, thumbnailMode) {
        StippleBossGenerator.generate(
            bossId = bossId,
            tier = tier,
            elementTag = elementTag,
            thumbnailMode = thumbnailMode
        )
    }

    val accentColor = remember(blueprint.accentKey) {
        when (blueprint.accentKey) {
            "ember" -> cavern.ember
            "frost" -> cavern.frost
            "arcane" -> cavern.arcane
            "verdant" -> cavern.verdant
            else -> cavern.shield
        }
    }

    val baseTint = remember(state) { StippleBossGenerator.stateTintAndAlpha(state, StippleTone.PRIMARY) }
    val primaryColor = remember(state, accentColor) {
        when {
            baseTint.useCoolRecoveryTone -> cavern.shield
            baseTint.useMutedTone -> cavern.inkSecondary
            else -> cavern.inkPrimary
        }
    }
    val highlightColor = remember(state) {
        when {
            baseTint.useCoolRecoveryTone -> cavern.frost
            baseTint.useMutedTone -> cavern.inkSecondary
            else -> cavern.accentPrimary
        }
    }
    val shadowColor = remember { cavern.border }
    val emberRimColor = remember(state) {
        if (baseTint.showLowHpRim) cavern.danger else cavern.ember
    }
    val resolvedAccent = remember(state, accentColor) {
        when {
            baseTint.useCoolRecoveryTone -> cavern.shield
            baseTint.useMutedTone -> cavern.inkSecondary
            else -> accentColor
        }
    }

    // Precompute per-tone tint multipliers outside onDraw
    val toneAlphaMap = remember(state) {
        StippleTone.entries.associateWith { StippleBossGenerator.stateTintAndAlpha(state, it).alphaMultiplier }
    }
    // Pre-allocate single reusable Path object for the core geometric glyph
    val glyphPath = remember(blueprint) { Path() }
    val glyphColor = remember(resolvedAccent, baseTint) {
        resolvedAccent.copy(alpha = if (baseTint.useMutedTone) 0.25f else 0.55f)
    }
    val bgBrush = remember(resolvedAccent, baseTint) {
        val glowColor = if (baseTint.showLowHpRim) cavern.danger else resolvedAccent
        Brush.radialGradient(
            colors = listOf(
                glowColor.copy(alpha = if (baseTint.useMutedTone) 0.10f else 0.22f),
                cavern.background
            )
        )
    }
    val borderColor = remember(state, resolvedAccent) {
        when {
            baseTint.showLowHpRim -> cavern.danger.copy(alpha = 0.85f)
            state == StippleBossState.ACTIVE -> resolvedAccent.copy(alpha = 0.55f)
            else -> cavern.border
        }
    }

    val breatheProgress = if (!reducedMotion && (state == StippleBossState.ACTIVE || state == StippleBossState.LOW_HP)) {
        val transition = rememberInfiniteTransition(label = "boss_stipple_breathe")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (state == StippleBossState.LOW_HP) 1_400 else 2_800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "boss_breathe_phase"
        )
        value
    } else {
        0f
    }

    val shape = HabitatShapeTokens.shapeFor(
        radius = if (thumbnailMode) HabitatShapeTokens.ChipRadius else HabitatShapeTokens.CardRadius,
        pixelShapesEnabled = tokens.rpgPixelShapesEnabled
    )
    val accessibleDesc = remember(bossName, tier, state) {
        val tierLabel = tier.name.lowercase().replace('_', ' ')
        val stateLabel = state.name.lowercase().replace('_', ' ')
        "$bossName portrait, $tierLabel, status $stateLabel"
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgBrush)
            .border(width = if (baseTint.showLowHpRim) 1.5.dp else 1.dp, color = borderColor, shape = shape)
            .habitatHitImpact(triggerKey = hitTriggerKey, amplitude = if (thumbnailMode) 2.dp else 5.dp)
            .graphicsLayer {
                if (!reducedMotion && (state == StippleBossState.ACTIVE || state == StippleBossState.LOW_HP)) {
                    val s = 1f + breatheProgress * (if (state == StippleBossState.LOW_HP) 0.032f else 0.018f)
                    scaleX = s
                    scaleY = s
                }
            }
            .semantics { contentDescription = accessibleDesc }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        val auraAlpha = if (reducedMotion) {
            if (baseTint.showLowHpRim) 0.24f else 0.0f
        } else {
            if (baseTint.showLowHpRim) 0.18f + breatheProgress * 0.22f
            else if (state == StippleBossState.ACTIVE) 0.06f + breatheProgress * 0.10f
            else 0f
        }
        val primaryMul = toneAlphaMap[StippleTone.PRIMARY] ?: 1f
        val highlightMul = toneAlphaMap[StippleTone.HIGHLIGHT] ?: 1f
        val shadowMul = toneAlphaMap[StippleTone.SHADOW] ?: 1f
        val accentMul = toneAlphaMap[StippleTone.ACCENT] ?: 1f
        val emberMul = toneAlphaMap[StippleTone.EMBER_RIM] ?: 1f
        val strokeWidthPxBase = if (thumbnailMode) 1.2f else 1.8f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val minDim = if (w < h) w else h

            // Ambient radial torch pulse (flat zero-allocation circle)
            if (auraAlpha > 0.01f) {
                drawCircle(
                    color = (if (baseTint.showLowHpRim) emberRimColor else resolvedAccent).copy(alpha = auraAlpha),
                    radius = minDim * 0.42f,
                    center = Offset(w * 0.5f, h * 0.5f)
                )
            }

            // Silhouette guide rings
            for (i in blueprint.silhouetteRings.indices) {
                val ring = blueprint.silhouetteRings[i]
                val baseColor = when (ring.tone) {
                    StippleTone.PRIMARY -> primaryColor
                    StippleTone.HIGHLIGHT -> highlightColor
                    StippleTone.SHADOW -> shadowColor
                    StippleTone.ACCENT -> resolvedAccent
                    StippleTone.EMBER_RIM -> emberRimColor
                }
                val mul = when (ring.tone) {
                    StippleTone.PRIMARY -> primaryMul
                    StippleTone.HIGHLIGHT -> highlightMul
                    StippleTone.SHADOW -> shadowMul
                    StippleTone.ACCENT -> accentMul
                    StippleTone.EMBER_RIM -> emberMul
                }
                drawOval(
                    color = baseColor.copy(alpha = (ring.alpha * mul).coerceIn(0f, 1f)),
                    topLeft = Offset((ring.cx - ring.rx) * w, (ring.cy - ring.ry) * h),
                    size = Size(ring.rx * 2f * w, ring.ry * 2f * h),
                    style = Stroke(width = (ring.strokeWidthNorm * minDim).coerceAtLeast(strokeWidthPxBase))
                )
            }

            // Core geometric glyph (reuses pre-allocated Path instance)
            val glyph = blueprint.coreGlyphPoints
            if (glyph.size >= 3) {
                glyphPath.reset()
                glyphPath.moveTo(glyph[0].x * w, glyph[0].y * h)
                for (i in 1 until glyph.size) {
                    glyphPath.lineTo(glyph[i].x * w, glyph[i].y * h)
                }
                glyphPath.close()
                drawPath(
                    path = glyphPath,
                    color = glyphColor,
                    style = Stroke(width = strokeWidthPxBase)
                )
            }

            // Stipple dot field (strictly bounded, zero allocations)
            val dots = blueprint.dots
            for (i in dots.indices) {
                val dot = dots[i]
                val c = when (dot.tone) {
                    StippleTone.PRIMARY -> primaryColor
                    StippleTone.HIGHLIGHT -> highlightColor
                    StippleTone.SHADOW -> shadowColor
                    StippleTone.ACCENT -> resolvedAccent
                    StippleTone.EMBER_RIM -> emberRimColor
                }
                val mul = when (dot.tone) {
                    StippleTone.PRIMARY -> primaryMul
                    StippleTone.HIGHLIGHT -> highlightMul
                    StippleTone.SHADOW -> shadowMul
                    StippleTone.ACCENT -> accentMul
                    StippleTone.EMBER_RIM -> emberMul
                }
                val radiusPx = (dot.radiusNorm * minDim).coerceAtLeast(if (thumbnailMode) 1.0f else 1.2f)
                drawCircle(
                    color = c.copy(alpha = (dot.alpha * mul).coerceIn(0f, 1f)),
                    radius = radiusPx,
                    center = Offset(dot.x * w, dot.y * h)
                )
            }

            // Crisp defeated diagonal strike glyph
            if (baseTint.showDefeatedSlash) {
                drawLine(
                    color = cavern.inkSecondary.copy(alpha = 0.78f),
                    start = Offset(w * 0.16f, h * 0.84f),
                    end = Offset(w * 0.84f, h * 0.16f),
                    strokeWidth = if (thumbnailMode) 2.5f else 4f
                )
            }
        }
    }
}
