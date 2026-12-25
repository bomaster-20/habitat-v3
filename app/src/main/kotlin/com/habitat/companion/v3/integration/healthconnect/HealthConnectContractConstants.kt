package com.habitat.companion.v3.integration.healthconnect

/**
 * Pure-JVM safe Health Connect read-only contract constants.
 * ZERO `WRITE_*` permissions, ZERO background health read permissions.
 */
object HealthConnectContractConstants {
    const val PERMISSION_READ_STEPS = "android.permission.health.READ_STEPS"
    const val PERMISSION_READ_SLEEP = "android.permission.health.READ_SLEEP"
    const val PERMISSION_READ_HEART_RATE = "android.permission.health.READ_HEART_RATE"
    const val PERMISSION_READ_NUTRITION = "android.permission.health.READ_NUTRITION"
    const val PERMISSION_READ_EXERCISE = "android.permission.health.READ_EXERCISE"
    const val PERMISSION_READ_ACTIVE_CALORIES_BURNED = "android.permission.health.READ_ACTIVE_CALORIES_BURNED"
    const val PERMISSION_READ_TOTAL_CALORIES_BURNED = "android.permission.health.READ_TOTAL_CALORIES_BURNED"

    /** Strictly read-only permission set matching `AndroidManifest.xml`. */
    val REQUIRED_READ_PERMISSIONS: Set<String> = setOf(
        PERMISSION_READ_STEPS,
        PERMISSION_READ_SLEEP,
        PERMISSION_READ_HEART_RATE,
        PERMISSION_READ_NUTRITION,
        PERMISSION_READ_EXERCISE,
        PERMISSION_READ_ACTIVE_CALORIES_BURNED,
        PERMISSION_READ_TOTAL_CALORIES_BURNED
    )

    /** Used strictly for Android < 14 Play Store update fallback via `HealthAvailabilityResolver`. */
    const val LEGACY_PLAY_STORE_PACKAGE = "com.google.android.apps.healthdata"

    const val ACTION_HEALTH_CONNECT_SETTINGS = "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS"

    val CRONOMETER_PACKAGE_HINTS: Set<String> = setOf(
        "com.cronometer.android.gold",
        "com.cronometer.android"
    )
}
