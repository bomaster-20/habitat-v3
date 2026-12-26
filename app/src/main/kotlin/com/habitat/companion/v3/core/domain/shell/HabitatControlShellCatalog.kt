package com.habitat.companion.v3.core.domain.shell

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.onboarding.DeviceRoleHint
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.IntegrationIntroCatalog
import com.habitat.companion.v3.core.domain.ui.HubCategoryId
import com.habitat.companion.v3.core.domain.ui.UiDestinationId

/**
 * Unified 5-section Control Shell IA replacing the fragmented 7-category Hub (Part 1 foundation).
 *
 * Pure Kotlin — ZERO `android.*` imports allowed anywhere inside `core/domain/`.
 */
enum class ControlShellSection(
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val supportsReset: Boolean = false
) {
    LAUNCHPAD(
        title = "Launchpad",
        shortTitle = "Launchpad",
        subtitle = "Active destinations, Wave 12 overlays, quick actions, and live status"
    ),
    MODULES(
        title = "Modules & Spokes",
        shortTitle = "Modules",
        subtitle = "Unified toggles, setup wizards, and permissions for all 11 Habitat modules"
    ),
    APPEARANCE(
        title = "Appearance, Motion & Nav",
        shortTitle = "Style & Nav",
        subtitle = "Simple Mode, presets, hex colors, typography, spring physics, and tab builder",
        supportsReset = true
    ),
    TOURS_AND_CREATE(
        title = "Tours & Quick Create",
        shortTitle = "Tours & New",
        subtitle = "Replay setup or walkthrough anytime, and jump to verified create flows"
    ),
    SYSTEM_AND_DIAGNOSTICS(
        title = "System, AI & Privacy",
        shortTitle = "System",
        subtitle = "BYOK Gemini vault, parser dry-run, backups, LAN QR sync, and licenses"
    )
}

enum class ModuleControlGroup(val label: String) {
    FOCUS_AND_STUDY("Focus & Study"),
    LIFE_AND_RECOVERY("Life & Recovery"),
    SYNC_AND_AI("AI & Sync"),
    OPTIONAL_RPG("Optional RPG & Stakes")
}

data class ModuleControlSpec(
    val moduleId: HabitatModuleId,
    val title: String,
    val tagline: String,
    val group: ModuleControlGroup,
    val integrationId: IntegrationId?,
    val requiresPermissions: Boolean,
    val requiresExplicitOptIn: Boolean,
    val hasStandaloneWizard: Boolean,
    val deviceRoleHint: DeviceRoleHint,
    val linkedDestinations: List<UiDestinationId>,
    val unlocksOverlayRoute: String? = null
)

/**
 * Authoritative single-source catalog for all 11 [HabitatModuleId] entries.
 *
 * Pulls titles, taglines, permission flags, and device-role hints directly from
 * [IntegrationIntroCatalog] so Part 2's shell can never drift out of sync.
 */
object HabitatModuleControlCatalog {

    private fun spec(
        moduleId: HabitatModuleId,
        group: ModuleControlGroup,
        requiresExplicitOptIn: Boolean = false,
        hasStandaloneWizard: Boolean = moduleId.toIntegrationIdOrNull() != null,
        linkedDestinations: List<UiDestinationId> = emptyList(),
        unlocksOverlayRoute: String? = null
    ): ModuleControlSpec {
        val intro = IntegrationIntroCatalog.specFor(moduleId)
        return ModuleControlSpec(
            moduleId = moduleId,
            title = intro.title,
            tagline = intro.tagline,
            group = group,
            integrationId = moduleId.toIntegrationIdOrNull(),
            requiresPermissions = intro.requiresPermissions,
            requiresExplicitOptIn = requiresExplicitOptIn,
            hasStandaloneWizard = hasStandaloneWizard,
            deviceRoleHint = intro.deviceRoleHint,
            linkedDestinations = linkedDestinations,
            unlocksOverlayRoute = unlocksOverlayRoute
        )
    }

    val all: List<ModuleControlSpec> = listOf(
        spec(
            moduleId = HabitatModuleId.CURBOX,
            group = ModuleControlGroup.FOCUS_AND_STUDY,
            linkedDestinations = listOf(UiDestinationId.TODAY, UiDestinationId.PULSE)
        ),
        spec(
            moduleId = HabitatModuleId.TASKS_ORG,
            group = ModuleControlGroup.FOCUS_AND_STUDY,
            linkedDestinations = listOf(UiDestinationId.TODAY, UiDestinationId.TASKS)
        ),
        spec(
            moduleId = HabitatModuleId.CALENDAR,
            group = ModuleControlGroup.FOCUS_AND_STUDY,
            linkedDestinations = listOf(UiDestinationId.TODAY)
        ),
        spec(
            moduleId = HabitatModuleId.ANKI_DROID,
            group = ModuleControlGroup.FOCUS_AND_STUDY,
            linkedDestinations = listOf(UiDestinationId.ANKI, UiDestinationId.PULSE)
        ),
        spec(
            moduleId = HabitatModuleId.OPEN_GYM,
            group = ModuleControlGroup.LIFE_AND_RECOVERY,
            linkedDestinations = listOf(UiDestinationId.FITNESS, UiDestinationId.PULSE)
        ),
        spec(
            moduleId = HabitatModuleId.HEALTH_CONNECT,
            group = ModuleControlGroup.LIFE_AND_RECOVERY,
            linkedDestinations = listOf(UiDestinationId.HEALTH, UiDestinationId.PULSE)
        ),
        spec(
            moduleId = HabitatModuleId.FINANCE_ALERTS,
            group = ModuleControlGroup.LIFE_AND_RECOVERY,
            linkedDestinations = listOf(UiDestinationId.BUDGET, UiDestinationId.PULSE)
        ),
        spec(
            moduleId = HabitatModuleId.GEMINI_AI,
            group = ModuleControlGroup.SYNC_AND_AI,
            hasStandaloneWizard = false,
            linkedDestinations = listOf(UiDestinationId.HUB)
        ),
        spec(
            moduleId = HabitatModuleId.LAN_SYNC,
            group = ModuleControlGroup.SYNC_AND_AI,
            hasStandaloneWizard = false,
            linkedDestinations = listOf(UiDestinationId.HUB)
        ),
        spec(
            moduleId = HabitatModuleId.RPG_ENGINE,
            group = ModuleControlGroup.OPTIONAL_RPG,
            hasStandaloneWizard = false,
            linkedDestinations = listOf(UiDestinationId.JOURNEY),
            unlocksOverlayRoute = "BOSSES_OVERLAY"
        ),
        spec(
            moduleId = HabitatModuleId.GAMBLING_STAKES,
            group = ModuleControlGroup.OPTIONAL_RPG,
            requiresExplicitOptIn = true,
            hasStandaloneWizard = false,
            linkedDestinations = listOf(UiDestinationId.JOURNEY),
            unlocksOverlayRoute = "GAMBLING_OVERLAY"
        )
    )

    private val byModuleId: Map<HabitatModuleId, ModuleControlSpec> =
        all.associateBy { it.moduleId }

    fun specFor(moduleId: HabitatModuleId): ModuleControlSpec = byModuleId.getValue(moduleId)

    fun byGroup(group: ModuleControlGroup): List<ModuleControlSpec> =
        all.filter { it.group == group }
}

/**
 * Only verified, backend-backed creation actions currently wired in `HabitatNavigationHost` /
 * `HabitatAppContainer`.
 *
 * Intentionally omits Habit, Routine, Quest, and manual Workout creation until real backends exist.
 */
enum class QuickCreateActionId {
    NEW_TASK,
    NEW_SUBTASK,
    NEW_BOSS,
    NEW_DUNGEON_RUN,
    SAVE_UI_PRESET,
    IMPORT_OPENGYM_WORKOUT,
    PASTE_FINANCE_TRANSACTION,
    START_CURBOX_FOCUS
}

data class QuickCreateActionSpec(
    val id: QuickCreateActionId,
    val title: String,
    val subtitle: String,
    val requiredModule: HabitatModuleId? = null,
    val backendAnchor: String
)

object QuickCreateActionCatalog {

    val all: List<QuickCreateActionSpec> = listOf(
        QuickCreateActionSpec(
            id = QuickCreateActionId.NEW_TASK,
            title = "New Task",
            subtitle = "Add a tracked task in Room via Today or Tasks",
            backendAnchor = "repository.upsertTask"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.NEW_SUBTASK,
            title = "New Subtask",
            subtitle = "Break an existing task into checkable steps",
            backendAnchor = "repository.addSubtask"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.NEW_BOSS,
            title = "New Weekly Boss",
            subtitle = "Create a custom RPG boss encounter on Journey",
            requiredModule = HabitatModuleId.RPG_ENGINE,
            backendAnchor = "repository.upsertBoss"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.NEW_DUNGEON_RUN,
            title = "Start Dungeon Run",
            subtitle = "Generate the next 6-layer procedural dungeon floor",
            requiredModule = HabitatModuleId.RPG_ENGINE,
            backendAnchor = "repository.startNextDungeonRun"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.SAVE_UI_PRESET,
            title = "Save Theme Preset",
            subtitle = "Snapshot your current colors, shape, and motion sliders",
            backendAnchor = "appPreferencesRepository.updateUiConfig"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.IMPORT_OPENGYM_WORKOUT,
            title = "Import openGym Backup",
            subtitle = "Pick a JSON export via Android SAF with zero storage permissions",
            requiredModule = HabitatModuleId.OPEN_GYM,
            backendAnchor = "openGymImportPicker"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.PASTE_FINANCE_TRANSACTION,
            title = "Log Finance Alert",
            subtitle = "Paste a CIB, InstaPay, Telda, myCIB, or NBE alert locally",
            requiredModule = HabitatModuleId.FINANCE_ALERTS,
            backendAnchor = "repository.saveTransactionIfUnique"
        ),
        QuickCreateActionSpec(
            id = QuickCreateActionId.START_CURBOX_FOCUS,
            title = "Start Focus Session",
            subtitle = "Begin a user-confirmed immutable Curbox focus lock",
            requiredModule = HabitatModuleId.CURBOX,
            backendAnchor = "spokeCoordinator.startCurboxFocus"
        )
    )

    private val byId: Map<QuickCreateActionId, QuickCreateActionSpec> =
        all.associateBy { it.id }

    fun specFor(id: QuickCreateActionId): QuickCreateActionSpec = byId.getValue(id)

    fun availableFor(enabledModules: Set<HabitatModuleId>): List<QuickCreateActionSpec> =
        all.filter { it.requiredModule == null || it.requiredModule in enabledModules }
}

/**
 * Lossless bridge from the legacy 7-category [HubCategoryId] search index to the new
 * 5-section [ControlShellSection] shell so existing search tests stay untouched.
 */
object ControlShellSearchMapping {

    fun sectionFor(category: HubCategoryId): ControlShellSection = when (category) {
        HubCategoryId.APPEARANCE,
        HubCategoryId.LAYOUT,
        HubCategoryId.MOTION,
        HubCategoryId.NAVIGATION -> ControlShellSection.APPEARANCE
        HubCategoryId.INTEGRATIONS -> ControlShellSection.MODULES
        HubCategoryId.RPG -> ControlShellSection.LAUNCHPAD
        HubCategoryId.PRIVACY_AI -> ControlShellSection.SYSTEM_AND_DIAGNOSTICS
    }

    fun categoriesIn(section: ControlShellSection): List<HubCategoryId> =
        HubCategoryId.entries.filter { sectionFor(it) == section }
}
