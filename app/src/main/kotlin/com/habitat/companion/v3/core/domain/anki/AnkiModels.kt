package com.habitat.companion.v3.core.domain.anki

import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin domain models for Wave 6 strictly read-only AnkiDroid integration.
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
@Serializable
enum class AnkiPermissionState {
    NOT_INSTALLED,
    PERMISSION_DENIED,
    READY,
    PROVIDER_UNAVAILABLE
}

@Serializable
enum class AnkiTargetPreset(val cardsPerDay: Int) {
    T25(25),
    T50(50),
    T100(100),
    T150(150);

    companion object {
        val ALLOWED_TARGETS: List<Int> = entries.map { it.cardsPerDay }
        const val DEFAULT_TARGET: Int = 50

        fun normalize(value: Int?): Int = when (value) {
            in ALLOWED_TARGETS -> value!!
            else -> DEFAULT_TARGET
        }
    }
}

@Serializable
data class AnkiRawDeckRow(
    val deckId: Long,
    val fullName: String,
    val dueNew: Int,
    val dueLearn: Int,
    val dueReview: Int,
    val reviewedToday: Int,
    val totalCards: Int? = null
) {
    val safeDueNew: Int get() = dueNew.coerceAtLeast(0)
    val safeDueLearn: Int get() = dueLearn.coerceAtLeast(0)
    val safeDueReview: Int get() = dueReview.coerceAtLeast(0)
    val safeReviewedToday: Int get() = reviewedToday.coerceAtLeast(0)
    val dueTotal: Int get() = safeDueNew + safeDueLearn + safeDueReview
}

@Serializable
data class AnkiDeckNode(
    val pathKey: String,
    val segmentName: String,
    val depth: Int,
    val deckId: Long? = null,
    val ownDueNew: Int = 0,
    val ownDueLearn: Int = 0,
    val ownDueReview: Int = 0,
    val ownReviewedToday: Int = 0,
    val subtreeDueNew: Int = 0,
    val subtreeDueLearn: Int = 0,
    val subtreeDueReview: Int = 0,
    val subtreeDueTotal: Int = 0,
    val subtreeReviewedToday: Int = 0,
    val isDirectlyTracked: Boolean = false,
    val isTrackedViaParentGroup: Boolean = false,
    val isEffectivelyTracked: Boolean = false,
    val isGroupTracked: Boolean = false,
    val assignedTarget: Int? = null,
    val matchedModuleCodes: List<String> = emptyList(),
    val children: List<AnkiDeckNode> = emptyList()
)

@Serializable
data class AnkiTrackingConfig(
    /** Default ALL unchecked — strictly opt-in. */
    val trackedDeckPaths: Set<String> = emptySet(),
    /** Canonical group prefixes (`Track group`): covers self and every `prefix::...` descendant. */
    val trackedGroupPrefixes: Set<String> = emptySet(),
    val targetByPath: Map<String, Int> = emptyMap(),
    val defaultDailyTarget: Int = AnkiTargetPreset.DEFAULT_TARGET,
    val stage1MinReviewsWhenLowDue: Int = 1,
    val requireClearRemainingForStage2: Boolean = true
)

@Serializable
data class AnkiStageEvaluation(
    val localDateIso: String,
    val trackedReviewedToday: Int,
    val trackedDueRemaining: Int,
    val effectiveStage1Target: Int,
    val stage1EarnedToday: Boolean,
    val stage1EligibleNow: Boolean,
    val stage1RewardMinutes: Int = STAGE1_REWARD_MINUTES,
    val stage2EarnedToday: Boolean,
    val stage2EligibleNow: Boolean,
    val stage2RewardMinutes: Int = STAGE2_REWARD_MINUTES,
    val totalCapMinutes: Int = DAILY_CAP_MINUTES,
    val reasonStage1: String,
    val reasonStage2: String
) {
    companion object {
        const val STAGE1_REWARD_MINUTES: Int = 15
        const val STAGE2_REWARD_MINUTES: Int = 10
        const val DAILY_CAP_MINUTES: Int = 25
    }
}

@Serializable
data class AnkiExamMatchSummary(
    val activeModuleCodes: Set<String> = emptySet(),
    val matchedDeckPaths: Set<String> = emptySet(),
    val examDueRemaining: Int = 0,
    val examReviewedToday: Int = 0,
    val reviewShieldReady: Boolean = false
)

@Serializable
data class AnkiDailyHistoryEntry(
    val localDateIso: String,
    val reviewedCount: Int,
    val trackedDueRemaining: Int,
    val stage1Cleared: Boolean,
    val stage2Cleared: Boolean
)

@Serializable
data class AnkiSyncSnapshot(
    val syncedAtEpochMs: Long = 0L,
    val localDateIso: String = "",
    val permissionState: AnkiPermissionState = AnkiPermissionState.NOT_INSTALLED,
    val rawDeckCount: Int = 0,
    val rootNodes: List<AnkiDeckNode> = emptyList(),
    val trackedDeckCount: Int = 0,
    val trackedReviewedToday: Int = 0,
    val trackedDueRemaining: Int = 0,
    val stageEvaluation: AnkiStageEvaluation = AnkiStageEvaluation(
        localDateIso = "",
        trackedReviewedToday = 0,
        trackedDueRemaining = 0,
        effectiveStage1Target = AnkiTargetPreset.DEFAULT_TARGET,
        stage1EarnedToday = false,
        stage1EligibleNow = false,
        stage2EarnedToday = false,
        stage2EligibleNow = false,
        reasonStage1 = "No Anki decks tracked yet.",
        reasonStage2 = "Complete Stage 1 first."
    ),
    val examMatchSummary: AnkiExamMatchSummary = AnkiExamMatchSummary(),
    val history: List<AnkiDailyHistoryEntry> = emptyList()
)

data class AnkiTreeBuildResult(
    val rootNodes: List<AnkiDeckNode>,
    val trackedDeckCount: Int,
    val trackedReviewedToday: Int,
    val trackedDueRemaining: Int,
    val examMatchSummary: AnkiExamMatchSummary,
    val effectiveStage1Target: Int
)
