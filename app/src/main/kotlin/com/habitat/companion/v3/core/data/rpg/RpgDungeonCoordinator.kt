package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonFloorGraph
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonGraphGenerator
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveRecord
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveResult
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMovementEngine
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonRoomHookOutcome
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonStaminaGrantResult
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonStaminaSource
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonStateSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/**
 * Process-scoped Wave 10C Dungeon Coordinator subscribing directly to [HabitatEventBus]
 * (zero edits to `HabitatSpokeCoordinator`, `RpgCoreCoordinator`, or `RpgBossCoordinator`).
 *
 * Guarantees:
 * - **Opt-In Gate:** Strictly no-ops while `HabitatModuleId.RPG_ENGINE` is `false`.
 * - **Zero Time Bank side effects:** Move Points come solely from real-world Habitat events
 *   and bounded starter stamina on Act entry.
 * - **Mid-Act Preservation:** Weekly `BossDefeated` events keep the player's current floor
 *   intact; a new floor generates ONLY when `(currentActIndex, prestigeCycle)` actually advances.
 * - **Loop-Free:** Emits `DungeonMoved` and `DungeonNodeTriggered` only.
 */
class RpgDungeonCoordinator(
    private val preferencesStore: DungeonPreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val bossActCycleProvider: () -> Pair<Int, Int>,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    autoStartListener: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val effectiveDungeonConfigProvider: (DungeonConfig) -> DungeonConfig = { it }
) {
    private val actionMutex = Mutex()

    val snapshot: StateFlow<DungeonStateSnapshot> = preferencesStore.state
        .map { persisted -> buildSnapshotFrom(persisted) }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = DungeonMovementEngine.buildSnapshot(
                actIndex = 1,
                prestigeCycle = 0,
                graph = null,
                currentNodeId = null,
                movePointsBalance = 0,
                pendingTrigger = null,
                moveHistory = emptyList()
            )
        )

    val syntheticSnapshot: StateFlow<DungeonStateSnapshot> = preferencesStore.syntheticState
        .map { persisted -> buildSnapshotFrom(persisted) }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = DungeonMovementEngine.buildSnapshot(
                actIndex = 1,
                prestigeCycle = 0,
                graph = null,
                currentNodeId = null,
                movePointsBalance = 0,
                pendingTrigger = null,
                moveHistory = emptyList()
            )
        )

    init {
        if (autoStartListener) {
            scope.launch {
                eventBus.events.collect { event ->
                    handleEvent(event)
                }
            }
        }
    }

    suspend fun ensureFloorInitialized(): DungeonFloorGraph? = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock null
        val (actIndex, prestigeCycle) = bossActCycleProvider()
        preferencesStore.mutateAtomically { current ->
            ensureFloorInState(current, actIndex, prestigeCycle)
        }
    }

    suspend fun handleEvent(event: HabitatEvent): DungeonStaminaGrantResult {
        if (!isRpgEnabledProvider()) return DungeonStaminaGrantResult.SkippedDisabled
        val zoneId = zoneIdProvider()
        val localDateIso = localDateIsoFor(event.timestampEpochMs, zoneId)

        return when (event) {
            is HabitatEvent.TaskCompleted -> grantFromSource(
                source = DungeonStaminaSource.TASK_COMPLETE,
                referenceId = "dungeon_mp:task:${event.taskId}"
            )

            is HabitatEvent.StudyProofEvaluated -> {
                if (!event.approved) return DungeonStaminaGrantResult.SkippedDisabled
                val key = event.taskId?.takeIf { it.isNotBlank() } ?: event.timestampEpochMs.toString()
                grantFromSource(
                    source = DungeonStaminaSource.STUDY_PROOF_PASS,
                    referenceId = "dungeon_mp:study_proof:$key"
                )
            }

            is HabitatEvent.AnkiStageCleared -> {
                val normalized = event.stageId.trim().uppercase()
                val source = when (normalized) {
                    "S1", "1", "STAGE1", "STAGE_1" -> DungeonStaminaSource.ANKI_STAGE1
                    "S2", "2", "STAGE2", "STAGE_2" -> DungeonStaminaSource.ANKI_STAGE2
                    else -> return DungeonStaminaGrantResult.SkippedDisabled
                }
                val suffix = if (source == DungeonStaminaSource.ANKI_STAGE1) "s1" else "s2"
                grantFromSource(
                    source = source,
                    referenceId = "dungeon_mp:anki:$localDateIso:$suffix"
                )
            }

            is HabitatEvent.WorkoutSynced -> grantFromSource(
                source = DungeonStaminaSource.WORKOUT_SYNC,
                referenceId = "dungeon_mp:workout:${event.sessionId}"
            )

            is HabitatEvent.GymPrLogged -> grantFromSource(
                source = DungeonStaminaSource.GYM_PR,
                referenceId = "dungeon_mp:gym_pr:${event.sessionId}"
            )

            is HabitatEvent.CronometerTargetReached -> grantFromSource(
                source = DungeonStaminaSource.CRONOMETER_TARGET,
                referenceId = "dungeon_mp:cronometer:$localDateIso:${event.targetKey}"
            )

            is HabitatEvent.BossDefeated -> {
                handleActAdvanceIfNeeded()
                DungeonStaminaGrantResult.SkippedDisabled
            }

            else -> DungeonStaminaGrantResult.SkippedDisabled
        }
    }

    suspend fun grantFromSource(
        source: DungeonStaminaSource,
        referenceId: String,
        pointsOverride: Int? = null
    ): DungeonStaminaGrantResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock DungeonStaminaGrantResult.SkippedDisabled
        val (actIndex, prestigeCycle) = bossActCycleProvider()
        preferencesStore.mutateAtomically { current ->
            val (withFloor, _) = ensureFloorInState(current, actIndex, prestigeCycle)
            val points = (pointsOverride ?: withFloor.config.movePointsFor(source)).coerceAtLeast(0)
            val result = DungeonMovementEngine.grantMovePoints(
                currentBalance = withFloor.movePointsBalance,
                rawPoints = points,
                referenceId = referenceId,
                seenRefs = withFloor.seenStaminaRefs,
                config = withFloor.config
            )
            if (result is DungeonStaminaGrantResult.Granted) {
                val cleanRef = referenceId.trim()
                val nextSeen = if (cleanRef.isNotEmpty()) withFloor.seenStaminaRefs + cleanRef else withFloor.seenStaminaRefs
                withFloor.copy(
                    movePointsBalance = result.newBalance,
                    seenStaminaRefs = nextSeen
                ) to result
            } else {
                withFloor to result
            }
        }
    }

    suspend fun moveTo(
        targetNodeId: String,
        nowEpochMs: Long = nowEpochMsProvider(),
        requireEncounterResolved: Boolean = true
    ): DungeonMoveResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock DungeonMoveResult.Disabled
        val (actIndex, prestigeCycle) = bossActCycleProvider()
        var graphIdForEvent: String? = null
        val outcome = preferencesStore.mutateAtomically { current ->
            val (withFloor, _) = ensureFloorInState(current, actIndex, prestigeCycle)
            graphIdForEvent = withFloor.activeGraph?.graphId
            val result = DungeonMovementEngine.attemptMove(
                graph = withFloor.activeGraph,
                currentNodeId = withFloor.currentNodeId,
                movePointsBalance = withFloor.movePointsBalance,
                pendingTrigger = withFloor.pendingTrigger,
                targetNodeId = targetNodeId,
                nowEpochMs = nowEpochMs,
                config = withFloor.config,
                requireEncounterResolved = requireEncounterResolved
            )
            if (result is DungeonMoveResult.Moved) {
                val record = DungeonMoveRecord(
                    referenceId = "move:${withFloor.activeGraph?.graphId}:${result.fromNodeId}->${result.toNodeId}:$nowEpochMs",
                    fromNodeId = result.fromNodeId,
                    toNodeId = result.toNodeId,
                    movePointsSpent = withFloor.config.sanitized().moveCostPerStep,
                    epochMs = nowEpochMs
                )
                withFloor.copy(
                    activeGraph = result.updatedGraph,
                    currentNodeId = result.toNodeId,
                    movePointsBalance = result.remainingMovePoints,
                    pendingTrigger = result.pendingTrigger,
                    moveHistory = withFloor.moveHistory + record
                ) to result
            } else {
                withFloor to result
            }
        }

        if (outcome is DungeonMoveResult.Moved && graphIdForEvent != null) {
            eventBus.tryEmit(
                HabitatEvent.DungeonMoved(
                    graphId = graphIdForEvent!!,
                    fromNodeId = outcome.fromNodeId,
                    toNodeId = outcome.toNodeId,
                    nodeTypeName = outcome.enteredNode.type.name,
                    remainingMovePoints = outcome.remainingMovePoints,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
            outcome.pendingTrigger?.let { trig ->
                eventBus.tryEmit(
                    HabitatEvent.DungeonNodeTriggered(
                        graphId = graphIdForEvent!!,
                        nodeId = trig.nodeId,
                        nodeTypeName = trig.nodeType.name,
                        rewardSeed = trig.rewardSeed,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.DUNGEON
                    )
                )
            }
        }
        outcome
    }

    /**
     * Lightweight Wave 10C handler for `SHRINE_REST`: restores `shrineHealPercent` of `maxHp`
     * strictly once per node via `RpgCoreCoordinator.awardCustom(HP_HEAL)`.
     */
    suspend fun resolveShrineRest(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DungeonRoomHookOutcome = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock DungeonRoomHookOutcome.Disabled
        val state = preferencesStore.currentState()
        val graph = state.activeGraph ?: return@withLock DungeonRoomHookOutcome.Skipped("No active floor.")
        val trigger = state.pendingTrigger ?: return@withLock DungeonRoomHookOutcome.Skipped("No pending room trigger.")
        if (trigger.resolved || trigger.nodeType != DungeonNodeType.SHRINE_REST) {
            return@withLock DungeonRoomHookOutcome.Skipped("Pending room is not an unresolved SHRINE_REST.")
        }

        val maxHp = rpgCoreCoordinator.snapshot.value.maxHp
        val healAmount = DungeonMovementEngine.computeShrineHealAmount(
            maxHp,
            effectiveDungeonConfigProvider(state.config)
        )
        val refId = "shrine:${graph.graphId}:${trigger.nodeId}"
        val award = rpgCoreCoordinator.awardCustom(
            type = RpgLedgerEntryType.HP_HEAL,
            baseXp = 0,
            baseGold = 0,
            hpDelta = healAmount,
            manaDelta = 0,
            referenceId = refId,
            note = "Dungeon Shrine rest",
            applyMultipliers = false,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        if (award is RpgAwardResult.Applied || award is RpgAwardResult.SkippedDuplicate) {
            preferencesStore.mutateAtomically { current ->
                val curGraph = current.activeGraph ?: return@mutateAtomically current to Unit
                val (updatedGraph, updatedTrigger) = DungeonMovementEngine.resolvePendingTrigger(
                    graph = curGraph,
                    pendingTrigger = current.pendingTrigger,
                    markCleared = true
                )
                current.copy(activeGraph = updatedGraph, pendingTrigger = updatedTrigger) to Unit
            }
            DungeonRoomHookOutcome.Applied(trigger.nodeId, DungeonNodeType.SHRINE_REST, healAmount, refId)
        } else {
            DungeonRoomHookOutcome.Skipped("RPG Core skipped shrine heal.")
        }
    }

    /**
     * Lightweight Wave 10C handler for `TRAP_HAZARD`: deals non-lethal HP sting (`>= 1 HP` left)
     * strictly once per node via `RpgCoreCoordinator.awardCustom(HP_DAMAGE)`.
     */
    suspend fun resolveTrapHazard(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): DungeonRoomHookOutcome = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock DungeonRoomHookOutcome.Disabled
        val state = preferencesStore.currentState()
        val graph = state.activeGraph ?: return@withLock DungeonRoomHookOutcome.Skipped("No active floor.")
        val trigger = state.pendingTrigger ?: return@withLock DungeonRoomHookOutcome.Skipped("No pending room trigger.")
        if (trigger.resolved || trigger.nodeType != DungeonNodeType.TRAP_HAZARD) {
            return@withLock DungeonRoomHookOutcome.Skipped("Pending room is not an unresolved TRAP_HAZARD.")
        }

        val rpgSnap = rpgCoreCoordinator.snapshot.value
        val sting = DungeonMovementEngine.computeSafeTrapDamage(
            rpgSnap.currentHp,
            rpgSnap.maxHp,
            effectiveDungeonConfigProvider(state.config)
        )
        val refId = "trap:${graph.graphId}:${trigger.nodeId}"
        if (sting > 0) {
            val award = rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.HP_DAMAGE,
                baseXp = 0,
                baseGold = 0,
                hpDelta = -sting,
                manaDelta = 0,
                referenceId = refId,
                note = "Dungeon trap hazard",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (award !is RpgAwardResult.Applied && award !is RpgAwardResult.SkippedDuplicate) {
                return@withLock DungeonRoomHookOutcome.Skipped("RPG Core skipped trap damage.")
            }
        }
        preferencesStore.mutateAtomically { current ->
            val curGraph = current.activeGraph ?: return@mutateAtomically current to Unit
            val (updatedGraph, updatedTrigger) = DungeonMovementEngine.resolvePendingTrigger(
                graph = curGraph,
                pendingTrigger = current.pendingTrigger,
                markCleared = true
            )
            current.copy(activeGraph = updatedGraph, pendingTrigger = updatedTrigger) to Unit
        }
        DungeonRoomHookOutcome.Applied(trigger.nodeId, DungeonNodeType.TRAP_HAZARD, -sting, refId)
    }

    /**
     * Clean handoff hook for Wave 10D (`COMBAT`, `CRITTER`, `ACT_BOSS_GATE`) and
     * Wave 10F (`TREASURE_CHEST`, `SHOP`) to mark a pending room encounter resolved.
     */
    suspend fun resolvePendingRoomHook(): DungeonRoomHookOutcome = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock DungeonRoomHookOutcome.Disabled
        preferencesStore.mutateAtomically { current ->
            val curGraph = current.activeGraph
                ?: return@mutateAtomically current to DungeonRoomHookOutcome.Skipped("No active floor.")
            val trigger = current.pendingTrigger
                ?: return@mutateAtomically current to DungeonRoomHookOutcome.Skipped("No pending room trigger.")
            if (trigger.resolved) {
                return@mutateAtomically current to DungeonRoomHookOutcome.Skipped("Pending room already resolved.")
            }
            val (updatedGraph, updatedTrigger) = DungeonMovementEngine.resolvePendingTrigger(
                graph = curGraph,
                pendingTrigger = trigger,
                markCleared = true
            )
            current.copy(activeGraph = updatedGraph, pendingTrigger = updatedTrigger) to
                DungeonRoomHookOutcome.ResolvedPending(trigger.nodeId, trigger.nodeType)
        }
    }

    /**
     * Advances to a fresh procedural floor ONLY if `(actIndex, prestigeCycle)` changed;
     * weekly boss defeats mid-Act preserve the player's exact position and progress.
     */
    suspend fun handleActAdvanceIfNeeded(): Boolean = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock false
        val (actIndex, prestigeCycle) = bossActCycleProvider()
        preferencesStore.mutateAtomically { current ->
            val existing = current.activeGraph
            if (existing == null) {
                val (initialized, _) = ensureFloorInState(current, actIndex, prestigeCycle)
                return@mutateAtomically initialized to true
            }
            if (existing.actIndex == actIndex && existing.prestigeCycle == prestigeCycle) {
                return@mutateAtomically current to false
            }
            val completedKey = "act${existing.actIndex}_c${existing.prestigeCycle}"
            val nextGraph = DungeonGraphGenerator.generate(
                actIndex = actIndex,
                prestigeCycle = prestigeCycle,
                config = current.config
            )
            val toppedStamina = maxOf(current.movePointsBalance, current.config.sanitized().starterMovePointsPerAct)
                .coerceAtMost(current.config.sanitized().maxStoredMovePoints)
            current.copy(
                activeGraph = nextGraph,
                currentNodeId = nextGraph.startNodeId,
                movePointsBalance = toppedStamina,
                pendingTrigger = null,
                completedFloorKeys = current.completedFloorKeys + completedKey
            ) to true
        }
    }

    suspend fun updateConfig(config: DungeonConfig) {
        preferencesStore.updateConfig(config)
    }

    suspend fun resetDungeonProgress() {
        preferencesStore.resetDungeonProgress()
    }

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun simulateDungeonGenerate(
        actIndex: Int = 1,
        prestigeCycle: Int = 0
    ): DevLabActionResult {
        val graph = preferencesStore.mutateSynthetic { current ->
            val generated = DungeonGraphGenerator.generate(actIndex, prestigeCycle, config = current.config)
            current.copy(
                activeGraph = generated,
                currentNodeId = generated.startNodeId,
                movePointsBalance = current.config.sanitized().starterMovePointsPerAct,
                pendingTrigger = null,
                moveHistory = emptyList()
            ) to generated
        }
        return DevLabActionResult.Success(
            summary = "Generated synthetic dungeon ${graph.graphId} (${graph.nodes.size} nodes, ${graph.edges.size} edges)",
            details = mapOf(
                "graphId" to graph.graphId,
                "nodes" to graph.nodes.size.toString(),
                "edges" to graph.edges.size.toString(),
                "floorTiers" to graph.floorTiers.toString()
            )
        )
    }

    suspend fun simulateDungeonGrantMovePoints(
        points: Int = 3,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val res = preferencesStore.mutateSynthetic { current ->
            val active = current.activeGraph ?: DungeonGraphGenerator.generate(1, 0, config = current.config)
            val base = if (current.activeGraph == null) {
                current.copy(activeGraph = active, currentNodeId = active.startNodeId)
            } else current
            val grant = DungeonMovementEngine.grantMovePoints(
                currentBalance = base.movePointsBalance,
                rawPoints = points,
                referenceId = "devlab:mp:$nowEpochMs:${base.seenStaminaRefs.size}",
                seenRefs = base.seenStaminaRefs,
                config = base.config
            )
            if (grant is DungeonStaminaGrantResult.Granted) {
                base.copy(movePointsBalance = grant.newBalance) to grant
            } else {
                base to grant
            }
        }
        return when (res) {
            is DungeonStaminaGrantResult.Granted -> DevLabActionResult.Success(
                summary = "Synthetic stamina +${res.addedPoints} MP (balance=${res.newBalance}, cappedLoss=${res.cappedLoss})",
                details = mapOf(
                    "addedPoints" to res.addedPoints.toString(),
                    "balance" to res.newBalance.toString(),
                    "cappedLoss" to res.cappedLoss.toString()
                )
            )
            else -> DevLabActionResult.Failed("Unable to grant synthetic move points.")
        }
    }

    suspend fun simulateDungeonStep(
        targetNodeId: String? = null,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val move = preferencesStore.mutateSynthetic { current ->
            val graph = current.activeGraph ?: DungeonGraphGenerator.generate(1, 0, config = current.config)
            val base = if (current.activeGraph == null) {
                current.copy(
                    activeGraph = graph,
                    currentNodeId = graph.startNodeId,
                    movePointsBalance = current.config.sanitized().starterMovePointsPerAct
                )
            } else current
            val chosenTarget = targetNodeId ?: base.activeGraph
                ?.nodeById(base.currentNodeId.orEmpty())
                ?.nextNodeIds
                ?.firstOrNull()
                ?: return@mutateSynthetic base to DungeonMoveResult.BossGateAlreadyReached
            val res = DungeonMovementEngine.attemptMove(
                graph = base.activeGraph,
                currentNodeId = base.currentNodeId,
                movePointsBalance = base.movePointsBalance,
                pendingTrigger = base.pendingTrigger,
                targetNodeId = chosenTarget,
                nowEpochMs = nowEpochMs,
                config = base.config,
                requireEncounterResolved = true
            )
            if (res is DungeonMoveResult.Moved) {
                base.copy(
                    activeGraph = res.updatedGraph,
                    currentNodeId = res.toNodeId,
                    movePointsBalance = res.remainingMovePoints,
                    pendingTrigger = res.pendingTrigger
                ) to res
            } else {
                base to res
            }
        }
        return when (move) {
            is DungeonMoveResult.Moved -> DevLabActionResult.Success(
                summary = "Synthetic step ${move.fromNodeId} -> ${move.toNodeId} (${move.enteredNode.type.name}, MP=${move.remainingMovePoints})",
                details = mapOf(
                    "toNodeId" to move.toNodeId,
                    "nodeType" to move.enteredNode.type.name,
                    "remainingMp" to move.remainingMovePoints.toString()
                )
            )
            else -> DevLabActionResult.Failed("Synthetic step blocked: $move")
        }
    }

    suspend fun simulateDungeonResolvePendingRoom(): DevLabActionResult {
        val resolved = preferencesStore.mutateSynthetic { current ->
            val graph = current.activeGraph ?: return@mutateSynthetic current to null
            val pending = current.pendingTrigger ?: return@mutateSynthetic current to null
            val (nextGraph, nextPending) = DungeonMovementEngine.resolvePendingTrigger(graph, pending, markCleared = true)
            current.copy(activeGraph = nextGraph, pendingTrigger = nextPending) to nextPending
        } ?: return DevLabActionResult.Failed("No synthetic pending room to resolve.")
        return DevLabActionResult.Success(
            summary = "Resolved synthetic room ${resolved.nodeId} (${resolved.nodeType.name})",
            details = mapOf("nodeId" to resolved.nodeId, "nodeType" to resolved.nodeType.name)
        )
    }

    suspend fun clearSyntheticDungeonState(): Int = preferencesStore.clearSyntheticDungeonState()

    private fun ensureFloorInState(
        current: DungeonPersistedState,
        actIndex: Int,
        prestigeCycle: Int
    ): Pair<DungeonPersistedState, DungeonFloorGraph?> {
        if (current.activeGraph != null) {
            val nodeId = current.currentNodeId ?: current.activeGraph.startNodeId
            val updated = if (current.currentNodeId == null) current.copy(currentNodeId = nodeId) else current
            return updated to current.activeGraph
        }
        val generated = DungeonGraphGenerator.generate(
            actIndex = actIndex,
            prestigeCycle = prestigeCycle,
            config = current.config
        )
        val starterMp = current.config.sanitized().starterMovePointsPerAct
        val initialized = current.copy(
            activeGraph = generated,
            currentNodeId = generated.startNodeId,
            movePointsBalance = maxOf(current.movePointsBalance, starterMp)
                .coerceAtMost(current.config.sanitized().maxStoredMovePoints),
            pendingTrigger = null
        )
        return initialized to generated
    }

    private fun buildSnapshotFrom(persisted: DungeonPersistedState): DungeonStateSnapshot {
        val (actIndex, prestigeCycle) = bossActCycleProvider()
        return DungeonMovementEngine.buildSnapshot(
            actIndex = persisted.activeGraph?.actIndex ?: actIndex,
            prestigeCycle = persisted.activeGraph?.prestigeCycle ?: prestigeCycle,
            graph = persisted.activeGraph,
            currentNodeId = persisted.currentNodeId,
            movePointsBalance = persisted.movePointsBalance,
            pendingTrigger = persisted.pendingTrigger,
            moveHistory = persisted.moveHistory,
            config = persisted.config,
            requireEncounterResolved = true
        )
    }

    private fun localDateIsoFor(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
}
