package com.habitat.companion.v3.core.ui.gambling

import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingModeCatalog
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingOutcome
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamblingAnimationSpecTest {

    @Test
    fun feedbackToneStrictlyPreventsLossDisguisedAsWin() {
        // 0.5x return (payout < wager) MUST be LOSS_MATTE, never WIN_POSITIVE
        assertEquals(GamblingFeedbackTone.LOSS_MATTE, GamblingAnimationSpec.classifyFeedbackTone(wagerAmount = 10, grossPayoutAmount = 5))
        assertEquals(GamblingFeedbackTone.LOSS_MATTE, GamblingAnimationSpec.classifyFeedbackTone(wagerAmount = 10, grossPayoutAmount = 0))
        // Exact tie MUST be PUSH_NEUTRAL
        assertEquals(GamblingFeedbackTone.PUSH_NEUTRAL, GamblingAnimationSpec.classifyFeedbackTone(wagerAmount = 10, grossPayoutAmount = 10))
        // Strictly positive profit MUST be WIN_POSITIVE
        assertEquals(GamblingFeedbackTone.WIN_POSITIVE, GamblingAnimationSpec.classifyFeedbackTone(wagerAmount = 10, grossPayoutAmount = 15))
    }

    @Test
    fun uniformSettleProgressIsStrictlyMonotonicWithoutOvershoot() {
        val duration = GamblingAnimationSpec.MAX_ROUND_ANIM_MS
        var prev = 0f
        for (elapsed in 0L..duration step 30L) {
            val current = GamblingAnimationSpec.uniformSettleProgress(elapsed, duration, reducedMotion = false)
            assertTrue("Progress must stay in [0, 1], got $current", current in 0f..1f)
            assertTrue("Progress must be monotonic non-decreasing ($current < $prev)", current >= prev)
            prev = current
        }
        assertEquals(1f, GamblingAnimationSpec.uniformSettleProgress(duration, duration, reducedMotion = false), 0.0001f)
        assertEquals(1f, GamblingAnimationSpec.uniformSettleProgress(0L, duration, reducedMotion = true), 0.0001f)
    }

    @Test
    fun allFiveModesStayWithinMaxDurationAndCollapseUnderReducedMotion() {
        for (mode in GamblingMode.entries) {
            val active = GamblingAnimationSpec.effectiveDurationMs(mode, reducedMotion = false)
            val reduced = GamblingAnimationSpec.effectiveDurationMs(mode, reducedMotion = true)
            assertTrue("Mode $mode exceeded 900ms cap: $active", active in 1L..GamblingAnimationSpec.MAX_ROUND_ANIM_MS)
            assertEquals(0L, reduced)
        }
        assertTrue(GamblingAnimationSpec.areControlsLocked(GamblingPlaybackPhase.RESOLVING))
        assertFalse(GamblingAnimationSpec.areControlsLocked(GamblingPlaybackPhase.IDLE))
        assertFalse(GamblingAnimationSpec.areControlsLocked(GamblingPlaybackPhase.SETTLED))
    }

    @Test
    fun wheelWedgesSumTo360AndLandDeadCenterOnSettledSector() {
        val wedges = GamblingAnimationSpec.buildWheelWedges(GamblingModeCatalog.lootWheelSectors)
        assertEquals(GamblingModeCatalog.lootWheelSectors.size, wedges.size)
        val totalSweep = wedges.sumOf { it.sweepAngleDeg.toDouble() }
        assertEquals(360.0, totalSweep, 0.01)

        // Ensure Half Back (0.5x) is strictly flagged as a loss wedge (zero LDW)
        val halfBack = wedges.first { it.sectorId == "wheel_half" }
        assertTrue(halfBack.isLossWedge)
        assertFalse(halfBack.isPushWedge)

        val matchedIdx = GamblingAnimationSpec.findWheelWedgeIndex("Wheel stopped on Boost (1.5x)", wedges)
        val finalAngle = GamblingAnimationSpec.wheelRotationDeg(
            settledWedgeIndex = matchedIdx,
            wedges = wedges,
            settleProgress = 1f,
            fullSpins = 3,
            reducedMotion = false
        )
        // Rotating wedge center by finalAngle MUST place it strictly under -90 deg top pointer
        val landedCenter = (wedges[matchedIdx].centerAngleDeg + finalAngle) % 360f
        val normalizedDelta = ((landedCenter - (-90f)) % 360f + 540f) % 360f - 180f
        assertEquals(0f, normalizedDelta, 0.05f)
    }

    @Test
    fun parsersAndPlaybackStateReflectSettledOutcomeAcrossModes() {
        assertTrue(GamblingAnimationSpec.parseCoinLandedHeads("Coin landed HEADS (picked TAILS)"))
        assertFalse(GamblingAnimationSpec.parseCoinLandedHeads("Coin landed TAILS (picked HEADS)"))
        assertEquals(73, GamblingAnimationSpec.parseDiceRoll("Rolled 73 (OVER 50, winCount=50/100)"))
        assertEquals(73, GamblingAnimationSpec.diceDisplayValue(73, settleProgress = 1f, seedKey = "req_1", reducedMotion = false))
        assertEquals(73, GamblingAnimationSpec.diceDisplayValue(73, settleProgress = 0.2f, seedKey = "req_1", reducedMotion = true))
        assertEquals("8S" to "QH", GamblingAnimationSpec.parseHighLowCards("8S -> QH (guess HIGHER)"))

        val lossHalfBack = GamblingRoundRecord(
            requestId = "req_ldw_check",
            epochMs = 1_000L,
            localDateIso = "2026-12-25",
            mode = GamblingMode.LOOT_WHEEL,
            currency = GamblingStakeCurrency.RPG_GOLD,
            wagerAmount = 10,
            grossPayoutAmount = 5,
            netDeltaAmount = -5,
            outcome = GamblingOutcome.LOSS,
            summaryText = "Wheel stopped on Half Back (0.5x)"
        )
        val playback = GamblingAnimationSpec.buildPlaybackState(sequenceId = 4, record = lossHalfBack, reducedMotion = false)
        assertEquals(GamblingFeedbackTone.LOSS_MATTE, playback.tone)
        assertTrue(playback.announcementText.startsWith("Loss."))
    }
}
