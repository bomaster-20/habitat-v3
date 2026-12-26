package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatRpgSkillsDataStore by preferencesDataStore(name = "habitat_rpg_skills")

/**
 * DataStore-backed implementation of [SkillTreePreferencesStore] using pure-Kotlin
 * `kotlinx.serialization.json` (zero `org.json`). Keeps `HabitatDatabase` frozen at v6.
 */
class DataStoreSkillTreePreferencesStore(
    private val context: Context
) : SkillTreePreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("skills_config_json")
        val UNLOCKED_NODE_IDS_JSON = stringPreferencesKey("skills_unlocked_node_ids_json")
        val RESPEC_COUNT = intPreferencesKey("skills_respec_count")
        val LAST_UPDATED_EPOCH_MS = longPreferencesKey("skills_last_updated_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(SkillTreePersistedState())
    override val syntheticState: StateFlow<SkillTreePersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<SkillTreePersistedState> = context.habitatRpgSkillsDataStore.data.map { prefs ->
        decodeState(
            configRaw = prefs[Keys.CONFIG_JSON],
            unlockedRaw = prefs[Keys.UNLOCKED_NODE_IDS_JSON],
            respecCount = prefs[Keys.RESPEC_COUNT] ?: 0,
            lastUpdated = prefs[Keys.LAST_UPDATED_EPOCH_MS]
        )
    }

    override suspend fun currentState(): SkillTreePersistedState = state.first()

    override suspend fun updateConfig(config: SkillTreeConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgSkillsDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(SkillTreeConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(nextRaw)
        }
        output
    }

    override suspend fun resetSkillTreeProgress() {
        writeMutex.withLock {
            val current = currentState()
            writeStateLocked(SkillTreePersistedState(config = current.config.sanitized()))
        }
    }

    override suspend fun replaceFromBackup(restored: SkillTreePersistedState) {
        writeMutex.withLock {
            writeStateLocked(restored)
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (SkillTreePersistedState) -> Pair<SkillTreePersistedState, T>
    ): T = syntheticMutex.withLock {
        val (nextRaw, output) = transform(_syntheticState.value)
        _syntheticState.value = nextRaw.copy(
            config = nextRaw.config.sanitized(),
            respecCount = nextRaw.respecCount.coerceAtLeast(0)
        )
        output
    }

    override suspend fun clearSyntheticSkillTreeState(): Int = syntheticMutex.withLock {
        val hadData = _syntheticState.value.unlockedNodeIds.isNotEmpty() || _syntheticState.value.respecCount > 0
        _syntheticState.value = SkillTreePersistedState()
        if (hadData) 1 else 0
    }

    private suspend fun writeStateLocked(raw: SkillTreePersistedState) {
        val cleanConfig = raw.config.sanitized()
        val cleanUnlocked = raw.unlockedNodeIds.map { it.trim() }.filter { it.isNotEmpty() }.sorted()
        val cleanRespec = raw.respecCount.coerceAtLeast(0)
        context.habitatRpgSkillsDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(SkillTreeConfig.serializer(), cleanConfig)
            prefs[Keys.UNLOCKED_NODE_IDS_JSON] = json.encodeToString(stringListSerializer, cleanUnlocked)
            prefs[Keys.RESPEC_COUNT] = cleanRespec
            if (raw.lastUpdatedEpochMs != null) {
                prefs[Keys.LAST_UPDATED_EPOCH_MS] = raw.lastUpdatedEpochMs
            } else {
                prefs.remove(Keys.LAST_UPDATED_EPOCH_MS)
            }
        }
    }

    private fun decodeState(
        configRaw: String?,
        unlockedRaw: String?,
        respecCount: Int,
        lastUpdated: Long?
    ): SkillTreePersistedState {
        val config = configRaw?.let {
            runCatching { json.decodeFromString(SkillTreeConfig.serializer(), it).sanitized() }.getOrNull()
        } ?: SkillTreeConfig()
        val unlocked = unlockedRaw?.let {
            runCatching { json.decodeFromString(stringListSerializer, it).toSet() }.getOrNull()
        } ?: emptySet()
        return SkillTreePersistedState(
            config = config,
            unlockedNodeIds = unlocked,
            respecCount = respecCount.coerceAtLeast(0),
            lastUpdatedEpochMs = lastUpdated
        )
    }
}
