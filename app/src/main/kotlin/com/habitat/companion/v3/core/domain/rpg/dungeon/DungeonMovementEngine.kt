package com.habitat.companion.v3.core.domain.rpg.dungeon

import kotlin.math.roundToInt

/**
 * Pure deterministic Wave 10C dungeon movement, fog-of-war, stamina grant, and
 * pending room-trigger engine.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object DungeonMovementEngine {

    const val MAX_MOVE_HISTORY: Int = 50
    private val blockingEncounterTypes: Set<DungeonNodeType> = setOf(
        DungeonNodeType.COMBAT,
        DungeonNodeType.CRITTER,
        DungeonNodeType.ACT_BOSS_GATE
    )

    /**
     * Recomputes fog-of-war across [graph] relative to [currentNodeId]:
     * - [currentNodeId] -> `CURRENT`
     * - Previously `CLEARED` / traversed nodes -> `CLEARED`
     * - Immediate `nextNodeIds` -> `REVEALED` (unless already `CLEARED`)
     * - Bypassed unreachable nodes at `<= current.tier` -> `SKIPPED`
     * - Deeper nodes -> `HIDDEN` (unless [revealFullMapForScout] is `true` for Wave 10E!)
     */
    fun recomputeFogOfWar(
        graph: DungeonFloorGraph,
        currentNodeId: String,
        revealFullMapForScout: Boolean = false
    ): DungeonFloorGraph {
        val current = graph.nodeById(currentNodeId) ?: return graph
        val adjacentNext = current.nextNodeIds.toSet()

        // Forward-reachable nodes from currentNodeId (including current itself).
        val reachableFromCurrent = mutableSetOf<String>()
        val nodeMap = graph.nodes.associateBy { it.nodeId }
        val queue = ArrayDeque<String>().apply { add(current.nodeId) }
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (!reachableFromCurrent.add(id)) continue
            nodeMap[id]?.nextNodeIds?.forEach { nxt ->
                if (nxt !in reachableFromCurrent) queue.add(nxt)
            }
        }

        val updatedNodes = graph.nodes.map { node ->
            val nextFog = when {
                node.nodeId == current.nodeId -> DungeonFogState.CURRENT
                node.fogState == DungeonFogState.CLEARED -> DungeonFogState.CLEARED
                node.nodeId in adjacentNext -> DungeonFogState.REVEALED
                node.tier <= current.tier && node.nodeId !in reachableFromCurrent -> DungeonFogState.SKIPPED
                revealFullMapForScout -> DungeonFogState.REVEALED
                else -> DungeonFogState.HIDDEN
            }
            if (nextFog == node.fogState) node else node.copy(fogState = nextFog)
        }
        return graph.copy(nodes = updatedNodes)
    }

    fun legalNextNodeIds(
        graph: DungeonFloorGraph?,
        currentNodeId: String?,
        pendingTrigger: PendingNodeTrigger?,
        requireEncounterResolved: Boolean = true
    ): Set<String> {
        if (graph == null || currentNodeId == null) return emptySet()
        val current = graph.nodeById(currentNodeId) ?: return emptySet()
        if (current.type == DungeonNodeType.ACT_BOSS_GATE) return emptySet()
        if (requireEncounterResolved && isBlockingPending(current, pendingTrigger)) {
            return emptySet()
        }
        return current.nextNodeIds.toSet()
    }

    fun grantMovePoints(
        currentBalance: Int,
        rawPoints: Int,
        referenceId: String,
        seenRefs: Set<String>,
        config: DungeonConfig = DungeonConfig()
    ): DungeonStaminaGrantResult {
        val cleanRef = referenceId.trim()
        if (cleanRef.isNotEmpty() && cleanRef in seenRefs) {
            return DungeonStaminaGrantResult.SkippedDuplicate(cleanRef)
        }
        val cleanPoints = rawPoints.coerceAtLeast(0)
        if (cleanPoints == 0) {
            return DungeonStaminaGrantResult.Granted(
                addedPoints = 0,
                newBalance = currentBalance.coerceAtLeast(0),
                cappedLoss = 0
            )
        }
        val cfg = config.sanitized()
        val startBalance = currentBalance.coerceIn(0, cfg.maxStoredMovePoints)
        val rawTotal = startBalance + cleanPoints
        val newBalance = rawTotal.coerceAtMost(cfg.maxStoredMovePoints)
        val added = (newBalance - startBalance).coerceAtLeast(0)
        val cappedLoss = (rawTotal - newBalance).coerceAtLeast(0)
        return DungeonStaminaGrantResult.Granted(
            addedPoints = added,
            newBalance = newBalance,
            cappedLoss = cappedLoss
        )
    }

    fun attemptMove(
        graph: DungeonFloorGraph?,
        currentNodeId: String?,
        movePointsBalance: Int,
        pendingTrigger: PendingNodeTrigger?,
        targetNodeId: String,
        nowEpochMs: Long,
        config: DungeonConfig = DungeonConfig(),
        requireEncounterResolved: Boolean = true
    ): DungeonMoveResult {
        if (graph == null || currentNodeId == null) {
            return DungeonMoveResult.NodeNotFound(targetNodeId)
        }
        val current = graph.nodeById(currentNodeId)
            ?: return DungeonMoveResult.NodeNotFound(currentNodeId)
        if (current.type == DungeonNodeType.ACT_BOSS_GATE) {
            return DungeonMoveResult.BossGateAlreadyReached
        }
        val target = graph.nodeById(targetNodeId)
            ?: return DungeonMoveResult.NodeNotFound(targetNodeId)
        if (requireEncounterResolved && isBlockingPending(current, pendingTrigger)) {
            return DungeonMoveResult.CurrentNodeEncounterPending(
                currentNodeId = current.nodeId,
                pendingType = current.type
            )
        }
        if (target.nodeId !in current.nextNodeIds) {
            return DungeonMoveResult.InvalidTargetNotAdjacent(
                currentNodeId = current.nodeId,
                targetNodeId = target.nodeId
            )
        }
        val cfg = config.sanitized()
        if (movePointsBalance < cfg.moveCostPerStep) {
            return DungeonMoveResult.InsufficientMovePoints(
                available = movePointsBalance.coerceAtLeast(0),
                required = cfg.moveCostPerStep
            )
        }

        // Mark previous node CLEARED & update entered node state.
        val isAutoResolved = target.type == DungeonNodeType.START
        val steppedNodes = graph.nodes.map { node ->
            when (node.nodeId) {
                current.nodeId -> node.copy(
                    fogState = DungeonFogState.CLEARED,
                    encounterResolved = true
                )
                target.nodeId -> node.copy(
                    fogState = DungeonFogState.CURRENT,
                    encounterResolved = isAutoResolved
                )
                else -> node
            }
        }
        val foggedGraph = recomputeFogOfWar(
            graph = graph.copy(nodes = steppedNodes),
            currentNodeId = target.nodeId
        )
        val enteredNode = foggedGraph.nodeById(target.nodeId) ?: target
        val trigger = if (target.type == DungeonNodeType.START) {
            null
        } else {
            PendingNodeTrigger(
                nodeId = target.nodeId,
                nodeType = target.type,
                rewardSeed = target.rewardSeed,
                actIndex = foggedGraph.actIndex,
                prestigeCycle = foggedGraph.prestigeCycle,
                triggeredAtEpochMs = nowEpochMs,
                resolved = false
            )
        }
        return DungeonMoveResult.Moved(
            fromNodeId = current.nodeId,
            toNodeId = target.nodeId,
            enteredNode = enteredNode,
            remainingMovePoints = (movePointsBalance - cfg.moveCostPerStep).coerceAtLeast(0),
            pendingTrigger = trigger,
            updatedGraph = foggedGraph
        )
    }

    /**
     * Explicit resolution hook consumed by Wave 10D (combat/critters), Wave 10F (shop/chest),
     * Wave 10C shrine/trap handlers, and Dev Lab so players never soft-lock.
     */
    fun resolvePendingTrigger(
        graph: DungeonFloorGraph,
        pendingTrigger: PendingNodeTrigger?,
        markCleared: Boolean = true
    ): Pair<DungeonFloorGraph, PendingNodeTrigger?> {
        if (pendingTrigger == null) return graph to null
        val updatedNodes = graph.nodes.map { node ->
            if (node.nodeId == pendingTrigger.nodeId) {
                node.copy(
                    encounterResolved = true,
                    fogState = if (markCleared && node.fogState == DungeonFogState.CURRENT) {
                        DungeonFogState.CURRENT
                    } else if (markCleared && node.fogState != DungeonFogState.CURRENT) {
                        DungeonFogState.CLEARED
                    } else {
                        node.fogState
                    }
                )
            } else {
                node
            }
        }
        return graph.copy(nodes = updatedNodes) to pendingTrigger.copy(resolved = true)
    }

    fun computeShrineHealAmount(maxHp: Int, config: DungeonConfig = DungeonConfig()): Int {
        val pct = config.sanitized().shrineHealPercent
        return (maxHp.coerceAtLeast(1) * (pct / 100.0)).roundToInt().coerceAtLeast(1)
    }

    /**
     * Non-lethal trap sting before Wave 10D permadeath: always leaves at least `1 HP`
     * when current HP is `> 1`.
     */
    fun computeSafeTrapDamage(
        currentHp: Int,
        maxHp: Int,
        config: DungeonConfig = DungeonConfig()
    ): Int {
        if (currentHp <= 1) return 0
        val pct = config.sanitized().trapDamagePercent
        val raw = (maxHp.coerceAtLeast(1) * (pct / 100.0)).roundToInt().coerceAtLeast(1)
        return raw.coerceAtMost(currentHp - 1)
    }

    fun buildSnapshot(
        actIndex: Int,
        prestigeCycle: Int,
        graph: DungeonFloorGraph?,
        currentNodeId: String?,
        movePointsBalance: Int,
        pendingTrigger: PendingNodeTrigger?,
        moveHistory: List<DungeonMoveRecord>,
        config: DungeonConfig = DungeonConfig(),
        requireEncounterResolved: Boolean = true
    ): DungeonStateSnapshot {
        val cfg = config.sanitized()
        val total = graph?.nodes?.size ?: 0
        val cleared = graph?.nodes?.count { it.fogState == DungeonFogState.CLEARED } ?: 0
        val visited = if (graph == null) 0 else {
            graph.nodes.count { it.fogState == DungeonFogState.CLEARED || it.fogState == DungeonFogState.CURRENT }
        }
        val currentNode = if (graph != null && currentNodeId != null) graph.nodeById(currentNodeId) else null
        val bossGateReached = currentNode?.type == DungeonNodeType.ACT_BOSS_GATE
        val progress = if (graph == null || graph.floorTiers <= 1 || currentNode == null) {
            0
        } else {
            ((currentNode.tier.toDouble() / (graph.floorTiers - 1).toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }
        return DungeonStateSnapshot(
            actIndex = actIndex.coerceAtLeast(1),
            prestigeCycle = prestigeCycle.coerceAtLeast(0),
            graph = graph,
            currentNodeId = currentNodeId,
            movePointsBalance = movePointsBalance.coerceAtLeast(0),
            maxStoredMovePoints = cfg.maxStoredMovePoints,
            visitedNodeCount = visited,
            clearedNodeCount = cleared,
            totalNodeCount = total,
            progressPercent = progress,
            pendingTrigger = pendingTrigger,
            bossGateReached = bossGateReached,
            moveHistory = moveHistory.takeLast(MAX_MOVE_HISTORY),
            canMoveToNodeIds = legalNextNodeIds(
                graph = graph,
                currentNodeId = currentNodeId,
                pendingTrigger = pendingTrigger,
                requireEncounterResolved = requireEncounterResolved
            )
        )
    }

    private fun isBlockingPending(
        current: DungeonNode,
        pendingTrigger: PendingNodeTrigger?
    ): Boolean {
        if (current.type !in blockingEncounterTypes) return false
        if (pendingTrigger != null && pendingTrigger.nodeId == current.nodeId && !pendingTrigger.resolved) {
            return true
        }
        return !current.encounterResolved
    }
}
