package com.habitat.companion.v3.core.domain.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiDeckTreeBuilderTest {

    @Test
    fun build_parsesNestedPathsWithImplicitParentsAndExactRollupsWithoutDoubleCount() {
        val raw = listOf(
            // Both parent ("IPKA::Year 2") and children have cards — subtree rollup must sum each row ONCE.
            AnkiRawDeckRow(1L, "IPKA::Year 2", dueNew = 2, dueLearn = 1, dueReview = 3, reviewedToday = 4),
            AnkiRawDeckRow(2L, "IPKA::Year 2::NEU205", dueNew = 10, dueLearn = 5, dueReview = 20, reviewedToday = 35),
            AnkiRawDeckRow(3L, "IPKA::Year 2::PAT210", dueNew = 4, dueLearn = 2, dueReview = 8, reviewedToday = 15),
            AnkiRawDeckRow(4L, "IPKA::Year 20::Other", dueNew = 7, dueLearn = 0, dueReview = 0, reviewedToday = 5),
            AnkiRawDeckRow(5L, "German::B1", dueNew = 12, dueLearn = 0, dueReview = 6, reviewedToday = 9)
        )

        val result = AnkiDeckTreeBuilder.build(
            rawRows = raw,
            config = AnkiTrackingConfig(
                trackedGroupPrefixes = setOf("IPKA::Year 2"),
                // Overlapping direct selection must NOT double-count NEU205!
                trackedDeckPaths = setOf("IPKA::Year 2::NEU205"),
                targetByPath = mapOf("IPKA::Year 2" to 100, "IPKA::Year 2::NEU205" to 50)
            )
        )

        assertEquals(2, result.rootNodes.size) // German, IPKA
        val ipka = result.rootNodes.first { it.segmentName == "IPKA" }
        assertNull(ipka.deckId) // implicit folder
        assertEquals(0, ipka.ownDueNew)
        assertEquals(2 + 10 + 4 + 7, ipka.subtreeDueNew)
        assertEquals(4 + 35 + 15 + 5, ipka.subtreeReviewedToday)

        val year2 = ipka.children.first { it.segmentName == "Year 2" }
        assertTrue(year2.isGroupTracked)
        assertTrue(year2.isEffectivelyTracked)
        assertEquals(2 + 10 + 4, year2.subtreeDueNew)
        assertEquals(4 + 35 + 15, year2.subtreeReviewedToday)

        val year20 = ipka.children.first { it.segmentName == "Year 20" }
        assertFalse(year20.isEffectivelyTracked)
        assertFalse(year20.children.single().isTrackedViaParentGroup)

        // Tracked totals must count IPKA::Year 2, NEU205, PAT210 ONCE each (3 rows, not 4!)
        assertEquals(3, result.trackedDeckCount)
        assertEquals(4 + 35 + 15, result.trackedReviewedToday)
        assertEquals(6 + 35 + 14, result.trackedDueRemaining)
        // Top-most tracked root target wins (100, not 100+50)
        assertEquals(100, result.effectiveStage1Target)
    }

    @Test
    fun build_defaultsAllDecksUnchecked() {
        val raw = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 5, dueLearn = 0, dueReview = 10, reviewedToday = 20)
        )
        val result = AnkiDeckTreeBuilder.build(rawRows = raw)
        assertEquals(0, result.trackedDeckCount)
        assertEquals(0, result.trackedReviewedToday)
        assertEquals(0, result.trackedDueRemaining)
        assertFalse(result.rootNodes.single().isEffectivelyTracked)
    }

    @Test
    fun isPathInGroup_autoCapturesNewDescendantAndRejectsPrefixCollision() {
        assertTrue(AnkiDeckTreeBuilder.isPathInGroup("IPKA::Year 2", "IPKA::Year 2"))
        assertTrue(AnkiDeckTreeBuilder.isPathInGroup("IPKA::Year 2::END207", "IPKA::Year 2"))
        assertFalse(AnkiDeckTreeBuilder.isPathInGroup("IPKA::Year 20::END207", "IPKA::Year 2"))
        assertFalse(AnkiDeckTreeBuilder.isPathInGroup("IPKA::Year 2 Extra", "IPKA::Year 2"))
    }

    @Test
    fun matchModuleCodes_hitsExactBoundariesAndRejectsSubstringFalsePositives() {
        val codes = setOf("NEU205", "PAT210")
        val raw = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205::Cranial Nerves", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 20),
            AnkiRawDeckRow(2L, "PAT210-Midterm", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 10),
            AnkiRawDeckRow(3L, "Archive::NEU2050::Old", dueNew = 10, dueLearn = 0, dueReview = 10, reviewedToday = 0)
        )

        val result = AnkiDeckTreeBuilder.build(rawRows = raw, activeModuleCodes = codes)
        assertEquals(
            setOf("IPKA::NEU205::Cranial Nerves", "PAT210-Midterm"),
            result.examMatchSummary.matchedDeckPaths
        )
        assertEquals(30, result.examMatchSummary.examReviewedToday)
        assertEquals(0, result.examMatchSummary.examDueRemaining)
        assertTrue(result.examMatchSummary.reviewShieldReady)
    }
}
