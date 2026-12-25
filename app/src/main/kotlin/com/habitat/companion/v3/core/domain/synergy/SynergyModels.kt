package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId

/**
 * All 7 locked cross-integration synergies defined in `docs/DESIGN_BIBLE.md`.
 * Pure Kotlin — ZERO `android.*` imports.
 */
enum class SynergyId {
    ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN,
    FITNESS_RECOVERY_COMBAT_LOOP,
    FINANCE_BUDGET_DIVIDEND_AND_CINEMA,
    EXAM_WEEK_AUTO_LOCKDOWN,
    VOICE_TO_PROOF_PIPELINE,
    SENSOR_AND_WAR_ROOM_SPLIT,
    SYNERGY_DISCOVERY_AND_INFOGRAPHIC
}

enum class SynergyStatus {
    LOCKED_MISSING_MODULES,
    ACTIVE,
    ACTIVE_ENHANCED
}

data class SynergySpec(
    val id: SynergyId,
    val title: String,
    val shortBadge: String,
    val description: String,
    val requiredModules: Set<HabitatModuleId>,
    val enhancedByModules: Set<HabitatModuleId> = emptySet(),
    val feedsTargetLabel: String,
    val celebrationSubtitle: String
)

data class SynergyGraphNode(
    val moduleId: HabitatModuleId,
    val enabled: Boolean,
    val inboundSynergyIds: List<SynergyId>,
    val outboundSynergyIds: List<SynergyId>
)

data class SynergyGraphEdge(
    val synergyId: SynergyId,
    val fromModule: HabitatModuleId,
    val toModule: HabitatModuleId,
    val active: Boolean,
    val isEnhancementOnly: Boolean
)

data class SynergyDependencyGraph(
    val nodes: List<SynergyGraphNode>,
    val edges: List<SynergyGraphEdge>,
    val activeSynergyIds: Set<SynergyId>,
    val enhancedSynergyIds: Set<SynergyId>,
    val lockedSynergyIds: Set<SynergyId>,
    val completionPercent: Int
)
