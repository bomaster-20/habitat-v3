package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.serialization.Serializable

/**
 * Runtime evaluation status for Wave 11 cross-module synergies.
 * Kept distinct from Slice 1C's static graph `SynergyStatus` so existing callers remain intact.
 * Pure Kotlin — ZERO `android.*` imports, ZERO wall-clock calls.
 */
@Serializable
enum class SynergyRuntimeStatus {
    ACTIVE,
    STANDBY,
    MODULE_DISABLED,
    COOLDOWN
}

/**
 * Wave 11 metadata layered cleanly over Slice 1C's canonical [SynergySpec] in `SynergyRegistry`.
 */
data class SynergyRuleSpec(
    val id: SynergyId,
    val title: String,
    val description: String,
    val requiredModules: Set<HabitatModuleId>,
    val optionalEnhancerModules: Set<HabitatModuleId>,
    val optionalRpgEnhanced: Boolean,
    val rewardCooldownMs: Long,
    val discoveryHint: String
)

/**
 * Hard combined anti-compound ceilings for Wave 11 (`Base + Skills + Relics + Synergy Buffs`).
 * Never persisted into any upstream coordinator's base config.
 */
object Wave11CombinedCeilings {
    const val MAX_XP_MULTIPLIER: Double = 1.85
    const val MAX_GOLD_MULTIPLIER: Double = 1.85
    const val MIN_PENALTY_MULTIPLIER: Double = 0.45
    const val MAX_BOSS_DAMAGE_MULTIPLIER: Double = 2.05
    const val MAX_ATTACK_MULTIPLIER: Double = 2.00
    const val MAX_DEFENSE_MULTIPLIER: Double = 2.00
    const val MAX_CRIT_CHANCE: Double = 0.50
    const val MAX_CRIT_MULTIPLIER: Double = 2.75
    const val MAX_FLEE_SUCCESS_CHANCE: Double = 0.95
    const val MAX_SHRINE_HEAL_PERCENT: Int = 60
    const val MIN_TRAP_DAMAGE_PERCENT: Int = 2
    const val MIN_PERMADEATH_GOLD_FEE_RATIO: Double = 0.05

    const val MAX_RECALL_XP_DELTA: Double = 0.15
    const val MIN_FITNESS_COMBAT_DELTA: Double = -0.05
    const val MAX_FITNESS_COMBAT_DELTA: Double = 0.15
    const val MAX_FINANCE_DIVIDEND_GOLD_DELTA: Double = 0.15
}

/**
 * Ephemeral live synergy modifier deltas.
 * Pure transient composition only — NEVER written back into persisted base configs.
 */
@Serializable
data class SynergyTransientBuffs(
    val recallChainXpBonusDelta: Double = 0.0,
    val reviewShieldActive: Boolean = false,
    val fitnessCombatAttackDelta: Double = 0.0,
    val fitnessDefenseDelta: Double = 0.0,
    val financeDividendGoldBonusDelta: Double = 0.0,
    val cinemaPassTokenEligible: Boolean = false,
    val examLockdownRecommended: Boolean = false,
    val examWindowLabel: String? = null,
    val examDaysRemaining: Int? = null,
    val stagedVoiceProofDraftsCount: Int = 0,
    val warRoomSplitActive: Boolean = false,
    val revealFullMapForScout: Boolean = false
) {
    fun sanitized(): SynergyTransientBuffs = copy(
        recallChainXpBonusDelta = recallChainXpBonusDelta.coerceIn(0.0, Wave11CombinedCeilings.MAX_RECALL_XP_DELTA),
        fitnessCombatAttackDelta = fitnessCombatAttackDelta.coerceIn(
            Wave11CombinedCeilings.MIN_FITNESS_COMBAT_DELTA,
            Wave11CombinedCeilings.MAX_FITNESS_COMBAT_DELTA
        ),
        fitnessDefenseDelta = fitnessDefenseDelta.coerceIn(
            Wave11CombinedCeilings.MIN_FITNESS_COMBAT_DELTA,
            Wave11CombinedCeilings.MAX_FITNESS_COMBAT_DELTA
        ),
        financeDividendGoldBonusDelta = financeDividendGoldBonusDelta.coerceIn(
            0.0,
            Wave11CombinedCeilings.MAX_FINANCE_DIVIDEND_GOLD_DELTA
        ),
        examDaysRemaining = examDaysRemaining?.coerceAtLeast(0),
        stagedVoiceProofDraftsCount = stagedVoiceProofDraftsCount.coerceAtLeast(0)
    )
}

/**
 * Draft study-proof candidate staged by `VOICE_TO_PROOF_PIPELINE`.
 * Strict invariant: [autoApproved] is ALWAYS `false` — human/Study Proof verification is required.
 */
@Serializable
data class VoiceProofDraftCandidate(
    val candidateId: String,
    val sanitizedTitle: String,
    val capturedAtEpochMs: Long,
    val autoApproved: Boolean = false
) {
    init {
        require(!autoApproved) { "VOICE_TO_PROOF_PIPELINE must never auto-approve Study Proof candidates." }
    }
}

/**
 * Privacy-sanitized record of a single synergy activation / reward trigger.
 */
@Serializable
data class SynergyActivationRecord(
    val refKey: String,
    val synergyId: SynergyId,
    val epochMs: Long,
    val localDateIso: String,
    val summarySanitized: String,
    val xpDeltaAwarded: Int = 0,
    val goldDeltaAwarded: Int = 0,
    val isSyntheticDev: Boolean = false
)

/**
 * Lifetime discovery & activation counter per [SynergyId].
 */
@Serializable
data class SynergyDiscoveryEntry(
    val synergyId: SynergyId,
    val discoveredAtEpochMs: Long,
    val activationCount: Int,
    val lastActivatedEpochMs: Long
)

/**
 * Privacy-sanitized infographic card payload emitted by `SYNERGY_DISCOVERY_AND_INFOGRAPHIC`.
 */
@Serializable
data class SynergyInfographicCard(
    val cardId: String,
    val synergyId: SynergyId,
    val title: String,
    val metricLine: String,
    val explanationLine: String,
    val status: SynergyRuntimeStatus,
    val isSafeToShare: Boolean = true
)

/**
 * Immutable read-only snapshot of upstream Phase 2 & Phase 3 state passed to [SynergyLiveEvaluator].
 * Strictly merchant-free and free of raw SMS/voice transcripts or secrets.
 */
data class SynergyInputSnapshot(
    val enabledModules: Set<HabitatModuleId> = emptySet(),
    // Anki
    val ankiReviewShieldReady: Boolean = false,
    val ankiStage1ClearedToday: Boolean = false,
    val ankiStage2ClearedToday: Boolean = false,
    val ankiReviewedToday: Int = 0,
    // Health & Fitness
    val hasHealthData: Boolean = false,
    val healthRecoveryScore: Int = 0,
    val workoutSyncedToday: Boolean = false,
    val gymPrCountToday: Int = 0,
    // Finance (strictly merchant-free aggregated signals)
    val financeDividendEligible: Boolean = false,
    val financeMatchedCinemaCount: Int = 0,
    val financeCurrencyCode: String = "EGP",
    // Calendar & Exams
    val examWindowActive: Boolean = false,
    val examWindowLabel: String? = null,
    val examDaysRemaining: Int? = null,
    val calendarAutoPassActive: Boolean = false,
    // Voice & Tasks (sanitized short cues only; zero auto-approval)
    val pendingVoiceTaskTitles: List<String> = emptyList(),
    // Curbox / Focus / LAN Split
    val curboxFocusActive: Boolean = false,
    val lanSyncPeerConnected: Boolean = false,
    val lanSyncRecentMerge: Boolean = false,
    // Optional RPG mastery & scout tags (read-only)
    val ankiMasteryTag: Boolean = false,
    val studyProofMasteryTag: Boolean = false,
    val financeDividendTag: Boolean = false,
    val revealFullMapForScout: Boolean = false,
    // Optional read-only Wrapped / Boss / Dungeon / Combat context
    val rpgLevel: Int = 1,
    val activeBossDefeatedCount: Int = 0,
    val dungeonFloorAct: Int = 1,
    val combatWinsCount: Int = 0,
    val hasWrappedData: Boolean = false
)

/**
 * Output of a single deterministic synergy evaluation pass.
 */
data class SynergyEvaluationResult(
    val statusesById: Map<SynergyId, SynergyRuntimeStatus>,
    val activeBuffs: SynergyTransientBuffs,
    val newlyTriggeredRecords: List<SynergyActivationRecord>,
    val newlyDiscoveredIds: List<SynergyId>,
    val stagedVoiceCandidates: List<VoiceProofDraftCandidate>,
    val infographicCards: List<SynergyInfographicCard>,
    val diffKey: String
)

/**
 * Read-only runtime state exposed by `HabitatSynergyCoordinator` and `HabitatAppContainer`.
 */
data class SynergySnapshot(
    val statusesById: Map<SynergyId, SynergyRuntimeStatus> =
        SynergyId.entries.associateWith { SynergyRuntimeStatus.MODULE_DISABLED },
    val activeBuffs: SynergyTransientBuffs = SynergyTransientBuffs(),
    val discoveredCount: Int = 0,
    val totalSynergies: Int = SynergyId.entries.size,
    val discoveredEntries: Map<SynergyId, SynergyDiscoveryEntry> = emptyMap(),
    val recentActivations: List<SynergyActivationRecord> = emptyList(),
    val stagedVoiceCandidates: List<VoiceProofDraftCandidate> = emptyList(),
    val infographicCards: List<SynergyInfographicCard> = emptyList(),
    val lastEvaluatedEpochMs: Long? = null,
    val lastDiffKey: String? = null
)
