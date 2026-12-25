package com.habitat.companion.v3.integration.fitness

import android.net.Uri
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary

sealed interface FitnessImportResult {
    data class Success(val sessions: List<WorkoutSessionSummary>) : FitnessImportResult
    data class Error(val message: String) : FitnessImportResult
}

interface FitnessGateway {
    suspend fun importFromDocumentUri(uri: Uri, importedAtEpochMs: Long): FitnessImportResult
}
