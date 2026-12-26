package com.habitat.companion.v3.core.ui.gambling

import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingModeCatalog
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.LootWheelSector
import kotlin.math.pow
import kotlin.random.Random

/**
 * Pure-Kotlin Wave 12E **outcome-first**, ethically constrained animation spec for all 5
 * fair-play virtual gambling modes (`COIN_FLIP`, `DICE_OVER_UNDER`, `HIGH_LOW_CARD`,
 * `LOOT_WHEEL`, `BLACKJACK`).
 *
 * Non-Negotiable Ethical Invariants:
 * - Animations ONLY visualize an ALREADY-SETTLED [GamblingRoundRecord].
 * - Uniform monotonic cubic-out deceleration (`1f - (1f - t).pow(3)`): zero overshoot,
 *   zero near-miss slow-down tease, zero reel nudging.
 * - Strict **zero LDW**: `payout > wager` = `WIN_POSITIVE`, `payout == wager` = `PUSH_NEUTRAL`,
 *   `payout < wager` = `LOSS_MATTE` (calm matte slate, zero celebration/bounce/confetti).
 * - Total duration strictly capped at `MAX_ROUND_ANIM_MS = 900L` (collapsed to `0L` under
 *   reduced motion).
 * - ZERO `android.*` imports, ZERO `Math.random()`, ZERO `Random.Default`, ZERO wall-clock calls.
 */
enum class GamblingPlaybackPhase {
    IDLE,
    RESOLVING,
    SETTLED
}

enum class GamblingFeedbackTone {
    WIN_POSITIVE,
    PUSH_NEUTRAL,
    LOSS_MATTE
}

data class LootWheelWedgeSpec(
    val index: Int,
    val sectorId: String,
    val label: String,
    val multiplierText: String,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
    val centerAngleDeg: Float,
    val isLossWedge: Boolean,
    val isPushWedge: Boolean
)

data class GamblingPlaybackState(
    val sequenceId: Int,
    val record: GamblingRoundRecord,
    val tone: GamblingFeedbackTone,
    val durationMs: Long,
    val announcementText: String
)

object GamblingAnimationSpec {

    const val MAX_ROUND_ANIM_MS: Long = 900L
    const val COIN_FLIP_DURATION_MS: Long = 720L
    const val DICE_ROLL_DURATION_MS: Long = 680L
    const val HIGH_LOW_DURATION_MS: Long = 620L
    const val LOOT_WHEEL_DURATION_MS: Long = 880L
    const val BLACKJACK_SETTLE_DURATION_MS: Long = 520L

    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L
    private const val FNV_PRIME: Long = 1099511628211L

    fun fnv1a64(input: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (i in input.indices) {
            hash = hash xor input[i].code.toLong()
            hash *= FNV_PRIME
        }
        return hash
    }

    /**
     * Strict anti-LDW tone classification based SOLELY on exact integer wager vs. payout.
     */
    fun classifyFeedbackTone(wagerAmount: Int, grossPayoutAmount: Int): GamblingFeedbackTone = when {
        grossPayoutAmount > wagerAmount -> GamblingFeedbackTone.WIN_POSITIVE
        grossPayoutAmount == wagerAmount -> GamblingFeedbackTone.PUSH_NEUTRAL
        else -> GamblingFeedbackTone.LOSS_MATTE
    }

    /**
     * Returns true strictly when playback should actively lock controls to prevent rapid re-betting.
     */
    fun areControlsLocked(phase: GamblingPlaybackPhase): Boolean =
        phase == GamblingPlaybackPhase.RESOLVING

    fun effectiveDurationMs(mode: GamblingMode, reducedMotion: Boolean): Long {
        if (reducedMotion) return 0L
        val raw = when (mode) {
            GamblingMode.COIN_FLIP -> COIN_FLIP_DURATION_MS
            GamblingMode.DICE_OVER_UNDER -> DICE_ROLL_DURATION_MS
            GamblingMode.HIGH_LOW_CARD -> HIGH_LOW_DURATION_MS
            GamblingMode.LOOT_WHEEL -> LOOT_WHEEL_DURATION_MS
            GamblingMode.BLACKJACK -> BLACKJACK_SETTLE_DURATION_MS
        }
        return raw.coerceIn(0L, MAX_ROUND_ANIM_MS)
    }

    /**
     * Strictly monotonic cubic-out deceleration curve in `[0f, 1f]`.
     * ZERO overshoot, ZERO near-miss bounce, ZERO late stall tease.
     */
    fun uniformSettleProgress(
        elapsedMs: Long,
        durationMs: Long,
        reducedMotion: Boolean = false
    ): Float {
        if (reducedMotion || durationMs <= 0L) return 1f
        val safeElapsed = elapsedMs.coerceIn(0L, durationMs)
        val t = safeElapsed.toFloat() / durationMs.toFloat()
        return (1f - (1f - t).pow(3)).coerceIn(0f, 1f)
    }

    fun buildPlaybackState(
        sequenceId: Int,
        record: GamblingRoundRecord,
        reducedMotion: Boolean
    ): GamblingPlaybackState {
        val tone = classifyFeedbackTone(record.wagerAmount, record.grossPayoutAmount)
        val currencyShort = when (record.currency) {
            GamblingStakeCurrency.RPG_GOLD -> "Gold"
            GamblingStakeCurrency.BUM_TIME_MINUTES -> "min"
        }
        val netPrefix = when {
            record.netDeltaAmount > 0 -> "+"
            else -> ""
        }
        val toneWord = when (tone) {
            GamblingFeedbackTone.WIN_POSITIVE -> "Won"
            GamblingFeedbackTone.PUSH_NEUTRAL -> "Push"
            GamblingFeedbackTone.LOSS_MATTE -> "Loss"
        }
        val announcement = "$toneWord. ${record.summaryText}. Wager ${record.wagerAmount} $currencyShort, payout ${record.grossPayoutAmount} $currencyShort, net $netPrefix${record.netDeltaAmount} $currencyShort."
        return GamblingPlaybackState(
            sequenceId = sequenceId,
            record = record,
            tone = tone,
            durationMs = effectiveDurationMs(record.mode, reducedMotion),
            announcementText = announcement
        )
    }

    // --- Coin Flip ---

    fun parseCoinLandedHeads(summaryText: String): Boolean =
        summaryText.contains("landed HEADS", ignoreCase = true)

    /**
     * Uniform spin angle (degrees) settling strictly flat on the already-decided face
     * (`even * 180` = HEADS, `odd * 180` = TAILS).
     */
    fun coinSpinAngleDeg(
        landedHeads: Boolean,
        settleProgress: Float,
        reducedMotion: Boolean = false
    ): Float {
        val target = if (landedHeads) 720f else 900f
        if (reducedMotion) return if (landedHeads) 0f else 180f
        val p = settleProgress.coerceIn(0f, 1f)
        return target * p
    }

    // --- Dice Over/Under ---

    private val DICE_ROLL_REGEX = Regex("""Rolled\s+(\d{1,3})""", RegexOption.IGNORE_CASE)

    fun parseDiceRoll(summaryText: String): Int? =
        DICE_ROLL_REGEX.find(summaryText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 100)

    /**
     * Uniform deterministic preview number that snaps strictly to [settledRoll] once
     * `settleProgress >= 0.999f` or reduced motion is active. Never hovers one away.
     */
    fun diceDisplayValue(
        settledRoll: Int,
        settleProgress: Float,
        seedKey: String,
        reducedMotion: Boolean = false
    ): Int {
        val target = settledRoll.coerceIn(1, 100)
        if (reducedMotion || settleProgress >= 0.999f) return target
        val step = (settleProgress.coerceIn(0f, 1f) * 8f).toInt()
        val rng = Random(fnv1a64("habitat_dice_v1|$seedKey|$step"))
        return rng.nextInt(1, 101)
    }

    // --- High-Low Card ---

    private val CARD_PAIR_REGEX = Regex("""([2-9AJQK]|10)([SHDC])\s*->\s*([2-9AJQK]|10)([SHDC])""")

    fun parseHighLowCards(summaryText: String): Pair<String, String>? {
        val match = CARD_PAIR_REGEX.find(summaryText) ?: return null
        val first = match.groupValues[1] + match.groupValues[2]
        val second = match.groupValues[3] + match.groupValues[4]
        return first to second
    }

    fun cardFlipAngleDeg(settleProgress: Float, reducedMotion: Boolean = false): Float {
        if (reducedMotion) return 180f
        return 180f * settleProgress.coerceIn(0f, 1f)
    }

    // --- Loot Wheel ---

    fun buildWheelWedges(
        sectors: List<LootWheelSector> = GamblingModeCatalog.lootWheelSectors
    ): List<LootWheelWedgeSpec> {
        val totalWeight = sectors.sumOf { it.weight }.coerceAtLeast(1).toFloat()
        var startDeg = -90f // start at 12 o'clock pointer
        return sectors.mapIndexed { index, sector ->
            val sweep = (sector.weight.toFloat() / totalWeight) * 360f
            val center = startDeg + sweep * 0.5f
            val num = sector.multiplierNumerator
            val den = sector.multiplierDenominator.coerceAtLeast(1)
            val multText = if (num % den == 0) {
                "${num / den}x"
            } else {
                val tenths = ((num * 10L) / den.toLong())
                "${tenths / 10L}.${tenths % 10L}x"
            }
            val spec = LootWheelWedgeSpec(
                index = index,
                sectorId = sector.sectorId,
                label = sector.label,
                multiplierText = multText,
                startAngleDeg = startDeg,
                sweepAngleDeg = sweep,
                centerAngleDeg = center,
                isLossWedge = num < den,
                isPushWedge = num == den
            )
            startDeg += sweep
            spec
        }
    }

    /**
     * Resolves the settled wheel wedge strictly by matching the already-settled `summaryText`.
     */
    fun findWheelWedgeIndex(
        summaryText: String,
        wedges: List<LootWheelWedgeSpec> = buildWheelWedges()
    ): Int {
        val matched = wedges.indexOfFirst { wedge ->
            summaryText.contains(wedge.label, ignoreCase = true)
        }
        return if (matched >= 0) matched else 0
    }

    /**
     * Computes wheel rotation (degrees) landing strictly at the **exact center** of the
     * already-settled wedge under `-90°` top pointer (zero edge tease / near-miss nudge).
     */
    fun wheelRotationDeg(
        settledWedgeIndex: Int,
        wedges: List<LootWheelWedgeSpec>,
        settleProgress: Float,
        fullSpins: Int = 3,
        reducedMotion: Boolean = false
    ): Float {
        if (wedges.isEmpty()) return 0f
        val wedge = wedges[settledWedgeIndex.coerceIn(0, wedges.lastIndex)]
        // Bring wedge.centerAngleDeg directly under -90° pointer
        val targetOffset = normalizeDegrees(-90f - wedge.centerAngleDeg)
        if (reducedMotion) return targetOffset
        val spinsDeg = fullSpins.coerceIn(1, 5) * 360f
        val p = settleProgress.coerceIn(0f, 1f)
        return (spinsDeg + targetOffset) * p
    }

    private fun normalizeDegrees(angle: Float): Float {
        var norm = angle % 360f
        if (norm < 0f) norm += 360f
        return norm
    }
}
