package com.habitat.companion.v3.integration.financealerts

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.RoomHabitatRepository
import com.habitat.companion.v3.core.data.preferences.DataStoreAppPreferencesRepository
import com.habitat.companion.v3.core.domain.model.IntegrationId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Opt-in on-device Egypt finance notification listener (ADR-0005).
 *
 * Strict privacy guarantees:
 * - Immediately early-returns if FINANCE_ALERTS spoke is OFF.
 * - Never stores or logs raw notification text; discards OTPs/declines/promos in memory.
 * - Persists ONLY parsed ParsedTransaction rows + SHA-256 dedupHash via 10-min sliding-window dedup.
 */
class FinanceAlertNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val pkg = statusBarNotification.packageName ?: return
        if (pkg == packageName) return

        val extras = statusBarNotification.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (text.isBlank()) return
        val postedAt = statusBarNotification.postTime

        scope.launch {
            val prefs = DataStoreAppPreferencesRepository(applicationContext)
            val enabled = prefs.enabledSpokes.first()
            if (IntegrationId.FINANCE_ALERTS !in enabled) return@launch

            val parsed = FinanceAlertIngestion.parseInMemory(
                sender = if (title.isNotBlank()) "$title $pkg" else pkg,
                body = text,
                timestampEpochMs = postedAt
            ) ?: return@launch

            val db = HabitatDatabase.getInstance(applicationContext)
            val repo = RoomHabitatRepository(db, prefs)
            repo.saveTransactionIfUnique(parsed)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
