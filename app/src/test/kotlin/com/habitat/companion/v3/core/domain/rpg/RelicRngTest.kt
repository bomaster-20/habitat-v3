package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelicRngTest {

    @Test
    fun sameSeed_producesIdenticalReward() {
        val a = RelicRng.roll(seed = 20261231L, unlockedAtEpochMs = 1_767_000_000_000L)
        val b = RelicRng.roll(seed = 20261231L, unlockedAtEpochMs = 1_767_000_000_000L)
        assertEquals(a, b)
        assertEquals(a.id, b.id)
        assertEquals(a.name, b.name)
        assertEquals(a.rarity, b.rarity)
    }

    @Test
    fun differentSeeds_produceVariedRaritiesAndRewards() {
        val rolls = (1L..120L).map { seed ->
            RelicRng.roll(seed = seed, unlockedAtEpochMs = 1_767_000_000_000L)
        }
        val distinctIds = rolls.map { it.id }.toSet()
        val distinctRarities = rolls.map { it.rarity }.toSet()
        assertTrue("Expected varied relic IDs", distinctIds.size > 10)
        assertTrue("Expected multiple rarities across 120 seeds", distinctRarities.size >= 3)
    }
}
