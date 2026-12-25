package com.habitat.companion.v3.core.domain.rpg

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin 2D procedural dungeon map, run state, and move result models (Slice 5C).
 * Zero cartoon hero sprites — the player is represented as a minimal accent dot traveling
 * along diverging hairline paths toward the weekly boss.
 *
 * ZERO android.* imports allowed anywhere inside core/domain/.
 */
@Serializable
enum class DungeonNodeType {
    START,
    TASK_ROOM,
    LOOT_CACHE,
    CRIT_SHRINE,
    REST_CAMP,
    STORY_BEACON,
    WEEKLY_BOSS
}

@Serializable
data class DungeonNode(
    val id: String,
    val layer: Int,
    val slot: Int,
    val normX: Float,
    val normY: Float,
    val type: DungeonNodeType,
    val title: String,
    val nextNodeIds: List<String> = emptyList(),
    val incomingCount: Int = 0
)

@Serializable
data class DungeonEdge(
    val fromId: String,
    val toId: String
)

@Serializable
data class DungeonMapGraph(
    val seed: Long,
    val layerCount: Int,
    val nodes: List<DungeonNode>,
    val edges: List<DungeonEdge>
) {
    fun nodeById(id: String): DungeonNode? = nodes.firstOrNull { it.id == id }

    fun startNode(): DungeonNode = nodes.first { it.type == DungeonNodeType.START }

    fun bossNode(): DungeonNode = nodes.first { it.type == DungeonNodeType.WEEKLY_BOSS }

    fun layerNodes(layer: Int): List<DungeonNode> =
        nodes.filter { it.layer == layer }.sortedBy { it.slot }

    fun outgoingNodes(nodeId: String): List<DungeonNode> {
        val node = nodeById(nodeId) ?: return emptyList()
        return node.nextNodeIds.mapNotNull { nodeById(it) }
    }
}

@Serializable
data class DungeonRunState(
    val runId: String,
    val seed: Long,
    val weekIndex: Int,
    val bossId: String? = null,
    val currentNodeId: String,
    val visitedNodeIds: List<String>,
    val availableSteps: Int = 0,
    val lootCollectedCount: Int = 0,
    val isBossDefeated: Boolean = false,
    val startedAtEpochMs: Long,
    val skillPointsEarned: Int = 0,
    val graphJson: String? = null
) {
    val visitedSet: Set<String>
        get() = visitedNodeIds.toSet()

    val nodesTraversedCount: Int
        get() = (visitedNodeIds.distinct().size - 1).coerceAtLeast(0)
}

data class DungeonMoveResult(
    val updatedRun: DungeonRunState,
    val enteredNode: DungeonNode,
    val stepsSpent: Int,
    val lootAwarded: Boolean,
    val bonusSkillPointAwarded: Int,
    val unlockedStoryBeacon: Boolean,
    val critShrineActivated: Boolean,
    val restCampVisited: Boolean
)
