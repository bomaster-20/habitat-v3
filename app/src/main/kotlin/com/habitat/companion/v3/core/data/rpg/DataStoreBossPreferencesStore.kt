package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.ActiveBossState
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.BossDamageRecord
import com.habitat.companion.v3.core.domain.rpg.BossEngine
import com.habitat.companion.v3.core.domain.rpg.BossStoryPack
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

private val Context.habitatRpgBossDataStore by preferencesDataStore(name = "habitat_rpg_boss")

/**
 * DataStore-backed implementation of [BossPreferencesStore] using pure-Kotlin
 * `kotlinx.serialization.json` (zero `org.json`). Keeps `HabitatDatabase` frozen at v6
 * and `habitat_rpg` untouched.
 */
class DataStoreBossPreferencesStore(
    private val context: Context
) : BossPreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("boss_config_json")
        val CUSTOM_PACK_JSON = stringPreferencesKey("boss_custom_story_pack_json")
        val ACTIVE_BOSS_JSON = stringPreferencesKey("boss_active_state_json")
        val DEFEATED_IDS_JSON = stringPreferencesKey("boss_defeated_ids_json")
        val PRESTIGE_CYCLE = intPreferencesKey("boss_prestige_cycle")
        val LAST_RETALIATION_DATE_ISO = stringPreferencesKey("boss_last_retaliation_date_iso")
        val RECENT_DAMAGE_LOG_JSON = stringPreferencesKey("boss_recent_damage_log_json")
        val SEEN_DAMAGE_REFS_JSON = stringPreferencesKey("boss_seen_damage_refs_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val damageLogSerializer = ListSerializer(BossDamageRecord.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(BossPersistedState())
    override val syntheticState: StateFlow<BossPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<BossPersistedState> = context.habitatRpgBossDataStore.data.map { prefs ->
        decodeState(
            configRaw = prefs[Keys.CONFIG_JSON],
            customPackRaw = prefs[Keys.CUSTOM_PACK_JSON],
            activeBossRaw = prefs[Keys.ACTIVE_BOSS_JSON],
            defeatedRaw = prefs[Keys.DEFEATED_IDS_JSON],
            prestigeCycle = prefs[Keys.PRESTIGE_CYCLE] ?: 0,
            lastRetaliationDateIso = prefs[Keys.LAST_RETALIATION_DATE_ISO],
            damageLogRaw = prefs[Keys.RECENT_DAMAGE_LOG_JSON],
            seenRefsRaw = prefs[Keys.SEEN_DAMAGE_REFS_JSON]
        )
    }

    override suspend fun currentState(): BossPersistedState = state.first()

    override suspend fun updateConfig(config: BossConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgBossDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(BossConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (BossPersistedState) -> Pair<BossPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetBossProgress(nowEpochMs: Long) {
        writeMutex.withLock {
            val current = currentState()
            val resetActive = BossEngine.initializeRoster(
                pack = current.effectivePack(),
                nowEpochMs = nowEpochMs,
                prestigeCycle = 0,
                config = current.config
            )
            writeStateLocked(
                BossPersistedState(
                    config = current.config,
                    customStoryPack = current.customStoryPack,
                    activeBossState = resetActive,
                    defeatedBossIds = emptySet(),
                    prestigeCycle = 0,
                    lastRetaliationDateIso = null,
                    recentDamageLog = emptyList(),
                    seenDamageRefs = emptySet()
                )
            )
        }
    }

    override suspend fun replaceFromBackup(restored: BossPersistedState) {
        writeMutex.withLock {
            writeStateLocked(boundState(restored))
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (BossPersistedState) -> Pair<BossPersistedState, T>
    ): T = syntheticMutex.withLock {
        val current = _syntheticState.value
        val (nextRaw, output) = transform(current)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticBossState(): Int = syntheticMutex.withLock {
        val current = _syntheticState.value
        val count = current.recentDamageLog.size +
            (if (current.activeBossState != null) 1 else 0) +
            (if (current.customStoryPack != null) 1 else 0)
        _syntheticState.value = BossPersistedState()
        count
    }

    private fun boundState(raw: BossPersistedState): BossPersistedState {
        val cleanRefs = LinkedHashSet<String>()
        raw.seenDamageRefs.forEach { ref ->
            val trimmed = ref.trim()
            if (trimmed.isNotEmpty()) cleanRefs.add(trimmed)
        }
        while (cleanRefs.size > BossPreferencesStore.MAX_SEEN_DAMAGE_REFS) {
            cleanRefs.remove(cleanRefs.first())
        }
        return raw.copy(
            config = raw.config.sanitized(),
            prestigeCycle = raw.prestigeCycle.coerceAtLeast(0),
            recentDamageLog = raw.recentDamageLog.takeLast(BossPreferencesStore.MAX_RECENT_DAMAGE_LOG),
            seenDamageRefs = cleanRefs
        )
    }

    private suspend fun writeStateLocked(state: BossPersistedState) {
        context.habitatRpgBossDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(BossConfig.serializer(), state.config)
            if (state.customStoryPack != null) {
                prefs[Keys.CUSTOM_PACK_JSON] = json.encodeToString(BossStoryPack.serializer(), state.customStoryPack)
            } else {
                prefs.remove(Keys.CUSTOM_PACK_JSON)
            }
            if (state.activeBossState != null) {
                prefs[Keys.ACTIVE_BOSS_JSON] = json.encodeToString(ActiveBossState.serializer(), state.activeBossState)
            } else {
                prefs.remove(Keys.ACTIVE_BOSS_JSON)
            }
            prefs[Keys.DEFEATED_IDS_JSON] = json.encodeToString(stringListSerializer, state.defeatedBossIds.toList())
            prefs[Keys.PRESTIGE_CYCLE] = state.prestigeCycle
            if (state.lastRetaliationDateIso != null) {
                prefs[Keys.LAST_RETALIATION_DATE_ISO] = state.lastRetaliationDateIso
            } else {
                prefs.remove(Keys.LAST_RETALIATION_DATE_ISO)
            }
            prefs[Keys.RECENT_DAMAGE_LOG_JSON] = json.encodeToString(damageLogSerializer, state.recentDamageLog)
            prefs[Keys.SEEN_DAMAGE_REFS_JSON] = json.encodeToString(stringListSerializer, state.seenDamageRefs.toList())
        }
    }

    private fun decodeState(
        configRaw: String?,
        customPackRaw: String?,
        activeBossRaw: String?,
        defeatedRaw: String?,
        prestigeCycle: Int,
        lastRetaliationDateIso: String?,
        damageLogRaw: String?,
        seenRefsRaw: String?
    ): BossPersistedState {
        val config = configRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(BossConfig.serializer(), it).sanitized() }.getOrNull()
        } ?: BossConfig()
        val pack = customPackRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(BossStoryPack.serializer(), it) }.getOrNull()
        }
        val activeBoss = activeBossRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(ActiveBossState.serializer(), it) }.getOrNull()
        }
        val defeatedIds = defeatedRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(stringListSerializer, it).toSet() }.getOrNull()
        } ?: emptySet()
        val damageLog = damageLogRaw?.takeIf { it.isNotBlank() }?.let {
            runCatching { json.decodeFromString(damageLogSerializer, it) }.getOrNull()
        } ?: emptyList()
        val seenRefs = seenRefsRaw?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                LinkedHashSet<String>().apply {
                    json.decodeFromString(stringListSerializer, raw).forEach { if (it.isNotBlank()) add(it) }
                }
            }.getOrNull()
        } ?: emptySet()
        return BossPersistedState(
            config = config,
            customStoryPack = pack,
            activeBossState = activeBoss,
            defeatedBossIds = defeatedIds,
            prestigeCycle = prestigeCycle.coerceAtLeast(0),
            lastRetaliationDateIso = lastRetaliationDateIso?.takeIf { it.isNotBlank() },
            recentDamageLog = damageLog,
            seenDamageRefs = seenRefs
        )
    }
}
