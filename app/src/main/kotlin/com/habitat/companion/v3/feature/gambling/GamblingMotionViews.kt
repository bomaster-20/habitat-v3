package com.habitat.companion.v3.feature.gambling

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.ui.gambling.GamblingAnimationSpec
import com.habitat.companion.v3.core.ui.gambling.GamblingFeedbackTone
import com.habitat.companion.v3.core.ui.gambling.GamblingPlaybackPhase
import com.habitat.companion.v3.core.ui.gambling.GamblingPlaybackState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Outcome-first, ethically constrained settled round visualizer for all 5 fair-play gambling modes.
 *
 * Guarantees:
 * - Visualizes ONLY the already-settled [GamblingPlaybackState.record].
 * - Monotonic cubic-out settle strictly `<= 900 ms` (`0 ms` instant snap under reduced motion).
 * - Strict **zero LDW**: `LOSS_MATTE` stays calm matte slate with zero bounce/confetti/flash.
 * - Reports `RESOLVING` / `SETTLED` so parent controls lock briefly against rapid re-betting.
 */
@Composable
fun GamblingSettledStageCard(
    playback: GamblingPlaybackState,
    onPlaybackPhaseChanged: (GamblingPlaybackPhase) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val rawElapsed = remember { Animatable(1f) }
    val wheelWedges = remember { GamblingAnimationSpec.buildWheelWedges() }

    LaunchedEffect(playback.sequenceId, reducedMotion) {
        if (reducedMotion || playback.durationMs <= 0L) {
            rawElapsed.snapTo(1f)
            onPlaybackPhaseChanged(GamblingPlaybackPhase.SETTLED)
        } else {
            onPlaybackPhaseChanged(GamblingPlaybackPhase.RESOLVING)
            rawElapsed.snapTo(0f)
            rawElapsed.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = playback.durationMs.toInt(),
                    easing = LinearEasing
                )
            )
            onPlaybackPhaseChanged(GamblingPlaybackPhase.SETTLED)
        }
    }

    val settleProgress = GamblingAnimationSpec.uniformSettleProgress(
        elapsedMs = (rawElapsed.value * playback.durationMs.toFloat()).toLong(),
        durationMs = playback.durationMs,
        reducedMotion = reducedMotion
    )
    val isSettled = reducedMotion || rawElapsed.value >= 0.999f

    val containerColor = when {
        !isSettled -> MaterialTheme.colorScheme.surfaceContainerLow
        playback.tone == GamblingFeedbackTone.WIN_POSITIVE -> MaterialTheme.colorScheme.primaryContainer
        playback.tone == GamblingFeedbackTone.PUSH_NEUTRAL -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh // calm matte loss
    }
    val contentColor = when {
        !isSettled -> MaterialTheme.colorScheme.onSurface
        playback.tone == GamblingFeedbackTone.WIN_POSITIVE -> MaterialTheme.colorScheme.onPrimaryContainer
        playback.tone == GamblingFeedbackTone.PUSH_NEUTRAL -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        !isSettled -> MaterialTheme.colorScheme.outlineVariant
        playback.tone == GamblingFeedbackTone.WIN_POSITIVE -> MaterialTheme.colorScheme.primary
        playback.tone == GamblingFeedbackTone.PUSH_NEUTRAL -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val currencyLabel = when (playback.record.currency) {
        GamblingStakeCurrency.RPG_GOLD -> "Gold"
        GamblingStakeCurrency.BUM_TIME_MINUTES -> "min"
    }
    val toneLabel = when {
        !isSettled -> "RESOLVING ROUND..."
        playback.tone == GamblingFeedbackTone.WIN_POSITIVE -> "WIN"
        playback.tone == GamblingFeedbackTone.PUSH_NEUTRAL -> "PUSH (RETURNED)"
        else -> "LOSS"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .semantics {
                if (isSettled) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = playback.announcementText
                }
            }
            .testTag("gambling_settled_stage_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HabitatSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = toneLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor
                )
                Text(
                    text = playback.record.mode.name.replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.85f)
                )
            }

            when (playback.record.mode) {
                GamblingMode.COIN_FLIP -> {
                    val landedHeads = GamblingAnimationSpec.parseCoinLandedHeads(playback.record.summaryText)
                    val angle = GamblingAnimationSpec.coinSpinAngleDeg(landedHeads, settleProgress, reducedMotion)
                    val cameraDist = with(LocalDensity.current) { 14.dp.toPx() }
                    val showingHeads = (((angle / 180f).toInt()) % 2 == 0)
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                rotationY = angle
                                cameraDistance = cameraDist
                            }
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(2.dp, borderColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSettled) {
                                if (landedHeads) "H" else "T"
                            } else {
                                if (showingHeads) "H" else "T"
                            },
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                GamblingMode.DICE_OVER_UNDER -> {
                    val settledRoll = GamblingAnimationSpec.parseDiceRoll(playback.record.summaryText) ?: 50
                    val displayed = GamblingAnimationSpec.diceDisplayValue(
                        settledRoll = settledRoll,
                        settleProgress = settleProgress,
                        seedKey = playback.record.requestId,
                        reducedMotion = reducedMotion
                    )
                    Text(
                        text = "$displayed",
                        style = MaterialTheme.typography.displaySmall.tabular(),
                        color = contentColor
                    )
                    LinearProgressIndicator(
                        progress = { displayed / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isSettled) borderColor else MaterialTheme.colorScheme.outline,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                }

                GamblingMode.HIGH_LOW_CARD -> {
                    val pair = GamblingAnimationSpec.parseHighLowCards(playback.record.summaryText)
                    val flipAngle = GamblingAnimationSpec.cardFlipAngleDeg(settleProgress, reducedMotion)
                    val cameraDist = with(LocalDensity.current) { 14.dp.toPx() }
                    val revealSecond = flipAngle >= 90f || isSettled
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 60.dp, height = 80.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = pair?.first ?: "—",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 60.dp, height = 80.dp)
                                .graphicsLayer {
                                    rotationY = if (flipAngle > 90f) flipAngle - 180f else flipAngle
                                    cameraDistance = cameraDist
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (revealSecond) MaterialTheme.colorScheme.surface
                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                .border(1.5.dp, borderColor, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (revealSecond) (pair?.second ?: "—") else "?",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                GamblingMode.LOOT_WHEEL -> {
                    val settledIndex = remember(playback.record.summaryText, wheelWedges) {
                        GamblingAnimationSpec.findWheelWedgeIndex(playback.record.summaryText, wheelWedges)
                    }
                    val rotationDeg = GamblingAnimationSpec.wheelRotationDeg(
                        settledWedgeIndex = settledIndex,
                        wedges = wheelWedges,
                        settleProgress = settleProgress,
                        fullSpins = 3,
                        reducedMotion = reducedMotion
                    )
                    val lossColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    val pushColor = MaterialTheme.colorScheme.secondaryContainer
                    val winColor = MaterialTheme.colorScheme.primaryContainer
                    val midWinColor = MaterialTheme.colorScheme.tertiaryContainer
                    val ringColor = MaterialTheme.colorScheme.outline
                    val pointerColor = MaterialTheme.colorScheme.onSurface
                    val pointerPath = remember { Path() }

                    Box(
                        modifier = Modifier.size(136.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size(124.dp)
                                .graphicsLayer { rotationZ = rotationDeg }
                        ) {
                            val d = minOf(size.width, size.height)
                            val arcSize = Size(d, d)
                            for (i in wheelWedges.indices) {
                                val wedge = wheelWedges[i]
                                val color = when {
                                    wedge.isLossWedge -> lossColor
                                    wedge.isPushWedge -> pushColor
                                    i == wheelWedges.lastIndex -> midWinColor
                                    else -> winColor
                                }
                                drawArc(
                                    color = color,
                                    startAngle = wedge.startAngleDeg,
                                    sweepAngle = wedge.sweepAngleDeg,
                                    useCenter = true,
                                    size = arcSize
                                )
                                val rad = (wedge.startAngleDeg * PI / 180.0)
                                drawLine(
                                    color = ringColor,
                                    start = center,
                                    end = Offset(
                                        x = center.x + (d * 0.5f) * cos(rad).toFloat(),
                                        y = center.y + (d * 0.5f) * sin(rad).toFloat()
                                    ),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                            drawCircle(
                                color = ringColor,
                                radius = d * 0.5f,
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawCircle(
                                color = pointerColor,
                                radius = 5.dp.toPx(),
                                center = center
                            )
                        }
                        // Static 12 o'clock pointer
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .size(16.dp, 14.dp)
                        ) {
                            pointerPath.reset()
                            pointerPath.moveTo(0f, 0f)
                            pointerPath.lineTo(size.width, 0f)
                            pointerPath.lineTo(size.width * 0.5f, size.height)
                            pointerPath.close()
                            drawPath(pointerPath, color = pointerColor)
                        }
                    }
                    if (isSettled) {
                        val wedge = wheelWedges.getOrNull(settledIndex)
                        if (wedge != null) {
                            Text(
                                text = "${wedge.label} (${wedge.multiplierText})",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                color = contentColor
                            )
                        }
                    }
                }

                GamblingMode.BLACKJACK -> {
                    Text(
                        text = if (isSettled) "Hand Settled" else "Resolving Hand…",
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor
                    )
                }
            }

            if (isSettled) {
                Text(
                    text = playback.record.summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor
                )
                val netSign = if (playback.record.netDeltaAmount > 0) "+" else ""
                Text(
                    text = "Wager ${playback.record.wagerAmount} $currencyLabel • Payout ${playback.record.grossPayoutAmount} $currencyLabel • Net $netSign${playback.record.netDeltaAmount} $currencyLabel",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = contentColor
                )
            } else {
                Text(
                    text = "Displaying settled local result…",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
        }
    }
}
