package com.habitat.companion.v3.integration.curbox

/**
 * Exact public constants from docs/reference/curbox/CURBOX_API.md (AIDL v7).
 * Immutable lock boundary (ADR-0003): intentionally omits STOP_FOCUS and blocker-disable commands.
 */
object CurboxContract {
    const val MIN_API_VERSION = 1
    const val TARGET_API_VERSION = 7

    const val ACTION_BIND = "neth.iecal.curbox.api.BIND"
    const val ACTION_REQUEST_PERMISSION = "neth.iecal.curbox.api.REQUEST_PERMISSION"

    const val PACKAGE_RELEASE = "neth.iecal.curbox"
    const val PACKAGE_DEBUG = "neth.iecal.curbox.debug"

    // Allowed read queries & lists
    const val QUERY_FOCUS_ACTIVE = "FOCUS_ACTIVE"
    const val QUERY_SCREENTIME_TODAY = "SCREENTIME_TODAY"
    const val LIST_FOCUS_GROUPS = "FOCUS_GROUPS"

    // Allowed mutating command: strictly starting a user-confirmed focus session
    const val CMD_START_FOCUS = "START_FOCUS"
    const val ARG_TARGET = "target"
    const val ARG_MINUTES = "minutes"

    // Exact execute() status strings
    const val RESULT_OK = "OK"
    const val RESULT_DENIED = "DENIED"
    const val RESULT_UNKNOWN_COMMAND = "UNKNOWN_COMMAND"
    const val RESULT_FAILED = "FAILED"
}
