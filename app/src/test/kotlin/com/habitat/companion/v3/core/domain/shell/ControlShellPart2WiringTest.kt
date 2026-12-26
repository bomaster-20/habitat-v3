package com.habitat.companion.v3.core.domain.shell

import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroCatalog
import com.habitat.companion.v3.core.domain.onboarding.OnboardingReplayRequest
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.SettingsSearchCatalog
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.core.domain.ui.targetShellSection
import com.habitat.companion.v3.core.ui.layout.HabitatContentRole
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.shell.CompactNavBarMode
import com.habitat.companion.v3.core.ui.shell.HabitatShellNavMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlShellPart2WiringTest {

    @Test
    fun navigationFilterAndShellNavMapper_agreeOnJourneyRpgGating() {
        val configured = listOf(UiDestinationId.TODAY, UiDestinationId.JOURNEY, UiDestinationId.HUB)

        val resolvedOff = NavigationFilterResolver.resolveVisibleDestinations(
            configured = configured,
            enabledSpokes = emptySet(),
            filterByActiveModules = true,
            rpgEngineEnabled = false
        )
        assertFalse(UiDestinationId.JOURNEY in resolvedOff)
        assertFalse(
            HabitatShellNavMapper.isDestinationAllowedByModules(
                dest = UiDestinationId.JOURNEY,
                enabledModules = emptySet(),
                gamblingEnabled = false
            )
        )

        val resolvedOn = NavigationFilterResolver.resolveVisibleDestinations(
            configured = configured,
            enabledSpokes = emptySet(),
            filterByActiveModules = true,
            rpgEngineEnabled = true
        )
        assertTrue(UiDestinationId.JOURNEY in resolvedOn)
        assertTrue(
            HabitatShellNavMapper.isDestinationAllowedByModules(
                dest = UiDestinationId.JOURNEY,
                enabledModules = setOf(HabitatModuleId.RPG_ENGINE),
                gamblingEnabled = false
            )
        )
    }

    @Test
    fun toggleDestinationWithModuleEffect_enablesRpgWhenPinningJourney_andLocksHub() {
        val initial = listOf(UiDestinationId.TODAY, UiDestinationId.HUB)
        val pinned = NavigationFilterResolver.toggleDestinationWithModuleEffect(
            current = initial,
            target = UiDestinationId.JOURNEY,
            enabled = true
        )
        assertTrue(pinned.enableRpgEngine)
        assertTrue(UiDestinationId.JOURNEY in pinned.updatedDestinations)

        val unpinned = NavigationFilterResolver.toggleDestinationWithModuleEffect(
            current = pinned.updatedDestinations,
            target = UiDestinationId.JOURNEY,
            enabled = false
        )
        assertFalse(unpinned.enableRpgEngine)
        assertFalse(UiDestinationId.JOURNEY in unpinned.updatedDestinations)

        val attemptRemoveHub = NavigationFilterResolver.toggleDestinationWithModuleEffect(
            current = initial,
            target = UiDestinationId.HUB,
            enabled = false
        )
        assertTrue(UiDestinationId.HUB in attemptRemoveHub.updatedDestinations)
    }

    @Test
    fun resolveCompactNavBarMode_neverDropsTwoTabs_andRespectsSimpleMode() {
        assertEquals(
            CompactNavBarMode.DOCKED_BAR,
            HabitatShellNavMapper.resolveCompactNavBarMode(
                tabCount = 2,
                preferredChromeStyle = NavChromeStyle.FLOATING_PILL,
                simpleMode = false
            )
        )
        assertEquals(
            CompactNavBarMode.DOCKED_BAR,
            HabitatShellNavMapper.resolveCompactNavBarMode(
                tabCount = 4,
                preferredChromeStyle = NavChromeStyle.FLOATING_PILL,
                simpleMode = true
            )
        )
        assertEquals(
            CompactNavBarMode.DOCKED_BAR,
            HabitatShellNavMapper.resolveCompactNavBarMode(
                tabCount = 4,
                preferredChromeStyle = NavChromeStyle.DOCKED_BAR,
                simpleMode = false
            )
        )
        assertEquals(
            CompactNavBarMode.FLOATING_PILL,
            HabitatShellNavMapper.resolveCompactNavBarMode(
                tabCount = 4,
                preferredChromeStyle = NavChromeStyle.FLOATING_PILL,
                simpleMode = false
            )
        )
    }

    @Test
    fun encodeConfigInternal_roundTripsUiShellVersion() {
        val original = HabitatUiConfig(
            uiShellVersion = HabitatUiConfig.CURRENT_UI_SHELL_VERSION,
            maxContentWidthDp = 920f,
            navChromeStyle = NavChromeStyle.FLOATING_PILL
        )
        val encoded = HabitatUiConfigCodec.encodeConfigInternal(original)
        val decoded = HabitatUiConfigCodec.decodeConfigInternal(encoded).getOrThrow()
        assertEquals(HabitatUiConfig.CURRENT_UI_SHELL_VERSION, decoded.uiShellVersion)
        assertEquals(920f, decoded.maxContentWidthDp, 0.01f)
        assertEquals(NavChromeStyle.FLOATING_PILL, decoded.navChromeStyle)
    }

    @Test
    fun resolveRouteMaxWidthDp_unclampsMultiPaneWorkspaces_andHonorsUserSlider() {
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("HUB"))
        assertEquals(HabitatContentRole.MULTI_PANE_WORKSPACE, HabitatWindowLayoutSpec.contentRoleForRoute("SKILL_TREE_OVERLAY"))
        assertNull(
            HabitatWindowLayoutSpec.resolveRouteMaxWidthDp(
                widthClass = HabitatWindowSizeClass.EXPANDED,
                contentRole = HabitatContentRole.MULTI_PANE_WORKSPACE,
                userMaxContentWidthDp = 720
            )
        )
        assertEquals(
            1040,
            HabitatWindowLayoutSpec.resolveRouteMaxWidthDp(
                widthClass = HabitatWindowSizeClass.EXPANDED,
                contentRole = HabitatContentRole.STANDARD_FEED,
                userMaxContentWidthDp = 1040
            )
        )
        assertEquals(
            HabitatWindowLayoutSpec.MAX_GAMBLING_WIDTH_DP,
            HabitatWindowLayoutSpec.resolveRouteMaxWidthDp(
                widthClass = HabitatWindowSizeClass.EXPANDED,
                contentRole = HabitatContentRole.GAMBLING_CARD,
                userMaxContentWidthDp = 1200
            )
        )
    }

    @Test
    fun catalogsAndDefaults_coverAll11Modules_8QuickCreates_andSafeGamblingDefaults() {
        assertEquals(11, HabitatModuleId.entries.size)
        assertEquals(HabitatModuleId.entries.toSet(), HabitatModuleControlCatalog.all.map { it.moduleId }.toSet())
        assertEquals(HabitatModuleId.entries.toSet(), IntegrationIntroCatalog.all.map { it.moduleId }.toSet())
        assertEquals(
            setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI),
            HabitatModuleId.DEFAULT_ENABLED_MODULES
        )
        assertEquals(8, QuickCreateActionCatalog.all.size)
        assertTrue(SettingsSearchCatalog.allEntries.all { it.targetShellSection() in ControlShellSection.entries })
        assertEquals(
            setOf(OnboardingReplayRequest.NONE, OnboardingReplayRequest.SETUP, OnboardingReplayRequest.WALKTHROUGH),
            OnboardingReplayRequest.entries.toSet()
        )
        val defaultGambling = GamblingConfig()
        assertFalse(defaultGambling.gamblingEnabled)
    }
}
