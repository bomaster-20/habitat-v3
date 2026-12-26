package com.habitat.companion.v3.core.ui.wrapped

import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedShareCardPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedStoryMotionSpecTest {

    @Test
    fun interpolateCountUpIsExactLongSafeAndSnapsUnderReducedMotion() {
        assertEquals(0L, WrappedStoryMotionSpec.interpolateCountUp(target = 1_200L, progress = 0f, reducedMotion = false))
        assertEquals(600L, WrappedStoryMotionSpec.interpolateCountUp(target = 1_200L, progress = 0.5f, reducedMotion = false))
        assertEquals(1_200L, WrappedStoryMotionSpec.interpolateCountUp(target = 1_200L, progress = 1f, reducedMotion = false))
        assertEquals(1_200L, WrappedStoryMotionSpec.interpolateCountUp(target = 1_200L, progress = 0.2f, reducedMotion = true))

        // Large Long must never overflow
        val large = 5_000_000_000_000L
        assertEquals(large / 2L, WrappedStoryMotionSpec.interpolateCountUp(target = large, progress = 0.5f, reducedMotion = false))
    }

    @Test
    fun storySegmentsTrackAll14PagesWithReducedMotionSnap() {
        val segments = WrappedStoryMotionSpec.computeStorySegments(
            currentIndex = 4,
            totalPages = WrappedStoryMotionSpec.YEARLY_SEGMENT_COUNT,
            activePageProgress = 0.4f,
            reducedMotion = false
        )
        assertEquals(14, segments.size)
        assertEquals(StorySegmentState.COMPLETED, segments[3].state)
        assertEquals(1f, segments[3].fillFraction, 0.0001f)
        assertEquals(StorySegmentState.ACTIVE, segments[4].state)
        assertEquals(0.4f, segments[4].fillFraction, 0.0001f)
        assertEquals(StorySegmentState.UPCOMING, segments[5].state)
        assertEquals(0f, segments[5].fillFraction, 0.0001f)

        val reduced = WrappedStoryMotionSpec.computeStorySegments(
            currentIndex = 4,
            totalPages = 14,
            activePageProgress = 0.2f,
            reducedMotion = true
        )
        assertEquals(1f, reduced[4].fillFraction, 0.0001f)
    }

    @Test
    fun parseIntegerMetricSkipsDecimalAndFormattedMoneyStrings() {
        val minutes = WrappedStoryMotionSpec.parseIntegerMetricOrNull("420 min")
        assertNotNull(minutes)
        assertEquals(420L, minutes!!.targetValue)
        assertEquals(" min", minutes.suffix)

        // Money/decimal strings must NEVER be animated via integer parser
        assertNull(WrappedStoryMotionSpec.parseIntegerMetricOrNull("124.50 EGP"))
        assertNull(WrappedStoryMotionSpec.parseIntegerMetricOrNull("1,250 pts"))
    }

    @Test
    fun shareCardAccessibilitySummaryRefusesUnsafeOrBlankPayloads() {
        val unsafe = WrappedShareCardPayload(
            cardId = "c1",
            headline = "Sensitive",
            metricLine = "100",
            subline = "Sub",
            isSafeToShare = false
        )
        assertNull(WrappedStoryMotionSpec.shareCardAccessibilitySummary(unsafe))
        assertNull(WrappedStoryMotionSpec.shareCardAccessibilitySummary(null))

        val safe = WrappedShareCardPayload(
            cardId = "c2",
            headline = "2026 Focus Summary",
            metricLine = "420 min",
            subline = "Consistent pacing",
            badgeLabel = "LOCAL SUMMARY",
            isSafeToShare = true
        )
        val summary = WrappedStoryMotionSpec.shareCardAccessibilitySummary(safe)
        assertNotNull(summary)
        assertTrue(summary!!.contains("2026 Focus Summary"))
        assertTrue(summary.contains("420 min"))
        assertTrue(summary.contains("On-device sanitized preview"))
    }

    @Test
    fun barRevealCollapsesImmediatelyUnderReducedMotion() {
        assertEquals(0.8f, WrappedStoryMotionSpec.revealBarFraction(0.8f, progress = 0.1f, reducedMotion = true), 0.0001f)
        assertEquals(0f, WrappedStoryMotionSpec.revealBarFraction(0.8f, progress = 0f, reducedMotion = false), 0.0001f)
        assertEquals(0.8f, WrappedStoryMotionSpec.revealBarFraction(0.8f, progress = 1f, reducedMotion = false), 0.0001f)
    }
}
