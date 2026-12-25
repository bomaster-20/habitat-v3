package com.habitat.companion.v3.core.domain.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiStagePayoutEngineTest {

    @Test
    fun evaluate_blocksPayoutWhenNoTrackedDecksOrZeroReviews() {
        val emptyTree = AnkiDeckTreeBuilder.build(emptyList())
        val noTracked = AnkiStagePayoutEngine.evaluate("2026-12-25", emptyTree)
        assertFalse(noTracked.stage1EligibleNow)
        assertFalse(noTracked.stage2EligibleNow)

        val zeroReviewedRows = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 0)
        )
        val trackedZero = AnkiDeckTreeBuilder.build(
            rawRows = zeroReviewedRows,
            config = AnkiTrackingConfig(trackedDeckPaths = setOf("IPKA::NEU205"))
        )
        val zeroEval = AnkiStagePayoutEngine.evaluate("2026-12-25", trackedZero)
        assertFalse(zeroEval.stage1EligibleNow)
        assertFalse(zeroEval.stage2EligibleNow)
    }

    @Test
    fun evaluate_smallBacklogFairnessClearsStage1AndStage2AtTotalCap25m() {
        val lightRows = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 0, dueLearn = 0, dueReview = 0, reviewedToday = 20)
        )
        val config = AnkiTrackingConfig(
            trackedDeckPaths = setOf("IPKA::NEU205"),
            defaultDailyTarget = 50
        )
        val tree = AnkiDeckTreeBuilder.build(lightRows, config)

        val eval = AnkiStagePayoutEngine.evaluate("2026-12-25", tree, config)
        assertEquals(20, eval.effectiveStage1Target)
        assertTrue(eval.stage1EligibleNow)
        assertTrue(eval.stage2EligibleNow)
        assertEquals(15, eval.stage1RewardMinutes)
        assertEquals(10, eval.stage2RewardMinutes)
        assertEquals(25, eval.totalCapMinutes)

        // Repeat same day after awarded -> strictly idempotent (false!)
        val repeat = AnkiStagePayoutEngine.evaluate(
            localDateIso = "2026-12-25",
            treeResult = tree,
            config = config,
            stage1AlreadyAwardedToday = true,
            stage2AlreadyAwardedToday = true
        )
        assertFalse(repeat.stage1EligibleNow)
        assertFalse(repeat.stage2EligibleNow)
    }

    @Test
    fun evaluate_blocksStage2UntilQueueClearedOrDoubleTargetWhenConfigured() {
        val rows = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 5, dueLearn = 0, dueReview = 10, reviewedToday = 50)
        )
        val strictCfg = AnkiTrackingConfig(
            trackedDeckPaths = setOf("IPKA::NEU205"),
            defaultDailyTarget = 50,
            requireClearRemainingForStage2 = true
        )
        val strictEval = AnkiStagePayoutEngine.evaluate(
            "2026-12-25",
            AnkiDeckTreeBuilder.build(rows, strictCfg),
            strictCfg
        )
        assertTrue(strictEval.stage1EligibleNow)
        assertFalse(strictEval.stage2EligibleNow)

        val doubleTargetCfg = strictCfg.copy(requireClearRemainingForStage2 = false)
        val notDoubleYet = AnkiStagePayoutEngine.evaluate(
            "2026-12-25",
            AnkiDeckTreeBuilder.build(rows, doubleTargetCfg),
            doubleTargetCfg
        )
        assertFalse(notDoubleYet.stage2EligibleNow)

        val doubleRows = listOf(
            AnkiRawDeckRow(1L, "IPKA::NEU205", dueNew = 5, dueLearn = 0, dueReview = 10, reviewedToday = 100)
        )
        val doubleCleared = AnkiStagePayoutEngine.evaluate(
            "2026-12-25",
            AnkiDeckTreeBuilder.build(doubleRows, doubleTargetCfg),
            doubleTargetCfg
        )
        assertTrue(doubleCleared.stage2EligibleNow)
    }

    @Test
    fun targetPresetsAndHistory_normalizeTargetsAndCapRolling90Days() {
        assertEquals(listOf(25, 50, 100, 150), AnkiTargetPreset.ALLOWED_TARGETS)
        assertEquals(25, AnkiTargetPreset.normalize(25))
        assertEquals(50, AnkiTargetPreset.normalize(42)) // invalid falls back to default 50
        assertEquals("anki:2026-12-25:s1", AnkiStagePayoutEngine.stageReferenceId("2026-12-25", 1))
        assertEquals("anki:2026-12-25:s2", AnkiStagePayoutEngine.stageReferenceId("2026-12-25", 2))

        val initial = (1..95).map { day ->
            val month = if (day <= 31) 1 else if (day <= 59) 2 else if (day <= 90) 3 else 4
            val dom = when (month) {
                1 -> day
                2 -> day - 31
                3 -> day - 59
                else -> day - 90
            }
            AnkiDailyHistoryEntry(
                localDateIso = "2026-%02d-%02d".format(month, dom),
                reviewedCount = day,
                trackedDueRemaining = 0,
                stage1Cleared = true,
                stage2Cleared = false
            )
        }
        val merged = AnkiStagePayoutEngine.upsertDailyHistory(
            existing = initial,
            entry = AnkiDailyHistoryEntry("2026-04-05", reviewedCount = 10, trackedDueRemaining = 0, stage1Cleared = false, stage2Cleared = true)
        )
        assertEquals(AnkiStagePayoutEngine.MAX_HISTORY_DAYS, merged.size)
        val last = merged.last()
        assertEquals("2026-04-05", last.localDateIso)
        assertEquals(95, last.reviewedCount) // monotonic max preserved
        assertTrue(last.stage1Cleared) // previous stage1Cleared preserved
        assertTrue(last.stage2Cleared)
    }
}
