package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.RpgAwardResult
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state snapshot backed by the isolated `habitat_rpg` DataStore
 * (keeps `HabitatDatabase` frozen at `version = 6`).
 */
data class RpgPersistedState(
    val rewardConfig: RpgRewardConfig = RpgRewardConfig(),
    val ledgerEntries: List<RpgLedgerEntry> = emptyList(),
    val seenReferenceIds: Set<String> = emptySet(),
    val lastResetEpochMs: Long? = null
)

/**
 * Isolated persistence contract for Wave 10A RPG Core & Economy state.
 * Synthetic Dev Lab state lives strictly in memory and never enters DataStore or backups.
 */
interface RpgPreferencesStore {
    val state: Flow<RpgPersistedState>
    val syntheticState: StateFlow<RpgPersistedState>

    suspend fun currentState(): RpgPersistedState

    suspend fun updateRewardConfig(config: RpgRewardConfig)

    /**
     * Atomically evaluates [builder] against the latest persisted ledger + seen-id ring
     * and commits the resulting entry (with rolling compaction) if [RpgAwardResult.Applied].
     */
    suspend fun applyAwardAtomically(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult

    /**
     * Atomically appends an already-validated real ledger entry (e.g. Gold→Bum exchange debit)
     * with idempotency check on [entry.referenceId] and rolling compaction.
     */
    suspend fun appendEntry(
        entry: RpgLedgerEntry,
        localDateIso: String
    ): Boolean

    /**
     * Wipes ONLY RPG ledger entries and seen idempotency keys in `habitat_rpg` DataStore.
     * NEVER touches Time Bank, Curbox, Tasks, Calendar, Anki, Health, Fitness, or Finance.
     */
    suspend fun resetRpgProgress(nowEpochMs: Long)

    suspend fun replaceFromBackup(
        rewardConfig: RpgRewardConfig,
        ledgerEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String>,
        lastResetEpochMs: Long?
    )

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun applySyntheticAward(
        localDateIso: String,
        builder: (RpgPersistedState) -> RpgAwardResult
    ): RpgAwardResult

    suspend fun appendSyntheticEntry(
        entry: RpgLedgerEntry,
        localDateIso: String
    ): Boolean

    suspend fun clearSyntheticRpgState(): Int

    companion object {
        const val MAX_LEDGER_ENTRIES: Int = 1_000
        const val MAX_SEEN_REFERENCE_IDS: Int = 1_000
    }
}
