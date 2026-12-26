package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.combat.CombatAction
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatEngine
import com.habitat.companion.v3.core.domain.rpg.combat.CombatHistoryRecord
import com.habitat.companion.v3.core.domain.rpg.combat.CombatSessionState
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.CombatTurnResult
import com.habitat.companion.v3.core.domain.rpg.combat.DownedRecoveryStatus
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathCheckResult
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathEngine
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathSnapshot
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/**
 * Process-scoped Wave 10D Combat, Critter & 2-Day Permadeath Coordinator subscribing
 * directly to [HabitatEventBus].
 *
 * Guarantees:
 * - **Opt-In Gate:** Strictly no-ops while `HabitatModuleId.RPG_ENGINE` is `false`.
 * - **Single Owner for Boss Time Bank Bounties:** `ACT_BOSS_GATE` guardians award standard
 *   combat XP/Gold and clear the gate node ONLY — never calls `TimeBankRepository`.
 * - **Non-Destructive 48h Permadeath:** Never touches XP/Level, defeated Bosses, real Time Bank
 *   minutes, or spoke history; only resets the dungeon floor + capped Gold fee (`25%`, max `100`).
 * - **Loop-Free:** Emits `CombatResolved` and `PermadeathStateChanged` only.
 */
class RpgCombatCoordinator(
    private val preferencesStore: CombatPreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val rpgDungeonCoordinator: RpgDungeonCoordinator,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    autoStartListener: Boolean = true,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val effectiveCombatConfigProvider: (CombatConfig) -> CombatConfig = { it }
) {
    private val actionMutex = Mutex()

    val state: StateFlow<CombatPersistedState> = preferencesStore.state
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = CombatPersistedState()
        )

    val syntheticState: StateFlow<CombatPersistedState> = preferencesStore.syntheticState
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = CombatPersistedState()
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

    suspend fun handleEvent(event: HabitatEvent) {
        if (!isRpgEnabledProvider()) return
        val localDateIso = localDateIsoFor(event.timestampEpochMs, zoneIdProvider())

        when (event) {
            is HabitatEvent.DungeonNodeTriggered -> {
                val nodeType = DungeonNodeType.entries.firstOrNull { it.name == event.nodeTypeName } ?: return
                if (nodeType !in CombatEngine.combatNodeTypes) return
                val dungeonSnap = rpgDungeonCoordinator.snapshot.value
                val actIndex = dungeonSnap.actIndex
                val prestigeCycle = dungeonSnap.prestigeCycle
                startEncounterInternal(
                    trigger = PendingNodeTrigger(
                        nodeId = event.nodeId,
                        nodeType = nodeType,
                        rewardSeed = event.rewardSeed,
                        actIndex = actIndex,
                        prestigeCycle = prestigeCycle,
                        triggeredAtEpochMs = event.timestampEpochMs,
                        resolved = false
                    ),
                    graphId = event.graphId,
                    nowEpochMs = event.timestampEpochMs
                )
            }

            is HabitatEvent.RpgStatsChanged -> {
                val hero = rpgCoreCoordinator.snapshot.value
                if (hero.isDowned || hero.currentHp <= 0) {
                    markHeroDowned(event.timestampEpochMs)
                }
            }

            is HabitatEvent.TaskCompleted ->
                recordRecoveryIfDowned("recovery:task:${event.taskId}", event.timestampEpochMs)

            is HabitatEvent.StudyProofEvaluated -> {
                if (!event.approved) return
                val key = event.taskId?.takeIf { it.isNotBlank() } ?: event.timestampEpochMs.toString()
                recordRecoveryIfDowned("recovery:study_proof:$key", event.timestampEpochMs)
            }

            is HabitatEvent.AnkiStageCleared ->
                recordRecoveryIfDowned("recovery:anki:$localDateIso:${event.stageId.trim().lowercase()}", event.timestampEpochMs)

            is HabitatEvent.WorkoutSynced ->
                recordRecoveryIfDowned("recovery:workout:${event.sessionId}", event.timestampEpochMs)

            is HabitatEvent.CronometerTargetReached ->
                recordRecoveryIfDowned("recovery:cronometer:$localDateIso:${event.targetKey}", event.timestampEpochMs)

            else -> Unit
        }
    }

    suspend fun startPendingEncounter(nowEpochMs: Long = nowEpochMsProvider()): CombatSessionState? {
        if (!isRpgEnabledProvider()) return null
        val dungeonSnap = rpgDungeonCoordinator.snapshot.value
        val graph = dungeonSnap.graph ?: return null
        val trigger = dungeonSnap.pendingTrigger ?: return null
        if (trigger.resolved || trigger.nodeType !in CombatEngine.combatNodeTypes) return null
        return startEncounterInternal(trigger, graph.graphId, nowEpochMs)
    }

    suspend fun performAction(
        action: CombatAction,
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): CombatTurnResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock CombatTurnResult.Disabled
        val turnResult = preferencesStore.mutateAtomically { current ->
            val res = CombatEngine.executeTurn(
                session = current.activeSession,
                action = action,
                config = effectiveCombatConfigProvider(current.config),
                nowEpochMs = nowEpochMs
            )
            if (res is CombatTurnResult.Updated) {
                current.copy(activeSession = res.session) to res
            } else {
                current to res
            }
        }

        if (turnResult is CombatTurnResult.Updated && turnResult.session.status != CombatStatus.IN_PROGRESS) {
            settleFinishedCombatLocked(turnResult.session, nowEpochMs, zoneId)
        }
        turnResult
    }

    suspend fun evaluatePermadeathDeadline(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): PermadeathCheckResult = actionMutex.withLock {
        val current = preferencesStore.currentState()
        if (!isRpgEnabledProvider()) {
            return@withLock PermadeathCheckResult.NoActionNeeded(current.permadeathSnapshot)
        }
        val hero = rpgCoreCoordinator.snapshot.value
        val check = PermadeathEngine.evaluateDeadline(
            existing = current.permadeathSnapshot,
            goldBalance = hero.goldBalance,
            maxHp = hero.maxHp,
            nowEpochMs = nowEpochMs,
            config = effectiveCombatConfigProvider(current.config)
        )

        when (check) {
            is PermadeathCheckResult.PermadeathTriggered -> {
                val deadlineKey = current.permadeathSnapshot.deadlineEpochMs ?: nowEpochMs
                rpgCoreCoordinator.awardCustom(
                    type = RpgLedgerEntryType.HP_HEAL,
                    baseXp = 0,
                    baseGold = -check.goldFeeApplied,
                    hpDelta = check.hpToRestore,
                    manaDelta = 0,
                    referenceId = "permadeath:$deadlineKey",
                    note = "48h permadeath floor reset (fee ${check.goldFeeApplied} Gold)",
                    applyMultipliers = false,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId
                )
                preferencesStore.mutateAtomically { latest ->
                    latest.copy(
                        activeSession = null,
                        permadeathSnapshot = check.snapshot
                    ) to Unit
                }
                if (check.shouldResetDungeonFloor) {
                    rpgDungeonCoordinator.resetDungeonProgress()
                }
                eventBus.tryEmit(
                    HabitatEvent.PermadeathStateChanged(
                        statusName = check.snapshot.status.name,
                        recoveryProgress = 0,
                        recoveryRequired = check.snapshot.recoveryRequired,
                        goldFeeApplied = check.goldFeeApplied,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.DUNGEON
                    )
                )
            }
            is PermadeathCheckResult.NoActionNeeded -> {
                if (check.snapshot != current.permadeathSnapshot) {
                    preferencesStore.mutateAtomically { latest ->
                        latest.copy(permadeathSnapshot = check.snapshot) to Unit
                    }
                }
            }
            is PermadeathCheckResult.Revived -> Unit
        }
        check
    }

    suspend fun updateConfig(config: CombatConfig) {
        preferencesStore.updateConfig(config)
    }

    suspend fun resetCombatProgress() {
        preferencesStore.resetCombatProgress()
    }

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun simulateCombatStart(
        nodeType: DungeonNodeType = DungeonNodeType.COMBAT,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val safeType = if (nodeType in CombatEngine.combatNodeTypes) nodeType else DungeonNodeType.COMBAT
        val trigger = PendingNodeTrigger(
            nodeId = "devlab_node_${nowEpochMs % 10_000L}",
            nodeType = safeType,
            rewardSeed = nowEpochMs,
            actIndex = 1,
            prestigeCycle = 0,
            triggeredAtEpochMs = nowEpochMs
        )
        val started = preferencesStore.mutateSynthetic { current ->
            val session = CombatEngine.startEncounter(
                trigger = trigger,
                graphId = "devlab_graph",
                heroSnapshot = RpgCoreSnapshot.initial(),
                config = current.config,
                nowEpochMs = nowEpochMs
            )
            current.copy(activeSession = session) to session
        } ?: return DevLabActionResult.Failed("Unable to start synthetic combat.")
        return DevLabActionResult.Success(
            summary = "Started synthetic ${started.enemy.kind.name}: ${started.enemy.name} (${started.enemy.maxHp} HP)",
            details = mapOf(
                "sessionId" to started.sessionId,
                "enemyName" to started.enemy.name,
                "enemyHp" to started.enemy.maxHp.toString(),
                "relicShardHint" to started.enemy.relicShardHint.toString()
            )
        )
    }

    suspend fun simulateCombatTurn(
        action: CombatAction = CombatAction.ATTACK,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val res = preferencesStore.mutateSynthetic { current ->
            val outcome = CombatEngine.executeTurn(current.activeSession, action, current.config, nowEpochMs)
            if (outcome is CombatTurnResult.Updated) {
                val addedShards = if (outcome.session.status == CombatStatus.VICTORY) {
                    outcome.session.rewardBundle?.relicShardHint ?: 0
                } else 0
                current.copy(
                    activeSession = outcome.session,
                    pendingRelicShardsBanked = current.pendingRelicShardsBanked + addedShards
                ) to outcome
            } else {
                current to outcome
            }
        }
        return when (res) {
            is CombatTurnResult.Updated -> DevLabActionResult.Success(
                summary = "Synthetic ${action.name}: status=${res.session.status.name}, hero=${res.session.heroCurrentHp}/${res.session.heroMaxHp}, enemy=${res.session.enemy.currentHp}/${res.session.enemy.maxHp}",
                details = mapOf(
                    "status" to res.session.status.name,
                    "heroHp" to res.session.heroCurrentHp.toString(),
                    "enemyHp" to res.session.enemy.currentHp.toString()
                )
            )
            else -> DevLabActionResult.Failed("Synthetic combat turn rejected: $res")
        }
    }

    suspend fun simulateDownedRecoveryWindow(nowEpochMs: Long = nowEpochMsProvider()): DevLabActionResult {
        val snap = preferencesStore.mutateSynthetic { current ->
            val next = PermadeathEngine.onHeroDowned(0, current.permadeathSnapshot, nowEpochMs, current.config)
            current.copy(permadeathSnapshot = next) to next
        }
        return DevLabActionResult.Success(
            summary = "Synthetic 48h recovery window armed (${snap.recoveryProgress}/${snap.recoveryRequired} actions)",
            details = mapOf(
                "status" to snap.status.name,
                "deadlineEpochMs" to (snap.deadlineEpochMs?.toString() ?: "null")
            )
        )
    }

    suspend fun simulatePermadeathDeadlineCheck(
        advanceMs: Long = CombatConfig.DEFAULT_DOWNED_GRACE_WINDOW_MS + 1_000L,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val res = preferencesStore.mutateSynthetic { current ->
            val armed = if (current.permadeathSnapshot.status == DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW) {
                current.permadeathSnapshot
            } else {
                PermadeathEngine.onHeroDowned(0, current.permadeathSnapshot, nowEpochMs, current.config)
            }
            val check = PermadeathEngine.evaluateDeadline(
                existing = armed,
                goldBalance = 200,
                maxHp = 100,
                nowEpochMs = nowEpochMs + advanceMs,
                config = current.config
            )
            val nextSnap = when (check) {
                is PermadeathCheckResult.PermadeathTriggered -> check.snapshot
                is PermadeathCheckResult.Revived -> check.snapshot
                is PermadeathCheckResult.NoActionNeeded -> check.snapshot
            }
            current.copy(permadeathSnapshot = nextSnap) to check
        }
        return when (res) {
            is PermadeathCheckResult.PermadeathTriggered -> DevLabActionResult.Success(
                summary = "Synthetic permadeath triggered (fee=${res.goldFeeApplied} Gold, restore=${res.hpToRestore} HP, floorReset=${res.shouldResetDungeonFloor})",
                details = mapOf(
                    "goldFeeApplied" to res.goldFeeApplied.toString(),
                    "hpToRestore" to res.hpToRestore.toString(),
                    "floorReset" to res.shouldResetDungeonFloor.toString()
                )
            )
            else -> DevLabActionResult.Success("No synthetic permadeath triggered yet: $res")
        }
    }

    suspend fun clearSyntheticCombatState(): Int = preferencesStore.clearSyntheticCombatState()

    private suspend fun startEncounterInternal(
        trigger: PendingNodeTrigger,
        graphId: String,
        nowEpochMs: Long
    ): CombatSessionState? = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock null
        val refKey = "combat:$graphId:${trigger.nodeId}"
        preferencesStore.mutateAtomically { current ->
            if (refKey in current.seenCombatRefs) return@mutateAtomically current to null
            if (current.activeSession?.nodeId == trigger.nodeId && current.activeSession.status == CombatStatus.IN_PROGRESS) {
                return@mutateAtomically current to current.activeSession
            }
            val started = CombatEngine.startEncounter(
                trigger = trigger,
                graphId = graphId,
                heroSnapshot = rpgCoreCoordinator.snapshot.value,
                config = effectiveCombatConfigProvider(current.config),
                nowEpochMs = nowEpochMs
            ) ?: return@mutateAtomically current to null
            current.copy(activeSession = started) to started
        }
    }

    private suspend fun settleFinishedCombatLocked(
        session: CombatSessionState,
        nowEpochMs: Long,
        zoneId: ZoneId
    ) {
        val refId = "combat:${session.graphId}:${session.nodeId}"
        val reward = session.rewardBundle
        val xp = reward?.xpReward ?: 0
        val gold = reward?.goldReward ?: 0
        val shardHint = if (session.status == CombatStatus.VICTORY) (reward?.relicShardHint ?: 0) else 0

        // Apply net HP/Mana deltas plus any XP/Gold once via RpgCoreCoordinator.
        val entryType = when (session.status) {
            CombatStatus.VICTORY -> RpgLedgerEntryType.CHEST_REWARD
            CombatStatus.DEFEAT -> RpgLedgerEntryType.HP_DAMAGE
            else -> RpgLedgerEntryType.HP_DAMAGE
        }
        val hpDelta = when (session.status) {
            CombatStatus.DEFEAT -> session.netHeroHpDelta // drives hero to 0 HP
            else -> session.netHeroHpDelta
        }
        rpgCoreCoordinator.awardCustom(
            type = entryType,
            baseXp = xp,
            baseGold = gold,
            hpDelta = hpDelta,
            manaDelta = session.netHeroManaDelta,
            referenceId = refId,
            note = "Combat ${session.status.name}: ${session.enemy.name}",
            applyMultipliers = (xp > 0 || gold > 0),
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )

        val historyRecord = CombatHistoryRecord(
            sessionId = session.sessionId,
            nodeId = session.nodeId,
            enemyName = session.enemy.name,
            kind = session.enemy.kind,
            status = session.status,
            turnsTaken = session.turnNumber,
            xpEarned = xp,
            goldEarned = gold,
            relicShardHint = shardHint,
            finishedAtEpochMs = nowEpochMs
        )

        val armedPermadeath = preferencesStore.mutateAtomically { current ->
            val nextPermadeath = if (session.status == CombatStatus.DEFEAT) {
                PermadeathEngine.onHeroDowned(0, current.permadeathSnapshot, nowEpochMs, current.config)
            } else {
                current.permadeathSnapshot
            }
            val nextShards = if (refId in current.seenCombatRefs) {
                current.pendingRelicShardsBanked
            } else {
                current.pendingRelicShardsBanked + shardHint
            }
            current.copy(
                activeSession = null,
                permadeathSnapshot = nextPermadeath,
                pendingRelicShardsBanked = nextShards,
                recentHistory = current.recentHistory + historyRecord,
                seenCombatRefs = current.seenCombatRefs + refId
            ) to nextPermadeath
        }

        if (session.status != CombatStatus.DEFEAT) {
            rpgDungeonCoordinator.resolvePendingRoomHook()
        } else {
            eventBus.tryEmit(
                HabitatEvent.PermadeathStateChanged(
                    statusName = armedPermadeath.status.name,
                    recoveryProgress = armedPermadeath.recoveryProgress,
                    recoveryRequired = armedPermadeath.recoveryRequired,
                    goldFeeApplied = 0,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
        }

        eventBus.tryEmit(
            HabitatEvent.CombatResolved(
                sessionId = session.sessionId,
                nodeId = session.nodeId,
                statusName = session.status.name,
                xpEarned = xp,
                goldEarned = gold,
                relicShardHint = shardHint,
                timestampEpochMs = nowEpochMs,
                source = EventSource.DUNGEON
            )
        )
    }

    private suspend fun markHeroDowned(nowEpochMs: Long) = actionMutex.withLock {
        val updated = preferencesStore.mutateAtomically { current ->
            val next = PermadeathEngine.onHeroDowned(0, current.permadeathSnapshot, nowEpochMs, current.config)
            if (next != current.permadeathSnapshot) {
                current.copy(permadeathSnapshot = next) to next
            } else {
                current to null
            }
        }
        if (updated != null) {
            eventBus.tryEmit(
                HabitatEvent.PermadeathStateChanged(
                    statusName = updated.status.name,
                    recoveryProgress = updated.recoveryProgress,
                    recoveryRequired = updated.recoveryRequired,
                    goldFeeApplied = 0,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
        }
    }

    private suspend fun recordRecoveryIfDowned(
        referenceId: String,
        nowEpochMs: Long
    ) = actionMutex.withLock {
        val hero = rpgCoreCoordinator.snapshot.value
        val result = preferencesStore.mutateAtomically { current ->
            if (current.permadeathSnapshot.status != DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW) {
                return@mutateAtomically current to null
            }
            val check = PermadeathEngine.recordRecoveryAction(
                existing = current.permadeathSnapshot,
                referenceId = referenceId,
                seenRefs = current.seenRecoveryRefs,
                maxHp = hero.maxHp,
                config = current.config
            )
            when (check) {
                is PermadeathCheckResult.Revived -> current.copy(
                    permadeathSnapshot = check.snapshot,
                    seenRecoveryRefs = current.seenRecoveryRefs + referenceId
                ) to check
                is PermadeathCheckResult.NoActionNeeded -> {
                    if (check.snapshot != current.permadeathSnapshot) {
                        current.copy(
                            permadeathSnapshot = check.snapshot,
                            seenRecoveryRefs = current.seenRecoveryRefs + referenceId
                        ) to check
                    } else {
                        current to null
                    }
                }
                is PermadeathCheckResult.PermadeathTriggered -> current to check
            }
        } ?: return@withLock

        if (result is PermadeathCheckResult.Revived) {
            rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.HP_HEAL,
                baseXp = 0,
                baseGold = 0,
                hpDelta = result.hpToRestore,
                manaDelta = 0,
                referenceId = "revive:${result.snapshot.totalRevivesCount}:$nowEpochMs",
                note = "48h recovery completed — hero revived",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneIdProvider()
            )
            eventBus.tryEmit(
                HabitatEvent.PermadeathStateChanged(
                    statusName = result.snapshot.status.name,
                    recoveryProgress = 0,
                    recoveryRequired = result.snapshot.recoveryRequired,
                    goldFeeApplied = 0,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
        } else if (result is PermadeathCheckResult.NoActionNeeded) {
            eventBus.tryEmit(
                HabitatEvent.PermadeathStateChanged(
                    statusName = result.snapshot.status.name,
                    recoveryProgress = result.snapshot.recoveryProgress,
                    recoveryRequired = result.snapshot.recoveryRequired,
                    goldFeeApplied = 0,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.DUNGEON
                )
            )
        }
    }

    private fun localDateIsoFor(epochMs: Long, zoneId: ZoneId): String =
        Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
}
