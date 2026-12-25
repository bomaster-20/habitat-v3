package com.habitat.companion.v3.core.domain.ai

import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import kotlinx.serialization.Serializable

/**
 * Presets-first estimator for non-study tasks (workouts, chores, errands, meal prep, etc.)
 * with strict AI clamp bounds so hallucinated numbers cannot inflate Time Bank balances.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
@Serializable
data class NonStudyPreset(
    val id: String,
    val label: String,
    val defaultDurationMinutes: Int,
    val defaultRewardMinutes: Int,
    val category: TimeBankCategory = TimeBankCategory.TASKS_MISC
)

@Serializable
data class NonStudyAiEstimateRequest(
    val title: String,
    val presetId: String? = null,
    val notes: String = ""
)

@Serializable
data class NonStudyAiEstimateResult(
    val durationMinutes: Int,
    val suggestedRewardMinutes: Int,
    val category: TimeBankCategory,
    val reason: String,
    val modelUsed: String? = null,
    val usedOfflineFallback: Boolean,
    val errorKind: AiErrorKind? = null
)

object NonStudyEstimator {
    const val MIN_DURATION_MINUTES: Int = 5
    const val MAX_DURATION_MINUTES: Int = 240
    const val MIN_REWARD_MINUTES: Int = 0
    const val MAX_REWARD_MINUTES: Int = 15

    const val DEFAULT_DURATION_MINUTES: Int = 25
    const val DEFAULT_REWARD_MINUTES: Int = 4

    val PRESETS: List<NonStudyPreset> = listOf(
        NonStudyPreset("workout", "Workout / Gym", defaultDurationMinutes = 60, defaultRewardMinutes = 10),
        NonStudyPreset("chores", "Cleaning / Chores", defaultDurationMinutes = 30, defaultRewardMinutes = 5),
        NonStudyPreset("errands", "Errands", defaultDurationMinutes = 40, defaultRewardMinutes = 5),
        NonStudyPreset("groceries", "Groceries", defaultDurationMinutes = 45, defaultRewardMinutes = 6),
        NonStudyPreset("meal_prep", "Cooking / Meal Prep", defaultDurationMinutes = 45, defaultRewardMinutes = 6),
        NonStudyPreset("reading", "Non-Fiction Reading", defaultDurationMinutes = 30, defaultRewardMinutes = 5),
        NonStudyPreset("language", "Language Practice", defaultDurationMinutes = 25, defaultRewardMinutes = 5),
        NonStudyPreset("admin", "Admin / Life Logistics", defaultDurationMinutes = 20, defaultRewardMinutes = 3)
    )

    fun presetById(id: String?): NonStudyPreset? {
        if (id.isNullOrBlank()) return null
        return PRESETS.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
    }

    fun clampEstimate(
        durationMinutes: Int,
        suggestedRewardMinutes: Int,
        category: TimeBankCategory = TimeBankCategory.TASKS_MISC,
        reason: String,
        modelUsed: String? = null,
        usedOfflineFallback: Boolean = false,
        errorKind: AiErrorKind? = null
    ): NonStudyAiEstimateResult = NonStudyAiEstimateResult(
        durationMinutes = durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES),
        suggestedRewardMinutes = suggestedRewardMinutes.coerceIn(MIN_REWARD_MINUTES, MAX_REWARD_MINUTES),
        category = category,
        reason = reason.trim().ifEmpty { "Bounded non-study effort estimate." }.take(200),
        modelUsed = modelUsed,
        usedOfflineFallback = usedOfflineFallback,
        errorKind = errorKind
    )

    fun estimateOffline(
        request: NonStudyAiEstimateRequest,
        errorKind: AiErrorKind? = null,
        noteOverride: String? = null
    ): NonStudyAiEstimateResult {
        val explicitPreset = presetById(request.presetId)
        val inferredPreset = explicitPreset ?: inferPresetFromTitle(request.title)
        return if (inferredPreset != null) {
            clampEstimate(
                durationMinutes = inferredPreset.defaultDurationMinutes,
                suggestedRewardMinutes = inferredPreset.defaultRewardMinutes,
                category = inferredPreset.category,
                reason = noteOverride ?: "Preset estimate (${inferredPreset.label}).",
                modelUsed = null,
                usedOfflineFallback = true,
                errorKind = errorKind
            )
        } else {
            clampEstimate(
                durationMinutes = DEFAULT_DURATION_MINUTES,
                suggestedRewardMinutes = DEFAULT_REWARD_MINUTES,
                category = TimeBankCategory.TASKS_MISC,
                reason = noteOverride ?: "Default offline estimate for general non-study task.",
                modelUsed = null,
                usedOfflineFallback = true,
                errorKind = errorKind
            )
        }
    }

    private fun inferPresetFromTitle(title: String): NonStudyPreset? {
        val lowered = title.lowercase()
        return when {
            listOf("gym", "workout", "run", "lift", "cardio", "walk").any { it in lowered } -> presetById("workout")
            listOf("clean", "laundry", "dishes", "tidy", "chore").any { it in lowered } -> presetById("chores")
            listOf("grocery", "groceries", "supermarket").any { it in lowered } -> presetById("groceries")
            listOf("cook", "meal prep", "kitchen").any { it in lowered } -> presetById("meal_prep")
            listOf("errand", "bank", "post office", "pickup").any { it in lowered } -> presetById("errands")
            listOf("read ", "book", "chapter").any { it in lowered } -> presetById("reading")
            listOf("arabic", "spanish", "french", "german", "language").any { it in lowered } -> presetById("language")
            listOf("email", "bill", "form", "admin", "schedule").any { it in lowered } -> presetById("admin")
            else -> null
        }
    }
}
