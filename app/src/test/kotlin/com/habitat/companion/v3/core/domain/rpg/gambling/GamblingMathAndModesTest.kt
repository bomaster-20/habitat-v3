package com.habitat.companion.v3.core.domain.rpg.gambling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamblingMathAndModesTest {

    private val now = 1_766_664_000_000L
    private val date = "2026-12-25"

    @Test
    fun catalogInvariants_passWithExactWeightsAndFairRtps() {
        assertTrue(GamblingModeCatalog.validateGamblingCatalog().isEmpty())
        assertEquals(5, GamblingModeCatalog.modesMetadata.size)
        assertEquals(100, GamblingModeCatalog.lootWheelSectors.sumOf { it.weight })
        assertEquals(0.96, GamblingModeCatalog.wheelTheoreticalRtp(), 1e-9)
    }

    @Test
    fun deterministicReplay_identicalSeedProducesIdenticalResultAcrossModes() {
        val seed = 123_456_789L
        val coin1 = GamblingEngine.playCoinFlip(CoinFlipChoice.HEADS, 20, GamblingStakeCurrency.RPG_GOLD, "r1", seed, now, date)
        val coin2 = GamblingEngine.playCoinFlip(CoinFlipChoice.HEADS, 20, GamblingStakeCurrency.RPG_GOLD, "r1", seed, now, date)
        assertEquals(coin1, coin2)

        val dice1 = GamblingEngine.playDiceOverUnder(DiceOverUnderChoice(50, true), 20, GamblingStakeCurrency.RPG_GOLD, "r2", seed, now, date).getOrThrow()
        val dice2 = GamblingEngine.playDiceOverUnder(DiceOverUnderChoice(50, true), 20, GamblingStakeCurrency.RPG_GOLD, "r2", seed, now, date).getOrThrow()
        assertEquals(dice1, dice2)

        val hl1 = GamblingEngine.playHighLowCard(HighLowChoice.HIGHER, 20, GamblingStakeCurrency.RPG_GOLD, "r3", seed, now, date)
        val hl2 = GamblingEngine.playHighLowCard(HighLowChoice.HIGHER, 20, GamblingStakeCurrency.RPG_GOLD, "r3", seed, now, date)
        assertEquals(hl1, hl2)

        val w1 = GamblingEngine.playLootWheel(20, GamblingStakeCurrency.RPG_GOLD, "r4", seed, now, date)
        val w2 = GamblingEngine.playLootWheel(20, GamblingStakeCurrency.RPG_GOLD, "r4", seed, now, date)
        assertEquals(w1, w2)

        val bj1 = GamblingEngine.dealBlackjack(20, GamblingStakeCurrency.RPG_GOLD, "r5", seed, now, date)
        val bj2 = GamblingEngine.dealBlackjack(20, GamblingStakeCurrency.RPG_GOLD, "r5", seed, now, date)
        assertEquals(bj1, bj2)
    }

    @Test
    fun monteCarloRtp_matchesPublishedFairRtpWithoutRigging() {
        val rounds = 10_000
        val wager = 100

        var coinReturned = 0L
        var wheelReturned = 0L
        var diceReturned = 0L
        for (i in 0 until rounds) {
            val seed = 900_000L + i * 31L
            coinReturned += GamblingEngine.playCoinFlip(
                CoinFlipChoice.HEADS, wager, GamblingStakeCurrency.RPG_GOLD, "c$i", seed, now, date
            ).grossPayoutAmount
            wheelReturned += GamblingEngine.playLootWheel(
                wager, GamblingStakeCurrency.RPG_GOLD, "w$i", seed, now, date
            ).grossPayoutAmount
            diceReturned += GamblingEngine.playDiceOverUnder(
                DiceOverUnderChoice(50, true), wager, GamblingStakeCurrency.RPG_GOLD, "d$i", seed, now, date
            ).getOrThrow().grossPayoutAmount
        }
        val totalWagered = rounds.toDouble() * wager.toDouble()
        val coinRtp = coinReturned / totalWagered
        val wheelRtp = wheelReturned / totalWagered
        val diceRtp = diceReturned / totalWagered

        assertTrue("Coin flip RTP $coinRtp out of fair band", coinRtp in 0.93..1.02)
        assertTrue("Loot wheel RTP $wheelRtp out of fair band", wheelRtp in 0.91..1.01)
        assertTrue("Dice RTP $diceRtp out of fair band", diceRtp in 0.92..1.02)
    }

    @Test
    fun dice_rejectsTargetOutsideAllowedBounds() {
        assertTrue(
            GamblingEngine.playDiceOverUnder(
                DiceOverUnderChoice(4, true), 10, GamblingStakeCurrency.RPG_GOLD, "bad1", 1L, now, date
            ).isFailure
        )
        assertTrue(
            GamblingEngine.playDiceOverUnder(
                DiceOverUnderChoice(96, false), 10, GamblingStakeCurrency.RPG_GOLD, "bad2", 1L, now, date
            ).isFailure
        )
    }

    @Test
    fun highLow_exactTieReturnsPushRefund() {
        var tieFound = false
        for (seed in 0L..500L) {
            val deck = GamblingEngine.shuffledStandardDeck(seed)
            if (deck[0].rank == deck[1].rank) {
                val res = GamblingEngine.playHighLowCard(
                    HighLowChoice.HIGHER, 20, GamblingStakeCurrency.RPG_GOLD, "tie_$seed", seed, now, date
                )
                assertEquals(GamblingOutcome.PUSH, res.outcome)
                assertEquals(20, res.grossPayoutAmount)
                assertEquals(0, res.netDeltaAmount)
                tieFound = true
                break
            }
        }
        assertTrue("Expected to find at least one tie seed", tieFound)
    }

    @Test
    fun blackjack_handlesSoftAcesNatural3To2BustAndDealerStandOn17() {
        // Soft Ace -> 17
        val soft17 = GamblingEngine.evaluateBlackjackHand(
            listOf(PlayingCard(14, CardSuit.SPADES), PlayingCard(6, CardSuit.HEARTS))
        )
        assertEquals(17, soft17.value)
        assertTrue(soft17.isSoft)
        assertFalse(soft17.isBust)

        // Ace demoted 11 -> 1 to avoid bust
        val hard13 = GamblingEngine.evaluateBlackjackHand(
            listOf(PlayingCard(14, CardSuit.SPADES), PlayingCard(6, CardSuit.HEARTS), PlayingCard(6, CardSuit.CLUBS))
        )
        assertEquals(13, hard13.value)
        assertFalse(hard13.isSoft)
        assertFalse(hard13.isBust)

        // Natural Blackjack pays 3:2 (wager=20 -> 50 gross)
        val natHand = BlackjackHandState(
            requestId = "bj_nat",
            startedAtEpochMs = now,
            localDateIso = date,
            currency = GamblingStakeCurrency.RPG_GOLD,
            wagerAmount = 20,
            deck = listOf(PlayingCard(10, CardSuit.CLUBS), PlayingCard(9, CardSuit.DIAMONDS)),
            nextDeckIndex = 0,
            playerCards = listOf(PlayingCard(14, CardSuit.SPADES), PlayingCard(13, CardSuit.HEARTS)),
            dealerCards = listOf(PlayingCard(10, CardSuit.DIAMONDS), PlayingCard(7, CardSuit.CLUBS))
        )
        assertTrue(GamblingEngine.evaluateBlackjackHand(natHand.playerCards).isNaturalBlackjack)

        // Stand: dealer has soft 17 and must STAND (does not draw the 10)
        val dealerSoft17 = natHand.copy(
            playerCards = listOf(PlayingCard(10, CardSuit.SPADES), PlayingCard(8, CardSuit.HEARTS)), // 18
            dealerCards = listOf(PlayingCard(14, CardSuit.DIAMONDS), PlayingCard(6, CardSuit.CLUBS)) // soft 17
        )
        val standRes = GamblingEngine.actBlackjack(dealerSoft17, BlackjackAction.STAND, now)
            as GamblingEngine.BlackjackStepResult.Finished
        assertEquals(GamblingOutcome.WIN, standRes.record.outcome)
        assertEquals(40, standRes.record.grossPayoutAmount)

        // Push at 17
        val pushHand = dealerSoft17.copy(
            playerCards = listOf(PlayingCard(10, CardSuit.SPADES), PlayingCard(7, CardSuit.HEARTS))
        )
        val pushRes = GamblingEngine.actBlackjack(pushHand, BlackjackAction.STAND, now)
            as GamblingEngine.BlackjackStepResult.Finished
        assertEquals(GamblingOutcome.PUSH, pushRes.record.outcome)
        assertEquals(20, pushRes.record.grossPayoutAmount)

        // Hit bust (> 21)
        val bustHand = dealerSoft17.copy(
            playerCards = listOf(PlayingCard(10, CardSuit.SPADES), PlayingCard(6, CardSuit.HEARTS)),
            deck = listOf(PlayingCard(9, CardSuit.CLUBS))
        )
        val bustRes = GamblingEngine.actBlackjack(bustHand, BlackjackAction.HIT, now)
            as GamblingEngine.BlackjackStepResult.Finished
        assertEquals(GamblingOutcome.LOSS, bustRes.record.outcome)
        assertEquals(0, bustRes.record.grossPayoutAmount)
    }

    @Test
    fun blackjack_naturalDealPaysThreeToTwo() {
        var foundNatural = false
        for (seed in 0L..1000L) {
            val res = GamblingEngine.dealBlackjack(20, GamblingStakeCurrency.RPG_GOLD, "nat_$seed", seed, now, date)
            if (res is GamblingEngine.BlackjackStepResult.Finished && res.record.outcome == GamblingOutcome.WIN) {
                assertEquals(50, res.record.grossPayoutAmount)
                assertEquals(30, res.record.netDeltaAmount)
                foundNatural = true
                break
            }
        }
        assertTrue("Expected natural 21 within 1000 deterministic seeds", foundNatural)
    }
}
