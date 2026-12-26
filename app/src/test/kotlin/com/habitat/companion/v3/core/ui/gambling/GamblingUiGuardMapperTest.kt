package com.habitat.companion.v3.core.ui.gambling

import com.habitat.companion.v3.core.design.components.StoppingCueKind
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingModeCatalog
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamblingUiGuardMapperTest {

    private fun baseSnapshot(
        enabled: Boolean,
        currency: GamblingStakeCurrency = GamblingStakeCurrency.RPG_GOLD,
        pausedUntil: Long? = null,
        roundsPlayed: Int = 0,
        netGoldDelta: Int = 0,
        netMinutesDelta: Int = 0
    ) = GamblingStatsSnapshot(
        gamblingEnabled = enabled,
        activeCurrency = currency,
        pausedUntilEpochMs = pausedUntil,
        dailyCounters = GamblingDailyCounters(
            localDateIso = "2026-12-25",
            roundsPlayed = roundsPlayed,
            netGoldDelta = netGoldDelta,
            netMinutesDelta = netMinutesDelta
        ),
        lifetimeRounds = roundsPlayed,
        lifetimeWins = 0,
        lifetimeLosses = 0,
        lifetimePushes = 0,
        lifetimeNetGoldDelta = netGoldDelta,
        lifetimeNetMinutesDelta = netMinutesDelta,
        roundsByMode = emptyMap(),
        activeBlackjackHand = null,
        recentHistory = emptyList(),
        modesMetadata = GamblingModeCatalog.modesMetadata
    )

    @Test
    fun disabledStateBlocksAccessWithZeroUpsellLanguage() {
        val guard = GamblingUiGuardMapper.resolveGuardState(
            snapshot = baseSnapshot(enabled = false),
            config = GamblingConfig(gamblingEnabled = false),
            nowEpochMs = 10_000L
        )
        assertFalse(guard.isAccessible)
        assertNull(guard.stoppingCueKind)
        assertFalse(guard.disabledNeutralBody.contains("win", ignoreCase = true))
        assertFalse(guard.disabledNeutralBody.contains("enable now", ignoreCase = true))
        assertTrue(guard.fairnessBannerText.contains("applyMultipliers = false"))
    }

    @Test
    fun selfExclusionAndCapsTriggerStoppingCue() {
        val paused = GamblingUiGuardMapper.resolveGuardState(
            snapshot = baseSnapshot(enabled = true, pausedUntil = 10_000L + 120_000L),
            nowEpochMs = 10_000L
        )
        assertTrue(paused.isSelfExcluded)
        assertEquals(2L, paused.pauseRemainingMinutes)
        assertEquals(StoppingCueKind.GAMBLING_DAILY_CAP_REACHED, paused.stoppingCueKind)

        val roundsCap = GamblingUiGuardMapper.resolveGuardState(
            snapshot = baseSnapshot(enabled = true, roundsPlayed = 10),
            config = GamblingConfig(gamblingEnabled = true, maxDailyRounds = 10),
            nowEpochMs = 10_000L
        )
        assertTrue(roundsCap.isDailyRoundsCapReached)
        assertEquals(StoppingCueKind.GAMBLING_DAILY_CAP_REACHED, roundsCap.stoppingCueKind)

        val lossCap = GamblingUiGuardMapper.resolveGuardState(
            snapshot = baseSnapshot(enabled = true, currency = GamblingStakeCurrency.BUM_TIME_MINUTES, netMinutesDelta = -30),
            config = GamblingConfig(gamblingEnabled = true, maxDailyNetLossMinutes = 30),
            nowEpochMs = 10_000L
        )
        assertTrue(lossCap.isDailyLossCapReached)
        assertTrue(lossCap.requiresExplicitConfirmSheet)
        assertEquals(StoppingCueKind.GAMBLING_DAILY_CAP_REACHED, lossCap.stoppingCueKind)
    }

    @Test
    fun bumTimeRequiresConfirmSheetAndRtpFormattingIsExact() {
        assertFalse(GamblingUiGuardMapper.requiresConfirmSheet(GamblingStakeCurrency.RPG_GOLD))
        assertTrue(GamblingUiGuardMapper.requiresConfirmSheet(GamblingStakeCurrency.BUM_TIME_MINUTES))
        assertEquals("96.0%", GamblingUiGuardMapper.formatRtpPercent(0.960))
        assertEquals("97.5%", GamblingUiGuardMapper.formatRtpPercent(0.975))
        assertEquals("98.5%", GamblingUiGuardMapper.formatRtpPercent(0.985))
    }
}
