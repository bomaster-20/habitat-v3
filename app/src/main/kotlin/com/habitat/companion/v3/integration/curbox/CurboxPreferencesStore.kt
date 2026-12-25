package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.curbox.CurboxBaseline
import com.habitat.companion.v3.core.domain.curbox.CurboxPendingAlert
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Curbox baselines, selected installation package,
 * tamper-watcher flags, and queued in-app warning alerts (`habitat_curbox` DataStore).
 */
interface CurboxPreferencesStore {
    val selectedPackageName: Flow<String?>
    val lastBaseline: Flow<CurboxBaseline?>
    val pendingTamperAlerts: Flow<List<CurboxPendingAlert>>
    val alertOnAdditions: Flow<Boolean>
    val baselineResetNeedsFriction: Flow<Boolean>

    suspend fun setSelectedPackageName(packageName: String?)
    suspend fun saveBaseline(baseline: CurboxBaseline?)
    suspend fun setAlertOnAdditions(enabled: Boolean)
    suspend fun appendTamperAlert(alert: CurboxPendingAlert)
    suspend fun enqueueSyntheticAlert(alert: CurboxPendingAlert)
    suspend fun dismissAlert(alertId: String)
    suspend fun clearSyntheticAlerts(): Int
}
