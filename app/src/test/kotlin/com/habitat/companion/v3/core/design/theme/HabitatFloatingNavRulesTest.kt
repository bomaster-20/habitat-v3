package com.habitat.companion.v3.core.design.theme

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatFloatingNavRulesTest {

    @Test
    fun optInGating_hidesRpgAndGamblingWhenDisabledAndKeepsHubAlways() {
        val minimal = HabitatFloatingNavRules.visibleDestinations(
            enabledModules = emptySet(),
            gamblingEnabled = false
        )
        assertTrue(HabitatShellDestinationId.TODAY in minimal)
        assertTrue(HabitatShellDestinationId.HUB in minimal)
        assertFalse(HabitatShellDestinationId.RPG in minimal)
        assertFalse(HabitatShellDestinationId.GAMBLING in minimal)
        assertFalse(HabitatShellDestinationId.TASKS in minimal)
        assertFalse(HabitatShellDestinationId.SYNERGIES in minimal)

        // Even with GAMBLING_STAKES module toggled, gamblingEnabled=false keeps it hidden.
        val moduleOnly = HabitatFloatingNavRules.isDestinationEnabled(
            id = HabitatShellDestinationId.GAMBLING,
            enabledModules = setOf(HabitatModuleId.GAMBLING_STAKES),
            gamblingEnabled = false
        )
        assertFalse(moduleOnly)

        val bothOn = HabitatFloatingNavRules.isDestinationEnabled(
            id = HabitatShellDestinationId.GAMBLING,
            enabledModules = setOf(HabitatModuleId.GAMBLING_STAKES),
            gamblingEnabled = true
        )
        assertTrue(bothOn)
    }

    @Test
    fun visibleDestinations_capsAtIdealMaxAndPreservesTodayAndHub() {
        val capped = HabitatFloatingNavRules.visibleDestinations(
            enabledModules = HabitatModuleId.entries.toSet(),
            gamblingEnabled = true,
            maxTabs = HabitatFloatingNavRules.IDEAL_MAX_FLOATING_TABS
        )
        assertEquals(4, capped.size)
        assertEquals(HabitatShellDestinationId.TODAY, capped.first())
        assertEquals(HabitatShellDestinationId.HUB, capped.last())
    }

    @Test
    fun validateFloatingNavCount_enforcesThreeToFiveGuardrail() {
        HabitatFloatingNavRules.validateFloatingNavCount(3)
        HabitatFloatingNavRules.validateFloatingNavCount(4)
        HabitatFloatingNavRules.validateFloatingNavCount(5)

        val tooFew = runCatching { HabitatFloatingNavRules.validateFloatingNavCount(2) }
        val tooMany = runCatching { HabitatFloatingNavRules.validateFloatingNavCount(6) }
        assertTrue(tooFew.exceptionOrNull() is IllegalArgumentException)
        assertTrue(tooMany.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun adaptiveBreakpoints_andMotionPhysicsBounds_behaveDeterministically() {
        assertEquals(HabitatWindowSizeClass.COMPACT, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(412))
        assertEquals(HabitatWindowSizeClass.COMPACT, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(599))
        assertEquals(HabitatWindowSizeClass.MEDIUM, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(600))
        assertEquals(HabitatWindowSizeClass.MEDIUM, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(839))
        assertEquals(HabitatWindowSizeClass.EXPANDED, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(840))
        assertEquals(HabitatWindowSizeClass.EXPANDED, HabitatAdaptiveBreakpoints.resolveWindowSizeClass(1280))

        assertFalse(HabitatAdaptiveBreakpoints.useNavigationRail(HabitatWindowSizeClass.COMPACT))
        assertTrue(HabitatAdaptiveBreakpoints.useNavigationRail(HabitatWindowSizeClass.MEDIUM))
        assertTrue(HabitatAdaptiveBreakpoints.useTwoPane(HabitatWindowSizeClass.EXPANDED))
        assertFalse(HabitatAdaptiveBreakpoints.useTwoPane(HabitatWindowSizeClass.MEDIUM))

        assertEquals(0.35f, HabitatMotionPhysics.SWIPE_BACK_PARALLAX_FRACTION, 0.0001f)
        assertEquals(0.94f, HabitatMotionPhysics.SHEET_BACKDROP_ZOOM_OUT_SCALE, 0.0001f)
        assertEquals(-350f, HabitatMotionPhysics.swipeBackParallaxOffsetPx(0f, 1000f), 0.01f)
        assertEquals(0f, HabitatMotionPhysics.swipeBackParallaxOffsetPx(1f, 1000f), 0.01f)
        assertEquals(1f, HabitatMotionPhysics.sheetBackdropScale(0f), 0.001f)
        assertEquals(0.94f, HabitatMotionPhysics.sheetBackdropScale(1f), 0.001f)
        assertEquals(1f, HabitatMotionPhysics.sheetBackdropScale(1f, reducedMotion = true), 0.001f)
        assertEquals(0f, HabitatMotionPhysics.hitFlashAndShakeOffsetPx(0.25f, 12f, reducedMotion = true), 0.0001f)
        assertTrue(HabitatMotionPhysics.hitFlashAndShakeOffsetPx(0.1f, 12f, reducedMotion = false) != 0f)
    }
}
