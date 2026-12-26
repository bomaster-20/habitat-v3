package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RpgCoreEngineTest {

    private val cfg = RpgRewardConfig()
    private val day1 = "2026-12-20"
    private val day2 = "2026-12-21"
    private val day3 = "2026-12-22"
    private val day5 = "2026-12-24"

    @Test
    fun levelingCurve_isStrictlyMonotonicAndScalesPools() {
        var prev = 0
        for (level in 1..50) {
            val req = cfg.xpForNextLevel(level)
            assertTrue("Expected xpForNextLevel($level)=$req > $prev", req > prev)
            assertTrue(cfg.maxHpForLevel(level + 1) > cfg.maxHpForLevel(level))
            assertTrue(cfg.maxManaForLevel(level + 1) > cfg.maxManaForLevel(level))
            prev = req
        }
        assertEquals(100, cfg.xpForNextLevel(1))
        assertEquals(160, cfg.xpForNextLevel(2))
        assertEquals(240, cfg.xpForNextLevel(3))
        assertEquals(100, cfg.maxHpForLevel(1))
        assertEquals(50, cfg.maxManaForLevel(1))
    }

    @Test
    fun singleLargeAward_jumpsMultipleLevelsAndBoundsRatio() {
        // Level 1->2: 100, 2->3: 160, 3->4: 240 => 500 XP reaches Level 4 exactly; +120 puts 120/340 into Lv4.
        val result = RpgCoreEngine.buildAwardEntry(
            existingEntries = emptyList(),
            config = cfg,
            entryId = "e1",
            epochMs = 1_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.BOSS_DEFEAT_REWARD,
            baseXp = 620,
            baseGold = 100,
            referenceId = "boss:1"
        ) as RpgAwardResult.Applied

        assertEquals(3, result.levelsGained)
        assertEquals(4, result.newSnapshot.level)
        assertEquals(620, result.newSnapshot.totalXp)
        assertEquals(120, result.newSnapshot.xpIntoCurrentLevel)
        assertEquals(340, result.newSnapshot.xpRequiredForNextLevel)
        assertTrue(result.newSnapshot.levelProgressRatio in 0.0..1.0)
        assertEquals(120.0 / 340.0, result.newSnapshot.levelProgressRatio, 1e-9)
        assertEquals(cfg.maxHpForLevel(4), result.newSnapshot.maxHp)
        assertEquals(cfg.maxHpForLevel(4), result.newSnapshot.currentHp)
        assertEquals(cfg.maxManaForLevel(4), result.newSnapshot.maxMana)
        assertEquals(cfg.maxManaForLevel(4), result.newSnapshot.currentMana)
    }

    @Test
    fun duplicateReferenceId_isSkippedWithoutDoubleAward() {
        val first = RpgCoreEngine.buildAwardEntry(
            existingEntries = emptyList(),
            config = cfg,
            entryId = "e1",
            epochMs = 1_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            baseXp = 20,
            baseGold = 10,
            referenceId = "task:abc"
        ) as RpgAwardResult.Applied

        val dupInEntries = RpgCoreEngine.buildAwardEntry(
            existingEntries = listOf(first.entry),
            config = cfg,
            entryId = "e2",
            epochMs = 2_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            baseXp = 20,
            baseGold = 10,
            referenceId = "task:abc"
        )
        assertTrue(dupInEntries is RpgAwardResult.SkippedDuplicate)

        val dupInSeenSet = RpgCoreEngine.buildAwardEntry(
            existingEntries = emptyList(),
            seenReferenceIds = setOf("task:abc"),
            config = cfg,
            entryId = "e3",
            epochMs = 3_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            baseXp = 20,
            baseGold = 10,
            referenceId = "task:abc"
        )
        assertTrue(dupInSeenSet is RpgAwardResult.SkippedDuplicate)
    }

    @Test
    fun penalties_clampGoldAtZeroAndHpSetsIsDowned() {
        val earned = RpgLedgerEntry(
            id = "e1",
            epochMs = 1_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            xpDelta = 20,
            goldDelta = 10,
            referenceId = "task:1"
        )
        val penalty = RpgCoreEngine.buildFrictionPenaltyEntry(
            existingEntries = listOf(earned),
            config = cfg.copy(allowNegativeGold = false),
            entryId = "p1",
            epochMs = 2_000L,
            localDateIso = day1,
            ruleId = "RAISE_CATEGORY_CAP",
            isEmergencyOverride = false,
            suggestedGoldPenalty = 25,
            hpPenalty = 150,
            referenceId = "pen:1"
        ) as RpgAwardResult.Applied

        assertEquals(0, penalty.newSnapshot.goldBalance)
        assertEquals(10, penalty.newSnapshot.lifetimeGoldEarned)
        assertEquals(10, penalty.newSnapshot.lifetimeGoldSpent)
        assertEquals(1, penalty.newSnapshot.lifetimePenaltiesCount)
        assertEquals(0, penalty.newSnapshot.currentHp)
        assertTrue(penalty.newSnapshot.isDowned)

        val allowedNeg = RpgCoreEngine.computeSnapshot(
            entries = listOf(earned, penalty.entry),
            config = cfg.copy(allowNegativeGold = true),
            localDateIso = day1
        )
        assertEquals(-15, allowedNeg.goldBalance)
        assertEquals(25, allowedNeg.lifetimeGoldSpent)
    }

    @Test
    fun streakCalculation_countsConsecutiveDaysAndResetsAfterGap() {
        val entries = listOf(
            RpgLedgerEntry("1", 1_000L, day1, RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "r1"),
            RpgLedgerEntry("2", 2_000L, day1, RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "r2"),
            RpgLedgerEntry("3", 86_400_000L, day2, RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "r3"),
            RpgLedgerEntry("4", 172_800_000L, day3, RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "r4")
        )
        val snapDay3 = RpgCoreEngine.computeSnapshot(entries, cfg, localDateIso = day3)
        assertEquals(3, snapDay3.activeStreakDays)
        assertEquals(3, snapDay3.longestStreakDays)

        val snapDay5 = RpgCoreEngine.computeSnapshot(entries, cfg, localDateIso = day5)
        assertEquals(0, snapDay5.activeStreakDays)
        assertEquals(3, snapDay5.longestStreakDays)

        val resumedDay5 = entries + RpgLedgerEntry(
            "5", 345_600_000L, day5, RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "r5"
        )
        val snapResumed = RpgCoreEngine.computeSnapshot(resumedDay5, cfg, localDateIso = day5)
        assertEquals(1, snapResumed.activeStreakDays)
        assertEquals(3, snapResumed.longestStreakDays)
    }

    @Test
    fun compaction_preservesExactSnapshotLifetimeTotalsAndStreakAcrossBoundary() {
        val entries = mutableListOf<RpgLedgerEntry>()
        for (i in 1..25) {
            val day = java.time.LocalDate.of(2026, 12, 1).plusDays((i - 1).toLong()).toString()
            entries += RpgLedgerEntry(
                id = "e$i",
                epochMs = i * 86_400_000L,
                localDateIso = day,
                type = if (i % 7 == 0) RpgLedgerEntryType.FRICTION_RULE_BREAK_PENALTY else RpgLedgerEntryType.TASK_COMPLETE_REWARD,
                xpDelta = if (i % 7 == 0) 0 else 25,
                goldDelta = if (i % 7 == 0) -15 else 12,
                hpDelta = if (i % 7 == 0) -10 else 0,
                referenceId = "ref:$i"
            )
        }
        val evalDate = "2026-12-25"
        val original = RpgCoreEngine.computeSnapshot(entries, cfg, evalDate)
        val compacted = RpgCoreEngine.compactEntriesIfNeeded(entries, cfg, evalDate, maxEntries = 10)
        assertEquals(10, compacted.size)
        assertEquals(RpgLedgerEntryType.RPG_RESET_SNAPSHOT, compacted.first().type)
        val after = RpgCoreEngine.computeSnapshot(compacted, cfg, evalDate)
        assertEquals(original, after)

        // Verify streak continuity when compacting an older prefix with a gap before tail resumes.
        val streakPrefix = listOf(
            RpgLedgerEntry("s1", 1_000L, "2026-12-10", RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "s1"),
            RpgLedgerEntry("s2", 2_000L, "2026-12-11", RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "s2"),
            RpgLedgerEntry("s3", 3_000L, "2026-12-12", RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "s3"),
            RpgLedgerEntry("s4", 4_000L, "2026-12-13", RpgLedgerEntryType.TASK_COMPLETE_REWARD, xpDelta = 20, referenceId = "s4")
        )
        val origStreak = RpgCoreEngine.computeSnapshot(streakPrefix, cfg, "2026-12-13")
        val compStreak = RpgCoreEngine.compactEntriesIfNeeded(streakPrefix, cfg, "2026-12-25", maxEntries = 2)
        val replayed = RpgCoreEngine.computeSnapshot(compStreak, cfg, "2026-12-13")
        assertEquals(origStreak.longestStreakDays, replayed.longestStreakDays)
        assertEquals(origStreak.totalXp, replayed.totalXp)
        assertEquals(4, replayed.activeStreakDays)
    }

    @Test
    fun buildGoldToBumExchange_enforcesThresholdAndBuildsDeterministicRef() {
        val snap29 = RpgCoreSnapshot.initial(cfg).copy(goldBalance = 29)
        val denied = RpgCoreEngine.buildGoldToBumExchange(snap29, cfg, "ex1", 1_000L, day1, "req1")
        assertTrue(denied is RpgGoldExchangeBuildResult.InsufficientGold)
        assertEquals(29, (denied as RpgGoldExchangeBuildResult.InsufficientGold).available)
        assertEquals(30, denied.required)

        val snap30 = RpgCoreSnapshot.initial(cfg).copy(goldBalance = 30)
        val ready = RpgCoreEngine.buildGoldToBumExchange(snap30, cfg, "ex2", 2_000L, day1, "req2")
        assertTrue(ready is RpgGoldExchangeBuildResult.Ready)
        val plan = (ready as RpgGoldExchangeBuildResult.Ready).plan
        assertEquals(30, plan.goldSpent)
        assertEquals(10, plan.bumMinutesCredited)
        assertEquals(-30, plan.debitEntry.goldDelta)
        assertEquals("rpg:gold_exchange:req2", plan.timeBankReferenceId)
        assertFalse(plan.debitEntry.isSyntheticDev)
    }

    @Test
    fun multipliers_applyDeterministicallyToRewardsAndPenalties() {
        val boosted = cfg.copy(xpMultiplier = 1.5, goldMultiplier = 2.0, penaltyMultiplier = 0.5)
        val award = RpgCoreEngine.buildAwardEntry(
            existingEntries = emptyList(),
            config = boosted,
            entryId = "m1",
            epochMs = 1_000L,
            localDateIso = day1,
            type = RpgLedgerEntryType.WORKOUT_SYNC_REWARD,
            baseXp = 40,
            baseGold = 20,
            referenceId = "w:1"
        ) as RpgAwardResult.Applied
        assertEquals(60, award.entry.xpDelta)
        assertEquals(40, award.entry.goldDelta)

        val pen = RpgCoreEngine.buildFrictionPenaltyEntry(
            existingEntries = listOf(award.entry),
            config = boosted,
            entryId = "m2",
            epochMs = 2_000L,
            localDateIso = day1,
            ruleId = "DISABLE_SPOKE",
            isEmergencyOverride = false,
            suggestedGoldPenalty = 25,
            hpPenalty = 10,
            referenceId = "p:1"
        ) as RpgAwardResult.Applied
        assertEquals(-13, pen.entry.goldDelta)
        assertEquals(-5, pen.entry.hpDelta)
    }
}
