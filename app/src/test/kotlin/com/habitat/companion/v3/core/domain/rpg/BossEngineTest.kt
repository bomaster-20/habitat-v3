package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BossEngineTest {

    private val baseEpochMs = 1_766_660_400_000L

    @Test
    fun defaultCatalog_has52UniqueBossesAcross4ActsWith45mFinales() {
        val bosses = DefaultBossCatalog.defaultBosses
        assertEquals(52, bosses.size)
        assertEquals(52, bosses.map { it.bossId }.toSet().size)
        assertEquals((1..52).toList(), bosses.map { it.weekIndex })
        assertEquals(listOf(1, 2, 3, 4), bosses.map { it.actIndex }.distinct())

        for (act in 1..4) {
            val actBosses = bosses.filter { it.actIndex == act }
            assertEquals(13, actBosses.size)
            val finale = actBosses.last()
            assertEquals(act * 13, finale.weekIndex)
            assertEquals(BossTier.ACT_FINALE_BOSS, finale.baseTier)
            assertEquals(45, finale.baseTimeBankRewardMinutes)
            actBosses.dropLast(1).forEach { weekly ->
                assertEquals(BossTier.WEEKLY_BOSS, weekly.baseTier)
                assertTrue(weekly.baseTimeBankRewardMinutes in 20..35)
            }
        }

        bosses.forEach { boss ->
            assertTrue("blank name for ${boss.bossId}", boss.name.isNotBlank())
            assertTrue("blank title for ${boss.bossId}", boss.title.isNotBlank())
            assertTrue("blank lore for ${boss.bossId}", boss.lore.isNotBlank())
            assertFalse("placeholder in ${boss.bossId}", boss.name.contains("TODO", ignoreCase = true))
            assertTrue(boss.baseMaxHp > 0)
            assertTrue(boss.baseXpReward > 0)
            assertTrue(boss.baseGoldReward > 0)
        }

        val weeklies = bosses.filter { it.baseTier == BossTier.WEEKLY_BOSS }
        for (i in 1 until weeklies.size) {
            assertTrue("HP should scale smoothly", weeklies[i].baseMaxHp > weeklies[i - 1].baseMaxHp)
            assertTrue("XP should scale monotonically", weeklies[i].baseXpReward >= weeklies[i - 1].baseXpReward)
            assertTrue("Gold should scale monotonically", weeklies[i].baseGoldReward >= weeklies[i - 1].baseGoldReward)
        }
    }

    @Test
    fun applyDamage_isIdempotent_floorsAtZero_andDefeatsExactlyOnce() {
        val firstBoss = BossEngine.initializeRoster(nowEpochMs = baseEpochMs)!!
        val seen = mutableSetOf<String>()

        val hit1 = BossEngine.applyDamage(firstBoss, seen, BossDamageSource.TASK_COMPLETE, 120, "task:1", baseEpochMs)
        assertTrue(hit1 is BossDamageOutcome.Damaged)
        hit1 as BossDamageOutcome.Damaged
        assertEquals(firstBoss.effectiveMaxHp - 120, hit1.newHp)
        assertFalse(hit1.defeatedNow)
        seen += "task:1"

        // Duplicate reference skipped.
        val dup = BossEngine.applyDamage(hit1.state, seen, BossDamageSource.TASK_COMPLETE, 120, "task:1", baseEpochMs + 1000L)
        assertTrue(dup is BossDamageOutcome.SkippedDuplicate)

        // Overkill floors HP at 0 and sets defeatedNow == true once.
        val lethal = BossEngine.applyDamage(hit1.state, seen, BossDamageSource.GOAL_HIGH_LEVERAGE, 9999, "goal:1", baseEpochMs + 2000L)
        assertTrue(lethal is BossDamageOutcome.Damaged)
        lethal as BossDamageOutcome.Damaged
        assertEquals(0, lethal.newHp)
        assertEquals(hit1.newHp, lethal.appliedDamage)
        assertTrue(lethal.defeatedNow)
        assertEquals(BossStatus.DEFEATED, lethal.state.status)

        // Already defeated boss yields NoActiveBoss.
        val after = BossEngine.applyDamage(lethal.state, seen, BossDamageSource.TASK_COMPLETE, 20, "task:2", baseEpochMs + 3000L)
        assertTrue(after is BossDamageOutcome.NoActiveBoss)
    }

    @Test
    fun advanceAfterDefeat_andPrestigeCycleRollover() {
        val pack = BossStoryPack(
            packId = "mini",
            packTitle = "Mini",
            packAuthor = "Test",
            bosses = DefaultBossCatalog.defaultBosses.take(2)
        )
        val b1 = BossEngine.initializeRoster(pack, baseEpochMs)!!
        assertEquals(1, b1.definition.weekIndex)

        val b2 = BossEngine.advanceAfterDefeat(pack, b1.bossId, emptySet(), 0, baseEpochMs + 1000L)
        assertNotNull(b2)
        assertEquals(2, b2!!.definition.weekIndex)

        val done = BossEngine.advanceAfterDefeat(pack, b2.bossId, setOf(b1.bossId), 0, baseEpochMs + 2000L)
        assertNull(done)

        val (nextCycle, cycleBoss) = BossEngine.startNextPrestigeCycle(pack, 0, baseEpochMs + 3000L)
        assertEquals(1, nextCycle)
        assertNotNull(cycleBoss)
        assertTrue("Prestige HP should scale upward", cycleBoss!!.effectiveMaxHp > b1.effectiveMaxHp)
        assertEquals("boss:${b1.bossId}", BossEngine.bountyRpgReferenceId(b1.bossId, 0))
        assertEquals("boss:${b1.bossId}:c1", BossEngine.bountyRpgReferenceId(b1.bossId, 1))
        assertEquals("boss_timebank:${b1.bossId}", BossEngine.bountyTimeBankReferenceId(b1.bossId, 0))
        assertEquals("boss_timebank:${b1.bossId}:c1", BossEngine.bountyTimeBankReferenceId(b1.bossId, 1))
    }

    @Test
    fun promoteToMegaBoss_preservesHpRatio_capsTimeBankAt90m_andIsIdempotent() {
        val normalBoss = BossEngine.initializeRoster(nowEpochMs = baseEpochMs)!!
        // Drop to exactly 50% HP.
        val halfDmg = BossEngine.applyDamage(
            normalBoss,
            emptySet(),
            BossDamageSource.GOAL_HIGH_LEVERAGE,
            normalBoss.effectiveMaxHp / 2,
            "half",
            baseEpochMs
        ) as BossDamageOutcome.Damaged

        val promo1 = BossEngine.promoteToMegaBoss(halfDmg.state, "finals_2026")!!
        assertTrue(promo1.promotedNow)
        assertEquals(BossTier.MEGA_BOSS, promo1.state.effectiveTier)
        assertEquals((normalBoss.effectiveMaxHp * 1.5).toInt(), promo1.state.effectiveMaxHp)
        val ratioBefore = halfDmg.state.currentHp.toDouble() / halfDmg.state.effectiveMaxHp.toDouble()
        val ratioAfter = promo1.state.currentHp.toDouble() / promo1.state.effectiveMaxHp.toDouble()
        assertEquals(ratioBefore, ratioAfter, 0.01)
        assertTrue(promo1.state.effectiveXpReward > normalBoss.effectiveXpReward)
        assertTrue(promo1.state.effectiveGoldReward > normalBoss.effectiveGoldReward)
        assertEquals(30, promo1.state.effectiveTimeBankRewardMinutes)

        // Same window key never double-promotes.
        val promoRepeat = BossEngine.promoteToMegaBoss(promo1.state, "finals_2026")!!
        assertFalse(promoRepeat.promotedNow)
        assertEquals(promo1.state.effectiveMaxHp, promoRepeat.state.effectiveMaxHp)

        // Different window key on an already-promoted boss also does not stack.
        val promoOther = BossEngine.promoteToMegaBoss(promo1.state, "midterms_2027")!!
        assertFalse(promoOther.promotedNow)

        // Cap bounty at 90m even for custom boss with base 80m * 1.5 = 120m.
        val bigBoss = BossEngine.activateBoss(
            DefaultBossCatalog.defaultBosses.first().copy(baseTimeBankRewardMinutes = 80),
            baseEpochMs
        )
        val bigPromo = BossEngine.promoteToMegaBoss(bigBoss, "exam_cap")!!
        assertEquals(90, bigPromo.state.effectiveTimeBankRewardMinutes)
    }

    @Test
    fun missedHabitRetaliation_capsAt25PerDay_andRunsOncePerDay() {
        val zero = BossEngine.evaluateMissedHabitRetaliation(0, null, "2026-12-25")
        assertTrue(zero is BossRetaliationOutcome.SkippedZeroMissed)

        val three = BossEngine.evaluateMissedHabitRetaliation(3, null, "2026-12-25") as BossRetaliationOutcome.Applied
        assertEquals(15, three.hpDamage)
        assertEquals(3, three.missedCount)

        val capped = BossEngine.evaluateMissedHabitRetaliation(9, null, "2026-12-25") as BossRetaliationOutcome.Applied
        assertEquals(25, capped.hpDamage)

        val duplicateDay = BossEngine.evaluateMissedHabitRetaliation(4, "2026-12-25", "2026-12-25")
        assertTrue(duplicateDay is BossRetaliationOutcome.SkippedAlreadyRetaliatedToday)

        val nextDay = BossEngine.evaluateMissedHabitRetaliation(2, "2026-12-25", "2026-12-26") as BossRetaliationOutcome.Applied
        assertEquals(10, nextDay.hpDamage)
    }
}
