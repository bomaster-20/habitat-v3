package com.habitat.companion.v3.core.domain.rpg.dungeon

import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure deterministic layered forward-DAG dungeon floor generator and invariant validator.
 * Uses strictly seeded [Random] — zero unseeded randomness, zero Android SDK imports,
 * zero wall-clock calls, zero org.json.
 */
object DungeonGraphGenerator {

    private val labelsByType: Map<DungeonNodeType, List<String>> = mapOf(
        DungeonNodeType.START to listOf("Quiet Threshold"),
        DungeonNodeType.COMBAT to listOf(
            "Sunken Corridor",
            "Ash Gallery",
            "Iron Hallway",
            "Fractured Stair",
            "Rusted Crossing",
            "Cinder Alcove"
        ),
        DungeonNodeType.CRITTER to listOf(
            "Skittering Nook",
            "Lantern Burrow",
            "Moth Hollow",
            "Dusty Crawlspace",
            "Echoing Grate"
        ),
        DungeonNodeType.TREASURE_CHEST to listOf(
            "Gilded Vault",
            "Sealed Cache",
            "Forgotten Coffer",
            "Amber Reliquary"
        ),
        DungeonNodeType.SHRINE_REST to listOf(
            "Iron Shrine",
            "Still Hearth",
            "Quiet Fountain",
            "Ember Sanctuary"
        ),
        DungeonNodeType.SHOP to listOf(
            "Lantern Peddler",
            "Wandering Ledger",
            "Brass Counter",
            "Vault Trader"
        ),
        DungeonNodeType.TRAP_HAZARD to listOf(
            "Loose Flagstone",
            "Crumbling Arch",
            "Snare Passage",
            "Cold Draftway"
        ),
        DungeonNodeType.ACT_BOSS_GATE to listOf("Citadel Boss Gate")
    )

    fun deriveFloorSeed(actIndex: Int, prestigeCycle: Int, salt: Long = 0L): Long {
        val a = actIndex.coerceAtLeast(1).toLong()
        val c = prestigeCycle.coerceAtLeast(0).toLong()
        var h = 0x517cc1b727220a95L
        h = (h xor (a * -7046029254386353131L)) * 0xbf58476d1ce4e5b9uL.toLong()
        h = (h xor (c * -4417276706812531889L)) * 0x94d049bb133111ebuL.toLong()
        h = h xor (salt * -4658895280553007687L)
        return h xor (h ushr 31)
    }

    fun generate(
        actIndex: Int,
        prestigeCycle: Int,
        seed: Long = deriveFloorSeed(actIndex, prestigeCycle),
        config: DungeonConfig = DungeonConfig()
    ): DungeonFloorGraph {
        val cleanAct = actIndex.coerceAtLeast(1)
        val cleanCycle = prestigeCycle.coerceAtLeast(0)
        val cfg = config.sanitized()
        val rng = Random(seed)
        val floorTiers = cfg.floorTiers
        val lastTier = floorTiers - 1
        val preBossTier = lastTier - 1

        // 1. Determine node count per tier.
        val tierSizes = IntArray(floorTiers) { tier ->
            when (tier) {
                0, lastTier -> 1
                else -> rng.nextInt(cfg.minNodesPerBranchTier, cfg.maxNodesPerBranchTier + 1)
            }
        }

        // 2. Assign node types with strict pacing & diversity invariants.
        val tierTypes = Array(floorTiers) { tier ->
            Array(tierSizes[tier]) { DungeonNodeType.COMBAT }
        }
        tierTypes[0][0] = DungeonNodeType.START
        tierTypes[lastTier][0] = DungeonNodeType.ACT_BOSS_GATE

        // Tier 1: safe opener — COMBAT or CRITTER only, guaranteeing at least one CRITTER.
        val tier1CritterLane = rng.nextInt(tierSizes[1])
        for (lane in 0 until tierSizes[1]) {
            tierTypes[1][lane] = if (lane == tier1CritterLane) {
                DungeonNodeType.CRITTER
            } else if (rng.nextDouble() < 0.35) {
                DungeonNodeType.CRITTER
            } else {
                DungeonNodeType.COMBAT
            }
        }

        // Middle tiers (2..preBossTier): weighted random room rolls with max 1 chest per tier.
        for (tier in 2..preBossTier) {
            var chestPlacedInTier = false
            for (lane in 0 until tierSizes[tier]) {
                val rolled = rollRoomType(
                    tier = tier,
                    preBossTier = preBossTier,
                    chestAllowed = !chestPlacedInTier,
                    rng = rng
                )
                if (rolled == DungeonNodeType.TREASURE_CHEST) chestPlacedInTier = true
                tierTypes[tier][lane] = rolled
            }
        }

        // Guarantee mandatory diversity across every generated floor:
        // TREASURE_CHEST (tiers 2..preBossTier, max 1/tier), SHRINE_REST, SHOP, CRITTER.
        ensureRoomType(
            tierTypes = tierTypes,
            candidateTiers = (2..preBossTier).toList(),
            requiredType = DungeonNodeType.TREASURE_CHEST,
            preferPreBoss = false,
            onePerTier = true,
            rng = rng
        )
        ensureRoomType(
            tierTypes = tierTypes,
            candidateTiers = (2..preBossTier).toList(),
            requiredType = DungeonNodeType.SHRINE_REST,
            preferPreBoss = true,
            onePerTier = false,
            rng = rng
        )
        ensureRoomType(
            tierTypes = tierTypes,
            candidateTiers = (2..preBossTier).toList(),
            requiredType = DungeonNodeType.SHOP,
            preferPreBoss = true,
            onePerTier = false,
            rng = rng
        )
        // Guarantee pre-boss tier always offers at least one SHRINE_REST or SHOP.
        if (tierTypes[preBossTier].none { it == DungeonNodeType.SHRINE_REST || it == DungeonNodeType.SHOP }) {
            val pickLane = rng.nextInt(tierSizes[preBossTier])
            tierTypes[preBossTier][pickLane] = if (rng.nextBoolean()) {
                DungeonNodeType.SHRINE_REST
            } else {
                DungeonNodeType.SHOP
            }
        }

        // 3. Build crossing-free layered forward edges.
        val edges = mutableListOf<Pair<Int, Pair<Int, Int>>>() // tier -> (fromLane to toLane)
        val outgoing = Array(floorTiers) { tier -> Array(tierSizes[tier]) { mutableListOf<Int>() } }
        val incoming = Array(floorTiers) { tier -> Array(tierSizes[tier]) { mutableListOf<Int>() } }

        for (tier in 0 until lastTier) {
            val n = tierSizes[tier]
            val m = tierSizes[tier + 1]
            val tierEdges = linkedSetOf<Pair<Int, Int>>()

            // Monotone cover: every node in tier+1 gets an incoming edge without crossings.
            for (v in 0 until m) {
                val u = (v * n / m).coerceIn(0, n - 1)
                tierEdges.add(u to v)
            }
            // Monotone forward cover: every node in tier gets an outgoing edge without crossings.
            for (u in 0 until n) {
                if (tierEdges.none { it.first == u }) {
                    val v = (u * m / n).coerceIn(0, m - 1)
                    tierEdges.add(u to v)
                }
            }

            // Optional planar diagonal branches (out-degree stays bounded at <= 2, zero crossings).
            if (n > 1 && m > 1) {
                val order = (0 until n).shuffled(rng)
                for (u in order) {
                    val currentOut = tierEdges.count { it.first == u }
                    if (currentOut >= 2 || rng.nextDouble() >= 0.55) continue
                    val existingTargets = tierEdges.filter { it.first == u }.map { it.second }
                    val candidates = buildList {
                        existingTargets.forEach { t ->
                            if (t - 1 >= 0 && (u to (t - 1)) !in tierEdges) add(t - 1)
                            if (t + 1 < m && (u to (t + 1)) !in tierEdges) add(t + 1)
                        }
                    }.distinct().sortedBy { cand ->
                        val minDist = existingTargets.minOf { abs(it - cand) }
                        minDist
                    }
                    val chosen = candidates.firstOrNull { cand ->
                        tierEdges.none { (eu, ev) ->
                            (eu < u && ev > cand) || (eu > u && ev < cand)
                        }
                    }
                    if (chosen != null) {
                        tierEdges.add(u to chosen)
                    }
                }
            }

            val sortedEdges = tierEdges.sortedWith(compareBy({ it.first }, { it.second }))
            sortedEdges.forEach { (u, v) ->
                edges += tier to (u to v)
                outgoing[tier][u] += v
                incoming[tier + 1][v] += u
            }
        }

        // 4. Safety pass: prevent consecutive TRAP_HAZARD nodes along any edge.
        for (tier in 1..preBossTier) {
            for (lane in 0 until tierSizes[tier]) {
                if (tierTypes[tier][lane] == DungeonNodeType.TRAP_HAZARD) {
                    val hasTrapParent = incoming[tier][lane].any { parentLane ->
                        tierTypes[tier - 1][parentLane] == DungeonNodeType.TRAP_HAZARD
                    }
                    if (hasTrapParent) {
                        tierTypes[tier][lane] = DungeonNodeType.COMBAT
                    }
                }
            }
        }

        // 5. Materialize nodes with deterministic IDs, normalized coords, labels & reward seeds.
        val graphId = "act${cleanAct}_c${cleanCycle}_t${floorTiers}_${(seed and 0xFFFFL).toString(16)}"
        fun nodeId(tier: Int, lane: Int): String = "act${cleanAct}_c${cleanCycle}_t${tier}_l${lane}"

        val nodes = buildList {
            for (tier in 0 until floorTiers) {
                val count = tierSizes[tier]
                val baseY = tier.toDouble() / lastTier.toDouble()
                for (lane in 0 until count) {
                    val type = tierTypes[tier][lane]
                    val normX = if (count == 1) {
                        0.5
                    } else {
                        val base = 0.15 + (0.70 * lane.toDouble() / (count - 1).toDouble())
                        val jitter = (rng.nextDouble() - 0.5) * 0.04
                        (base + jitter).coerceIn(0.12, 0.88)
                    }
                    val labelPool = labelsByType.getValue(type)
                    val label = labelPool[rng.nextInt(labelPool.size)]
                    val id = nodeId(tier, lane)
                    val initialFog = when {
                        tier == 0 -> DungeonFogState.CURRENT
                        tier == 1 -> DungeonFogState.REVEALED
                        else -> DungeonFogState.HIDDEN
                    }
                    add(
                        DungeonNode(
                            nodeId = id,
                            tier = tier,
                            lane = lane,
                            normalizedX = normX,
                            normalizedY = baseY.coerceIn(0.0, 1.0),
                            type = type,
                            label = label,
                            fogState = initialFog,
                            nextNodeIds = outgoing[tier][lane].map { nodeId(tier + 1, it) },
                            prevNodeIds = incoming[tier][lane].map { nodeId(tier - 1, it) },
                            encounterResolved = type == DungeonNodeType.START,
                            rewardSeed = rng.nextLong()
                        )
                    )
                }
            }
        }

        val graphEdges = edges.map { (tier, pair) ->
            DungeonEdge(
                fromNodeId = nodeId(tier, pair.first),
                toNodeId = nodeId(tier + 1, pair.second)
            )
        }

        return DungeonFloorGraph(
            graphId = graphId,
            actIndex = cleanAct,
            prestigeCycle = cleanCycle,
            seed = seed,
            nodes = nodes,
            edges = graphEdges,
            startNodeId = nodeId(0, 0),
            bossGateNodeId = nodeId(lastTier, 0),
            floorTiers = floorTiers
        )
    }

    /**
     * Explicit pure invariant validator checking acyclicity, full forward/reverse reachability,
     * zero orphans/dead ends, crossing-free wiring, room diversity, and safety pacing rules.
     */
    fun validateGraphInvariants(graph: DungeonFloorGraph): List<String> {
        val violations = mutableListOf<String>()
        if (graph.nodes.isEmpty()) return listOf("Graph has zero nodes.")
        val nodeMap = graph.nodes.associateBy { it.nodeId }
        if (nodeMap.size != graph.nodes.size) violations += "Duplicate nodeId detected."

        val start = nodeMap[graph.startNodeId]
        val boss = nodeMap[graph.bossGateNodeId]
        if (start == null || start.type != DungeonNodeType.START) violations += "Missing or invalid START node."
        if (boss == null || boss.type != DungeonNodeType.ACT_BOSS_GATE) violations += "Missing or invalid ACT_BOSS_GATE node."
        if (start == null || boss == null) return violations

        // Duplicate edge & tier monotonicity checks (guarantees DAG acyclicity).
        val edgeSet = mutableSetOf<DungeonEdge>()
        graph.edges.forEach { edge ->
            if (!edgeSet.add(edge)) violations += "Duplicate edge: ${edge.fromNodeId} -> ${edge.toNodeId}"
            val from = nodeMap[edge.fromNodeId]
            val to = nodeMap[edge.toNodeId]
            if (from == null || to == null) {
                violations += "Edge references missing node: $edge"
            } else {
                if (from.nodeId == to.nodeId) violations += "Self-loop on ${from.nodeId}"
                if (to.tier != from.tier + 1) violations += "Non-monotonic edge ${from.nodeId}(t${from.tier}) -> ${to.nodeId}(t${to.tier})"
            }
        }

        // Forward reachability from START.
        val forwardVisited = mutableSetOf<String>()
        val fwdQueue = ArrayDeque<String>().apply { add(start.nodeId) }
        while (fwdQueue.isNotEmpty()) {
            val id = fwdQueue.removeFirst()
            if (!forwardVisited.add(id)) continue
            nodeMap[id]?.nextNodeIds?.forEach { nxt -> if (nxt !in forwardVisited) fwdQueue.add(nxt) }
        }
        val unreachable = graph.nodes.filter { it.nodeId !in forwardVisited }
        if (unreachable.isNotEmpty()) violations += "Forward-unreachable nodes: ${unreachable.map { it.nodeId }}"

        // Reverse reachability from ACT_BOSS_GATE.
        val reverseVisited = mutableSetOf<String>()
        val revQueue = ArrayDeque<String>().apply { add(boss.nodeId) }
        while (revQueue.isNotEmpty()) {
            val id = revQueue.removeFirst()
            if (!reverseVisited.add(id)) continue
            nodeMap[id]?.prevNodeIds?.forEach { prv -> if (prv !in reverseVisited) revQueue.add(prv) }
        }
        val deadEnds = graph.nodes.filter { it.nodeId !in reverseVisited }
        if (deadEnds.isNotEmpty()) violations += "Dead-end nodes unable to reach boss gate: ${deadEnds.map { it.nodeId }}"

        // Tier-level invariants.
        graph.nodes.filter { it.tier == 1 }.forEach { n ->
            if (n.type != DungeonNodeType.COMBAT && n.type != DungeonNodeType.CRITTER) {
                violations += "Tier 1 opener ${n.nodeId} must be COMBAT or CRITTER (got ${n.type})"
            }
        }
        val preBossTier = graph.floorTiers - 2
        if (graph.nodesAtTier(preBossTier).none { it.type == DungeonNodeType.SHRINE_REST || it.type == DungeonNodeType.SHOP }) {
            violations += "Pre-boss tier $preBossTier lacks SHRINE_REST or SHOP."
        }
        graph.nodes.groupBy { it.tier }.forEach { (tier, tierNodes) ->
            if (tierNodes.count { it.type == DungeonNodeType.TREASURE_CHEST } > 1) {
                violations += "Tier $tier contains more than one TREASURE_CHEST."
            }
        }
        // Consecutive trap check.
        graph.edges.forEach { edge ->
            val from = nodeMap[edge.fromNodeId]
            val to = nodeMap[edge.toNodeId]
            if (from?.type == DungeonNodeType.TRAP_HAZARD && to?.type == DungeonNodeType.TRAP_HAZARD) {
                violations += "Consecutive TRAP_HAZARD edge: ${from.nodeId} -> ${to.nodeId}"
            }
        }
        // Mandatory diversity check.
        val presentTypes = graph.nodes.mapTo(HashSet()) { it.type }
        listOf(
            DungeonNodeType.TREASURE_CHEST,
            DungeonNodeType.SHRINE_REST,
            DungeonNodeType.SHOP,
            DungeonNodeType.CRITTER
        ).forEach { req ->
            if (req !in presentTypes) violations += "Missing required room type: $req"
        }

        // Crossing-free check within each tier pair.
        for (tier in 0 until graph.floorTiers - 1) {
            val layerEdges = graph.edges.mapNotNull { e ->
                val f = nodeMap[e.fromNodeId]
                val t = nodeMap[e.toNodeId]
                if (f != null && t != null && f.tier == tier) f.lane to t.lane else null
            }
            for (i in layerEdges.indices) {
                for (j in i + 1 until layerEdges.size) {
                    val (a1, b1) = layerEdges[i]
                    val (a2, b2) = layerEdges[j]
                    if ((a1 < a2 && b1 > b2) || (a1 > a2 && b1 < b2)) {
                        violations += "Crossing edges at tier $tier: ($a1->$b1) vs ($a2->$b2)"
                    }
                }
            }
        }

        return violations
    }

    private fun rollRoomType(
        tier: Int,
        preBossTier: Int,
        chestAllowed: Boolean,
        rng: Random
    ): DungeonNodeType {
        val roll = rng.nextInt(100)
        return when {
            tier == preBossTier -> when {
                roll < 28 -> DungeonNodeType.SHRINE_REST
                roll < 52 -> DungeonNodeType.SHOP
                roll < 70 -> DungeonNodeType.COMBAT
                roll < 84 -> DungeonNodeType.CRITTER
                chestAllowed && roll < 94 -> DungeonNodeType.TREASURE_CHEST
                else -> DungeonNodeType.TRAP_HAZARD
            }
            else -> when {
                roll < 36 -> DungeonNodeType.COMBAT
                roll < 56 -> DungeonNodeType.CRITTER
                chestAllowed && roll < 68 -> DungeonNodeType.TREASURE_CHEST
                roll < 80 -> DungeonNodeType.SHRINE_REST
                roll < 90 -> DungeonNodeType.SHOP
                else -> DungeonNodeType.TRAP_HAZARD
            }
        }
    }

    private fun ensureRoomType(
        tierTypes: Array<Array<DungeonNodeType>>,
        candidateTiers: List<Int>,
        requiredType: DungeonNodeType,
        preferPreBoss: Boolean,
        onePerTier: Boolean,
        rng: Random
    ) {
        if (candidateTiers.any { t -> requiredType in tierTypes[t] }) return
        val orderedTiers = if (preferPreBoss) candidateTiers.sortedDescending() else candidateTiers
        val protectedSet = setOf(DungeonNodeType.SHRINE_REST, DungeonNodeType.SHOP, DungeonNodeType.TREASURE_CHEST)
        for (tier in orderedTiers) {
            if (onePerTier && DungeonNodeType.TREASURE_CHEST in tierTypes[tier]) continue
            val replaceableLanes = tierTypes[tier].indices.filter { lane ->
                tierTypes[tier][lane] !in protectedSet
            }
            if (replaceableLanes.isNotEmpty()) {
                val chosen = replaceableLanes[rng.nextInt(replaceableLanes.size)]
                tierTypes[tier][chosen] = requiredType
                return
            }
        }
        // Fallback: place in last candidate tier if all slots happened to be protected.
        val fallbackTier = orderedTiers.firstOrNull() ?: return
        tierTypes[fallbackTier][0] = requiredType
    }
}
