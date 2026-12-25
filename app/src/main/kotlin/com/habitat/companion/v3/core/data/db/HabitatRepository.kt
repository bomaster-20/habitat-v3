package com.habitat.companion.v3.core.data.db

import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import kotlinx.coroutines.flow.Flow

data class TaskCompletionOutcome(
    val updatedTask: HabitatTask,
    val updatedBoss: BossState?,
    val damageDealt: Int,
    val unlockedRelic: RelicReward?
)

data class SpokeSignalOutcome(
    val updatedBoss: BossState?,
    val damageDealt: Int,
    val unlockedRelic: RelicReward?,
    val recordedActivity: Boolean
)

interface HabitatRepository {
    fun observeTasks(): Flow<List<HabitatTask>>
    fun observeBossStates(): Flow<List<BossState>>
    fun observeRelicRewards(): Flow<List<RelicReward>>
    fun observeTransactions(): Flow<List<ParsedTransaction>>
    fun observeActivityEvents(): Flow<List<ActivityEvent>>
    fun observeSpokeSyncStates(): Flow<List<SpokeSyncState>>
    fun observeWorkoutSessions(): Flow<List<WorkoutSessionSummary>>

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

    suspend fun resetBossZeroPunishment(
        bossId: String,
        clearDefeatedFlag: Boolean = true,
        newWeekStartEpochDay: Long? = null,
        newStartDateEpochMs: Long? = null
    ): Result<BossState>

    suspend fun saveTransactionIfUnique(tx: ParsedTransaction): Boolean
    suspend fun deleteTransaction(dedupHash: String)
    suspend fun clearAllTransactions()

    suspend fun exportCurrentBackup(): HabitatBackupDto
    suspend fun replaceAllFromBackup(dto: HabitatBackupDto)
}
