package com.habitat.companion.v3.integration.fitness

import android.net.Uri
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary

sealed interface FitnessImportResult {
    data class Success(val sessions: List<WorkoutSessionSummary>) : FitnessImportResult
    data class Error(val message: String) : FitnessImportResult
}

data class SafExportPayload(
    val rawText: String,
    val fileName: String?,
    val uriString: String
)

/**
 * Zero-permission SAF import contract for openGym JSON/CSV backups.
 * Preserves [importFromDocumentUri] compatibility for existing Wave 1A callers.
 */
interface FitnessGateway {
    suspend fun importFromDocumentUri(uri: Uri, importedAtEpochMs: Long): FitnessImportResult

    suspend fun readRawExportFromUri(uri: Uri, takePersistablePermission: Boolean = true): Result<SafExportPayload> =
        Result.failure(UnsupportedOperationException("readRawExportFromUri not implemented"))
}
