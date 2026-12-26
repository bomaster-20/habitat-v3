package com.habitat.companion.v3.app

import android.content.Context
import android.net.Uri
import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.BackupException
import com.habitat.companion.v3.core.data.backup.EncryptedBackupEnvelope
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.db.HabitatRepository
import com.habitat.companion.v3.core.data.hub.ExtensionManifestValidator
import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.data.ui.UiConfigException
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationException
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.feature.budget.ExtensionValidationBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface BackupBannerState {
    data object Idle : BackupBannerState
    data class Success(val message: String) : BackupBannerState
    data class Error(val message: String) : BackupBannerState
}

/**
 * Handles SAF JSON/.hbtenc backup, UI preset, and Tier-2 extension manifest I/O
 * outside of `MainActivity`.
 */
class HabitatBackupCoordinator(
    private val appContext: Context,
    private val repository: HabitatRepository
) {
    suspend fun exportJsonBackup(uri: Uri): Result<BackupBannerState.Success> = runCatching {
        val dto = repository.exportCurrentBackup()
        val jsonText = BackupCodec.exportToJson(dto)
        writeUtf8(uri, jsonText, "Unable to open destination file")
        BackupBannerState.Success(
            "Exported v${dto.schemaVersion} backup (${dto.tasks.size} tasks, ${dto.bossStates.size} bosses, ${dto.relicRewards.size} relics)."
        )
    }.recoverCatching { err ->
        throw BackupBannerError(
            if (err is BackupException) err.error.message else err.message ?: "Export failed"
        )
    }

    suspend fun importJsonBackup(uri: Uri): Pair<HabitatBackupDto?, BackupBannerState> {
        val raw = runCatching {
            readUtf8(uri, "Unable to read selected file")
        }.getOrElse { err ->
            return null to BackupBannerState.Error(err.message ?: "Unable to read backup file")
        }
        return BackupCodec.importFromJson(raw).fold(
            onSuccess = { dto -> dto to BackupBannerState.Idle },
            onFailure = { err ->
                null to BackupBannerState.Error(
                    if (err is BackupException) err.error.message else err.message ?: "Invalid backup JSON"
                )
            }
        )
    }

    suspend fun exportEncryptedBackup(uri: Uri, passphrase: String): Pair<Boolean, String> =
        runCatching {
            val dto = repository.exportCurrentBackup()
            val sealed = withContext(Dispatchers.Default) {
                EncryptedBackupEnvelope.encrypt(dto, passphrase).getOrThrow()
            }
            withContext(Dispatchers.IO) {
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(sealed)
                } ?: error("Unable to open encrypted backup destination")
            }
            true to "Exported encrypted .hbtenc (${sealed.size / 1024 + 1} KB, ${dto.tasks.size} tasks)."
        }.getOrElse { err ->
            false to (err.message ?: "Encrypted backup export failed")
        }

    suspend fun importEncryptedBackup(
        uri: Uri,
        passphrase: String
    ): Pair<HabitatBackupDto?, Pair<Boolean, String>> {
        val rawBytes = runCatching {
            withContext(Dispatchers.IO) {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read encrypted backup file")
            }
        }.getOrElse { err ->
            return null to (false to (err.message ?: "Unable to read .hbtenc file"))
        }
        val result = withContext(Dispatchers.Default) {
            EncryptedBackupEnvelope.decrypt(rawBytes, passphrase)
        }
        return result.fold(
            onSuccess = { dto -> dto to (true to "Unlocked verified .hbtenc backup — confirm overwrite below.") },
            onFailure = { err -> null to (false to (err.message ?: "Wrong passphrase or tampered .hbtenc file.")) }
        )
    }

    suspend fun exportPreset(uri: Uri, uiConfig: HabitatUiConfig): String = runCatching {
        val preset = NamedUiPreset(
            id = uiConfig.activePresetId,
            name = HabitatBuiltInPresets.byId(uiConfig.activePresetId)?.name
                ?: uiConfig.customPresets.firstOrNull { it.id == uiConfig.activePresetId }?.name
                ?: "Habitat Preset",
            config = uiConfig.withoutNestedPresets()
        )
        val encoded = HabitatUiConfigCodec.encodePreset(preset)
        writeUtf8(uri, encoded, "Unable to open preset destination")
        "Exported preset \"${preset.name}\" via SAF."
    }.getOrElse { err ->
        if (err is UiConfigException) err.error.message else err.message ?: "Preset export failed"
    }

    suspend fun importPreset(uri: Uri, currentConfig: HabitatUiConfig): Pair<HabitatUiConfig?, String> {
        val raw = runCatching {
            readUtf8(uri, "Unable to read preset file")
        }.getOrElse { err ->
            return null to (err.message ?: "Unable to read preset file")
        }
        return HabitatUiConfigCodec.decodePreset(raw).fold(
            onSuccess = { imported ->
                val mergedPresets = (listOf(imported) + currentConfig.customPresets.filterNot { it.id == imported.id })
                    .take(HabitatUiConfig.MAX_CUSTOM_PRESETS)
                val updated = imported.config.copy(
                    activePresetId = imported.id,
                    customPresets = mergedPresets,
                    unlockedBossThemeIds = currentConfig.unlockedBossThemeIds
                ).sanitized()
                updated to "Imported preset \"${imported.name}\"."
            },
            onFailure = { err ->
                null to (if (err is UiConfigException) err.error.message else err.message ?: "Invalid preset JSON")
            }
        )
    }

    suspend fun validateExtensionManifestUri(uri: Uri): ExtensionValidationBanner {
        val raw = runCatching {
            readUtf8(uri, "Unable to read manifest file")
        }.getOrElse { err ->
            return ExtensionValidationBanner.Rejected(err.message ?: "Unable to read manifest")
        }
        return validateExtensionManifestRaw(raw)
    }

    fun validateExtensionManifestRaw(rawJson: String): ExtensionValidationBanner =
        ExtensionManifestValidator.validate(rawJson).fold(
            onSuccess = { manifest -> ExtensionValidationBanner.Verified(manifest) },
            onFailure = { err ->
                ExtensionValidationBanner.Rejected(
                    if (err is ExtensionValidationException) err.error.message else err.message ?: "Invalid manifest"
                )
            }
        )

    private suspend fun readUtf8(uri: Uri, errorMsg: String): String =
        withContext(Dispatchers.IO) {
            appContext.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error(errorMsg)
        }

    private suspend fun writeUtf8(uri: Uri, text: String, errorMsg: String) {
        withContext(Dispatchers.IO) {
            appContext.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            } ?: error(errorMsg)
        }
    }

    class BackupBannerError(override val message: String) : Exception(message)
}
