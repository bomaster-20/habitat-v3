package com.habitat.companion.v3.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.SpokeSyncState
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.Locale

@Entity(tableName = "tasks")
data class HabitatTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val tag: String = "",
    val isFrog: Boolean,
    val isPr: Boolean,
    val completed: Boolean,
    val completedAtEpochMs: Long?,
    val createdAtEpochMs: Long,
    val evaluatedDamageOverride: Int? = null,
    val evaluatedXp: Int? = null,
    val evaluationReason: String? = null
) {
    fun toDomain(subtasks: List<TaskSubtask> = emptyList()) = HabitatTask(
        id = id,
        title = title,
        tag = tag,
        isFrog = isFrog,
        isPr = isPr,
        completed = completed,
        completedAtEpochMs = completedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        subtasks = subtasks,
        evaluatedDamageOverride = evaluatedDamageOverride,
        evaluatedXp = evaluatedXp,
        evaluationReason = evaluationReason
    )

    companion object {
        fun fromDomain(t: HabitatTask) = HabitatTaskEntity(
            id = t.id,
            title = t.title,
            tag = t.tag,
            isFrog = t.isFrog,
            isPr = t.isPr,
            completed = t.completed,
            completedAtEpochMs = t.completedAtEpochMs,
            createdAtEpochMs = t.createdAtEpochMs,
            evaluatedDamageOverride = t.evaluatedDamageOverride,
            evaluatedXp = t.evaluatedXp,
            evaluationReason = t.evaluationReason
        )
    }
}

@Entity(
    tableName = "task_subtasks",
    foreignKeys = [
        ForeignKey(
            entity = HabitatTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class TaskSubtaskEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val title: String,
    val isCompleted: Boolean,
    val completedAtEpochMs: Long?,
    val position: Int
) {
    fun toDomain() = TaskSubtask(
        id = id,
        title = title,
        isCompleted = isCompleted,
        completedAtEpochMs = completedAtEpochMs
    )

    companion object {
        fun fromDomain(taskId: String, s: TaskSubtask, position: Int) = TaskSubtaskEntity(
            id = s.id,
            taskId = taskId,
            title = s.title,
            isCompleted = s.isCompleted,
            completedAtEpochMs = s.completedAtEpochMs,
            position = position
        )
    }
}

@Entity(tableName = "boss_states")
data class BossStateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val weekStartEpochDay: Long,
    val maxHp: Int,
    val currentHp: Int,
    val defeated: Boolean,
    val resetCount: Int,
    val startDateEpochMs: Long = 0L
) {
    fun toDomain() = BossState(id, name, weekStartEpochDay, maxHp, currentHp, defeated, resetCount, startDateEpochMs)

    companion object {
        fun fromDomain(b: BossState) = BossStateEntity(
            b.id, b.name, b.weekStartEpochDay, b.maxHp, b.currentHp, b.defeated, b.resetCount, b.startDateEpochMs
        )
    }
}

@Entity(tableName = "relic_rewards")
data class RelicRewardEntity(
    @PrimaryKey val id: String,
    val name: String,
    val rarity: String,
    val seed: Long,
    val unlockedAtEpochMs: Long
) {
    fun toDomain() = RelicReward(
        id = id,
        name = name,
        rarity = RelicRarity.valueOf(rarity),
        seed = seed,
        unlockedAtEpochMs = unlockedAtEpochMs
    )

    companion object {
        fun fromDomain(r: RelicReward) = RelicRewardEntity(
            r.id, r.name, r.rarity.name, r.seed, r.unlockedAtEpochMs
        )
    }
}

@Entity(
    tableName = "parsed_transactions",
    indices = [
        Index(value = ["dedupHash"], unique = true),
        Index(
            value = ["source", "direction", "amountMinorUnits", "currency", "normalizedMerchant", "timestampEpochMs"],
            name = "idx_tx_sliding_window"
        )
    ]
)
data class ParsedTransactionEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val amountMinorUnits: Long,
    val currency: String,
    val direction: String,
    val source: String,
    val merchantOrCounterparty: String,
    val timestampEpochMs: Long,
    val dedupHash: String,
    val normalizedMerchant: String = ""
) {
    fun toDomain() = ParsedTransaction(
        amountMinorUnits = amountMinorUnits,
        currency = currency,
        direction = TransactionDirection.valueOf(direction),
        source = FinanceSource.valueOf(source),
        merchantOrCounterparty = merchantOrCounterparty,
        timestampEpochMs = timestampEpochMs,
        dedupHash = dedupHash
    )

    companion object {
        fun fromDomain(t: ParsedTransaction) = ParsedTransactionEntity(
            amountMinorUnits = t.amountMinorUnits,
            currency = t.currency.trim().uppercase(Locale.ROOT),
            direction = t.direction.name,
            source = t.source.name,
            merchantOrCounterparty = t.merchantOrCounterparty,
            timestampEpochMs = t.timestampEpochMs,
            dedupHash = t.dedupHash,
            normalizedMerchant = FinanceDeduplicator.normalizeMerchant(t.merchantOrCounterparty)
        )
    }
}

@Entity(tableName = "spoke_sync_state")
data class SpokeSyncStateEntity(
    @PrimaryKey val spokeId: String,
    val lastSyncedEpochMs: Long,
    val lastDateEpochDay: Long,
    val lastMetricCount: Long,
    val appliedDeltaToday: Long,
    val lastCursorHash: String
) {
    fun toDomain() = SpokeSyncState(
        spokeId = spokeId,
        lastSyncedEpochMs = lastSyncedEpochMs,
        lastDateEpochDay = lastDateEpochDay,
        lastMetricCount = lastMetricCount,
        appliedDeltaToday = appliedDeltaToday,
        lastCursorHash = lastCursorHash
    )

    companion object {
        fun fromDomain(s: SpokeSyncState) = SpokeSyncStateEntity(
            spokeId = s.spokeId,
            lastSyncedEpochMs = s.lastSyncedEpochMs,
            lastDateEpochDay = s.lastDateEpochDay,
            lastMetricCount = s.lastMetricCount,
            appliedDeltaToday = s.appliedDeltaToday,
            lastCursorHash = s.lastCursorHash
        )
    }
}

@Entity(tableName = "activity_events")
data class ActivityEventEntity(
    @PrimaryKey val id: String,
    val source: String,
    val epochDay: Long,
    val count: Int,
    val recordedAtEpochMs: Long
) {
    fun toDomain() = ActivityEvent(
        id = id,
        source = source,
        epochDay = epochDay,
        count = count,
        recordedAtEpochMs = recordedAtEpochMs
    )

    companion object {
        fun fromDomain(e: ActivityEvent) = ActivityEventEntity(
            id = e.id,
            source = e.source,
            epochDay = e.epochDay,
            count = e.count,
            recordedAtEpochMs = e.recordedAtEpochMs
        )
    }
}

@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val dateIso: String,
    val startedAtEpochMs: Long,
    val durationMin: Int,
    val setCount: Int,
    val totalVolumeKg: Double,
    val prCount: Int,
    val importedAtEpochMs: Long
) {
    fun toDomain() = WorkoutSessionSummary(
        id = id,
        name = name,
        dateIso = dateIso,
        startedAtEpochMs = startedAtEpochMs,
        durationMin = durationMin,
        setCount = setCount,
        totalVolumeKg = totalVolumeKg,
        prCount = prCount,
        importedAtEpochMs = importedAtEpochMs
    )

    companion object {
        fun fromDomain(w: WorkoutSessionSummary) = WorkoutSessionEntity(
            id = w.id,
            name = w.name,
            dateIso = w.dateIso,
            startedAtEpochMs = w.startedAtEpochMs,
            durationMin = w.durationMin,
            setCount = w.setCount,
            totalVolumeKg = w.totalVolumeKg,
            prCount = w.prCount,
            importedAtEpochMs = w.importedAtEpochMs
        )
    }
}

private val stringListJson = Json { ignoreUnknownKeys = true }

@Entity(tableName = "dungeon_runs")
data class DungeonRunEntity(
    @PrimaryKey val runId: String,
    val seed: Long,
    val weekIndex: Int,
    val bossId: String?,
    val currentNodeId: String,
    val visitedNodeIdsJson: String,
    val availableSteps: Int,
    val lootCollectedCount: Int,
    val isBossDefeated: Boolean,
    val startedAtEpochMs: Long,
    val skillPointsEarned: Int,
    val graphJson: String? = null
) {
    fun toDomain(): DungeonRunState {
        val visited = runCatching {
            stringListJson.decodeFromString(ListSerializer(String.serializer()), visitedNodeIdsJson)
        }.getOrDefault(listOf(currentNodeId))
        return DungeonRunState(
            runId = runId,
            seed = seed,
            weekIndex = weekIndex,
            bossId = bossId,
            currentNodeId = currentNodeId,
            visitedNodeIds = visited,
            availableSteps = availableSteps,
            lootCollectedCount = lootCollectedCount,
            isBossDefeated = isBossDefeated,
            startedAtEpochMs = startedAtEpochMs,
            skillPointsEarned = skillPointsEarned,
            graphJson = graphJson
        )
    }

    companion object {
        fun fromDomain(r: DungeonRunState): DungeonRunEntity = DungeonRunEntity(
            runId = r.runId,
            seed = r.seed,
            weekIndex = r.weekIndex,
            bossId = r.bossId,
            currentNodeId = r.currentNodeId,
            visitedNodeIdsJson = stringListJson.encodeToString(
                ListSerializer(String.serializer()),
                r.visitedNodeIds
            ),
            availableSteps = r.availableSteps,
            lootCollectedCount = r.lootCollectedCount,
            isBossDefeated = r.isBossDefeated,
            startedAtEpochMs = r.startedAtEpochMs,
            skillPointsEarned = r.skillPointsEarned,
            graphJson = r.graphJson
        )
    }
}

@Entity(tableName = "skill_unlocks")
data class SkillUnlockEntity(
    @PrimaryKey val skillId: String,
    val unlockedAtEpochMs: Long
)

@Entity(tableName = "story_unlocks")
data class StoryUnlockEntity(
    @PrimaryKey val storyId: String,
    val runId: String?,
    val unlockedAtEpochMs: Long
)

@Entity(tableName = "owned_boons")
data class OwnedBoonEntity(
    @PrimaryKey val boonId: String,
    val runId: String?,
    val draftedAtEpochMs: Long
)
