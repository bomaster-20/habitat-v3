package com.habitat.companion.v3.core.domain.rpg.dungeon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DungeonMovementEngineTest {

    private val nowMs = 1_766_660_400_000L

    @Test
    fun attemptMove_blocksInvalidTarget_insufficientMp_andPendingCombatEncounter() {
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 77L)
        val start = graph.nodeById(graph.startNodeId)!!
        val deepNode = graph.nodesAtTier(3).first()
        val firstStep = start.nextNodeIds.first()

        // Non-adjacent target rejected.
        val notAdj = DungeonMovementEngine.attemptMove(graph, start.nodeId, 5, null, deepNode.nodeId, nowMs)
        assertTrue(notAdj is DungeonMoveResult.InvalidTargetNotAdjacent)

        // Insufficient move points rejected.
        val noMp = DungeonMovementEngine.attemptMove(graph, start.nodeId, 0, null, firstStep, nowMs)
        assertTrue(noMp is DungeonMoveResult.InsufficientMovePoints)

        // Valid step onto tier-1 COMBAT/CRITTER node creates unresolved PendingNodeTrigger.
        val moved = DungeonMovementEngine.attemptMove(graph, start.nodeId, 3, null, firstStep, nowMs)
        assertTrue(moved is DungeonMoveResult.Moved)
        moved as DungeonMoveResult.Moved
        assertEquals(2, moved.remainingMovePoints)
        assertNotNull(moved.pendingTrigger)
        assertEquals(false, moved.pendingTrigger!!.resolved)

        // Trying to walk past unresolved combat/critter node is blocked.
        val nextTarget = moved.enteredNode.nextNodeIds.first()
        val blocked = DungeonMovementEngine.attemptMove(
            graph = moved.updatedGraph,
            currentNodeId = moved.toNodeId,
            movePointsBalance = moved.remainingMovePoints,
            pendingTrigger = moved.pendingTrigger,
            targetNodeId = nextTarget,
            nowEpochMs = nowMs + 1_000L,
            requireEncounterResolved = true
        )
        assertTrue(blocked is DungeonMoveResult.CurrentNodeEncounterPending)

        // Resolving pending trigger unlocks the next legal step.
        val (resolvedGraph, resolvedTrigger) = DungeonMovementEngine.resolvePendingTrigger(
            moved.updatedGraph,
            moved.pendingTrigger,
            markCleared = true
        )
        val legal = DungeonMovementEngine.legalNextNodeIds(resolvedGraph, moved.toNodeId, resolvedTrigger)
        assertEquals(moved.enteredNode.nextNodeIds.toSet(), legal)

        val step2 = DungeonMovementEngine.attemptMove(
            graph = resolvedGraph,
            currentNodeId = moved.toNodeId,
            movePointsBalance = moved.remainingMovePoints,
            pendingTrigger = resolvedTrigger,
            targetNodeId = nextTarget,
            nowEpochMs = nowMs + 2_000L
        )
        assertTrue(step2 is DungeonMoveResult.Moved)
    }

    @Test
    fun fogOfWar_marksCurrentClearedRevealedSkippedAndHiddenCorrectly() {
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 42L)
        val start = graph.nodeById(graph.startNodeId)!!
        val chosenId = start.nextNodeIds.first()

        val moved = DungeonMovementEngine.attemptMove(graph, start.nodeId, 5, null, chosenId, nowMs) as DungeonMoveResult.Moved
        val updated = moved.updatedGraph
        assertEquals(DungeonFogState.CLEARED, updated.nodeById(start.nodeId)!!.fogState)
        assertEquals(DungeonFogState.CURRENT, updated.nodeById(chosenId)!!.fogState)

        // Adjacent next-tier nodes are REVEALED.
        updated.nodeById(chosenId)!!.nextNodeIds.forEach { nxt ->
            assertEquals(DungeonFogState.REVEALED, updated.nodeById(nxt)!!.fogState)
        }
        // Bypassed sibling nodes at tier 1 are SKIPPED.
        updated.nodesAtTier(1).filter { it.nodeId != chosenId }.forEach { sib ->
            assertEquals(DungeonFogState.SKIPPED, sib.fogState)
        }
        // Deeper nodes (tier >= 3) remain HIDDEN until scouted.
        updated.nodes.filter { it.tier >= 3 }.forEach { deep ->
            assertEquals(DungeonFogState.HIDDEN, deep.fogState)
        }

        // Optional scout reveal surfaces deeper nodes cleanly for Wave 10E.
        val scouted = DungeonMovementEngine.recomputeFogOfWar(updated, chosenId, revealFullMapForScout = true)
        assertTrue(scouted.nodes.filter { it.tier >= 3 }.all { it.fogState == DungeonFogState.REVEALED })
    }

    @Test
    fun grantMovePoints_deduplicatesAndCapsAtMaxStoredWithCappedLoss() {
        val cfg = DungeonConfig(maxStoredMovePoints = 12)
        val seen = mutableSetOf<String>()

        val g1 = DungeonMovementEngine.grantMovePoints(10, 5, "task:1", seen, cfg) as DungeonStaminaGrantResult.Granted
        assertEquals(2, g1.addedPoints)
        assertEquals(12, g1.newBalance)
        assertEquals(3, g1.cappedLoss)
        seen += "task:1"

        val dup = DungeonMovementEngine.grantMovePoints(12, 2, "task:1", seen, cfg)
        assertTrue(dup is DungeonStaminaGrantResult.SkippedDuplicate)
    }

    @Test
    fun safeTrapDamage_neverInstaKillsAboveOneHp() {
        val cfg = DungeonConfig(trapDamagePercent = 25)
        assertEquals(25, DungeonMovementEngine.computeSafeTrapDamage(100, 100, cfg))
        assertEquals(9, DungeonMovementEngine.computeSafeTrapDamage(10, 100, cfg))
        assertEquals(0, DungeonMovementEngine.computeSafeTrapDamage(1, 100, cfg))
    }
}
