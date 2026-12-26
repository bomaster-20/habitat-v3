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

    // Slice 5D Hub setup banner dismissal & real backup export flag (zero Room churn).
    val setupBannerDismissed: Flow<Boolean>
    suspend fun setSetupBannerDismissed(dismissed: Boolean)

    val hasExportedBackup: Flow<Boolean>
    suspend fun setHasExportedBackup(exported: Boolean)

    // Slice 6 LAN QR Pairing registry & replay-protection nonces (zero Room churn).
    val localDeviceId: Flow<String?>
    suspend fun setLocalDeviceId(deviceId: String)

    val pairedDevices: Flow<List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>>
    suspend fun setPairedDevices(devices: List<com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord>)

    val seenPairingNonces: Flow<Set<String>>
    suspend fun addSeenPairingNonce(nonce: String)

    // Wave 1B Time Bank, Anti-Bum Friction config & Dev Lab flag (defaults OFF).
    val timeBankConfig: Flow<com.habitat.companion.v3.core.domain.timebank.TimeBankConfig>
    suspend fun setTimeBankConfig(config: com.habitat.companion.v3.core.domain.timebank.TimeBankConfig)

    val warningDisplayConfig: Flow<com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig>
    suspend fun setWarningDisplayConfig(config: com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig)

    val frictionConsequencePolicy: Flow<com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy>
    suspend fun setFrictionConsequencePolicy(policy: com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy)

    val devLabEnabled: Flow<Boolean>
    suspend fun setDevLabEnabled(enabled: Boolean)

    // Unified Control-Shell overhaul migration banner & isolated UI/nav reset.
    val hasSeenShellOverhaulBanner: Flow<Boolean>
    suspend fun setHasSeenShellOverhaulBanner(seen: Boolean)

    /**
     * Resets ONLY HabitatUiConfig (theme/layout/motion/nav/chrome/width/presets) and
     * shell/setup banner flags. Never touches Room DB, backups, module toggles, or API keys.
     */
    suspend fun resetUiAndNavToDefaults(preserveUnlockedBossThemes: Boolean = true)
}
