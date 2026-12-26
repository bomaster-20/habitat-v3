package com.habitat.companion.v3.core.domain.shell

import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.OnboardingEngine
import com.habitat.companion.v3.core.domain.onboarding.OnboardingReplayRequest
import com.habitat.companion.v3.core.domain.onboarding.OnboardingState
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.HubCategoryId
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.core.domain.ui.SettingsSearchCatalog
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import com.habitat.companion.v3.core.domain.ui.targetShellSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlShellFoundationTest {

    @Test
    fun decodeConfigInternalWithMigration_upgradesLegacyConfigAndPreservesUserValues() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "simpleMode": true,
              "paletteMode": "CUSTOM_DIY",
              "backgroundStyle": "ANIMATED_LIQUID_GRADIENT",
              "cardCornerRadiusDp": 18.5,
              "accentHex": 4289765432,
              "secondaryHex": 4284262523,
              "backgroundHex": 4278190080,
              "surfaceHex": 4279374354,
              "motionScale": 0.9,
              "activePresetId": "my_night",
              "customPresets": [
                {
                  "id": "p1",
                  "name": "Night Study",
                  "config": {
                    "schemaVersion": 1,
                    "paletteMode": "AMOLED_DARK"
                  }
                }
              ],
              "unlockedBossThemeIds": ["obsidian_ember"],
              "removedLegacyToggleFromRc1": true
            }
        """.trimIndent()

        val result = HabitatUiConfigCodec.decodeConfigInternalWithMigration(legacyJson).getOrThrow()
        assertEquals(HabitatUiConfig.LEGACY_UI_SHELL_VERSION, result.migratedFromShellVersion)
        assertEquals(HabitatUiConfig.CURRENT_UI_SHELL_VERSION, result.config.uiShellVersion)
        assertTrue(result.config.simpleMode)
        assertEquals(ThemePaletteMode.CUSTOM_DIY, result.config.paletteMode)
        assertEquals(BackgroundStyle.ANIMATED_LIQUID_GRADIENT, result.config.backgroundStyle)
        assertEquals(18.5f, result.config.cardCornerRadiusDp, 0.001f)
        assertEquals(4289765432L, result.config.accentHex)
        assertEquals("my_night", result.config.activePresetId)
        assertEquals(1, result.config.customPresets.size)
        assertEquals("Night Study", result.config.customPresets.first().name)
        assertEquals(setOf("obsidian_ember"), result.config.unlockedBossThemeIds)
        assertTrue(UiDestinationId.HUB in result.config.navDestinations)

        // Internal convenience wrapper succeeds identically
        val direct = HabitatUiConfigCodec.decodeConfigInternal(legacyJson).getOrThrow()
        assertEquals(result.config, direct)

        // External strict decoder still rejects unknown legacy keys
        assertTrue(HabitatUiConfigCodec.decodeConfig(legacyJson).isFailure)
    }

    @Test
    fun decodeConfigInternalWithMigration_currentVersionReportsNoMigration() {
        val current = HabitatUiConfig(
            uiShellVersion = HabitatUiConfig.CURRENT_UI_SHELL_VERSION,
            paletteMode = ThemePaletteMode.WARM_PAPER
        )
        val encoded = HabitatUiConfigCodec.encodeConfig(current)
        val decoded = HabitatUiConfigCodec.decodeConfigInternalWithMigration(encoded).getOrThrow()

        assertNull(decoded.migratedFromShellVersion)
        assertEquals(HabitatUiConfig.CURRENT_UI_SHELL_VERSION, decoded.config.uiShellVersion)
        assertEquals(ThemePaletteMode.WARM_PAPER, decoded.config.paletteMode)
    }

    @Test
    fun withUiAndNavResetToDefaults_resetsStylingWhileOptionallyKeepingBossThemes() {
        val custom = HabitatUiConfig(
            simpleMode = true,
            paletteMode = ThemePaletteMode.CUSTOM_DIY,
            cardCornerRadiusDp = 12f,
            motionScale = 0.5f,
            navDestinations = listOf(UiDestinationId.TODAY, UiDestinationId.JOURNEY, UiDestinationId.HUB),
            startDestination = UiDestinationId.JOURNEY,
            customPresets = listOf(NamedUiPreset(id = "saved", name = "Saved", config = HabitatUiConfig())),
            unlockedBossThemeIds = setOf("obsidian_ember", "linen_sage")
        )

        val preserved = custom.withUiAndNavResetToDefaults(preserveUnlockedBossThemes = true)
        assertFalse(preserved.simpleMode)
        assertEquals(ThemePaletteMode.SYSTEM, preserved.paletteMode)
        assertEquals(HabitatUiConfig.DEFAULT_NAV_DESTINATIONS, preserved.navDestinations)
        assertEquals(UiDestinationId.TODAY, preserved.startDestination)
        assertTrue(preserved.customPresets.isEmpty())
        assertEquals(setOf("obsidian_ember", "linen_sage"), preserved.unlockedBossThemeIds)
        assertEquals(HabitatUiConfig.CURRENT_UI_SHELL_VERSION, preserved.uiShellVersion)

        val wiped = custom.withUiAndNavResetToDefaults(preserveUnlockedBossThemes = false)
        assertTrue(wiped.unlockedBossThemeIds.isEmpty())
    }

    @Test
    fun onboardingReplayHelpers_manageReplayWithoutTouchingModulesOrSynergies() {
        val initial = OnboardingState(
            enabledModules = setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI, HabitatModuleId.RPG_ENGINE),
            introSeenModules = setOf(HabitatModuleId.CURBOX),
            celebrationShownIds = setOf("integration:CURBOX"),
            unlockedSynergyIds = setOf(SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC),
            hasCompletedSetup = false,
            hasCompletedWalkthrough = false
        )

        assertTrue(OnboardingEngine.shouldPresentSetup(initial))
        assertFalse(OnboardingEngine.shouldPresentWalkthrough(initial))

        val setupDone = initial.copy(hasCompletedSetup = true)
        assertFalse(OnboardingEngine.shouldPresentSetup(setupDone))
        assertTrue(OnboardingEngine.shouldPresentWalkthrough(setupDone))

        val bothDone = setupDone.copy(hasCompletedWalkthrough = true)
        assertFalse(OnboardingEngine.shouldPresentSetup(bothDone))
        assertFalse(OnboardingEngine.shouldPresentWalkthrough(bothDone))

        val replaySetup = OnboardingEngine.requestSetupReplay(bothDone)
        assertEquals(OnboardingReplayRequest.SETUP, replaySetup.pendingReplayRequest)
        assertTrue(OnboardingEngine.shouldPresentSetup(replaySetup))
        assertFalse(OnboardingEngine.shouldPresentWalkthrough(replaySetup))

        val replayWalkthrough = OnboardingEngine.requestWalkthroughReplay(bothDone)
        assertEquals(OnboardingReplayRequest.WALKTHROUGH, replayWalkthrough.pendingReplayRequest)
        assertFalse(OnboardingEngine.shouldPresentSetup(replayWalkthrough))
        assertTrue(OnboardingEngine.shouldPresentWalkthrough(replayWalkthrough))

        val cleared = OnboardingEngine.clearReplayRequest(replayWalkthrough)
        assertEquals(OnboardingReplayRequest.NONE, cleared.pendingReplayRequest)
        assertFalse(OnboardingEngine.shouldPresentWalkthrough(cleared))

        val resetFlags = OnboardingEngine.resetReplayFlagsOnly(replayWalkthrough)
        assertFalse(resetFlags.hasCompletedSetup)
        assertFalse(resetFlags.hasCompletedWalkthrough)
        assertEquals(OnboardingReplayRequest.NONE, resetFlags.pendingReplayRequest)
        assertEquals(initial.enabledModules, resetFlags.enabledModules)
        assertEquals(initial.introSeenModules, resetFlags.introSeenModules)
        assertEquals(initial.celebrationShownIds, resetFlags.celebrationShownIds)
        assertEquals(initial.unlockedSynergyIds, resetFlags.unlockedSynergyIds)
    }

    @Test
    fun moduleControlCatalog_coversAllElevenModulesWithSafeDefaults() {
        val catalogIds = HabitatModuleControlCatalog.all.map { it.moduleId }
        assertEquals(HabitatModuleId.entries.size, catalogIds.size)
        assertEquals(HabitatModuleId.entries.toSet(), catalogIds.toSet())

        val gambling = HabitatModuleControlCatalog.specFor(HabitatModuleId.GAMBLING_STAKES)
        assertTrue(gambling.requiresExplicitOptIn)
        assertFalse(HabitatModuleId.RPG_ENGINE.defaultEnabledInSetup)

        for (spec in HabitatModuleControlCatalog.all) {
            assertTrue("Blank title for ${spec.moduleId}", spec.title.isNotBlank())
            assertTrue("Blank tagline for ${spec.moduleId}", spec.tagline.isNotBlank())
            assertEquals(spec.moduleId.toIntegrationIdOrNull(), spec.integrationId)
        }
    }

    @Test
    fun quickCreateCatalog_hasUniqueVerifiedActionsAndFiltersByEnabledModules() {
        val all = QuickCreateActionCatalog.all
        assertEquals(QuickCreateActionId.entries.size, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)

        for (action in all) {
            assertTrue("Blank title for ${action.id}", action.title.isNotBlank())
            assertTrue("Blank subtitle for ${action.id}", action.subtitle.isNotBlank())
            assertTrue("Blank backendAnchor for ${action.id}", action.backendAnchor.isNotBlank())
        }

        val defaultAvailable = QuickCreateActionCatalog.availableFor(HabitatModuleId.DEFAULT_ENABLED_MODULES)
            .map { it.id }
            .toSet()
        assertTrue(QuickCreateActionId.NEW_TASK in defaultAvailable)
        assertTrue(QuickCreateActionId.NEW_SUBTASK in defaultAvailable)
        assertTrue(QuickCreateActionId.SAVE_UI_PRESET in defaultAvailable)
        assertTrue(QuickCreateActionId.START_CURBOX_FOCUS in defaultAvailable)
        assertFalse(QuickCreateActionId.NEW_BOSS in defaultAvailable)
        assertFalse(QuickCreateActionId.NEW_DUNGEON_RUN in defaultAvailable)

        val withRpg = QuickCreateActionCatalog.availableFor(
            HabitatModuleId.DEFAULT_ENABLED_MODULES + HabitatModuleId.RPG_ENGINE
        ).map { it.id }.toSet()
        assertTrue(QuickCreateActionId.NEW_BOSS in withRpg)
        assertTrue(QuickCreateActionId.NEW_DUNGEON_RUN in withRpg)
    }

    @Test
    fun searchMapping_coversAllLegacyCategoriesAndUpdatesRoomVersionLabel() {
        val mapped = HubCategoryId.entries.map { ControlShellSearchMapping.sectionFor(it) }.toSet()
        assertTrue(mapped.isNotEmpty())

        for (entry in SettingsSearchCatalog.allEntries) {
            val expectedSection = ControlShellSearchMapping.sectionFor(entry.category)
            assertEquals(expectedSection, entry.targetShellSection())
        }

        val licenseEntry = SettingsSearchCatalog.allEntries.first { it.id == "licenses_version" }
        assertTrue(
            "Expected Room v6 in licenses_version subtitle, got: ${licenseEntry.subtitle}",
            licenseEntry.subtitle.contains("Room v6")
        )
    }
}
