package com.habitat.companion.v3.core.ui.rpg.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelRoomTransitionSpecTest {

    @Test
    fun wipeDurationIsStrictlyCappedAndCollapsesUnderReducedMotion() {
        assertTrue(PixelRoomTransitionSpec.MAX_WIPE_DURATION_MS <= 450L)
        assertEquals(450L, PixelRoomTransitionSpec.effectiveDurationMs(900L, reducedMotion = false))
        assertEquals(0L, PixelRoomTransitionSpec.effectiveDurationMs(380L, reducedMotion = true))
        assertEquals(0L, PixelRoomTransitionSpec.effectiveDurationMs(-50L, reducedMotion = false))
    }

    @Test
    fun phaseTransitionsAndMidpointSwapBehaveDeterministically() {
        val dur = 400L
        assertEquals(RoomWipePhase.IDLE, PixelRoomTransitionSpec.resolveWipePhase(-1L, dur))
        assertEquals(RoomWipePhase.COVERING, PixelRoomTransitionSpec.resolveWipePhase(100L, dur))
        assertEquals(RoomWipePhase.REVEALING, PixelRoomTransitionSpec.resolveWipePhase(200L, dur))
        assertEquals(RoomWipePhase.IDLE, PixelRoomTransitionSpec.resolveWipePhase(400L, dur))
        assertEquals(RoomWipePhase.IDLE, PixelRoomTransitionSpec.resolveWipePhase(150L, dur, reducedMotion = true))

        assertTrue(PixelRoomTransitionSpec.shouldSwapRoomContent(RoomWipePhase.COVERING, RoomWipePhase.REVEALING))
        assertFalse(PixelRoomTransitionSpec.shouldSwapRoomContent(RoomWipePhase.REVEALING, RoomWipePhase.IDLE))
        assertFalse(PixelRoomTransitionSpec.shouldSwapRoomContent(RoomWipePhase.IDLE, RoomWipePhase.COVERING))
    }

    @Test
    fun midpointCoversFullGridAndCellsStayStrictlyInBounds() {
        val cols = 11
        val rows = 9
        for (pattern in RoomWipePattern.entries) {
            val midCells = PixelRoomTransitionSpec.computeWipeCells(cols, rows, progress = 0.5f, pattern = pattern)
            assertEquals("Midpoint must cover 100% for $pattern", cols * rows, midCells.size)
            assertTrue(midCells.all { it.col in 0 until cols && it.row in 0 until rows })

            val partial = PixelRoomTransitionSpec.computeWipeCells(cols, rows, progress = 0.25f, pattern = pattern)
            assertTrue("Partial wipe should be non-empty for $pattern", partial.isNotEmpty())
            assertTrue("Partial wipe should not exceed full grid", partial.size <= cols * rows)
            assertTrue(partial.all { it.col in 0 until cols && it.row in 0 until rows })

            val start = PixelRoomTransitionSpec.computeWipeCells(cols, rows, progress = 0f, pattern = pattern)
            val end = PixelRoomTransitionSpec.computeWipeCells(cols, rows, progress = 1f, pattern = pattern)
            assertTrue(start.isEmpty())
            assertTrue(end.isEmpty())
        }
    }

    @Test
    fun reducedMotionReturnsEmptyCellsAndZeroCoverage() {
        assertEquals(0f, PixelRoomTransitionSpec.coverageAt(0.5f, reducedMotion = true), 0.0001f)
        assertTrue(
            PixelRoomTransitionSpec.computeWipeCells(11, 9, progress = 0.5f, reducedMotion = true).isEmpty()
        )
        assertFalse(
            PixelRoomTransitionSpec.isCellCovered(0, 0, 11, 9, progress = 0.5f, reducedMotion = true)
        )
    }
}
