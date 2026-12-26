package com.habitat.companion.v3.core.domain.bus

/**
 * Originating subsystem for any event flowing through [HabitatEventBus].
 * Pure Kotlin — zero Android, Room, or Compose dependencies.
 */
enum class EventSource {
    CORE,
    TIME_BANK,
    FRICTION,
    CURBOX,
    GEMINI,
    TASKS,
    CALENDAR,
    ANKI,
    HEALTH_CONNECT,
    OPEN_GYM,
    FINANCE,
    RPG,
    DUNGEON,
    SHOP,
    GAMBLING,
    ONBOARDING,
    LAN_SYNC,
    SYNERGY
}

/**
 * Typed, immutable domain event contract connecting core engines, integrations, RPG modules,
 * onboarding celebrations, and LAN sync without cross-feature DAO or UI imports.
 *
 * Monetary values are strictly integer minor units (`Long`).
 */
sealed interface HabitatEvent {
    val timestampEpochMs: Long
    val source: EventSource

    // --- Core / Time Bank / Friction ---

    data class TaskCreated(
        val taskId: String,
        val tag: String,
        val isFrog: Boolean,
        val isPr: Boolean,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CORE
    ) : HabitatEvent

    data class TaskCompleted(
        val taskId: String,
        val damageDealt: Int,
        val stepsAwarded: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CORE
    ) : HabitatEvent

    data class TaskDeleted(
        val taskId: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CORE
    ) : HabitatEvent

    data class FocusSessionStarted(
        val sessionId: String,
        val plannedMinutes: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CORE
    ) : HabitatEvent

    data class FocusSessionCompleted(
        val sessionId: String,
        val actualMinutes: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CORE
    ) : HabitatEvent

    data class BumTimeChanged(
        val deltaMinutes: Long,
        val newBalanceMinutes: Long,
        val reason: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.TIME_BANK
    ) : HabitatEvent

    data class FrictionGateTriggered(
        val requestedMinutes: Long,
        val availableMinutes: Long,
        val quoteId: String?,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.FRICTION
    ) : HabitatEvent

    data class FrictionGateBypassed(
        val requestedMinutes: Long,
        val reason: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.FRICTION
    ) : HabitatEvent

    data class EmergencyOverrideUsed(
        val scope: String,
        val reason: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.FRICTION
    ) : HabitatEvent

    // --- Integrations ---

    data class CurboxFocusChanged(
        val packageName: String,
        val active: Boolean,
        val remainingMinutes: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CURBOX
    ) : HabitatEvent

    data class CurboxTamperDetected(
        val groupId: String,
        val changeKind: String,
        val exactDiffAvailable: Boolean,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CURBOX
    ) : HabitatEvent

    data class StudyProofEvaluated(
        val taskId: String?,
        val approved: Boolean,
        val damageOverride: Int?,
        val xpAwarded: Int?,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.GEMINI
    ) : HabitatEvent

    data class AnkiSyncCompleted(
        val cumulativeReps: Long,
        val deltaReps: Long,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.ANKI
    ) : HabitatEvent

    data class AnkiStageCleared(
        val stageId: String,
        val reviewsCount: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.ANKI
    ) : HabitatEvent

    data class CalendarEventsSynced(
        val eventCount: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CALENDAR
    ) : HabitatEvent

    data class ExamWindowChanged(
        val active: Boolean,
        val label: String?,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CALENDAR
    ) : HabitatEvent

    data class MovieWindowDetected(
        val title: String,
        val startEpochMs: Long,
        val endEpochMs: Long,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.CALENDAR
    ) : HabitatEvent

    data class HealthSnapshotSynced(
        val steps: Long,
        val stepMilestonesDelta: Long,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.HEALTH_CONNECT
    ) : HabitatEvent

    data class CronometerTargetReached(
        val targetKey: String,
        val value: Long,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.HEALTH_CONNECT
    ) : HabitatEvent

    data class WorkoutSynced(
        val sessionId: String,
        val prCount: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.OPEN_GYM
    ) : HabitatEvent

    data class GymPrLogged(
        val sessionId: String,
        val prCount: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.OPEN_GYM
    ) : HabitatEvent

    data class FinanceLedgerUpdated(
        val insertedCount: Int,
        val netDeltaMinorUnits: Long,
        val currencyCode: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.FINANCE
    ) : HabitatEvent

    data class FinanceBudgetWeekClosed(
        val weekStartEpochDay: Long,
        val totalSpentMinorUnits: Long,
        val budgetLimitMinorUnits: Long,
        val currencyCode: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.FINANCE
    ) : HabitatEvent

    // --- RPG / Dungeon / Onboarding / Sync ---

    data class BossDamaged(
        val bossId: String,
        val damageDealt: Int,
        val remainingHp: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class BossDefeated(
        val bossId: String,
        val bossName: String,
        val unlockedThemeIds: Set<String>,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class RpgStatsChanged(
        val entryType: String,
        val xpDelta: Int,
        val goldDelta: Int,
        val newLevel: Int,
        val newGoldBalance: Int,
        val referenceId: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class RpgLeveledUp(
        val previousLevel: Int,
        val newLevel: Int,
        val totalXp: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class RelicShardEarned(
        val amount: Long,
        val reason: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.SHOP
    ) : HabitatEvent

    data class RelicForged(
        val relicId: String,
        val rarityName: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.SHOP
    ) : HabitatEvent

    data class ShopItemPurchased(
        val itemId: String,
        val goldSpent: Int,
        val newQuantity: Int,
        val isShardBundleCredited: Boolean,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.SHOP
    ) : HabitatEvent

    data class ChestClaimed(
        val graphId: String,
        val nodeId: String,
        val xpBonus: Int,
        val goldBonus: Int,
        val relicShardsBonus: Int,
        val bonusItemId: String?,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class DungeonStepTaken(
        val runId: String,
        val nodeId: String,
        val nodeTypeName: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class DungeonMoved(
        val graphId: String,
        val fromNodeId: String,
        val toNodeId: String,
        val nodeTypeName: String,
        val remainingMovePoints: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class DungeonNodeTriggered(
        val graphId: String,
        val nodeId: String,
        val nodeTypeName: String,
        val rewardSeed: Long,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class DungeonRunWiped(
        val runId: String,
        val reason: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class CombatResolved(
        val sessionId: String,
        val nodeId: String,
        val statusName: String,
        val xpEarned: Int,
        val goldEarned: Int,
        val relicShardHint: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class PermadeathStateChanged(
        val statusName: String,
        val recoveryProgress: Int,
        val recoveryRequired: Int,
        val goldFeeApplied: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.DUNGEON
    ) : HabitatEvent

    data class SkillNodeUnlocked(
        val nodeId: String,
        val branch: String,
        val costSkillPoints: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class SkillTreeRespecced(
        val refundedPoints: Int,
        val goldSpent: Int,
        val respecCount: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class GambleResolved(
        val modeId: String,
        val won: Boolean,
        val stakeMinorOrMinutes: Long,
        val payoutMinorOrMinutes: Long,
        val usesGold: Boolean,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.GAMBLING
    ) : HabitatEvent

    data class WrappedGenerated(
        val periodKind: String,
        val periodKey: String,
        val dataCoverageCount: Int,
        val hasAnyRealData: Boolean,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.RPG
    ) : HabitatEvent

    data class IntegrationActivated(
        val integrationId: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.ONBOARDING
    ) : HabitatEvent

    data class SynergyUnlocked(
        val synergyId: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.ONBOARDING
    ) : HabitatEvent

    data class SynergyTriggered(
        val synergyId: String,
        val refKey: String,
        val xpDeltaAwarded: Int,
        val goldDeltaAwarded: Int,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.SYNERGY
    ) : HabitatEvent

    data class LanSyncMerged(
        val peerDeviceId: String,
        val peerLabel: String,
        override val timestampEpochMs: Long,
        override val source: EventSource = EventSource.LAN_SYNC
    ) : HabitatEvent
}
