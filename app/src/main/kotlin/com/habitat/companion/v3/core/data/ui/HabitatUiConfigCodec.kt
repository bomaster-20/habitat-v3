package com.habitat.companion.v3.core.data.ui

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

sealed class UiConfigError(open val message: String) {
    data class PoisonKeyDetected(val key: String) :
        UiConfigError("Forbidden secret key detected in UI config JSON: '$key'")

    data class UnsupportedSchemaVersion(val version: Int) :
        UiConfigError("Unsupported UI config schemaVersion: $version (supported: ${HabitatUiConfig.CURRENT_SCHEMA_VERSION})")

    data class InvalidColorHex(val field: String, val value: Long) :
        UiConfigError("Invalid color value in '$field': $value")

    data class MalformedJson(val reason: String) :
        UiConfigError("Malformed UI config JSON: $reason")
}

class UiConfigException(val error: UiConfigError, cause: Throwable? = null) :
    RuntimeException(error.message, cause)

data class InternalUiConfigDecode(
    val config: HabitatUiConfig,
    val migratedFromShellVersion: Int?
)

/**
 * Strict allow-list JSON codec for HabitatUiConfig & single NamedUiPreset SAF files,
 * paired with a fast single-pass internal codec for trusted DataStore round-trips.
 *
 * Security invariants:
 * - External `decodeConfig` / `decodePreset` reuse BackupCodec.findPoisonKey recursively
 *   and strictly enforce `ignoreUnknownKeys = false` and `schemaVersion = 1`.
 * - Internal `decodeConfigInternal` uses `ignoreUnknownKeys = true` so older saved
 *   `1.0.0-rc1` configs (missing `uiShellVersion` or carrying retired keys) never wipe or crash.
 * - Clamps numeric ranges via HabitatUiConfig.sanitized() and rejects invalid color ranges.
 */
object HabitatUiConfigCodec {

    private val strictJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = false
        explicitNulls = true
    }

    private val internalJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        explicitNulls = true
    }

    private val colorKeys = listOf("accentHex", "secondaryHex", "backgroundHex", "surfaceHex")

    fun encodeConfig(config: HabitatUiConfig): String {
        val clean = config.sanitized()
        val encoded = strictJson.encodeToString(HabitatUiConfig.serializer(), clean)
        val root = strictJson.parseToJsonElement(encoded)
        BackupCodec.findPoisonKey(root)?.let { key ->
            throw UiConfigException(UiConfigError.PoisonKeyDetected(key))
        }
        return encoded
    }

    fun decodeConfig(rawJson: String): Result<HabitatUiConfig> {
        if (rawJson.isBlank()) {
            return Result.failure(UiConfigException(UiConfigError.MalformedJson("Input JSON is blank")))
        }

        val rootObject = parseRootObject(rawJson).getOrElse { return Result.failure(it) }

        BackupCodec.findPoisonKey(rootObject)?.let { key ->
            return Result.failure(UiConfigException(UiConfigError.PoisonKeyDetected(key)))
        }

        val schemaVersion = rootObject["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: return Result.failure(
                UiConfigException(UiConfigError.MalformedJson("Missing or invalid integer 'schemaVersion'"))
            )
        if (schemaVersion != HabitatUiConfig.CURRENT_SCHEMA_VERSION) {
            return Result.failure(
                UiConfigException(UiConfigError.UnsupportedSchemaVersion(schemaVersion))
            )
        }

        validateColorFields(rootObject)?.let { return Result.failure(it) }

        return try {
            val decoded = strictJson.decodeFromString(HabitatUiConfig.serializer(), rawJson)
            Result.success(decoded.sanitized())
        } catch (ex: Exception) {
            Result.failure(
                UiConfigException(UiConfigError.MalformedJson(ex.message ?: "Schema decode error"), ex)
            )
        }
    }

    /**
     * Fast single-pass encoder for trusted internal DataStore saves (no pretty-print or AST re-parse).
     * External SAF export continues to use strict [encodeConfig] with full poison-key scanning.
     */
    fun encodeConfigInternal(config: HabitatUiConfig): String {
        val clean = config.copy(uiShellVersion = HabitatUiConfig.CURRENT_UI_SHELL_VERSION).sanitized()
        return internalJson.encodeToString(HabitatUiConfig.serializer(), clean)
    }

    /**
     * Fast single-pass decoder for internal DataStore persistence.
     * Tolerates missing `uiShellVersion` and unknown legacy fields from `1.0.0-rc1` configs
     * without wiping saved colors, sliders, presets, or unlocked boss themes.
     */
    fun decodeConfigInternal(rawJson: String): Result<HabitatUiConfig> =
        decodeConfigInternalWithMigration(rawJson).map { it.config }

    fun decodeConfigInternalWithMigration(rawJson: String): Result<InternalUiConfigDecode> {
        if (rawJson.isBlank()) {
            return Result.failure(UiConfigException(UiConfigError.MalformedJson("Internal UI config JSON is blank")))
        }
        return try {
            val rawObj = internalJson.parseToJsonElement(rawJson) as? JsonObject
                ?: return Result.failure(
                    UiConfigException(UiConfigError.MalformedJson("Internal UI config root must be a JSON object"))
                )
            val savedShellVersion = rawObj["uiShellVersion"]?.jsonPrimitive?.intOrNull
                ?: HabitatUiConfig.LEGACY_UI_SHELL_VERSION
            val decoded = internalJson.decodeFromJsonElement(HabitatUiConfig.serializer(), rawObj)
            val migratedFrom = if (savedShellVersion < HabitatUiConfig.CURRENT_UI_SHELL_VERSION) {
                savedShellVersion
            } else {
                null
            }
            Result.success(
                InternalUiConfigDecode(
                    config = decoded.copy(uiShellVersion = HabitatUiConfig.CURRENT_UI_SHELL_VERSION).sanitized(),
                    migratedFromShellVersion = migratedFrom
                )
            )
        } catch (ex: Exception) {
            Result.failure(
                UiConfigException(UiConfigError.MalformedJson(ex.message ?: "Internal decode error"), ex)
            )
        }
    }

    fun encodePreset(preset: NamedUiPreset): String {
        val cleanPreset = preset.copy(
            id = preset.id.trim().ifEmpty { "custom_preset" },
            name = preset.name.trim().ifEmpty { "Custom Preset" },
            config = preset.config.withoutNestedPresets().sanitized()
        )
        val encoded = strictJson.encodeToString(NamedUiPreset.serializer(), cleanPreset)
        val root = strictJson.parseToJsonElement(encoded)
        BackupCodec.findPoisonKey(root)?.let { key ->
            throw UiConfigException(UiConfigError.PoisonKeyDetected(key))
        }
        return encoded
    }

    fun decodePreset(rawJson: String): Result<NamedUiPreset> {
        if (rawJson.isBlank()) {
            return Result.failure(UiConfigException(UiConfigError.MalformedJson("Preset JSON is blank")))
        }

        val rootObject = parseRootObject(rawJson).getOrElse { return Result.failure(it) }

        BackupCodec.findPoisonKey(rootObject)?.let { key ->
            return Result.failure(UiConfigException(UiConfigError.PoisonKeyDetected(key)))
        }

        // Allow importing either a wrapped NamedUiPreset or a raw HabitatUiConfig
        val configObject = rootObject["config"] as? JsonObject
        if (configObject != null) {
            val schemaVersion = configObject["schemaVersion"]?.jsonPrimitive?.intOrNull
                ?: return Result.failure(
                    UiConfigException(UiConfigError.MalformedJson("Missing or invalid nested 'config.schemaVersion'"))
                )
            if (schemaVersion != HabitatUiConfig.CURRENT_SCHEMA_VERSION) {
                return Result.failure(UiConfigException(UiConfigError.UnsupportedSchemaVersion(schemaVersion)))
            }
            validateColorFields(configObject)?.let { return Result.failure(it) }
            return try {
                val preset = strictJson.decodeFromString(NamedUiPreset.serializer(), rawJson)
                Result.success(
                    preset.copy(
                        id = preset.id.trim().ifEmpty { "imported_${System.currentTimeMillis()}" },
                        name = preset.name.trim().ifEmpty { "Imported Preset" },
                        config = preset.config.withoutNestedPresets().sanitized()
                    )
                )
            } catch (ex: Exception) {
                Result.failure(
                    UiConfigException(UiConfigError.MalformedJson(ex.message ?: "Preset decode error"), ex)
                )
            }
        }

        val config = decodeConfig(rawJson).getOrElse { return Result.failure(it) }
        return Result.success(
            NamedUiPreset(
                id = config.activePresetId.ifBlank { "imported_preset" },
                name = "Imported Preset",
                config = config.withoutNestedPresets().sanitized()
            )
        )
    }

    private fun parseRootObject(rawJson: String): Result<JsonObject> {
        val element = try {
            strictJson.parseToJsonElement(rawJson)
        } catch (ex: Exception) {
            return Result.failure(
                UiConfigException(UiConfigError.MalformedJson(ex.message ?: "Unable to parse JSON"), ex)
            )
        }
        val obj = element as? JsonObject
            ?: return Result.failure(UiConfigException(UiConfigError.MalformedJson("Root element must be a JSON object")))
        return Result.success(obj)
    }

    private fun validateColorFields(obj: JsonObject): UiConfigException? {
        for (key in colorKeys) {
            val element = obj[key] ?: continue
            val value = element.jsonPrimitive.longOrNull
                ?: return UiConfigException(UiConfigError.MalformedJson("Color field '$key' must be an integer ARGB value"))
            if (value < 0L || value > 0xFFFFFFFFL) {
                return UiConfigException(UiConfigError.InvalidColorHex(key, value))
            }
        }
        return null
    }
}
