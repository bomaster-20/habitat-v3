package com.habitat.companion.v3.core.domain.rpg

data class TaskSubtask(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null
)

data class HabitatTask(
    val id: String,
    val title: String,
    val tag: String = "",
    val isFrog: Boolean = false,
    val isPr: Boolean = false,
    val completed: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = 0L,
    val subtasks: List<TaskSubtask> = emptyList(),
    val evaluatedDamageOverride: Int? = null,
    val evaluatedXp: Int? = null,
    val evaluationReason: String? = null
) {
    val completedSubtaskCount: Int
        get() = subtasks.count { it.isCompleted }

    val totalSubtaskCount: Int
        get() = subtasks.size

    val subtaskCompletionFraction: Float
        get() = if (subtasks.isEmpty()) 0f else completedSubtaskCount.toFloat() / subtasks.size.toFloat()
}

data class BossState(
    val id: String,
    val name: String,
    val weekStartEpochDay: Long,
    val maxHp: Int,
    val currentHp: Int,
    val defeated: Boolean = false,
    val resetCount: Int = 0,
    val startDateEpochMs: Long = 0L
)

enum class RelicRarity {
    COMMON,
    RARE,
    EPIC,
    GOLDEN
}

data class RelicReward(
    val id: String,
    val name: String,
    val rarity: RelicRarity,
    val seed: Long,
    val unlockedAtEpochMs: Long
)
