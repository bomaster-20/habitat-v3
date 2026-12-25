package com.habitat.companion.v3.core.domain.curbox

import kotlinx.serialization.Serializable

/**
 * Pure Kotlin domain models for Curbox AIDL v7 integration, immutable lock contract,
 * baseline persistence, and honest tamper detection.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
data class CurboxInstallCandidate(
    val packageName: String,
    val label: String,
    val apiVersion: Int = 0,
    val isGranted: Boolean = false,
    val isSelected: Boolean = false
)

enum class CurboxConnectionStatus {
    NOT_INSTALLED,
    APPROVAL_REQUIRED,
    CONNECTED,
    OUTDATED_API,
    ERROR
}

@Serializable
data class CurboxFocusGroupSnapshot(
    val id: String,
    val name: String,
    val blockMode: String = "BLOCK_SELECTED",
    val exitable: Boolean = true,
    val autoTurnOnDnd: Boolean = false,
    val packagesCount: Int = 0,
    val websitesCount: Int = 0,
    val packages: List<String> = emptyList(),
    val websites: List<String> = emptyList(),
    val detailsAvailable: Boolean = false,
    val configHash: String = ""
)

@Serializable
enum class CurboxStandaloneGroupKind {
    APP_BLOCKER,
    KEYWORD,
    GRAYSCALE
}

@Serializable
data class CurboxStandaloneGroupSnapshot(
    val kind: CurboxStandaloneGroupKind,
    val id: String,
    val name: String,
    val isActive: Boolean,
    val itemCount: Int,
    val excludeSelectedApps: Boolean = false
)

@Serializable
data class CurboxStatusSummary(
    val focusActive: Boolean = false,
    val focusGroup: String = "",
    val focusRemainingMinutes: Int = 0,
    val focusGroupId: String = "",
    val focusEndsAtEpochMs: Long = 0L,
    val focusPhase: String = "",
    val keywordBlocker: Boolean = false,
    val reelBlocker: Boolean = false,
    val reelCounter: Boolean = false,
    val uiHider: Boolean = false
)

data class CurboxSnapshot(
    val packageName: String,
    val apiVersion: Int,
    val isGranted: Boolean,
    val capturedAtEpochMs: Long,
    val focusGroupActive: Boolean = false,
    val activeFocusGroupId: String = "",
    val activeFocusGroupName: String = "",
    val focusRemainingMinutes: Int = 0,
    val focusEndsAtEpochMs: Long = 0L,
    val focusPhase: String = "",
    val focusGroups: List<CurboxFocusGroupSnapshot> = emptyList(),
    val standaloneGroups: List<CurboxStandaloneGroupSnapshot> = emptyList(),
    val statusSummary: CurboxStatusSummary? = null,
    val screenTimeMinutesToday: Int? = null,
    val reelsToday: Int? = null
)

@Serializable
enum class CurboxTamperChangeKind {
    FOCUS_PACKAGE_REMOVED,
    FOCUS_PACKAGE_ADDED,
    FOCUS_WEBSITE_REMOVED,
    FOCUS_WEBSITE_ADDED,
    FOCUS_BLOCK_MODE_CHANGED,
    FOCUS_EXITABLE_CHANGED,
    FOCUS_GROUP_DELETED,
    STANDALONE_COUNT_DROPPED,
    STANDALONE_GROUP_DEACTIVATED,
    STANDALONE_GROUP_DELETED,
    ACTIVE_FOCUS_ENDED_EARLY_SUSPECT
}

@Serializable
data class CurboxTamperEvent(
    val id: String,
    val groupId: String,
    val groupName: String,
    val changeKind: CurboxTamperChangeKind,
    val exactDiffAvailable: Boolean,
    val detailSummary: String,
    val removedItems: List<String> = emptyList(),
    val addedItems: List<String> = emptyList(),
    val previousCount: Int? = null,
    val currentCount: Int? = null,
    val detectedAtEpochMs: Long,
    val isSyntheticDev: Boolean = false
)

@Serializable
data class CurboxBaseline(
    val packageName: String,
    val capturedAtEpochMs: Long,
    val focusGroups: List<CurboxFocusGroupSnapshot> = emptyList(),
    val standaloneGroups: List<CurboxStandaloneGroupSnapshot> = emptyList(),
    val activeFocusGroupId: String = "",
    val activeFocusEndsAtEpochMs: Long = 0L,
    val activeFocusWasActive: Boolean = false
)

data class CurboxLockStartRequest(
    val groupId: String,
    val minutes: Int,
    val endsAtEpochMs: Long? = null
)

@Serializable
data class CurboxPendingAlert(
    val id: String,
    val tamperEvent: CurboxTamperEvent,
    val calloutText: String,
    val calloutQuoteId: String,
    val deliveredAsNotification: Boolean,
    val createdAtEpochMs: Long,
    val dismissed: Boolean = false,
    val isSyntheticDev: Boolean = false
)

data class CurboxTamperCheckResult(
    val baselineInitialized: Boolean,
    val packageSwitched: Boolean,
    val events: List<CurboxTamperEvent>,
    val alertsCreated: List<CurboxPendingAlert>,
    val updatedBaseline: CurboxBaseline?
)

sealed interface CurboxBaselineResetResult {
    data class Reset(val baseline: CurboxBaseline) : CurboxBaselineResetResult
    data class Rejected(val reason: String) : CurboxBaselineResetResult
}

/**
 * Pure Kotlin summary of Habitat's immutable lock boundary (ADR-0003).
 * Habitat may observe Curbox state and start user-confirmed Focus sessions only.
 */
data object CurboxLockContract {
    const val PERMITTED_COMMAND_START_FOCUS: String = "START_FOCUS"
    val FORBIDDEN_COMMAND_NAMES: Set<String> = setOf(
        "SAVE_FOCUS_GROUP",
        "DELETE_FOCUS_GROUP",
        "STOP_FOCUS",
        "SET_APP_BLOCKER_GROUP",
        "SET_KEYWORD_BLOCKER",
        "SET_KEYWORD_GROUP",
        "SET_REEL_BLOCKER",
        "SET_UI_HIDER",
        "SET_GRAYSCALE_GROUP",
        "SET_REEL_COUNTER",
        "SET_DND",
        "REGISTER_UNLOCK_CONDITION",
        "REMOVE_UNLOCK_CONDITION",
        "HOST_COMPANION"
    )

    fun isPermittedCommand(command: String): Boolean = command == PERMITTED_COMMAND_START_FOCUS
}
