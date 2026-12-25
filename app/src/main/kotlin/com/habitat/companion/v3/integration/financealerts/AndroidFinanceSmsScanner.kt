package com.habitat.companion.v3.integration.financealerts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.domain.finance.FinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetAndDedupEngine
import com.habitat.companion.v3.core.domain.finance.FinanceParseOutcome
import com.habitat.companion.v3.core.domain.finance.FinancePermissionState
import com.habitat.companion.v3.core.domain.finance.FinanceSourceChannel
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

sealed interface FinanceSmsScanResult {
    data object PermissionDenied : FinanceSmsScanResult
    data class Success(
        val scannedCount: Int,
        val parsedCount: Int,
        val insertedCount: Int,
        val duplicatesSkipped: Int
    ) : FinanceSmsScanResult
    data class Error(val message: String) : FinanceSmsScanResult
}

/**
 * Optional foreground-only `READ_SMS` inbox scanner & [FinanceAlertsGateway] (ADR-0005).
 *
 * Strict privacy guarantees:
 * - Zero `RECEIVE_SMS` receiver anywhere in the app.
 * - Raw SMS bodies and sender phone numbers are parsed transiently in memory and discarded immediately.
 * - Never logs raw SMS content, IBANs, OTP codes, or card digits.
 */
class AndroidFinanceSmsScanner(
    private val context: Context
) : FinanceAlertsGateway {

    override fun isNotificationListenerGranted(): Boolean =
        FinanceAlertNotificationListenerService.isNotificationListenerGranted(context)

    override fun isReadSmsGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED

    override fun resolvePermissionState(
        notificationListenerEnabledByUser: Boolean,
        smsScanEnabledByUser: Boolean
    ): FinancePermissionState {
        val listenerActive = notificationListenerEnabledByUser && isNotificationListenerGranted()
        val smsGranted = isReadSmsGranted()
        val smsActive = smsScanEnabledByUser && smsGranted
        return when {
            listenerActive && smsActive -> FinancePermissionState.DUAL_ACTIVE
            listenerActive -> FinancePermissionState.NOTIFICATION_LISTENER_ACTIVE
            smsActive -> FinancePermissionState.SMS_ACTIVE
            smsGranted && !smsScanEnabledByUser -> FinancePermissionState.SMS_GRANTED_OPTED_OUT
            else -> FinancePermissionState.ALL_OFF
        }
    }

    override suspend fun scanSmsInboxSince(
        sinceEpochMs: Long,
        zoneId: ZoneId,
        maxMessages: Int
    ): FinanceRawSmsScanBatch = withContext(Dispatchers.IO) {
        if (!isReadSmsGranted()) return@withContext FinanceRawSmsScanBatch.PermissionDenied

        val boundedMax = maxMessages.coerceIn(1, 500)
        var scanned = 0
        var skipped = 0
        val parsedList = mutableListOf<ParsedFinanceTransaction>()

        try {
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(sinceEpochMs.toString()),
                "${Telephony.Sms.DATE} DESC"
            ) ?: return@withContext FinanceRawSmsScanBatch.Success(0, 0, emptyList())

            cursor.use { cur ->
                val addrIdx = cur.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cur.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cur.getColumnIndex(Telephony.Sms.DATE)
                while (cur.moveToNext() && scanned < boundedMax) {
                    scanned++
                    val sender = if (addrIdx >= 0) cur.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cur.getString(bodyIdx).orEmpty() else ""
                    val dateMs = if (dateIdx >= 0) cur.getLong(dateIdx) else sinceEpochMs
                    // Parsed strictly in memory; raw sender/body references leave scope immediately.
                    when (
                        val outcome = FinanceAlertParser.parse(
                            senderOrPackage = sender,
                            rawText = body,
                            sourceChannel = FinanceSourceChannel.SMS,
                            occurredAtEpochMs = dateMs,
                            zoneId = zoneId
                        )
                    ) {
                        is FinanceParseOutcome.Parsed -> parsedList += outcome.transaction
                        is FinanceParseOutcome.Skipped -> skipped++
                    }
                }
            }

            FinanceRawSmsScanBatch.Success(
                scannedCount = scanned,
                skippedCount = skipped,
                transactions = parsedList
            )
        } catch (_: SecurityException) {
            FinanceRawSmsScanBatch.PermissionDenied
        } catch (ex: Exception) {
            FinanceRawSmsScanBatch.Error(ex.javaClass.simpleName)
        }
    }

    /**
     * Backward-compatible Wave 1A Room ledger scan helper.
     */
    suspend fun scanRecentInbox(
        repository: HabitatRepository,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FinanceSmsScanResult {
        val sinceMs = nowEpochMs - FinanceAlertsGateway.DEFAULT_INITIAL_LOOKBACK_MS
        return when (val batch = scanSmsInboxSince(sinceEpochMs = sinceMs, zoneId = zoneId)) {
            FinanceRawSmsScanBatch.PermissionDenied -> FinanceSmsScanResult.PermissionDenied
            is FinanceRawSmsScanBatch.Error -> FinanceSmsScanResult.Error(batch.message)
            is FinanceRawSmsScanBatch.Success -> {
                var inserted = 0
                var duplicates = 0
                for (tx in batch.transactions) {
                    val legacy = FinanceBudgetAndDedupEngine.toLegacyParsedTransaction(tx)
                    if (repository.saveTransactionIfUnique(legacy)) {
                        inserted++
                    } else {
                        duplicates++
                    }
                }
                FinanceSmsScanResult.Success(
                    scannedCount = batch.scannedCount,
                    parsedCount = batch.transactions.size,
                    insertedCount = inserted,
                    duplicatesSkipped = duplicates
                )
            }
        }
    }
}
