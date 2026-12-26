package com.habitat.companion.v3.core.ui.wrapped

import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Wave 12E story-motion & accessibility spec for Weekly 7-stat & Yearly 14-page Wrapped.
 *
 * Guarantees:
 * - ZERO `android.*` imports, ZERO `Math.random()`, ZERO `Random.Default`, ZERO wall-clock calls.
 * - Exact integer `Long` count-up interpolation (zero floating-point money drift or overflow).
 * - Strict reduced-motion collapse (`1f` / exact final target immediately).
 * - Share-card accessibility summaries refuse `isSafeToShare == false`.
 */
enum class StorySegmentState {
    COMPLETED,
    ACTIVE,
    UPCOMING
}

data class StoryProgressSegment(
    val index: Int,
    val state: StorySegmentState,
    val fillFraction: Float
)

data class ParsedIntegerMetric(
    val prefix: String,
    val targetValue: Long,
    val suffix: String
)

object WrappedStoryMotionSpec {

    const val YEARLY_SEGMENT_COUNT: Int = 14
    const val BASE_COUNT_UP_MS: Long = 520L
    const val BASE_BAR_REVEAL_MS: Long = 460L

    private val INTEGER_METRIC_REGEX = Regex("""^([^\d-]*)(\d{1,12})(.*)$""")

    /**
     * Exact overflow-safe integer `Long` count-up interpolation.
     * Collapses immediately to [target] when [reducedMotion] is active or [progress] >= 1f.
     */
    fun interpolateCountUp(
        target: Long,
        progress: Float,
        reducedMotion: Boolean = false
    ): Long {
        if (reducedMotion || progress >= 1f) return target
        if (progress <= 0f || target == 0L) return 0L
        val step = (progress.coerceIn(0f, 1f) * 1000f).roundToInt().toLong().coerceIn(0L, 1000L)
        if (step >= 1000L) return target
        if (step <= 0L) return 0L
        val quotient = target / 1000L
        val remainder = target % 1000L
        return quotient * step + (remainder * step) / 1000L
    }

    /**
     * Smooth monotonic cubic-out progress fraction for metric bars (`0f..targetFraction`).
     */
    fun revealBarFraction(
        targetFraction: Float,
        progress: Float,
        reducedMotion: Boolean = false
    ): Float {
        val safeTarget = targetFraction.coerceIn(0f, 1f)
        if (reducedMotion || progress >= 1f) return safeTarget
        val t = progress.coerceIn(0f, 1f)
        val eased = 1f - (1f - t).pow(3)
        return (safeTarget * eased).coerceIn(0f, 1f)
    }

    /**
     * Computes exact segment states for the top segmented story-style progress bar (`14` pages).
     */
    fun computeStorySegments(
        currentIndex: Int,
        totalPages: Int,
        activePageProgress: Float = 1f,
        reducedMotion: Boolean = false
    ): List<StoryProgressSegment> {
        val safeTotal = totalPages.coerceAtLeast(0)
        if (safeTotal == 0) return emptyList()
        val safeCurrent = currentIndex.coerceIn(0, safeTotal - 1)
        val activeFill = if (reducedMotion) 1f else activePageProgress.coerceIn(0f, 1f)
        return List(safeTotal) { idx ->
            when {
                idx < safeCurrent -> StoryProgressSegment(idx, StorySegmentState.COMPLETED, 1f)
                idx == safeCurrent -> StoryProgressSegment(idx, StorySegmentState.ACTIVE, activeFill)
                else -> StoryProgressSegment(idx, StorySegmentState.UPCOMING, 0f)
            }
        }
    }

    /**
     * Attempts to split a plain integer metric string (e.g. `"420 min"` or `"18"`) for display-only
     * count-up. Deliberately skips decimal/currency strings (containing `.` or `,`) so money formatting
     * is never altered during animation.
     */
    fun parseIntegerMetricOrNull(formatted: String): ParsedIntegerMetric? {
        val trimmed = formatted.trim()
        if (trimmed.isEmpty() || trimmed.contains('.') || trimmed.contains(',')) return null
        val match = INTEGER_METRIC_REGEX.matchEntire(trimmed) ?: return null
        val value = match.groupValues[2].toLongOrNull() ?: return null
        return ParsedIntegerMetric(
            prefix = match.groupValues[1],
            targetValue = value,
            suffix = match.groupValues[3]
        )
    }

    /**
     * Produces a TalkBack summary strictly when [payload] is non-null, safe to share,
     * and non-blank. Returns `null` for unsafe payloads.
     */
    fun shareCardAccessibilitySummary(payload: WrappedShareCardPayload?): String? {
        if (payload == null || !payload.isSafeToShare) return null
        val headline = payload.headline.trim()
        val metric = payload.metricLine.trim()
        if (headline.isEmpty() || metric.isEmpty()) return null
        val parts = mutableListOf<String>()
        payload.badgeLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        parts += headline
        parts += metric
        payload.subline.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        parts += "On-device sanitized preview."
        return parts.joinToString(". ")
    }
}
