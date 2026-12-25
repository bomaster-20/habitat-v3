package com.habitat.companion.v3.integration.fitness

import android.content.Context
import android.net.Uri
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-permission SAF JSON importer for openGym backups (AGPL-3.0).
 * Uses Android's OpenDocument picker URI — zero storage permissions declared.
 */
class AndroidFitnessGateway(
    private val context: Context
) : FitnessGateway {

    override suspend fun importFromDocumentUri(
        uri: Uri,
        importedAtEpochMs: Long
    ): FitnessImportResult = withContext(Dispatchers.IO) {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to open selected openGym JSON file")
        }.getOrElse { err ->
            return@withContext FitnessImportResult.Error(err.message ?: "Unable to read openGym file")
        }

        OpenGymBackupParser.parseWorkouts(raw, importedAtEpochMs).fold(
            onSuccess = { FitnessImportResult.Success(it) },
            onFailure = { err -> FitnessImportResult.Error(err.message ?: "Invalid openGym JSON backup") }
        )
    }
}
