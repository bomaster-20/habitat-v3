package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.model.IntegrationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationFilterResolverTest {

    @Test
    fun hub_canNeverBeRemovedOrFilteredOut() {
        val afterToggleOff = NavigationFilterResolver.toggleDestination(
            current = listOf(UiDestinationId.TODAY, UiDestinationId.PULSE, UiDestinationId.HUB),
            target = UiDestinationId.HUB,
            enabled = false
        )
        assertTrue(UiDestinationId.HUB in afterToggleOff)

        val resolvedEmpty = NavigationFilterResolver.resolveVisibleDestinations(
            configured = emptyList(),
            enabledSpokes = emptySet(),
            filterByActiveModules = true
        )
        assertEquals(listOf(UiDestinationId.HUB), resolvedEmpty)
    }

    @Test
    fun inactiveSpokeDestinations_areFilteredAndRestoredWhenEnabled() {
        val configured = listOf(
            UiDestinationId.TODAY,
            UiDestinationId.BUDGET,
            UiDestinationId.FITNESS,
            UiDestinationId.HEALTH,
            UiDestinationId.ANKI,
            UiDestinationId.HUB
        )
        val noneEnabled = NavigationFilterResolver.resolveVisibleDestinations(configured, emptySet(), true)
        assertEquals(listOf(UiDestinationId.TODAY, UiDestinationId.HUB), noneEnabled)

        val fitnessAndBudget = NavigationFilterResolver.resolveVisibleDestinations(
            configured,
            setOf(IntegrationId.FITNESS_OPENGYM, IntegrationId.FINANCE_ALERTS),
            true
        )
        assertTrue(UiDestinationId.BUDGET in fitnessAndBudget)
        assertTrue(UiDestinationId.FITNESS in fitnessAndBudget)
        assertFalse(UiDestinationId.HEALTH in fitnessAndBudget)
        assertFalse(UiDestinationId.ANKI in fitnessAndBudget)
    }

    @Test
    fun startDestination_fallsBackToFirstVisibleWhenHidden() {
        val visible = listOf(UiDestinationId.PULSE, UiDestinationId.HUB)
        assertEquals(
            UiDestinationId.PULSE,
            NavigationFilterResolver.resolveStartDestination(UiDestinationId.BUDGET, visible)
        )
        assertEquals(
            UiDestinationId.HUB,
            NavigationFilterResolver.resolveStartDestination(UiDestinationId.HUB, visible)
        )
    }

    @Test
    fun reorder_moveUpAndMoveDownMaintainBounds() {
        val base = listOf(UiDestinationId.TODAY, UiDestinationId.PULSE, UiDestinationId.HUB)
        assertEquals(base, NavigationFilterResolver.moveUp(base, UiDestinationId.TODAY))
        assertEquals(base, NavigationFilterResolver.moveDown(base, UiDestinationId.HUB))

        val movedUp = NavigationFilterResolver.moveUp(base, UiDestinationId.PULSE)
        assertEquals(listOf(UiDestinationId.PULSE, UiDestinationId.TODAY, UiDestinationId.HUB), movedUp)

        val movedDown = NavigationFilterResolver.moveDown(movedUp, UiDestinationId.PULSE)
        assertEquals(base, movedDown)
    }
}
