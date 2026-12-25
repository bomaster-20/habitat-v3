package com.habitat.companion.v3.core.domain.integration

/**
 * Pure Kotlin models and idempotent delta calculators for Slice 3 Tier-1 spokes.
 * ZERO android.* imports.
 */
data class SpokeSyncState(
    val spokeId: String,
    val lastSyncedEpochMs: Long,
    val lastDateEpochDay: Long,
    val lastMetricCount: Long,
    val appliedDeltaToday: Long,
    val lastCursorHash: String = ""
)

data class ActivityEvent(
    val id: String,
    val source: String,
    val epochDay: Long,
    val count: Int,
    val recordedAtEpochMs: Long
)

data class CurboxFocusGroup(
    val id: String,
    val name: String,
    val appsCount: Int,
    val websitesCount: Int,
    val blockMode: String,
    val exitable: Boolean
)

data class CurboxFocusSnapshot(
    val active: Boolean,
    val groupId: String,
    val groupName: String,
    val remainingMinutes: Int,
    val endsAtEpochMs: Long,
    val phase: String = ""
)

data class AnkiDeckSummary(
    val deckId: Long,
    val deckName: String,
    val learnCount: Int,
    val reviewCount: Int,
    val newCount: Int
)

data class AnkiSnapshot(
    val decks: List<AnkiDeckSummary>,
    val totalCumulativeReps: Long
) {
    val totalDueCount: Int
        get() = decks.sumOf { (it.learnCount + it.reviewCount + it.newCount).coerceAtLeast(0) }
}

data class ExternalTaskItem(
    val id: String,
    val title: String,
    val completed: Boolean,
    val dueEpochMs: Long?
)

data class CalendarAgendaItem(
    val id: String,
    val title: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isAllDay: Boolean,
    val location: String = ""
)

data class DeltaResult(
    val delta: Long,
    val updatedState: SpokeSyncState
)

/**
 * Idempotent review-count delta calculator for AnkiDroid (ADR-0003).
 * - First pull on a fresh install establishes baseline (delta = 0) to avoid awarding historical reps as today's damage.
 * - Re-pulling the same count on the same day produces delta = 0.
 * - A drop (e.g., DB reset/re-import/deck deleted) resets baseline cleanly and NEVER deals negative damage.
 * - Day rollover resets appliedDeltaToday to 0 while continuing to compare against the previous cumulative baseline.
 */
object AnkiReviewDeltaCalculator {
    const val SPOKE_ID = "ANKI"
    const val REVIEWS_PER_DAMAGE_UNIT = 10L
    const val MAX_DAMAGE_PER_PULL = 40

    fun computeDelta(
        previous: SpokeSyncState?,
        currentCumulativeReps: Long,
        todayEpochDay: Long,
        nowEpochMs: Long
    ): DeltaResult {
        val safeCurrent = currentCumulativeReps.coerceAtLeast(0L)
        if (previous == null) {
            return DeltaResult(
                delta = 0L,
                updatedState = SpokeSyncState(
                    spokeId = SPOKE_ID,
                    lastSyncedEpochMs = nowEpochMs,
                    lastDateEpochDay = todayEpochDay,
                    lastMetricCount = safeCurrent,
                    appliedDeltaToday = 0L
                )
            )
        }

        val isNewDay = todayEpochDay > previous.lastDateEpochDay
        val baseApplied = if (isNewDay) 0L else previous.appliedDeltaToday

        val delta = if (safeCurrent >= previous.lastMetricCount) {
            safeCurrent - previous.lastMetricCount
        } else {
            // DB reset, deck deletion, or re-import: never deal negative damage
            0L
        }

        return DeltaResult(
            delta = delta,
            updatedState = SpokeSyncState(
                spokeId = SPOKE_ID,
                lastSyncedEpochMs = nowEpochMs,
                lastDateEpochDay = if (isNewDay) todayEpochDay else previous.lastDateEpochDay,
                lastMetricCount = safeCurrent,
                appliedDeltaToday = baseApplied + delta
            )
        )
    }

    fun bossDamageForDelta(reviewDelta: Long): Int {
        if (reviewDelta <= 0L) return 0
        val units = ((reviewDelta + REVIEWS_PER_DAMAGE_UNIT - 1) / REVIEWS_PER_DAMAGE_UNIT).toInt()
        return (units * 5).coerceAtMost(MAX_DAMAGE_PER_PULL)
    }
}

/**
 * Idempotent completed-task delta calculator for Tasks.org / OpenTasks.
 */
object TasksDeltaCalculator {
    const val SPOKE_ID = "TASKS"
    const val DAMAGE_PER_TASK = 10
    const val MAX_DAMAGE_PER_PULL = 50

    fun computeDelta(
        previous: SpokeSyncState?,
        currentCompletedCount: Long,
        todayEpochDay: Long,
        nowEpochMs: Long
    ): DeltaResult {
        val safeCurrent = currentCompletedCount.coerceAtLeast(0L)
        if (previous == null) {
            return DeltaResult(
                delta = 0L,
                updatedState = SpokeSyncState(
                    spokeId = SPOKE_ID,
                    lastSyncedEpochMs = nowEpochMs,
                    lastDateEpochDay = todayEpochDay,
                    lastMetricCount = safeCurrent,
                    appliedDeltaToday = 0L
                )
            )
        }
        val isNewDay = todayEpochDay > previous.lastDateEpochDay
        val baseApplied = if (isNewDay) 0L else previous.appliedDeltaToday
        val delta = (safeCurrent - previous.lastMetricCount).coerceAtLeast(0L)
        return DeltaResult(
            delta = delta,
            updatedState = SpokeSyncState(
                spokeId = SPOKE_ID,
                lastSyncedEpochMs = nowEpochMs,
                lastDateEpochDay = if (isNewDay) todayEpochDay else previous.lastDateEpochDay,
                lastMetricCount = safeCurrent,
                appliedDeltaToday = baseApplied + delta
            )
        )
    }

    fun bossDamageForDelta(completedDelta: Long): Int {
        if (completedDelta <= 0L) return 0
        return (completedDelta.toInt() * DAMAGE_PER_TASK).coerceAtMost(MAX_DAMAGE_PER_PULL)
    }
}

/**
 * Pure Kotlin summary of an imported openGym workout session.
 */
data class WorkoutSessionSummary(
    val id: String,
    val name: String,
    val dateIso: String,
    val startedAtEpochMs: Long,
    val durationMin: Int,
    val setCount: Int,
    val totalVolumeKg: Double,
    val prCount: Int,
    val importedAtEpochMs: Long
)

/**
 * Pure Kotlin daily read-only Health Connect aggregate.
 */
data class HealthDailySummary(
    val epochDay: Long,
    val steps: Long,
    val sleepMinutes: Long,
    val exerciseSessions: Int,
    val avgHeartRateBpm: Long?,
    val nutritionCaloriesKcal: Double,
    val totalCaloriesBurnedKcal: Double,
    val syncedAtEpochMs: Long
)

/**
 * Idempotent daily step-goal delta calculator for Health Connect (foreground-only reads).
 * - Uses Long for step counts.
 * - Grants damage in 2,500-step milestones (capped per day).
 * - Drops/corrections never produce negative damage.
 */
object HealthDeltaCalculator {
    const val SPOKE_ID = "HEALTH_CONNECT"
    const val STEPS_PER_MILESTONE = 2_500L
    const val DAMAGE_PER_MILESTONE = 5
    const val MAX_DAMAGE_PER_PULL = 20

    fun computeStepDelta(
        previous: SpokeSyncState?,
        todaySteps: Long,
        todayEpochDay: Long,
        nowEpochMs: Long
    ): DeltaResult {
        val safeSteps = todaySteps.coerceAtLeast(0L)
        if (previous == null || todayEpochDay > previous.lastDateEpochDay) {
            return DeltaResult(
                delta = 0L,
                updatedState = SpokeSyncState(
                    spokeId = SPOKE_ID,
                    lastSyncedEpochMs = nowEpochMs,
                    lastDateEpochDay = todayEpochDay,
                    lastMetricCount = safeSteps,
                    appliedDeltaToday = 0L
                )
            )
        }
        val prevMilestones = previous.lastMetricCount / STEPS_PER_MILESTONE
        val nextMilestones = safeSteps / STEPS_PER_MILESTONE
        val milestoneDelta = (nextMilestones - prevMilestones).coerceAtLeast(0L)
        return DeltaResult(
            delta = milestoneDelta,
            updatedState = SpokeSyncState(
                spokeId = SPOKE_ID,
                lastSyncedEpochMs = nowEpochMs,
                lastDateEpochDay = todayEpochDay,
                lastMetricCount = maxOf(previous.lastMetricCount, safeSteps),
                appliedDeltaToday = previous.appliedDeltaToday + milestoneDelta
            )
        )
    }

    fun bossDamageForMilestones(milestoneDelta: Long): Int {
        if (milestoneDelta <= 0L) return 0
        return (milestoneDelta.toInt() * DAMAGE_PER_MILESTONE).coerceAtMost(MAX_DAMAGE_PER_PULL)
    }
}

