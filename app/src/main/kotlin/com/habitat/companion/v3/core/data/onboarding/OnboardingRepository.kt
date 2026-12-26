package com.habitat.companion.v3.core.data.onboarding

import com.habitat.companion.v3.core.domain.onboarding.CelebrationEventKind
import com.habitat.companion.v3.core.domain.onboarding.CelebrationStyle
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.OnboardingActivationResult
import com.habitat.companion.v3.core.domain.onboarding.OnboardingState
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import kotlinx.coroutines.flow.Flow

/**
 * Isolated onboarding, celebration, and synergy-unlock persistence contract.
 * Backed by a dedicated DataStore Preferences file (`habitat_onboarding`) so Room stays at v6.
 */
interface OnboardingRepository {
    val state: Flow<OnboardingState>

    suspend fun activateModule(
        moduleId: HabitatModuleId,
        nowEpochMs: Long = System.currentTimeMillis()
    ): OnboardingActivationResult

    suspend fun setModuleEnabled(
        moduleId: HabitatModuleId,
        enabled: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    )

    suspend fun markIntroSeen(moduleId: HabitatModuleId)

    suspend fun acknowledgeCelebration(celebrationId: String)

    suspend fun setCelebrationStyle(style: CelebrationStyle)

    suspend fun setCurboxMainThemePromptDismissed(dismissed: Boolean)

    suspend fun enqueueRpgCelebration(
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        id: String = "rpg:${kind.name}:$nowEpochMs",
        isSyntheticDev: Boolean = false
    )

    suspend fun enqueueSyntheticCelebration(
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        moduleId: HabitatModuleId? = null,
        synergyId: SynergyId? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
        id: String = "devlab:${kind.name}:$nowEpochMs"
    )

    suspend fun resetSyntheticCelebrations(): Int

    suspend fun requestSetupReplay()

    suspend fun requestWalkthroughReplay()

    suspend fun clearReplayRequest()

    suspend fun setSetupCompleted(completed: Boolean)

    suspend fun setWalkthroughCompleted(completed: Boolean)

    /**
     * Resets ONLY setup/walkthrough completion and replay flags without wiping module
     * toggles, synergies, celebrations, or Room data.
     */
    suspend fun resetReplayFlagsOnly()

    suspend fun replaceFromBackup(restored: OnboardingState)
}
