package com.habitat.companion.v3.core.domain.onboarding

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.synergy.SynergyId

/**
 * Full module catalog covering all 7 Tier-1 spokes, BYOK Gemini AI, LAN Sync,
 * and optional bolted-on RPG/Gambling modules.
 *
 * Bridges 1:1 with existing [IntegrationId] (zero duplicate Tier-1 spoke definitions).
 * Pure Kotlin — ZERO `android.*` imports.
 */
enum class HabitatModuleId(val defaultEnabledInSetup: Boolean) {
    CURBOX(defaultEnabledInSetup = true),
    GEMINI_AI(defaultEnabledInSetup = true),
    TASKS_ORG(defaultEnabledInSetup = false),
    CALENDAR(defaultEnabledInSetup = false),
    ANKI_DROID(defaultEnabledInSetup = false),
    HEALTH_CONNECT(defaultEnabledInSetup = false),
    OPEN_GYM(defaultEnabledInSetup = false),
    FINANCE_ALERTS(defaultEnabledInSetup = false),
    LAN_SYNC(defaultEnabledInSetup = false),
    RPG_ENGINE(defaultEnabledInSetup = false),
    GAMBLING_STAKES(defaultEnabledInSetup = false);

    fun toIntegrationIdOrNull(): IntegrationId? = when (this) {
        CURBOX -> IntegrationId.CURBOX
        TASKS_ORG -> IntegrationId.TASKS
        CALENDAR -> IntegrationId.CALENDAR
        ANKI_DROID -> IntegrationId.ANKI
        OPEN_GYM -> IntegrationId.FITNESS_OPENGYM
        HEALTH_CONNECT -> IntegrationId.HEALTH_CONNECT
        FINANCE_ALERTS -> IntegrationId.FINANCE_ALERTS
        GEMINI_AI,
        LAN_SYNC,
        RPG_ENGINE,
        GAMBLING_STAKES -> null
    }

    companion object {
        val DEFAULT_ENABLED_MODULES: Set<HabitatModuleId> =
            entries.filter { it.defaultEnabledInSetup }.toSet()

        fun fromIntegrationId(id: IntegrationId): HabitatModuleId = when (id) {
            IntegrationId.CURBOX -> CURBOX
            IntegrationId.TASKS -> TASKS_ORG
            IntegrationId.CALENDAR -> CALENDAR
            IntegrationId.ANKI -> ANKI_DROID
            IntegrationId.FITNESS_OPENGYM -> OPEN_GYM
            IntegrationId.HEALTH_CONNECT -> HEALTH_CONNECT
            IntegrationId.FINANCE_ALERTS -> FINANCE_ALERTS
        }

        /**
         * Safely resolves either a [HabitatModuleId] name or legacy [IntegrationId] name
         * emitted on `HabitatEvent.IntegrationActivated`.
         */
        fun fromEventId(raw: String): HabitatModuleId? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
            IntegrationId.entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let {
                return fromIntegrationId(it)
            }
            return null
        }
    }
}

enum class DeviceRoleHint {
    PHONE_PRIMARY,
    TABLET_FRIENDLY,
    BOTH
}

/**
 * Honest, plain-language integration intro metadata powering Setup Builder & Hub cards.
 */
data class IntegrationIntroSpec(
    val moduleId: HabitatModuleId,
    val title: String,
    val tagline: String,
    val whatItDoes: String,
    val howItActsAndPrivacy: String,
    val whatItAddsToHabitat: List<String>,
    val interactsWith: List<HabitatModuleId>,
    val requiresPermissions: Boolean,
    val deviceRoleHint: DeviceRoleHint
)

/**
 * Selectable celebration visual style (UI overlay ships in Wave 12B).
 */
enum class CelebrationStyle {
    /** Cute animated puppy/mascot badge celebration (default). */
    EXPRESSIVE_MASCOT,

    /** Abstract Material 3 Expressive icon/relic/confetti burst. */
    ABSTRACT_M3E_BURST
}

enum class CelebrationEventKind {
    INTEGRATION_ACTIVATED,
    SYNERGY_UNLOCKED,
    BOSS_DEFEATED,
    RELIC_CHEST_OPENED,
    RELIC_FORGED,
    GAMBLING_JACKPOT,
    WRAPPED_MILESTONE
}

data class PendingCelebration(
    val id: String,
    val kind: CelebrationEventKind,
    val title: String,
    val subtitle: String,
    val moduleId: HabitatModuleId? = null,
    val synergyId: SynergyId? = null,
    val styleSnapshot: CelebrationStyle = CelebrationStyle.EXPRESSIVE_MASCOT,
    val oneTime: Boolean = true,
    val isSyntheticDev: Boolean = false,
    val enqueuedAtEpochMs: Long
)

data class ActivationProgressStep(
    val index: Int,
    val label: String,
    val durationMs: Long
)

/**
 * Honest, local-only cancellable activation sequence plan for Wave 12B's wiggly progress bar.
 * Never simulates fake network or dynamic DEX downloads.
 */
data class ActivationSimulationPlan(
    val moduleId: HabitatModuleId,
    val steps: List<ActivationProgressStep>,
    val totalDurationMs: Long,
    val instantWhenReducedMotion: Boolean = true,
    val cancellable: Boolean = true
)

/**
 * Explicit on-demand replay request so Setup and Walkthrough can be relaunched anytime
 * even after completion flags are already true — without wiping saved module selections or DB data.
 */
enum class OnboardingReplayRequest {
    NONE,
    SETUP,
    WALKTHROUGH
}

/**
 * Persisted onboarding, one-time celebration, replay, and synergy unlock state.
 */
data class OnboardingState(
    val enabledModules: Set<HabitatModuleId> = HabitatModuleId.DEFAULT_ENABLED_MODULES,
    val introSeenModules: Set<HabitatModuleId> = emptySet(),
    val celebrationShownIds: Set<String> = emptySet(),
    val unlockedSynergyIds: Set<SynergyId> = emptySet(),
    val celebrationStyle: CelebrationStyle = CelebrationStyle.EXPRESSIVE_MASCOT,
    val pendingCelebrationQueue: List<PendingCelebration> = emptyList(),
    val curboxMainThemePromptDismissed: Boolean = false,
    val hasCompletedSetup: Boolean = false,
    val hasCompletedWalkthrough: Boolean = false,
    val pendingReplayRequest: OnboardingReplayRequest = OnboardingReplayRequest.NONE
)

data class OnboardingActivationResult(
    val updatedState: OnboardingState,
    val newlyUnlockedSynergies: List<SynergyId>,
    val emittedCelebrations: List<PendingCelebration>
)
