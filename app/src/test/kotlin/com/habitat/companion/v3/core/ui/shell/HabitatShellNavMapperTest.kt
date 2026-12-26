package com.habitat.companion.v3.core.ui.shell

import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatShellNavMapperTest {

    @Test
    fun compactNav_allModulesOff_keepsThreeToFourItemsWithTodayAndHub() {
        val decision = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = emptySet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 390
        )

        assertEquals(HabitatWindowSizeClass.COMPACT, decision.sizeClass)
        assertEquals(HabitatPaneMode.SINGLE_COMPACT, decision.paneMode)
        assertTrue(decision.shouldShowNavBar)
        assertTrue(decision.visibleTopLevelIds.size in 3..4)
        assertEquals(UiDestinationId.TODAY, decision.visibleTopLevelIds.first())
        assertEquals(UiDestinationId.HUB, decision.visibleTopLevelIds.last())
        assertFalse(UiDestinationId.JOURNEY in decision.visibleTopLevelIds)
        assertFalse(UiDestinationId.BUDGET in decision.visibleTopLevelIds)
        assertFalse(UiDestinationId.ANKI in decision.visibleTopLevelIds)
        assertFalse(UiDestinationId.FITNESS in decision.visibleTopLevelIds)
        assertFalse(UiDestinationId.HEALTH in decision.visibleTopLevelIds)
    }

    @Test
    fun compactNav_coreAndRpgEnabled_capsAtFourAndRetainsTodayAndHub() {
        val decision = HabitatShellNavMapper.resolveShellNav(
            configured = listOf(
                UiDestinationId.TODAY,
                UiDestinationId.TASKS,
                UiDestinationId.PULSE,
                UiDestinationId.JOURNEY,
                UiDestinationId.HUB
            ),
            enabledModules = setOf(HabitatModuleId.RPG_ENGINE),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 412
        )

        assertEquals(4, decision.visibleTopLevelIds.size)
        assertEquals(UiDestinationId.TODAY, decision.visibleTopLevelIds.first())
        assertEquals(UiDestinationId.HUB, decision.visibleTopLevelIds.last())
        assertTrue(decision.shouldShowNavBar)
    }

    @Test
    fun compactNav_allModulesAndGamblingEnabled_neverExceedsFiveAndHidesUnallowedGambling() {
        val allOn = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = true,
            currentRouteKey = "TODAY",
            widthDp = 360,
            maxCompactTabs = 9
        )
        assertTrue(allOn.visibleTopLevelIds.size in 3..5)
        assertEquals(UiDestinationId.TODAY, allOn.visibleTopLevelIds.first())
        assertEquals(UiDestinationId.HUB, allOn.visibleTopLevelIds.last())

        val gamblingOff = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 1024
        )
        assertFalse(gamblingOff.visibleTopLevelIds.any { it.name.equals("GAMBLING", ignoreCase = true) })
    }

    @Test
    fun compactNav_emptyConfiguredFallsBackAndPreservesTodayAndHub() {
        val decision = HabitatShellNavMapper.resolveShellNav(
            configured = emptyList(),
            enabledModules = setOf(HabitatModuleId.RPG_ENGINE, HabitatModuleId.FINANCE_ALERTS),
            gamblingEnabled = false,
            currentRouteKey = "TASKS",
            widthDp = 400
        )

        assertTrue(decision.visibleTopLevelIds.size in 3..4)
        assertTrue(UiDestinationId.TODAY in decision.visibleTopLevelIds)
        assertTrue(UiDestinationId.HUB in decision.visibleTopLevelIds)
    }

    @Test
    fun autoHideRoutesAndDeepFocusSessionHideNavBar() {
        val expectedAutoHide = setOf(
            "SYNERGY_OVERLAY",
            "BOSSES_OVERLAY",
            "FOCUS_SESSION",
            "FRICTION_GATE",
            "TYPED_QUOTE_LOCK",
            "ACTIVE_WORKOUT",
            "TASK_EDITOR"
        )
        assertEquals(expectedAutoHide, HabitatShellNavMapper.AUTO_HIDE_ROUTE_KEYS)

        expectedAutoHide.forEach { routeKey ->
            val decision = HabitatShellNavMapper.resolveShellNav(
                configured = HabitatShellNavMapper.DEFAULT_COMPACT_CANDIDATES,
                enabledModules = setOf(HabitatModuleId.RPG_ENGINE),
                gamblingEnabled = false,
                currentRouteKey = routeKey,
                widthDp = 400
            )
            assertFalse("Expected nav bar hidden on $routeKey", decision.shouldShowNavBar)
        }

        val activeFocus = HabitatShellNavMapper.resolveShellNav(
            configured = HabitatShellNavMapper.DEFAULT_COMPACT_CANDIDATES,
            enabledModules = emptySet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 400,
            activeDeepFocusSession = true
        )
        assertFalse(activeFocus.shouldShowNavBar)
    }

    @Test
    fun adaptiveBreakpointsResolveCompactMediumAndExpandedPaneModes() {
        val compact = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 599
        )
        assertEquals(HabitatWindowSizeClass.COMPACT, compact.sizeClass)
        assertEquals(HabitatPaneMode.SINGLE_COMPACT, compact.paneMode)

        val medium = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 600
        )
        assertEquals(HabitatWindowSizeClass.MEDIUM, medium.sizeClass)
        assertEquals(HabitatPaneMode.RAIL_SINGLE_BOUNDED, medium.paneMode)
        assertTrue(medium.visibleTopLevelIds.size <= 7)

        val mediumUpper = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 839
        )
        assertEquals(HabitatWindowSizeClass.MEDIUM, mediumUpper.sizeClass)
        assertEquals(HabitatPaneMode.RAIL_SINGLE_BOUNDED, mediumUpper.paneMode)

        val expanded = HabitatShellNavMapper.resolveShellNav(
            configured = UiDestinationId.entries,
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = false,
            currentRouteKey = "TODAY",
            widthDp = 840
        )
        assertEquals(HabitatWindowSizeClass.EXPANDED, expanded.sizeClass)
        assertEquals(HabitatPaneMode.RAIL_TWO_PANE, expanded.paneMode)
        assertTrue(expanded.visibleTopLevelIds.size <= 7)
    }
}
