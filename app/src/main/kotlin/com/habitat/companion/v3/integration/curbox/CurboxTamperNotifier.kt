package com.habitat.companion.v3.integration.curbox

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.MainActivity
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperEvent
import com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig
import com.habitat.companion.v3.core.domain.friction.WarningDisplayStyle

/**
 * Posts high-priority system tamper alerts when `POST_NOTIFICATIONS` is granted (Android 13+).
 * Gracefully returns `false` when denied so [CurboxTamperWatcher] queues the alert in-app.
 */
open class CurboxTamperNotifier(
    private val context: Context
) {
    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannelCreated() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = CHANNEL_DESCRIPTION
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * Attempts to post a system notification for [event].
     * Returns `true` if posted, `false` if permission is denied or suppressed by display config.
     */
    open fun notifyTamper(
        event: CurboxTamperEvent,
        calloutText: String,
        displayConfig: WarningDisplayConfig
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannelCreated()

        val title = if (event.exactDiffAvailable) {
            "Curbox lock rule changed: ${event.groupName}"
        } else {
            "Curbox blocker count changed: ${event.groupName}"
        }
        val body = buildString {
            append(calloutText.trim())
            if (event.detailSummary.isNotBlank()) {
                append("\n")
                append(event.detailSummary.trim())
            }
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TAMPER_EVENT_ID, event.id)
            putExtra(EXTRA_TAMPER_GROUP_ID, event.groupId)
            putExtra(EXTRA_WARNING_PLACEMENT, displayConfig.placement.name)
            putExtra(EXTRA_WARNING_STYLE, displayConfig.style.name)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            event.id.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = when (displayConfig.style) {
            WarningDisplayStyle.SYSTEM_NOTIFICATION,
            WarningDisplayStyle.FULL_MODAL -> NotificationCompat.PRIORITY_HIGH
            WarningDisplayStyle.BANNER -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(calloutText.trim())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val notifier = NotificationManagerCompat.from(context)
        if (!notifier.areNotificationsEnabled()) return false

        return try {
            notifier.notify(event.id.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        const val CHANNEL_ID = "curbox_tamper_alerts"
        const val CHANNEL_NAME = "Curbox Tamper Alerts"
        const val CHANNEL_DESCRIPTION = "Alerts when a Curbox focus group or standalone blocker rule is weakened."
        const val EXTRA_TAMPER_EVENT_ID = "habitat_curbox_tamper_event_id"
        const val EXTRA_TAMPER_GROUP_ID = "habitat_curbox_tamper_group_id"
        const val EXTRA_WARNING_PLACEMENT = "habitat_curbox_warning_placement"
        const val EXTRA_WARNING_STYLE = "habitat_curbox_warning_style"
    }
}
