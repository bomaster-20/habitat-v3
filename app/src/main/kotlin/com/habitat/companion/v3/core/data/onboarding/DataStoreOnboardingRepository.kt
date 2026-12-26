package com.habitat.companion.v3.core.data.onboarding

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.onboarding.CelebrationEventKind
import com.habitat.companion.v3.core.domain.onboarding.CelebrationStyle
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.OnboardingActivationResult
import com.habitat.companion.v3.core.domain.onboarding.OnboardingEngine
import com.habitat.companion.v3.core.domain.onboarding.OnboardingReplayRequest
import com.habitat.companion.v3.core.domain.onboarding.OnboardingState
import com.habitat.companion.v3.core.domain.onboarding.PendingCelebration
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val Context.habitatOnboardingDataStore by preferencesDataStore(name = "habitat_onboarding")

/**
 * Dedicated DataStore repository for Wave 1C onboarding, celebration, and synergy-unlock state.
 * Synthetic Dev Lab celebrations stay strictly in memory so they never pollute persisted records.
 */
class DataStoreOnboardingRepository(
    private val context: Context
) : OnboardingRepository {

    private object Keys {
        val INITIALIZED = booleanPreferencesKey("onboarding_initialized")
        val ENABLED_MODULES = stringSetPreferencesKey("enabled_modules")
        val INTRO_SEEN_MODULES = stringSetPreferencesKey("intro_seen_modules")
        val CELEBRATION_SHOWN_IDS = stringSetPreferencesKey("celebration_shown_ids")
        val UNLOCKED_SYNERGY_IDS = stringSetPreferencesKey("unlocked_synergy_ids")
        val CELEBRATION_STYLE = stringPreferencesKey("celebration_style")
        val CURBOX_THEME_PROMPT_DISMISSED = booleanPreferencesKey("curbox_main_theme_prompt_dismissed")
        val PENDING_CELEBRATIONS_JSON = stringPreferencesKey("pending_celebrations_json")
        val HAS_COMPLETED_SETUP = booleanPreferencesKey("has_completed_setup")
        val HAS_COMPLETED_WALKTHROUGH = booleanPreferencesKey("has_completed_walkthrough")
        val PENDING_REPLAY_REQUEST = stringPreferencesKey("pending_replay_request")
    }

    private val mutex = Mutex()
    private val syntheticQueue = MutableStateFlow<List<PendingCelebration>>(emptyList())

    override val state: Flow<OnboardingState> = combine(
        context.habitatOnboardingDataStore.data,
        syntheticQueue
    ) { prefs, devQueue ->
        val initialized = prefs[Keys.INITIALIZED] ?: false
        val enabled = if (!initialized) {
            HabitatModuleId.DEFAULT_ENABLED_MODULES
        } else {
            prefs[Keys.ENABLED_MODULES].orEmpty()
                .mapNotNull { name -> HabitatModuleId.entries.firstOrNull { it.name == name } }
                .toSet()
        }
        val introSeen = prefs[Keys.INTRO_SEEN_MODULES].orEmpty()
            .mapNotNull { name -> HabitatModuleId.entries.firstOrNull { it.name == name } }
            .toSet()
        val shownIds = prefs[Keys.CELEBRATION_SHOWN_IDS].orEmpty()
        val unlockedSynergies = prefs[Keys.UNLOCKED_SYNERGY_IDS].orEmpty()
            .mapNotNull { name -> SynergyId.entries.firstOrNull { it.name == name } }
            .toSet()
        val style = prefs[Keys.CELEBRATION_STYLE]?.let { raw ->
            CelebrationStyle.entries.firstOrNull { it.name == raw }
        } ?: CelebrationStyle.EXPRESSIVE_MASCOT
        val promptDismissed = prefs[Keys.CURBOX_THEME_PROMPT_DISMISSED] ?: false
        val persistedQueue = decodePendingQueue(prefs[Keys.PENDING_CELEBRATIONS_JSON])
        val hasCompletedSetup = prefs[Keys.HAS_COMPLETED_SETUP] ?: false
        val hasCompletedWalkthrough = prefs[Keys.HAS_COMPLETED_WALKTHROUGH] ?: false
        val replayRequest = prefs[Keys.PENDING_REPLAY_REQUEST]?.let { raw ->
            OnboardingReplayRequest.entries.firstOrNull { it.name == raw }
        } ?: OnboardingReplayRequest.NONE

        OnboardingState(
            enabledModules = enabled,
            introSeenModules = introSeen,
            celebrationShownIds = shownIds,
            unlockedSynergyIds = unlockedSynergies,
            celebrationStyle = style,
            pendingCelebrationQueue = persistedQueue + devQueue,
            curboxMainThemePromptDismissed = promptDismissed,
            hasCompletedSetup = hasCompletedSetup,
            hasCompletedWalkthrough = hasCompletedWalkthrough,
            pendingReplayRequest = replayRequest
        )
    }.flowOn(Dispatchers.Default)

    override suspend fun activateModule(
        moduleId: HabitatModuleId,
        nowEpochMs: Long
    ): OnboardingActivationResult = mutex.withLock {
        val current = readPersistedState()
        val result = OnboardingEngine.activateModule(current, moduleId, nowEpochMs)
        writePersistedState(result.updatedState)
        result
    }

    override suspend fun setModuleEnabled(
        moduleId: HabitatModuleId,
        enabled: Boolean,
        nowEpochMs: Long
    ) {
        if (enabled) {
            activateModule(moduleId, nowEpochMs)
        } else {
            mutex.withLock {
                val current = readPersistedState()
                writePersistedState(current.copy(enabledModules = current.enabledModules - moduleId))
            }
        }
    }

    override suspend fun markIntroSeen(moduleId: HabitatModuleId) {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(OnboardingEngine.markIntroSeen(current, moduleId))
        }
    }

    override suspend fun acknowledgeCelebration(celebrationId: String) {
        // First clear if present in the in-memory synthetic queue.
        var removedSynthetic = false
        syntheticQueue.update { list ->
            val filtered = list.filterNot { it.id == celebrationId }
            removedSynthetic = filtered.size != list.size
            filtered
        }
        if (removedSynthetic) return

        mutex.withLock {
            val current = readPersistedState()
            val updated = OnboardingEngine.acknowledgeCelebration(current, celebrationId)
            writePersistedState(updated)
        }
    }

    override suspend fun setCelebrationStyle(style: CelebrationStyle) {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(current.copy(celebrationStyle = style))
        }
    }

    override suspend fun setCurboxMainThemePromptDismissed(dismissed: Boolean) {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(current.copy(curboxMainThemePromptDismissed = dismissed))
        }
    }

    override suspend fun enqueueRpgCelebration(
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        nowEpochMs: Long,
        id: String,
        isSyntheticDev: Boolean
    ) {
        if (isSyntheticDev) {
            enqueueSyntheticCelebration(
                kind = kind,
                title = title,
                subtitle = subtitle,
                nowEpochMs = nowEpochMs,
                id = id
            )
            return
        }
        mutex.withLock {
            val current = readPersistedState()
            val updated = OnboardingEngine.enqueueRpgCelebration(
                state = current,
                kind = kind,
                title = title,
                subtitle = subtitle,
                nowEpochMs = nowEpochMs,
                id = id,
                isSyntheticDev = false
            )
            writePersistedState(updated)
        }
    }

    override suspend fun enqueueSyntheticCelebration(
        kind: CelebrationEventKind,
        title: String,
        subtitle: String,
        moduleId: HabitatModuleId?,
        synergyId: SynergyId?,
        nowEpochMs: Long,
        id: String
    ) {
        val currentStyle = readPersistedState().celebrationStyle
        val cel = PendingCelebration(
            id = id,
            kind = kind,
            title = title,
            subtitle = subtitle,
            moduleId = moduleId,
            synergyId = synergyId,
            styleSnapshot = currentStyle,
            oneTime = false,
            isSyntheticDev = true,
            enqueuedAtEpochMs = nowEpochMs
        )
        syntheticQueue.update { it + cel }
    }

    override suspend fun resetSyntheticCelebrations(): Int {
        var count = 0
        syntheticQueue.update { list ->
            count = list.size
            emptyList()
        }
        return count
    }

    override suspend fun requestSetupReplay() {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(OnboardingEngine.requestSetupReplay(current))
        }
    }

    override suspend fun requestWalkthroughReplay() {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(OnboardingEngine.requestWalkthroughReplay(current))
        }
    }

    override suspend fun clearReplayRequest() {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(OnboardingEngine.clearReplayRequest(current))
        }
    }

    override suspend fun setSetupCompleted(completed: Boolean) {
        mutex.withLock {
            val current = readPersistedState()
            val nextReplay = if (completed && current.pendingReplayRequest == OnboardingReplayRequest.SETUP) {
                OnboardingReplayRequest.NONE
            } else {
                current.pendingReplayRequest
            }
            writePersistedState(
                current.copy(
                    hasCompletedSetup = completed,
                    pendingReplayRequest = nextReplay
                )
            )
        }
    }

    override suspend fun setWalkthroughCompleted(completed: Boolean) {
        mutex.withLock {
            val current = readPersistedState()
            val nextReplay = if (completed && current.pendingReplayRequest == OnboardingReplayRequest.WALKTHROUGH) {
                OnboardingReplayRequest.NONE
            } else {
                current.pendingReplayRequest
            }
            writePersistedState(
                current.copy(
                    hasCompletedWalkthrough = completed,
                    pendingReplayRequest = nextReplay
                )
            )
        }
    }

    override suspend fun resetReplayFlagsOnly() {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(OnboardingEngine.resetReplayFlagsOnly(current))
        }
    }

    override suspend fun replaceFromBackup(restored: OnboardingState) {
        mutex.withLock {
            val current = readPersistedState()
            writePersistedState(
                restored.copy(
                    pendingCelebrationQueue = restored.pendingCelebrationQueue.filterNot { it.isSyntheticDev },
                    hasCompletedSetup = restored.hasCompletedSetup || current.hasCompletedSetup,
                    hasCompletedWalkthrough = restored.hasCompletedWalkthrough || current.hasCompletedWalkthrough,
                    pendingReplayRequest = OnboardingReplayRequest.NONE
                )
            )
        }
    }

    private suspend fun readPersistedState(): OnboardingState {
        val prefs = context.habitatOnboardingDataStore.data.first()
        val initialized = prefs[Keys.INITIALIZED] ?: false
        val enabled = if (!initialized) {
            HabitatModuleId.DEFAULT_ENABLED_MODULES
        } else {
            prefs[Keys.ENABLED_MODULES].orEmpty()
                .mapNotNull { name -> HabitatModuleId.entries.firstOrNull { it.name == name } }
                .toSet()
        }
        val introSeen = prefs[Keys.INTRO_SEEN_MODULES].orEmpty()
            .mapNotNull { name -> HabitatModuleId.entries.firstOrNull { it.name == name } }
            .toSet()
        val shownIds = prefs[Keys.CELEBRATION_SHOWN_IDS].orEmpty()
        val unlockedSynergies = prefs[Keys.UNLOCKED_SYNERGY_IDS].orEmpty()
            .mapNotNull { name -> SynergyId.entries.firstOrNull { it.name == name } }
            .toSet()
        val style = prefs[Keys.CELEBRATION_STYLE]?.let { raw ->
            CelebrationStyle.entries.firstOrNull { it.name == raw }
        } ?: CelebrationStyle.EXPRESSIVE_MASCOT
        val promptDismissed = prefs[Keys.CURBOX_THEME_PROMPT_DISMISSED] ?: false
        val persistedQueue = decodePendingQueue(prefs[Keys.PENDING_CELEBRATIONS_JSON])
        val hasCompletedSetup = prefs[Keys.HAS_COMPLETED_SETUP] ?: false
        val hasCompletedWalkthrough = prefs[Keys.HAS_COMPLETED_WALKTHROUGH] ?: false
        val replayRequest = prefs[Keys.PENDING_REPLAY_REQUEST]?.let { raw ->
            OnboardingReplayRequest.entries.firstOrNull { it.name == raw }
        } ?: OnboardingReplayRequest.NONE
        return OnboardingState(
            enabledModules = enabled,
            introSeenModules = introSeen,
            celebrationShownIds = shownIds,
            unlockedSynergyIds = unlockedSynergies,
            celebrationStyle = style,
            pendingCelebrationQueue = persistedQueue,
            curboxMainThemePromptDismissed = promptDismissed,
            hasCompletedSetup = hasCompletedSetup,
            hasCompletedWalkthrough = hasCompletedWalkthrough,
            pendingReplayRequest = replayRequest
        )
    }

    private suspend fun writePersistedState(state: OnboardingState) {
        val realQueue = state.pendingCelebrationQueue.filterNot { it.isSyntheticDev }
        context.habitatOnboardingDataStore.edit { prefs ->
            prefs[Keys.INITIALIZED] = true
            prefs[Keys.ENABLED_MODULES] = state.enabledModules.map { it.name }.toSet()
            prefs[Keys.INTRO_SEEN_MODULES] = state.introSeenModules.map { it.name }.toSet()
            prefs[Keys.CELEBRATION_SHOWN_IDS] = state.celebrationShownIds
            prefs[Keys.UNLOCKED_SYNERGY_IDS] = state.unlockedSynergyIds.map { it.name }.toSet()
            prefs[Keys.CELEBRATION_STYLE] = state.celebrationStyle.name
            prefs[Keys.CURBOX_THEME_PROMPT_DISMISSED] = state.curboxMainThemePromptDismissed
            prefs[Keys.PENDING_CELEBRATIONS_JSON] = encodePendingQueue(realQueue)
            prefs[Keys.HAS_COMPLETED_SETUP] = state.hasCompletedSetup
            prefs[Keys.HAS_COMPLETED_WALKTHROUGH] = state.hasCompletedWalkthrough
            prefs[Keys.PENDING_REPLAY_REQUEST] = state.pendingReplayRequest.name
        }
    }

    private fun encodePendingQueue(items: List<PendingCelebration>): String {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("kind", item.kind.name)
            obj.put("title", item.title)
            obj.put("subtitle", item.subtitle)
            item.moduleId?.let { obj.put("moduleId", it.name) }
            item.synergyId?.let { obj.put("synergyId", it.name) }
            obj.put("styleSnapshot", item.styleSnapshot.name)
            obj.put("oneTime", item.oneTime)
            obj.put("enqueuedAtEpochMs", item.enqueuedAtEpochMs)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodePendingQueue(raw: String?): List<PendingCelebration> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kind = CelebrationEventKind.entries.firstOrNull {
                        it.name == obj.optString("kind")
                    } ?: continue
                    val style = CelebrationStyle.entries.firstOrNull {
                        it.name == obj.optString("styleSnapshot")
                    } ?: CelebrationStyle.EXPRESSIVE_MASCOT
                    val moduleId = obj.optString("moduleId").takeIf { it.isNotBlank() }?.let { m ->
                        HabitatModuleId.entries.firstOrNull { it.name == m }
                    }
                    val synergyId = obj.optString("synergyId").takeIf { it.isNotBlank() }?.let { s ->
                        SynergyId.entries.firstOrNull { it.name == s }
                    }
                    add(
                        PendingCelebration(
                            id = obj.getString("id"),
                            kind = kind,
                            title = obj.optString("title", ""),
                            subtitle = obj.optString("subtitle", ""),
                            moduleId = moduleId,
                            synergyId = synergyId,
                            styleSnapshot = style,
                            oneTime = obj.optBoolean("oneTime", true),
                            isSyntheticDev = false,
                            enqueuedAtEpochMs = obj.optLong("enqueuedAtEpochMs", 0L)
                        )
                    )
                }
            }
        }.getOrElse { err ->
            Log.w(TAG, "Failed to decode pending_celebrations_json; returning empty list", err)
            emptyList()
        }
    }

    private companion object {
        const val TAG = "OnboardingRepo"
    }
}
