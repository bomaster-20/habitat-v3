package com.habitat.companion.v3.integration.fitness

import com.habitat.companion.v3.core.domain.fitness.OpenGymChannel
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutParser

/**
 * Pure-JVM safe openGym SAF & distribution parity constants.
 *
 * Verified upstream facts (`docs/reference/opengym/docs/MOBILE.md`):
 * - Upstream bundle ID documented for iOS is `ch.opengym.app`; Android GitHub APK and Play Store
 *   build share the same signing key (`https://github.com/DuarteSantos8/openGym/releases/latest`,
 *   `https://opengym.ch`).
 * - Legacy Habitat candidates `com.opengym` and `io.opengym` remain in discovery order so older
 *   test builds or forks remain discoverable WITHOUT `QUERY_ALL_PACKAGES`.
 * - ZERO storage permissions required (SAF `OPEN_DOCUMENT` / `OPEN_DOCUMENT_TREE`).
 */
object FitnessContractConstants {
    const val VERIFIED_UPSTREAM_APP_ID = "ch.opengym.app"
    const val GITHUB_RELEASES_URL = "https://github.com/DuarteSantos8/openGym/releases/latest"
    const val OFFICIAL_WEB_URL = "https://opengym.ch"

    val CANDIDATE_PACKAGE_IDS: List<String> = listOf(
        VERIFIED_UPSTREAM_APP_ID,
        "com.opengym",
        "io.opengym"
    )

    val SUPPORTED_IMPORT_MIME_TYPES: Array<String> = arrayOf(
        "application/json",
        "text/csv",
        "text/comma-separated-values",
        "text/plain",
        "application/octet-stream"
    )

    const val MAX_IMPORT_BYTES: Int = OpenGymWorkoutParser.MAX_IMPORT_BYTES
    const val MAX_IMPORTED_FILE_HASHES: Int = 100
    const val MAX_EMITTED_PR_KEYS: Int = 300

    fun installUrlForChannel(channel: OpenGymChannel): String = when (channel) {
        OpenGymChannel.PLAY_STORE -> OFFICIAL_WEB_URL
        OpenGymChannel.GITHUB_FOSS,
        OpenGymChannel.UNKNOWN -> GITHUB_RELEASES_URL
    }
}
