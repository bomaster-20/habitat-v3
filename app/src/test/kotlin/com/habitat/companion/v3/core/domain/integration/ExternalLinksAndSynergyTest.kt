package com.habitat.companion.v3.core.domain.integration

import com.habitat.companion.v3.core.domain.model.IntegrationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalLinksAndSynergyTest {

    @Test
    fun externalAppLinks_areVerifiedHttpsUrls() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=neth.iecal.curbox",
            ExternalAppLinks.forSpoke(IntegrationId.CURBOX)?.installUrl
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.ichi2.anki",
            ExternalAppLinks.forSpoke(IntegrationId.ANKI)?.installUrl
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=org.tasks",
            ExternalAppLinks.forSpoke(IntegrationId.TASKS)?.installUrl
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata",
            ExternalAppLinks.forSpoke(IntegrationId.HEALTH_CONNECT)?.installUrl
        )
        assertEquals(
            "https://github.com/DuarteSantos8/openGym/releases",
            ExternalAppLinks.forSpoke(IntegrationId.FITNESS_OPENGYM)?.installUrl
        )
        ExternalAppLinks.all.forEach { link ->
            assertTrue("Link must use HTTPS: ${link.installUrl}", link.installUrl.startsWith("https://"))
        }
    }

    @Test
    fun allSevenSpokes_haveSetupWizardStepsAndSynergyNodes() {
        IntegrationId.entries.forEach { id ->
            val steps = SpokeSetupWizardRegistry.stepsFor(id)
            assertTrue("Wizard steps missing for $id", steps.size >= 4)
            assertEquals((1..steps.size).toList(), steps.map { it.number })

            val node = SpokeSynergyGraph.nodeFor(id)
            assertNotNull(node)
            assertTrue(node.roleCategory.isNotBlank())
            assertTrue(node.feedsInto.isNotBlank())
            assertTrue(node.suggestedPeers.isNotEmpty())
        }
    }

    @Test
    fun suggestedInactivePeers_excludesAlreadyEnabledSpokes() {
        val peers = SpokeSynergyGraph.suggestedInactivePeers(
            activatedId = IntegrationId.CURBOX,
            enabledSpokes = setOf(IntegrationId.CURBOX, IntegrationId.ANKI)
        )
        assertFalse(IntegrationId.ANKI in peers)
        assertTrue(IntegrationId.TASKS in peers)
    }
}
