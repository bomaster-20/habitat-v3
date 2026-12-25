package com.habitat.companion.v3.integration.fitness

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-permission SAF JSON/CSV importer for openGym backups (AGPL-3.0, Wave 8).
 * Supports both single-document `OPEN_DOCUMENT` URIs and `OPEN_DOCUMENT_TREE` backup folders
 * (picking the newest `opengym-backup-*.json` or `.json`/`.csv` file inside).
 * Enforces [FitnessContractConstants.MAX_IMPORT_BYTES] before decoding into memory.
 */
class AndroidFitnessGateway(
    private val context: Context,
    private val eventBus: HabitatEventBus? = null
) : FitnessGateway {

    private val activatedEmitted = AtomicBoolean(false)

    override suspend fun importFromDocumentUri(
        uri: Uri,
        importedAtEpochMs: Long
    ): FitnessImportResult {
        val payload = readRawExportFromUri(uri, takePersistablePermission = true).getOrElse { err ->
            return FitnessImportResult.Error(err.message ?: "Unable to read openGym file")
        }
        return OpenGymBackupParser.parseWorkouts(payload.rawText, importedAtEpochMs).fold(
            onSuccess = { sessions ->
                emitActivatedOnce(importedAtEpochMs)
                FitnessImportResult.Success(sessions)
            },
            onFailure = { err -> FitnessImportResult.Error(err.message ?: "Invalid openGym backup") }
        )
    }

    override suspend fun readRawExportFromUri(
        uri: Uri,
        takePersistablePermission: Boolean
    ): Result<SafExportPayload> = withContext(Dispatchers.IO) {
        if (takePersistablePermission) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        val targetUri = if (isTreeUri(uri)) {
            findLatestBackupInTree(uri)
                ?: return@withContext Result.failure(IllegalStateException("No openGym JSON/CSV backup found in selected folder"))
        } else {
            uri
        }

        val fileName = resolveDisplayName(targetUri)
        val raw = runCatching {
            context.contentResolver.openInputStream(targetUri)?.use { stream ->
                readBoundedUtf8(stream, FitnessContractConstants.MAX_IMPORT_BYTES)
            } ?: error("Unable to open selected openGym file")
        }.getOrElse { err ->
            return@withContext Result.failure(err)
        }

        emitActivatedOnce(System.currentTimeMillis())
        Result.success(
            SafExportPayload(
                rawText = raw,
                fileName = fileName,
                uriString = uri.toString()
            )
        )
    }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8_192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                error("Selected openGym export exceeds 5 MB safety limit")
            }
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun isTreeUri(uri: Uri): Boolean =
        runCatching { DocumentsContract.isTreeUri(uri) }.getOrDefault(false)

    private fun findLatestBackupInTree(treeUri: Uri): Uri? = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        var bestUri: Uri? = null
        var bestModified = Long.MIN_VALUE
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                val id = if (idCol >= 0) cursor.getString(idCol) else continue
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val lower = name.lowercase()
                if (!lower.endsWith(".json") && !lower.endsWith(".csv")) continue
                val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                val candidateUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                if (mod >= bestModified) {
                    bestModified = mod
                    bestUri = candidateUri
                }
            }
        }
        bestUri
    }.getOrNull()

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()

    private fun emitActivatedOnce(nowEpochMs: Long) {
        if (activatedEmitted.compareAndSet(false, true)) {
            eventBus?.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.OPEN_GYM.name,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.OPEN_GYM
                )
            )
        }
    }
}
