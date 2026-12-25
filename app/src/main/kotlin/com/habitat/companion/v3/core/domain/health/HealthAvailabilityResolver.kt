package com.habitat.companion.v3.core.domain.health

/**
 * Pure-Kotlin mapper from `HealthConnectClient.getSdkStatus()` availability + Android API level
 * to the correct launch/fallback action so Android 14+ APEX devices never report false "App Missing".
 */
object HealthAvailabilityResolver {
    const val ANDROID_14_API_LEVEL: Int = 34

    fun resolveLaunchAction(
        availability: HealthSdkAvailability,
        sdkInt: Int
    ): HealthLaunchAction = when (availability) {
        HealthSdkAvailability.AVAILABLE -> HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS
        HealthSdkAvailability.UPDATE_REQUIRED -> {
            if (sdkInt < ANDROID_14_API_LEVEL) {
                HealthLaunchAction.OPEN_PLAY_STORE_UPDATE
            } else {
                HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS
            }
        }
        HealthSdkAvailability.UNAVAILABLE -> HealthLaunchAction.SHOW_UNAVAILABLE
    }
}
