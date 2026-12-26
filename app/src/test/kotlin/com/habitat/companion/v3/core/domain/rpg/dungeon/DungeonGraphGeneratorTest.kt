package com.habitat.companion.v3.core.domain.rpg.dungeon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DungeonGraphGeneratorTest {

    @Test
    fun generate_isDeterministicForSameSeed_andVariesAcrossSeeds() {
        val seed = DungeonGraphGenerator.deriveFloorSeed(actIndex = 2, prestigeCycle = 1, salt = 42L)
        val first = DungeonGraphGenerator.generate(actIndex = 2, prestigeCycle = 1, seed = seed)
        val second = DungeonGraphGenerator.generate(actIndex = 2, prestigeCycle = 1, seed = seed)
        assertEquals(first, second)

        val altSeed = DungeonGraphGenerator.deriveFloorSeed(actIndex = 2, prestigeCycle = 1, salt = 99L)
        val different = DungeonGraphGenerator.generate(actIndex = 2, prestigeCycle = 1, seed = altSeed)
        assertNotEquals(first.nodes.map { it.rewardSeed }, different.nodes.map { it.rewardSeed })
    }

    @Test
    fun validateGraphInvariants_passesAcross50SeedsAndTierConfigurations() {
        val tierOptions = listOf(5, 7, 10)
        var checked = 0
        for (idx in 0 until 50) {
            val act = (idx % 4) + 1
            val cycle = (idx / 4) % 4
            val tiers = tierOptions[idx % tierOptions.size]
            val seed = DungeonGraphGenerator.deriveFloorSeed(act, cycle, salt = idx * 17L)
            val graph = DungeonGraphGenerator.generate(
                actIndex = act,
                prestigeCycle = cycle,
                seed = seed,
                config = DungeonConfig(floorTiers = tiers)
            )
            val violations = DungeonGraphGenerator.validateGraphInvariants(graph)
            assertTrue(
                "Seed #$idx (act=$act, cycle=$cycle, tiers=$tiers) had violations: $violations",
                violations.isEmpty()
            )
            checked++
        }
        assertEquals(50, checked)
    }

    @Test
    fun normalizedCoordinates_stayWithinBoundsAndOrderLanesMonotonically() {
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 12345L)
        val start = graph.nodeById(graph.startNodeId)!!
        val boss = graph.nodeById(graph.bossGateNodeId)!!
        assertEquals(0.5, start.normalizedX, 1e-6)
        assertEquals(0.0, start.normalizedY, 1e-6)
        assertEquals(0.5, boss.normalizedX, 1e-6)
        assertEquals(1.0, boss.normalizedY, 1e-6)

        for (tier in 0 until graph.floorTiers) {
            val tierNodes = graph.nodesAtTier(tier)
            tierNodes.forEach { n ->
                assertTrue("normalizedX out of range for ${n.nodeId}", n.normalizedX in 0.0..1.0)
                assertTrue("normalizedY out of range for ${n.nodeId}", n.normalizedY in 0.0..1.0)
            }
            for (i in 1 until tierNodes.size) {
                assertTrue(
                    "Lanes must remain ordered horizontally at tier $tier",
                    tierNodes[i].normalizedX > tierNodes[i - 1].normalizedX
                )
            }
        }
    }
}
