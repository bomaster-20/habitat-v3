package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens

/**
 * Position inside an animated grouped-list stack.
 * Clean native Compose implementation inspired by Material 3 Expressive segmented shapes.
 */
enum class SegmentPosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST;

    companion object {
        fun of(index: Int, count: Int): SegmentPosition = when {
            count <= 1 -> SINGLE
            index <= 0 -> FIRST
            index >= count - 1 -> LAST
            else -> MIDDLE
        }
    }
}

@Composable
fun rememberSegmentedShape(
    position: SegmentPosition,
    outerRadiusOverride: Dp? = null,
    innerRadiusOverride: Dp? = null
): Shape {
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val outerBase = outerRadiusOverride ?: tokens.cardCornerRadiusDp
    val innerBase = innerRadiusOverride ?: if (tokens.segmentedListEnabled) {
        (outerBase * 0.24f).coerceIn(3.dp, 8.dp)
    } else {
        outerBase
    }

    val targetTop = when (position) {
        SegmentPosition.SINGLE, SegmentPosition.FIRST -> outerBase
        SegmentPosition.MIDDLE, SegmentPosition.LAST -> innerBase
    }
    val targetBottom = when (position) {
        SegmentPosition.SINGLE, SegmentPosition.LAST -> outerBase
        SegmentPosition.FIRST, SegmentPosition.MIDDLE -> innerBase
    }

    val morphSpec = HabitatMotion.morphSpring<Dp>(
        motionScale = tokens.motionScale,
        reducedMotion = reducedMotion,
        simpleMode = tokens.simpleMode
    )

    val topRadius by animateDpAsState(
        targetValue = targetTop,
        animationSpec = morphSpec,
        label = "segmented_top_radius"
    )
    val bottomRadius by animateDpAsState(
        targetValue = targetBottom,
        animationSpec = morphSpec,
        label = "segmented_bottom_radius"
    )

    return if (tokens.rpgPixelShapesEnabled) {
        CutCornerShape(
            topStart = (topRadius * 0.42f).coerceAtMost(10.dp),
            topEnd = (topRadius * 0.42f).coerceAtMost(10.dp),
            bottomEnd = (bottomRadius * 0.42f).coerceAtMost(10.dp),
            bottomStart = (bottomRadius * 0.42f).coerceAtMost(10.dp)
        )
    } else {
        RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomEnd = bottomRadius,
            bottomStart = bottomRadius
        )
    }
}

@Composable
fun HabitatSegmentedCard(
    position: SegmentPosition,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val shape = rememberSegmentedShape(position)
    val border = tokens.borderStroke(colors.border, colors.gold)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border,
            content = content
        )
    }
}
