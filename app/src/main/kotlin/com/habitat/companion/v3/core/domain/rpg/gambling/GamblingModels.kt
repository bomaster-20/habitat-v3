package com.habitat.companion.v3.core.domain.rpg.gambling

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin domain models for Wave 10G Isolated Virtual Gambling.
 *
 * Guarantees:
 * - Zero real money, zero Play Billing, zero ads, zero telemetry.
 * - `gamblingEnabled` strictly defaults to `false` (opt-in even when RPG is ON).
 * - Strict dual-currency isolation: `RPG_GOLD` when RPG is ON, `BUM_TIME_MINUTES` when OFF.
 * - Zero `android.*` imports, zero wall-clock calls, zero unseeded Random, zero org.json.
 */
@Serializable
enum class GamblingMode {
    COIN_FLIP,
    DICE_OVER_UNDER,
    HIGH_LOW_CARD,
    LOOT_WHEEL,
    BLACKJACK
}

@Serializable
enum class GamblingStakeCurrency {
    RPG_GOLD,
    BUM_TIME_MINUTES
}

@Serializable
enum class GamblingOutcome {
    WIN,
    LOSS,
    PUSH
}

@Serializable
enum class CoinFlipChoice {
    HEADS,
    TAILS
}

@Serializable
enum class HighLowChoice {
    HIGHER,
    LOWER
}

@Serializable
enum class BlackjackAction {
    HIT,
    STAND
}

@Serializable
enum class CardSuit {
    SPADES,
    HEARTS,
    DIAMONDS,
    CLUBS
}

@Serializable
data class PlayingCard(
    val rank: Int, // 2..14 (11=J, 12=Q, 13=K, 14=A)
    val suit: CardSuit
) {
    fun shortLabel(): String {
        val rankLabel = when (rank) {
            11 -> "J"
            12 -> "Q"
            13 -> "K"
            14 -> "A"
            else -> rank.toString()
        }
        val suitChar = when (suit) {
            CardSuit.SPADES -> "S"
            CardSuit.HEARTS -> "H"
            CardSuit.DIAMONDS -> "D"
            CardSuit.CLUBS -> "C"
        }
        return "$rankLabel$suitChar"
    }
}

@Serializable
data class LootWheelSector(
    val sectorId: String,
    val label: String,
    val weight: Int,
    val multiplierNumerator: Int,
    val multiplierDenominator: Int
) {
    val multiplierDouble: Double
        get() = multiplierNumerator.toDouble() / multiplierDenominator.coerceAtLeast(1).toDouble()
}

@Serializable
data class GamblingModeMetadata(
    val mode: GamblingMode,
    val displayName: String,
    val publishedOddsSummary: String,
    val theoreticalRtpRatio: Double,
    val minStakeGold: Int,
    val minStakeMinutes: Int
)

/**
 * Editable responsible-play configuration.
 * Opt-in is strictly OFF by default even when `RPG_ENGINE` is enabled.
 */
@Serializable
data class GamblingConfig(
    val gamblingEnabled: Boolean = false,
    val maxSingleWagerGold: Int = 50,
    val maxDailyNetLossGold: Int = 150,
    val maxSingleWagerMinutes: Int = 15,
    val maxDailyNetLossMinutes: Int = 30,
    val maxDailyRounds: Int = 10,
    val cooldownBetweenRoundsMs: Long = 3_000L,
    val houseEdgeRatio: Double = 0.03,
    val maxHistoryEntries: Int = 50,
    val maxSeenRequestIds: Int = 500
) {
    fun sanitized(): GamblingConfig = copy(
        maxSingleWagerGold = maxSingleWagerGold.coerceIn(1, 500),
        maxDailyNetLossGold = maxDailyNetLossGold.coerceIn(1, 2_000),
        maxSingleWagerMinutes = maxSingleWagerMinutes.coerceIn(1, 60),
        maxDailyNetLossMinutes = maxDailyNetLossMinutes.coerceIn(1, 120),
        maxDailyRounds = maxDailyRounds.coerceIn(1, 100),
        cooldownBetweenRoundsMs = cooldownBetweenRoundsMs.coerceIn(0L, 60_000L),
        houseEdgeRatio = houseEdgeRatio.coerceIn(0.0, 0.05),
        maxHistoryEntries = maxHistoryEntries.coerceIn(10, 200),
        maxSeenRequestIds = maxSeenRequestIds.coerceIn(50, 2_000)
    )
}

@Serializable
data class DiceOverUnderChoice(
    val target: Int,
    val isOver: Boolean
)

@Serializable
data class BlackjackHandValue(
    val value: Int,
    val isSoft: Boolean,
    val isBust: Boolean,
    val isNaturalBlackjack: Boolean
)

/**
 * Fully serializable active Blackjack hand so process death mid-hand never eats a wager.
 */
@Serializable
data class BlackjackHandState(
    val requestId: String,
    val startedAtEpochMs: Long,
    val localDateIso: String,
    val currency: GamblingStakeCurrency,
    val wagerAmount: Int,
    val deck: List<PlayingCard>,
    val nextDeckIndex: Int,
    val playerCards: List<PlayingCard>,
    val dealerCards: List<PlayingCard>,
    val isSyntheticDev: Boolean = false
)

@Serializable
data class GamblingRoundRecord(
    val requestId: String,
    val epochMs: Long,
    val localDateIso: String,
    val mode: GamblingMode,
    val currency: GamblingStakeCurrency,
    val wagerAmount: Int,
    val grossPayoutAmount: Int,
    val netDeltaAmount: Int,
    val outcome: GamblingOutcome,
    val summaryText: String,
    val isSyntheticDev: Boolean = false
)

@Serializable
data class GamblingDailyCounters(
    val localDateIso: String = "",
    val roundsPlayed: Int = 0,
    val netGoldDelta: Int = 0,
    val netMinutesDelta: Int = 0,
    val lastRoundEpochMs: Long? = null
)

/**
 * Read-only stats contract ready for Wave 10H Wrapped analytics.
 */
data class GamblingStatsSnapshot(
    val gamblingEnabled: Boolean,
    val activeCurrency: GamblingStakeCurrency,
    val pausedUntilEpochMs: Long?,
    val dailyCounters: GamblingDailyCounters,
    val lifetimeRounds: Int,
    val lifetimeWins: Int,
    val lifetimeLosses: Int,
    val lifetimePushes: Int,
    val lifetimeNetGoldDelta: Int,
    val lifetimeNetMinutesDelta: Int,
    val roundsByMode: Map<GamblingMode, Int>,
    val activeBlackjackHand: BlackjackHandState?,
    val recentHistory: List<GamblingRoundRecord>,
    val modesMetadata: List<GamblingModeMetadata>
)

sealed interface GamblingPlayResult {
    data class Settled(
        val record: GamblingRoundRecord,
        val newDailyCounters: GamblingDailyCounters
    ) : GamblingPlayResult

    data class BlackjackHandUpdated(
        val hand: BlackjackHandState
    ) : GamblingPlayResult

    data object Disabled : GamblingPlayResult
    data class PausedSelfExcluded(val untilEpochMs: Long) : GamblingPlayResult
    data class DuplicateRequest(val requestId: String) : GamblingPlayResult
    data class InvalidWager(val reason: String) : GamblingPlayResult
    data class InsufficientBalance(val available: Int, val required: Int) : GamblingPlayResult
    data class DailyLimitReached(val reason: String) : GamblingPlayResult
    data class CooldownActive(val remainingMs: Long) : GamblingPlayResult
    data object ActiveHandInProgress : GamblingPlayResult
    data object NoActiveHand : GamblingPlayResult
    data class SettlementRejected(val reason: String) : GamblingPlayResult
}
