package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SynergyEngineTest {

    @Test
    fun synergyRegistry_containsAllSevenValidSpecs() {
        assertEquals(7, SynergyId.entries.size)
        assertEquals(7, SynergyRegistry.all.size)
        for (id in SynergyId.entries) {
            val spec = SynergyRegistry.specFor(id)
            assertTrue("title blank for $id", spec.title.isNotBlank())
            assertTrue("shortBadge blank for $id", spec.shortBadge.isNotBlank())
            assertTrue("description blank for $id", spec.description.isNotBlank())
            assertTrue("requiredModules empty for $id", spec.requiredModules.isNotEmpty())
        }
    }

    @Test
    fun defaultSetup_activatesOnlySynergyDiscoveryAndInfographic() {
        val statuses = SynergyEngine.evaluateSynergies(HabitatModuleId.DEFAULT_ENABLED_MODULES)
        assertEquals(SynergyStatus.ACTIVE, statuses[SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.FITNESS_RECOVERY_COMBAT_LOOP])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.VOICE_TO_PROOF_PIPELINE])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.SENSOR_AND_WAR_ROOM_SPLIT])

        val graph = SynergyEngine.buildDependencyGraph(HabitatModuleId.DEFAULT_ENABLED_MODULES)
        assertEquals(11, graph.nodes.size)
        assertEquals(setOf(SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC), graph.activeSynergyIds)
        assertEquals(14, graph.completionPercent) // 1 / 7 = 14%
    }

    @Test
    fun detectNewlyUnlocked_firesAnkiRecallChainOnceWhenCalendarJoins() {
        val before = setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI, HabitatModuleId.ANKI_DROID, HabitatModuleId.RPG_ENGINE)
        val after = before + HabitatModuleId.CALENDAR

        val unlocked = SynergyEngine.detectNewlyUnlocked(before, after, emptySet())
        assertTrue(SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN in unlocked)
        assertTrue(SynergyId.EXAM_WEEK_AUTO_LOCKDOWN in unlocked)

        // Not repeated if already in alreadyUnlocked
        val repeated = SynergyEngine.detectNewlyUnlocked(before, after, unlocked.toSet())
        assertTrue(repeated.isEmpty())
    }

    @Test
    fun enhancementStatus_transitionsActiveToActiveEnhanced() {
        val cinemaBase = setOf(HabitatModuleId.FINANCE_ALERTS, HabitatModuleId.CALENDAR)
        assertEquals(
            SynergyStatus.ACTIVE,
            SynergyEngine.evaluateSynergies(cinemaBase)[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA]
        )
        assertEquals(
            SynergyStatus.ACTIVE_ENHANCED,
            SynergyEngine.evaluateSynergies(cinemaBase + HabitatModuleId.RPG_ENGINE)[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA]
        )

        val examBase = setOf(HabitatModuleId.CALENDAR, HabitatModuleId.CURBOX)
        assertEquals(
            SynergyStatus.ACTIVE,
            SynergyEngine.evaluateSynergies(examBase)[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN]
        )
        assertEquals(
            SynergyStatus.ACTIVE_ENHANCED,
            SynergyEngine.evaluateSynergies(examBase + HabitatModuleId.RPG_ENGINE)[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN]
        )
    }

    @Test
    fun graphEdgesAndModuleLookup_areConsistent() {
        val allOn = HabitatModuleId.entries.toSet()
        val graph = SynergyEngine.buildDependencyGraph(allOn)
        assertEquals(7, graph.activeSynergyIds.size)
        assertEquals(100, graph.completionPercent)
        assertTrue(graph.lockedSynergyIds.isEmpty())
        assertTrue(graph.edges.isNotEmpty())
        assertTrue(graph.edges.all { it.active })

        val lockedForAnkiOnDefault = SynergyEngine.getSynergiesForModule(
            moduleId = HabitatModuleId.ANKI_DROID,
            enabledModules = HabitatModuleId.DEFAULT_ENABLED_MODULES,
            onlyUnlocked = true
        )
        assertTrue(lockedForAnkiOnDefault.isEmpty())

        val allForAnki = SynergyEngine.getSynergiesForModule(HabitatModuleId.ANKI_DROID)
        assertEquals(listOf(SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN), allForAnki.map { it.id })
    }
}
