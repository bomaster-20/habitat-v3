package com.habitat.companion.v3.core.domain

import com.habitat.companion.v3.core.domain.model.IntegrationStatus
import com.habitat.companion.v3.core.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndStatusTest {
    @Test
    fun themeMode_containsExactExpectedValues() {
        val values = ThemeMode.entries.map { it.name }.toSet()
        assertEquals(setOf("SYSTEM", "AMOLED_DARK", "WARM_PAPER"), values)
    }

    @Test
    fun integrationStatus_containsAllExpectedStates() {
        val values = IntegrationStatus.entries.map { it.name }.toSet()
        assertTrue(values.containsAll(setOf("DORMANT", "UNAVAILABLE", "READ_ONLY", "ACTIVE")))
        assertEquals(4, IntegrationStatus.entries.size)
    }
}
