package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.integration.CurboxFocusGroup
import com.habitat.companion.v3.core.domain.integration.CurboxFocusSnapshot

data class CurboxInstallation(
    val packageName: String,
    val label: String
)

sealed interface CurboxSyncResult {
    data class Connected(
        val packageName: String,
        val apiVersion: Int,
        val isGranted: Boolean,
        val focus: CurboxFocusSnapshot?,
        val groups: List<CurboxFocusGroup>
    ) : CurboxSyncResult

    data class NotInstalled(val reason: String = "Curbox is not installed") : CurboxSyncResult
    data class ApprovalRequired(val packageName: String, val apiVersion: Int) : CurboxSyncResult
    data class Error(val message: String) : CurboxSyncResult
}

sealed interface CurboxStartResult {
    data class Started(val groupId: String, val minutes: Int) : CurboxStartResult
    data class Denied(val reason: String) : CurboxStartResult
    data class Failed(val reason: String) : CurboxStartResult
}

/**
 * Immutable Curbox goal-lock gateway (ADR-0003).
 * Intentionally exposes ONLY discovery, read-only status checks, and starting a user-confirmed focus session.
 * ZERO stop, pause, skip, cancel, disable, or bypass methods are permitted.
 */
interface CurboxGateway {
    fun discoverInstallations(): List<CurboxInstallation>
    suspend fun fetchStatus(packageName: String): CurboxSyncResult
    suspend fun startFocusSession(packageName: String, groupId: String, minutes: Int): CurboxStartResult
}
