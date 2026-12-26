package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.habitatMinimumTouchTarget
import com.habitat.companion.v3.core.design.theme.habitatSwitchSemantics
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.design.theme.tabular
import kotlin.math.roundToInt

/**
 * Kinematic Material 3 Expressive button with press squish + overshoot rebound
 * scaled live by `motionScale` and `buttonExpressiveness`.
 */
@Composable
fun HabitatExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
    containerColor: Color = LocalHabitatColors.current.gold,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    testTag: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = tokens.buttonShape()

    val taggedModifier = modifier
        .widthIn(min = HabitatTouchTargets.Minimum)
        .heightIn(min = HabitatTouchTargets.Minimum)
        .expressivePressScale(interactionSource, pressedScale = 0.94f)
        .let { if (testTag != null) it.testTag(testTag) else it }

    val handleClick = {
        if (tokens.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onClick()
    }

    if (outlined) {
        OutlinedButton(
            onClick = handleClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            border = BorderStroke(tokens.borderWidthDp.coerceAtLeast(1.dp), colors.border),
            modifier = taggedModifier,
            content = content
        )
    } else {
        Button(
            onClick = handleClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = taggedModifier,
            content = content
        )
    }
}

/**
 * Morphing thumb/track spring toggle respecting Simple Mode & haptics.
 */
@Composable
fun HabitatExpressiveToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
    semanticsLabel: String? = null
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = rememberEffectiveReducedMotion()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val spec = HabitatMotion.expressiveSpring<Float>(
        motionScale = tokens.motionScale,
        expressiveness = tokens.buttonExpressiveness,
        reducedMotion = reducedMotion,
        simpleMode = tokens.simpleMode
    )

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.border.copy(alpha = 0.5f)
            checked -> colors.gold
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "toggle_track_color"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = HabitatMotion.expressiveSpring(
            motionScale = tokens.motionScale,
            expressiveness = tokens.buttonExpressiveness,
            reducedMotion = reducedMotion,
            simpleMode = tokens.simpleMode
        ),
        label = "toggle_thumb_offset"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (checked) 1.08f else 0.9f,
        animationSpec = spec,
        label = "toggle_thumb_scale"
    )

    Box(
        modifier = modifier
            .habitatMinimumTouchTarget()
            .habitatSwitchSemantics(checked = checked, label = semanticsLabel)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                if (tokens.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (checked) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
            )
        }
    }
}

/**
 * Slider with a live bouncy value pill and detent haptics across discrete steps.
 */
@Composable
fun HabitatExpressiveSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueText: String,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    testTag: String? = null
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = rememberEffectiveReducedMotion()
    val haptic = LocalHapticFeedback.current
    var lastDetent by remember { mutableIntStateOf(-1) }
    val interactionSource = remember { MutableInteractionSource() }

    val pillScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = HabitatMotion.expressiveSpring(
            motionScale = tokens.motionScale,
            expressiveness = tokens.buttonExpressiveness,
            reducedMotion = reducedMotion,
            simpleMode = tokens.simpleMode
        ),
        label = "slider_pill_scale"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.gold.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = colors.gold
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = { next ->
                val norm = ((next - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
                val detent = (norm * 10f).roundToInt()
                if (tokens.hapticsEnabled && detent != lastDetent) {
                    lastDetent = detent
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onValueChange(next)
            },
            valueRange = valueRange,
            steps = steps,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = colors.gold,
                activeTrackColor = colors.gold,
                inactiveTrackColor = colors.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .let { if (testTag != null) it.testTag(testTag) else it }
        )
    }
}
