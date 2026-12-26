package com.habitat.companion.v3.feature.rpg

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.LocalHabitatRpgPalette
import com.habitat.companion.v3.core.design.theme.habitatHitImpact
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.ui.rpg.ForgeBeatKind
import com.habitat.companion.v3.core.ui.rpg.ForgeBeatTimeline
import com.habitat.companion.v3.core.ui.rpg.ForgeSparkColorRole
import com.habitat.companion.v3.core.ui.rpg.ShopForgeMotionSpec
import com.habitat.companion.v3.core.ui.rpg.ShopReceiptBeat
import com.habitat.companion.v3.core.ui.rpg.ShopReceiptKind

/**
 * GPU-only, zero-`onDraw`-allocation anvil strike & capped radial spark stage for Forge outcomes.
 * Strictly respects `rememberEffectiveReducedMotion()` and TalkBack `LiveRegionMode.Polite`.
 */
@Composable
fun ForgeAnvilImpactStage(
    beat: ForgeBeatTimeline,
    modifier: Modifier = Modifier
) {
    val sun = LocalHabitatRpgPalette.current
    val reducedMotion = rememberEffectiveReducedMotion()
    val progress = remember { Animatable(1f) }
    val anvilPath = remember { Path() }

    LaunchedEffect(beat.sequenceId, reducedMotion) {
        if (reducedMotion || beat.durationMs <= 0L || beat.kind == ForgeBeatKind.IDLE) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = beat.durationMs.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val accentColor = when (beat.kind) {
        ForgeBeatKind.UPGRADED -> sun.ember
        ForgeBeatKind.FORGED_NEW -> sun.accentPrimary
        ForgeBeatKind.SALVAGED_MAX_TIER -> sun.shield
        ForgeBeatKind.IDLE, ForgeBeatKind.NO_CHANGE -> sun.border
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = sun.surface,
        contentColor = sun.inkPrimary,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .habitatHitImpact(
                triggerKey = if (reducedMotion) 0 else beat.hitImpactTriggerKey,
                amplitude = 4.dp
            )
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = beat.announcementText
            }
            .testTag("forge_impact_stage")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HabitatSpacing.Md, vertical = HabitatSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 76.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(sun.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(72.dp, 60.dp)) {
                    val p = progress.value
                    val w = size.width
                    val h = size.height
                    val centerX = w * 0.5f
                    val anvilTopY = h * 0.62f

                    // Geometric anvil silhouette (reuses pre-allocated Path)
                    anvilPath.reset()
                    anvilPath.moveTo(w * 0.22f, anvilTopY)
                    anvilPath.lineTo(w * 0.80f, anvilTopY)
                    anvilPath.lineTo(w * 0.66f, anvilTopY + h * 0.14f)
                    anvilPath.lineTo(w * 0.72f, h * 0.88f)
                    anvilPath.lineTo(w * 0.28f, h * 0.88f)
                    anvilPath.lineTo(w * 0.34f, anvilTopY + h * 0.14f)
                    anvilPath.close()
                    drawPath(path = anvilPath, color = sun.inkSecondary.copy(alpha = 0.88f))

                    // Hammer drop strictly following pure-Kotlin curve
                    if (beat.kind != ForgeBeatKind.NO_CHANGE) {
                        val drop = ShopForgeMotionSpec.anvilHammerDropFraction(
                            progress = p,
                            strikeFraction = beat.anvilStrikeFraction,
                            reducedMotion = reducedMotion
                        )
                        val hammerRotation = -42f + 42f * drop
                        val pivotX = w * 0.22f
                        val pivotY = h * 0.36f
                        withTransform({
                            rotate(degrees = hammerRotation, pivot = Offset(pivotX, pivotY))
                        }) {
                            drawLine(
                                color = sun.inkPrimary,
                                start = Offset(pivotX, pivotY),
                                end = Offset(w * 0.52f, pivotY + h * 0.14f),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawRoundRect(
                                color = accentColor,
                                topLeft = Offset(w * 0.44f, pivotY + h * 0.04f),
                                size = Size(w * 0.18f, h * 0.20f),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }

                    // Capped deterministic radial sparks (zero allocations)
                    if (!reducedMotion && beat.sparks.isNotEmpty()) {
                        val burstRadius = minOf(w, h) * 0.58f
                        val originX = centerX
                        val originY = anvilTopY - 2.dp.toPx()
                        for (i in beat.sparks.indices) {
                            val spark = beat.sparks[i]
                            val sample = ShopForgeMotionSpec.evaluateSparkAt(spark, p, reducedMotion = false)
                            if (sample.alpha > 0.01f) {
                                val sparkColor = when (spark.colorRole) {
                                    ForgeSparkColorRole.ACCENT -> sun.accentPrimary
                                    ForgeSparkColorRole.EMBER -> sun.ember
                                    ForgeSparkColorRole.ARCANE -> sun.arcane
                                    ForgeSparkColorRole.SHIELD -> sun.shield
                                }
                                drawCircle(
                                    color = sparkColor.copy(alpha = sample.alpha),
                                    radius = spark.radiusDp.dp.toPx() * sample.radiusScale,
                                    center = Offset(
                                        x = originX + sample.offsetXFraction * burstRadius,
                                        y = originY + sample.offsetYFraction * burstRadius
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = beat.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = sun.inkPrimary
                )
                Text(
                    text = beat.detail,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = sun.inkSecondary
                )
                beat.deltaLabel?.let { delta ->
                    Text(
                        text = delta,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = accentColor
                    )
                }
            }
        }
    }
}

/**
 * Compact receipt confirmation banner for Shop purchases, relic equip/unequip, or declines.
 * Uses GPU-only `graphicsLayer` scale pop and collapses flat under reduced motion.
 */
@Composable
fun ShopReceiptBanner(
    receipt: ShopReceiptBeat,
    modifier: Modifier = Modifier
) {
    val sun = LocalHabitatRpgPalette.current
    val reducedMotion = rememberEffectiveReducedMotion()
    val progress = remember { Animatable(1f) }

    LaunchedEffect(receipt.sequenceId, reducedMotion) {
        if (reducedMotion || receipt.durationMs <= 0L || receipt.kind == ShopReceiptKind.IDLE) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = receipt.durationMs.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val toneColor = when (receipt.kind) {
        ShopReceiptKind.PURCHASED -> sun.accentPrimary
        ShopReceiptKind.EQUIPPED -> sun.accentSecondary
        ShopReceiptKind.UNEQUIPPED -> sun.shield
        ShopReceiptKind.REJECTED -> sun.ember
        ShopReceiptKind.IDLE -> sun.inkSecondary
    }
    val icon = when (receipt.kind) {
        ShopReceiptKind.PURCHASED -> Icons.Rounded.CheckCircle
        ShopReceiptKind.EQUIPPED, ShopReceiptKind.UNEQUIPPED -> Icons.Rounded.Shield
        ShopReceiptKind.REJECTED, ShopReceiptKind.IDLE -> Icons.Rounded.Info
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = sun.surfaceContainer,
        contentColor = sun.inkPrimary,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = ShopForgeMotionSpec.receiptPopScale(progress.value, reducedMotion)
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = receipt.announcementText
            }
            .testTag("shop_receipt_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = HabitatSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
        ) {
            Icon(icon, contentDescription = null, tint = toneColor, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(receipt.title, style = MaterialTheme.typography.titleSmall, color = sun.inkPrimary)
                Text(receipt.detail, style = MaterialTheme.typography.bodySmall.tabular(), color = sun.inkSecondary)
            }
            receipt.goldDeltaLabel?.let { delta ->
                Text(
                    text = delta,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = toneColor
                )
            }
        }
    }
}
