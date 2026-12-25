package com.habitat.companion.v3.core.data.db

import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMoveResult
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillUnlockOutcome
import kotlinx.coroutines.flow.Flow

data class TaskCompletionOutcome(
    val updatedTask: HabitatTask,
    val updatedBoss: BossState?,
    val damageDealt: Int,
    val unlockedRelic: RelicReward?,
    val stepsAwarded: Int = 0,
    val bossDefeatedNow: Boolean = false,
    val newlyUnlockedStoryId: String? = null,
    val newlyUnlockedThemes: Set<String> = emptySet()
)

data class SpokeSignalOutcome(
    val updatedBoss: BossState?,
    val damageDealt: Int,
    val unlockedRelic: RelicReward?,
    val recordedActivity: Boolean,
    val stepsAwarded: Int = 0,
    val bossDefeatedNow: Boolean = false,
    val newlyUnlockedStoryId: String? = null,
    val newlyUnlockedThemes: Set<String> = emptySet()
)

interface HabitatRepository {
    fun observeTasks(): Flow<List<HabitatTask>>
    fun observeBossStates(): Flow<List<BossState>>
    fun observeRelicRewards(): Flow<List<RelicReward>>
    fun observeTransactions(): Flow<List<ParsedTransaction>>
    fun observeActivityEvents(): Flow<List<ActivityEvent>>
    fun observeSpokeSyncStates(): Flow<List<SpokeSyncState>>
    fun observeWorkoutSessions(): Flow<List<WorkoutSessionSummary>>
    fun observeDungeonRuns(): Flow<List<DungeonRunState>>
    fun observeUnlockedSkillIds(): Flow<Set<String>>
    fun observeUnlockedStoryIds(): Flow<Set<String>>
    fun observeOwnedBoonIds(): Flow<Set<String>>

    suspend fun getSpokeSyncState(spokeId: String): SpokeSyncState?
    suspend fun saveSpokeSyncState(state: SpokeSyncState)

    suspend fun upsertTask(task: HabitatTask)
    suspend fun deleteTask(taskId: String)
    suspend fun addSubtask(taskId: String, title: String)
    suspend fun toggleSubtask(subtaskId: String, isCompleted: Boolean, completedAtEpochMs: Long)
    suspend fun deleteSubtask(subtaskId: String)
    suspend fun upsertBoss(boss: BossState)

    suspend fun completeTaskAndDamageBoss(
        taskId: String,
        bossId: String?,
        completedAtEpochMs: Long
    ): Result<TaskCompletionOutcome>

    suspend fun recordSpokeActivityAndDamageBoss(
        event: ActivityEvent,
        updatedSyncState: SpokeSyncState,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome>

    suspend fun recordWorkoutSessionAndDamageBoss(
        session: WorkoutSessionSummary,
        event: ActivityEvent,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome>

    suspend fun recordFocusSessionStep(
        eventId: String,
        epochDay: Long,
        recordedAtEpochMs: Long
    ): Result<Int>

    suspend fun resetBossZeroPunishment(
        bossId: String,
        clearDefeatedFlag: Boolean = true,
        newWeekStartEpochDay: Long? = null,
        newStartDateEpochMs: Long? = null
    ): Result<BossState>

    suspend fun ensureActiveDungeonRun(
        bossId: String?,
        bossName: String?,
        nowEpochMs: Long
    ): DungeonRunState

    suspend fun startNextDungeonRun(
        bossId: String?,
        bossName: String?,
        nowEpochMs: Long
    ): DungeonRunState

    suspend fun advanceDungeonNode(
        runId: String,
        targetNodeId: String,
        nowEpochMs: Long
    ): Result<DungeonMoveResult>

    suspend fun unlockSkillNode(
        skillId: String,
        nowEpochMs: Long
    ): Result<SkillUnlockOutcome>

    suspend fun draftBoon(
        boonId: String,
        runId: String?,
        nowEpochMs: Long
    ): Boolean

    suspend fun saveTransactionIfUnique(tx: ParsedTransaction): Boolean
    suspend fun deleteTransaction(dedupHash: String)
    suspend fun clearAllTransactions()

    suspend fun exportCurrentBackup(): HabitatBackupDto
    suspend fun replaceAllFromBackup(dto: HabitatBackupDto)
}
