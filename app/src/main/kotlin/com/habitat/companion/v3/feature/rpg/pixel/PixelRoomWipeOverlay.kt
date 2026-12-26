package com.habitat.companion.v3.feature.rpg.pixel

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelRoomTransitionSpec
import com.habitat.companion.v3.core.ui.rpg.pixel.RoomWipePattern

/**
 * Crisp blocky pixel-grid room transition wipe overlay for Wave 12G.
 *
 * Guarantees:
 * - Zero anti-aliased blur or fade washes: draws integer-snapped solid grid blocks only.
 * - Zero allocations inside `onDraw` (loops directly via [PixelRoomTransitionSpec.isCellCovered]).
 * - Renders nothing when [reducedMotion] is `true` or [progress] is outside `(0f, 1f)`.
 */
@Composable
fun PixelRoomWipeOverlay(
    progress: Float,
    cols: Int,
    rows: Int,
    wipeColor: Color,
    modifier: Modifier = Modifier,
    pattern: RoomWipePattern = RoomWipePattern.CHECKER_BAND,
    reducedMotion: Boolean = false
) {
    if (reducedMotion || cols <= 0 || rows <= 0 || progress <= 0f || progress >= 1f) {
        return
    }

    Canvas(
        modifier = modifier.testTag("pixel_room_wipe_overlay")
    ) {
        val totalW = size.width.toInt().coerceAtLeast(1)
        val totalH = size.height.toInt().coerceAtLeast(1)

        for (r in 0 until rows) {
            val top = (r * totalH) / rows
            val bottom = ((r + 1) * totalH) / rows
            val cellH = (bottom - top).coerceAtLeast(1).toFloat()
            val topF = top.toFloat()

            for (c in 0 until cols) {
                if (!PixelRoomTransitionSpec.isCellCovered(
                        col = c,
                        row = r,
                        cols = cols,
                        rows = rows,
                        progress = progress,
                        pattern = pattern,
                        reducedMotion = false
                    )
                ) {
                    continue
                }
                val left = (c * totalW) / cols
                val right = ((c + 1) * totalW) / cols
                val cellW = (right - left).coerceAtLeast(1).toFloat()
                drawRect(
                    color = wipeColor,
                    topLeft = Offset(left.toFloat(), topF),
                    size = Size(cellW, cellH)
                )
            }
        }
    }
}
