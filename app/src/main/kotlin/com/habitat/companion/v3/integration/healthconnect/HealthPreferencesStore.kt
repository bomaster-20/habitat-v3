package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.health.HealthDailySnapshot
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.core.domain.health.HealthTargetsConfig
import kotlinx.coroutines.flow.Flow

/**
 * Isolated `habitat_health` preference store contract (keeps Room frozen at v6).
 */
interface HealthPreferencesStore {
    val targetsConfig: Flow<HealthTargetsConfig>
    val lastSyncEpochMs: Flow<Long?>
    val lastSyncedDateIso: Flow<String?>
    val lastSyncDiffKey: Flow<String?>
    val lastCronometerReachedDateIso: Flow<String?>
    val dailyHistory: Flow<List<HealthDailyHistoryEntry>>
    val recentExerciseSessions: Flow<List<HealthExerciseSession>>

    val syntheticSnapshot: Flow<HealthDailySnapshot?>
    val syntheticCronometerReachedDateIso: Flow<String?>

    suspend fun updateTargetsConfig(config: HealthTargetsConfig)
    suspend fun recordSyncResult(
        epochMs: Long,
        localDateIso: String,
        diffKey: String,
        historyEntry: HealthDailyHistoryEntry,
        incomingExercises: List<HealthExerciseSession>
    )
    suspend fun markCronometerReached(localDateIso: String)

    suspend fun setSyntheticSnapshot(snapshot: HealthDailySnapshot?)
    suspend fun markSyntheticCronometerReached(localDateIso: String)
    suspend fun clearSyntheticHealthState(): Int
}
