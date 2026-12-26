package com.habitat.companion.v3.core.domain.rpg.combat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PermadeathEngineTest {

    private val nowMs = 1_766_660_400_000L
    private val h48 = CombatConfig.DEFAULT_DOWNED_GRACE_WINDOW_MS

    @Test
    fun onHeroDowned_starts48hWindowOnce_andNeverResetsActiveDeadline() {
        val armed = PermadeathEngine.onHeroDowned(0, PermadeathSnapshot(), nowMs)
        assertEquals(DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW, armed.status)
        assertEquals(nowMs + h48, armed.deadlineEpochMs)
        assertEquals(3, armed.recoveryRequired)

        // Calling again 5 hours later must keep original deadline intact.
        val fiveHoursLater = nowMs + 5L * 3600L * 1000L
        val repeated = PermadeathEngine.onHeroDowned(0, armed, fiveHoursLater)
        assertEquals(armed.deadlineEpochMs, repeated.deadlineEpochMs)
        assertEquals(h48 - 5L * 3600L * 1000L, repeated.remainingMs)
    }

    @Test
    fun recoveryActions_reviveCleanlyAfterThreeUniqueActions() {
        var snap = PermadeathEngine.onHeroDowned(0, PermadeathSnapshot(), nowMs)
        val seen = mutableSetOf<String>()

        val r1 = PermadeathEngine.recordRecoveryAction(snap, "task:1", seen, maxHp = 120) as PermadeathCheckResult.NoActionNeeded
        assertEquals(1, r1.snapshot.recoveryProgress)
        snap = r1.snapshot
        seen += "task:1"

        // Duplicate ignored.
        val dup = PermadeathEngine.recordRecoveryAction(snap, "task:1", seen, maxHp = 120) as PermadeathCheckResult.NoActionNeeded
        assertEquals(1, dup.snapshot.recoveryProgress)

        val r2 = PermadeathEngine.recordRecoveryAction(snap, "task:2", seen, maxHp = 120) as PermadeathCheckResult.NoActionNeeded
        assertEquals(2, r2.snapshot.recoveryProgress)
        snap = r2.snapshot
        seen += "task:2"

        val revived = PermadeathEngine.recordRecoveryAction(snap, "task:3", seen, maxHp = 120) as PermadeathCheckResult.Revived
        assertEquals(DownedRecoveryStatus.HEALTHY, revived.snapshot.status)
        assertEquals(60, revived.hpToRestore) // 50% of 120
        assertEquals(1, revived.snapshot.totalRevivesCount)
        assertEquals(null, revived.snapshot.deadlineEpochMs)
    }

    @Test
    fun deadline_triggersOnlyAfter48h_andCapsGoldFeeAt100() {
        val armed = PermadeathEngine.onHeroDowned(0, PermadeathSnapshot(), nowMs)

        // Before 48h -> NoActionNeeded.
        val early = PermadeathEngine.evaluateDeadline(armed, goldBalance = 500, maxHp = 100, nowEpochMs = nowMs + h48 - 1_000L)
        assertTrue(early is PermadeathCheckResult.NoActionNeeded)

        // At 48h with 1000 Gold -> fee capped at 100 (25% would be 250).
        val capped = PermadeathEngine.evaluateDeadline(armed, goldBalance = 1_000, maxHp = 100, nowEpochMs = nowMs + h48)
        assertTrue(capped is PermadeathCheckResult.PermadeathTriggered)
        capped as PermadeathCheckResult.PermadeathTriggered
        assertEquals(100, capped.goldFeeApplied)
        assertEquals(50, capped.hpToRestore)
        assertTrue(capped.shouldResetDungeonFloor)
        assertEquals(DownedRecoveryStatus.PERMADEATH_APPLIED, capped.snapshot.status)
        assertEquals(1, capped.snapshot.totalPermadeathsCount)

        // Small Gold balance (80) -> exact 25% = 20.
        val small = PermadeathEngine.evaluateDeadline(armed, goldBalance = 80, maxHp = 100, nowEpochMs = nowMs + h48) as PermadeathCheckResult.PermadeathTriggered
        assertEquals(20, small.goldFeeApplied)

        // Zero Gold balance -> 0 fee.
        val zero = PermadeathEngine.evaluateDeadline(armed, goldBalance = 0, maxHp = 100, nowEpochMs = nowMs + h48) as PermadeathCheckResult.PermadeathTriggered
        assertEquals(0, zero.goldFeeApplied)
    }
}
