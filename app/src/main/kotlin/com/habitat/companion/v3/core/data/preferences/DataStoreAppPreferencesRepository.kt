package com.habitat.companion.v3.core.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    }

    override val themeMode: Flow<ThemeMode> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        raw?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.AMOLED_DARK
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.habitatSlice0DataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
            val existingRaw = prefs[Keys.UI_CONFIG_JSON]
            val existing = existingRaw?.let { HabitatUiConfigCodec.decodeConfig(it).getOrNull() }
                ?: HabitatUiConfig()
            val mappedPalette = when (mode) {
                ThemeMode.SYSTEM -> ThemePaletteMode.SYSTEM
                ThemeMode.AMOLED_DARK -> ThemePaletteMode.AMOLED_DARK
                ThemeMode.WARM_PAPER -> ThemePaletteMode.WARM_PAPER
            }
            prefs[Keys.UI_CONFIG_JSON] = HabitatUiConfigCodec.encodeConfig(
                existing.copy(paletteMode = mappedPalette)
            )
        }
    }

    override val uiConfig: Flow<HabitatUiConfig> = context.habitatSlice0DataStore.data.map { prefs ->
        val raw = prefs[Keys.UI_CONFIG_JSON]
        if (!raw.isNullOrBlank()) {
            HabitatUiConfigCodec.decodeConfig(raw).getOrElse { HabitatUiConfig() }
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
    }

    override suspend fun setUiConfig(config: HabitatUiConfig) {
        val clean = config.sanitized()
        val encoded = HabitatUiConfigCodec.encodeConfig(clean)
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
}
