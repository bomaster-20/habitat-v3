package com.habitat.companion.v3.core.domain.rpg

import kotlin.random.Random

/**
 * Deterministic seeded RNG for Milestone Boss relic rewards (ADR-0007).
 * The same seed always produces the exact same RelicRarity and RelicReward.
 */
object RelicRng {

    private val commonNames = listOf(
        "Cedar Bookmark",
        "Copper Stylus",
        "Slate Token",
        "Linen Strap"
    )
    private val rareNames = listOf(
        "Cobalt Hourglass",
        "Brass Compass",
        "Chalk Seal",
        "Silver Metronome"
    )
    private val epicNames = listOf(
        "Obsidian Ledger",
        "Quartz Lantern",
        "Iron Signet",
        "Parchment Aegis"
    )
    private val goldenNames = listOf(
        "Amber Citadel Seal",
        "PaperMatte Sun Dial",
        "Ivory Archon Quill",
        "Gilded Sanctuary Key"
    )

    fun roll(seed: Long, unlockedAtEpochMs: Long): RelicReward {
        val rng = Random(seed)
        val bucket = rng.nextInt(100)
        val rarity = when {
            bucket < 45 -> RelicRarity.COMMON
            bucket < 75 -> RelicRarity.RARE
            bucket < 92 -> RelicRarity.EPIC
            else -> RelicRarity.GOLDEN
        }
        val pool = when (rarity) {
            RelicRarity.COMMON -> commonNames
            RelicRarity.RARE -> rareNames
            RelicRarity.EPIC -> epicNames
            RelicRarity.GOLDEN -> goldenNames
        }
        val name = pool[rng.nextInt(pool.size)]
        val slug = name.lowercase().replace(' ', '_')
        val suffix = rng.nextInt(1000, 9999)
        return RelicReward(
            id = "relic_${slug}_$suffix",
            name = name,
            rarity = rarity,
            seed = seed,
            unlockedAtEpochMs = unlockedAtEpochMs
        )
    }
}
