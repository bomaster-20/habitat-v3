package com.habitat.companion.v3.core.domain.health

import org.junit.Assert.assertEquals
import org.junit.Test

class HealthAvailabilityResolverTest {

    @Test
    fun android14PlusAvailable_routesToSystemSettings() {
        assertEquals(
            HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.AVAILABLE, sdkInt = 34)
        )
        assertEquals(
            HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.AVAILABLE, sdkInt = 36)
        )
    }

    @Test
    fun android13UpdateRequired_routesToPlayStoreUpdate() {
        assertEquals(
            HealthLaunchAction.OPEN_PLAY_STORE_UPDATE,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UPDATE_REQUIRED, sdkInt = 33)
        )
    }

    @Test
    fun android14PlusUpdateRequired_staysOnSystemSettings() {
        assertEquals(
            HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UPDATE_REQUIRED, sdkInt = 34)
        )
    }

    @Test
    fun unavailable_returnsShowUnavailable() {
        assertEquals(
            HealthLaunchAction.SHOW_UNAVAILABLE,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UNAVAILABLE, sdkInt = 34)
        )
        assertEquals(
            HealthLaunchAction.SHOW_UNAVAILABLE,
            HealthAvailabilityResolver.resolveLaunchAction(HealthSdkAvailability.UNAVAILABLE, sdkInt = 28)
        )
    }
}
