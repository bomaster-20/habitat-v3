package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.domain.anki.AnkiPermissionState
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.integration.AnkiSnapshot

sealed interface AnkiSyncResult {
    data class Success(val snapshot: AnkiSnapshot) : AnkiSyncResult
    data object NotInstalled : AnkiSyncResult
    data object PermissionDenied : AnkiSyncResult
    data object ApiDisabledOrUninitialized : AnkiSyncResult
    data class Error(val message: String) : AnkiSyncResult
}

data class AnkiDeckReadResult(
    val permissionState: AnkiPermissionState,
    val rows: List<AnkiRawDeckRow> = emptyList(),
    val totalCumulativeReps: Long = 0L
)

/**
 * Strictly read-only AnkiDroid gateway (ADR-0003). Replaces dormant `AnkiPort.kt`.
 * Exposes ZERO mutating operations against AnkiDroid's ContentProvider.
 */
interface AnkiGateway {
    suspend fun pullReadOnlySnapshot(): AnkiSyncResult

    suspend fun resolvePermissionState(): AnkiPermissionState =
        AnkiPermissionState.NOT_INSTALLED

    suspend fun readDeckRows(
        localDateIso: String,
        nowEpochMs: Long
    ): AnkiDeckReadResult = AnkiDeckReadResult(permissionState = resolvePermissionState())
}
