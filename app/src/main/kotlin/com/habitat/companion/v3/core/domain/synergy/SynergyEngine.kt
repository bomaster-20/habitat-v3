package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId

/**
 * Pure deterministic Synergy evaluator and dependency graph builder.
 * Zero Android dependencies.
 */
object SynergyEngine {

    /**
     * Evaluates every registered synergy against currently enabled modules.
     */
    fun evaluateSynergies(enabledModules: Set<HabitatModuleId>): Map<SynergyId, SynergyStatus> {
        return SynergyRegistry.all.associate { spec ->
            val requirementsMet = enabledModules.containsAll(spec.requiredModules)
            val status = when {
                !requirementsMet -> SynergyStatus.LOCKED_MISSING_MODULES
                spec.enhancedByModules.isNotEmpty() &&
                    spec.enhancedByModules.any { it in enabledModules } -> SynergyStatus.ACTIVE_ENHANCED
                else -> SynergyStatus.ACTIVE
            }
            spec.id to status
        }
    }

    /**
     * Returns only synergies that transition from locked -> active/enhanced with [newEnabled]
     * and are not already in [alreadyUnlocked].
     */
    fun detectNewlyUnlocked(
        previousEnabled: Set<HabitatModuleId>,
        newEnabled: Set<HabitatModuleId>,
        alreadyUnlocked: Set<SynergyId>
    ): List<SynergyId> {
        val before = evaluateSynergies(previousEnabled)
        val after = evaluateSynergies(newEnabled)
        return SynergyRegistry.all.mapNotNull { spec ->
            val wasActive = before[spec.id] != SynergyStatus.LOCKED_MISSING_MODULES
            val isNowActive = after[spec.id] != SynergyStatus.LOCKED_MISSING_MODULES
            if (!wasActive && isNowActive && spec.id !in alreadyUnlocked) {
                spec.id
            } else {
                null
            }
        }
    }

    /**
     * Builds the full typed node/edge dependency graph for Wave 12C's Cohesion Infographic.
     */
    fun buildDependencyGraph(enabledModules: Set<HabitatModuleId>): SynergyDependencyGraph {
        val statuses = evaluateSynergies(enabledModules)
        val activeIds = mutableSetOf<SynergyId>()
        val enhancedIds = mutableSetOf<SynergyId>()
        val lockedIds = mutableSetOf<SynergyId>()

        for ((id, status) in statuses) {
            when (status) {
                SynergyStatus.LOCKED_MISSING_MODULES -> lockedIds += id
                SynergyStatus.ACTIVE -> activeIds += id
                SynergyStatus.ACTIVE_ENHANCED -> {
                    activeIds += id
                    enhancedIds += id
                }
            }
        }

        val inboundByModule = mutableMapOf<HabitatModuleId, MutableList<SynergyId>>()
        val outboundByModule = mutableMapOf<HabitatModuleId, MutableList<SynergyId>>()
        val edges = mutableListOf<SynergyGraphEdge>()

        for (spec in SynergyRegistry.all) {
            val isSynergyActive = spec.id in activeIds
            val reqList = spec.requiredModules.toList()

            if (reqList.size == 1) {
                val solo = reqList.single()
                outboundByModule.getOrPut(solo) { mutableListOf() }.add(spec.id)
                inboundByModule.getOrPut(solo) { mutableListOf() }.add(spec.id)
            } else {
                for (i in 0 until reqList.size - 1) {
                    val from = reqList[i]
                    val to = reqList[i + 1]
                    outboundByModule.getOrPut(from) { mutableListOf() }.add(spec.id)
                    inboundByModule.getOrPut(to) { mutableListOf() }.add(spec.id)
                    edges += SynergyGraphEdge(
                        synergyId = spec.id,
                        fromModule = from,
                        toModule = to,
                        active = isSynergyActive && from in enabledModules && to in enabledModules,
                        isEnhancementOnly = false
                    )
                }
            }

            val anchor = reqList.firstOrNull() ?: continue
            for (enhancer in spec.enhancedByModules) {
                outboundByModule.getOrPut(anchor) { mutableListOf() }.add(spec.id)
                inboundByModule.getOrPut(enhancer) { mutableListOf() }.add(spec.id)
                edges += SynergyGraphEdge(
                    synergyId = spec.id,
                    fromModule = anchor,
                    toModule = enhancer,
                    active = isSynergyActive && enhancer in enabledModules,
                    isEnhancementOnly = true
                )
            }
        }

        val nodes = HabitatModuleId.entries.map { moduleId ->
            SynergyGraphNode(
                moduleId = moduleId,
                enabled = moduleId in enabledModules,
                inboundSynergyIds = inboundByModule[moduleId]?.distinct().orEmpty(),
                outboundSynergyIds = outboundByModule[moduleId]?.distinct().orEmpty()
            )
        }

        val total = SynergyRegistry.all.size.coerceAtLeast(1)
        val completionPercent = (activeIds.size * 100) / total

        return SynergyDependencyGraph(
            nodes = nodes,
            edges = edges,
            activeSynergyIds = activeIds,
            enhancedSynergyIds = enhancedIds,
            lockedSynergyIds = lockedIds,
            completionPercent = completionPercent
        )
    }

    /**
     * Returns all synergies referencing [moduleId] (as required or enhancer).
     * When [onlyUnlocked] is true, filters out locked synergies cleanly.
     */
    fun getSynergiesForModule(
        moduleId: HabitatModuleId,
        enabledModules: Set<HabitatModuleId>? = null,
        onlyUnlocked: Boolean = false
    ): List<SynergySpec> {
        val statuses = enabledModules?.let { evaluateSynergies(it) }
        return SynergyRegistry.all.filter { spec ->
            val participates = moduleId in spec.requiredModules || moduleId in spec.enhancedByModules
            if (!participates) return@filter false
            if (onlyUnlocked && statuses != null) {
                statuses[spec.id] != SynergyStatus.LOCKED_MISSING_MODULES
            } else {
                true
            }
        }
    }
}
