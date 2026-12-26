package com.habitat.companion.v3.core.ui.synergy

import com.habitat.companion.v3.core.domain.synergy.SynergyDiscoveryEntry
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergySnapshot
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SynergyBoardMapperTest {

    @Test
    fun boardAlwaysShowsAllSevenCardsAndDiscoveryRatio() {
        val snapshot = SynergySnapshot(
            statusesById = mapOf(
                SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN to SynergyRuntimeStatus.ACTIVE,
                SynergyId.VOICE_TO_PROOF_PIPELINE to SynergyRuntimeStatus.STANDBY
            ),
            activeBuffs = SynergyTransientBuffs(
                examLockdownRecommended = true,
                examWindowLabel = "Finals Card 1234-5678-9012-3456",
                examDaysRemaining = 4,
                cinemaPassTokenEligible = true,
                stagedVoiceProofDraftsCount = 2
            ),
            discoveredCount = 2,
            discoveredEntries = mapOf(
                SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN to SynergyDiscoveryEntry(
                    synergyId = SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN,
                    discoveredAtEpochMs = 1L,
                    activationCount = 5,
                    lastActivatedEpochMs = 2L
                )
            )
        )

        val board = SynergyBoardMapper.buildBoardState(snapshot)
        assertEquals(7, board.totalCount)
        assertEquals(7, board.cards.size)
        assertEquals("2 / 7 discovered", board.progressLabel)
        assertTrue(board.unwiredBuffNotice.contains("unwired", ignoreCase = true))

        val examAdv = board.advisories.first { it.id == "exam_lockdown" }
        assertTrue(examAdv.body.contains("advisory only", ignoreCase = true))
        assertTrue(!examAdv.body.contains("1234-5678"))

        val cinemaAdv = board.advisories.first { it.id == "cinema_pass" }
        assertTrue(cinemaAdv.body.contains("never overrides", ignoreCase = true))

        val voiceAdv = board.advisories.first { it.id == "voice_drafts" }
        assertTrue(voiceAdv.body.contains("manual proof check", ignoreCase = true))
        assertEquals("Manual review", voiceAdv.badgeLabel)
    }

    @Test
    fun statusLabelsMapCleanly() {
        assertEquals("Active", SynergyBoardMapper.statusLabel(SynergyRuntimeStatus.ACTIVE))
        assertEquals("Standby", SynergyBoardMapper.statusLabel(SynergyRuntimeStatus.STANDBY))
        assertEquals("Module Off", SynergyBoardMapper.statusLabel(SynergyRuntimeStatus.MODULE_DISABLED))
        assertEquals("Cooldown", SynergyBoardMapper.statusLabel(SynergyRuntimeStatus.COOLDOWN))
    }

    @Test
    fun boardWithLiveHooksWiredReportsLiveWithoutOverclaimingPendingConsumers() {
        val snapshot = SynergySnapshot(
            activeBuffs = SynergyTransientBuffs(
                examLockdownRecommended = true,
                cinemaPassTokenEligible = true,
                stagedVoiceProofDraftsCount = 1
            )
        )
        val board = SynergyBoardMapper.buildBoardState(snapshot, liveHooksWired = true)
        assertEquals(SynergyBoardMapper.LIVE_HOOK_NOTICE, board.unwiredBuffNotice)
        assertTrue(board.unwiredBuffNotice.contains("Live — active", ignoreCase = true))
        assertTrue(board.unwiredBuffNotice.contains("Gambling stays isolated", ignoreCase = true))
        assertTrue(board.unwiredBuffNotice.contains("studyProofMasteryTag", ignoreCase = false))
        assertTrue(board.advisories.first { it.id == "exam_lockdown" }.body.contains("advisory only", ignoreCase = true))
        assertTrue(board.advisories.first { it.id == "cinema_pass" }.body.contains("never overrides", ignoreCase = true))
        assertTrue(board.advisories.first { it.id == "voice_drafts" }.body.contains("manual proof check", ignoreCase = true))
    }
}
