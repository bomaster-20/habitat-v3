package com.habitat.companion.v3.integration

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.health.connect.client.HealthConnectClient
import com.habitat.companion.v3.core.domain.health.HealthAvailabilityResolver
import com.habitat.companion.v3.core.domain.health.HealthLaunchAction
import com.habitat.companion.v3.core.domain.health.HealthSdkAvailability
import com.habitat.companion.v3.core.domain.integration.ExternalAppLinks
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.integration.fitness.FitnessContractConstants
import com.habitat.companion.v3.integration.healthconnect.HealthConnectContractConstants

/**
 * Zero-permission external app discovery & HTTPS install link launcher (Slice 5B, Wave 7, Wave 8).
 * Uses `HealthConnectClient.getSdkStatus(context)` for Android 14+ APEX Health Connect detection,
 * Play Store + GitHub/FOSS candidate parity for `openGym`, and gracefully catches
 * ActivityNotFoundException so devices without Play Store or a browser never crash.
 */
object ExternalAppLauncher {

    fun isInstalled(context: Context, spokeId: IntegrationId): Boolean {
        if (spokeId == IntegrationId.HEALTH_CONNECT) {
            return resolveHealthAvailability(context) == HealthSdkAvailability.AVAILABLE
        }
        val pm = context.packageManager
        val candidates = when (spokeId) {
            IntegrationId.CURBOX -> listOf("neth.iecal.curbox", "neth.iecal.curbox.debug")
            IntegrationId.ANKI -> listOf("com.ichi2.anki")
            IntegrationId.TASKS -> listOf("org.tasks")
            IntegrationId.HEALTH_CONNECT -> return false
            IntegrationId.FITNESS_OPENGYM -> FitnessContractConstants.CANDIDATE_PACKAGE_IDS
            IntegrationId.CALENDAR,
            IntegrationId.FINANCE_ALERTS -> return true
        }
        return candidates.any { pkg -> isPackagePresent(pm, pkg) }
    }

    fun resolveInstalledOpenGymPackage(
        context: Context,
        preferredPackage: String? = null
    ): String? {
        val pm = context.packageManager
        if (!preferredPackage.isNullOrBlank() && isPackagePresent(pm, preferredPackage)) {
            return preferredPackage
        }
        return FitnessContractConstants.CANDIDATE_PACKAGE_IDS.firstOrNull { isPackagePresent(pm, it) }
    }

    fun resolveHealthAvailability(context: Context): HealthSdkAvailability =
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthSdkAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthSdkAvailability.UPDATE_REQUIRED
            else -> HealthSdkAvailability.UNAVAILABLE
        }

    private fun isPackagePresent(pm: PackageManager, packageName: String): Boolean = runCatching {
        pm.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    fun openInstallLink(context: Context, spokeId: IntegrationId): Boolean {
        if (spokeId == IntegrationId.HEALTH_CONNECT) {
            return openHealthConnect(context)
        }
        val link = ExternalAppLinks.forSpoke(spokeId) ?: return false
        return openHttpsUrl(context, link.installUrl)
    }

    fun openHttpsUrl(context: Context, url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true)) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun openExternalAppOrSettings(context: Context, spokeId: IntegrationId): Boolean {
        if (spokeId == IntegrationId.HEALTH_CONNECT) {
            return openHealthConnect(context)
        }
        val pkg = when (spokeId) {
            IntegrationId.CURBOX -> "neth.iecal.curbox"
            IntegrationId.ANKI -> "com.ichi2.anki"
            IntegrationId.TASKS -> "org.tasks"
            IntegrationId.FITNESS_OPENGYM -> resolveInstalledOpenGymPackage(context)
            else -> null
        }
        if (pkg != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                return runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
            }
        }
        return openHabitatAppInfoSettings(context)
    }

    private fun openHealthConnect(context: Context): Boolean {
        val action = HealthAvailabilityResolver.resolveLaunchAction(
            availability = resolveHealthAvailability(context),
            sdkInt = Build.VERSION.SDK_INT
        )
        return when (action) {
            HealthLaunchAction.OPEN_HEALTH_CONNECT_SETTINGS -> {
                val settingsIntent = Intent(HealthConnectContractConstants.ACTION_HEALTH_CONNECT_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(settingsIntent)
                    true
                } catch (_: ActivityNotFoundException) {
                    openHabitatAppInfoSettings(context)
                } catch (_: Exception) {
                    openHabitatAppInfoSettings(context)
                }
            }
            HealthLaunchAction.OPEN_PLAY_STORE_UPDATE -> {
                val providerPkg = HealthConnectContractConstants.LEGACY_PLAY_STORE_PACKAGE
                val marketIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=$providerPkg")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    context.startActivity(marketIntent)
                    true
                }.getOrElse {
                    openHttpsUrl(context, "https://play.google.com/store/apps/details?id=$providerPkg")
                }
            }
            HealthLaunchAction.SHOW_UNAVAILABLE -> false
        }
    }

    fun openHabitatAppInfoSettings(context: Context): Boolean = try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
