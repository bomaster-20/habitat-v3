package com.habitat.companion.v3.core.data.synergy

import com.habitat.companion.v3.core.domain.synergy.SynergyActivationRecord
import com.habitat.companion.v3.core.domain.synergy.SynergyDiscoveryEntry
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyLiveEvaluator
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs
import com.habitat.companion.v3.core.domain.synergy.VoiceProofDraftCandidate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Persisted state inside isolated **`habitat_synergy`** DataStore.
 * Keeps `HabitatDatabase` frozen at `version = 6` and all 8 prior RPG DataStores untouched.
 */
data class SynergyPersistedState(
    val discoveredEntries: Map<SynergyId, SynergyDiscoveryEntry> = emptyMap(),
    val recentActivations: List<SynergyActivationRecord> = emptyList(),
    val seenSynergyRefs: Set<String> = emptySet(),
    val stagedVoiceCandidates: List<VoiceProofDraftCandidate> = emptyList(),
    val lastStatusesById: Map<SynergyId, SynergyRuntimeStatus> = emptyMap(),
    val lastActiveBuffs: SynergyTransientBuffs = SynergyTransientBuffs(),
    val lastDiffKey: String? = null,
    val lastEvaluatedEpochMs: Long? = null
) {
    val stagedVoiceDraftCount: Int get() = stagedVoiceCandidates.size

    fun bounded(): SynergyPersistedState = copy(
        recentActivations = recentActivations
            .filterNot { it.isSyntheticDev }
            .takeLast(SynergyLiveEvaluator.MAX_RECENT_ACTIVATIONS),
        seenSynergyRefs = seenSynergyRefs.toList()
            .takeLast(SynergyLiveEvaluator.MAX_SEEN_SYNERGY_REFS)
            .toCollection(LinkedHashSet()),
        stagedVoiceCandidates = stagedVoiceCandidates
            .takeLast(SynergyLiveEvaluator.MAX_STAGED_VOICE_CANDIDATES)
    )
}

/**
 * Persistence contract for Wave 11 cross-module synergy tracking (`habitat_synergy` DataStore).
 * Synthetic Dev Lab state stays strictly in memory and never touches persisted user data.
 */
interface SynergyPreferencesStore {
    val state: Flow<SynergyPersistedState>
    val syntheticState: StateFlow<SynergyPersistedState>

    suspend fun currentState(): SynergyPersistedState
    suspend fun <T> mutateAtomically(
        transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
    ): T
    suspend fun resetSynergyState()
    suspend fun replaceFromBackup(restored: SynergyPersistedState)

    suspend fun <T> mutateSynthetic(
        transform: (SynergyPersistedState) -> Pair<SynergyPersistedState, T>
    ): T
    suspend fun clearSyntheticSynergyState(): Int
}
