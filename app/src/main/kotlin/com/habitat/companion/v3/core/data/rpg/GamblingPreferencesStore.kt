package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.gambling.BlackjackHandState
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class GamblingPersistedState(
    val config: GamblingConfig = GamblingConfig(),
    val pausedUntilEpochMs: Long? = null,
    val dailyCounters: GamblingDailyCounters = GamblingDailyCounters(),
    val activeBlackjackHand: BlackjackHandState? = null,
    val recentHistory: List<GamblingRoundRecord> = emptyList(),
    val seenRequestIds: Set<String> = emptySet(),
    val lifetimeRounds: Int = 0,
    val lifetimeWins: Int = 0,
    val lifetimeLosses: Int = 0,
    val lifetimePushes: Int = 0,
    val lifetimeNetGoldDelta: Int = 0,
    val lifetimeNetMinutesDelta: Int = 0,
    val roundsByMode: Map<GamblingMode, Int> = emptyMap(),
    val lastUpdatedEpochMs: Long? = null
)

interface GamblingPreferencesStore {
    val state: Flow<GamblingPersistedState>
    val syntheticState: StateFlow<GamblingPersistedState>

    suspend fun currentState(): GamblingPersistedState
    suspend fun updateConfig(config: GamblingConfig)

    suspend fun <T> mutateAtomically(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T

    /**
     * Resets stats/history/active-hand while preserving config and any active self-exclusion pause.
     */
    suspend fun resetGamblingStats()

    suspend fun replaceFromBackup(restored: GamblingPersistedState)

    suspend fun <T> mutateSynthetic(
        transform: (GamblingPersistedState) -> Pair<GamblingPersistedState, T>
    ): T

    suspend fun clearSyntheticGamblingState(): Int

    companion object {
        const val MAX_HISTORY_ENTRIES = 50
        const val MAX_SEEN_REQUEST_IDS = 500
    }
}
