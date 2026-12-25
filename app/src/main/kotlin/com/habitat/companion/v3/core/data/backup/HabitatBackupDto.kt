package com.habitat.companion.v3.core.data.backup

import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import kotlinx.serialization.Serializable

/**
 * Versioned allow-list backup DTO (ADR-0005).
 * Structurally incapable of holding API keys, tokens, passwords, or raw DataStore/SharedPreferences dumps.
 */
@Serializable
data class HabitatBackupDto(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val themeMode: String = ThemeMode.AMOLED_DARK.name,
    val tasks: List<HabitatTaskBackupDto> = emptyList(),
    val bossStates: List<BossStateBackupDto> = emptyList(),
    val relicRewards: List<RelicRewardBackupDto> = emptyList(),
    val parsedTransactions: List<ParsedTransactionBackupDto> = emptyList(),
    val dungeonRuns: List<DungeonRunBackupDto> = emptyList(),
    val skillUnlocks: List<SkillUnlockBackupDto> = emptyList(),
    val storyUnlocks: List<StoryUnlockBackupDto> = emptyList(),
    val ownedBoons: List<OwnedBoonBackupDto> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

@Serializable
data class TaskSubtaskBackupDto(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null
) {
    fun toDomain() = TaskSubtask(
        id = id,
        title = title,
        isCompleted = isCompleted,
        completedAtEpochMs = completedAtEpochMs
    )

    companion object {
        fun fromDomain(s: TaskSubtask) = TaskSubtaskBackupDto(
            id = s.id,
            title = s.title,
            isCompleted = s.isCompleted,
            completedAtEpochMs = s.completedAtEpochMs
        )
    }
}

@Serializable
data class HabitatTaskBackupDto(
    val id: String,
    val title: String,
    val tag: String = "",
    val isFrog: Boolean,
    val isPr: Boolean,
    val completed: Boolean,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
    val subtasks: List<TaskSubtaskBackupDto> = emptyList(),
    val evaluatedDamageOverride: Int? = null,
    val evaluatedXp: Int? = null,
    val evaluationReason: String? = null
) {
    fun toDomain() = HabitatTask(
        id = id,
        title = title,
        tag = tag,
        isFrog = isFrog,
        isPr = isPr,
        completed = completed,
        completedAtEpochMs = completedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        subtasks = subtasks.map { it.toDomain() },
        evaluatedDamageOverride = evaluatedDamageOverride,
        evaluatedXp = evaluatedXp,
        evaluationReason = evaluationReason
    )

    companion object {
        fun fromDomain(t: HabitatTask) = HabitatTaskBackupDto(
            id = t.id,
            title = t.title,
            tag = t.tag,
            isFrog = t.isFrog,
            isPr = t.isPr,
            completed = t.completed,
            completedAtEpochMs = t.completedAtEpochMs,
            createdAtEpochMs = t.createdAtEpochMs,
            subtasks = t.subtasks.map { TaskSubtaskBackupDto.fromDomain(it) },
            evaluatedDamageOverride = t.evaluatedDamageOverride,
            evaluatedXp = t.evaluatedXp,
            evaluationReason = t.evaluationReason
        )
    }
}

@Serializable
data class BossStateBackupDto(
    val id: String,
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
        fun fromDomain(b: BossState) = BossStateBackupDto(
            b.id, b.name, b.weekStartEpochDay, b.maxHp, b.currentHp, b.defeated, b.resetCount, b.startDateEpochMs
        )
    }
}

@Serializable
data class RelicRewardBackupDto(
    val id: String,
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
        fun fromDomain(r: RelicReward) = RelicRewardBackupDto(
            r.id, r.name, r.rarity.name, r.seed, r.unlockedAtEpochMs
        )
    }
}

@Serializable
data class ParsedTransactionBackupDto(
    val amountMinorUnits: Long,
    val currency: String,
    val direction: String,
    val source: String,
    val merchantOrCounterparty: String,
    val timestampEpochMs: Long,
    val dedupHash: String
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
        fun fromDomain(t: ParsedTransaction) = ParsedTransactionBackupDto(
            t.amountMinorUnits,
            t.currency,
            t.direction.name,
            t.source.name,
            t.merchantOrCounterparty,
            t.timestampEpochMs,
            t.dedupHash
        )
    }
}

@Serializable
data class DungeonRunBackupDto(
    val runId: String,
    val seed: Long,
    val weekIndex: Int,
    val bossId: String? = null,
    val currentNodeId: String,
    val visitedNodeIds: List<String> = emptyList(),
    val availableSteps: Int = 0,
    val lootCollectedCount: Int = 0,
    val isBossDefeated: Boolean = false,
    val startedAtEpochMs: Long = 0L,
    val skillPointsEarned: Int = 0,
    val graphJson: String? = null
) {
    fun toDomain() = DungeonRunState(
        runId = runId,
        seed = seed,
        weekIndex = weekIndex,
        bossId = bossId,
        currentNodeId = currentNodeId,
        visitedNodeIds = visitedNodeIds.ifEmpty { listOf(currentNodeId) },
        availableSteps = availableSteps,
        lootCollectedCount = lootCollectedCount,
        isBossDefeated = isBossDefeated,
        startedAtEpochMs = startedAtEpochMs,
        skillPointsEarned = skillPointsEarned,
        graphJson = graphJson
    )

    companion object {
        fun fromDomain(r: DungeonRunState) = DungeonRunBackupDto(
            runId = r.runId,
            seed = r.seed,
            weekIndex = r.weekIndex,
            bossId = r.bossId,
            currentNodeId = r.currentNodeId,
            visitedNodeIds = r.visitedNodeIds,
            availableSteps = r.availableSteps,
            lootCollectedCount = r.lootCollectedCount,
            isBossDefeated = r.isBossDefeated,
            startedAtEpochMs = r.startedAtEpochMs,
            skillPointsEarned = r.skillPointsEarned,
            graphJson = r.graphJson
        )
    }
}

@Serializable
data class SkillUnlockBackupDto(
    val skillId: String,
    val unlockedAtEpochMs: Long
)

@Serializable
data class StoryUnlockBackupDto(
    val storyId: String,
    val runId: String? = null,
    val unlockedAtEpochMs: Long
)

@Serializable
data class OwnedBoonBackupDto(
    val boonId: String,
    val runId: String? = null,
    val draftedAtEpochMs: Long
)
