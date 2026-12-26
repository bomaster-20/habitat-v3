package com.habitat.companion.v3.core.ui.rpg.pixel

/**
 * Pure-Kotlin Wave 12G blocky pixel-grid room transition wipe spec.
 *
 * Guarantees:
 * - Strictly capped at `MAX_WIPE_DURATION_MS = 450L`.
 * - Crisp integer grid cells only (zero anti-aliased blur wipes).
 * - Full midpoint coverage (`progress == 0.5f`) for seamless room swaps.
 * - Instant `IDLE` collapse when `reducedMotion == true`.
 * - Zero Android SDK imports, zero non-deterministic generators, zero clock reads.
 */
enum class RoomWipePattern {
    CHECKER_BAND,
    HORIZONTAL_SHUTTER
}

enum class RoomWipePhase {
    IDLE,
    COVERING,
    REVEALING
}

data class WipeCellCoord(
    val col: Int,
    val row: Int
)

object PixelRoomTransitionSpec {

    const val MAX_WIPE_DURATION_MS: Long = 450L
    const val DEFAULT_WIPE_DURATION_MS: Long = 380L

    fun effectiveDurationMs(requestedMs: Long = DEFAULT_WIPE_DURATION_MS, reducedMotion: Boolean): Long {
        if (reducedMotion) return 0L
        return requestedMs.coerceIn(0L, MAX_WIPE_DURATION_MS)
    }

    fun wipeProgress(
        elapsedMs: Long,
        durationMs: Long,
        reducedMotion: Boolean = false
    ): Float {
        if (reducedMotion || durationMs <= 0L || elapsedMs < 0L || elapsedMs >= durationMs) return 0f
        return (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun resolveWipePhase(
        elapsedMs: Long,
        durationMs: Long,
        reducedMotion: Boolean = false
    ): RoomWipePhase {
        if (reducedMotion || durationMs <= 0L || elapsedMs < 0L || elapsedMs >= durationMs) {
            return RoomWipePhase.IDLE
        }
        val half = durationMs / 2L
        return if (elapsedMs < half) RoomWipePhase.COVERING else RoomWipePhase.REVEALING
    }

    fun shouldSwapRoomContent(previous: RoomWipePhase, current: RoomWipePhase): Boolean =
        previous == RoomWipePhase.COVERING && current == RoomWipePhase.REVEALING

    /**
     * Normalized coverage strength in `[0f, 1f]`:
     * `0f` at start/end, strictly `1f` at midpoint (`progress == 0.5f`).
     */
    fun coverageAt(progress: Float, reducedMotion: Boolean = false): Float {
        if (reducedMotion) return 0f
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f || p >= 1f) return 0f
        return if (p <= 0.5f) (p * 2f).coerceIn(0f, 1f) else ((1f - p) * 2f).coerceIn(0f, 1f)
    }

    /**
     * Deterministic blocky cell coverage mask strictly bounded to `0 until cols` x `0 until rows`.
     */
    fun isCellCovered(
        col: Int,
        row: Int,
        cols: Int,
        rows: Int,
        progress: Float,
        pattern: RoomWipePattern = RoomWipePattern.CHECKER_BAND,
        reducedMotion: Boolean = false
    ): Boolean {
        if (reducedMotion || cols <= 0 || rows <= 0) return false
        if (col !in 0 until cols || row !in 0 until rows) return false
        val coverage = coverageAt(progress, reducedMotion = false)
        if (coverage <= 0f) return false
        if (coverage >= 0.999f) return true

        val threshold = when (pattern) {
            RoomWipePattern.CHECKER_BAND -> {
                val bandPos = col.toFloat() / cols.coerceAtLeast(1).toFloat()
                val parityOffset = if ((col + row) % 2 == 0) 0f else 0.16f
                (bandPos * 0.80f + parityOffset).coerceIn(0f, 0.96f)
            }
            RoomWipePattern.HORIZONTAL_SHUTTER -> {
                val distFromCenter = kotlin.math.abs((row + 0.5f) / rows.toFloat() - 0.5f) * 2f
                (1f - distFromCenter).coerceIn(0f, 0.96f)
            }
        }
        return coverage > threshold
    }

    fun computeWipeCells(
        cols: Int,
        rows: Int,
        progress: Float,
        pattern: RoomWipePattern = RoomWipePattern.CHECKER_BAND,
        reducedMotion: Boolean = false
    ): List<WipeCellCoord> {
        if (reducedMotion || cols <= 0 || rows <= 0) return emptyList()
        val coverage = coverageAt(progress, reducedMotion = false)
        if (coverage <= 0f) return emptyList()
        val result = ArrayList<WipeCellCoord>(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (isCellCovered(c, r, cols, rows, progress, pattern, reducedMotion = false)) {
                    result += WipeCellCoord(c, r)
                }
            }
        }
        return result
    }
}
