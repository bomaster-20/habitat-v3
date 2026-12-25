package com.habitat.companion.v3.core.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed class BackupError(open val message: String) {
    data class PoisonKeyDetected(val key: String) :
        BackupError("Forbidden secret key detected in backup JSON: '$key'")

    data class UnsupportedSchemaVersion(val version: Int) :
        BackupError("Unsupported backup schemaVersion: $version (supported: 1)")

    data class MalformedJson(val reason: String) :
        BackupError("Malformed backup JSON: $reason")
}

class BackupException(val error: BackupError, cause: Throwable? = null) :
    RuntimeException(error.message, cause)

/**
 * Deterministic JSON codec with strict poison-key rejection and schema version enforcement (ADR-0005).
 */
object BackupCodec {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
        explicitNulls = true
    }

    private val forbiddenKeyTerms = listOf(
        "apikey",
        "api_key",
        "token",
        "refreshtoken",
        "refresh_token",
        "accesstoken",
        "access_token",
        "bearer",
        "jwt",
        "passphrase",
        "secret",
        "password",
        "clientsecret",
        "credential",
        "privatekey",
        "authorization"
    )

    fun exportToJson(dto: HabitatBackupDto): String {
        val encoded = json.encodeToString(HabitatBackupDto.serializer(), dto)
        val root = json.parseToJsonElement(encoded)
        findPoisonKey(root)?.let { key ->
            throw BackupException(BackupError.PoisonKeyDetected(key))
        }
        return encoded
    }

    fun importFromJson(rawJson: String): Result<HabitatBackupDto> {
        if (rawJson.isBlank()) {
            return Result.failure(BackupException(BackupError.MalformedJson("Input JSON is blank")))
        }

        val rootElement: JsonElement = try {
            json.parseToJsonElement(rawJson)
        } catch (ex: Exception) {
            return Result.failure(
                BackupException(BackupError.MalformedJson(ex.message ?: "Unable to parse JSON"), ex)
            )
        }

        val rootObject = rootElement as? JsonObject
            ?: return Result.failure(
                BackupException(BackupError.MalformedJson("Root element must be a JSON object"))
            )

        // 1. Recursive poison-key guard across top-level AND all nested keys
        findPoisonKey(rootObject)?.let { badKey ->
            return Result.failure(BackupException(BackupError.PoisonKeyDetected(badKey)))
        }

        // 2. Schema version check (reject unsupported future or invalid versions)
        val schemaVersion = rootObject["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: return Result.failure(
                BackupException(BackupError.MalformedJson("Missing or invalid integer 'schemaVersion'"))
            )
        if (schemaVersion > HabitatBackupDto.CURRENT_SCHEMA_VERSION || schemaVersion < 1) {
            return Result.failure(BackupException(BackupError.UnsupportedSchemaVersion(schemaVersion)))
        }

        // 3. Strict allow-list decode (ignoreUnknownKeys = false)
        return try {
            Result.success(json.decodeFromString(HabitatBackupDto.serializer(), rawJson))
        } catch (ex: Exception) {
            Result.failure(
                BackupException(BackupError.MalformedJson(ex.message ?: "Schema decode error"), ex)
            )
        }
    }

    fun findPoisonKey(element: JsonElement): String? {
        return when (element) {
            is JsonObject -> {
                for ((key, value) in element) {
                    val lowered = key.lowercase(java.util.Locale.ROOT)
                    if (forbiddenKeyTerms.any { lowered.contains(it) }) {
                        return key
                    }
                    findPoisonKey(value)?.let { return it }
                }
                null
            }
            is JsonArray -> {
                for (item in element) {
                    findPoisonKey(item)?.let { return it }
                }
                null
            }
            else -> null
        }
    }
}
