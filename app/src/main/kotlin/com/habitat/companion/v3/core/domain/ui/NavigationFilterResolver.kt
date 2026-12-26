package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.model.IntegrationId

/**
 * Pure-Kotlin module-filtered navigation resolver (Slice 5A).
 *
 * Guarantees:
 * - HUB is ALWAYS present and cannot be hidden/removed (users can never lock themselves out).
 * - Destinations bound to inactive spokes are cleanly filtered when module filtering is active.
 * - startDestination automatically falls back to the first visible destination if hidden/filtered.
 *
 * ZERO android.* imports.
 */
data class DestinationMeta(
    val id: UiDestinationId,
    val label: String,
    val requiredSpoke: IntegrationId?,
    val alwaysAllowedNative: Boolean = false,
    val lockedVisible: Boolean = false,
    val requiresRpgEngine: Boolean = false
)

data class PinToggleOutcome(
    val updatedDestinations: List<UiDestinationId>,
    val enableRpgEngine: Boolean = false
)

object NavigationFilterResolver {

    val allDestinations: List<DestinationMeta> = listOf(
        DestinationMeta(UiDestinationId.TODAY, "Today", requiredSpoke = null, alwaysAllowedNative = true),
        DestinationMeta(UiDestinationId.PULSE, "Pulse", requiredSpoke = null, alwaysAllowedNative = true),
        DestinationMeta(UiDestinationId.HUB, "Hub", requiredSpoke = null, alwaysAllowedNative = true, lockedVisible = true),
        DestinationMeta(
            UiDestinationId.JOURNEY,
            "Journey",
            requiredSpoke = null,
            alwaysAllowedNative = false,
            requiresRpgEngine = true
        ),
        DestinationMeta(UiDestinationId.TASKS, "Tasks", requiredSpoke = IntegrationId.TASKS, alwaysAllowedNative = true),
        DestinationMeta(UiDestinationId.BUDGET, "Budget", requiredSpoke = IntegrationId.FINANCE_ALERTS),
        DestinationMeta(UiDestinationId.FITNESS, "Fitness", requiredSpoke = IntegrationId.FITNESS_OPENGYM),
        DestinationMeta(UiDestinationId.HEALTH, "Health", requiredSpoke = IntegrationId.HEALTH_CONNECT),
        DestinationMeta(UiDestinationId.ANKI, "Anki", requiredSpoke = IntegrationId.ANKI)
    )

    private val metaById: Map<UiDestinationId, DestinationMeta> = allDestinations.associateBy { it.id }

    fun metaFor(id: UiDestinationId): DestinationMeta = metaById.getValue(id)

    fun isModuleAvailable(
        id: UiDestinationId,
        enabledSpokes: Set<IntegrationId>,
        rpgEngineEnabled: Boolean = false
    ): Boolean {
        val meta = metaFor(id)
        if (meta.requiresRpgEngine) return rpgEngineEnabled
        if (meta.alwaysAllowedNative || meta.requiredSpoke == null) return true
        return meta.requiredSpoke in enabledSpokes
    }

    /**
     * Resolves the ordered list of visible top-level destinations.
     * When [filterByActiveModules] is true, destinations whose spoke/module is OFF are excluded
     * (except native/always-allowed ones such as TODAY, PULSE, HUB, TASKS).
     */
    fun resolveVisibleDestinations(
        configured: List<UiDestinationId>,
        enabledSpokes: Set<IntegrationId>,
        filterByActiveModules: Boolean = true,
        rpgEngineEnabled: Boolean = false
    ): List<UiDestinationId> {
        val deduped = configured.distinct()
        val filtered = if (filterByActiveModules) {
            deduped.filter { id ->
                id == UiDestinationId.HUB || isModuleAvailable(id, enabledSpokes, rpgEngineEnabled)
            }
        } else {
            deduped
        }
        return buildList {
            addAll(filtered)
            if (UiDestinationId.HUB !in this) add(UiDestinationId.HUB)
        }
    }

    /**
     * Resolves a safe start destination contained in [visibleDestinations].
     */
    fun resolveStartDestination(
        preferred: UiDestinationId,
        visibleDestinations: List<UiDestinationId>
    ): UiDestinationId {
        if (preferred in visibleDestinations) return preferred
        return visibleDestinations.firstOrNull() ?: UiDestinationId.HUB
    }

    /**
     * Adds or removes a destination while preventing removal of [UiDestinationId.HUB].
     */
    fun toggleDestination(
        current: List<UiDestinationId>,
        target: UiDestinationId,
        enabled: Boolean
    ): List<UiDestinationId> {
        val clean = current.distinct().toMutableList()
        if (enabled) {
            if (target !in clean) clean.add(target)
        } else {
            if (target != UiDestinationId.HUB) {
                clean.remove(target)
            }
        }
        if (UiDestinationId.HUB !in clean) clean.add(UiDestinationId.HUB)
        return clean
    }

    /**
     * Toggles a destination and signals required module side-effects so pinning [UiDestinationId.JOURNEY]
     * ON automatically turns on `RPG_ENGINE` (zero silent no-op).
     */
    fun toggleDestinationWithModuleEffect(
        current: List<UiDestinationId>,
        target: UiDestinationId,
        enabled: Boolean
    ): PinToggleOutcome = PinToggleOutcome(
        updatedDestinations = toggleDestination(current, target, enabled),
        enableRpgEngine = enabled && target == UiDestinationId.JOURNEY
    )

    fun moveUp(current: List<UiDestinationId>, target: UiDestinationId): List<UiDestinationId> {
        val list = current.distinct().toMutableList()
        val index = list.indexOf(target)
        if (index <= 0) return list
        list[index] = list[index - 1]
        list[index - 1] = target
        return list
    }

    fun moveDown(current: List<UiDestinationId>, target: UiDestinationId): List<UiDestinationId> {
        val list = current.distinct().toMutableList()
        val index = list.indexOf(target)
        if (index < 0 || index >= list.lastIndex) return list
        list[index] = list[index + 1]
        list[index + 1] = target
        return list
    }

    fun availableForBuilder(
        enabledSpokes: Set<IntegrationId>,
        showAll: Boolean,
        rpgEngineEnabled: Boolean = false
    ): List<DestinationMeta> = if (showAll) {
        allDestinations
    } else {
        allDestinations.filter {
            it.lockedVisible || it.requiresRpgEngine || isModuleAvailable(it.id, enabledSpokes, rpgEngineEnabled)
        }
    }
}
