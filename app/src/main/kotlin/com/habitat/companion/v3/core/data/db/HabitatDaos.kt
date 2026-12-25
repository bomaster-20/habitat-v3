package com.habitat.companion.v3.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitatTaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<HabitatTaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY createdAtEpochMs DESC")
    suspend fun getAllOnce(): List<HabitatTaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): HabitatTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: HabitatTaskEntity)

    @Update
    suspend fun update(task: HabitatTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<HabitatTaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface TaskSubtaskDao {
    @Query("SELECT * FROM task_subtasks ORDER BY position ASC, id ASC")
    fun observeAll(): Flow<List<TaskSubtaskEntity>>

    @Query("SELECT * FROM task_subtasks ORDER BY position ASC, id ASC")
    suspend fun getAllOnce(): List<TaskSubtaskEntity>

    @Query("SELECT * FROM task_subtasks WHERE taskId = :taskId ORDER BY position ASC, id ASC")
    suspend fun getByTaskId(taskId: String): List<TaskSubtaskEntity>

    @Query("SELECT * FROM task_subtasks WHERE id = :subtaskId LIMIT 1")
    suspend fun getById(subtaskId: String): TaskSubtaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subtask: TaskSubtaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(subtasks: List<TaskSubtaskEntity>)

    @Query("UPDATE task_subtasks SET isCompleted = :isCompleted, completedAtEpochMs = :completedAtEpochMs WHERE id = :subtaskId")
    suspend fun setCompleted(subtaskId: String, isCompleted: Boolean, completedAtEpochMs: Long?)

    @Query("DELETE FROM task_subtasks WHERE id = :subtaskId")
    suspend fun deleteById(subtaskId: String)

    @Query("DELETE FROM task_subtasks WHERE taskId = :taskId")
    suspend fun deleteByTaskId(taskId: String)

    @Query("DELETE FROM task_subtasks")
    suspend fun deleteAll()
}

@Dao
interface BossStateDao {
    @Query("SELECT * FROM boss_states ORDER BY weekStartEpochDay DESC")
    fun observeAll(): Flow<List<BossStateEntity>>

    @Query("SELECT * FROM boss_states ORDER BY weekStartEpochDay DESC")
    suspend fun getAllOnce(): List<BossStateEntity>

    @Query("SELECT * FROM boss_states WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BossStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(boss: BossStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(bosses: List<BossStateEntity>)

    @Query("DELETE FROM boss_states")
    suspend fun deleteAll()
}

@Dao
interface RelicRewardDao {
    @Query("SELECT * FROM relic_rewards ORDER BY unlockedAtEpochMs DESC")
    fun observeAll(): Flow<List<RelicRewardEntity>>

    @Query("SELECT * FROM relic_rewards ORDER BY unlockedAtEpochMs DESC")
    suspend fun getAllOnce(): List<RelicRewardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(relic: RelicRewardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(relics: List<RelicRewardEntity>)

    @Query("DELETE FROM relic_rewards")
    suspend fun deleteAll()
}

@Dao
interface ParsedTransactionDao {
    @Query("SELECT * FROM parsed_transactions ORDER BY timestampEpochMs DESC")
    fun observeAll(): Flow<List<ParsedTransactionEntity>>

    @Query("SELECT * FROM parsed_transactions ORDER BY timestampEpochMs DESC")
    suspend fun getAllOnce(): List<ParsedTransactionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM parsed_transactions WHERE dedupHash = :hash)")
    suspend fun existsByHash(hash: String): Boolean

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM parsed_transactions
            WHERE source = :source
              AND direction = :direction
              AND amountMinorUnits = :amountMinorUnits
              AND currency = :currency
              AND normalizedMerchant = :normalizedMerchant
              AND abs(timestampEpochMs - :timestampEpochMs) <= :windowMs
        )
        """
    )
    suspend fun existsInSlidingWindow(
        source: String,
        direction: String,
        amountMinorUnits: Long,
        currency: String,
        normalizedMerchant: String,
        timestampEpochMs: Long,
        windowMs: Long = 600_000L
    ): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tx: ParsedTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(txs: List<ParsedTransactionEntity>)

    @Query("DELETE FROM parsed_transactions WHERE dedupHash = :hash")
    suspend fun deleteByHash(hash: String)

    @Query("DELETE FROM parsed_transactions")
    suspend fun deleteAll()
}

@Dao
interface SpokeSyncStateDao {
    @Query("SELECT * FROM spoke_sync_state")
    fun observeAll(): Flow<List<SpokeSyncStateEntity>>

    @Query("SELECT * FROM spoke_sync_state WHERE spokeId = :spokeId LIMIT 1")
    suspend fun getBySpokeId(spokeId: String): SpokeSyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SpokeSyncStateEntity)
}

@Dao
interface ActivityEventDao {
    @Query("SELECT * FROM activity_events ORDER BY recordedAtEpochMs DESC")
    fun observeAll(): Flow<List<ActivityEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(event: ActivityEventEntity): Long
}

@Dao
interface WorkoutSessionDao {
    @Query("SELECT * FROM workout_sessions ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtEpochMs DESC")
    suspend fun getAllOnce(): List<WorkoutSessionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(session: WorkoutSessionEntity): Long
}
