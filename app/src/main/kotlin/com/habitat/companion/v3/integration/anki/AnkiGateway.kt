package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.domain.integration.AnkiSnapshot

sealed interface AnkiSyncResult {
    data class Success(val snapshot: AnkiSnapshot) : AnkiSyncResult
    data object NotInstalled : AnkiSyncResult
    data object PermissionDenied : AnkiSyncResult
    data object ApiDisabledOrUninitialized : AnkiSyncResult
    data class Error(val message: String) : AnkiSyncResult
}

/**
 * Strictly READ-ONLY AnkiDroid gateway (ADR-0003).
 */
interface AnkiGateway {
    suspend fun pullReadOnlySnapshot(): AnkiSyncResult
}
