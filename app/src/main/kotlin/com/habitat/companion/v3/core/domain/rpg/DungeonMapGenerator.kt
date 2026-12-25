package com.habitat.companion.v3.core.domain.rpg

import kotlin.math.abs
import kotlin.random.Random

/**
 * Deterministic 6-layer procedural 2D dungeon graph generator and pure step-advance validator (Slice 5C).
 *
 * Structural invariants:
 * - Layer 0 has exactly 1 START node.
 * - Layers 1..4 have 2 or 3 branching nodes (TASK_ROOM, LOOT_CACHE, CRIT_SHRINE, REST_CAMP, STORY_BEACON).
 * - Layer 5 has exactly 1 converging WEEKLY_BOSS node.
 * - Every non-START node has >= 1 incoming edge; every non-BOSS node has >= 1 outgoing edge.
 * - Zero orphaned nodes, zero dead ends, every path from START reaches WEEKLY_BOSS.
 * - Every run starts with 0 availableSteps (steps come strictly from real completed actions).
 *
 * ZERO android.* imports.
 */
object DungeonMapGenerator {
    const val LAYER_COUNT: Int = 6
    const val MIN_BRANCHES_PER_MIDDLE_LAYER: Int = 2
    const val MAX_BRANCHES_PER_MIDDLE_LAYER: Int = 3

    private val middlePool = listOf(
        DungeonNodeType.TASK_ROOM,
        DungeonNodeType.TASK_ROOM,
        DungeonNodeType.LOOT_CACHE,
        DungeonNodeType.CRIT_SHRINE,
        DungeonNodeType.REST_CAMP,
        DungeonNodeType.STORY_BEACON
    )

    private val nodeTitles = mapOf(
        DungeonNodeType.START to listOf("Threshold"),
        DungeonNodeType.TASK_ROOM to listOf("Study Hall", "Drafting Room", "Watchtower", "Scriptorium", "Iron Corridor"),
        DungeonNodeType.LOOT_CACHE to listOf("Hidden Cache", "Sealed Chest", "Supply Alcove", "Archival Vault"),
        DungeonNodeType.CRIT_SHRINE to listOf("Ember Shrine", "Focus Altar", "Chalk Sigil", "Prism Cairn"),
        DungeonNodeType.REST_CAMP to listOf("Quiet Hearth", "Lantern Camp", "Stone Bench", "Warm Margin"),
        DungeonNodeType.STORY_BEACON to listOf("Memory Beacon", "Echo Lantern", "Folio Marker", "Waystone"),
        DungeonNodeType.WEEKLY_BOSS to listOf("Weekly Sovereign")
    )

    fun generate(seed: Long, bossName: String? = null): DungeonMapGraph {
        val rng = Random(seed)
        val layerCounts = List(LAYER_COUNT) { layer ->
            when (layer) {
                0, LAYER_COUNT - 1 -> 1
                else -> rng.nextInt(MIN_BRANCHES_PER_MIDDLE_LAYER, MAX_BRANCHES_PER_MIDDLE_LAYER + 1)
            }
        }

        // Guarantee at least 1 STORY_BEACON and 1 LOOT_CACHE inside the middle layers.
        val middleCoords = mutableListOf<Pair<Int, Int>>()
        for (layer in 1 until LAYER_COUNT - 1) {
            for (slot in 0 until layerCounts[layer]) {
                middleCoords += layer to slot
            }
        }
        val guaranteedStory = middleCoords[rng.nextInt(middleCoords.size)]
        val remainingForLoot = middleCoords.filterNot { it == guaranteedStory }
        val guaranteedLoot = remainingForLoot[rng.nextInt(remainingForLoot.size)]

        val rawNodes = mutableListOf<DungeonNode>()
        for (layer in 0 until LAYER_COUNT) {
            val count = layerCounts[layer]
            val normX = 0.08f + (layer.toFloat() / (LAYER_COUNT - 1).toFloat()) * 0.84f
            for (slot in 0 until count) {
                val baseY = when {
                    count == 1 -> 0.50f
                    count == 2 -> if (slot == 0) 0.30f else 0.70f
                    else -> when (slot) {
                        0 -> 0.20f
                        1 -> 0.50f
                        else -> 0.80f
                    }
                }
                val jitter = if (layer == 0 || layer == LAYER_COUNT - 1) 0f else (rng.nextFloat() - 0.5f) * 0.07f
                val normY = (baseY + jitter).coerceIn(0.14f, 0.86f)
                val type = when {
                    layer == 0 -> DungeonNodeType.START
                    layer == LAYER_COUNT - 1 -> DungeonNodeType.WEEKLY_BOSS
                    layer to slot == guaranteedStory -> DungeonNodeType.STORY_BEACON
                    layer to slot == guaranteedLoot -> DungeonNodeType.LOOT_CACHE
                    else -> middlePool[rng.nextInt(middlePool.size)]
                }
                val title = if (type == DungeonNodeType.WEEKLY_BOSS && !bossName.isNullOrBlank()) {
                    bossName.trim()
                } else {
                    val pool = nodeTitles[type].orEmpty()
                    pool[rng.nextInt(pool.size)]
                }
                val id = when (type) {
                    DungeonNodeType.START -> "n_0_0"
                    DungeonNodeType.WEEKLY_BOSS -> "n_${LAYER_COUNT - 1}_0"
                    else -> "n_${layer}_${slot}"
                }
                rawNodes += DungeonNode(
                    id = id,
                    layer = layer,
                    slot = slot,
                    normX = normX,
                    normY = normY,
                    type = type,
                    title = title
                )
            }
        }

        val edgeSet = linkedSetOf<DungeonEdge>()
        val byLayer = rawNodes.groupBy { it.layer }

        for (layer in 0 until LAYER_COUNT - 1) {
            val current = byLayer[layer].orEmpty().sortedBy { it.slot }
            val next = byLayer[layer + 1].orEmpty().sortedBy { it.slot }

            if (layer == 0) {
                val start = current.first()
                next.forEach { target -> edgeSet += DungeonEdge(start.id, target.id) }
            } else if (layer == LAYER_COUNT - 2) {
                val boss = next.first()
                current.forEach { source -> edgeSet += DungeonEdge(source.id, boss.id) }
            } else {
                // Forward guarantee: every source node connects to its nearest slot in next layer,
                // plus an adjacent branch for diverging routes.
                current.forEachIndexed { idx, source ->
                    val ratio = if (current.size == 1) 0.5f else idx.toFloat() / (current.size - 1).toFloat()
                    val primaryNextIdx = (ratio * (next.size - 1)).let {
                        val floor = it.toInt()
                        if (it - floor >= 0.5f) (floor + 1).coerceAtMost(next.lastIndex) else floor
                    }
                    edgeSet += DungeonEdge(source.id, next[primaryNextIdx].id)

                    if (next.size > 1 && rng.nextFloat() < 0.65f) {
                        val neighborCandidates = listOf(primaryNextIdx - 1, primaryNextIdx + 1)
                            .filter { it in next.indices }
                        if (neighborCandidates.isNotEmpty()) {
                            val branchIdx = neighborCandidates[rng.nextInt(neighborCandidates.size)]
                            edgeSet += DungeonEdge(source.id, next[branchIdx].id)
                        }
                    }
                }

                // Backward guarantee: ensure every target node has >= 1 incoming edge.
                next.forEachIndexed { j, target ->
                    val hasIncoming = edgeSet.any { it.toId == target.id }
                    if (!hasIncoming) {
                        val nearestSource = current.minByOrNull { abs(it.normY - target.normY) } ?: current.first()
                        edgeSet += DungeonEdge(nearestSource.id, target.id)
                    }
                }
            }
        }

        val edges = edgeSet.toList()
        val outgoingByFrom = edges.groupBy({ it.fromId }, { it.toId })
        val incomingByTo = edges.groupingBy { it.toId }.eachCount()

        val finalNodes = rawNodes.map { node ->
            node.copy(
                nextNodeIds = outgoingByFrom[node.id].orEmpty().distinct(),
                incomingCount = incomingByTo[node.id] ?: 0
            )
        }

        return DungeonMapGraph(
            seed = seed,
            layerCount = LAYER_COUNT,
            nodes = finalNodes,
            edges = edges
        )
    }

    /**
     * Creates a fresh run starting at START with strictly 0 free steps.
     * [startedAtEpochMs] is always supplied dynamically by the caller — never hardcoded.
     */
    fun createFreshRun(
        runId: String,
        seed: Long,
        weekIndex: Int,
        bossId: String?,
        startedAtEpochMs: Long,
        bossName: String? = null
    ): Pair<DungeonRunState, DungeonMapGraph> {
        val graph = generate(seed = seed, bossName = bossName)
        val start = graph.startNode()
        val run = DungeonRunState(
            runId = runId,
            seed = seed,
            weekIndex = weekIndex.coerceAtLeast(1),
            bossId = bossId,
            currentNodeId = start.id,
            visitedNodeIds = listOf(start.id),
            availableSteps = 0,
            lootCollectedCount = 0,
            isBossDefeated = false,
            startedAtEpochMs = startedAtEpochMs.coerceAtLeast(0L),
            skillPointsEarned = 0
        )
        return run to graph
    }

    fun stepCostFrom(node: DungeonNode): Int =
        if (node.type == DungeonNodeType.START) 0 else 1

    fun canMoveTo(
        run: DungeonRunState,
        graph: DungeonMapGraph,
        targetNodeId: String
    ): Boolean {
        val current = graph.nodeById(run.currentNodeId) ?: return false
        val target = graph.nodeById(targetNodeId) ?: return false
        if (target.id == current.id) return false
        if (target.id !in current.nextNodeIds) return false
        val cost = stepCostFrom(current)
        return run.availableSteps >= cost
    }

    fun advanceTo(
        run: DungeonRunState,
        graph: DungeonMapGraph,
        targetNodeId: String,
        lootSkillPointBonus: Int = 0
    ): Result<DungeonMoveResult> {
        val current = graph.nodeById(run.currentNodeId)
            ?: return Result.failure(IllegalStateException("Current node not found: ${run.currentNodeId}"))
        val target = graph.nodeById(targetNodeId)
            ?: return Result.failure(IllegalArgumentException("Target node not found: $targetNodeId"))
        if (target.id !in current.nextNodeIds) {
            return Result.failure(IllegalArgumentException("Node ${target.id} is not reachable from ${current.id}"))
        }
        val cost = stepCostFrom(current)
        if (run.availableSteps < cost) {
            return Result.failure(IllegalStateException("Need $cost step(s) to advance (have ${run.availableSteps})"))
        }

        val alreadyVisited = target.id in run.visitedSet
        val lootAwarded = target.type == DungeonNodeType.LOOT_CACHE && !alreadyVisited
        val bonusSp = if (lootAwarded) (1 + lootSkillPointBonus.coerceIn(0, 1)) else 0
        val unlockedBeacon = target.type == DungeonNodeType.STORY_BEACON && !alreadyVisited

        val updatedRun = run.copy(
            currentNodeId = target.id,
            visitedNodeIds = if (alreadyVisited) run.visitedNodeIds else run.visitedNodeIds + target.id,
            availableSteps = (run.availableSteps - cost).coerceAtLeast(0),
            lootCollectedCount = run.lootCollectedCount + if (lootAwarded) 1 else 0,
            skillPointsEarned = run.skillPointsEarned + bonusSp
        )

        return Result.success(
            DungeonMoveResult(
                updatedRun = updatedRun,
                enteredNode = target,
                stepsSpent = cost,
                lootAwarded = lootAwarded,
                bonusSkillPointAwarded = bonusSp,
                unlockedStoryBeacon = unlockedBeacon,
                critShrineActivated = target.type == DungeonNodeType.CRIT_SHRINE && !alreadyVisited,
                restCampVisited = target.type == DungeonNodeType.REST_CAMP && !alreadyVisited
            )
        )
    }

    /**
     * Computes all node IDs reachable from START using BFS (used for graph invariant checks).
     */
    fun reachableNodeIdsFromStart(graph: DungeonMapGraph): Set<String> {
        val visited = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        val start = graph.nodes.firstOrNull { it.type == DungeonNodeType.START } ?: return emptySet()
        queue += start.id
        visited += start.id
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            val node = graph.nodeById(id) ?: continue
            for (nextId in node.nextNodeIds) {
                if (visited.add(nextId)) {
                    queue += nextId
                }
            }
        }
        return visited
    }

    /**
     * Checks that every node can reach the WEEKLY_BOSS node.
     */
    fun allNodesCanReachBoss(graph: DungeonMapGraph): Boolean {
        val boss = graph.nodes.firstOrNull { it.type == DungeonNodeType.WEEKLY_BOSS } ?: return false
        val reverseAdj = mutableMapOf<String, MutableList<String>>()
        graph.edges.forEach { edge ->
            reverseAdj.getOrPut(edge.toId) { mutableListOf() }.add(edge.fromId)
        }
        val canReach = linkedSetOf(boss.id)
        val queue = ArrayDeque<String>()
        queue += boss.id
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            for (prevId in reverseAdj[id].orEmpty()) {
                if (canReach.add(prevId)) queue += prevId
            }
        }
        return canReach.size == graph.nodes.size
    }
}
