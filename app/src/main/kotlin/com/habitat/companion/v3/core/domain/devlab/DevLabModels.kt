package com.habitat.companion.v3.core.domain.devlab

/**
 * Pure-Kotlin result models for headless Dev Lab trigger hooks (UI built in Wave 12C).
 */
sealed interface DevLabActionResult {
    data class Success(
        val summary: String,
        val details: Map<String, String> = emptyMap()
    ) : DevLabActionResult

    data class Disabled(
        val message: String = "Dev Lab is disabled. Enable it first to run synthetic triggers."
    ) : DevLabActionResult

    data class Failed(
        val reason: String
    ) : DevLabActionResult
}
