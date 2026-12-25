package com.habitat.companion.v3.integration.curbox

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.curbox.CurboxBaseline
import com.habitat.companion.v3.core.domain.curbox.CurboxPendingAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.habitatCurboxDataStore by preferencesDataStore(name = "habitat_curbox")

/**
 * Dedicated `habitat_curbox` DataStore store keeping HabitatDatabase frozen at v6.
 * Synthetic Dev Lab alerts stay strictly in memory so cleanup never touches real alerts.
 */
class DataStoreCurboxPreferencesStore(
    private val context: Context
) : CurboxPreferencesStore {

    private object Keys {
        val SELECTED_PACKAGE_NAME = stringPreferencesKey("selected_package_name")
        val LAST_BASELINE_JSON = stringPreferencesKey("last_baseline_json")
        val PENDING_ALERTS_JSON = stringPreferencesKey("pending_tamper_alerts_json")
        val ALERT_ON_ADDITIONS = booleanPreferencesKey("alert_on_additions")
        val BASELINE_RESET_NEEDS_FRICTION = booleanPreferencesKey("baseline_reset_needs_friction")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val syntheticAlerts = MutableStateFlow<List<CurboxPendingAlert>>(emptyList())

    override val selectedPackageName: Flow<String?> =
        context.habitatCurboxDataStore.data.map { prefs ->
            prefs[Keys.SELECTED_PACKAGE_NAME]?.takeIf { it.isNotBlank() }
        }

    override val lastBaseline: Flow<CurboxBaseline?> =
        context.habitatCurboxDataStore.data.map { prefs ->
            decodeBaseline(prefs[Keys.LAST_BASELINE_JSON])
        }

    override val pendingTamperAlerts: Flow<List<CurboxPendingAlert>> = combine(
        context.habitatCurboxDataStore.data,
        syntheticAlerts
    ) { prefs, devAlerts ->
        decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON]) + devAlerts
    }

    override val alertOnAdditions: Flow<Boolean> =
        context.habitatCurboxDataStore.data.map { prefs ->
            prefs[Keys.ALERT_ON_ADDITIONS] ?: false
        }

    override val baselineResetNeedsFriction: Flow<Boolean> =
        context.habitatCurboxDataStore.data.map { prefs ->
            prefs[Keys.BASELINE_RESET_NEEDS_FRICTION] ?: true
        }

    override suspend fun setSelectedPackageName(packageName: String?) {
        context.habitatCurboxDataStore.edit { prefs ->
            val cleaned = packageName?.trim().orEmpty()
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.SELECTED_PACKAGE_NAME)
            } else {
                prefs[Keys.SELECTED_PACKAGE_NAME] = cleaned
            }
        }
    }

    override suspend fun saveBaseline(baseline: CurboxBaseline?) {
        context.habitatCurboxDataStore.edit { prefs ->
            if (baseline == null) {
                prefs.remove(Keys.LAST_BASELINE_JSON)
            } else {
                prefs[Keys.LAST_BASELINE_JSON] = json.encodeToString(baseline)
            }
        }
    }

    override suspend fun setAlertOnAdditions(enabled: Boolean) {
        context.habitatCurboxDataStore.edit { prefs ->
            prefs[Keys.ALERT_ON_ADDITIONS] = enabled
        }
    }

    override suspend fun appendTamperAlert(alert: CurboxPendingAlert) {
        if (alert.isSyntheticDev) {
            enqueueSyntheticAlert(alert)
            return
        }
        mutex.withLock {
            context.habitatCurboxDataStore.edit { prefs ->
                val existing = decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON])
                val updated = (existing.filterNot { it.id == alert.id } + alert)
                    .takeLast(MAX_PERSISTED_ALERTS)
                prefs[Keys.PENDING_ALERTS_JSON] = json.encodeToString(updated)
            }
        }
    }

    override suspend fun enqueueSyntheticAlert(alert: CurboxPendingAlert) {
        syntheticAlerts.update { current ->
            (current.filterNot { it.id == alert.id } + alert.copy(isSyntheticDev = true))
                .takeLast(MAX_PERSISTED_ALERTS)
        }
    }

    override suspend fun dismissAlert(alertId: String) {
        var removedSynthetic = false
        syntheticAlerts.update { current ->
            val next = current.filterNot { it.id == alertId }
            removedSynthetic = next.size != current.size
            next
        }
        if (removedSynthetic) return
        mutex.withLock {
            context.habitatCurboxDataStore.edit { prefs ->
                val existing = decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON])
                val updated = existing.map { alert ->
                    if (alert.id == alertId) alert.copy(dismissed = true) else alert
                }
                prefs[Keys.PENDING_ALERTS_JSON] = json.encodeToString(updated)
            }
        }
    }

    override suspend fun clearSyntheticAlerts(): Int {
        var count = 0
        syntheticAlerts.update { current ->
            count = current.size
            emptyList()
        }
        return count
    }

    private fun decodeBaseline(raw: String?): CurboxBaseline? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<CurboxBaseline>(raw) }.getOrNull()
    }

    private fun decodeAlerts(raw: String?): List<CurboxPendingAlert> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<CurboxPendingAlert>>(raw) }
            .getOrDefault(emptyList())
    }

    private companion object {
        const val MAX_PERSISTED_ALERTS = 50
    }
}
