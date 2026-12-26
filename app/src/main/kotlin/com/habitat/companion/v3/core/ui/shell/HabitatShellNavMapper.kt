package com.habitat.companion.v3.core.ui.shell

import com.habitat.companion.v3.core.design.theme.HabitatAdaptiveBreakpoints
import com.habitat.companion.v3.core.design.theme.HabitatFloatingNavRules
import com.habitat.companion.v3.core.design.theme.HabitatShellDestinationId
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.UiDestinationId

enum class HabitatPaneMode {
    SINGLE_COMPACT,
    RAIL_SINGLE_BOUNDED,
    RAIL_TWO_PANE
}

enum class CompactNavBarMode {
    DOCKED_BAR,
    FLOATING_PILL
}

data class HabitatShellNavDecision(
    val sizeClass: HabitatWindowSizeClass,
    val paneMode: HabitatPaneMode,
    val visibleTopLevelIds: List<UiDestinationId>,
    val shouldShowNavBar: Boolean
)

/**
 * Pure-Kotlin Wave 12B navigation-shell resolver bridging Wave 12A's
 * [HabitatFloatingNavRules] & [HabitatAdaptiveBreakpoints] with real `UiDestinationId` routes.
 *
 * ZERO `android.*` imports — unit-testable directly on the JVM without Robolectric.
 */
object HabitatShellNavMapper {

    /**
     * Deep focus, lock-gate, active-session, editor, and overlay routes where bottom floating
     * chrome automatically hides to keep the screen calm and single-job.
     */
    val AUTO_HIDE_ROUTE_KEYS: Set<String> = setOf(
        "SYNERGY_OVERLAY",
        "BOSSES_OVERLAY",
        "FOCUS_SESSION",
        "FRICTION_GATE",
        "TYPED_QUOTE_LOCK",
        "ACTIVE_WORKOUT",
        "TASK_EDITOR"
    )

    val DEFAULT_COMPACT_CANDIDATES: List<UiDestinationId> = listOf(
        UiDestinationId.TODAY,
        UiDestinationId.TASKS,
        UiDestinationId.PULSE,
        UiDestinationId.JOURNEY,
        UiDestinationId.BUDGET,
        UiDestinationId.ANKI,
        UiDestinationId.FITNESS,
        UiDestinationId.HEALTH,
        UiDestinationId.HUB
    )

    fun isDestinationAllowedByModules(
        dest: UiDestinationId,
        enabledModules: Set<HabitatModuleId>,
        gamblingEnabled: Boolean
    ): Boolean = when (dest) {
        UiDestinationId.TODAY,
        UiDestinationId.HUB -> true
        UiDestinationId.TASKS ->
            // Native local tasks are always usable even before Tasks.org spoke is enabled.
            true
        UiDestinationId.PULSE -> true
        UiDestinationId.JOURNEY -> HabitatModuleId.RPG_ENGINE in enabledModules
        UiDestinationId.BUDGET -> HabitatModuleId.FINANCE_ALERTS in enabledModules
        UiDestinationId.ANKI -> HabitatModuleId.ANKI_DROID in enabledModules
        UiDestinationId.FITNESS -> HabitatModuleId.OPEN_GYM in enabledModules
        UiDestinationId.HEALTH -> HabitatModuleId.HEALTH_CONNECT in enabledModules
    }.also {
        // Explicit neutral opt-in check: Gambling route is never added while gamblingEnabled is false.
        if (!gamblingEnabled && dest.name.equals("GAMBLING", ignoreCase = true)) return false
    }

    fun toShellDestination(dest: UiDestinationId): HabitatShellDestinationId = when (dest) {
        UiDestinationId.TODAY -> HabitatShellDestinationId.TODAY
        UiDestinationId.TASKS -> HabitatShellDestinationId.TASKS
        UiDestinationId.PULSE -> HabitatShellDestinationId.FOCUS
        UiDestinationId.JOURNEY -> HabitatShellDestinationId.RPG
        UiDestinationId.HUB -> HabitatShellDestinationId.HUB
        UiDestinationId.BUDGET,
        UiDestinationId.ANKI,
        UiDestinationId.FITNESS,
        UiDestinationId.HEALTH -> HabitatShellDestinationId.HUB
    }

    fun resolveShellNav(
        configured: List<UiDestinationId>,
        enabledModules: Set<HabitatModuleId>,
        gamblingEnabled: Boolean,
        currentRouteKey: String,
        widthDp: Int,
        activeDeepFocusSession: Boolean = false,
        maxCompactTabs: Int = HabitatFloatingNavRules.IDEAL_MAX_FLOATING_TABS
    ): HabitatShellNavDecision {
        val sizeClass = HabitatAdaptiveBreakpoints.resolveWindowSizeClass(widthDp)
        val paneMode = when (sizeClass) {
            HabitatWindowSizeClass.COMPACT -> HabitatPaneMode.SINGLE_COMPACT
            HabitatWindowSizeClass.MEDIUM -> HabitatPaneMode.RAIL_SINGLE_BOUNDED
            HabitatWindowSizeClass.EXPANDED -> HabitatPaneMode.RAIL_TWO_PANE
        }

        val allowed = configured
            .ifEmpty { DEFAULT_COMPACT_CANDIDATES }
            .distinct()
            .filter { isDestinationAllowedByModules(it, enabledModules, gamblingEnabled) }
            .toMutableList()

        if (UiDestinationId.TODAY !in allowed) allowed.add(0, UiDestinationId.TODAY)
        if (UiDestinationId.HUB !in allowed) allowed.add(UiDestinationId.HUB)

        val visible = if (sizeClass == HabitatWindowSizeClass.COMPACT) {
            val safeCap = maxCompactTabs.coerceIn(
                HabitatFloatingNavRules.MIN_FLOATING_TABS,
                HabitatFloatingNavRules.MAX_FLOATING_TABS
            )
            val middleBudget = (safeCap - 2).coerceAtLeast(1)
            val extras = allowed
                .filter { it != UiDestinationId.TODAY && it != UiDestinationId.HUB }
                .take(middleBudget)
            buildList {
                add(UiDestinationId.TODAY)
                addAll(extras)
                add(UiDestinationId.HUB)
            }
        } else {
            allowed.take(7)
        }

        val hideForRoute = currentRouteKey in AUTO_HIDE_ROUTE_KEYS
        val shouldShowNavBar = !hideForRoute && !activeDeepFocusSession

        return HabitatShellNavDecision(
            sizeClass = sizeClass,
            paneMode = paneMode,
            visibleTopLevelIds = visible,
            shouldShowNavBar = shouldShowNavBar
        )
    }

    /**
     * Resolves compact phone bar chrome without violating [HabitatFloatingNavRules]'s strict
     * 3..5 floating capsule contract: 2-tab configs and Simple Mode cleanly use `DOCKED_BAR`.
     */
    fun resolveCompactNavBarMode(
        tabCount: Int,
        preferredChromeStyle: NavChromeStyle,
        simpleMode: Boolean
    ): CompactNavBarMode {
        if (simpleMode) return CompactNavBarMode.DOCKED_BAR
        if (preferredChromeStyle == NavChromeStyle.DOCKED_BAR) return CompactNavBarMode.DOCKED_BAR
        return if (tabCount in HabitatFloatingNavRules.MIN_FLOATING_TABS..HabitatFloatingNavRules.MAX_FLOATING_TABS) {
            CompactNavBarMode.FLOATING_PILL
        } else {
            CompactNavBarMode.DOCKED_BAR
        }
    }
}
