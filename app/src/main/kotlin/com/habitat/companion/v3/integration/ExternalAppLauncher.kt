package com.habitat.companion.v3.integration

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import com.habitat.companion.v3.core.domain.integration.ExternalAppLinks
import com.habitat.companion.v3.core.domain.model.IntegrationId

/**
 * Zero-permission external app discovery & HTTPS install link launcher (Slice 5B).
 * Gracefully catches ActivityNotFoundException so devices without Play Store or a browser never crash.
 */
object ExternalAppLauncher {

    fun isInstalled(context: Context, spokeId: IntegrationId): Boolean {
        val pm = context.packageManager
        val candidates = when (spokeId) {
            IntegrationId.CURBOX -> listOf("neth.iecal.curbox", "neth.iecal.curbox.debug")
            IntegrationId.ANKI -> listOf("com.ichi2.anki")
            IntegrationId.TASKS -> listOf("org.tasks")
            IntegrationId.HEALTH_CONNECT -> listOf("com.google.android.apps.healthdata")
            IntegrationId.FITNESS_OPENGYM -> listOf("com.opengym", "io.opengym")
            IntegrationId.CALENDAR,
            IntegrationId.FINANCE_ALERTS -> return true
        }
        return candidates.any { pkg -> isPackagePresent(pm, pkg) }
    }

    private fun isPackagePresent(pm: PackageManager, packageName: String): Boolean = runCatching {
        pm.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    fun openInstallLink(context: Context, spokeId: IntegrationId): Boolean {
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
        val pkg = when (spokeId) {
            IntegrationId.CURBOX -> "neth.iecal.curbox"
            IntegrationId.ANKI -> "com.ichi2.anki"
            IntegrationId.TASKS -> "org.tasks"
            IntegrationId.HEALTH_CONNECT -> "com.google.android.apps.healthdata"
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
