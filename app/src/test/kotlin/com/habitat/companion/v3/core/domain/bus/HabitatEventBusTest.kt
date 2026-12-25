package com.habitat.companion.v3.core.domain.bus

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatEventBusTest {

    @Test
    fun multipleSubscribersReceiveEventsInOrder() = runBlocking {
        val bus: HabitatEventBus = DefaultHabitatEventBus()
        val expected = listOf(
            HabitatEvent.TaskCreated(
                taskId = "t1",
                tag = "study",
                isFrog = true,
                isPr = false,
                timestampEpochMs = 100L
            ),
            HabitatEvent.TaskCompleted(
                taskId = "t1",
                damageDealt = 20,
                stepsAwarded = 1,
                timestampEpochMs = 200L
            ),
            HabitatEvent.BumTimeChanged(
                deltaMinutes = 15L,
                newBalanceMinutes = 45L,
                reason = "focus_bonus",
                timestampEpochMs = 300L
            )
        )

        val sub1 = async { bus.events.take(3).toList() }
        val sub2 = async { bus.events.take(3).toList() }

        // Ensure collectors are active before emitting on replay = 0 flow.
        kotlinx.coroutines.yield()

        expected.forEach { bus.emit(it) }

        assertEquals(expected, sub1.await())
        assertEquals(expected, sub2.await())
    }

    @Test
    fun ofTypeFiltersToRequestedEventSubtype() = runBlocking {
        val bus: HabitatEventBus = DefaultHabitatEventBus()
        val collected = async { bus.ofType<HabitatEvent.FinanceLedgerUpdated>().take(2).toList() }
        kotlinx.coroutines.yield()

        bus.emit(HabitatEvent.TaskDeleted("t9", 10L))
        bus.emit(
            HabitatEvent.FinanceLedgerUpdated(
                insertedCount = 2,
                netDeltaMinorUnits = -15000L,
                currencyCode = "EGP",
                timestampEpochMs = 20L
            )
        )
        bus.emit(HabitatEvent.IntegrationActivated("ANKI", 30L))
        bus.emit(
            HabitatEvent.FinanceLedgerUpdated(
                insertedCount = 1,
                netDeltaMinorUnits = 50000L,
                currencyCode = "EGP",
                timestampEpochMs = 40L
            )
        )

        val result = collected.await()
        assertEquals(2, result.size)
        assertEquals(-15000L, result[0].netDeltaMinorUnits)
        assertEquals(50000L, result[1].netDeltaMinorUnits)
        assertEquals(EventSource.FINANCE, result[0].source)
    }

    @Test
    fun lateSubscriberDoesNotReceiveStaleEvents() = runBlocking {
        val bus: HabitatEventBus = DefaultHabitatEventBus()
        bus.emit(HabitatEvent.BossDefeated("b1", "Warden", setOf("boss_obsidian_ember"), 100L))

        val lateResult = withTimeoutOrNull(80L) {
            bus.events.take(1).toList()
        }
        assertNull(lateResult)
    }

    @Test
    fun tryEmitWithinBufferAndOverflowDropsOldestSafely() = runBlocking {
        val capacity = 4
        val bus = DefaultHabitatEventBus(extraBufferCapacity = capacity)

        // With no active collector, MutableSharedFlow(DROP_OLDEST) never throws and tryEmit stays true.
        for (i in 0 until 20) {
            assertTrue(
                bus.tryEmit(
                    HabitatEvent.DungeonStepTaken(
                        runId = "r1",
                        nodeId = "n$i",
                        nodeTypeName = "TASK_ROOM",
                        timestampEpochMs = i.toLong()
                    )
                )
            )
        }

        val received = mutableListOf<HabitatEvent>()
        val job = launch {
            bus.events.collect { received.add(it) }
        }
        kotlinx.coroutines.yield()

        bus.tryEmit(HabitatEvent.LanSyncMerged("peer1", "Honor Pad", 999L))
        kotlinx.coroutines.yield()
        job.cancel()

        assertTrue(received.any { it is HabitatEvent.LanSyncMerged })
    }
}
