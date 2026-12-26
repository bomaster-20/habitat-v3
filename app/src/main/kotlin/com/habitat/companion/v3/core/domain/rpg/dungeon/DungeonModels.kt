package com.habitat.companion.v3.core.domain.rpg.dungeon

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Wave 10C procedural dungeon graph, fog-of-war, stamina, and movement models.
 * Isolated under `core.domain.rpg.dungeon` so existing Slice 5C `DungeonMapModels.kt`
 * remains untouched and compiling.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
@Serializable
enum class DungeonNodeType {
    START,
    COMBAT,
    CRITTER,
    TREASURE_CHEST,
    SHRINE_REST,
    SHOP,
    TRAP_HAZARD,
    ACT_BOSS_GATE
}

@Serializable
enum class DungeonFogState {
    HIDDEN,
    REVEALED,
    CURRENT,
    CLEARED,
    SKIPPED
}

@Serializable
enum class DungeonStaminaSource {
    TASK_COMPLETE,
    DAILY_HABIT,
    GOAL_HIGH_LEVERAGE,
    STUDY_PROOF_PASS,
    ANKI_STAGE1,
    ANKI_STAGE2,
    WORKOUT_SYNC,
    GYM_PR,
    CRONOMETER_TARGET,
    MANUAL_DEV
}

@Serializable
data class DungeonConfig(
    val floorTiers: Int = 7,
    val minNodesPerBranchTier: Int = 2,
    val maxNodesPerBranchTier: Int = 4,
    val starterMovePointsPerAct: Int = 2,
    val maxStoredMovePoints: Int = 12,
    val moveCostPerStep: Int = 1,
    val shrineHealPercent: Int = 25,
    val trapDamagePercent: Int = 10,
    val bossGateRequiresClearedPreviousTier: Boolean = true,
    val taskCompleteMovePoints: Int = 1,
    val dailyHabitMovePoints: Int = 1,
    val goalHighLeverageMovePoints: Int = 2,
    val studyProofPassMovePoints: Int = 2,
    val ankiStage1MovePoints: Int = 2,
    val ankiStage2MovePoints: Int = 1,
    val workoutSyncMovePoints: Int = 2,
    val gymPrMovePoints: Int = 1,
    val cronometerTargetMovePoints: Int = 1
) {
    fun movePointsFor(source: DungeonStaminaSource): Int = when (source) {
        DungeonStaminaSource.TASK_COMPLETE -> taskCompleteMovePoints
        DungeonStaminaSource.DAILY_HABIT -> dailyHabitMovePoints
        DungeonStaminaSource.GOAL_HIGH_LEVERAGE -> goalHighLeverageMovePoints
        DungeonStaminaSource.STUDY_PROOF_PASS -> studyProofPassMovePoints
        DungeonStaminaSource.ANKI_STAGE1 -> ankiStage1MovePoints
        DungeonStaminaSource.ANKI_STAGE2 -> ankiStage2MovePoints
        DungeonStaminaSource.WORKOUT_SYNC -> workoutSyncMovePoints
        DungeonStaminaSource.GYM_PR -> gymPrMovePoints
        DungeonStaminaSource.CRONOMETER_TARGET -> cronometerTargetMovePoints
        DungeonStaminaSource.MANUAL_DEV -> 1
    }

    fun sanitized(): DungeonConfig {
        val tiers = floorTiers.coerceIn(MIN_FLOOR_TIERS, MAX_FLOOR_TIERS)
        val minN = minNodesPerBranchTier.coerceIn(2, 4)
        val maxN = maxNodesPerBranchTier.coerceIn(minN, 4)
        val maxMp = maxStoredMovePoints.coerceIn(1, 50)
        return copy(
            floorTiers = tiers,
            minNodesPerBranchTier = minN,
            maxNodesPerBranchTier = maxN,
            starterMovePointsPerAct = starterMovePointsPerAct.coerceIn(0, maxMp),
            maxStoredMovePoints = maxMp,
            moveCostPerStep = moveCostPerStep.coerceIn(1, maxMp),
            shrineHealPercent = shrineHealPercent.coerceIn(0, 100),
            trapDamagePercent = trapDamagePercent.coerceIn(0, 50),
            taskCompleteMovePoints = taskCompleteMovePoints.coerceAtLeast(0),
            dailyHabitMovePoints = dailyHabitMovePoints.coerceAtLeast(0),
            goalHighLeverageMovePoints = goalHighLeverageMovePoints.coerceAtLeast(0),
            studyProofPassMovePoints = studyProofPassMovePoints.coerceAtLeast(0),
            ankiStage1MovePoints = ankiStage1MovePoints.coerceAtLeast(0),
            ankiStage2MovePoints = ankiStage2MovePoints.coerceAtLeast(0),
            workoutSyncMovePoints = workoutSyncMovePoints.coerceAtLeast(0),
            gymPrMovePoints = gymPrMovePoints.coerceAtLeast(0),
            cronometerTargetMovePoints = cronometerTargetMovePoints.coerceAtLeast(0)
        )
    }

    companion object {
        const val MIN_FLOOR_TIERS = 5
        const val MAX_FLOOR_TIERS = 12
    }
}

@Serializable
data class DungeonNode(
    val nodeId: String,
    val tier: Int,
    val lane: Int,
    val normalizedX: Double,
    val normalizedY: Double,
    val type: DungeonNodeType,
    val label: String,
    val fogState: DungeonFogState,
    val nextNodeIds: List<String>,
    val prevNodeIds: List<String>,
    val encounterResolved: Boolean,
    val rewardSeed: Long
)

@Serializable
data class DungeonEdge(
    val fromNodeId: String,
    val toNodeId: String
)

@Serializable
data class DungeonFloorGraph(
    val graphId: String,
    val actIndex: Int,
    val prestigeCycle: Int,
    val seed: Long,
    val nodes: List<DungeonNode>,
    val edges: List<DungeonEdge>,
    val startNodeId: String,
    val bossGateNodeId: String,
    val floorTiers: Int
) {
    fun nodeById(nodeId: String): DungeonNode? = nodes.firstOrNull { it.nodeId == nodeId }

    fun nodesAtTier(tier: Int): List<DungeonNode> =
        nodes.filter { it.tier == tier }.sortedBy { it.lane }
}

/**
 * Clean handoff hook for Wave 10D (Combat, Critters, Permadeath) and Wave 10F (Shop, Chests).
 */
@Serializable
data class PendingNodeTrigger(
    val nodeId: String,
    val nodeType: DungeonNodeType,
    val rewardSeed: Long,
    val actIndex: Int,
    val prestigeCycle: Int,
    val triggeredAtEpochMs: Long,
    val resolved: Boolean = false
)

@Serializable
data class DungeonMoveRecord(
    val referenceId: String,
    val fromNodeId: String,
    val toNodeId: String,
    val movePointsSpent: Int,
    val epochMs: Long
)

sealed interface DungeonMoveResult {
    data class Moved(
        val fromNodeId: String,
        val toNodeId: String,
        val enteredNode: DungeonNode,
        val remainingMovePoints: Int,
        val pendingTrigger: PendingNodeTrigger?,
        val updatedGraph: DungeonFloorGraph
    ) : DungeonMoveResult

    data class InsufficientMovePoints(val available: Int, val required: Int) : DungeonMoveResult
    data class InvalidTargetNotAdjacent(val currentNodeId: String, val targetNodeId: String) : DungeonMoveResult
    data class CurrentNodeEncounterPending(val currentNodeId: String, val pendingType: DungeonNodeType) : DungeonMoveResult
    data object BossGateAlreadyReached : DungeonMoveResult
    data class NodeNotFound(val targetNodeId: String) : DungeonMoveResult
    data object Disabled : DungeonMoveResult
}

sealed interface DungeonStaminaGrantResult {
    data class Granted(
        val addedPoints: Int,
        val newBalance: Int,
        val cappedLoss: Int
    ) : DungeonStaminaGrantResult

    data class SkippedDuplicate(val referenceId: String) : DungeonStaminaGrantResult
    data object SkippedDisabled : DungeonStaminaGrantResult
}

data class DungeonStateSnapshot(
    val actIndex: Int,
    val prestigeCycle: Int,
    val graph: DungeonFloorGraph?,
    val currentNodeId: String?,
    val movePointsBalance: Int,
    val maxStoredMovePoints: Int,
    val visitedNodeCount: Int,
    val clearedNodeCount: Int,
    val totalNodeCount: Int,
    val progressPercent: Int,
    val pendingTrigger: PendingNodeTrigger?,
    val bossGateReached: Boolean,
    val moveHistory: List<DungeonMoveRecord>,
    val canMoveToNodeIds: Set<String>
)

sealed interface DungeonRoomHookOutcome {
    data class Applied(
        val nodeId: String,
        val nodeType: DungeonNodeType,
        val deltaHp: Int,
        val referenceId: String
    ) : DungeonRoomHookOutcome

    data class ResolvedPending(
        val nodeId: String,
        val nodeType: DungeonNodeType
    ) : DungeonRoomHookOutcome

    data class Skipped(val reason: String) : DungeonRoomHookOutcome
    data object Disabled : DungeonRoomHookOutcome
}
