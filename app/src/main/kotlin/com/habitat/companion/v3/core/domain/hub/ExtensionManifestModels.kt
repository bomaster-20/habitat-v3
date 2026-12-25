package com.habitat.companion.v3.core.domain.hub

import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Pure Kotlin declarative Tier-2 Extension Manifest models (ADR-0003).
 *
 * Strictly declarative metadata, parser-rule, and UI-preset stubs ONLY.
 * ZERO dynamic DEX, classloading, reflection, JS/script eval, or network fetching.
 * ZERO android.* imports.
 */
@Serializable
enum class ExtensionKind {
    METADATA,
    PARSER_RULES,
    UI_PRESET_STUB
}

@Serializable
data class DeclarativeRuleDto(
    val id: String,
    val label: String,
    val patternHint: String
)

@Serializable
data class ExtensionPayloadDto(
    val rules: List<DeclarativeRuleDto> = emptyList(),
    val presetHints: Map<String, String> = emptyMap()
)

@Serializable
data class ExtensionManifestDto(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val kind: ExtensionKind,
    val description: String,
    val expectedSha256: String,
    val payload: ExtensionPayloadDto = ExtensionPayloadDto()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed interface ExtensionValidationError {
    val message: String

    data class PoisonKeyDetected(val key: String) : ExtensionValidationError {
        override val message = "Forbidden secret key detected in extension manifest: '$key'"
    }

    data class ExecutableFieldRejected(val key: String) : ExtensionValidationError {
        override val message = "Forbidden executable/code-loading field rejected: '$key'"
    }

    data class UnsupportedSchemaVersion(val version: Int) : ExtensionValidationError {
        override val message = "Unsupported extension manifest schemaVersion: $version (supported: 1)"
    }

    data class HashMismatch(val expected: String, val actual: String) : ExtensionValidationError {
        override val message = "SHA-256 verification failed (expected ${expected.take(12)}…, got ${actual.take(12)}…)"
    }

    data class MalformedManifest(override val message: String) : ExtensionValidationError
}

class ExtensionValidationException(
    val error: ExtensionValidationError,
    cause: Throwable? = null
) : RuntimeException(error.message, cause)

object ExtensionIntegrity {
    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
