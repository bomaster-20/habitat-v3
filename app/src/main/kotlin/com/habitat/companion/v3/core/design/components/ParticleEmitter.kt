package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class BurstParticle(
    val angle: Float,
    val speed: Float,
    val radiusDp: Float,
    val colorSlot: Int
)

/**
 * Capped burst ParticleEmitter overlay (ADR-0007).
 * - Capped at 32 particles.
 * - Honors Android reduced motion (animator_duration_scale == 0 / animators disabled).
 * - Auto-stops after burst completion; zero endless background loops.
 */
@Composable
fun ParticleEmitter(
    burstKey: Int,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    particleCount: Int = 28
) {
    if (burstKey <= 0) return

    val reducedMotion = HabitatMotion.isReducedMotion()
    if (reducedMotion) return

    val capped = particleCount.coerceIn(8, 32)
    val particles = remember(burstKey, capped) {
        val rng = Random(burstKey * 997L + 13L)
        List(capped) { idx ->
            BurstParticle(
                angle = rng.nextFloat() * 2f * PI.toFloat(),
                speed = 0.28f + rng.nextFloat() * 0.72f,
                radiusDp = 2.5f + rng.nextFloat() * 4f,
                colorSlot = idx % 3
            )
        }
    }

    val progress = remember(burstKey) { Animatable(0f) }

    LaunchedEffect(burstKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
        )
    }

    val isFinished = remember(progress) {
        androidx.compose.runtime.derivedStateOf { progress.value >= 0.99f }
    }
    if (isFinished.value) return

    val palette = remember(primaryColor, secondaryColor, accentColor) {
        listOf(primaryColor, secondaryColor, accentColor)
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        val center = Offset(size.width / 2f, size.height * 0.36f)
        val maxDistance = size.minDimension * 0.44f
        val alpha = (1f - p).coerceIn(0f, 1f)

        for (pt in particles) {
            val distance = maxDistance * pt.speed * p
            val x = center.x + cos(pt.angle) * distance
            val y = center.y + sin(pt.angle) * distance + (p * p * 26.dp.toPx())
            drawCircle(
                color = palette[pt.colorSlot].copy(alpha = alpha),
                radius = pt.radiusDp.dp.toPx() * (0.45f + 0.55f * alpha),
                center = Offset(x, y)
            )
        }
    }
}
