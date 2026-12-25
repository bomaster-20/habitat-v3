package com.habitat.companion.v3.core.data.preferences

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import kotlinx.coroutines.flow.Flow

interface AppPreferencesRepository {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)

    val uiConfig: Flow<HabitatUiConfig>
    suspend fun setUiConfig(config: HabitatUiConfig)

    val enabledSpokes: Flow<Set<IntegrationId>>
    suspend fun setSpokeEnabled(id: IntegrationId, enabled: Boolean)

    val selectedCurboxPackage: Flow<String?>
    suspend fun setSelectedCurboxPackage(packageName: String?)

    val financeSmsScanEnabled: Flow<Boolean>
    suspend fun setFinanceSmsScanEnabled(enabled: Boolean)

    // Optional BYOK Gemini settings (API key itself lives strictly inside LocalSecretVault AES-GCM).
    val geminiRewardsEnabled: Flow<Boolean>
    suspend fun setGeminiRewardsEnabled(enabled: Boolean)

    val geminiModelId: Flow<String>
    suspend fun setGeminiModelId(modelId: String)
}
