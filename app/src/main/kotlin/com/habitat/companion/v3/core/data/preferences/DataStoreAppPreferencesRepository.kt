package com.habitat.companion.v3.core.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.data.backup.TimeBankConfigBackupDto
import com.habitat.companion.v3.core.data.backup.WarningDisplayConfigBackupDto
import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val Context.habitatSlice0DataStore by preferencesDataStore(name = "habitat_v3_preferences")

class DataStoreAppPreferencesRepository(
    private val context: Context
) : AppPreferencesRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UI_CONFIG_JSON = stringPreferencesKey("ui_config_json")
        val ENABLED_SPOKES = stringSetPreferencesKey("enabled_spokes")
        val SELECTED_CURBOX_PACKAGE = stringPreferencesKey("selected_curbox_package")
        val FINANCE_SMS_SCAN_ENABLED = booleanPreferencesKey("finance_sms_scan_enabled")
        val GEMINI_REWARDS_ENABLED = booleanPreferencesKey("gemini_rewards_enabled")
        val GEMINI_MODEL_ID = stringPreferencesKey("gemini_model_id")
        val SETUP_BANNER_DISMISSED = booleanPreferencesKey("setup_banner_dismissed")
        val HAS_EXPORTED_BACKUP = booleanPreferencesKey("has_exported_backup")
        val LOCAL_DEVICE_ID = stringPreferencesKey("lan_local_device_id")
        val PAIRED_DEVICES_JSON = stringPreferencesKey("lan_paired_devices_json")
        val SEEN_PAIRING_NONCES = stringSetPreferencesKey("lan_seen_pairing_nonces")
        val TIME_BANK_CONFIG_JSON = stringPreferencesKey("time_bank_config_json")
        val WARNING_DISPLAY_CONFIG_JSON = stringPreferencesKey("warning_display_config_json")
        val FRICTION_CONSEQUENCE_POLICY_JSON = stringPreferencesKey("friction_consequence_policy_json")
        val DEV_LAB_ENABLED = booleanPreferencesKey("dev_lab_enabled")
        val HAS_SEEN_SHELL_OVERHAUL_BANNER = booleanPreferencesKey("has_seen_shell_overhaul_banner")
    }

    override val themeMode: Flow<ThemeMode> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        raw?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
                ?: run {
                    Log.w(TAG, "Unknown theme_mode '$name'; falling back to AMOLED_DARK")
                    null
                }
        } ?: ThemeMode.AMOLED_DARK
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        withContext(Dispatchers.Default) {
            context.habitatSlice0DataStore.edit { prefs ->
                prefs[Keys.THEME_MODE] = mode.name
                val existingRaw = prefs[Keys.UI_CONFIG_JSON]
                val existing = existingRaw?.let { raw ->
                    HabitatUiConfigCodec.decodeConfigInternal(raw)
                        .onFailure { err -> Log.w(TAG, "Failed to decode ui_config_json in setThemeMode; using defaults", err) }
                        .getOrNull()
                } ?: HabitatUiConfig()
                val mappedPalette = when (mode) {
                    ThemeMode.SYSTEM -> ThemePaletteMode.SYSTEM
                    ThemeMode.AMOLED_DARK -> ThemePaletteMode.AMOLED_DARK
                    ThemeMode.WARM_PAPER -> ThemePaletteMode.WARM_PAPER
                }
                prefs[Keys.UI_CONFIG_JSON] = HabitatUiConfigCodec.encodeConfigInternal(
                    existing.copy(paletteMode = mappedPalette)
                )
            }
        }
    }

    override val uiConfig: Flow<HabitatUiConfig> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.UI_CONFIG_JSON]
        if (!raw.isNullOrBlank()) {
            HabitatUiConfigCodec.decodeConfigInternalWithMigration(raw)
                .onFailure { err -> Log.w(TAG, "Failed to decode ui_config_json; falling back to defaults", err) }
                .getOrNull()
                ?.config
                ?: HabitatUiConfig()
        } else {
            val legacyTheme = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            }
            val palette = when (legacyTheme) {
                ThemeMode.AMOLED_DARK -> ThemePaletteMode.AMOLED_DARK
                ThemeMode.WARM_PAPER -> ThemePaletteMode.WARM_PAPER
                ThemeMode.SYSTEM, null -> ThemePaletteMode.SYSTEM
            }
            HabitatUiConfig(paletteMode = palette).sanitized()
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun setUiConfig(config: HabitatUiConfig) {
        val clean = config.copy(uiShellVersion = HabitatUiConfig.CURRENT_UI_SHELL_VERSION).sanitized()
        val encoded = withContext(Dispatchers.Default) {
            HabitatUiConfigCodec.encodeConfigInternal(clean)
        }
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.UI_CONFIG_JSON] = encoded
            prefs[Keys.THEME_MODE] = clean.toLegacyThemeMode().name
        }
    }

    override val enabledSpokes: Flow<Set<IntegrationId>> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.ENABLED_SPOKES].orEmpty()
        raw.mapNotNull { name -> IntegrationId.entries.firstOrNull { it.name == name } }.toSet()
    }

    override suspend fun setSpokeEnabled(id: IntegrationId, enabled: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_SPOKES].orEmpty().toMutableSet()
            if (enabled) current.add(id.name) else current.remove(id.name)
            prefs[Keys.ENABLED_SPOKES] = current
        }
    }

    override val selectedCurboxPackage: Flow<String?> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.SELECTED_CURBOX_PACKAGE]?.takeIf { it.isNotBlank() }
    }

    override suspend fun setSelectedCurboxPackage(packageName: String?) {
        context.habitatSlice0DataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(Keys.SELECTED_CURBOX_PACKAGE)
            } else {
                prefs[Keys.SELECTED_CURBOX_PACKAGE] = packageName
            }
        }
    }

    override val financeSmsScanEnabled: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.FINANCE_SMS_SCAN_ENABLED] ?: false
    }

    override suspend fun setFinanceSmsScanEnabled(enabled: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.FINANCE_SMS_SCAN_ENABLED] = enabled
        }
    }

    override val geminiRewardsEnabled: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.GEMINI_REWARDS_ENABLED] ?: false
    }

    override suspend fun setGeminiRewardsEnabled(enabled: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.GEMINI_REWARDS_ENABLED] = enabled
        }
    }

    override val geminiModelId: Flow<String> = context.habitatSlice0DataStore.data.map { prefs ->
        TaskRewardEngine.sanitizeModelId(prefs[Keys.GEMINI_MODEL_ID])
    }

    override suspend fun setGeminiModelId(modelId: String) {
        val safe = TaskRewardEngine.sanitizeModelId(modelId)
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.GEMINI_MODEL_ID] = safe
        }
    }

    override val setupBannerDismissed: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.SETUP_BANNER_DISMISSED] ?: false
    }

    override suspend fun setSetupBannerDismissed(dismissed: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.SETUP_BANNER_DISMISSED] = dismissed
        }
    }

    override val hasExportedBackup: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.HAS_EXPORTED_BACKUP] ?: false
    }

    override suspend fun setHasExportedBackup(exported: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.HAS_EXPORTED_BACKUP] = exported
        }
    }

    override val localDeviceId: Flow<String?> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.LOCAL_DEVICE_ID]?.takeIf { it.isNotBlank() }
    }

    override suspend fun setLocalDeviceId(deviceId: String) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.LOCAL_DEVICE_ID] = deviceId
        }
    }

    override val pairedDevices: Flow<List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>> =
        context.habitatSlice0DataStore.data.map { prefs ->
            decodePairedDevices(prefs[Keys.PAIRED_DEVICES_JSON])
        }.flowOn(Dispatchers.Default)

    override suspend fun setPairedDevices(
        devices: List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>
    ) {
        val encoded = withContext(Dispatchers.Default) { encodePairedDevices(devices) }
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.PAIRED_DEVICES_JSON] = encoded
        }
    }

    override val seenPairingNonces: Flow<Set<String>> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.SEEN_PAIRING_NONCES].orEmpty()
    }

    override suspend fun addSeenPairingNonce(nonce: String) {
        if (nonce.isBlank()) return
        context.habitatSlice0DataStore.edit { prefs ->
            val current = prefs[Keys.SEEN_PAIRING_NONCES].orEmpty().toMutableList()
            if (nonce !in current) current.add(nonce)
            // Keep bounded recent nonce ring (200 entries) to prevent unbounded growth
            prefs[Keys.SEEN_PAIRING_NONCES] = current.takeLast(200).toSet()
        }
    }

    private fun encodePairedDevices(
        devices: List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>
    ): String {
        val arr = org.json.JSONArray()
        for (d in devices) {
            val obj = org.json.JSONObject()
            obj.put("deviceId", d.deviceId)
            obj.put("deviceLabel", d.deviceLabel)
            obj.put("publicKeyB64", d.publicKeyB64)
            obj.put("pairedAtEpochMs", d.pairedAtEpochMs)
            obj.put("leaseExpiresAtEpochMs", d.leaseExpiresAtEpochMs)
            obj.put("revoked", d.revoked)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodePairedDevices(
        raw: String?
    ): List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord(
                            deviceId = obj.getString("deviceId"),
                            deviceLabel = obj.optString("deviceLabel", "Habitat Device"),
                            publicKeyB64 = obj.getString("publicKeyB64"),
                            pairedAtEpochMs = obj.optLong("pairedAtEpochMs", 0L),
                            leaseExpiresAtEpochMs = obj.optLong("leaseExpiresAtEpochMs", 0L),
                            revoked = obj.optBoolean("revoked", false)
                        )
                    )
                }
            }
            }.getOrElse { err ->
                Log.w(TAG, "Failed to decode lan_paired_devices_json; returning empty list", err)
                emptyList()
            }
    }

    private val wave1bJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override val timeBankConfig: Flow<TimeBankConfig> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.TIME_BANK_CONFIG_JSON]
        if (raw.isNullOrBlank()) {
            TimeBankConfig()
        } else {
            runCatching {
                wave1bJson.decodeFromString(TimeBankConfigBackupDto.serializer(), raw).toDomain()
            }.getOrElse { err ->
                Log.w(TAG, "Failed to decode time_bank_config_json; falling back to defaults", err)
                TimeBankConfig()
            }
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun setTimeBankConfig(config: TimeBankConfig) {
        val encoded = withContext(Dispatchers.Default) {
            wave1bJson.encodeToString(
                TimeBankConfigBackupDto.serializer(),
                TimeBankConfigBackupDto.fromDomain(config.sanitized())
            )
        }
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.TIME_BANK_CONFIG_JSON] = encoded
        }
    }

    override val warningDisplayConfig: Flow<WarningDisplayConfig> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.WARNING_DISPLAY_CONFIG_JSON]
        if (raw.isNullOrBlank()) {
            WarningDisplayConfig()
        } else {
            runCatching {
                wave1bJson.decodeFromString(WarningDisplayConfigBackupDto.serializer(), raw).toDomain()
            }.getOrElse { err ->
                Log.w(TAG, "Failed to decode warning_display_config_json; falling back to defaults", err)
                WarningDisplayConfig()
            }
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun setWarningDisplayConfig(config: WarningDisplayConfig) {
        val encoded = withContext(Dispatchers.Default) {
            wave1bJson.encodeToString(
                WarningDisplayConfigBackupDto.serializer(),
                WarningDisplayConfigBackupDto.fromDomain(config.sanitized())
            )
        }
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.WARNING_DISPLAY_CONFIG_JSON] = encoded
        }
    }

    override val frictionConsequencePolicy: Flow<FrictionConsequencePolicy> =
        context.habitatSlice0DataStore.data.map { prefs ->
            val raw = prefs[Keys.FRICTION_CONSEQUENCE_POLICY_JSON]
            if (raw.isNullOrBlank()) {
                FrictionConsequencePolicy()
            } else {
                runCatching {
                    val obj = org.json.JSONObject(raw)
                    FrictionConsequencePolicy(
                        capRaiseCooldownHours = obj.optInt("capRaiseCooldownHours", 24),
                        overrideDebtMinutes = obj.optInt("overrideDebtMinutes", 15),
                        rpgGoldPenaltySuggested = obj.optInt("rpgGoldPenaltySuggested", 25),
                        recordPermanentLedgerEntry = obj.optBoolean("recordPermanentLedgerEntry", true)
                    ).sanitized()
                }.getOrElse { err ->
                    Log.w(TAG, "Failed to decode friction_consequence_policy_json; falling back to defaults", err)
                    FrictionConsequencePolicy()
                }
            }
        }.flowOn(Dispatchers.Default)

    override suspend fun setFrictionConsequencePolicy(policy: FrictionConsequencePolicy) {
        val encoded = withContext(Dispatchers.Default) {
            val clean = policy.sanitized()
            org.json.JSONObject().apply {
                put("capRaiseCooldownHours", clean.capRaiseCooldownHours)
                put("overrideDebtMinutes", clean.overrideDebtMinutes)
                put("rpgGoldPenaltySuggested", clean.rpgGoldPenaltySuggested)
                put("recordPermanentLedgerEntry", clean.recordPermanentLedgerEntry)
            }.toString()
        }
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.FRICTION_CONSEQUENCE_POLICY_JSON] = encoded
        }
    }

    override val devLabEnabled: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.DEV_LAB_ENABLED] ?: false
    }

    override suspend fun setDevLabEnabled(enabled: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.DEV_LAB_ENABLED] = enabled
        }
    }

    override val hasSeenShellOverhaulBanner: Flow<Boolean> = context.habitatSlice0DataStore.data.map { prefs ->
        prefs[Keys.HAS_SEEN_SHELL_OVERHAUL_BANNER] ?: false
    }

    override suspend fun setHasSeenShellOverhaulBanner(seen: Boolean) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.HAS_SEEN_SHELL_OVERHAUL_BANNER] = seen
        }
    }

    override suspend fun resetUiAndNavToDefaults(preserveUnlockedBossThemes: Boolean) {
        withContext(Dispatchers.Default) {
            context.habitatSlice0DataStore.edit { prefs ->
                val existing = prefs[Keys.UI_CONFIG_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                    HabitatUiConfigCodec.decodeConfigInternal(raw)
                        .onFailure { err -> Log.w(TAG, "Failed to decode ui_config_json during reset; resetting cleanly", err) }
                        .getOrNull()
                } ?: HabitatUiConfig()
                val resetConfig = existing.withUiAndNavResetToDefaults(
                    preserveUnlockedBossThemes = preserveUnlockedBossThemes
                )
                prefs[Keys.UI_CONFIG_JSON] = HabitatUiConfigCodec.encodeConfigInternal(resetConfig)
                prefs[Keys.THEME_MODE] = resetConfig.toLegacyThemeMode().name
                prefs[Keys.SETUP_BANNER_DISMISSED] = false
                prefs[Keys.HAS_SEEN_SHELL_OVERHAUL_BANNER] = false
            }
        }
    }

    private companion object {
        const val TAG = "AppPrefsRepo"
    }
}
