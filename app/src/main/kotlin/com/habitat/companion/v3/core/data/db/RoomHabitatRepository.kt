package com.habitat.companion.v3.core.data.db

import androidx.room.withTransaction
import com.habitat.companion.v3.core.data.backup.BossStateBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.ParsedTransactionBackupDto
import com.habitat.companion.v3.core.data.backup.RelicRewardBackupDto
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRng
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

class RoomHabitatRepository(
    private val database: HabitatDatabase,
    private val preferencesRepository: AppPreferencesRepository
) : HabitatRepository {

    private val taskDao = database.taskDao()
    private val subtaskDao = database.taskSubtaskDao()
    private val bossDao = database.bossStateDao()
    private val relicDao = database.relicRewardDao()
    private val txDao = database.parsedTransactionDao()
    private val spokeSyncDao = database.spokeSyncStateDao()
    private val activityEventDao = database.activityEventDao()
    private val workoutSessionDao = database.workoutSessionDao()

    override fun observeTasks(): Flow<List<HabitatTask>> =
        combine(taskDao.observeAll(), subtaskDao.observeAll()) { taskRows, subtaskRows ->
            val byTask = subtaskRows.groupBy { it.taskId }
            taskRows.map { row ->
                val subs = byTask[row.id].orEmpty().map { it.toDomain() }
                row.toDomain(subs)
            }
        }

    override fun observeBossStates(): Flow<List<BossState>> =
        bossDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeRelicRewards(): Flow<List<RelicReward>> =
        relicDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeTransactions(): Flow<List<ParsedTransaction>> =
        txDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeActivityEvents(): Flow<List<ActivityEvent>> =
        activityEventDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeSpokeSyncStates(): Flow<List<SpokeSyncState>> =
        spokeSyncDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeWorkoutSessions(): Flow<List<WorkoutSessionSummary>> =
        workoutSessionDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getSpokeSyncState(spokeId: String): SpokeSyncState? =
        spokeSyncDao.getBySpokeId(spokeId)?.toDomain()

    override suspend fun saveSpokeSyncState(state: SpokeSyncState) {
        spokeSyncDao.upsert(SpokeSyncStateEntity.fromDomain(state))
    }

    override suspend fun upsertTask(task: HabitatTask) {
        database.withTransaction {
            val existing = taskDao.getById(task.id)
            if (existing != null) {
                taskDao.update(HabitatTaskEntity.fromDomain(task))
            } else {
                taskDao.upsert(HabitatTaskEntity.fromDomain(task))
            }
            subtaskDao.deleteByTaskId(task.id)
            if (task.subtasks.isNotEmpty()) {
                subtaskDao.upsertAll(
                    task.subtasks.mapIndexed { idx, s ->
                        TaskSubtaskEntity.fromDomain(task.id, s, idx)
                    }
                )
            }
        }
    }

    override suspend fun deleteTask(taskId: String) {
        taskDao.deleteById(taskId)
    }

    override suspend fun addSubtask(taskId: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        database.withTransaction {
            if (taskDao.getById(taskId) == null) return@withTransaction
            val existing = subtaskDao.getByTaskId(taskId)
            val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
            val entity = TaskSubtaskEntity(
                id = UUID.randomUUID().toString(),
                taskId = taskId,
                title = clean.take(140),
                isCompleted = false,
                completedAtEpochMs = null,
                position = nextPos
            )
            subtaskDao.upsert(entity)
        }
    }

    override suspend fun toggleSubtask(subtaskId: String, isCompleted: Boolean, completedAtEpochMs: Long) {
        val existing = subtaskDao.getById(subtaskId) ?: return
        val timestamp = if (isCompleted) (existing.completedAtEpochMs ?: completedAtEpochMs) else null
        subtaskDao.setCompleted(subtaskId, isCompleted, timestamp)
    }

    override suspend fun deleteSubtask(subtaskId: String) {
        subtaskDao.deleteById(subtaskId)
    }

    override suspend fun upsertBoss(boss: BossState) {
        bossDao.upsert(BossStateEntity.fromDomain(boss))
    }

    override suspend fun completeTaskAndDamageBoss(
        taskId: String,
        bossId: String?,
        completedAtEpochMs: Long
    ): Result<TaskCompletionOutcome> = runCatching {
        database.withTransaction {
            val taskEntity = taskDao.getById(taskId)
                ?: throw NoSuchElementException("Task not found: $taskId")
            val subtasks = subtaskDao.getByTaskId(taskId).map { it.toDomain() }
            val taskDomain = taskEntity.toDomain(subtasks)
            if (taskDomain.completed) {
                val existingBoss = bossId?.let { bossDao.getById(it)?.toDomain() }
                return@withTransaction TaskCompletionOutcome(
                    updatedTask = taskDomain,
                    updatedBoss = existingBoss,
                    damageDealt = 0,
                    unlockedRelic = null
                )
            }

            val completedTask = taskDomain.copy(
                completed = true,
                completedAtEpochMs = completedAtEpochMs
            )
            // Use UPDATE (not REPLACE) so Room's FK ON DELETE CASCADE never wipes task_subtasks.
            taskDao.update(HabitatTaskEntity.fromDomain(completedTask))

            val damage = BossDamageEngine.calculateDamage(completedTask)
            val bossResult = applyDamageAndMaybeAwardRelic(bossId, damage, completedAtEpochMs)

            TaskCompletionOutcome(
                updatedTask = completedTask,
                updatedBoss = bossResult.first,
                damageDealt = bossResult.second,
                unlockedRelic = bossResult.third
            )
        }
    }

    override suspend fun recordSpokeActivityAndDamageBoss(
        event: ActivityEvent,
        updatedSyncState: SpokeSyncState,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome> = runCatching {
        database.withTransaction {
            spokeSyncDao.upsert(SpokeSyncStateEntity.fromDomain(updatedSyncState))
            val inserted = activityEventDao.insertIgnore(ActivityEventEntity.fromDomain(event)) != -1L
            if (!inserted || damageAmount <= 0) {
                val existingBoss = bossId?.let { bossDao.getById(it)?.toDomain() }
                return@withTransaction SpokeSignalOutcome(
                    updatedBoss = existingBoss,
                    damageDealt = 0,
                    unlockedRelic = null,
                    recordedActivity = inserted
                )
            }
            val bossResult = applyDamageAndMaybeAwardRelic(bossId, damageAmount, event.recordedAtEpochMs)
            SpokeSignalOutcome(
                updatedBoss = bossResult.first,
                damageDealt = bossResult.second,
                unlockedRelic = bossResult.third,
                recordedActivity = true
            )
        }
    }

    override suspend fun recordWorkoutSessionAndDamageBoss(
        session: WorkoutSessionSummary,
        event: ActivityEvent,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome> = runCatching {
        database.withTransaction {
            val insertedSession = workoutSessionDao.insertIgnore(WorkoutSessionEntity.fromDomain(session)) != -1L
            if (!insertedSession) {
                val existingBoss = bossId?.let { bossDao.getById(it)?.toDomain() }
                return@withTransaction SpokeSignalOutcome(
                    updatedBoss = existingBoss,
                    damageDealt = 0,
                    unlockedRelic = null,
                    recordedActivity = false
                )
            }
            val insertedEvent = activityEventDao.insertIgnore(ActivityEventEntity.fromDomain(event)) != -1L
            if (!insertedEvent || damageAmount <= 0) {
                val existingBoss = bossId?.let { bossDao.getById(it)?.toDomain() }
                return@withTransaction SpokeSignalOutcome(
                    updatedBoss = existingBoss,
                    damageDealt = 0,
                    unlockedRelic = null,
                    recordedActivity = insertedEvent
                )
            }
            val bossResult = applyDamageAndMaybeAwardRelic(bossId, damageAmount, session.importedAtEpochMs)
            SpokeSignalOutcome(
                updatedBoss = bossResult.first,
                damageDealt = bossResult.second,
                unlockedRelic = bossResult.third,
                recordedActivity = true
            )
        }
    }

    private suspend fun applyDamageAndMaybeAwardRelic(
        bossId: String?,
        rawDamage: Int,
        timestampEpochMs: Long
    ): Triple<BossState?, Int, RelicReward?> {
        val bossEntity = bossId?.let { bossDao.getById(it) }
            ?: return Triple(null, 0, null)

        val prevBoss = bossEntity.toDomain()
        val wasDefeated = prevBoss.defeated
        val damagedBoss = BossDamageEngine.applyRawDamage(prevBoss, rawDamage)
        bossDao.upsert(BossStateEntity.fromDomain(damagedBoss))

        var unlockedRelic: RelicReward? = null
        if (!wasDefeated && damagedBoss.defeated) {
            val seed = timestampEpochMs xor damagedBoss.id.hashCode().toLong() xor (damagedBoss.resetCount.toLong() shl 12)
            unlockedRelic = RelicRng.roll(seed = seed, unlockedAtEpochMs = timestampEpochMs)
            relicDao.upsert(RelicRewardEntity.fromDomain(unlockedRelic))
        }
        return Triple(damagedBoss, if (wasDefeated) 0 else rawDamage.coerceAtLeast(0), unlockedRelic)
    }

    override suspend fun resetBossZeroPunishment(
        bossId: String,
        clearDefeatedFlag: Boolean,
        newWeekStartEpochDay: Long?,
        newStartDateEpochMs: Long?
    ): Result<BossState> = runCatching {
        database.withTransaction {
            val bossEntity = bossDao.getById(bossId)
                ?: throw NoSuchElementException("Boss not found: $bossId")
            val bossDomain = bossEntity.toDomain()
            val resetBoss = BossDamageEngine.resetExamWeekZeroPunishment(
                boss = bossDomain,
                clearDefeatedFlag = clearDefeatedFlag,
                newWeekStartEpochDay = newWeekStartEpochDay ?: bossDomain.weekStartEpochDay,
                newStartDateEpochMs = newStartDateEpochMs ?: bossDomain.startDateEpochMs
            )
            bossDao.upsert(BossStateEntity.fromDomain(resetBoss))
            resetBoss
        }
    }

    override suspend fun saveTransactionIfUnique(tx: ParsedTransaction): Boolean =
        database.withTransaction {
            if (txDao.existsByHash(tx.dedupHash)) {
                return@withTransaction false
            }
            val normalizedMerchant = FinanceDeduplicator.normalizeMerchant(tx.merchantOrCounterparty)
            val normalizedCurrency = tx.currency.trim().uppercase(Locale.ROOT)
            val slidingHit = txDao.existsInSlidingWindow(
                source = tx.source.name,
                direction = tx.direction.name,
                amountMinorUnits = tx.amountMinorUnits,
                currency = normalizedCurrency,
                normalizedMerchant = normalizedMerchant,
                timestampEpochMs = tx.timestampEpochMs,
                windowMs = FinanceDeduplicator.TEN_MINUTES_MS
            )
            if (slidingHit) {
                false
            } else {
                txDao.insertIgnore(ParsedTransactionEntity.fromDomain(tx)) != -1L
            }
        }

    override suspend fun deleteTransaction(dedupHash: String) {
        txDao.deleteByHash(dedupHash)
    }

    override suspend fun clearAllTransactions() {
        txDao.deleteAll()
    }

    override suspend fun exportCurrentBackup(): HabitatBackupDto {
        val currentTheme = preferencesRepository.themeMode.first()
        val subtasksByTask = subtaskDao.getAllOnce().groupBy { it.taskId }
        val domainTasks = taskDao.getAllOnce().map { row ->
            row.toDomain(subtasksByTask[row.id].orEmpty().map { it.toDomain() })
        }
        return HabitatBackupDto(
            schemaVersion = HabitatBackupDto.CURRENT_SCHEMA_VERSION,
            themeMode = currentTheme.name,
            tasks = domainTasks.map { HabitatTaskBackupDto.fromDomain(it) },
            bossStates = bossDao.getAllOnce().map { BossStateBackupDto.fromDomain(it.toDomain()) },
            relicRewards = relicDao.getAllOnce().map { RelicRewardBackupDto.fromDomain(it.toDomain()) },
            parsedTransactions = txDao.getAllOnce().map { ParsedTransactionBackupDto.fromDomain(it.toDomain()) }
        )
    }

    override suspend fun replaceAllFromBackup(dto: HabitatBackupDto) {
        database.withTransaction {
            subtaskDao.deleteAll()
            taskDao.deleteAll()
            bossDao.deleteAll()
            relicDao.deleteAll()
            txDao.deleteAll()

            val domainTasks = dto.tasks.map { it.toDomain() }
            taskDao.upsertAll(domainTasks.map { HabitatTaskEntity.fromDomain(it) })
            val subtaskEntities = domainTasks.flatMap { task ->
                task.subtasks.mapIndexed { idx, sub ->
                    TaskSubtaskEntity.fromDomain(task.id, sub, idx)
                }
            }
            if (subtaskEntities.isNotEmpty()) {
                subtaskDao.upsertAll(subtaskEntities)
            }
            bossDao.upsertAll(dto.bossStates.map { BossStateEntity.fromDomain(it.toDomain()) })
            relicDao.upsertAll(dto.relicRewards.map { RelicRewardEntity.fromDomain(it.toDomain()) })
            txDao.insertAllIgnore(dto.parsedTransactions.map { ParsedTransactionEntity.fromDomain(it.toDomain()) })
        }
        val restoredTheme = ThemeMode.entries.firstOrNull { it.name == dto.themeMode } ?: ThemeMode.AMOLED_DARK
        preferencesRepository.setThemeMode(restoredTheme)
    }
}
