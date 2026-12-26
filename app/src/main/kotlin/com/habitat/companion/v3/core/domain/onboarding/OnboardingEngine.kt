package com.habitat.companion.v3.core.domain.onboarding

import com.habitat.companion.v3.core.domain.synergy.SynergyEngine
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyRegistry

/**
 * Pure deterministic onboarding, activation plan, and celebration queue engine.
 * Zero Android dependencies; callers always inject `nowEpochMs`.
 */
object OnboardingEngine {

    const val DEFAULT_STEP_DURATION_MS: Long = 400L

    fun integrationCelebrationId(moduleId: HabitatModuleId): String = "integration:${moduleId.name}"

    fun synergyCelebrationId(synergyId: SynergyId): String = "synergy:${synergyId.name}"

    /**
     * Builds the honest local activation sequence for Wave 12B's wiggly progress bar.
     * Collapses to a single instant step when [reducedMotionEnabled] is true.
     */
    fun buildActivationPlan(
        moduleId: HabitatModuleId,
        reducedMotionEnabled: Boolean
    ): ActivationSimulationPlan {
        if (reducedMotionEnabled) {
            return ActivationSimulationPlan(
                moduleId = moduleId,
                steps = listOf(
                    ActivationProgressStep(index = 0, label = "Ready", durationMs = 0L)
                ),
                totalDurationMs = 0L,
                instantWhenReducedMotion = true,
                cancellable = true
            )
        }

        val steps = listOf(
            ActivationProgressStep(index = 0, label = "Preparing local contract…", durationMs = DEFAULT_STEP_DURATION_MS),
            ActivationProgressStep(index = 1, label = "Checking device permissions…", durationMs = DEFAULT_STEP_DURATION_MS),
            ActivationProgressStep(index = 2, label = "Linking Synergy Bus…", durationMs = DEFAULT_STEP_DURATION_MS),
            ActivationProgressStep(index = 3, label = "Ready", durationMs = DEFAULT_STEP_DURATION_MS)
        )
        return ActivationSimulationPlan(
            moduleId = moduleId,
            steps = steps,
            totalDurationMs = steps.sumOf { it.durationMs },
            instantWhenReducedMotion = true,
            cancellable = true
        )
    }

    /**
     * Activates [moduleId], enqueues a one-time [CelebrationEventKind.INTEGRATION_ACTIVATED]
     * celebration if not previously shown, and unlocks any newly satisfied synergies.
     */
    fun activateModule(
        state: OnboardingState,
        moduleId: HabitatModuleId,
        nowEpochMs: Long
    ): OnboardingActivationResult {
        val previousEnabled = state.enabledModules
        val newEnabled = previousEnabled + moduleId
        val emitted = mutableListOf<PendingCelebration>()
        var queue = state.pendingCelebrationQueue

        val intro = IntegrationIntroCatalog.specFor(moduleId)
        val intCelId = integrationCelebrationId(moduleId)
        val alreadyQueuedOrShown = intCelId in state.celebrationShownIds ||
            queue.any { it.id == intCelId && !it.isSyntheticDev }

        if (!alreadyQueuedOrShown) {
            val cel = PendingCelebration(
                id = intCelId,
                kind = CelebrationEventKind.INTEGRATION_ACTIVATED,
                title = "${intro.title} Activated",
                subtitle = intro.tagline,
                moduleId = moduleId,
                styleSnapshot = state.celebrationStyle,
                oneTime = true,
                isSyntheticDev = false,
                enqueuedAtEpochMs = nowEpochMs
            )
            queue = queue + cel
            emitted += cel
        }

        val newlyUnlocked = SynergyEngine.detectNewlyUnlocked(
            previousEnabled = previousEnabled,
            newEnabled = newEnabled,
            alreadyUnlocked = state.unlockedSynergyIds
        )
        val updatedSynergies = state.unlockedSynergyIds + newlyUnlocked

        for (synergyId in newlyUnlocked) {
            val spec = SynergyRegistry.specFor(synergyId)
            val synCelId = synergyCelebrationId(synergyId)
            if (synCelId !in state.celebrationShownIds && queue.none { it.id == synCelId && !it.isSyntheticDev }) {
                val cel = PendingCelebration(
                    id = synCelId,
                    kind = CelebrationEventKind.SYNERGY_UNLOCKED,
                    title = "Synergy Unlocked: ${spec.shortBadge}",
                    subtitle = spec.celebrationSubtitle,
                    synergyId = synergyId,
                    styleSnapshot = state.celebrationStyle,
                    oneTime = true,
                    isSyntheticDev = false,
                    enqueuedAtEpochMs = nowEpochMs
                )
                queue = queue + cel
                emitted += cel
            }
        }

        val updatedState = state.copy(
            enabledModules = newEnabled,
            unlockedSynergyIds = updatedSynergies,
            pendingCelebrationQueue = queue
        )
        return OnboardingActivationResult(
            updatedState = updatedState,
            newlyUnlockedSynergies = newlyUnlocked,
            emittedCelebrations = emitted
        )
    }

    /**
     * Dismisses a celebration from the pending queue and persists its ID in `celebrationShownIds`
     * if `oneTime && !isSyntheticDev`.
     */
    fun acknowledgeCelebration(
        state: OnboardingState,
        celebrationId: String
    ): OnboardingState {
        val target = state.pendingCelebrationQueue.firstOrNull { it.id == celebrationId }
        val updatedQueue = state.pendingCelebrationQueue.filterNot { it.id == celebrationId }
        val updatedShown = if (target != null && target.oneTime && !target.isSyntheticDev) {
            state.celebrationShownIds + celebrationId
        } else {
            state.celebrationShownIds
        }
        return state.copy(
            pendingCelebrationQueue = updatedQueue,
            celebrationShownIds = updatedShown
        )
    }

    fun markIntroSeen(state: OnboardingState, moduleId: HabitatModuleId): OnboardingState =
        state.copy(introSeenModules = state.introSeenModules + moduleId)

    /**
     * Enqueues repeatable RPG celebrations (ready for Waves 10B–10H).
     */
    fun enqueueRpgCelebration(
        state: OnboardingState,
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        nowEpochMs: Long,
        id: String = "rpg:${kind.name}:$nowEpochMs",
        isSyntheticDev: Boolean = false
    ): OnboardingState {
        val cel = PendingCelebration(
            id = id,
            kind = kind,
            title = title,
            subtitle = subtitle,
            styleSnapshot = state.celebrationStyle,
            oneTime = false,
            isSyntheticDev = isSyntheticDev,
            enqueuedAtEpochMs = nowEpochMs
        )
        return state.copy(pendingCelebrationQueue = state.pendingCelebrationQueue + cel)
    }

    /**
     * Enqueues a synthetic Dev Lab celebration without burning real `celebrationShownIds`.
     */
    fun enqueueSyntheticCelebration(
        state: OnboardingState,
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        moduleId: HabitatModuleId? = null,
        synergyId: SynergyId? = null,
        nowEpochMs: Long,
        id: String = "devlab:${kind.name}:$nowEpochMs"
    ): OnboardingState {
        val cel = PendingCelebration(
            id = id,
            kind = kind,
            title = title,
            subtitle = subtitle,
            moduleId = moduleId,
            synergyId = synergyId,
            styleSnapshot = state.celebrationStyle,
            oneTime = false,
            isSyntheticDev = true,
            enqueuedAtEpochMs = nowEpochMs
        )
        return state.copy(pendingCelebrationQueue = state.pendingCelebrationQueue + cel)
    }

    /**
     * Helper for Wave 12A double-tap Settings global search: hides disabled/locked-out modules.
     */
    fun isFeatureSearchable(moduleId: HabitatModuleId, state: OnboardingState): Boolean =
        moduleId in state.enabledModules

    /**
     * Removes ONLY synthetic Dev Lab items from the pending queue, preserving real shown history.
     */
    fun resetSyntheticCelebrations(state: OnboardingState): OnboardingState =
        state.copy(
            pendingCelebrationQueue = state.pendingCelebrationQueue.filterNot { it.isSyntheticDev }
        )

    fun requestSetupReplay(state: OnboardingState): OnboardingState =
        state.copy(pendingReplayRequest = OnboardingReplayRequest.SETUP)

    fun requestWalkthroughReplay(state: OnboardingState): OnboardingState =
        state.copy(pendingReplayRequest = OnboardingReplayRequest.WALKTHROUGH)

    fun clearReplayRequest(state: OnboardingState): OnboardingState =
        state.copy(pendingReplayRequest = OnboardingReplayRequest.NONE)

    fun shouldPresentSetup(state: OnboardingState): Boolean =
        !state.hasCompletedSetup || state.pendingReplayRequest == OnboardingReplayRequest.SETUP

    fun shouldPresentWalkthrough(state: OnboardingState): Boolean =
        state.pendingReplayRequest == OnboardingReplayRequest.WALKTHROUGH ||
            (state.hasCompletedSetup && !state.hasCompletedWalkthrough)

    /**
     * Resets ONLY setup/walkthrough completion and replay flags without modifying
     * enabledModules, introSeenModules, unlockedSynergyIds, or celebrationShownIds.
     */
    fun resetReplayFlagsOnly(state: OnboardingState): OnboardingState =
        state.copy(
            hasCompletedSetup = false,
            hasCompletedWalkthrough = false,
            pendingReplayRequest = OnboardingReplayRequest.NONE
        )
}
