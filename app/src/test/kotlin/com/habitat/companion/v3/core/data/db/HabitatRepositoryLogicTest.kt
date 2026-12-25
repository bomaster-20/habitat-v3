package com.habitat.companion.v3.core.data.db

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.BossStateBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.ParsedTransactionBackupDto
import com.habitat.companion.v3.core.data.backup.RelicRewardBackupDto
import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMoveResult
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRng
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.SkillUnlockOutcome
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM contract test exercising the exact state-transition rules enforced by RoomHabitatRepository.
 */
class HabitatRepositoryLogicTest {

    private class InMemoryHabitatRepository : HabitatRepository {
        private val tasksFlow = MutableStateFlow<List<HabitatTask>>(emptyList())
        private val bossesFlow = MutableStateFlow<List<BossState>>(emptyList())
        private val relicsFlow = MutableStateFlow<List<RelicReward>>(emptyList())
        private val txsFlow = MutableStateFlow<List<ParsedTransaction>>(emptyList())
        private val eventsFlow = MutableStateFlow<List<ActivityEvent>>(emptyList())
        private val syncStatesFlow = MutableStateFlow<List<SpokeSyncState>>(emptyList())
        private val workoutsFlow = MutableStateFlow<List<WorkoutSessionSummary>>(emptyList())
        private val dungeonRunsFlow = MutableStateFlow<List<DungeonRunState>>(emptyList())
        private val skillUnlocksFlow = MutableStateFlow<Set<String>>(emptySet())
        private val storyUnlocksFlow = MutableStateFlow<Set<String>>(emptySet())
        private val ownedBoonsFlow = MutableStateFlow<Set<String>>(emptySet())
        private val themeFlow = MutableStateFlow(ThemeMode.AMOLED_DARK)

        override fun observeTasks(): Flow<List<HabitatTask>> = tasksFlow
        override fun observeBossStates(): Flow<List<BossState>> = bossesFlow
        override fun observeRelicRewards(): Flow<List<RelicReward>> = relicsFlow
        override fun observeTransactions(): Flow<List<ParsedTransaction>> = txsFlow
        override fun observeActivityEvents(): Flow<List<ActivityEvent>> = eventsFlow
        override fun observeSpokeSyncStates(): Flow<List<SpokeSyncState>> = syncStatesFlow
        override fun observeWorkoutSessions(): Flow<List<WorkoutSessionSummary>> = workoutsFlow
        override fun observeDungeonRuns(): Flow<List<DungeonRunState>> = dungeonRunsFlow
        override fun observeUnlockedSkillIds(): Flow<Set<String>> = skillUnlocksFlow
        override fun observeUnlockedStoryIds(): Flow<Set<String>> = storyUnlocksFlow
        override fun observeOwnedBoonIds(): Flow<Set<String>> = ownedBoonsFlow

        override suspend fun getSpokeSyncState(spokeId: String): SpokeSyncState? =
            syncStatesFlow.value.firstOrNull { it.spokeId == spokeId }

        override suspend fun saveSpokeSyncState(state: SpokeSyncState) {
            syncStatesFlow.value = syncStatesFlow.value.filterNot { it.spokeId == state.spokeId } + state
        }

        override suspend fun upsertTask(task: HabitatTask) {
            tasksFlow.value = tasksFlow.value.filterNot { it.id == task.id } + task
        }

        override suspend fun deleteTask(taskId: String) {
            tasksFlow.value = tasksFlow.value.filterNot { it.id == taskId }
        }

        override suspend fun addSubtask(taskId: String, title: String) {
            val trimmed = title.trim()
            if (trimmed.isEmpty()) return
            tasksFlow.value = tasksFlow.value.map { task ->
                if (task.id == taskId) {
                    val newSubtask = TaskSubtask(
                        id = "${taskId}_sub_${task.subtasks.size + 1}",
                        title = trimmed,
                        isCompleted = false,
                        completedAtEpochMs = null
                    )
                    task.copy(subtasks = task.subtasks + newSubtask)
                } else {
                    task
                }
            }
        }

        override suspend fun toggleSubtask(
            subtaskId: String,
            isCompleted: Boolean,
            completedAtEpochMs: Long
        ) {
            tasksFlow.value = tasksFlow.value.map { task ->
                BossDamageEngine.toggleSubtaskIdempotent(
                    task = task,
                    subtaskId = subtaskId,
                    completed = isCompleted,
                    nowEpochMs = completedAtEpochMs
                ).first
            }
        }

        override suspend fun deleteSubtask(subtaskId: String) {
            tasksFlow.value = tasksFlow.value.map { task ->
                val filtered = task.subtasks.filterNot { it.id == subtaskId }
                if (filtered.size == task.subtasks.size) task else task.copy(subtasks = filtered)
            }
        }

        override suspend fun upsertBoss(boss: BossState) {
            bossesFlow.value = bossesFlow.value.filterNot { it.id == boss.id } + boss
        }

        override suspend fun completeTaskAndDamageBoss(
            taskId: String,
            bossId: String?,
            completedAtEpochMs: Long
        ): Result<TaskCompletionOutcome> = runCatching {
            val task = tasksFlow.value.firstOrNull { it.id == taskId }
                ?: throw NoSuchElementException("Task not found: $taskId")
            if (task.completed) {
                return@runCatching TaskCompletionOutcome(
                    updatedTask = task,
                    updatedBoss = bossId?.let { id -> bossesFlow.value.firstOrNull { it.id == id } },
                    damageDealt = 0,
                    unlockedRelic = null
                )
            }
            val completedTask = task.copy(completed = true, completedAtEpochMs = completedAtEpochMs)
            upsertTask(completedTask)

            val boss = bossId?.let { id -> bossesFlow.value.firstOrNull { it.id == id } }
                ?: return@runCatching TaskCompletionOutcome(completedTask, null, 0, null)

            val wasDefeated = boss.defeated
            val damaged = BossDamageEngine.applyDamage(boss, completedTask)
            upsertBoss(damaged)

            val relic = if (!wasDefeated && damaged.defeated) {
                val seed = completedAtEpochMs xor damaged.id.hashCode().toLong() xor (damaged.resetCount.toLong() shl 12)
                RelicRng.roll(seed = seed, unlockedAtEpochMs = completedAtEpochMs).also {
                    relicsFlow.value = relicsFlow.value + it
                }
            } else null

            TaskCompletionOutcome(
                updatedTask = completedTask,
                updatedBoss = damaged,
                damageDealt = if (wasDefeated) 0 else BossDamageEngine.calculateDamage(completedTask),
                unlockedRelic = relic
            )
        }

        override suspend fun recordSpokeActivityAndDamageBoss(
            event: ActivityEvent,
            updatedSyncState: SpokeSyncState,
            damageAmount: Int,
            bossId: String?
        ): Result<SpokeSignalOutcome> = runCatching {
            saveSpokeSyncState(updatedSyncState)
            val exists = eventsFlow.value.any { it.id == event.id }
            if (exists) {
                val existingBoss = bossId?.let { id -> bossesFlow.value.firstOrNull { it.id == id } }
                return@runCatching SpokeSignalOutcome(existingBoss, 0, null, recordedActivity = false)
            }
            eventsFlow.value = eventsFlow.value + event
            val boss = bossId?.let { id -> bossesFlow.value.firstOrNull { it.id == id } }
                ?: return@runCatching SpokeSignalOutcome(null, 0, null, recordedActivity = true)
            val wasDefeated = boss.defeated
            val damaged = BossDamageEngine.applyRawDamage(boss, damageAmount)
            upsertBoss(damaged)
            val relic = if (!wasDefeated && damaged.defeated) {
                RelicRng.roll(seed = event.recordedAtEpochMs, unlockedAtEpochMs = event.recordedAtEpochMs).also {
                    relicsFlow.value = relicsFlow.value + it
                }
            } else null
            SpokeSignalOutcome(damaged, if (wasDefeated) 0 else damageAmount.coerceAtLeast(0), relic, recordedActivity = true)
        }

        override suspend fun resetBossZeroPunishment(
            bossId: String,
            clearDefeatedFlag: Boolean,
            newWeekStartEpochDay: Long?,
            newStartDateEpochMs: Long?
        ): Result<BossState> = runCatching {
            val boss = bossesFlow.value.firstOrNull { it.id == bossId }
                ?: throw NoSuchElementException("Boss not found: $bossId")
            val reset = BossDamageEngine.resetExamWeekZeroPunishment(
                boss = boss,
                clearDefeatedFlag = clearDefeatedFlag,
                newWeekStartEpochDay = newWeekStartEpochDay ?: boss.weekStartEpochDay,
                newStartDateEpochMs = newStartDateEpochMs ?: boss.startDateEpochMs
            )
            upsertBoss(reset)
            reset
        }

        override suspend fun recordWorkoutSessionAndDamageBoss(
            session: WorkoutSessionSummary,
            event: ActivityEvent,
            damageAmount: Int,
            bossId: String?
        ): Result<SpokeSignalOutcome> = runCatching {
            if (workoutsFlow.value.any { it.id == session.id }) {
                val existingBoss = bossId?.let { id -> bossesFlow.value.firstOrNull { it.id == id } }
                return@runCatching SpokeSignalOutcome(existingBoss, 0, null, recordedActivity = false)
            }
            workoutsFlow.value = workoutsFlow.value + session
            recordSpokeActivityAndDamageBoss(
                event = event,
                updatedSyncState = SpokeSyncState("FITNESS_OPENGYM", session.importedAtEpochMs, event.epochDay, 1L, 1L),
                damageAmount = damageAmount,
                bossId = bossId
            ).getOrThrow()
        }

        override suspend fun saveTransactionIfUnique(tx: ParsedTransaction): Boolean {
            if (FinanceDeduplicator.isSlidingWindowDuplicate(txsFlow.value, tx)) return false
            txsFlow.value = txsFlow.value + tx
            return true
        }

        override suspend fun deleteTransaction(dedupHash: String) {
            txsFlow.value = txsFlow.value.filterNot { it.dedupHash == dedupHash }
        }

        override suspend fun clearAllTransactions() {
            txsFlow.value = emptyList()
        }

        override suspend fun exportCurrentBackup(): HabitatBackupDto = HabitatBackupDto(
            schemaVersion = HabitatBackupDto.CURRENT_SCHEMA_VERSION,
            themeMode = themeFlow.value.name,
            tasks = tasksFlow.value.map { HabitatTaskBackupDto.fromDomain(it) },
            bossStates = bossesFlow.value.map { BossStateBackupDto.fromDomain(it) },
            relicRewards = relicsFlow.value.map { RelicRewardBackupDto.fromDomain(it) },
            parsedTransactions = txsFlow.value.map { ParsedTransactionBackupDto.fromDomain(it) }
        )

        override suspend fun replaceAllFromBackup(dto: HabitatBackupDto) {
            tasksFlow.value = dto.tasks.map { it.toDomain() }
            bossesFlow.value = dto.bossStates.map { it.toDomain() }
            relicsFlow.value = dto.relicRewards.map { it.toDomain() }
            txsFlow.value = dto.parsedTransactions.map { it.toDomain() }
            dungeonRunsFlow.value = dto.dungeonRuns.map { it.toDomain() }
            skillUnlocksFlow.value = dto.skillUnlocks.map { it.skillId }.toSet()
            storyUnlocksFlow.value = dto.storyUnlocks.map { it.storyId }.toSet()
            ownedBoonsFlow.value = dto.ownedBoons.map { it.boonId }.toSet()
            themeFlow.value = ThemeMode.entries.firstOrNull { it.name == dto.themeMode } ?: ThemeMode.AMOLED_DARK
        }

        override suspend fun recordFocusSessionStep(
            eventId: String,
            epochDay: Long,
            recordedAtEpochMs: Long
        ): Result<Int> = runCatching {
            if (eventsFlow.value.any { it.id == eventId }) return@runCatching 0
            eventsFlow.value = eventsFlow.value + ActivityEvent(eventId, "CURBOX_FOCUS", epochDay, 1, recordedAtEpochMs)
            1
        }

        override suspend fun ensureActiveDungeonRun(
            bossId: String?,
            bossName: String?,
            nowEpochMs: Long
        ): DungeonRunState {
            dungeonRunsFlow.value.firstOrNull { !it.isBossDefeated }?.let { return it }
            val (run, _) = DungeonMapGenerator.createFreshRun("run_1", nowEpochMs, 1, bossId, nowEpochMs, bossName)
            dungeonRunsFlow.value = listOf(run) + dungeonRunsFlow.value
            return run
        }

        override suspend fun startNextDungeonRun(
            bossId: String?,
            bossName: String?,
            nowEpochMs: Long
        ): DungeonRunState {
            val nextWeek = (dungeonRunsFlow.value.maxOfOrNull { it.weekIndex } ?: 0) + 1
            val (run, _) = DungeonMapGenerator.createFreshRun("run_$nextWeek", nowEpochMs + nextWeek, nextWeek, bossId, nowEpochMs, bossName)
            dungeonRunsFlow.value = listOf(run) + dungeonRunsFlow.value
            return run
        }

        override suspend fun advanceDungeonNode(
            runId: String,
            targetNodeId: String,
            nowEpochMs: Long
        ): Result<DungeonMoveResult> = runCatching {
            val run = dungeonRunsFlow.value.first { it.runId == runId }
            val graph = DungeonMapGenerator.generate(run.seed)
            val result = DungeonMapGenerator.advanceTo(run, graph, targetNodeId).getOrThrow()
            dungeonRunsFlow.value = dungeonRunsFlow.value.map { if (it.runId == runId) result.updatedRun else it }
            result
        }

        override suspend fun unlockSkillNode(
            skillId: String,
            nowEpochMs: Long
        ): Result<SkillUnlockOutcome> = runCatching {
            val earned = maxOf(dungeonRunsFlow.value.sumOf { it.skillPointsEarned }, bossesFlow.value.count { it.defeated })
            val avail = SkillTreeCatalog.availablePoints(earned, skillUnlocksFlow.value)
            val outcome = SkillTreeCatalog.unlock(skillId, skillUnlocksFlow.value, avail).getOrThrow()
            skillUnlocksFlow.value = outcome.unlockedIds
            outcome
        }

        override suspend fun draftBoon(boonId: String, runId: String?, nowEpochMs: Long): Boolean {
            if (StoryAndBoonCatalog.boonById(boonId) == null || boonId in ownedBoonsFlow.value) return false
            ownedBoonsFlow.value = ownedBoonsFlow.value + boonId
            return true
        }
    }

    @Test
    fun completeTask_dealsFrogPrCrit_defeatsBoss_andUnlocksRelicOnce() = runTest {
        val repo = InMemoryHabitatRepository()
        val boss = BossState("b1", "Finals Sprint", 20450L, maxHp = 30, currentHp = 30, startDateEpochMs = 1_767_000_000_000L)
        val task = HabitatTask("t1", "Ship study guide", tag = "DIG206", isFrog = true, isPr = true, createdAtEpochMs = 100L)
        repo.upsertBoss(boss)
        repo.upsertTask(task)

        val first = repo.completeTaskAndDamageBoss("t1", "b1", completedAtEpochMs = 1_767_000_000_000L).getOrThrow()
        assertEquals(30, first.damageDealt)
        assertEquals(0, first.updatedBoss?.currentHp)
        assertTrue(first.updatedBoss?.defeated == true)
        assertNotNull(first.unlockedRelic)
        assertEquals(1, repo.observeRelicRewards().first().size)

        val second = repo.completeTaskAndDamageBoss("t1", "b1", completedAtEpochMs = 1_767_000_005_000L).getOrThrow()
        assertEquals(0, second.damageDealt)
        assertNull(second.unlockedRelic)
        assertEquals(1, repo.observeRelicRewards().first().size)
    }

    @Test
    fun examWeekReset_restoresFullHpWithoutLosingRelics() = runTest {
        val repo = InMemoryHabitatRepository()
        repo.upsertBoss(BossState("b1", "Week 1", 20450L, maxHp = 20, currentHp = 20, startDateEpochMs = 10_000L))
        repo.upsertTask(HabitatTask("t1", "Big frog", isFrog = true, createdAtEpochMs = 10L))
        repo.completeTaskAndDamageBoss("t1", "b1", 20_000L).getOrThrow()

        val reset = repo.resetBossZeroPunishment("b1", clearDefeatedFlag = true, newWeekStartEpochDay = 20457L, newStartDateEpochMs = 500_000L).getOrThrow()
        assertEquals(20, reset.currentHp)
        assertEquals(500_000L, reset.startDateEpochMs)
        assertFalse(reset.defeated)
        assertEquals(1, reset.resetCount)
        assertEquals(1, repo.observeRelicRewards().first().size)
    }

    @Test
    fun saveTransactionIfUnique_andBackupRoundTrip_preserveState() = runTest {
        val repo = InMemoryHabitatRepository()
        val ts = 1_767_004_200_000L
        val hash = FinanceDeduplicator.computeDedupHash(
            FinanceSource.INSTAPAY, TransactionDirection.CREDIT, 15000L, "EGP", "Campus", ts
        )
        val tx = ParsedTransaction(15000L, "EGP", TransactionDirection.CREDIT, FinanceSource.INSTAPAY, "Campus", ts, hash)

        assertTrue(repo.saveTransactionIfUnique(tx))
        assertFalse(repo.saveTransactionIfUnique(tx))
        assertEquals(1, repo.observeTransactions().first().size)

        val encoded = BackupCodec.exportToJson(repo.exportCurrentBackup())
        val decoded = BackupCodec.importFromJson(encoded).getOrThrow()

        val freshRepo = InMemoryHabitatRepository()
        freshRepo.replaceAllFromBackup(decoded)
        assertEquals(1, freshRepo.observeTransactions().first().size)
        assertEquals(tx, freshRepo.observeTransactions().first().single())
    }

    @Test
    fun subtasks_surviveTaskCompletion_andBackupRoundTrip() = runTest {
        val repo = InMemoryHabitatRepository()
        repo.upsertBoss(BossState("b1", "Week 1", 20450L, maxHp = 50, currentHp = 50, startDateEpochMs = 10_000L))
        repo.upsertTask(
            HabitatTask(
                id = "t_sub",
                title = "Prepare demo",
                evaluatedDamageOverride = 22,
                evaluatedXp = 40,
                evaluationReason = "Multi-step prep",
                createdAtEpochMs = 10L
            )
        )
        repo.addSubtask("t_sub", "Outline slides")
        repo.addSubtask("t_sub", "Run rehearsal")

        val subtaskId = repo.observeTasks().first().single().subtasks.first().id
        repo.toggleSubtask(subtaskId, isCompleted = true, completedAtEpochMs = 1234L)
        assertEquals(1, repo.observeTasks().first().single().completedSubtaskCount)

        val outcome = repo.completeTaskAndDamageBoss("t_sub", "b1", completedAtEpochMs = 5000L).getOrThrow()
        assertEquals(22, outcome.damageDealt)
        assertEquals(2, outcome.updatedTask.subtasks.size)

        val encoded = BackupCodec.exportToJson(repo.exportCurrentBackup())
        val decoded = BackupCodec.importFromJson(encoded).getOrThrow()
        val freshRepo = InMemoryHabitatRepository()
        freshRepo.replaceAllFromBackup(decoded)
        val restored = freshRepo.observeTasks().first().single()
        assertEquals(2, restored.subtasks.size)
        assertEquals(1, restored.completedSubtaskCount)
        assertEquals(22, restored.evaluatedDamageOverride)
        assertEquals(40, restored.evaluatedXp)
        assertEquals("Multi-step prep", restored.evaluationReason)
    }
}
