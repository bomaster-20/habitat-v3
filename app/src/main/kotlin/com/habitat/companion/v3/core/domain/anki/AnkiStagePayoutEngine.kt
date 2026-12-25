package com.habitat.companion.v3.core.domain.anki

/**
 * Pure-Kotlin deterministic two-stage Anki payout evaluator (`S1 +15m`, `S2 +10m`, `25m/day` cap),
 * idempotency reference ID builder, and rolling 90-day history updater.
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
object AnkiStagePayoutEngine {

    const val MAX_HISTORY_DAYS: Int = 90

    fun stageReferenceId(localDateIso: String, stage: Int): String =
        "anki:${localDateIso.trim()}:s$stage"

    fun evaluate(
        localDateIso: String,
        treeResult: AnkiTreeBuildResult,
        config: AnkiTrackingConfig = AnkiTrackingConfig(),
        stage1AlreadyAwardedToday: Boolean = false,
        stage2AlreadyAwardedToday: Boolean = false
    ): AnkiStageEvaluation {
        val trackedCount = treeResult.trackedDeckCount
        val reviewed = treeResult.trackedReviewedToday.coerceAtLeast(0)
        val remaining = treeResult.trackedDueRemaining.coerceAtLeast(0)
        val configuredTarget = treeResult.effectiveStage1Target.coerceAtLeast(1)

        // Small-backlog fairness: when total workload today is positive and below target,
        // finishing all due cards still clears Stage 1.
        val totalWorkload = reviewed + remaining
        val effectiveStage1Target = when {
            totalWorkload in 1 until configuredTarget ->
                totalWorkload.coerceAtLeast(config.stage1MinReviewsWhenLowDue.coerceAtLeast(1))
            else -> configuredTarget
        }

        // Anti-cheat zero-review guard: 0 tracked decks or 0 reviews never pays out.
        if (trackedCount == 0) {
            return AnkiStageEvaluation(
                localDateIso = localDateIso,
                trackedReviewedToday = reviewed,
                trackedDueRemaining = remaining,
                effectiveStage1Target = effectiveStage1Target,
                stage1EarnedToday = stage1AlreadyAwardedToday,
                stage1EligibleNow = false,
                stage2EarnedToday = stage2AlreadyAwardedToday,
                stage2EligibleNow = false,
                reasonStage1 = "Track at least one deck or group to unlock Anki rewards.",
                reasonStage2 = "Track at least one deck or group to unlock Stage 2."
            )
        }

        if (reviewed == 0) {
            return AnkiStageEvaluation(
                localDateIso = localDateIso,
                trackedReviewedToday = 0,
                trackedDueRemaining = remaining,
                effectiveStage1Target = effectiveStage1Target,
                stage1EarnedToday = stage1AlreadyAwardedToday,
                stage1EligibleNow = false,
                stage2EarnedToday = stage2AlreadyAwardedToday,
                stage2EligibleNow = false,
                reasonStage1 = "Review cards today to start progress (0/$effectiveStage1Target).",
                reasonStage2 = "Stage 2 requires Stage 1 and at least 1 review today."
            )
        }

        val meetsStage1 = reviewed >= effectiveStage1Target
        val stage1EligibleNow = meetsStage1 && !stage1AlreadyAwardedToday
        val stage1EarnedOrNow = stage1AlreadyAwardedToday || stage1EligibleNow

        val meetsStage2 = stage1EarnedOrNow && if (config.requireClearRemainingForStage2) {
            remaining == 0
        } else {
            reviewed >= effectiveStage1Target * 2
        }
        val stage2EligibleNow = meetsStage2 && !stage2AlreadyAwardedToday

        val reasonStage1 = when {
            stage1AlreadyAwardedToday -> "Stage 1 already credited today (+${AnkiStageEvaluation.STAGE1_REWARD_MINUTES}m)."
            stage1EligibleNow -> "Stage 1 ready: $reviewed/$effectiveStage1Target reviews (+${AnkiStageEvaluation.STAGE1_REWARD_MINUTES}m)."
            else -> "$reviewed/$effectiveStage1Target reviews completed."
        }

        val reasonStage2 = when {
            stage2AlreadyAwardedToday -> "Stage 2 already credited today (+${AnkiStageEvaluation.STAGE2_REWARD_MINUTES}m)."
            stage2EligibleNow -> "Stage 2 ready: queue cleared (+${AnkiStageEvaluation.STAGE2_REWARD_MINUTES}m)."
            !stage1EarnedOrNow -> "Clear Stage 1 first."
            config.requireClearRemainingForStage2 -> "$remaining due card(s) remaining for Stage 2."
            else -> "$reviewed/${effectiveStage1Target * 2} reviews needed for Stage 2."
        }

        return AnkiStageEvaluation(
            localDateIso = localDateIso,
            trackedReviewedToday = reviewed,
            trackedDueRemaining = remaining,
            effectiveStage1Target = effectiveStage1Target,
            stage1EarnedToday = stage1AlreadyAwardedToday,
            stage1EligibleNow = stage1EligibleNow,
            stage2EarnedToday = stage2AlreadyAwardedToday,
            stage2EligibleNow = stage2EligibleNow,
            reasonStage1 = reasonStage1,
            reasonStage2 = reasonStage2
        )
    }

    fun upsertDailyHistory(
        existing: List<AnkiDailyHistoryEntry>,
        entry: AnkiDailyHistoryEntry,
        maxDays: Int = MAX_HISTORY_DAYS
    ): List<AnkiDailyHistoryEntry> {
        val byDate = existing.associateBy { it.localDateIso }.toMutableMap()
        val previous = byDate[entry.localDateIso]
        byDate[entry.localDateIso] = if (previous == null) {
            entry
        } else {
            entry.copy(
                reviewedCount = maxOf(previous.reviewedCount, entry.reviewedCount),
                stage1Cleared = previous.stage1Cleared || entry.stage1Cleared,
                stage2Cleared = previous.stage2Cleared || entry.stage2Cleared
            )
        }
        return byDate.values
            .sortedBy { it.localDateIso }
            .takeLast(maxDays.coerceAtLeast(1))
    }
}
