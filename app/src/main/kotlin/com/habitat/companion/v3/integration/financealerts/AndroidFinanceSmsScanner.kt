package com.habitat.companion.v3.integration.financealerts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.data.db.HabitatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * Optional foreground-only READ_SMS inbox scanner (ADR-0005).
 * NO RECEIVE_SMS BroadcastReceiver exists anywhere in this app.
 * Raw SMS bodies are parsed transiently in memory and never persisted.
 */
class AndroidFinanceSmsScanner(
    private val context: Context
) {
    private companion object {
        const val LOOKBACK_MS = 14L * 86_400_000L
        const val MAX_MESSAGES = 200
    }

    suspend fun scanRecentInbox(
        repository: HabitatRepository,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FinanceSmsScanResult = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext FinanceSmsScanResult.PermissionDenied

        val sinceMs = nowEpochMs - LOOKBACK_MS
        var scanned = 0
        var parsed = 0
        var inserted = 0
        var duplicates = 0

        try {
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(sinceMs.toString()),
                "${Telephony.Sms.DATE} DESC"
            ) ?: return@withContext FinanceSmsScanResult.Success(0, 0, 0, 0)

            cursor.use { cur ->
                val addrIdx = cur.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cur.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cur.getColumnIndex(Telephony.Sms.DATE)
                while (cur.moveToNext() && scanned < MAX_MESSAGES) {
                    scanned++
                    val sender = if (addrIdx >= 0) cur.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cur.getString(bodyIdx).orEmpty() else ""
                    val dateMs = if (dateIdx >= 0) cur.getLong(dateIdx) else nowEpochMs
                    val tx = FinanceAlertIngestion.parseInMemory(sender, body, dateMs) ?: continue
                    parsed++
                    if (repository.saveTransactionIfUnique(tx)) {
                        inserted++
                    } else {
                        duplicates++
                    }
                }
            }

            FinanceSmsScanResult.Success(
                scannedCount = scanned,
                parsedCount = parsed,
                insertedCount = inserted,
                duplicatesSkipped = duplicates
            )
        } catch (_: SecurityException) {
            FinanceSmsScanResult.PermissionDenied
        } catch (ex: Exception) {
            FinanceSmsScanResult.Error(ex.message ?: "Unable to scan SMS inbox")
        }
    }
}
