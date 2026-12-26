package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillNodeDef
import com.habitat.companion.v3.core.domain.rpg.skills.SkillRespecResult
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeEngine
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeSnapshot
import com.habitat.companion.v3.core.domain.rpg.skills.SkillUnlockResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/**
 * Process-scoped Wave 10E 5-Branch Skill Tree Coordinator.
 *
 * Architectural guarantees:
 * - **Zero edits** to `RpgCoreCoordinator`, `RpgBossCoordinator`, `RpgDungeonCoordinator`,
 *   `RpgCombatCoordinator`, or `HabitatSpokeCoordinator`.
 * - **Strict Opt-In Gate:** When `HabitatModuleId.RPG_ENGINE` is `false`, rejects unlocks/respecs
 *   and exposes strictly neutral modifiers (`1.0x` / `0` bonuses / `revealFullMapForScout = false`).
 * - **Anti-Compound Pure Composition:** `effective*Config(base)` helpers NEVER write back into
 *   any other coordinator's persisted base config.
 * - **Atomic Respec:** Debits virtual Gold (`50` default, `applyMultipliers = false`) BEFORE
 *   clearing unlocked nodes, never double-charging or silently losing SP.
 */
class RpgSkillTreeCoordinator(
    private val preferencesStore: SkillTreePreferencesStore,
    private val rpgCoreCoordinator: RpgCoreCoordinator,
    private val eventBus: HabitatEventBus,
    private val isRpgEnabledProvider: () -> Boolean,
    isRpgEnabledFlow: Flow<Boolean> = flowOf(true),
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    private val catalog: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val actionMutex = Mutex()

    val snapshot: StateFlow<SkillTreeSnapshot> = combine(
        preferencesStore.state,
        rpgCoreCoordinator.snapshot.map { it.level }.distinctUntilChanged(),
        isRpgEnabledFlow.distinctUntilChanged()
    ) { persisted, heroLevel, flowEnabled ->
        val enabled = flowEnabled && isRpgEnabledProvider()
        SkillTreeEngine.buildSnapshot(
            nodes = catalog,
            unlockedNodeIds = persisted.unlockedNodeIds,
            heroLevel = heroLevel,
            respecCount = persisted.respecCount,
            config = persisted.config,
            enabled = enabled
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SkillTreeEngine.buildSnapshot(
            nodes = catalog,
            unlockedNodeIds = emptySet(),
            heroLevel = 1,
            respecCount = 0,
            config = SkillTreeConfig(),
            enabled = isRpgEnabledProvider()
        )
    )

    val syntheticSnapshot: StateFlow<SkillTreeSnapshot> = preferencesStore.syntheticState
        .map { persisted ->
            SkillTreeEngine.buildSnapshot(
                nodes = catalog,
                unlockedNodeIds = persisted.unlockedNodeIds,
                heroLevel = maxOf(rpgCoreCoordinator.snapshot.value.level, 10),
                respecCount = persisted.respecCount,
                config = persisted.config,
                enabled = true
            )
        }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = SkillTreeEngine.buildSnapshot(
                nodes = catalog,
                unlockedNodeIds = emptySet(),
                heroLevel = 10,
                respecCount = 0,
                config = SkillTreeConfig(),
                enabled = true
            )
        )

    // --- Pure Anti-Compound Read Helpers (Ready for Wave 10F & Wave 11 Glue) ---

    fun effectiveRewardConfig(base: RpgRewardConfig): RpgRewardConfig {
        if (!isRpgEnabledProvider()) return base.sanitized()
        return snapshot.value.modifiers.applyToRewardConfig(base)
    }

    fun effectiveBossConfig(base: BossConfig): BossConfig {
        if (!isRpgEnabledProvider()) return base.sanitized()
        return snapshot.value.modifiers.applyToBossConfig(base)
    }

    fun effectiveDungeonConfig(base: DungeonConfig): DungeonConfig {
        if (!isRpgEnabledProvider()) return base.sanitized()
        return snapshot.value.modifiers.applyToDungeonConfig(base)
    }

    fun effectiveCombatConfig(base: CombatConfig): CombatConfig {
        if (!isRpgEnabledProvider()) return base.sanitized()
        return snapshot.value.modifiers.applyToCombatConfig(base)
    }

    fun shouldRevealFullMapForScout(): Boolean {
        if (!isRpgEnabledProvider()) return false
        return snapshot.value.modifiers.revealFullMapForScout
    }

    // --- Actions ---

    suspend fun unlockNode(
        nodeId: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): SkillUnlockResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock SkillUnlockResult.Disabled
        val heroLevel = rpgCoreCoordinator.snapshot.value.level
        val cleanId = nodeId.trim()
        val result = preferencesStore.mutateAtomically { current ->
            val attempt = SkillTreeEngine.attemptUnlock(
                nodes = catalog,
                unlockedNodeIds = current.unlockedNodeIds,
                heroLevel = heroLevel,
                nodeId = cleanId,
                respecCount = current.respecCount,
                config = current.config
            )
            if (attempt is SkillUnlockResult.Unlocked) {
                current.copy(
                    unlockedNodeIds = current.unlockedNodeIds + cleanId,
                    lastUpdatedEpochMs = nowEpochMs
                ) to attempt
            } else {
                current to attempt
            }
        }
        if (result is SkillUnlockResult.Unlocked) {
            val branchName = catalog.firstOrNull { it.nodeId == result.nodeId }?.branch?.name.orEmpty()
            eventBus.tryEmit(
                HabitatEvent.SkillNodeUnlocked(
                    nodeId = result.nodeId,
                    branch = branchName,
                    costSkillPoints = result.spentCost,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.RPG
                )
            )
        }
        result
    }

    suspend fun respec(
        nowEpochMs: Long = nowEpochMsProvider(),
        zoneId: ZoneId = zoneIdProvider()
    ): SkillRespecResult = actionMutex.withLock {
        if (!isRpgEnabledProvider()) return@withLock SkillRespecResult.Disabled
        val current = preferencesStore.currentState()
        val heroSnap = rpgCoreCoordinator.snapshot.value
        val rejection = SkillTreeEngine.canRespec(
            unlockedNodeIds = current.unlockedNodeIds,
            goldBalance = heroSnap.goldBalance,
            config = current.config
        )
        if (rejection != null) return@withLock rejection

        val cost = current.config.sanitized().respecGoldCost
        val refundedPoints = catalog
            .filter { it.nodeId in current.unlockedNodeIds }
            .sumOf { it.costSkillPoints }
        val nextRespecCount = current.respecCount + 1

        if (cost > 0) {
            val debitOutcome = rpgCoreCoordinator.awardCustom(
                type = RpgLedgerEntryType.SKILL_RESPEC,
                baseXp = 0,
                baseGold = -cost,
                hpDelta = 0,
                manaDelta = 0,
                referenceId = "skill_respec:$nextRespecCount:$nowEpochMs",
                note = "Skill tree respec (#$nextRespecCount, refunded $refundedPoints SP)",
                applyMultipliers = false,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (debitOutcome !is RpgAwardResult.Applied) {
                return@withLock SkillRespecResult.InsufficientGold(
                    available = heroSnap.goldBalance.coerceAtLeast(0),
                    required = cost
                )
            }
        }

        preferencesStore.mutateAtomically { latest ->
            latest.copy(
                unlockedNodeIds = emptySet(),
                respecCount = latest.respecCount + 1,
                lastUpdatedEpochMs = nowEpochMs
            ) to Unit
        }
        val after = preferencesStore.currentState()
        val newSnap = SkillTreeEngine.buildSnapshot(
            nodes = catalog,
            unlockedNodeIds = emptySet(),
            heroLevel = heroSnap.level,
            respecCount = after.respecCount,
            config = after.config,
            enabled = true
        )
        eventBus.tryEmit(
            HabitatEvent.SkillTreeRespecced(
                refundedPoints = refundedPoints,
                goldSpent = cost,
                respecCount = after.respecCount,
                timestampEpochMs = nowEpochMs,
                source = EventSource.RPG
            )
        )
        SkillRespecResult.Respecced(
            refundedPoints = refundedPoints,
            goldSpent = cost,
            newSnapshot = newSnap
        )
    }

    // --- Isolated Dev Lab Simulation Helpers (never touch real DataStore) ---

    suspend fun simulateSkillUnlock(
        nodeId: String,
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val simulatedLevel = maxOf(rpgCoreCoordinator.snapshot.value.level, 10)
        val outcome = preferencesStore.mutateSynthetic { current ->
            val attempt = SkillTreeEngine.attemptUnlock(
                nodes = catalog,
                unlockedNodeIds = current.unlockedNodeIds,
                heroLevel = simulatedLevel,
                nodeId = nodeId.trim(),
                respecCount = current.respecCount,
                config = current.config
            )
            if (attempt is SkillUnlockResult.Unlocked) {
                current.copy(
                    unlockedNodeIds = current.unlockedNodeIds + attempt.nodeId,
                    lastUpdatedEpochMs = nowEpochMs
                ) to attempt
            } else {
                current to attempt
            }
        }
        return when (outcome) {
            is SkillUnlockResult.Unlocked -> DevLabActionResult.Success(
                summary = "Synthetic skill '${outcome.nodeId}' unlocked (${outcome.spentCost} SP)",
                details = mapOf(
                    "unlockedCount" to outcome.newSnapshot.unlockedNodeIds.size.toString(),
                    "availableSp" to outcome.newSnapshot.availableSkillPoints.toString(),
                    "revealFullMap" to outcome.newSnapshot.modifiers.revealFullMapForScout.toString()
                )
            )
            is SkillUnlockResult.AlreadyUnlocked -> DevLabActionResult.Failed("Already unlocked: ${outcome.nodeId}")
            is SkillUnlockResult.NodeNotFound -> DevLabActionResult.Failed("Unknown skill node: ${outcome.nodeId}")
            is SkillUnlockResult.PrerequisitesNotMet -> DevLabActionResult.Failed("Missing prerequisites (${outcome.mode}): ${outcome.missingIds}")
            is SkillUnlockResult.InsufficientSkillPoints -> DevLabActionResult.Failed("Need ${outcome.required} SP, have ${outcome.available}")
            SkillUnlockResult.Disabled -> DevLabActionResult.Disabled()
        }
    }

    suspend fun simulateSkillRespec(
        nowEpochMs: Long = nowEpochMsProvider()
    ): DevLabActionResult {
        val refunded = preferencesStore.mutateSynthetic { current ->
            val pts = catalog.filter { it.nodeId in current.unlockedNodeIds }.sumOf { it.costSkillPoints }
            if (pts == 0) current to 0
            else current.copy(
                unlockedNodeIds = emptySet(),
                respecCount = current.respecCount + 1,
                lastUpdatedEpochMs = nowEpochMs
            ) to pts
        }
        return if (refunded == 0) {
            DevLabActionResult.Failed("No synthetic skills unlocked to respec.")
        } else {
            DevLabActionResult.Success(
                summary = "Synthetic skill tree respecced ($refunded SP refunded)",
                details = mapOf("refundedSp" to refunded.toString())
            )
        }
    }

    suspend fun simulateSkillModifierPreview(): DevLabActionResult {
        val synthetic = preferencesStore.syntheticState.value
        val mods = SkillTreeEngine.composeModifiers(catalog, synthetic.unlockedNodeIds, synthetic.config)
        val effReward = mods.applyToRewardConfig(RpgRewardConfig())
        val effBoss = mods.applyToBossConfig(BossConfig())
        val effDungeon = mods.applyToDungeonConfig(DungeonConfig())
        val effCombat = mods.applyToCombatConfig(CombatConfig())
        return DevLabActionResult.Success(
            summary = "Composed pure skill modifier preview (${synthetic.unlockedNodeIds.size} synthetic nodes)",
            details = mapOf(
                "xpMultiplier" to "%.2f".format(effReward.xpMultiplier),
                "goldMultiplier" to "%.2f".format(effReward.goldMultiplier),
                "penaltyMultiplier" to "%.2f".format(effReward.penaltyMultiplier),
                "bossDamageMultiplier" to "%.2f".format(effBoss.damageMultiplier),
                "attackMultiplier" to "%.2f".format(effCombat.attackMultiplier),
                "defenseMultiplier" to "%.2f".format(effCombat.defenseMultiplier),
                "critChance" to "%.2f".format(effCombat.critChance),
                "shrineHealPercent" to effDungeon.shrineHealPercent.toString(),
                "trapDamagePercent" to effDungeon.trapDamagePercent.toString(),
                "revealFullMapForScout" to mods.revealFullMapForScout.toString()
            )
        )
    }

    suspend fun clearSyntheticSkillTreeState(): Int =
        preferencesStore.clearSyntheticSkillTreeState()
}
