package com.habitat.companion.v3.core.data.db

import androidx.room.withTransaction
import com.habitat.companion.v3.core.data.backup.BossStateBackupDto
import com.habitat.companion.v3.core.data.backup.DungeonRunBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.backup.HabitatTaskBackupDto
import com.habitat.companion.v3.core.data.backup.OwnedBoonBackupDto
import com.habitat.companion.v3.core.data.backup.ParsedTransactionBackupDto
import com.habitat.companion.v3.core.data.backup.RelicRewardBackupDto
import com.habitat.companion.v3.core.data.backup.SkillUnlockBackupDto
import com.habitat.companion.v3.core.data.backup.StoryUnlockBackupDto
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.BossThemeUnlockResolver
import com.habitat.companion.v3.core.domain.rpg.CombatModifierBundle
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGraph
import com.habitat.companion.v3.core.domain.rpg.DungeonMoveResult
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRng
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.SkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.SkillUnlockOutcome
import com.habitat.companion.v3.core.domain.rpg.StoryAndBoonCatalog
import com.habitat.companion.v3.core.domain.rpg.StoryUnlockTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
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
    private val dungeonRunDao = database.dungeonRunDao()
    private val skillUnlockDao = database.skillUnlockDao()
    private val storyUnlockDao = database.storyUnlockDao()
    private val ownedBoonDao = database.ownedBoonDao()

    private val graphJsonCodec = Json { ignoreUnknownKeys = true }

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

    override fun observeDungeonRuns(): Flow<List<DungeonRunState>> =
        dungeonRunDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeUnlockedSkillIds(): Flow<Set<String>> =
        skillUnlockDao.observeAll().map { rows -> rows.map { it.skillId }.toSet() }

    override fun observeUnlockedStoryIds(): Flow<Set<String>> =
        storyUnlockDao.observeAll().map { rows -> rows.map { it.storyId }.toSet() }

    override fun observeOwnedBoonIds(): Flow<Set<String>> =
        ownedBoonDao.observeAll().map { rows -> rows.map { it.boonId }.toSet() }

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
        var bossThemesToSync: Set<String>? = null
        database.withTransaction {
            val existing = subtaskDao.getById(subtaskId) ?: return@withTransaction
            val becameCompleted = !existing.isCompleted && isCompleted
            val timestamp = if (isCompleted) (existing.completedAtEpochMs ?: completedAtEpochMs) else null
            subtaskDao.setCompleted(subtaskId, isCompleted, timestamp)

            if (becameCompleted) {
                val eventId = "subtask_done_$subtaskId"
                val inserted = activityEventDao.insertIgnore(
                    ActivityEventEntity(
                        id = eventId,
                        source = "SUBTASK",
                        epochDay = completedAtEpochMs / BossDamageEngine.MILLIS_PER_DAY,
                        count = 1,
                        recordedAtEpochMs = completedAtEpochMs
                    )
                ) != -1L
                if (inserted) {
                    val modifiers = currentModifiersLocked()
                    val microDmg = BossDamageEngine.calculateSubtaskMicroDamage(modifiers)
                    if (microDmg > 0) {
                        val activeBoss = bossDao.getAllOnce().firstOrNull { !it.defeated }
                        if (activeBoss != null) {
                            val dmgOutcome = applyDamageAndMaybeAwardRelic(
                                bossId = activeBoss.id,
                                rawDamage = microDmg,
                                timestampEpochMs = completedAtEpochMs
                            )
                            if (dmgOutcome.bossDefeatedNow) {
                                bossThemesToSync = computeUnlockedThemesLocked()
                            }
                        }
                    }
                    // Award 1 step for every 2 completed subtasks (idempotent via activity_events count)
                    val subtaskEventCount = activityEventDao.observeAll().first().count { it.source == "SUBTASK" }
                    if (subtaskEventCount % 2 == 0) {
                        awardStepsToActiveRunLocked(steps = 1, nowEpochMs = completedAtEpochMs)
                    }
                }
            }
        }
        bossThemesToSync?.let { syncUnlockedBossThemes(it) }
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
        var themesToSync: Set<String>? = null
        val outcome = database.withTransaction {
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

            val modifiers = currentModifiersLocked()
            val damage = BossDamageEngine.calculateDamage(completedTask, modifiers)
            val bossResult = applyDamageAndMaybeAwardRelic(bossId, damage, completedAtEpochMs)

            // Award real dungeon step(s): +1 per completed task, plus bonus stride step if skill/boon active.
            val completedTaskCount = taskDao.getAllOnce().count { it.completed }
            val bonusStep = if (modifiers.bonusStepEveryNTasks > 0 && completedTaskCount % modifiers.bonusStepEveryNTasks == 0) 1 else 0
            val totalSteps = 1 + bonusStep
            awardStepsToActiveRunLocked(steps = totalSteps, nowEpochMs = completedAtEpochMs)

            val unlockedThemes = if (bossResult.bossDefeatedNow) {
                computeUnlockedThemesLocked().also { themesToSync = it }
            } else emptySet()

            TaskCompletionOutcome(
                updatedTask = completedTask,
                updatedBoss = bossResult.boss,
                damageDealt = bossResult.damageDealt,
                unlockedRelic = bossResult.relic,
                stepsAwarded = totalSteps,
                bossDefeatedNow = bossResult.bossDefeatedNow,
                newlyUnlockedStoryId = bossResult.storyIdUnlocked,
                newlyUnlockedThemes = unlockedThemes
            )
        }
        themesToSync?.let { syncUnlockedBossThemes(it) }
        outcome
    }

    override suspend fun recordSpokeActivityAndDamageBoss(
        event: ActivityEvent,
        updatedSyncState: SpokeSyncState,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome> = runCatching {
        var themesToSync: Set<String>? = null
        val outcome = database.withTransaction {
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
            awardStepsToActiveRunLocked(steps = 1, nowEpochMs = event.recordedAtEpochMs)

            val unlockedThemes = if (bossResult.bossDefeatedNow) {
                computeUnlockedThemesLocked().also { themesToSync = it }
            } else emptySet()

            SpokeSignalOutcome(
                updatedBoss = bossResult.boss,
                damageDealt = bossResult.damageDealt,
                unlockedRelic = bossResult.relic,
                recordedActivity = true,
                stepsAwarded = 1,
                bossDefeatedNow = bossResult.bossDefeatedNow,
                newlyUnlockedStoryId = bossResult.storyIdUnlocked,
                newlyUnlockedThemes = unlockedThemes
            )
        }
        themesToSync?.let { syncUnlockedBossThemes(it) }
        outcome
    }

    override suspend fun recordWorkoutSessionAndDamageBoss(
        session: WorkoutSessionSummary,
        event: ActivityEvent,
        damageAmount: Int,
        bossId: String?
    ): Result<SpokeSignalOutcome> = runCatching {
        var themesToSync: Set<String>? = null
        val outcome = database.withTransaction {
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
            val modifiers = currentModifiersLocked()
            val adjustedDamage = if (session.prCount > 0) damageAmount + modifiers.prDamageBonus else damageAmount
            val bossResult = applyDamageAndMaybeAwardRelic(bossId, adjustedDamage, session.importedAtEpochMs)
            val stepsEarned = if (session.prCount > 0) 2 else 1
            awardStepsToActiveRunLocked(steps = stepsEarned, nowEpochMs = session.importedAtEpochMs)

            val unlockedThemes = if (bossResult.bossDefeatedNow) {
                computeUnlockedThemesLocked().also { themesToSync = it }
            } else emptySet()

            SpokeSignalOutcome(
                updatedBoss = bossResult.boss,
                damageDealt = bossResult.damageDealt,
                unlockedRelic = bossResult.relic,
                recordedActivity = true,
                stepsAwarded = stepsEarned,
                bossDefeatedNow = bossResult.bossDefeatedNow,
                newlyUnlockedStoryId = bossResult.storyIdUnlocked,
                newlyUnlockedThemes = unlockedThemes
            )
        }
        themesToSync?.let { syncUnlockedBossThemes(it) }
        outcome
    }

    override suspend fun recordFocusSessionStep(
        eventId: String,
        epochDay: Long,
        recordedAtEpochMs: Long
    ): Result<Int> = runCatching {
        database.withTransaction {
            val inserted = activityEventDao.insertIgnore(
                ActivityEventEntity(
                    id = eventId,
                    source = "CURBOX_FOCUS",
                    epochDay = epochDay,
                    count = 1,
                    recordedAtEpochMs = recordedAtEpochMs
                )
            ) != -1L
            if (!inserted) return@withTransaction 0
            awardStepsToActiveRunLocked(steps = 1, nowEpochMs = recordedAtEpochMs)
            1
        }
    }

    private data class BossDamageResult(
        val boss: BossState?,
        val damageDealt: Int,
        val relic: RelicReward?,
        val bossDefeatedNow: Boolean,
        val storyIdUnlocked: String?
    )

    private suspend fun applyDamageAndMaybeAwardRelic(
        bossId: String?,
        rawDamage: Int,
        timestampEpochMs: Long
    ): BossDamageResult {
        val bossEntity = bossId?.let { bossDao.getById(it) }
            ?: return BossDamageResult(null, 0, null, bossDefeatedNow = false, storyIdUnlocked = null)

        val prevBoss = bossEntity.toDomain()
        val wasDefeated = prevBoss.defeated
        val damagedBoss = BossDamageEngine.applyRawDamage(prevBoss, rawDamage)
        bossDao.upsert(BossStateEntity.fromDomain(damagedBoss))

        var unlockedRelic: RelicReward? = null
        var storyUnlocked: String? = null
        val defeatedNow = !wasDefeated && damagedBoss.defeated
        if (defeatedNow) {
            val seed = timestampEpochMs xor damagedBoss.id.hashCode().toLong() xor (damagedBoss.resetCount.toLong() shl 12)
            unlockedRelic = RelicRng.roll(seed = seed, unlockedAtEpochMs = timestampEpochMs)
            relicDao.upsert(RelicRewardEntity.fromDomain(unlockedRelic))

            // Mark active dungeon run defeated & award +1 legitimate Skill Point.
            val activeRun = dungeonRunDao.getActiveRun()?.toDomain()
            if (activeRun != null) {
                val bossNodeId = runCatching { decodeGraph(activeRun).bossNode().id }.getOrNull()
                dungeonRunDao.upsert(
                    DungeonRunEntity.fromDomain(
                        activeRun.copy(
                            isBossDefeated = true,
                            currentNodeId = bossNodeId ?: activeRun.currentNodeId,
                            visitedNodeIds = if (bossNodeId != null && bossNodeId !in activeRun.visitedSet) {
                                activeRun.visitedNodeIds + bossNodeId
                            } else activeRun.visitedNodeIds,
                            skillPointsEarned = activeRun.skillPointsEarned + 1
                        )
                    )
                )
            }

            // Unlock next BOSS_DEFEAT story beat monotonically.
            val existingStoryIds = storyUnlockDao.getAllOnce().map { it.storyId }.toSet()
            val nextBeat = StoryAndBoonCatalog.nextStoryBeatToUnlock(existingStoryIds, StoryUnlockTrigger.BOSS_DEFEAT)
            if (nextBeat != null) {
                storyUnlockDao.insertIgnore(
                    StoryUnlockEntity(
                        storyId = nextBeat.id,
                        runId = activeRun?.runId,
                        unlockedAtEpochMs = timestampEpochMs
                    )
                )
                storyUnlocked = nextBeat.id
            }
        }
        return BossDamageResult(
            boss = damagedBoss,
            damageDealt = if (wasDefeated) 0 else rawDamage.coerceAtLeast(0),
            relic = unlockedRelic,
            bossDefeatedNow = defeatedNow,
            storyIdUnlocked = storyUnlocked
        )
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

    override suspend fun ensureActiveDungeonRun(
        bossId: String?,
        bossName: String?,
        nowEpochMs: Long
    ): DungeonRunState = database.withTransaction {
        val existing = dungeonRunDao.getActiveRun()?.toDomain()
            ?: dungeonRunDao.getAllOnce().firstOrNull()?.toDomain()
        if (existing != null) return@withTransaction existing
        createAndInsertRunLocked(bossId, bossName, nowEpochMs, nextWeekIndex = 1)
    }

    override suspend fun startNextDungeonRun(
        bossId: String?,
        bossName: String?,
        nowEpochMs: Long
    ): DungeonRunState = database.withTransaction {
        val all = dungeonRunDao.getAllOnce()
        val nextWeek = (all.maxOfOrNull { it.weekIndex } ?: 0) + 1
        createAndInsertRunLocked(bossId, bossName, nowEpochMs, nextWeekIndex = nextWeek)
    }

    private suspend fun createAndInsertRunLocked(
        bossId: String?,
        bossName: String?,
        nowEpochMs: Long,
        nextWeekIndex: Int
    ): DungeonRunState {
        val seed = (nowEpochMs xor (nextWeekIndex.toLong() * 0x9E3779B97F4A7C15uL.toLong()))
        val runId = "run_w${nextWeekIndex}_${UUID.randomUUID().toString().take(8)}"
        val (run, graph) = DungeonMapGenerator.createFreshRun(
            runId = runId,
            seed = seed,
            weekIndex = nextWeekIndex,
            bossId = bossId,
            startedAtEpochMs = nowEpochMs,
            bossName = bossName
        )
        val withGraph = run.copy(
            graphJson = graphJsonCodec.encodeToString(DungeonMapGraph.serializer(), graph)
        )
        dungeonRunDao.upsert(DungeonRunEntity.fromDomain(withGraph))
        return withGraph
    }

    override suspend fun advanceDungeonNode(
        runId: String,
        targetNodeId: String,
        nowEpochMs: Long
    ): Result<DungeonMoveResult> = runCatching {
        database.withTransaction {
            val entity = dungeonRunDao.getById(runId)
                ?: throw NoSuchElementException("Dungeon run not found: $runId")
            val run = entity.toDomain()
            val graph = decodeGraph(run)
            val modifiers = currentModifiersLocked()

            val moveResult = DungeonMapGenerator.advanceTo(
                run = run,
                graph = graph,
                targetNodeId = targetNodeId,
                lootSkillPointBonus = modifiers.lootCacheSkillPointBonus
            ).getOrThrow()

            dungeonRunDao.upsert(DungeonRunEntity.fromDomain(moveResult.updatedRun))

            if (moveResult.unlockedStoryBeacon) {
                val existingStories = storyUnlockDao.getAllOnce().map { it.storyId }.toSet()
                val nextBeat = StoryAndBoonCatalog.nextStoryBeatToUnlock(
                    existingStories,
                    StoryUnlockTrigger.STORY_BEACON
                )
                if (nextBeat != null) {
                    storyUnlockDao.insertIgnore(
                        StoryUnlockEntity(
                            storyId = nextBeat.id,
                            runId = runId,
                            unlockedAtEpochMs = nowEpochMs
                        )
                    )
                }
            }
            moveResult
        }
    }

    override suspend fun unlockSkillNode(
        skillId: String,
        nowEpochMs: Long
    ): Result<SkillUnlockOutcome> = runCatching {
        database.withTransaction {
            val unlocked = skillUnlockDao.getAllOnce().map { it.skillId }.toSet()
            val totalEarned = totalEarnedSkillPointsLocked()
            val available = SkillTreeCatalog.availablePoints(totalEarned, unlocked)
            val outcome = SkillTreeCatalog.unlock(skillId, unlocked, available).getOrThrow()
            if (outcome.newlyUnlocked) {
                skillUnlockDao.insertIgnore(SkillUnlockEntity(skillId, nowEpochMs))
            }
            outcome
        }
    }

    override suspend fun draftBoon(
        boonId: String,
        runId: String?,
        nowEpochMs: Long
    ): Boolean {
        if (StoryAndBoonCatalog.boonById(boonId) == null) return false
        return ownedBoonDao.insertIgnore(OwnedBoonEntity(boonId, runId, nowEpochMs)) != -1L
    }

    private suspend fun awardStepsToActiveRunLocked(steps: Int, nowEpochMs: Long) {
        if (steps <= 0) return
        val active = dungeonRunDao.getActiveRun()?.toDomain()
            ?: run {
                val activeBoss = bossDao.getAllOnce().firstOrNull { !it.defeated }
                createAndInsertRunLocked(activeBoss?.id, activeBoss?.name, nowEpochMs, nextWeekIndex = (dungeonRunDao.getAllOnce().maxOfOrNull { it.weekIndex } ?: 0) + 1)
            }
        dungeonRunDao.upsert(
            DungeonRunEntity.fromDomain(
                active.copy(availableSteps = active.availableSteps + steps)
            )
        )
    }

    private suspend fun currentModifiersLocked(): CombatModifierBundle {
        val skillIds = skillUnlockDao.getAllOnce().map { it.skillId }.toSet()
        val boonIds = ownedBoonDao.getAllOnce().map { it.boonId }.toSet()
        return (SkillTreeCatalog.aggregateModifiers(skillIds) + StoryAndBoonCatalog.aggregateBoonModifiers(boonIds)).clamped()
    }

    private suspend fun totalEarnedSkillPointsLocked(): Int {
        val runs = dungeonRunDao.getAllOnce()
        val bosses = bossDao.getAllOnce()
        val fromRuns = runs.sumOf { it.skillPointsEarned }
        // Guarantee defeated bosses outside an active run also grant at least 1 SP total floor.
        val defeatedBossCount = bosses.count { it.defeated }
        return maxOf(fromRuns, defeatedBossCount)
    }

    private suspend fun computeUnlockedThemesLocked(): Set<String> {
        val bosses = bossDao.getAllOnce().map { it.toDomain() }
        val runs = dungeonRunDao.getAllOnce().map { it.toDomain() }
        return BossThemeUnlockResolver.resolveUnlockedThemeIds(bosses, runs)
    }

    private suspend fun syncUnlockedBossThemes(resolvedUnlocked: Set<String>) {
        if (resolvedUnlocked.isEmpty()) return
        val currentConfig = preferencesRepository.uiConfig.first()
        val merged = currentConfig.unlockedBossThemeIds + resolvedUnlocked
        if (merged != currentConfig.unlockedBossThemeIds) {
            preferencesRepository.setUiConfig(currentConfig.copy(unlockedBossThemeIds = merged))
        }
    }

    private fun decodeGraph(run: DungeonRunState): DungeonMapGraph {
        val raw = run.graphJson
        if (!raw.isNullOrBlank()) {
            runCatching {
                return graphJsonCodec.decodeFromString(DungeonMapGraph.serializer(), raw)
            }
        }
        return DungeonMapGenerator.generate(run.seed)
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
            parsedTransactions = txDao.getAllOnce().map { ParsedTransactionBackupDto.fromDomain(it.toDomain()) },
            dungeonRuns = dungeonRunDao.getAllOnce().map { DungeonRunBackupDto.fromDomain(it.toDomain()) },
            skillUnlocks = skillUnlockDao.getAllOnce().map { SkillUnlockBackupDto(it.skillId, it.unlockedAtEpochMs) },
            storyUnlocks = storyUnlockDao.getAllOnce().map { StoryUnlockBackupDto(it.storyId, it.runId, it.unlockedAtEpochMs) },
            ownedBoons = ownedBoonDao.getAllOnce().map { OwnedBoonBackupDto(it.boonId, it.runId, it.draftedAtEpochMs) }
        )
    }

    override suspend fun replaceAllFromBackup(dto: HabitatBackupDto) {
        var resolvedThemes: Set<String> = emptySet()
        database.withTransaction {
            subtaskDao.deleteAll()
            taskDao.deleteAll()
            bossDao.deleteAll()
            relicDao.deleteAll()
            txDao.deleteAll()
            dungeonRunDao.deleteAll()
            skillUnlockDao.deleteAll()
            storyUnlockDao.deleteAll()
            ownedBoonDao.deleteAll()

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
            if (dto.dungeonRuns.isNotEmpty()) {
                dungeonRunDao.upsertAll(dto.dungeonRuns.map { DungeonRunEntity.fromDomain(it.toDomain()) })
            }
            if (dto.skillUnlocks.isNotEmpty()) {
                skillUnlockDao.insertAllIgnore(dto.skillUnlocks.map { SkillUnlockEntity(it.skillId, it.unlockedAtEpochMs) })
            }
            if (dto.storyUnlocks.isNotEmpty()) {
                storyUnlockDao.insertAllIgnore(dto.storyUnlocks.map { StoryUnlockEntity(it.storyId, it.runId, it.unlockedAtEpochMs) })
            }
            if (dto.ownedBoons.isNotEmpty()) {
                ownedBoonDao.insertAllIgnore(dto.ownedBoons.map { OwnedBoonEntity(it.boonId, it.runId, it.draftedAtEpochMs) })
            }
            resolvedThemes = computeUnlockedThemesLocked()
        }
        val restoredTheme = ThemeMode.entries.firstOrNull { it.name == dto.themeMode } ?: ThemeMode.AMOLED_DARK
        preferencesRepository.setThemeMode(restoredTheme)
        val currentConfig = preferencesRepository.uiConfig.first()
        if (currentConfig.unlockedBossThemeIds != resolvedThemes) {
            preferencesRepository.setUiConfig(currentConfig.copy(unlockedBossThemeIds = resolvedThemes))
        }
    }
}
