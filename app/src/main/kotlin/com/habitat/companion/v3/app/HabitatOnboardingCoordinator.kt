package com.habitat.companion.v3.app

import com.habitat.companion.v3.core.data.onboarding.OnboardingRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.bus.ofType
import com.habitat.companion.v3.core.domain.onboarding.ActivationSimulationPlan
import com.habitat.companion.v3.core.domain.onboarding.CelebrationStyle
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroCatalog
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroSpec
import com.habitat.companion.v3.core.domain.onboarding.OnboardingEngine
import com.habitat.companion.v3.core.domain.onboarding.OnboardingReplayRequest
import com.habitat.companion.v3.core.domain.onboarding.OnboardingState
import com.habitat.companion.v3.core.domain.synergy.SynergyDependencyGraph
import com.habitat.companion.v3.core.domain.synergy.SynergyEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Process-scoped coordinator bridging [HabitatEventBus], [OnboardingRepository],
 * and the pure-Kotlin [SynergyEngine].
 *
 * Lifecycle: owned by [HabitatAppContainer] for the lifetime of the application process
 * on a [SupervisorJob] + [Dispatchers.Default] scope — never instantiated inside Composables.
 *
 * Loop-safety guarantee: observes `IntegrationActivated` ONLY and emits `SynergyUnlocked`;
 * `SynergyUnlocked` never emits `IntegrationActivated`.
 */
class HabitatOnboardingCoordinator(
    private val onboardingRepository: OnboardingRepository,
    private val eventBus: HabitatEventBus
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val state: StateFlow<OnboardingState> = onboardingRepository.state.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = OnboardingState()
    )

    val synergyGraph: StateFlow<SynergyDependencyGraph> = state
        .map { SynergyEngine.buildDependencyGraph(it.enabledModules) }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = SynergyEngine.buildDependencyGraph(HabitatModuleId.DEFAULT_ENABLED_MODULES)
        )

    val replayRequest: StateFlow<OnboardingReplayRequest> = state
        .map { it.pendingReplayRequest }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = OnboardingReplayRequest.NONE
        )

    init {
        scope.launch {
            eventBus.ofType<HabitatEvent.IntegrationActivated>().collect { event ->
                val moduleId = HabitatModuleId.fromEventId(event.integrationId) ?: return@collect
                val result = onboardingRepository.activateModule(
                    moduleId = moduleId,
                    nowEpochMs = event.timestampEpochMs
                )
                for (synergyId in result.newlyUnlockedSynergies) {
                    eventBus.tryEmit(
                        HabitatEvent.SynergyUnlocked(
                            synergyId = synergyId.name,
                            timestampEpochMs = event.timestampEpochMs,
                            source = EventSource.ONBOARDING
                        )
                    )
                }
            }
        }
    }

    fun getIntroSpec(moduleId: HabitatModuleId): IntegrationIntroSpec =
        IntegrationIntroCatalog.specFor(moduleId)

    fun previewActivationPlan(
        moduleId: HabitatModuleId,
        reducedMotionEnabled: Boolean
    ): ActivationSimulationPlan =
        OnboardingEngine.buildActivationPlan(moduleId, reducedMotionEnabled)

    suspend fun acknowledgeCelebration(celebrationId: String) {
        onboardingRepository.acknowledgeCelebration(celebrationId)
    }

    suspend fun setCelebrationStyle(style: CelebrationStyle) {
        onboardingRepository.setCelebrationStyle(style)
    }

    suspend fun markIntroSeen(moduleId: HabitatModuleId) {
        onboardingRepository.markIntroSeen(moduleId)
    }

    suspend fun setCurboxMainThemePromptDismissed(dismissed: Boolean) {
        onboardingRepository.setCurboxMainThemePromptDismissed(dismissed)
    }

    suspend fun requestSetupReplay() {
        onboardingRepository.requestSetupReplay()
    }

    suspend fun requestWalkthroughReplay() {
        onboardingRepository.requestWalkthroughReplay()
    }

    suspend fun clearReplayRequest() {
        onboardingRepository.clearReplayRequest()
    }

    suspend fun markSetupCompleted(completed: Boolean = true) {
        onboardingRepository.setSetupCompleted(completed)
    }

    suspend fun markWalkthroughCompleted(completed: Boolean = true) {
        onboardingRepository.setWalkthroughCompleted(completed)
    }

    suspend fun resetOnboardingReplayFlags() {
        onboardingRepository.resetReplayFlagsOnly()
    }

    /**
     * Enables or disables a module.
     * NOTE: UI / Wave 2+ MUST route disabling an active module through the Wave 1B Friction Gate
     * (`FrictionRuleId.DISABLE_SPOKE`) — never allow silent loosening from user-facing chrome.
     */
    suspend fun setModuleEnabled(
        moduleId: HabitatModuleId,
        enabled: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (enabled) {
            val result = onboardingRepository.activateModule(moduleId, nowEpochMs)
            for (synergyId in result.newlyUnlockedSynergies) {
                eventBus.tryEmit(
                    HabitatEvent.SynergyUnlocked(
                        synergyId = synergyId.name,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.ONBOARDING
                    )
                )
            }
        } else {
            onboardingRepository.setModuleEnabled(moduleId, false, nowEpochMs)
        }
    }
}
