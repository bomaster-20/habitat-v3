package com.habitat.companion.v3.core.domain.onboarding

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingEngineTest {

    private val baseMs = 1_767_004_200_000L

    @Test
    fun defaultSetup_enablesOnlyCurboxAndGeminiAi() {
        val state = OnboardingState()
        assertEquals(setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI), state.enabledModules)
        assertEquals(11, HabitatModuleId.entries.size)
        assertEquals(2, HabitatModuleId.entries.count { it.defaultEnabledInSetup })
        assertEquals(CelebrationStyle.EXPRESSIVE_MASCOT, state.celebrationStyle)

        // Clean 1:1 bridge with existing Tier-1 IntegrationId
        for (integrationId in IntegrationId.entries) {
            val module = HabitatModuleId.fromIntegrationId(integrationId)
            assertEquals(integrationId, module.toIntegrationIdOrNull())
            assertEquals(module, HabitatModuleId.fromEventId(integrationId.name))
        }
        assertEquals(null, HabitatModuleId.fromEventId("UNKNOWN_MODULE_XYZ"))
    }

    @Test
    fun introCatalog_hasAllElevenAccurateSpecs() {
        assertEquals(11, IntegrationIntroCatalog.all.size)
        for (module in HabitatModuleId.entries) {
            val spec = IntegrationIntroCatalog.specFor(module)
            assertTrue("title blank for $module", spec.title.isNotBlank())
            assertTrue("tagline blank for $module", spec.tagline.isNotBlank())
            assertTrue("whatItDoes blank for $module", spec.whatItDoes.isNotBlank())
            assertTrue("howItActsAndPrivacy blank for $module", spec.howItActsAndPrivacy.isNotBlank())
            assertTrue("whatItAddsToHabitat empty for $module", spec.whatItAddsToHabitat.isNotEmpty())
        }
        // Grounded accuracy checks
        val anki = IntegrationIntroCatalog.specFor(HabitatModuleId.ANKI_DROID)
        assertTrue(anki.howItActsAndPrivacy.contains("zero writes", ignoreCase = true))
        val calendar = IntegrationIntroCatalog.specFor(HabitatModuleId.CALENDAR)
        assertTrue(calendar.howItActsAndPrivacy.contains("zero Gmail OAuth", ignoreCase = true))
        val openGym = IntegrationIntroCatalog.specFor(HabitatModuleId.OPEN_GYM)
        assertTrue(openGym.howItActsAndPrivacy.contains("Play Store", ignoreCase = true))
        assertTrue(openGym.howItActsAndPrivacy.contains("GitHub", ignoreCase = true))
        val curbox = IntegrationIntroCatalog.specFor(HabitatModuleId.CURBOX)
        assertTrue(curbox.howItActsAndPrivacy.contains("zero bypass", ignoreCase = true))
    }

    @Test
    fun activateModule_emitsOneTimeCelebrationOnceAndDoesNotReEnqueueAfterAck() {
        val initial = OnboardingState()
        val first = OnboardingEngine.activateModule(initial, HabitatModuleId.TASKS_ORG, baseMs)
        assertTrue(HabitatModuleId.TASKS_ORG in first.updatedState.enabledModules)
        assertEquals(1, first.emittedCelebrations.count { it.kind == CelebrationEventKind.INTEGRATION_ACTIVATED })

        val celId = OnboardingEngine.integrationCelebrationId(HabitatModuleId.TASKS_ORG)
        val afterAck = OnboardingEngine.acknowledgeCelebration(first.updatedState, celId)
        assertTrue(celId in afterAck.celebrationShownIds)
        assertTrue(afterAck.pendingCelebrationQueue.none { it.id == celId })

        // Re-activating after ack does NOT re-enqueue the one-time celebration
        val second = OnboardingEngine.activateModule(afterAck, HabitatModuleId.TASKS_ORG, baseMs + 5_000L)
        assertTrue(second.emittedCelebrations.none { it.id == celId })
        assertTrue(second.updatedState.pendingCelebrationQueue.none { it.id == celId })
    }

    @Test
    fun activationPlan_collapsesWhenReducedMotionAndUsesHonestLocalSteps() {
        val reduced = OnboardingEngine.buildActivationPlan(HabitatModuleId.ANKI_DROID, reducedMotionEnabled = true)
        assertEquals(1, reduced.steps.size)
        assertEquals(0L, reduced.totalDurationMs)
        assertTrue(reduced.cancellable)

        val normal = OnboardingEngine.buildActivationPlan(HabitatModuleId.ANKI_DROID, reducedMotionEnabled = false)
        assertEquals(4, normal.steps.size)
        assertEquals(1600L, normal.totalDurationMs)
        assertTrue(normal.steps.none { it.label.contains("MB", ignoreCase = true) || it.label.contains("DEX", ignoreCase = true) })
    }

    @Test
    fun searchFilterAndCelebrationStyleAndSyntheticCleanup_behaveCleanly() {
        var state = OnboardingState()
        assertTrue(OnboardingEngine.isFeatureSearchable(HabitatModuleId.CURBOX, state))
        assertTrue(OnboardingEngine.isFeatureSearchable(HabitatModuleId.GEMINI_AI, state))
        assertFalse(OnboardingEngine.isFeatureSearchable(HabitatModuleId.GAMBLING_STAKES, state))

        state = state.copy(celebrationStyle = CelebrationStyle.ABSTRACT_M3E_BURST)
        val activated = OnboardingEngine.activateModule(state, HabitatModuleId.FINANCE_ALERTS, baseMs).updatedState
        assertEquals(
            CelebrationStyle.ABSTRACT_M3E_BURST,
            activated.pendingCelebrationQueue.first { it.moduleId == HabitatModuleId.FINANCE_ALERTS }.styleSnapshot
        )

        val realCelId = OnboardingEngine.integrationCelebrationId(HabitatModuleId.FINANCE_ALERTS)
        var withAck = OnboardingEngine.acknowledgeCelebration(activated, realCelId)
        withAck = OnboardingEngine.enqueueSyntheticCelebration(
            state = withAck,
            kind = CelebrationEventKind.SYNERGY_UNLOCKED,
            title = "Dev Synergy",
            subtitle = "Synthetic",
            synergyId = SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC,
            nowEpochMs = baseMs + 1_000L
        )
        assertTrue(withAck.pendingCelebrationQueue.any { it.isSyntheticDev })

        val cleaned = OnboardingEngine.resetSyntheticCelebrations(withAck)
        assertTrue(cleaned.pendingCelebrationQueue.none { it.isSyntheticDev })
        assertTrue(realCelId in cleaned.celebrationShownIds)
    }
}
