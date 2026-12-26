package com.habitat.companion.v3.core.ui.gambling

import com.habitat.companion.v3.core.design.components.StoppingCueKind
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import kotlin.math.roundToInt

data class GamblingGuardState(
    val isAccessible: Boolean,
    val isSelfExcluded: Boolean,
    val pauseRemainingMinutes: Long,
    val isDailyRoundsCapReached: Boolean,
    val isDailyLossCapReached: Boolean,
    val stoppingCueKind: StoppingCueKind?,
    val stoppingCueDetail: String?,
    val requiresExplicitConfirmSheet: Boolean,
    val fairnessBannerText: String,
    val disabledNeutralTitle: String,
    val disabledNeutralBody: String
)

/**
 * Pure-Kotlin Wave 12C ethical guard & formatting helper for opt-in virtual gambling.
 *
 * Guarantees:
 * - Blocked with zero upsells/nudges when `gamblingEnabled == false`.
 * - Explicit `applyMultipliers = false` fairness disclosure.
 * - Mandatory `HabitatSheetFrame` confirmation before wagering `BUM_TIME_MINUTES`.
 * - Fixed basis-point integer formatting for RTPs (`0.960` -> `"96.0%"`).
 * - ZERO `android.*` imports.
 */
object GamblingUiGuardMapper {

    const val FAIRNESS_BANNER_COPY =
        "Fair virtual odds • applyMultipliers = false (skills, relics, and synergies never boost payouts)."

    const val DISABLED_NEUTRAL_TITLE = "Virtual play is off"
    const val DISABLED_NEUTRAL_BODY =
        "This optional section is disabled. You can manage module preferences inside Hub Settings."

    fun resolveGuardState(
        snapshot: GamblingStatsSnapshot,
        config: GamblingConfig = GamblingConfig(),
        nowEpochMs: Long
    ): GamblingGuardState {
        val enabled = snapshot.gamblingEnabled
        val pauseUntil = snapshot.pausedUntilEpochMs
        val isPaused = enabled && pauseUntil != null && pauseUntil > nowEpochMs
        val pauseRemainingMinutes = if (isPaused && pauseUntil != null) {
            ((pauseUntil - nowEpochMs) + 59_999L) / 60_000L
        } else 0L

        val safeConfig = config.sanitized()
        val roundsCapReached = enabled && snapshot.dailyCounters.roundsPlayed >= safeConfig.maxDailyRounds
        val lossCapReached = enabled && when (snapshot.activeCurrency) {
            GamblingStakeCurrency.RPG_GOLD ->
                snapshot.dailyCounters.netGoldDelta <= -safeConfig.maxDailyNetLossGold
            GamblingStakeCurrency.BUM_TIME_MINUTES ->
                snapshot.dailyCounters.netMinutesDelta <= -safeConfig.maxDailyNetLossMinutes
        }

        val showStoppingCue = isPaused || roundsCapReached || lossCapReached
        val stoppingDetail = when {
            isPaused -> "Self-exclusion pause active (~$pauseRemainingMinutes min left). Pauses cannot be shortened."
            lossCapReached -> "Daily net-loss safety cap reached for ${currencyLabel(snapshot.activeCurrency)}."
            roundsCapReached -> "Daily round cap (${safeConfig.maxDailyRounds}) reached. Come back tomorrow."
            else -> null
        }

        return GamblingGuardState(
            isAccessible = enabled,
            isSelfExcluded = isPaused,
            pauseRemainingMinutes = pauseRemainingMinutes,
            isDailyRoundsCapReached = roundsCapReached,
            isDailyLossCapReached = lossCapReached,
            stoppingCueKind = if (showStoppingCue) StoppingCueKind.GAMBLING_DAILY_CAP_REACHED else null,
            stoppingCueDetail = stoppingDetail,
            requiresExplicitConfirmSheet = requiresConfirmSheet(snapshot.activeCurrency),
            fairnessBannerText = FAIRNESS_BANNER_COPY,
            disabledNeutralTitle = DISABLED_NEUTRAL_TITLE,
            disabledNeutralBody = DISABLED_NEUTRAL_BODY
        )
    }

    fun requiresConfirmSheet(currency: GamblingStakeCurrency): Boolean =
        currency == GamblingStakeCurrency.BUM_TIME_MINUTES

    fun currencyLabel(currency: GamblingStakeCurrency): String = when (currency) {
        GamblingStakeCurrency.RPG_GOLD -> "RPG Gold"
        GamblingStakeCurrency.BUM_TIME_MINUTES -> "Bum Time (min)"
    }

    fun maxSingleWager(currency: GamblingStakeCurrency, config: GamblingConfig): Int {
        val safe = config.sanitized()
        return when (currency) {
            GamblingStakeCurrency.RPG_GOLD -> safe.maxSingleWagerGold
            GamblingStakeCurrency.BUM_TIME_MINUTES -> safe.maxSingleWagerMinutes
        }
    }

    /**
     * Integer basis-point RTP formatter (`0.975 -> "97.5%"`, `0.960 -> "96.0%"`).
     */
    fun formatRtpPercent(theoreticalRtpRatio: Double): String {
        val tenthsOfPercent = (theoreticalRtpRatio.coerceIn(0.0, 1.0) * 1000.0).roundToInt()
        val whole = tenthsOfPercent / 10
        val tenth = tenthsOfPercent % 10
        return "$whole.$tenth%"
    }
}
