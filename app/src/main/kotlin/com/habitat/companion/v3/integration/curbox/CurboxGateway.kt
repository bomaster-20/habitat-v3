package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.curbox.CurboxInstallCandidate
import com.habitat.companion.v3.core.domain.curbox.CurboxLockStartRequest
import com.habitat.companion.v3.core.domain.curbox.CurboxSnapshot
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
 * Intentionally exposes ONLY discovery, read-only status/snapshot reads, listener registration,
 * and starting a user-confirmed focus session.
 * ZERO stop, pause, skip, cancel, disable, unlock, or bypass methods are permitted.
 */
interface CurboxGateway {
    fun discoverInstallations(): List<CurboxInstallation>
    suspend fun fetchStatus(packageName: String): CurboxSyncResult
    suspend fun startFocusSession(packageName: String, groupId: String, minutes: Int): CurboxStartResult

    fun discoverCandidates(selectedPackageName: String? = null): List<CurboxInstallCandidate> =
        discoverInstallations().map { install ->
            CurboxInstallCandidate(
                packageName = install.packageName,
                label = install.label,
                isSelected = install.packageName == selectedPackageName
            )
        }

    suspend fun captureFullSnapshot(packageName: String, nowEpochMs: Long = 0L): CurboxSnapshot? = null

    suspend fun startFocus(packageName: String, request: CurboxLockStartRequest): CurboxStartResult =
        startFocusSession(packageName, request.groupId, request.minutes)

    fun attachListener(packageName: String, onChanged: (String) -> Unit): Boolean = false

    fun detachListener() = Unit
}
