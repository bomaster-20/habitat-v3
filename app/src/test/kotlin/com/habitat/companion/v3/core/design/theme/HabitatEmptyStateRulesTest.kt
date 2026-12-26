package com.habitat.companion.v3.core.design.theme

import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatEmptyStateRulesTest {

    @Test
    fun dataStatusMappings_neverFabricateOrNudgeOptedOutUsers() {
        val noData = HabitatEmptyStateRules.copyForDataStatus(WrappedDataStatus.NO_DATA, "Fitness")
        assertEquals("No data yet", noData.title)
        assertTrue(noData.message.contains("Fitness"))
        assertFalse(noData.showActionButton)

        val disabled = HabitatEmptyStateRules.copyForDataStatus(WrappedDataStatus.MODULE_DISABLED, "AnkiDroid")
        assertEquals("Module turned off", disabled.title)
        assertTrue(disabled.message.contains("AnkiDroid"))
        assertFalse(disabled.showActionButton)

        val optedOut = HabitatEmptyStateRules.copyForDataStatus(WrappedDataStatus.OPTED_OUT, "Gambling")
        assertEquals("Opted out", optedOut.title)
        assertFalse(optedOut.showActionButton)
        val lower = (optedOut.title + " " + optedOut.message).lowercase()
        assertFalse(lower.contains("enable"))
        assertFalse(lower.contains("try"))
        assertFalse(lower.contains("win"))
        assertFalse(lower.contains("bonus"))
        assertFalse(lower.contains("turn on"))
    }
}
