package com.habitat.companion.v3.feature.wrapped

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import com.habitat.companion.v3.core.ui.wrapped.StorySegmentState
import com.habitat.companion.v3.core.ui.wrapped.WrappedStoryMotionSpec

/**
 * 14-segment top story progress bar synced to Yearly Wrapped `HorizontalPager`.
 * Snaps cleanly without animation under `rememberEffectiveReducedMotion()`.
 */
@Composable
fun WrappedStoryProgressBar(
    currentIndex: Int,
    totalPages: Int,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val progress = remember { Animatable(1f) }

    LaunchedEffect(currentIndex, totalPages, reducedMotion) {
        if (reducedMotion || totalPages <= 0) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = LinearEasing)
            )
        }
    }

    val segments = WrappedStoryMotionSpec.computeStorySegments(
        currentIndex = currentIndex,
        totalPages = totalPages,
        activePageProgress = progress.value,
        reducedMotion = reducedMotion
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("wrapped_story_progress_bar"),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        segments.forEach { seg ->
            val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            val fillColor = when (seg.state) {
                StorySegmentState.COMPLETED -> MaterialTheme.colorScheme.primary
                StorySegmentState.ACTIVE -> MaterialTheme.colorScheme.primary
                StorySegmentState.UPCOMING -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(trackColor)
            ) {
                if (seg.fillFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction = seg.fillFraction.coerceIn(0f, 1f))
                            .height(4.dp)
                            .background(fillColor)
                    )
                }
            }
        }
    }
}

/**
 * Exact integer `Long` count-up display text. Never modifies decimal/currency strings.
 * Collapses immediately to [rawText] under `rememberEffectiveReducedMotion()`.
 */
@Composable
fun WrappedAnimatedMetricText(
    rawText: String,
    style: TextStyle,
    color: Color,
    triggerKey: Any,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val parsed = remember(rawText) { WrappedStoryMotionSpec.parseIntegerMetricOrNull(rawText) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(triggerKey, rawText, reducedMotion) {
        if (reducedMotion || parsed == null) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = WrappedStoryMotionSpec.BASE_COUNT_UP_MS.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val displayText = if (parsed == null || reducedMotion || progress.value >= 0.999f) {
        rawText
    } else {
        val current = WrappedStoryMotionSpec.interpolateCountUp(
            target = parsed.targetValue,
            progress = progress.value,
            reducedMotion = false
        )
        "${parsed.prefix}$current${parsed.suffix}"
    }

    Text(
        text = displayText,
        style = style.tabular(),
        color = color,
        modifier = modifier
    )
}

/**
 * Calm horizontal metric bar reveal gated cleanly by reduced motion.
 */
@Composable
fun WrappedMetricRevealBar(
    targetFraction: Float,
    accentColor: Color,
    triggerKey: Any,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val progress = remember { Animatable(1f) }

    LaunchedEffect(triggerKey, reducedMotion) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = WrappedStoryMotionSpec.BASE_BAR_REVEAL_MS.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val reveal = WrappedStoryMotionSpec.revealBarFraction(
        targetFraction = targetFraction,
        progress = progress.value,
        reducedMotion = reducedMotion
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (reveal > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = reveal)
                    .height(6.dp)
                    .background(accentColor)
            )
        }
    }
}

/**
 * Poster-framed Share-Card preview featuring an original geometric Habitat compass-leaf emblem.
 * Strictly expects a pre-verified `card.isSafeToShare == true` payload.
 */
@Composable
fun WrappedSharePosterCard(
    card: WrappedShareCardPayload,
    disclaimerNote: String,
    modifier: Modifier = Modifier
) {
    val a11ySummary = remember(card) { WrappedStoryMotionSpec.shareCardAccessibilitySummary(card) }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val outline = MaterialTheme.colorScheme.outlineVariant
    val leafPath = remember { Path() }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .semantics(mergeDescendants = true) {
                if (a11ySummary != null) contentDescription = a11ySummary
            }
            .testTag("wrapped_share_poster_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HabitatSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
                ) {
                    // Original geometric Habitat sanctuary emblem (zero allocations in onDraw)
                    Canvas(modifier = Modifier.size(32.dp)) {
                        val w = size.width
                        val h = size.height
                        drawRoundRect(
                            color = primary.copy(alpha = 0.14f),
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                        drawCircle(
                            color = primary.copy(alpha = 0.85f),
                            radius = w * 0.28f,
                            center = Offset(w * 0.5f, h * 0.46f),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                        leafPath.reset()
                        leafPath.moveTo(w * 0.5f, h * 0.16f)
                        leafPath.lineTo(w * 0.60f, h * 0.46f)
                        leafPath.lineTo(w * 0.5f, h * 0.78f)
                        leafPath.lineTo(w * 0.40f, h * 0.46f)
                        leafPath.close()
                        drawPath(leafPath, color = secondary)
                    }
                    Text(
                        text = "HABITAT",
                        style = MaterialTheme.typography.labelMedium,
                        color = primary
                    )
                }
                card.badgeLabel?.let { badge ->
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = card.headline,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = card.metricLine,
                style = MaterialTheme.typography.headlineMedium.tabular(),
                color = primary
            )
            Text(
                text = card.subline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(outline.copy(alpha = 0.6f))
            )

            Text(
                text = disclaimerNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
