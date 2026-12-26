package com.habitat.companion.v3.core.domain.rpg.gambling

/**
 * Transparent, immutable odds & payout catalog for the 5 fair virtual gambling modes.
 *
 * Every mode publishes exact mathematical odds and theoretical RTP (`0.95..0.99`) with
 * zero hidden rigging, zero near-miss biasing, and zero loss-chasing nudges.
 * Pure Kotlin — ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object GamblingModeCatalog {

    const val COIN_FLIP_PAYOUT_NUM = 195L
    const val COIN_FLIP_PAYOUT_DEN = 100L
    const val DICE_MIN_TARGET = 5
    const val DICE_MAX_TARGET = 95

    val lootWheelSectors: List<LootWheelSector> = listOf(
        LootWheelSector(
            sectorId = "wheel_empty",
            label = "Empty",
            weight = 22,
            multiplierNumerator = 0,
            multiplierDenominator = 2
        ),
        LootWheelSector(
            sectorId = "wheel_half",
            label = "Half Back",
            weight = 24,
            multiplierNumerator = 1,
            multiplierDenominator = 2
        ),
        LootWheelSector(
            sectorId = "wheel_even",
            label = "Even",
            weight = 24,
            multiplierNumerator = 2,
            multiplierDenominator = 2
        ),
        LootWheelSector(
            sectorId = "wheel_boost",
            label = "Boost",
            weight = 16,
            multiplierNumerator = 3,
            multiplierDenominator = 2
        ),
        LootWheelSector(
            sectorId = "wheel_double",
            label = "Double",
            weight = 10,
            multiplierNumerator = 4,
            multiplierDenominator = 2
        ),
        LootWheelSector(
            sectorId = "wheel_jackpot",
            label = "Jackpot",
            weight = 4,
            multiplierNumerator = 8,
            multiplierDenominator = 2
        )
    )

    val modesMetadata: List<GamblingModeMetadata> = listOf(
        GamblingModeMetadata(
            mode = GamblingMode.COIN_FLIP,
            displayName = "Coin Flip",
            publishedOddsSummary = "50% win probability, 1.95x integer-floor payout",
            theoreticalRtpRatio = 0.975,
            minStakeGold = 2,
            minStakeMinutes = 2
        ),
        GamblingModeMetadata(
            mode = GamblingMode.DICE_OVER_UNDER,
            displayName = "Dice Over/Under",
            publishedOddsSummary = "Fair 1..100 roll; target 5..95; payout = (100 * (1 - edge)) / winCount",
            theoreticalRtpRatio = 0.970,
            minStakeGold = 1,
            minStakeMinutes = 1
        ),
        GamblingModeMetadata(
            mode = GamblingMode.HIGH_LOW_CARD,
            displayName = "High-Low Card",
            publishedOddsSummary = "Fair 52-card draw; exact tie pushes; payout = (48 * (1 - edge)) / winCount",
            theoreticalRtpRatio = 0.972,
            minStakeGold = 1,
            minStakeMinutes = 1
        ),
        GamblingModeMetadata(
            mode = GamblingMode.LOOT_WHEEL,
            displayName = "Loot Wheel",
            publishedOddsSummary = "100-weight wheel: 22% 0x, 24% 0.5x, 24% 1x, 16% 1.5x, 10% 2x, 4% 4x",
            theoreticalRtpRatio = 0.960,
            minStakeGold = 1,
            minStakeMinutes = 1
        ),
        GamblingModeMetadata(
            mode = GamblingMode.BLACKJACK,
            displayName = "Blackjack",
            publishedOddsSummary = "Classic 52-card hand; dealer stands on all 17s; natural 21 pays 3:2",
            theoreticalRtpRatio = 0.985,
            minStakeGold = 1,
            minStakeMinutes = 1
        )
    )

    fun metadataFor(mode: GamblingMode): GamblingModeMetadata =
        modesMetadata.first { it.mode == mode }

    fun wheelTheoreticalRtp(sectors: List<LootWheelSector> = lootWheelSectors): Double {
        val totalWeight = sectors.sumOf { it.weight }.coerceAtLeast(1)
        return sectors.sumOf { sector ->
            (sector.weight.toDouble() / totalWeight.toDouble()) * sector.multiplierDouble
        }
    }

    /**
     * Pure invariant validator verifying 5 unique modes, exact wheel weights summing to 100,
     * non-negative multipliers, and fair theoretical RTP in `[0.90, 0.99]`.
     */
    fun validateGamblingCatalog(
        metadata: List<GamblingModeMetadata> = modesMetadata,
        wheelSectors: List<LootWheelSector> = lootWheelSectors
    ): List<String> {
        val errors = mutableListOf<String>()

        if (metadata.size != GamblingMode.entries.size) {
            errors += "Expected ${GamblingMode.entries.size} gambling modes, found ${metadata.size}."
        }
        val modeIds = metadata.map { it.mode }
        if (modeIds.toSet().size != modeIds.size) {
            errors += "Duplicate GamblingMode entries in metadata catalog."
        }
        for (entry in metadata) {
            if (entry.theoreticalRtpRatio !in 0.90..0.99) {
                errors += "Mode ${entry.mode} RTP ${entry.theoreticalRtpRatio} outside fair bounds 0.90..0.99."
            }
            if (entry.minStakeGold <= 0 || entry.minStakeMinutes <= 0) {
                errors += "Mode ${entry.mode} must require positive minimum stakes."
            }
            if (entry.publishedOddsSummary.isBlank()) {
                errors += "Mode ${entry.mode} must publish non-blank odds summary."
            }
        }

        val sectorIds = wheelSectors.map { it.sectorId }
        if (sectorIds.toSet().size != sectorIds.size) {
            errors += "Duplicate loot wheel sector IDs."
        }
        val totalWeight = wheelSectors.sumOf { it.weight }
        if (totalWeight != 100) {
            errors += "Loot wheel weights must sum strictly to 100 (actual=$totalWeight)."
        }
        for (sector in wheelSectors) {
            if (sector.weight <= 0) {
                errors += "Wheel sector ${sector.sectorId} weight must be positive."
            }
            if (sector.multiplierNumerator < 0 || sector.multiplierDenominator <= 0) {
                errors += "Wheel sector ${sector.sectorId} has invalid payout ratio."
            }
        }
        val wheelRtp = wheelTheoreticalRtp(wheelSectors)
        if (wheelRtp !in 0.90..0.99) {
            errors += "Loot wheel exact RTP $wheelRtp outside fair bounds 0.90..0.99."
        }
        return errors
    }
}
