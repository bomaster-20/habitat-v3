package com.habitat.companion.v3.integration.financealerts

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.habitat.companion.v3.app.HabitatAppContainer
import com.habitat.companion.v3.core.domain.finance.FinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.FinanceParseOutcome
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.model.IntegrationId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Opt-in on-device Egypt finance notification listener (ADR-0005).
 *
 * Manifest declares `android:exported="true"` with
 * `android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"` so only
 * the Android OS can bind on Android 12+.
 *
 * Strict privacy guarantees:
 * - Immediately early-returns if `FINANCE_ALERTS` spoke or `notificationListenerEnabled` is OFF.
 * - Parses notification extras strictly in memory and discards them immediately.
 * - Never logs or persists raw notification text, sender phone numbers, IBANs, OTP codes, or card digits.
 */
class FinanceAlertNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val pkg = statusBarNotification.packageName ?: return
        if (pkg == packageName) return

        val extras = statusBarNotification.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val bodyText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val combinedBody = when {
            bigText.isNotBlank() && bodyText.isNotBlank() && !bigText.contains(bodyText) -> "$bigText $bodyText"
            bigText.isNotBlank() -> bigText
            else -> bodyText
        }
        if (combinedBody.isBlank()) return
        val postedAt = statusBarNotification.postTime
        val appCtx = applicationContext

        scope.launch {
            runCatching {
                val container = HabitatAppContainer.getInstance(appCtx)
                val enabledSpokes = container.preferencesRepository.enabledSpokes.first()
                if (IntegrationId.FINANCE_ALERTS !in enabledSpokes) return@launch

                val coordinator = container.financeAlertsSyncCoordinator
                if (!coordinator.isNotificationListenerEnabledByUser()) return@launch

                val parsedOutcome = FinanceAlertParser.parse(
                    senderOrPackage = if (title.isNotBlank()) "$title $pkg" else pkg,
                    rawText = combinedBody,
                    sourceChannel = FinanceSourceChannel.NOTIFICATION,
                    occurredAtEpochMs = postedAt,
                    zoneId = ZoneId.systemDefault()
                )
                if (parsedOutcome is FinanceParseOutcome.Parsed) {
                    coordinator.ingestTransaction(
                        tx = parsedOutcome.transaction,
                        nowEpochMs = postedAt,
                        zoneId = ZoneId.systemDefault()
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun isNotificationListenerGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
    }
}
