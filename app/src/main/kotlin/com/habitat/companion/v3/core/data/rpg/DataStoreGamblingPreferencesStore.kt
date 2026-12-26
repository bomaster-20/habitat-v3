package com.habitat.companion.v3.core.data.rpg

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackHandState
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.habitatRpgGamblingDataStore by preferencesDataStore(name = "habitat_rpg_gambling")

/**
 * Isolated `habitat_rpg_gambling` DataStore backed by `kotlinx.serialization.json`.
 * Keeps `HabitatDatabase` frozen at v6 and all prior RPG DataStores untouched.
 */
class DataStoreGamblingPreferencesStore(
    private val context: Context
) : GamblingPreferencesStore {

    private object Keys {
        val CONFIG_JSON = stringPreferencesKey("gambling_config_json")
        val PAUSED_UNTIL_EPOCH_MS = longPreferencesKey("gambling_paused_until_epoch_ms")
        val DAILY_COUNTERS_JSON = stringPreferencesKey("gambling_daily_counters_json")
        val ACTIVE_BLACKJACK_JSON = stringPreferencesKey("gambling_active_blackjack_json")
        val RECENT_HISTORY_JSON = stringPreferencesKey("gambling_recent_history_json")
        val SEEN_REQUEST_IDS_JSON = stringPreferencesKey("gambling_seen_request_ids_json")
        val LIFETIME_ROUNDS = intPreferencesKey("gambling_lifetime_rounds")
        val LIFETIME_WINS = intPreferencesKey("gambling_lifetime_wins")
        val LIFETIME_LOSSES = intPreferencesKey("gambling_lifetime_losses")
        val LIFETIME_PUSHES = intPreferencesKey("gambling_lifetime_pushes")
        val LIFETIME_NET_GOLD = intPreferencesKey("gambling_lifetime_net_gold")
        val LIFETIME_NET_MINUTES = intPreferencesKey("gambling_lifetime_net_minutes")
        val ROUNDS_BY_MODE_JSON = stringPreferencesKey("gambling_rounds_by_mode_json")
        val LAST_UPDATED_EPOCH_MS = longPreferencesKey("gambling_last_updated_epoch_ms")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val historySerializer = ListSerializer(GamblingRoundRecord.serializer())
    private val stringListSerializer = ListSerializer(String.serializer())
    private val roundsByModeSerializer = MapSerializer(GamblingMode.serializer(), Int.serializer())

    private val writeMutex = Mutex()
    private val syntheticMutex = Mutex()
    private val _syntheticState = MutableStateFlow(GamblingPersistedState())
    override val syntheticState: StateFlow<GamblingPersistedState> = _syntheticState.asStateFlow()

    override val state: Flow<GamblingPersistedState> = context.habitatRpgGamblingDataStore.data.map { prefs ->
        GamblingPersistedState(
            config = prefs[Keys.CONFIG_JSON]?.let {
                runCatching { json.decodeFromString(GamblingConfig.serializer(), it).sanitized() }.getOrNull()
            } ?: GamblingConfig(),
            pausedUntilEpochMs = prefs[Keys.PAUSED_UNTIL_EPOCH_MS],
            dailyCounters = prefs[Keys.DAILY_COUNTERS_JSON]?.let {
                runCatching { json.decodeFromString(GamblingDailyCounters.serializer(), it) }.getOrNull()
            } ?: GamblingDailyCounters(),
            activeBlackjackHand = prefs[Keys.ACTIVE_BLACKJACK_JSON]?.let {
                runCatching { json.decodeFromString(BlackjackHandState.serializer(), it) }.getOrNull()
            },
            recentHistory = prefs[Keys.RECENT_HISTORY_JSON]?.let {
                runCatching { json.decodeFromString(historySerializer, it) }.getOrNull()
            } ?: emptyList(),
            seenRequestIds = prefs[Keys.SEEN_REQUEST_IDS_JSON]?.let {
                runCatching { json.decodeFromString(stringListSerializer, it).toSet() }.getOrNull()
            } ?: emptySet(),
            lifetimeRounds = (prefs[Keys.LIFETIME_ROUNDS] ?: 0).coerceAtLeast(0),
            lifetimeWins = (prefs[Keys.LIFETIME_WINS] ?: 0).coerceAtLeast(0),
            lifetimeLosses = (prefs[Keys.LIFETIME_LOSSES] ?: 0).coerceAtLeast(0),
            lifetimePushes = (prefs[Keys.LIFETIME_PUSHES] ?: 0).coerceAtLeast(0),
            lifetimeNetGoldDelta = prefs[Keys.LIFETIME_NET_GOLD] ?: 0,
            lifetimeNetMinutesDelta = prefs[Keys.LIFETIME_NET_MINUTES] ?: 0,
            roundsByMode = prefs[Keys.ROUNDS_BY_MODE_JSON]?.let {
                runCatching { json.decodeFromString(roundsByModeSerializer, it) }.getOrNull()
            } ?: emptyMap(),
            lastUpdatedEpochMs = prefs[Keys.LAST_UPDATED_EPOCH_MS]
        )
    }

    override suspend fun currentState(): GamblingPersistedState = state.first()

    override suspend fun updateConfig(config: GamblingConfig) {
        val clean = config.sanitized()
        writeMutex.withLock {
            context.habitatRpgGamblingDataStore.edit { prefs ->
                prefs[Keys.CONFIG_JSON] = json.encodeToString(GamblingConfig.serializer(), clean)
            }
        }
    }

    override suspend fun <T> mutateAtomically(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T = writeMutex.withLock {
        val current = currentState()
        val (nextRaw, output) = transform(current)
        if (nextRaw != current) {
            writeStateLocked(boundState(nextRaw))
        }
        output
    }

    override suspend fun resetGamblingStats() {
        writeMutex.withLock {
            val current = currentState()
            // Preserve config and any active self-exclusion pause (never allow bypassing a pause).
            writeStateLocked(
                GamblingPersistedState(
                    config = current.config.sanitized(),
                    pausedUntilEpochMs = current.pausedUntilEpochMs
                )
            )
        }
    }

    override suspend fun replaceFromBackup(restored: GamblingPersistedState) {
        writeMutex.withLock {
            val current = currentState()
            // Keep the stricter (later) self-exclusion pause when restoring backups.
            val mergedPause = listOfNotNull(current.pausedUntilEpochMs, restored.pausedUntilEpochMs).maxOrNull()
            writeStateLocked(
                boundState(
                    restored.copy(
                        pausedUntilEpochMs = mergedPause,
                        recentHistory = restored.recentHistory.filterNot { it.isSyntheticDev },
                        activeBlackjackHand = restored.activeBlackjackHand?.takeUnless { it.isSyntheticDev }
                    )
                )
            )
        }
    }

    override suspend fun <T> mutateSynthetic(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T = syntheticMutex.withLock {
        val (nextRaw, output) = transform(_syntheticState.value)
        _syntheticState.value = boundState(nextRaw)
        output
    }

    override suspend fun clearSyntheticGamblingState(): Int = syntheticMutex.withLock {
        val s = _syntheticState.value
        val hadData = s.lifetimeRounds > 0 || s.recentHistory.isNotEmpty() || s.activeBlackjackHand != null
        _syntheticState.value = GamblingPersistedState()
        if (hadData) 1 else 0
    }

    private fun boundState(raw: GamblingPersistedState): GamblingPersistedState {
        val cleanCfg = raw.config.sanitized()
        val historyLimit = cleanCfg.maxHistoryEntries.coerceAtMost(GamblingPreferencesStore.MAX_HISTORY_ENTRIES)
        val seenLimit = cleanCfg.maxSeenRequestIds.coerceAtMost(GamblingPreferencesStore.MAX_SEEN_REQUEST_IDS)
        return raw.copy(
            config = cleanCfg,
            recentHistory = raw.recentHistory.takeLast(historyLimit),
            seenRequestIds = if (raw.seenRequestIds.size > seenLimit) {
                raw.seenRequestIds.toList().takeLast(seenLimit).toSet()
            } else raw.seenRequestIds,
            lifetimeRounds = raw.lifetimeRounds.coerceAtLeast(0),
            lifetimeWins = raw.lifetimeWins.coerceAtLeast(0),
            lifetimeLosses = raw.lifetimeLosses.coerceAtLeast(0),
            lifetimePushes = raw.lifetimePushes.coerceAtLeast(0),
            roundsByMode = raw.roundsByMode.filterValues { it > 0 }
        )
    }

    private suspend fun writeStateLocked(clean: GamblingPersistedState) {
        context.habitatRpgGamblingDataStore.edit { prefs ->
            prefs[Keys.CONFIG_JSON] = json.encodeToString(GamblingConfig.serializer(), clean.config)
            if (clean.pausedUntilEpochMs != null) {
                prefs[Keys.PAUSED_UNTIL_EPOCH_MS] = clean.pausedUntilEpochMs
            } else {
                prefs.remove(Keys.PAUSED_UNTIL_EPOCH_MS)
            }
            prefs[Keys.DAILY_COUNTERS_JSON] = json.encodeToString(
                GamblingDailyCounters.serializer(),
                clean.dailyCounters
            )
            if (clean.activeBlackjackHand != null) {
                prefs[Keys.ACTIVE_BLACKJACK_JSON] = json.encodeToString(
                    BlackjackHandState.serializer(),
                    clean.activeBlackjackHand
                )
            } else {
                prefs.remove(Keys.ACTIVE_BLACKJACK_JSON)
            }
            prefs[Keys.RECENT_HISTORY_JSON] = json.encodeToString(historySerializer, clean.recentHistory)
            prefs[Keys.SEEN_REQUEST_IDS_JSON] = json.encodeToString(
                stringListSerializer,
                clean.seenRequestIds.toList()
            )
            prefs[Keys.LIFETIME_ROUNDS] = clean.lifetimeRounds
            prefs[Keys.LIFETIME_WINS] = clean.lifetimeWins
            prefs[Keys.LIFETIME_LOSSES] = clean.lifetimeLosses
            prefs[Keys.LIFETIME_PUSHES] = clean.lifetimePushes
            prefs[Keys.LIFETIME_NET_GOLD] = clean.lifetimeNetGoldDelta
            prefs[Keys.LIFETIME_NET_MINUTES] = clean.lifetimeNetMinutesDelta
            prefs[Keys.ROUNDS_BY_MODE_JSON] = json.encodeToString(roundsByModeSerializer, clean.roundsByMode)
            if (clean.lastUpdatedEpochMs != null) {
                prefs[Keys.LAST_UPDATED_EPOCH_MS] = clean.lastUpdatedEpochMs
            } else {
                prefs.remove(Keys.LAST_UPDATED_EPOCH_MS)
            }
        }
    }
}
