package com.habitat.companion.v3.core.domain.rpg.gambling

import kotlin.math.floor
import kotlin.random.Random

/**
 * Pure deterministic Wave 10G gambling engine.
 *
 * Strict invariants:
 * - Zero `android.*` imports, zero wall-clock calls, zero `org.json`, zero unseeded Random.
 * - Zero rigging, zero near-miss biasing, zero multiplier scaling (`applyMultipliers = false`).
 * - Integer-floor payouts for Gold/minutes so rounding never inflates EV above published RTP.
 */
object GamblingEngine {

    /**
     * Strict ordered eligibility check before any wager debit or round roll.
     * Prevents overshooting daily net loss caps on a single bet.
     */
    fun validateRoundEligibility(
        config: GamblingConfig,
        pausedUntilEpochMs: Long?,
        dailyCounters: GamblingDailyCounters,
        requestId: String,
        seenRequestIds: Set<String>,
        mode: GamblingMode,
        currency: GamblingStakeCurrency,
        wager: Int,
        availableBalance: Int,
        nowEpochMs: Long,
        localDateIso: String
    ): GamblingPlayResult? {
        val cleanCfg = config.sanitized()
        if (!cleanCfg.gamblingEnabled) return GamblingPlayResult.Disabled

        if (pausedUntilEpochMs != null && nowEpochMs < pausedUntilEpochMs) {
            return GamblingPlayResult.PausedSelfExcluded(pausedUntilEpochMs)
        }

        val cleanReq = requestId.trim()
        if (cleanReq.isEmpty()) {
            return GamblingPlayResult.InvalidWager("requestId must not be blank.")
        }
        if (cleanReq in seenRequestIds) {
            return GamblingPlayResult.DuplicateRequest(cleanReq)
        }

        val meta = GamblingModeCatalog.metadataFor(mode)
        val minStake = when (currency) {
            GamblingStakeCurrency.RPG_GOLD -> meta.minStakeGold
            GamblingStakeCurrency.BUM_TIME_MINUTES -> meta.minStakeMinutes
        }
        val maxSingle = when (currency) {
            GamblingStakeCurrency.RPG_GOLD -> cleanCfg.maxSingleWagerGold
            GamblingStakeCurrency.BUM_TIME_MINUTES -> cleanCfg.maxSingleWagerMinutes
        }
        if (wager < minStake) {
            return GamblingPlayResult.InvalidWager("Minimum stake for ${meta.displayName} is $minStake.")
        }
        if (wager > maxSingle) {
            return GamblingPlayResult.InvalidWager("Single wager $wager exceeds cap $maxSingle.")
        }
        if (availableBalance < wager) {
            return GamblingPlayResult.InsufficientBalance(available = availableBalance, required = wager)
        }

        val todayCounters = normalizeCountersForDate(dailyCounters, localDateIso)
        if (todayCounters.roundsPlayed >= cleanCfg.maxDailyRounds) {
            return GamblingPlayResult.DailyLimitReached(
                "Daily round cap reached (${todayCounters.roundsPlayed}/${cleanCfg.maxDailyRounds})."
            )
        }

        val currentNetLoss = when (currency) {
            GamblingStakeCurrency.RPG_GOLD -> (-todayCounters.netGoldDelta).coerceAtLeast(0)
            GamblingStakeCurrency.BUM_TIME_MINUTES -> (-todayCounters.netMinutesDelta).coerceAtLeast(0)
        }
        val maxDailyLoss = when (currency) {
            GamblingStakeCurrency.RPG_GOLD -> cleanCfg.maxDailyNetLossGold
            GamblingStakeCurrency.BUM_TIME_MINUTES -> cleanCfg.maxDailyNetLossMinutes
        }
        if (currentNetLoss + wager > maxDailyLoss) {
            return GamblingPlayResult.DailyLimitReached(
                "Wager $wager would risk exceeding daily net loss cap ($currentNetLoss/$maxDailyLoss)."
            )
        }

        val lastTs = todayCounters.lastRoundEpochMs
        if (lastTs != null && cleanCfg.cooldownBetweenRoundsMs > 0L) {
            val elapsed = (nowEpochMs - lastTs).coerceAtLeast(0L)
            if (elapsed < cleanCfg.cooldownBetweenRoundsMs) {
                return GamblingPlayResult.CooldownActive(cleanCfg.cooldownBetweenRoundsMs - elapsed)
            }
        }
        return null
    }

    fun normalizeCountersForDate(
        counters: GamblingDailyCounters,
        localDateIso: String
    ): GamblingDailyCounters =
        if (counters.localDateIso == localDateIso) counters
        else GamblingDailyCounters(localDateIso = localDateIso)

    fun applyRoundToDailyCounters(
        current: GamblingDailyCounters,
        record: GamblingRoundRecord
    ): GamblingDailyCounters {
        val base = normalizeCountersForDate(current, record.localDateIso)
        return base.copy(
            roundsPlayed = base.roundsPlayed + 1,
            netGoldDelta = if (record.currency == GamblingStakeCurrency.RPG_GOLD) {
                base.netGoldDelta + record.netDeltaAmount
            } else base.netGoldDelta,
            netMinutesDelta = if (record.currency == GamblingStakeCurrency.BUM_TIME_MINUTES) {
                base.netMinutesDelta + record.netDeltaAmount
            } else base.netMinutesDelta,
            lastRoundEpochMs = record.epochMs
        )
    }

    fun playCoinFlip(
        choice: CoinFlipChoice,
        wager: Int,
        currency: GamblingStakeCurrency,
        requestId: String,
        seed: Long,
        nowEpochMs: Long,
        localDateIso: String,
        isSyntheticDev: Boolean = false
    ): GamblingRoundRecord {
        val landed = if (Random(seed).nextBoolean()) CoinFlipChoice.HEADS else CoinFlipChoice.TAILS
        val won = landed == choice
        val grossPayout = if (won) {
            ((wager.toLong() * GamblingModeCatalog.COIN_FLIP_PAYOUT_NUM) /
                GamblingModeCatalog.COIN_FLIP_PAYOUT_DEN).toInt()
        } else 0
        val outcome = if (won) GamblingOutcome.WIN else GamblingOutcome.LOSS
        return GamblingRoundRecord(
            requestId = requestId,
            epochMs = nowEpochMs,
            localDateIso = localDateIso,
            mode = GamblingMode.COIN_FLIP,
            currency = currency,
            wagerAmount = wager,
            grossPayoutAmount = grossPayout,
            netDeltaAmount = grossPayout - wager,
            outcome = outcome,
            summaryText = "Coin landed ${landed.name} (picked ${choice.name})",
            isSyntheticDev = isSyntheticDev
        )
    }

    fun playDiceOverUnder(
        choice: DiceOverUnderChoice,
        wager: Int,
        currency: GamblingStakeCurrency,
        requestId: String,
        seed: Long,
        nowEpochMs: Long,
        localDateIso: String,
        houseEdgeRatio: Double = 0.03,
        isSyntheticDev: Boolean = false
    ): Result<GamblingRoundRecord> {
        if (choice.target !in GamblingModeCatalog.DICE_MIN_TARGET..GamblingModeCatalog.DICE_MAX_TARGET) {
            return Result.failure(
                IllegalArgumentException(
                    "Dice target ${choice.target} must be within ${GamblingModeCatalog.DICE_MIN_TARGET}..${GamblingModeCatalog.DICE_MAX_TARGET}."
                )
            )
        }
        val edge = houseEdgeRatio.coerceIn(0.0, 0.05)
        val roll = Random(seed).nextInt(1, 101)
        val winCount = if (choice.isOver) 100 - choice.target else choice.target - 1
        val won = if (choice.isOver) roll > choice.target else roll < choice.target
        val grossPayout = if (won) {
            floor(wager.toDouble() * (100.0 * (1.0 - edge)) / winCount.toDouble()).toInt().coerceAtLeast(0)
        } else 0
        val dir = if (choice.isOver) "OVER" else "UNDER"
        return Result.success(
            GamblingRoundRecord(
                requestId = requestId,
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                mode = GamblingMode.DICE_OVER_UNDER,
                currency = currency,
                wagerAmount = wager,
                grossPayoutAmount = grossPayout,
                netDeltaAmount = grossPayout - wager,
                outcome = if (won) GamblingOutcome.WIN else GamblingOutcome.LOSS,
                summaryText = "Rolled $roll ($dir ${choice.target}, winCount=$winCount/100)",
                isSyntheticDev = isSyntheticDev
            )
        )
    }

    fun playHighLowCard(
        guess: HighLowChoice,
        wager: Int,
        currency: GamblingStakeCurrency,
        requestId: String,
        seed: Long,
        nowEpochMs: Long,
        localDateIso: String,
        houseEdgeRatio: Double = 0.03,
        isSyntheticDev: Boolean = false
    ): GamblingRoundRecord {
        val edge = houseEdgeRatio.coerceIn(0.0, 0.05)
        val deck = shuffledStandardDeck(seed)
        val first = deck[0]
        val second = deck[1]
        val winCount = when (guess) {
            HighLowChoice.HIGHER -> (14 - first.rank) * 4
            HighLowChoice.LOWER -> (first.rank - 2) * 4
        }

        // Single-call fairness guard: impossible directional guess refunds cleanly as PUSH.
        if (winCount == 0) {
            return GamblingRoundRecord(
                requestId = requestId,
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                mode = GamblingMode.HIGH_LOW_CARD,
                currency = currency,
                wagerAmount = wager,
                grossPayoutAmount = wager,
                netDeltaAmount = 0,
                outcome = GamblingOutcome.PUSH,
                summaryText = "First card ${first.shortLabel()} leaves no ${guess.name} card — push refund",
                isSyntheticDev = isSyntheticDev
            )
        }

        val outcome = when {
            second.rank == first.rank -> GamblingOutcome.PUSH
            guess == HighLowChoice.HIGHER && second.rank > first.rank -> GamblingOutcome.WIN
            guess == HighLowChoice.LOWER && second.rank < first.rank -> GamblingOutcome.WIN
            else -> GamblingOutcome.LOSS
        }
        val grossPayout = when (outcome) {
            GamblingOutcome.PUSH -> wager
            GamblingOutcome.WIN -> floor(wager.toDouble() * (48.0 * (1.0 - edge)) / winCount.toDouble()).toInt().coerceAtLeast(0)
            GamblingOutcome.LOSS -> 0
        }
        return GamblingRoundRecord(
            requestId = requestId,
            epochMs = nowEpochMs,
            localDateIso = localDateIso,
            mode = GamblingMode.HIGH_LOW_CARD,
            currency = currency,
            wagerAmount = wager,
            grossPayoutAmount = grossPayout,
            netDeltaAmount = grossPayout - wager,
            outcome = outcome,
            summaryText = "${first.shortLabel()} -> ${second.shortLabel()} (guess ${guess.name})",
            isSyntheticDev = isSyntheticDev
        )
    }

    fun playLootWheel(
        wager: Int,
        currency: GamblingStakeCurrency,
        requestId: String,
        seed: Long,
        nowEpochMs: Long,
        localDateIso: String,
        sectors: List<LootWheelSector> = GamblingModeCatalog.lootWheelSectors,
        isSyntheticDev: Boolean = false
    ): GamblingRoundRecord {
        val totalWeight = sectors.sumOf { it.weight }.coerceAtLeast(1)
        val ticket = Random(seed).nextInt(0, totalWeight)
        var cursor = 0
        var chosen = sectors.last()
        for (sector in sectors) {
            cursor += sector.weight
            if (ticket < cursor) {
                chosen = sector
                break
            }
        }
        val grossPayout = ((wager.toLong() * chosen.multiplierNumerator.toLong()) /
            chosen.multiplierDenominator.coerceAtLeast(1).toLong()).toInt()
        val outcome = when {
            grossPayout > wager -> GamblingOutcome.WIN
            grossPayout == wager -> GamblingOutcome.PUSH
            else -> GamblingOutcome.LOSS
        }
        return GamblingRoundRecord(
            requestId = requestId,
            epochMs = nowEpochMs,
            localDateIso = localDateIso,
            mode = GamblingMode.LOOT_WHEEL,
            currency = currency,
            wagerAmount = wager,
            grossPayoutAmount = grossPayout,
            netDeltaAmount = grossPayout - wager,
            outcome = outcome,
            summaryText = "Wheel stopped on ${chosen.label} (${chosen.multiplierDouble}x)",
            isSyntheticDev = isSyntheticDev
        )
    }

    fun evaluateBlackjackHand(cards: List<PlayingCard>): BlackjackHandValue {
        var total = 0
        var aces = 0
        for (card in cards) {
            when {
                card.rank >= 14 -> {
                    total += 11
                    aces += 1
                }
                card.rank >= 10 -> total += 10
                else -> total += card.rank
            }
        }
        var softAces = aces
        while (total > 21 && softAces > 0) {
            total -= 10
            softAces -= 1
        }
        val isNatural = cards.size == 2 && total == 21
        return BlackjackHandValue(
            value = total,
            isSoft = softAces > 0,
            isBust = total > 21,
            isNaturalBlackjack = isNatural
        )
    }

    sealed interface BlackjackStepResult {
        data class Active(val hand: BlackjackHandState) : BlackjackStepResult
        data class Finished(val record: GamblingRoundRecord) : BlackjackStepResult
    }

    fun dealBlackjack(
        wager: Int,
        currency: GamblingStakeCurrency,
        requestId: String,
        seed: Long,
        nowEpochMs: Long,
        localDateIso: String,
        isSyntheticDev: Boolean = false
    ): BlackjackStepResult {
        val deck = shuffledStandardDeck(seed)
        val player = listOf(deck[0], deck[2])
        val dealer = listOf(deck[1], deck[3])
        val hand = BlackjackHandState(
            requestId = requestId,
            startedAtEpochMs = nowEpochMs,
            localDateIso = localDateIso,
            currency = currency,
            wagerAmount = wager,
            deck = deck,
            nextDeckIndex = 4,
            playerCards = player,
            dealerCards = dealer,
            isSyntheticDev = isSyntheticDev
        )
        val playerEval = evaluateBlackjackHand(player)
        val dealerEval = evaluateBlackjackHand(dealer)
        return when {
            playerEval.isNaturalBlackjack && dealerEval.isNaturalBlackjack ->
                BlackjackStepResult.Finished(
                    buildBlackjackRecord(
                        hand = hand,
                        grossPayout = wager,
                        outcome = GamblingOutcome.PUSH,
                        nowEpochMs = nowEpochMs,
                        detail = "Both hit natural 21 — push"
                    )
                )
            playerEval.isNaturalBlackjack -> {
                val payout = wager + ((wager.toLong() * 3L) / 2L).toInt()
                BlackjackStepResult.Finished(
                    buildBlackjackRecord(
                        hand = hand,
                        grossPayout = payout,
                        outcome = GamblingOutcome.WIN,
                        nowEpochMs = nowEpochMs,
                        detail = "Natural Blackjack (3:2)"
                    )
                )
            }
            dealerEval.isNaturalBlackjack ->
                BlackjackStepResult.Finished(
                    buildBlackjackRecord(
                        hand = hand,
                        grossPayout = 0,
                        outcome = GamblingOutcome.LOSS,
                        nowEpochMs = nowEpochMs,
                        detail = "Dealer natural 21"
                    )
                )
            else -> BlackjackStepResult.Active(hand)
        }
    }

    fun actBlackjack(
        hand: BlackjackHandState,
        action: BlackjackAction,
        nowEpochMs: Long
    ): BlackjackStepResult {
        return when (action) {
            BlackjackAction.HIT -> {
                val card = hand.deck.getOrNull(hand.nextDeckIndex)
                    ?: return BlackjackStepResult.Finished(
                        buildBlackjackRecord(hand, hand.wagerAmount, GamblingOutcome.PUSH, nowEpochMs, "Deck exhausted — push")
                    )
                val updatedPlayer = hand.playerCards + card
                val updatedHand = hand.copy(
                    playerCards = updatedPlayer,
                    nextDeckIndex = hand.nextDeckIndex + 1
                )
                val eval = evaluateBlackjackHand(updatedPlayer)
                if (eval.isBust) {
                    BlackjackStepResult.Finished(
                        buildBlackjackRecord(
                            hand = updatedHand,
                            grossPayout = 0,
                            outcome = GamblingOutcome.LOSS,
                            nowEpochMs = nowEpochMs,
                            detail = "Player bust (${eval.value})"
                        )
                    )
                } else {
                    BlackjackStepResult.Active(updatedHand)
                }
            }

            BlackjackAction.STAND -> {
                val dealerCards = hand.dealerCards.toMutableList()
                var idx = hand.nextDeckIndex
                // Classic rule: dealer hits while < 17 and stands on ALL 17s (including soft 17).
                while (evaluateBlackjackHand(dealerCards).value < 17 && idx < hand.deck.size) {
                    dealerCards += hand.deck[idx]
                    idx += 1
                }
                val finalHand = hand.copy(dealerCards = dealerCards, nextDeckIndex = idx)
                val pVal = evaluateBlackjackHand(finalHand.playerCards).value
                val dEval = evaluateBlackjackHand(dealerCards)
                val (outcome, payout, detail) = when {
                    dEval.isBust -> Triple(GamblingOutcome.WIN, hand.wagerAmount * 2, "Dealer bust (${dEval.value}) vs $pVal")
                    pVal > dEval.value -> Triple(GamblingOutcome.WIN, hand.wagerAmount * 2, "Player $pVal beats Dealer ${dEval.value}")
                    pVal == dEval.value -> Triple(GamblingOutcome.PUSH, hand.wagerAmount, "Push at $pVal")
                    else -> Triple(GamblingOutcome.LOSS, 0, "Dealer ${dEval.value} beats Player $pVal")
                }
                BlackjackStepResult.Finished(
                    buildBlackjackRecord(finalHand, payout, outcome, nowEpochMs, detail)
                )
            }
        }
    }

    fun shuffledStandardDeck(seed: Long): List<PlayingCard> {
        val deck = mutableListOf<PlayingCard>()
        for (suit in CardSuit.entries) {
            for (rank in 2..14) {
                deck += PlayingCard(rank = rank, suit = suit)
            }
        }
        deck.shuffle(Random(seed))
        return deck
    }

    private fun buildBlackjackRecord(
        hand: BlackjackHandState,
        grossPayout: Int,
        outcome: GamblingOutcome,
        nowEpochMs: Long,
        detail: String
    ): GamblingRoundRecord = GamblingRoundRecord(
        requestId = hand.requestId,
        epochMs = nowEpochMs,
        localDateIso = hand.localDateIso,
        mode = GamblingMode.BLACKJACK,
        currency = hand.currency,
        wagerAmount = hand.wagerAmount,
        grossPayoutAmount = grossPayout,
        netDeltaAmount = grossPayout - hand.wagerAmount,
        outcome = outcome,
        summaryText = "$detail [${hand.playerCards.joinToString(",") { it.shortLabel() }} vs ${hand.dealerCards.joinToString(",") { it.shortLabel() }}]",
        isSyntheticDev = hand.isSyntheticDev
    )
}
