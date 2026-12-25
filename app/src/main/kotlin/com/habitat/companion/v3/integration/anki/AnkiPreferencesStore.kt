package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.anki.AnkiTrackingConfig
import kotlinx.coroutines.flow.Flow

/**
 * Isolated persistence contract for Wave 6 AnkiDroid metadata (`habitat_anki` DataStore).
 * Keeps `HabitatDatabase` frozen at `version = 6`.
 */
interface AnkiPreferencesStore {
    /** Default ALL decks unchecked (`trackedDeckPaths` & `trackedGroupPrefixes` empty). */
    val trackingConfig: Flow<AnkiTrackingConfig>
    val lastSyncEpochMs: Flow<Long?>
    val lastAwardedStage1DateIso: Flow<String?>
    val lastAwardedStage2DateIso: Flow<String?>
    val dailyHistory: Flow<List<AnkiDailyHistoryEntry>>
    val lastSyncCompletedKey: Flow<String?>
    val dailyBaselineDateIso: Flow<String?>
    val dailyBaselineRepsByDeckId: Flow<Map<Long, Long>>

    /** In-memory synthetic Dev Lab state (never persisted into real user DataStore). */
    val syntheticRawDecks: Flow<List<AnkiRawDeckRow>>
    val syntheticAwardedStage1DateIso: Flow<String?>
    val syntheticAwardedStage2DateIso: Flow<String?>

    suspend fun updateTrackingConfig(config: AnkiTrackingConfig)
    suspend fun recordDailyBaseline(dateIso: String, repsByDeckId: Map<Long, Long>)
    suspend fun recordSyncResult(
        epochMs: Long,
        syncCompletedKey: String,
        historyEntry: AnkiDailyHistoryEntry
    )
    suspend fun markStage1Awarded(dateIso: String)
    suspend fun markStage2Awarded(dateIso: String)

    suspend fun setSyntheticRawDecks(rows: List<AnkiRawDeckRow>)
    suspend fun markSyntheticStageAwarded(stage: Int, dateIso: String)
    suspend fun clearSyntheticAnkiState(): Int
}
