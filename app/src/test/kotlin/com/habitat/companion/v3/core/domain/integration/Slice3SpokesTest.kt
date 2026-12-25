package com.habitat.companion.v3.core.domain.integration

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.model.IntegrationTier
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.integration.calendar.CalendarGateway
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxGateway
import com.habitat.companion.v3.integration.curbox.CurboxInstallation
import com.habitat.companion.v3.integration.curbox.CurboxStartResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.tasks.TasksGateway
import com.habitat.companion.v3.integration.tasks.TasksSyncResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Slice3SpokesTest {

    @Test
    fun integrationRegistry_hasFourSlice3SpokesAndThreeSlice4Spokes() {
        val slice3 = IntegrationRegistry.all.filter { it.tier == IntegrationTier.ACTIVE_SLICE_3 }.map { it.id }.toSet()
        val slice4 = IntegrationRegistry.all.filter { it.tier == IntegrationTier.ACTIVE_SLICE_4 }.map { it.id }.toSet()

        assertEquals(setOf(IntegrationId.CURBOX, IntegrationId.ANKI, IntegrationId.TASKS, IntegrationId.CALENDAR), slice3)
        assertEquals(setOf(IntegrationId.FITNESS_OPENGYM, IntegrationId.HEALTH_CONNECT, IntegrationId.FINANCE_ALERTS), slice4)
        assertTrue(IntegrationRegistry.all.all { it.isActive })
        assertTrue(IntegrationRegistry.descriptorFor(IntegrationId.ANKI).isReadOnly)
        assertTrue(IntegrationRegistry.descriptorFor(IntegrationId.CALENDAR).isReadOnly)
        assertTrue(IntegrationRegistry.descriptorFor(IntegrationId.CURBOX).isImmutableLock)
    }

    @Test
    fun curboxGateway_exposesZeroBypassPauseStopOrUnlockMethods() {
        val forbiddenTerms = listOf("stop", "pause", "skip", "cancel", "bypass", "unlock", "disable", "turnoff")
        val methods = CurboxGateway::class.java.methods.map { it.name.lowercase() }
        for (method in methods) {
            for (term in forbiddenTerms) {
                assertFalse("Forbidden method '$method' matched '$term'", method.contains(term))
            }
        }
    }

    @Test
    fun curboxFakeGateway_discoversAndStartsWithoutWeakening() = runTest {
        val fake = object : CurboxGateway {
            override fun discoverInstallations() = listOf(CurboxInstallation("neth.iecal.curbox", "Curbox"))
            override suspend fun fetchStatus(packageName: String) =
                CurboxSyncResult.ApprovalRequired(packageName, apiVersion = 7)
            override suspend fun startFocusSession(packageName: String, groupId: String, minutes: Int) =
                CurboxStartResult.Started(groupId, minutes)
        }
        assertEquals(1, fake.discoverInstallations().size)
        val status = fake.fetchStatus("neth.iecal.curbox") as CurboxSyncResult.ApprovalRequired
        assertEquals(7, status.apiVersion)
        val started = fake.startFocusSession("neth.iecal.curbox", "study_1", 25) as CurboxStartResult.Started
        assertEquals(25, started.minutes)
    }

    @Test
    fun ankiReviewDeltaCalculator_isIdempotentAndHandlesRolloverAndNegativeDrops() {
        // First sync establishes baseline without dealing historical damage
        val baseline = AnkiReviewDeltaCalculator.computeDelta(null, currentCumulativeReps = 1200L, todayEpochDay = 20450L, nowEpochMs = 1000L)
        assertEquals(0L, baseline.delta)
        assertEquals(0, AnkiReviewDeltaCalculator.bossDamageForDelta(baseline.delta))

        // Re-pulling exact same count = 0 delta
        val duplicate = AnkiReviewDeltaCalculator.computeDelta(baseline.updatedState, 1200L, 20450L, 2000L)
        assertEquals(0L, duplicate.delta)

        // Reviewing 25 new cards = +25 delta -> 15 HP boss damage
        val progress = AnkiReviewDeltaCalculator.computeDelta(duplicate.updatedState, 1225L, 20450L, 3000L)
        assertEquals(25L, progress.delta)
        assertEquals(25L, progress.updatedState.appliedDeltaToday)
        assertEquals(15, AnkiReviewDeltaCalculator.bossDamageForDelta(progress.delta))

        // Next day rollover resets appliedDeltaToday while preserving cumulative baseline
        val nextDay = AnkiReviewDeltaCalculator.computeDelta(progress.updatedState, 1235L, 20451L, 90_000_000L)
        assertEquals(10L, nextDay.delta)
        assertEquals(10L, nextDay.updatedState.appliedDeltaToday)

        // DB reset / drop never produces negative delta or negative damage
        val resetDrop = AnkiReviewDeltaCalculator.computeDelta(nextDay.updatedState, 50L, 20451L, 90_005_000L)
        assertEquals(0L, resetDrop.delta)
        assertEquals(0, AnkiReviewDeltaCalculator.bossDamageForDelta(resetDrop.delta))
        assertEquals(50L, resetDrop.updatedState.lastMetricCount)
    }

    @Test
    fun tasksDeltaCalculator_handlesIdempotencyAndDrops() {
        val baseline = TasksDeltaCalculator.computeDelta(null, 4L, 20450L, 1000L)
        assertEquals(0L, baseline.delta)

        val same = TasksDeltaCalculator.computeDelta(baseline.updatedState, 4L, 20450L, 2000L)
        assertEquals(0L, same.delta)

        val completedTwo = TasksDeltaCalculator.computeDelta(same.updatedState, 6L, 20450L, 3000L)
        assertEquals(2L, completedTwo.delta)
        assertEquals(20, TasksDeltaCalculator.bossDamageForDelta(completedTwo.delta))

        val dropped = TasksDeltaCalculator.computeDelta(completedTwo.updatedState, 1L, 20450L, 4000L)
        assertEquals(0L, dropped.delta)
    }

    @Test
    fun dynamicBossStartDateMath_handlesLateStartsAndSoftResetWithoutJan1Hardcoding() {
        val lateStartMs = 1_801_000_000_000L // Late January 2027 (arbitrary)
        val boss = BossState(
            id = "b_dyn",
            name = "Late Start Boss",
            weekStartEpochDay = lateStartMs / BossDamageEngine.MILLIS_PER_DAY,
            maxHp = 100,
            currentHp = 70,
            defeated = false,
            resetCount = 0,
            startDateEpochMs = lateStartMs
        )
        assertEquals(0L, BossDamageEngine.daysElapsedSinceStart(boss, lateStartMs - 10_000L))
        assertEquals(0L, BossDamageEngine.currentCycleWeekIndex(boss, lateStartMs + 2 * BossDamageEngine.MILLIS_PER_DAY))
        assertFalse(BossDamageEngine.shouldSuggestSoftReset(boss, lateStartMs + 6 * BossDamageEngine.MILLIS_PER_DAY))
        assertTrue(BossDamageEngine.shouldSuggestSoftReset(boss, lateStartMs + 7 * BossDamageEngine.MILLIS_PER_DAY))
        assertEquals(2L, BossDamageEngine.currentCycleWeekIndex(boss, lateStartMs + 14 * BossDamageEngine.MILLIS_PER_DAY))
    }

    @Test
    fun tasksAndCalendarFakeGateways_surfaceErrorAndEmptyStatesCleanly() = runTest {
        val deniedTasks = object : TasksGateway {
            override suspend fun pullReadOnlyTasks() = TasksSyncResult.PermissionDenied
        }
        val emptyCalendar = object : CalendarGateway {
            override suspend fun fetchTodayAgenda(startOfDayEpochMs: Long, endOfDayEpochMs: Long) =
                CalendarSyncResult.Success(emptyList())
        }
        assertEquals(TasksSyncResult.PermissionDenied, deniedTasks.pullReadOnlyTasks())
        assertTrue((emptyCalendar.fetchTodayAgenda(0L, 100L)).items.isEmpty())
    }
}
