package com.habitat.companion.v3.core.design.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure-Kotlin gesture & sheet physics helpers so unit tests can assert bounds without Robolectric.
 */
object HabitatMotionPhysics {
    const val SWIPE_BACK_PARALLAX_FRACTION: Float = 0.35f
    const val SHEET_BACKDROP_ZOOM_OUT_SCALE: Float = 0.94f
    const val DEFAULT_PRESS_SCALE: Float = 0.96f
    const val DEFAULT_PRESS_ALPHA: Float = 0.92f

    /**
     * Computes background parallax translation for an interactive swipe-back gesture.
     * At `dragFraction = 0f` (closed), background rests at `-0.35 * width`; at `1f` it settles at `0f`.
     */
    fun swipeBackParallaxOffsetPx(dragFraction: Float, widthPx: Float): Float {
        val clamped = dragFraction.coerceIn(0f, 1f)
        val safeWidth = widthPx.coerceAtLeast(0f)
        return -(1f - clamped) * safeWidth * SWIPE_BACK_PARALLAX_FRACTION
    }

    /**
     * Subtle depth zoom-out for content resting behind a rising modal bottom sheet.
     */
    fun sheetBackdropScale(expansionFraction: Float, reducedMotion: Boolean = false): Float {
        if (reducedMotion) return 1f
        val clamped = expansionFraction.coerceIn(0f, 1f)
        return 1f - (1f - SHEET_BACKDROP_ZOOM_OUT_SCALE) * clamped
    }

    /**
     * Damped horizontal micro-shake offset for combat hit confirmation.
     * Strictly returns `0f` when [reducedMotion] is active.
     */
    fun hitFlashAndShakeOffsetPx(
        progress: Float,
        amplitudePx: Float,
        reducedMotion: Boolean
    ): Float {
        if (reducedMotion || amplitudePx <= 0f) return 0f
        val t = progress.coerceIn(0f, 1f)
        if (t <= 0f || t >= 1f) return 0f
        val damping = exp(-4.5f * t)
        val oscillation = sin(t * 3f * 2f * PI.toFloat())
        return amplitudePx * damping * oscillation
    }
}

/**
 * Explicit Compose override for reduced motion, OR-ed with system `animator_duration_scale`.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun rememberEffectiveReducedMotion(): Boolean {
    val overrideReduced = LocalReducedMotion.current
    val systemReduced = HabitatMotion.isReducedMotion()
    return overrideReduced || systemReduced
}

/**
 * Shared Material 3 Expressive spring tokens layered beside legacy `HabitatMotion`.
 * Every spec cleanly collapses to `snap()` when [reducedMotion] is enabled.
 */
object HabitatExpressiveMotion {
    fun <T> spatialFast(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)

    fun <T> spatialStandard(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    fun <T> effectsFast(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)

    fun <T> hitImpact(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = 0.42f, stiffness = 900f)

    fun <T> gentleFloat(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap()
        else spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessVeryLow)
}

/**
 * GPU-friendly press bounce using `Modifier.graphicsLayer` only (zero layout-pass thrashing).
 * Automatically snaps flat when reduced motion is active.
 */
@Composable
fun Modifier.habitatTactilePress(
    interactionSource: InteractionSource,
    pressedScale: Float = HabitatMotionPhysics.DEFAULT_PRESS_SCALE,
    pressedAlpha: Float = HabitatMotionPhysics.DEFAULT_PRESS_ALPHA
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberEffectiveReducedMotion()
    val targetScale = if (isPressed && !reducedMotion) pressedScale.coerceIn(0.88f, 1f) else 1f
    val targetAlpha = if (isPressed) pressedAlpha.coerceIn(0.75f, 1f) else 1f

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = HabitatExpressiveMotion.spatialFast(reducedMotion),
        label = "habitat_tactile_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = HabitatExpressiveMotion.effectsFast(reducedMotion),
        label = "habitat_tactile_alpha"
    )

    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

/**
 * GPU-only horizontal micro-shake triggered whenever [triggerKey] increments.
 * Strictly disabled when reduced motion is enabled.
 */
@Composable
fun Modifier.habitatHitImpact(
    triggerKey: Int,
    amplitude: Dp = 6.dp
): Modifier {
    val reducedMotion = rememberEffectiveReducedMotion()
    val amplitudePx = with(LocalDensity.current) { amplitude.toPx() }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerKey, reducedMotion) {
        if (triggerKey > 0 && !reducedMotion) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260)
            )
        } else {
            progress.snapTo(0f)
        }
    }

    return this.graphicsLayer {
        translationX = HabitatMotionPhysics.hitFlashAndShakeOffsetPx(
            progress = progress.value,
            amplitudePx = amplitudePx,
            reducedMotion = reducedMotion
        )
    }
}

/**
 * Applies smooth depth zoom-out beneath a rising modal bottom sheet via `graphicsLayer`.
 */
@Composable
fun Modifier.habitatSheetBackdropDepth(expansionFraction: Float): Modifier {
    val reducedMotion = rememberEffectiveReducedMotion()
    val scale = HabitatMotionPhysics.sheetBackdropScale(expansionFraction, reducedMotion)
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Subtle spring scale feedback for selected pills, tabs, or module tiles (GPU-only).
 * Collapses cleanly to `1f` when reduced motion is active.
 */
@Composable
fun Modifier.habitatExpressiveSelectScale(
    selected: Boolean,
    selectedScale: Float = 1.03f
): Modifier {
    val reducedMotion = rememberEffectiveReducedMotion()
    val target = if (selected && !reducedMotion) selectedScale.coerceIn(1f, 1.08f) else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = HabitatExpressiveMotion.spatialFast(reducedMotion),
        label = "habitat_select_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Guarantees WCAG / Material minimum 48dp x 48dp interactive hit area on custom clickables.
 */
fun Modifier.habitatMinimumTouchTarget(): Modifier =
    this.sizeIn(minWidth = HabitatTouchTargets.Minimum, minHeight = HabitatTouchTargets.Minimum)

/**
 * Attaches TalkBack-friendly switch role, label, and On/Off state description.
 */
fun Modifier.habitatSwitchSemantics(
    checked: Boolean,
    label: String? = null
): Modifier = this.semantics {
    role = Role.Switch
    stateDescription = if (checked) "On" else "Off"
    if (!label.isNullOrBlank()) {
        contentDescription = label
    }
}
