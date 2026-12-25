package com.habitat.companion.v3.core.domain.rpg

/**
 * Pure Kotlin Milestone Boss damage, dynamic cycle math & zero-punishment exam-week reset engine (ADR-0007).
 * ZERO android.* imports.
 */
object BossDamageEngine {
    const val BASE_TASK_DAMAGE: Int = 10
    const val FROG_CRIT_DAMAGE: Int = 20     // 2.0x
    const val PR_CRIT_DAMAGE: Int = 25       // 2.5x
    const val FROG_PR_CRIT_DAMAGE: Int = 30  // 3.0x
    const val MIN_EVALUATED_DAMAGE: Int = 5
    const val MAX_EVALUATED_DAMAGE: Int = 45
    const val MIN_EVALUATED_XP: Int = 5
    const val MAX_EVALUATED_XP: Int = 80
    const val MAX_EVAL_REASON_LENGTH: Int = 120
    const val MILLIS_PER_DAY: Long = 86_400_000L
    const val DAYS_PER_CYCLE: Long = 7L

    fun validEvaluatedDamage(override: Int?): Int? =
        override?.takeIf { it in MIN_EVALUATED_DAMAGE..MAX_EVALUATED_DAMAGE }

    fun validEvaluatedXp(xp: Int?): Int? =
        xp?.takeIf { it in MIN_EVALUATED_XP..MAX_EVALUATED_XP }

    fun clampEvaluatedDamage(value: Int): Int =
        value.coerceIn(MIN_EVALUATED_DAMAGE, MAX_EVALUATED_DAMAGE)

    fun clampEvaluatedXp(value: Int): Int =
        value.coerceIn(MIN_EVALUATED_XP, MAX_EVALUATED_XP)

    fun sanitizeReason(reason: String?): String? =
        reason?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_EVAL_REASON_LENGTH)

    fun calculateStandardDamage(task: HabitatTask): Int = when {
        task.isFrog && task.isPr -> FROG_PR_CRIT_DAMAGE
        task.isPr -> PR_CRIT_DAMAGE
        task.isFrog -> FROG_CRIT_DAMAGE
        else -> BASE_TASK_DAMAGE
    }

    /**
     * Uses a valid evaluatedDamageOverride (5..45) when present;
     * otherwise falls back cleanly to standard Frog/PR/Base damage math.
     */
    fun calculateDamage(task: HabitatTask): Int =
        validEvaluatedDamage(task.evaluatedDamageOverride) ?: calculateStandardDamage(task)

    /**
     * Slice 5C: applies capped Skill Tree + Boon modifiers on top of standard or evaluated task damage.
     */
    fun calculateDamage(task: HabitatTask, modifiers: CombatModifierBundle): Int {
        val mod = modifiers.clamped()
        val base = calculateDamage(task)
        var total = base + mod.flatBaseDamageBonus
        if (task.isFrog) total += mod.frogDamageBonus
        if (task.isPr) total += mod.prDamageBonus
        if (mod.critPercentBonus > 0 && (task.isFrog || task.isPr)) {
            total += (total * mod.critPercentBonus) / 100
        }
        return total.coerceAtLeast(0)
    }

    /**
     * Micro-damage dealt when completing a subtask (only when skills/boons unlock it).
     */
    fun calculateSubtaskMicroDamage(modifiers: CombatModifierBundle): Int =
        modifiers.clamped().subtaskMicroDamage

    /**
     * Pure idempotent subtask toggle. Updating a subtask updates progress cleanly
     * without ever double-dealing full parent task boss damage.
     */
    fun toggleSubtaskIdempotent(
        task: HabitatTask,
        subtaskId: String,
        completed: Boolean,
        nowEpochMs: Long
    ): Pair<HabitatTask, Boolean> {
        var changedToCompleted = false
        val updatedSubtasks = task.subtasks.map { sub ->
            if (sub.id == subtaskId) {
                if (!sub.isCompleted && completed) changedToCompleted = true
                sub.copy(
                    isCompleted = completed,
                    completedAtEpochMs = if (completed) (sub.completedAtEpochMs ?: nowEpochMs) else null
                )
            } else sub
        }
        return task.copy(subtasks = updatedSubtasks) to changedToCompleted
    }

    fun applyDamage(boss: BossState, task: HabitatTask): BossState =
        applyRawDamage(boss, calculateDamage(task))

    fun applyRawDamage(boss: BossState, rawDamage: Int): BossState {
        val damage = rawDamage.coerceAtLeast(0)
        val updatedHp = (boss.currentHp - damage).coerceAtLeast(0)
        val isNowDefeated = boss.defeated || updatedHp == 0
        return boss.copy(
            currentHp = updatedHp,
            defeated = isNowDefeated
        )
    }

    /**
     * Zero-punishment exam-week reset:
     * Restores HP to maxHp, increments resetCount, updates dynamic startDateEpochMs,
     * clears defeated only if requested, and NEVER deducts XP or applies negative HP debt.
     */
    fun resetExamWeekZeroPunishment(
        boss: BossState,
        clearDefeatedFlag: Boolean = true,
        newWeekStartEpochDay: Long = boss.weekStartEpochDay,
        newStartDateEpochMs: Long = boss.startDateEpochMs
    ): BossState = boss.copy(
        weekStartEpochDay = newWeekStartEpochDay,
        startDateEpochMs = newStartDateEpochMs,
        currentHp = boss.maxHp.coerceAtLeast(0),
        defeated = if (clearDefeatedFlag) false else boss.defeated,
        resetCount = boss.resetCount + 1
    )

    /**
     * Dynamic boss cycle math: computes days elapsed from the boss's own startDateEpochMs
     * (falling back cleanly to weekStartEpochDay if legacy rows have startDateEpochMs == 0L).
     * Never depends on hardcoded calendar dates like Jan 1, 2027.
     */
    fun effectiveStartEpochMs(boss: BossState): Long =
        if (boss.startDateEpochMs > 0L) boss.startDateEpochMs
        else boss.weekStartEpochDay.coerceAtLeast(0L) * MILLIS_PER_DAY

    fun daysElapsedSinceStart(boss: BossState, nowEpochMs: Long): Long {
        val start = effectiveStartEpochMs(boss)
        if (nowEpochMs <= start) return 0L
        return (nowEpochMs - start) / MILLIS_PER_DAY
    }

    fun currentCycleWeekIndex(boss: BossState, nowEpochMs: Long): Long =
        daysElapsedSinceStart(boss, nowEpochMs) / DAYS_PER_CYCLE

    fun shouldSuggestSoftReset(boss: BossState, nowEpochMs: Long): Boolean =
        !boss.defeated && daysElapsedSinceStart(boss, nowEpochMs) >= DAYS_PER_CYCLE
}
