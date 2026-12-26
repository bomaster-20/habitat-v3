package com.habitat.companion.v3.core.design.theme

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus

/**
 * Pure-Kotlin Wave 12A shell, breakpoint, and ethical empty-state rules.
 * Kept free of `android.*` and Compose imports so JVM unit tests run fast and deterministically.
 */
enum class HabitatShellDestinationId {
    TODAY,
    TASKS,
    FOCUS,
    RPG,
    GAMBLING,
    SYNERGIES,
    HUB
}

object HabitatFloatingNavRules {
    const val MIN_FLOATING_TABS: Int = 3
    const val MAX_FLOATING_TABS: Int = 5
    const val IDEAL_MAX_FLOATING_TABS: Int = 4

    /**
     * Hard guardrail ensuring floating pill navigation stays calm and scannable.
     */
    fun validateFloatingNavCount(count: Int) {
        require(count in MIN_FLOATING_TABS..MAX_FLOATING_TABS) {
            "HabitatFloatingNavBar supports $MIN_FLOATING_TABS..$MAX_FLOATING_TABS destinations, got $count."
        }
    }

    /**
     * Pure opt-in visibility gate ensuring RPG, Gambling, and inactive spokes never clutter
     * the calm shell when disabled.
     */
    fun isDestinationEnabled(
        id: HabitatShellDestinationId,
        enabledModules: Set<HabitatModuleId>,
        gamblingEnabled: Boolean
    ): Boolean = when (id) {
        HabitatShellDestinationId.TODAY,
        HabitatShellDestinationId.HUB -> true
        HabitatShellDestinationId.TASKS -> HabitatModuleId.TASKS_ORG in enabledModules
        HabitatShellDestinationId.FOCUS -> HabitatModuleId.CURBOX in enabledModules
        HabitatShellDestinationId.RPG -> HabitatModuleId.RPG_ENGINE in enabledModules
        HabitatShellDestinationId.GAMBLING ->
            gamblingEnabled && HabitatModuleId.GAMBLING_STAKES in enabledModules
        HabitatShellDestinationId.SYNERGIES -> enabledModules.size >= 2
    }

    /**
     * Returns filtered top-level destinations capped at [maxTabs], always retaining [HUB]
     * (and [TODAY] when present) so the user can never lock themselves out of settings.
     */
    fun visibleDestinations(
        candidates: List<HabitatShellDestinationId> = HabitatShellDestinationId.entries,
        enabledModules: Set<HabitatModuleId>,
        gamblingEnabled: Boolean,
        maxTabs: Int = IDEAL_MAX_FLOATING_TABS
    ): List<HabitatShellDestinationId> {
        val safeMax = maxTabs.coerceIn(1, MAX_FLOATING_TABS)
        val filtered = candidates
            .distinct()
            .filter { isDestinationEnabled(it, enabledModules, gamblingEnabled) }
            .toMutableList()

        if (HabitatShellDestinationId.HUB !in filtered) {
            filtered.add(HabitatShellDestinationId.HUB)
        }
        if (filtered.size <= safeMax) return filtered

        val pinned = buildList {
            if (HabitatShellDestinationId.TODAY in filtered) add(HabitatShellDestinationId.TODAY)
            add(HabitatShellDestinationId.HUB)
        }
        val extras = filtered.filterNot { it in pinned }.take((safeMax - pinned.size).coerceAtLeast(0))
        return buildList {
            if (HabitatShellDestinationId.TODAY in filtered) add(HabitatShellDestinationId.TODAY)
            addAll(extras)
            add(HabitatShellDestinationId.HUB)
        }
    }
}

enum class HabitatWindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * Container-width breakpoints aligned with Material 3 adaptive guidance and 11-inch tablets.
 */
object HabitatAdaptiveBreakpoints {
    const val MEDIUM_BREAKPOINT_DP: Int = 600
    const val EXPANDED_BREAKPOINT_DP: Int = 840

    fun resolveWindowSizeClass(widthDp: Int): HabitatWindowSizeClass = when {
        widthDp >= EXPANDED_BREAKPOINT_DP -> HabitatWindowSizeClass.EXPANDED
        widthDp >= MEDIUM_BREAKPOINT_DP -> HabitatWindowSizeClass.MEDIUM
        else -> HabitatWindowSizeClass.COMPACT
    }

    fun useNavigationRail(sizeClass: HabitatWindowSizeClass): Boolean =
        sizeClass != HabitatWindowSizeClass.COMPACT

    fun useTwoPane(sizeClass: HabitatWindowSizeClass): Boolean =
        sizeClass == HabitatWindowSizeClass.EXPANDED
}

data class HabitatEmptyStateCopy(
    val title: String,
    val message: String,
    val showActionButton: Boolean
)

/**
 * Ethical zero-fabrication empty-state copy mapping for Wave 10H [WrappedDataStatus].
 * Explicitly avoids any promotional or "enable now" nudges for [WrappedDataStatus.OPTED_OUT].
 */
object HabitatEmptyStateRules {
    fun copyForDataStatus(
        status: WrappedDataStatus,
        moduleLabel: String? = null
    ): HabitatEmptyStateCopy {
        val label = moduleLabel?.trim().takeUnless { it.isNullOrEmpty() } ?: "This section"
        return when (status) {
            WrappedDataStatus.HAS_DATA -> HabitatEmptyStateCopy(
                title = label,
                message = "Activity is available.",
                showActionButton = false
            )
            WrappedDataStatus.NO_DATA -> HabitatEmptyStateCopy(
                title = "No data yet",
                message = "$label has no recorded entries for this window yet.",
                showActionButton = false
            )
            WrappedDataStatus.MODULE_DISABLED -> HabitatEmptyStateCopy(
                title = "Module turned off",
                message = "$label is currently off in Hub settings.",
                showActionButton = false
            )
            WrappedDataStatus.OPTED_OUT -> HabitatEmptyStateCopy(
                title = "Opted out",
                message = "You chose to keep this feature off. Nothing is tracked here.",
                showActionButton = false
            )
        }
    }
}
