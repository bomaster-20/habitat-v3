package com.habitat.companion.v3.core.ui.layout

import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.ui.rpg.RpgMoodAndScreenMapper
import com.habitat.companion.v3.core.ui.shell.HabitatShellNavMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM Wave 12H layout matrix verification for Samsung Galaxy S21 FE and Honor Pad 10
 * (portrait, split-screen, and landscape). ZERO Android/Robolectric dependencies.
 */
class HabitatWindowLayoutSpecTest {

    @Test
    fun s21FePortraitWidthsStayCompactSinglePaneWithBottomBar() {
        listOf(360 to 780, 393 to 851, 411 to 891).forEach { (w, h) ->
            val metrics = HabitatWindowLayoutSpec.resolveMetrics(w, h)
            assertEquals("width=$w", HabitatWindowSizeClass.COMPACT, metrics.widthClass)
            assertFalse("height=$h", metrics.isShortHeight)
            assertEquals(
                HabitatPaneAllocation.SinglePane,
                HabitatWindowLayoutSpec.computePaneLayout(w, h, enableOnMedium = true)
            )
            assertEquals(
                HabitatChromeMode.BOTTOM_BAR,
                HabitatWindowLayoutSpec.resolveChromeMode(metrics.widthClass, autoHideActive = false)
            )
        }
    }

    @Test
    fun s21FeLandscapeIsMediumShortHeightAndStaysSinglePane() {
        val metrics = HabitatWindowLayoutSpec.resolveMetrics(780, 360)
        assertEquals(HabitatWindowSizeClass.MEDIUM, metrics.widthClass)
        assertTrue(metrics.isShortHeight)
        assertEquals(
            HabitatPaneAllocation.SinglePane,
            HabitatWindowLayoutSpec.computePaneLayout(780, 360, enableOnMedium = true)
        )
        assertTrue(
            HabitatWindowLayoutSpec.shouldCollapseNavRail(
                widthClass = metrics.widthClass,
                labelModeAllowsExpanded = true
            )
        )
    }

    @Test
    fun honorPad10SplitScreenStaysSinglePaneEvenWhenMediumEnabled() {
        val metrics = HabitatWindowLayoutSpec.resolveMetrics(640, 800)
        assertEquals(HabitatWindowSizeClass.MEDIUM, metrics.widthClass)
        assertFalse(metrics.isShortHeight)
        assertEquals(
            HabitatPaneAllocation.SinglePane,
            HabitatWindowLayoutSpec.computePaneLayout(640, 800, enableOnMedium = true)
        )
    }

    @Test
    fun honorPad10PortraitCollapsesRailAndOptInTwoPaneWorks() {
        val metrics = HabitatWindowLayoutSpec.resolveMetrics(800, 1280)
        assertEquals(HabitatWindowSizeClass.MEDIUM, metrics.widthClass)
        assertFalse(metrics.isShortHeight)
        assertEquals(
            HabitatPaneAllocation.SinglePane,
            HabitatWindowLayoutSpec.computePaneLayout(800, 1280, enableOnMedium = false)
        )
        val optIn = HabitatWindowLayoutSpec.computePaneLayout(
            800, 1280, primaryWeight = 0.58f, secondaryWeight = 0.42f, enableOnMedium = true
        )
        assertTrue(optIn is HabitatPaneAllocation.TwoPane)
        val tp = optIn as HabitatPaneAllocation.TwoPane
        assertEquals(0.58f, tp.primaryWeight, 0.001f)
        assertEquals(0.42f, tp.secondaryWeight, 0.001f)
        assertTrue(
            HabitatWindowLayoutSpec.shouldCollapseNavRail(
                widthClass = metrics.widthClass,
                labelModeAllowsExpanded = true
            )
        )
    }

    @Test
    fun honorPad10LandscapeIsExpandedTwoPaneWithExpandedRail() {
        listOf(1280 to 800, 1200 to 750).forEach { (w, h) ->
            val metrics = HabitatWindowLayoutSpec.resolveMetrics(w, h)
            assertEquals("width=$w", HabitatWindowSizeClass.EXPANDED, metrics.widthClass)
            assertFalse("height=$h", metrics.isShortHeight)
            val allocation = HabitatWindowLayoutSpec.computePaneLayout(w, h)
            assertTrue("expected TwoPane for ${w}x$h", allocation is HabitatPaneAllocation.TwoPane)
            assertEquals(
                HabitatChromeMode.NAVIGATION_RAIL,
                HabitatWindowLayoutSpec.resolveChromeMode(metrics.widthClass, autoHideActive = false)
            )
            assertFalse(
                HabitatWindowLayoutSpec.shouldCollapseNavRail(
                    widthClass = metrics.widthClass,
                    labelModeAllowsExpanded = true
                )
            )
        }
    }

    @Test
    fun autoHideWinsAcrossAllWidthClassesAndAll12BAnd12CRoutes() {
        assertEquals(7, HabitatShellNavMapper.AUTO_HIDE_ROUTE_KEYS.size)
        assertEquals(6, RpgMoodAndScreenMapper.WAVE_12C_AUTO_HIDE_ROUTES.size)

        val allRoutes = HabitatShellNavMapper.AUTO_HIDE_ROUTE_KEYS + RpgMoodAndScreenMapper.WAVE_12C_AUTO_HIDE_ROUTES
        allRoutes.forEach { routeKey ->
            HabitatWindowSizeClass.entries.forEach { sizeClass ->
                val decision = HabitatShellNavMapper.resolveShellNav(
                    configured = HabitatShellNavMapper.DEFAULT_COMPACT_CANDIDATES,
                    enabledModules = emptySet(),
                    gamblingEnabled = false,
                    currentRouteKey = routeKey,
                    widthDp = when (sizeClass) {
                        HabitatWindowSizeClass.COMPACT -> 393
                        HabitatWindowSizeClass.MEDIUM -> 800
                        HabitatWindowSizeClass.EXPANDED -> 1280
                    }
                )
                val autoHide = !decision.shouldShowNavBar || RpgMoodAndScreenMapper.shouldAutoHideChrome(routeKey)
                assertTrue("route=$routeKey must auto-hide on $sizeClass", autoHide)
                assertEquals(
                    HabitatChromeMode.HIDDEN,
                    HabitatWindowLayoutSpec.resolveChromeMode(sizeClass, autoHideActive = autoHide)
                )
            }
        }
    }

    @Test
    fun readableMaxWidthCapsProtectGamblingAndWrappedWhileUnclampingMultiPane() {
        assertEquals(560, HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.EXPANDED, HabitatContentRole.GAMBLING_CARD))
        assertEquals(540, HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.EXPANDED, HabitatContentRole.WRAPPED_POSTER))
        assertEquals(720, HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.EXPANDED, HabitatContentRole.DETAIL_PANE))
        assertNull(HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.EXPANDED, HabitatContentRole.MULTI_PANE_WORKSPACE))
        assertNull(HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.COMPACT, HabitatContentRole.STANDARD_FEED))
        assertEquals(800, HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.MEDIUM, HabitatContentRole.STANDARD_FEED))
        assertEquals(960, HabitatWindowLayoutSpec.resolveReadableMaxWidthDp(HabitatWindowSizeClass.EXPANDED, HabitatContentRole.STANDARD_FEED))

        assertEquals(HabitatContentRole.GAMBLING_CARD, HabitatWindowLayoutSpec.contentRoleForRoute("GAMBLING_OVERLAY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("JOURNEY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("COMBAT_ARENA_OVERLAY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("SHOP_FORGE_OVERLAY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("WRAPPED_OVERLAY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("WRAPPED_YEARLY_OVERLAY"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("SYNERGY_DISCOVERY_OVERLAY"))
    }

    @Test
    fun roomCanvasIntegerScaleFitsCleanlyOnS21FeAndHonorPad10() {
        val devices = listOf(
            "S21 FE" to (1080 to 2340),
            "Honor Pad 10 Landscape" to (2560 to 1600),
            "Honor Pad 10 Portrait" to (1600 to 2560)
        )
        devices.forEach { (label, dims) ->
            val check = HabitatWindowLayoutSpec.computeRoomCanvasScaleCheck(dims.first, dims.second)
            assertTrue("$label should fit cleanly: $check", check.fitsCleanly)
            assertTrue("$label scale >= 1", check.integerScale >= 1)
            assertTrue("$label drawnWidthPx <= available", check.drawnWidthPx <= dims.first)
            assertTrue("$label drawnHeightPx <= available", check.drawnHeightPx <= dims.second)
        }
    }

    @Test
    fun defensiveEdgeCasesHandleZeroNegativeAndClamping() {
        val zeroMetrics = HabitatWindowLayoutSpec.resolveMetrics(-50, -10)
        assertEquals(0, zeroMetrics.widthDp)
        assertEquals(0, zeroMetrics.heightDp)
        assertEquals(HabitatWindowSizeClass.COMPACT, zeroMetrics.widthClass)
        assertFalse(zeroMetrics.isShortHeight)

        assertEquals(1, HabitatWindowLayoutSpec.resolveGridColumns(0, 260, 3))
        assertEquals(1, HabitatWindowLayoutSpec.resolveGridColumns(-300, 260, 3))
        assertEquals(1, HabitatWindowLayoutSpec.resolveGridColumns(360, 0, 3))
        assertEquals(4, HabitatWindowLayoutSpec.resolveGridColumns(2400, 200, 99))
        assertEquals(3, HabitatWindowLayoutSpec.resolveGridColumns(1200, 280, 3))

        val badWeights = HabitatWindowLayoutSpec.computePaneLayout(
            widthDp = 1280,
            heightDp = 800,
            primaryWeight = Float.NaN,
            secondaryWeight = -1f,
            gutterDp = 99
        ) as HabitatPaneAllocation.TwoPane
        assertEquals(0.5f, badWeights.primaryWeight, 0.001f)
        assertEquals(0.5f, badWeights.secondaryWeight, 0.001f)
        assertEquals(32, badWeights.gutterDp)
    }
}
