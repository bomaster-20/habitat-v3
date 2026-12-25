package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryAndBoonCatalogTest {

    @Test
    fun pickThreeBoonChoices_isDeterministicAndUnique() {
        val c1 = StoryAndBoonCatalog.pickThreeBoonChoices(seed = 12_345L, ownedIds = emptySet())
        val c2 = StoryAndBoonCatalog.pickThreeBoonChoices(seed = 12_345L, ownedIds = emptySet())
        assertEquals(3, c1.size)
        assertEquals(3, c1.map { it.id }.distinct().size)
        assertEquals(c1, c2)
    }

    @Test
    fun pickThreeBoonChoices_excludesOwnedAndHandlesPoolExhaustion() {
        val allIds = StoryAndBoonCatalog.boons.map { it.id }
        val almostAllOwned = allIds.dropLast(2).toSet()
        val remaining = StoryAndBoonCatalog.pickThreeBoonChoices(seed = 99L, ownedIds = almostAllOwned)
        assertEquals(2, remaining.size)
        assertTrue(remaining.none { it.id in almostAllOwned })

        val exhausted = StoryAndBoonCatalog.pickThreeBoonChoices(seed = 99L, ownedIds = allIds.toSet())
        assertTrue(exhausted.isEmpty())
    }

    @Test
    fun storyBeats_unlockMonotonicallyWithoutDuplicates() {
        val unlocked = mutableSetOf<String>()
        val firstBeacon = StoryAndBoonCatalog.nextStoryBeatToUnlock(unlocked, StoryUnlockTrigger.STORY_BEACON)
        assertEquals(1, firstBeacon?.chapterNumber)
        unlocked += firstBeacon!!.id

        val secondBeacon = StoryAndBoonCatalog.nextStoryBeatToUnlock(unlocked, StoryUnlockTrigger.STORY_BEACON)
        assertEquals(2, secondBeacon?.chapterNumber)
        unlocked += secondBeacon!!.id

        val firstBossBeat = StoryAndBoonCatalog.nextStoryBeatToUnlock(unlocked, StoryUnlockTrigger.BOSS_DEFEAT)
        assertEquals(StoryUnlockTrigger.BOSS_DEFEAT, firstBossBeat?.trigger)
        unlocked += firstBossBeat!!.id

        // Exhaust all story beats and confirm null
        unlocked += StoryAndBoonCatalog.storyBeats.map { it.id }
        assertNull(StoryAndBoonCatalog.nextStoryBeatToUnlock(unlocked, StoryUnlockTrigger.STORY_BEACON))
    }
}
