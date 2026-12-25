package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DungeonMapGeneratorTest {

    @Test
    fun generate_isDeterministicForFixedSeed() {
        val g1 = DungeonMapGenerator.generate(seed = 42_007L, bossName = "Midterm Sentinel")
        val g2 = DungeonMapGenerator.generate(seed = 42_007L, bossName = "Midterm Sentinel")
        assertEquals(g1, g2)
        assertEquals(DungeonMapGenerator.LAYER_COUNT, g1.layerCount)
        assertEquals(1, g1.layerNodes(0).size)
        assertEquals(DungeonNodeType.START, g1.startNode().type)
        assertEquals(1, g1.layerNodes(5).size)
        assertEquals(DungeonNodeType.WEEKLY_BOSS, g1.bossNode().type)
        assertEquals("Midterm Sentinel", g1.bossNode().title)
    }

    @Test
    fun generate_producesDifferentLayoutsAcrossSeeds() {
        val g1 = DungeonMapGenerator.generate(seed = 101L)
        val g2 = DungeonMapGenerator.generate(seed = 909_091L)
        assertNotEquals(g1.edges, g2.edges)
    }

    @Test
    fun generate_zeroOrphansZeroDeadEndsAndAllPathsReachBoss() {
        val seeds = listOf(1L, 7L, 42L, 999L, 20261225L, -123456L, 8_888_888L)
        for (seed in seeds) {
            val graph = DungeonMapGenerator.generate(seed)
            val reachable = DungeonMapGenerator.reachableNodeIdsFromStart(graph)
            assertEquals("Seed $seed has unreachable node(s)", graph.nodes.size, reachable.size)
            assertTrue("Seed $seed has node(s) unable to reach boss", DungeonMapGenerator.allNodesCanReachBoss(graph))

            for (node in graph.nodes) {
                if (node.type != DungeonNodeType.START) {
                    assertTrue("Seed $seed node ${node.id} missing incoming edge", node.incomingCount >= 1)
                }
                if (node.type != DungeonNodeType.WEEKLY_BOSS) {
                    assertTrue("Seed $seed node ${node.id} missing outgoing edge", node.nextNodeIds.isNotEmpty())
                }
            }
            assertTrue(
                "Seed $seed should contain at least one STORY_BEACON",
                graph.nodes.any { it.type == DungeonNodeType.STORY_BEACON }
            )
            assertTrue(
                "Seed $seed should contain at least one LOOT_CACHE",
                graph.nodes.any { it.type == DungeonNodeType.LOOT_CACHE }
            )
        }
    }

    @Test
    fun stepValidator_blocksUnreachableNodesAndInsufficientSteps() {
        val (freshRun, graph) = DungeonMapGenerator.createFreshRun(
            runId = "r1",
            seed = 777L,
            weekIndex = 1,
            bossId = "b1",
            startedAtEpochMs = 1_767_000_000_000L
        )
        assertEquals(0, freshRun.availableSteps)
        val boss = graph.bossNode()
        assertFalse(DungeonMapGenerator.canMoveTo(freshRun, graph, boss.id))
        assertTrue(DungeonMapGenerator.advanceTo(freshRun, graph, boss.id).isFailure)

        // First move from START is free even with 0 steps.
        val firstChoice = graph.outgoingNodes(freshRun.currentNodeId).first()
        assertTrue(DungeonMapGenerator.canMoveTo(freshRun, graph, firstChoice.id))
        val move1 = DungeonMapGenerator.advanceTo(freshRun, graph, firstChoice.id).getOrThrow()
        assertEquals(0, move1.stepsSpent)
        assertEquals(firstChoice.id, move1.updatedRun.currentNodeId)

        // Subsequent move requires >= 1 real earned step.
        val secondChoice = graph.outgoingNodes(move1.updatedRun.currentNodeId).first()
        assertFalse(DungeonMapGenerator.canMoveTo(move1.updatedRun, graph, secondChoice.id))
        assertTrue(DungeonMapGenerator.advanceTo(move1.updatedRun, graph, secondChoice.id).isFailure)

        // With 1 earned step, moving forward succeeds and deducts 1 step.
        val withStep = move1.updatedRun.copy(availableSteps = 1)
        assertTrue(DungeonMapGenerator.canMoveTo(withStep, graph, secondChoice.id))
        val move2 = DungeonMapGenerator.advanceTo(withStep, graph, secondChoice.id).getOrThrow()
        assertEquals(1, move2.stepsSpent)
        assertEquals(0, move2.updatedRun.availableSteps)
    }
}
