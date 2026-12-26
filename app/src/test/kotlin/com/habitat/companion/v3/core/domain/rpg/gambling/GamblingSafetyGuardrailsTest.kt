package com.habitat.companion.v3.core.domain.rpg.gambling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamblingSafetyGuardrailsTest {

    private val now = 1_766_664_000_000L
    private val date = "2026-12-25"

    @Test
    fun gamblingEnabled_strictlyDefaultsToFalse() {
        assertFalse(GamblingConfig().gamblingEnabled)
        val denial = GamblingEngine.validateRoundEligibility(
            config = GamblingConfig(),
            pausedUntilEpochMs = null,
            dailyCounters = GamblingDailyCounters(date),
            requestId = "r1",
            seenRequestIds = emptySet(),
            mode = GamblingMode.COIN_FLIP,
            currency = GamblingStakeCurrency.RPG_GOLD,
            wager = 10,
            availableBalance = 500,
            nowEpochMs = now,
            localDateIso = date
        )
        assertEquals(GamblingPlayResult.Disabled, denial)
    }

    @Test
    fun safetyCaps_enforcePauseDuplicateWagerBalanceRoundsLossCooldownAndRollover() {
        val cfg = GamblingConfig(
            gamblingEnabled = true,
            maxSingleWagerGold = 50,
            maxDailyNetLossGold = 60,
            maxDailyRounds = 3,
            cooldownBetweenRoundsMs = 5_000L
        )
        val baseCounters = GamblingDailyCounters(
            localDateIso = date,
            roundsPlayed = 0,
            netGoldDelta = 0,
            lastRoundEpochMs = null
        )

        // Self-exclusion pause
        val paused = GamblingEngine.validateRoundEligibility(
            cfg, now + 60_000L, baseCounters, "r1", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 10, 500, now, date
        )
        assertTrue(paused is GamblingPlayResult.PausedSelfExcluded)

        // Duplicate requestId
        val dup = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters, "dup", setOf("dup"),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 10, 500, now, date
        )
        assertEquals(GamblingPlayResult.DuplicateRequest("dup"), dup)

        // Oversized single wager
        val tooBig = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters, "r2", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 51, 500, now, date
        )
        assertTrue(tooBig is GamblingPlayResult.InvalidWager)

        // Insufficient balance
        val broke = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters, "r3", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 20, 15, now, date
        )
        assertEquals(GamblingPlayResult.InsufficientBalance(15, 20), broke)

        // Daily round cap
        val cappedRounds = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters.copy(roundsPlayed = 3), "r4", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 10, 500, now, date
        )
        assertTrue(cappedRounds is GamblingPlayResult.DailyLimitReached)

        // Daily net loss overshoot guard (loss already 40, wager 25 -> 65 > 60)
        val lossOvershoot = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters.copy(netGoldDelta = -40), "r5", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 25, 500, now, date
        )
        assertTrue(lossOvershoot is GamblingPlayResult.DailyLimitReached)

        // Cooldown active
        val cooldown = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters.copy(lastRoundEpochMs = now - 2_000L), "r6", emptySet(),
            GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 10, 500, now, date
        )
        assertEquals(GamblingPlayResult.CooldownActive(3_000L), cooldown)

        // Next local date resets daily counters cleanly
        val rolledOver = GamblingEngine.validateRoundEligibility(
            cfg, null, baseCounters.copy(roundsPlayed = 3, netGoldDelta = -60, lastRoundEpochMs = now),
            "r7", emptySet(), GamblingMode.COIN_FLIP, GamblingStakeCurrency.RPG_GOLD, 10, 500, now + 10_000L, "2026-12-26"
        )
        assertNull(rolledOver)
    }
}
