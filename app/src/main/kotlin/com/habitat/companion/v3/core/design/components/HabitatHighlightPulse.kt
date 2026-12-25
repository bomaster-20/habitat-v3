package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import kotlinx.coroutines.delay

/**
 * Reusable ~1.2s kinematic accent pulse wrapper triggered when jumping directly from
 * Global Settings Search to a specific setting control (Slice 5D).
 * Honors Android reduced motion and Simple Mode with a subtle, non-strobing static border fade.
 */
@Composable
fun HighlightableSetting(
    highlightKey: String,
    activeHighlightKey: String?,
    modifier: Modifier = Modifier,
    onHighlightConsumed: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val isActive = activeHighlightKey == highlightKey
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(isActive) {
        if (isActive) {
            if (reducedMotion || tokens.simpleMode) {
                alpha.snapTo(0.65f)
                delay(900L)
                alpha.snapTo(0f)
            } else {
                alpha.snapTo(0f)
                alpha.animateTo(1f, animationSpec = tween(180))
                alpha.animateTo(0.35f, animationSpec = tween(240))
                alpha.animateTo(0.9f, animationSpec = tween(200))
                alpha.animateTo(0f, animationSpec = tween(580))
            }
            onHighlightConsumed()
        }
    }

    val ringColor = colors.gold
    val cornerDp = (tokens.cardCornerRadiusDp - 2.dp).coerceAtLeast(6.dp)
    val pixelMode = tokens.rpgPixelShapesEnabled

    Box(
        modifier = modifier
            .then(if (isActive) Modifier.testTag("highlighted_$highlightKey") else Modifier)
            .drawWithContent {
                drawContent()
                val a = alpha.value
                if (a > 0.01f) {
                    val strokePx = 2.dp.toPx()
                    val inset = strokePx / 2f
                    val drawSize = Size(
                        width = (size.width - strokePx).coerceAtLeast(1f),
                        height = (size.height - strokePx).coerceAtLeast(1f)
                    )
                    if (pixelMode) {
                        drawRect(
                            color = ringColor.copy(alpha = (a * 0.10f).coerceAtMost(0.12f)),
                            topLeft = Offset(inset, inset),
                            size = drawSize
                        )
                        drawRect(
                            color = ringColor.copy(alpha = a.coerceIn(0f, 0.9f)),
                            topLeft = Offset(inset, inset),
                            size = drawSize,
                            style = Stroke(width = strokePx)
                        )
                    } else {
                        val cr = CornerRadius(cornerDp.toPx(), cornerDp.toPx())
                        drawRoundRect(
                            color = ringColor.copy(alpha = (a * 0.10f).coerceAtMost(0.12f)),
                            topLeft = Offset(inset, inset),
                            size = drawSize,
                            cornerRadius = cr
                        )
                        drawRoundRect(
                            color = ringColor.copy(alpha = a.coerceIn(0f, 0.9f)),
                            topLeft = Offset(inset, inset),
                            size = drawSize,
                            cornerRadius = cr,
                            style = Stroke(width = strokePx)
                        )
                    }
                }
            }
    ) {
        content()
    }
}
