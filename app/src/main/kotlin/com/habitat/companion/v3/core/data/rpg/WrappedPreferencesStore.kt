package com.habitat.companion.v3.core.data.rpg

import com.habitat.companion.v3.core.domain.rpg.wrapped.WeeklyWrappedReport
import com.habitat.companion.v3.core.domain.rpg.wrapped.YearlyWrappedReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state backed by the isolated `habitat_rpg_wrapped` DataStore
 * (keeps `HabitatDatabase` frozen at `version = 6` and all prior DataStores untouched).
 */
data class WrappedPersistedState(
    val latestWeekly: WeeklyWrappedReport? = null,
    val latestYearly: YearlyWrappedReport? = null,
    val archivedWeekReports: Map<String, WeeklyWrappedReport> = emptyMap(),
    val lastDiffKey: String? = null,
    val lastGeneratedEpochMs: Long? = null
)

/**
 * Isolated persistence contract for Wave 10H Weekly 7-Stat & Yearly 14-Page Wrapped.
 * Synthetic Dev Lab reports live strictly in memory and never enter DataStore or backups.
 */
interface WrappedPreferencesStore {
    val state: Flow<WrappedPersistedState>
    val syntheticState: StateFlow<WrappedPersistedState>

    suspend fun currentState(): WrappedPersistedState

    suspend fun <T> mutateAtomically(
        transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
    ): T

    suspend fun resetWrappedArchive()

    suspend fun replaceFromBackup(restored: WrappedPersistedState)

    // --- Strictly in-memory synthetic Dev Lab helpers ---

    suspend fun <T> mutateSynthetic(
        transform: (WrappedPersistedState) -> Pair<WrappedPersistedState, T>
    ): T

    suspend fun clearSyntheticWrappedState(): Int

    companion object {
        const val MAX_ARCHIVED_WEEKS: Int = 12
    }
}
