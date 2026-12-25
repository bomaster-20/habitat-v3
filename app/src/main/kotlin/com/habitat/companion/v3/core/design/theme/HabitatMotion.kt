package com.habitat.companion.v3.core.design.theme

import android.animation.ValueAnimator
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * Kinematic spring factory scaled live by motionScale, buttonExpressiveness,
 * Simple Mode, and Android animator_duration_scale == 0.
 *
 * Math:
 * - dampingRatio drops linearly with expressiveness (0.86 flat -> 0.38 ultra-bouncy).
 * - stiffness scales proportionally with motionScale (faster/snappier when cranked up).
 */
object HabitatMotion {
    val TactileSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.62f,
        stiffness = Spring.StiffnessMediumLow
    )

    val SnappyTabSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    val ReducedMotionSnap: AnimationSpec<Float> = snap()

    fun <T> expressiveSpring(
        motionScale: Float,
        expressiveness: Float = 1.0f,
        reducedMotion: Boolean = false,
        simpleMode: Boolean = false,
        visibilityThreshold: T? = null
    ): FiniteAnimationSpec<T> {
        if (reducedMotion || motionScale <= 0.01f) return snap()
        if (simpleMode) {
            return spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
                visibilityThreshold = visibilityThreshold
            )
        }
        val clampedMotion = motionScale.coerceIn(0.15f, 1.5f)
        val clampedExp = expressiveness.coerceIn(0f, 1.5f)
        val damping = (0.86f - clampedExp * 0.30f).coerceIn(0.38f, 0.92f)
        val stiffness = (260f + clampedMotion * 320f).coerceIn(180f, 820f)
        return spring(
            dampingRatio = damping,
            stiffness = stiffness,
            visibilityThreshold = visibilityThreshold
        )
    }

    fun <T> morphSpring(
        motionScale: Float,
        reducedMotion: Boolean = false,
        simpleMode: Boolean = false
    ): FiniteAnimationSpec<T> {
        if (reducedMotion || motionScale <= 0.01f) return snap()
        if (simpleMode) return spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        val clamped = motionScale.coerceIn(0.2f, 1.5f)
        return spring(
            dampingRatio = (0.80f - (clamped - 0.5f) * 0.18f).coerceIn(0.50f, 0.88f),
            stiffness = (240f + clamped * 260f).coerceIn(200f, 700f)
        )
    }

    @Composable
    fun isReducedMotion(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            val animatorsEnabled = runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
            val durationScale = runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            }.getOrDefault(1f)
            !animatorsEnabled || durationScale == 0f
        }
    }
}

/**
 * Kinematic press squish + overshoot rebound driven by LocalHabitatStyleTokens.
 * Automatically flattens under Simple Mode or Android reduced motion.
 */
@Composable
fun Modifier.expressivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val effectiveDisabled = reducedMotion || tokens.motionScale <= 0.01f
    val dynamicPressedScale = if (tokens.simpleMode) {
        0.99f
    } else {
        val extraSquish = (1f - pressedScale) * (0.65f + tokens.buttonExpressiveness * 0.7f)
        (1f - extraSquish).coerceIn(0.86f, 0.99f)
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed && !effectiveDisabled) dynamicPressedScale else 1f,
        animationSpec = HabitatMotion.expressiveSpring(
            motionScale = tokens.motionScale,
            expressiveness = tokens.buttonExpressiveness,
            reducedMotion = reducedMotion,
            simpleMode = tokens.simpleMode
        ),
        label = "expressive_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
