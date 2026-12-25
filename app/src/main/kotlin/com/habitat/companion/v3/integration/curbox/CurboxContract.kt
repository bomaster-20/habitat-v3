package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.curbox.CurboxLockContract

/**
 * Exact public constants from docs/reference/curbox/CURBOX_API.md (AIDL v7).
 * Immutable lock boundary (ADR-0003): Habitat ONLY allows read queries/lists,
 * `ICurboxListener` notifications, and `START_FOCUS` via an explicit allowlist guard.
 */
object CurboxContract {
    const val MIN_API_VERSION = 1
    const val LISTENER_API_VERSION = 6
    const val DETAILS_API_VERSION = 7
    const val TARGET_API_VERSION = 7

    const val ACTION_BIND = "neth.iecal.curbox.api.BIND"
    const val ACTION_REQUEST_PERMISSION = "neth.iecal.curbox.api.REQUEST_PERMISSION"
    const val ACTION_CHECK_UNLOCK_CONDITION = "neth.iecal.curbox.api.CHECK_UNLOCK_CONDITION"

    const val PACKAGE_RELEASE = "neth.iecal.curbox"
    const val PACKAGE_DEBUG = "neth.iecal.curbox.debug"

    // Permitted read queries (query() returns JSON object with ALL string values)
    const val QUERY_FOCUS_ACTIVE = "FOCUS_ACTIVE"
    const val QUERY_SCREENTIME_TODAY = "SCREENTIME_TODAY"
    const val QUERY_REELS_TODAY = "REELS_TODAY"

    // Permitted read lists (list() returns typed JSON array, or object for STATUS)
    const val LIST_FOCUS_GROUPS = "FOCUS_GROUPS"
    const val LIST_FOCUS_GROUP_DETAILS = "FOCUS_GROUP_DETAILS"
    const val LIST_APP_BLOCKER_GROUPS = "APP_BLOCKER_GROUPS"
    const val LIST_KEYWORD_GROUPS = "KEYWORD_GROUPS"
    const val LIST_GRAYSCALE_GROUPS = "GRAYSCALE_GROUPS"
    const val LIST_STATUS = "STATUS"

    // ICurboxListener.onChanged(what) values
    const val EVENT_FOCUS = "FOCUS"
    const val EVENT_FOCUS_GROUPS = "FOCUS_GROUPS"

    // Permitted mutating command: strictly starting a user-confirmed focus session
    const val CMD_START_FOCUS = CurboxLockContract.PERMITTED_COMMAND_START_FOCUS
    const val ARG_TARGET = "target"
    const val ARG_ENABLE = "enable"
    const val ARG_MINUTES = "minutes"
    const val ARG_ENDS_AT = "ends_at"

    // Exact execute() status strings
    const val RESULT_OK = "OK"
    const val RESULT_DENIED = "DENIED"
    const val RESULT_UNKNOWN_COMMAND = "UNKNOWN_COMMAND"
    const val RESULT_FAILED = "FAILED"

    val PERMITTED_COMMANDS: Set<String> = setOf(CMD_START_FOCUS)

    fun isPermittedCommand(command: String): Boolean = command in PERMITTED_COMMANDS

    fun requirePermittedCommand(command: String): String {
        if (!isPermittedCommand(command)) {
            throw SecurityException(
                "Blocked forbidden Curbox IPC command '$command' (ADR-0003 immutable lock contract)."
            )
        }
        return command
    }
}
