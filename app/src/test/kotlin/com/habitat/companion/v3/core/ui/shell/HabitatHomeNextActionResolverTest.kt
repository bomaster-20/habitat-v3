package com.habitat.companion.v3.core.ui.shell

import com.habitat.companion.v3.core.design.components.StoppingCueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatHomeNextActionResolverTest {

    @Test
    fun nextAction_priorityOrder_focusBeatsDraftBeatsShieldBeatsTaskBeatsIdle() {
        val focus = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = true,
            stagedVoiceDraftCount = 3,
            reviewShieldActive = true,
            topOpenTaskTitle = "Write summary",
            ankiEnabled = true
        )
        assertEquals(HomeActionKind.RESUME_FOCUS_SESSION, focus.kind)

        val draft = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = false,
            stagedVoiceDraftCount = 2,
            reviewShieldActive = true,
            topOpenTaskTitle = "Write summary",
            ankiEnabled = true
        )
        assertEquals(HomeActionKind.REVIEW_STAGED_VOICE_DRAFT, draft.kind)
        assertTrue(draft.subtitle.contains("manual proof check", ignoreCase = true))
        assertTrue(draft.title.contains("2 proof drafts", ignoreCase = true))

        val singleDraft = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = false,
            stagedVoiceDraftCount = 1,
            reviewShieldActive = false,
            topOpenTaskTitle = null,
            ankiEnabled = false
        )
        assertEquals(HomeActionKind.REVIEW_STAGED_VOICE_DRAFT, singleDraft.kind)
        assertTrue(singleDraft.title.contains("1 proof draft", ignoreCase = true))

        val shield = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = false,
            stagedVoiceDraftCount = 0,
            reviewShieldActive = true,
            topOpenTaskTitle = "Write summary",
            ankiEnabled = true
        )
        assertEquals(HomeActionKind.CLEAR_ANKI_REVIEW_SHIELD, shield.kind)

        val shieldIgnoredWhenAnkiDisabled = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = false,
            stagedVoiceDraftCount = 0,
            reviewShieldActive = true,
            topOpenTaskTitle = "  Write summary  ",
            ankiEnabled = false
        )
        assertEquals(HomeActionKind.COMPLETE_TOP_TASK, shieldIgnoredWhenAnkiDisabled.kind)
        assertEquals("Write summary", shieldIgnoredWhenAnkiDisabled.title)

        val idle = HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = false,
            stagedVoiceDraftCount = 0,
            reviewShieldActive = false,
            topOpenTaskTitle = "   ",
            ankiEnabled = true
        )
        assertEquals(HomeActionKind.START_FOCUS_BLOCK, idle.kind)
        assertFalse(idle.title.contains("gambl", ignoreCase = true))
        assertFalse(idle.subtitle.contains("gambl", ignoreCase = true))
        assertFalse(idle.ctaLabel.contains("gambl", ignoreCase = true))
    }

    @Test
    fun stoppingCue_priorityOrderMatchesEthicalRules() {
        assertEquals(
            StoppingCueKind.GAMBLING_DAILY_CAP_REACHED,
            HabitatHomeNextActionResolver.resolveStoppingCue(
                focusBlockCompletedNow = true,
                timeBankDailyCapReached = true,
                gamblingDailyCapReached = true
            )
        )
        assertEquals(
            StoppingCueKind.TIME_BANK_CAP_REACHED,
            HabitatHomeNextActionResolver.resolveStoppingCue(
                focusBlockCompletedNow = true,
                timeBankDailyCapReached = true,
                gamblingDailyCapReached = false
            )
        )
        assertEquals(
            StoppingCueKind.FOCUS_BLOCK_COMPLETE,
            HabitatHomeNextActionResolver.resolveStoppingCue(
                focusBlockCompletedNow = true,
                timeBankDailyCapReached = false,
                gamblingDailyCapReached = false
            )
        )
        assertNull(
            HabitatHomeNextActionResolver.resolveStoppingCue(
                focusBlockCompletedNow = false,
                timeBankDailyCapReached = false,
                gamblingDailyCapReached = false
            )
        )
    }

    @Test
    fun formatSignedMinorUnits_usesExactIntegerFormatting() {
        assertEquals(
            "+1,250.50 EGP",
            HabitatHomeNextActionResolver.formatSignedMinorUnits(125050L, "egp", isCredit = true)
        )
        assertEquals(
            "-42.05 EGP",
            HabitatHomeNextActionResolver.formatSignedMinorUnits(4205L, "EGP", isCredit = false)
        )
        assertEquals(
            "+0.00 EGP",
            HabitatHomeNextActionResolver.formatSignedMinorUnits(0L, "", isCredit = true)
        )
    }

    @Test
    fun formatSafeCounterpartyCategory_sanitizesSensitiveTokensAndBlankFallbacks() {
        val redacted = HabitatHomeNextActionResolver.formatSafeCounterpartyCategory(
            sourceLabel = "Card 1234-5678-9012-3456",
            isCredit = false
        )
        assertFalse(redacted.contains("1234-5678"))
        assertTrue(redacted.endsWith("• Outflow"))

        val fallback = HabitatHomeNextActionResolver.formatSafeCounterpartyCategory(
            sourceLabel = "   ",
            isCredit = true
        )
        assertEquals("Wallet / Bank • Inflow", fallback)
    }
}
