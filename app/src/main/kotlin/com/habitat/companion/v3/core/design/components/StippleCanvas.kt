package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offscreen-cached stipple emblem/header Canvas (ADR-0007).
 * - Renders the stipple dot field ONCE into an offscreen ImageBitmap per (size, color, seed).
 * - Zero per-frame dot regeneration and crisp rendering on both AMOLED dark and PaperMatte light.
 */
@Composable
fun StippleCanvas(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    seed: Int = 7,
    dotCount: Int = 180
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
        val heightPx = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)

        val cachedBitmap = remember(
            widthPx,
            heightPx,
            primaryColor.toArgb(),
            secondaryColor.toArgb(),
            seed,
            dotCount
        ) {
            renderStippleBitmap(
                size = IntSize(widthPx, heightPx),
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                seed = seed,
                dotCount = dotCount.coerceIn(48, 240)
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(image = cachedBitmap)
        }
    }
}

private fun renderStippleBitmap(
    size: IntSize,
    primaryColor: Color,
    secondaryColor: Color,
    seed: Int,
    dotCount: Int
): ImageBitmap {
    val bitmap = ImageBitmap(size.width, size.height)
    val canvas = ComposeCanvas(bitmap)
    val paint = Paint().apply { isAntiAlias = true }

    val cx = size.width / 2f
    val cy = size.height / 2f
    val maxRx = size.width * 0.48f
    val maxRy = size.height * 0.48f
    val goldenAngle = 2.3999632f
    val phase = seed * 0.618034f * 2f * PI.toFloat()

    val minDim = minOf(size.width, size.height).toFloat()

    for (i in 0 until dotCount) {
        val t = (i + 0.5f) / dotCount.toFloat()
        val r = sqrt(t)
        val theta = i * goldenAngle + phase
        val x = cx + cos(theta) * r * maxRx
        val y = cy + sin(theta) * r * maxRy
        val layer = i % 3
        val baseRadius = when (layer) {
            0 -> (minDim * 0.018f).coerceIn(1.6f, 4.2f)
            1 -> (minDim * 0.012f).coerceIn(1.2f, 3.0f)
            else -> (minDim * 0.008f).coerceIn(0.9f, 2.2f)
        }
        val radialFade = (1f - t * 0.68f).coerceIn(0.16f, 1f)
        val color = if (layer == 2) secondaryColor else primaryColor
        paint.color = color.copy(
            alpha = (radialFade * when (layer) {
                0 -> 0.78f
                1 -> 0.52f
                else -> 0.34f
            }).coerceIn(0.08f, 0.85f)
        )
        canvas.drawCircle(
            center = Offset(x, y),
            radius = baseRadius * (0.75f + 0.4f * radialFade),
            paint = paint
        )
    }
    return bitmap
}
