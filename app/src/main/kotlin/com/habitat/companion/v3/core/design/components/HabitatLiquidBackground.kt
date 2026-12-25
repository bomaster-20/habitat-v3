package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight animated radial gradient background (zero heavy RenderEffect blur).
 * Automatically falls back to SOLID when Simple Mode or reduced motion is active,
 * protecting Honor Pad 10 PaperMatte clarity and S21 FE battery life.
 */
@Composable
fun HabitatLiquidBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tokens = LocalHabitatStyleTokens.current
    val colors = LocalHabitatColors.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val baseColor = MaterialTheme.colorScheme.background

    val animateGradient = tokens.backgroundStyle == BackgroundStyle.ANIMATED_LIQUID_GRADIENT &&
        !tokens.simpleMode &&
        !reducedMotion &&
        tokens.gradientSpeed > 0.01f &&
        tokens.motionScale > 0.01f

    val phase = if (animateGradient) {
        val durationMs = (14_000f / (tokens.gradientSpeed.coerceIn(0.2f, 2.0f))).toInt().coerceIn(5_000, 32_000)
        val transition = rememberInfiniteTransition(label = "liquid_gradient")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquid_phase"
        )
        p
    } else {
        0.7f
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = baseColor)
            val tintStrength = (tokens.vibrancy * 0.14f).coerceIn(0.03f, 0.22f)
            when (tokens.backgroundStyle) {
                BackgroundStyle.SOLID -> Unit
                BackgroundStyle.TINTED -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                colors.gold.copy(alpha = tintStrength * 0.7f),
                                Color.Transparent,
                                colors.positive.copy(alpha = tintStrength * 0.45f)
                            )
                        )
                    )
                }
                BackgroundStyle.ANIMATED_LIQUID_GRADIENT -> {
                    val w = size.width
                    val h = size.height
                    val radius1 = maxOf(w, h) * 0.72f
                    val radius2 = maxOf(w, h) * 0.65f
                    val c1 = Offset(
                        x = w * (0.28f + 0.18f * cos(phase)),
                        y = h * (0.22f + 0.14f * sin(phase))
                    )
                    val c2 = Offset(
                        x = w * (0.76f + 0.16f * sin(phase * 0.85f)),
                        y = h * (0.72f + 0.14f * cos(phase * 0.85f))
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.gold.copy(alpha = tintStrength),
                                Color.Transparent
                            ),
                            center = c1,
                            radius = radius1
                        ),
                        center = c1,
                        radius = radius1
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.positive.copy(alpha = tintStrength * 0.9f),
                                Color.Transparent
                            ),
                            center = c2,
                            radius = radius2
                        ),
                        center = c2,
                        radius = radius2
                    )
                }
            }
        }
        content()
    }
}
