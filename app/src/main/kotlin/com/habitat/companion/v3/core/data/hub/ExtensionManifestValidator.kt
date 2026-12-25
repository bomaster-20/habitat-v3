package com.habitat.companion.v3.core.data.hub

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.domain.hub.ExtensionIntegrity
import com.habitat.companion.v3.core.domain.hub.ExtensionManifestDto
import com.habitat.companion.v3.core.domain.hub.ExtensionPayloadDto
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationError
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * Offline-validated declarative Tier-2 extension manifest verifier (ADR-0003).
 *
 * Security invariants:
 * - Reuses BackupCodec.findPoisonKey recursive secret guard.
 * - Rejects executable / code-loading field names anywhere in JSON tree.
 * - Strict allow-list decoding (`ignoreUnknownKeys = false`).
 * - Requires exact lowercase 64-hex SHA-256 match against canonical payload JSON.
 * - ZERO dynamic code loading, ZERO reflection, ZERO INTERNET permission.
 */
object ExtensionManifestValidator {

    private val strictJson = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = true
        prettyPrint = false
    }

    private val forbiddenExecutableTokens = setOf(
        "dex",
        "jar",
        "apk",
        "bytecode",
        "classpath",
        "classloader",
        "script",
        "scripts",
        "javascript",
        "eval",
        "exec",
        "execute",
        "executable",
        "wasm",
        "native",
        "nativelib",
        "command",
        "shell",
        "entrypoint",
        "mainclass"
    )

    private val forbiddenCompactKeys = setOf(
        "sourl",
        "jarurl",
        "apkurl",
        "dexurl",
        "wasmurl",
        "scripturl",
        "downloadurl",
        "classloader",
        "classpath",
        "bytecode",
        "entrypoint",
        "mainclass",
        "nativelib",
        "runscript",
        "javascript"
    )

    private val keyTokenSplitRegex = Regex("(?<=[a-z0-9])(?=[A-Z])|[_\\-.\\s]+")

    private val sha256HexRegex = Regex("^[a-f0-9]{64}$")

    fun canonicalPayloadJson(payload: ExtensionPayloadDto): String =
        strictJson.encodeToString(ExtensionPayloadDto.serializer(), payload)

    fun computePayloadSha256(payload: ExtensionPayloadDto): String =
        ExtensionIntegrity.sha256Hex(canonicalPayloadJson(payload))

    fun validate(rawJson: String): Result<ExtensionManifestDto> {
        if (rawJson.isBlank()) {
            return Result.failure(
                ExtensionValidationException(ExtensionValidationError.MalformedManifest("Manifest JSON is blank"))
            )
        }

        val rootElement: JsonElement = try {
            strictJson.parseToJsonElement(rawJson)
        } catch (ex: Exception) {
            return Result.failure(
                ExtensionValidationException(
                    ExtensionValidationError.MalformedManifest(ex.message ?: "Unable to parse manifest JSON"),
                    ex
                )
            )
        }

        val rootObject = rootElement as? JsonObject
            ?: return Result.failure(
                ExtensionValidationException(ExtensionValidationError.MalformedManifest("Root must be a JSON object"))
            )

        // 1. Reuse BackupCodec recursive poison-key guard
        BackupCodec.findPoisonKey(rootObject)?.let { secretKey ->
            return Result.failure(
                ExtensionValidationException(ExtensionValidationError.PoisonKeyDetected(secretKey))
            )
        }

        // 2. Reject executable / code-loading keys anywhere in tree
        findExecutableKey(rootObject)?.let { execKey ->
            return Result.failure(
                ExtensionValidationException(ExtensionValidationError.ExecutableFieldRejected(execKey))
            )
        }

        // 3. Schema version enforcement
        val schemaVersion = rootObject["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: return Result.failure(
                ExtensionValidationException(
                    ExtensionValidationError.MalformedManifest("Missing or invalid integer 'schemaVersion'")
                )
            )
        if (schemaVersion != ExtensionManifestDto.CURRENT_SCHEMA_VERSION) {
            return Result.failure(
                ExtensionValidationException(ExtensionValidationError.UnsupportedSchemaVersion(schemaVersion))
            )
        }

        // 4. Strict allow-list decode (ignoreUnknownKeys = false)
        val manifest = try {
            strictJson.decodeFromString(ExtensionManifestDto.serializer(), rawJson)
        } catch (ex: Exception) {
            return Result.failure(
                ExtensionValidationException(
                    ExtensionValidationError.MalformedManifest(ex.message ?: "Schema decode error"),
                    ex
                )
            )
        }

        // 5. Required SHA-256 verification against canonical payload JSON
        val expected = manifest.expectedSha256.trim().lowercase(Locale.ROOT)
        if (!sha256HexRegex.matches(expected)) {
            return Result.failure(
                ExtensionValidationException(
                    ExtensionValidationError.MalformedManifest("expectedSha256 must be a 64-character lowercase hex SHA-256 digest")
                )
            )
        }
        val actual = computePayloadSha256(manifest.payload)
        if (expected != actual) {
            return Result.failure(
                ExtensionValidationException(ExtensionValidationError.HashMismatch(expected, actual))
            )
        }

        return Result.success(manifest.copy(expectedSha256 = expected))
    }

    private fun isForbiddenExecutableKey(key: String): Boolean {
        val compact = key.lowercase(Locale.ROOT).replace(Regex("[_\\-.\\s]+"), "")
        if (compact in forbiddenCompactKeys) return true
        val tokens = key.split(keyTokenSplitRegex)
            .filter { it.isNotEmpty() }
            .map { it.lowercase(Locale.ROOT) }
        return tokens.any { it in forbiddenExecutableTokens }
    }

    private fun findExecutableKey(element: JsonElement): String? {
        return when (element) {
            is JsonObject -> {
                for ((key, value) in element) {
                    if (isForbiddenExecutableKey(key)) {
                        return key
                    }
                    findExecutableKey(value)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (item in element) {
                    findExecutableKey(item)?.let { return it }
                }
                null
            }
            else -> null
        }
    }
}
