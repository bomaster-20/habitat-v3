package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.integration.ExternalAppLinks
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry

/**
 * Pure-Kotlin live setup checklist & spoke readiness resolver (Slice 5D).
 * Computes every checkmark strictly from real persisted DB/DataStore/OS state —
 * zero fake pre-checked items.
 *
 * ZERO android.* imports.
 */
enum class SpokeLiveStatus {
    READY,
    NEEDS_PERMISSION,
    APP_MISSING,
    OFF
}

data class CoreChecklistItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val optional: Boolean,
    val completed: Boolean,
    val targetActionLabel: String
)

data class SpokeSetupSummary(
    val id: IntegrationId,
    val displayName: String,
    val status: SpokeLiveStatus,
    val statusLabel: String,
    val nextActionLine: String,
    val whatItTiesInto: String,
    val hasInstallLink: Boolean
)

data class SetupChecklistSnapshot(
    val coreItems: List<CoreChecklistItem>,
    val spokeSummaries: List<SpokeSetupSummary>
) {
    val coreCompletedCount: Int get() = coreItems.count { it.completed }
    val coreTotalCount: Int get() = coreItems.size
    val readySpokeCount: Int get() = spokeSummaries.count { it.status == SpokeLiveStatus.READY }
    val activeSpokeCount: Int get() = spokeSummaries.count { it.status != SpokeLiveStatus.OFF }
    val totalSpokeCount: Int get() = spokeSummaries.size
    val allCoreCompleted: Boolean get() = coreCompletedCount == coreTotalCount
}

data class SpokeProbeInput(
    val id: IntegrationId,
    val enabled: Boolean,
    val appInstalled: Boolean,
    val permissionGranted: Boolean
)

object SetupStatusResolver {

    fun resolveSpokeStatus(input: SpokeProbeInput): SpokeLiveStatus = when {
        !input.enabled -> SpokeLiveStatus.OFF
        !input.appInstalled -> SpokeLiveStatus.APP_MISSING
        !input.permissionGranted -> SpokeLiveStatus.NEEDS_PERMISSION
        else -> SpokeLiveStatus.READY
    }

    fun resolve(
        taskCount: Int,
        dungeonRunCount: Int,
        uiCustomized: Boolean,
        hasExportedBackup: Boolean,
        spokeProbes: List<SpokeProbeInput>
    ): SetupChecklistSnapshot {
        val core = listOf(
            CoreChecklistItem(
                id = "core_first_task",
                title = "Add your first task",
                subtitle = "Create a task in Today to earn real Boss damage and dungeon steps.",
                optional = false,
                completed = taskCount > 0,
                targetActionLabel = if (taskCount > 0) "Done" else "Go to Today"
            ),
            CoreChecklistItem(
                id = "core_first_boss_run",
                title = "Start your first weekly boss run",
                subtitle = "Optional — open Journey to begin moving across your 2D procedural map.",
                optional = true,
                completed = dungeonRunCount > 0,
                targetActionLabel = if (dungeonRunCount > 0) "Done" else "Open Journey"
            ),
            CoreChecklistItem(
                id = "core_customize_theme",
                title = "Customize your theme or try Simple Mode",
                subtitle = "Optional — pick a preset, reroll a palette, or switch to calm flat mode.",
                optional = true,
                completed = uiCustomized,
                targetActionLabel = if (uiCustomized) "Done" else "Appearance"
            ),
            CoreChecklistItem(
                id = "core_export_backup",
                title = "Export a first local JSON backup",
                subtitle = "Optional — store an allow-list backup anywhere via Android SAF.",
                optional = true,
                completed = hasExportedBackup,
                targetActionLabel = if (hasExportedBackup) "Done" else "Export Backup"
            )
        )

        val probeById = spokeProbes.associateBy { it.id }
        val summaries = IntegrationRegistry.all.map { desc ->
            val probe = probeById[desc.id] ?: SpokeProbeInput(
                id = desc.id,
                enabled = false,
                appInstalled = true,
                permissionGranted = true
            )
            val status = resolveSpokeStatus(probe)
            val link = ExternalAppLinks.forSpoke(desc.id)
            SpokeSetupSummary(
                id = desc.id,
                displayName = desc.displayName,
                status = status,
                statusLabel = when (status) {
                    SpokeLiveStatus.READY -> "Ready"
                    SpokeLiveStatus.NEEDS_PERMISSION -> "Needs Permission"
                    SpokeLiveStatus.APP_MISSING -> "App Missing"
                    SpokeLiveStatus.OFF -> "Off"
                },
                nextActionLine = nextActionFor(desc.id, status),
                whatItTiesInto = desc.whatItTiesInto,
                hasInstallLink = link != null
            )
        }

        return SetupChecklistSnapshot(
            coreItems = core,
            spokeSummaries = summaries
        )
    }

    private fun nextActionFor(id: IntegrationId, status: SpokeLiveStatus): String = when (status) {
        SpokeLiveStatus.READY -> when (id) {
            IntegrationId.CURBOX -> "Connected — starts user-confirmed focus locks (no bypass)."
            IntegrationId.ANKI -> "Read-only sync active — review deltas feed Boss damage."
            IntegrationId.TASKS -> "Read-only OpenTasks sync active."
            IntegrationId.CALENDAR -> "Today timeline strip synced read-only."
            IntegrationId.FITNESS_OPENGYM -> "Tap Import JSON anytime to pull workouts & PRs."
            IntegrationId.HEALTH_CONNECT -> "Foreground recovery reads active."
            IntegrationId.FINANCE_ALERTS -> "On-device EGP ledger active — raw text never saved."
        }
        SpokeLiveStatus.APP_MISSING -> when (id) {
            IntegrationId.CURBOX -> "Install Curbox to link focus sessions."
            IntegrationId.ANKI -> "Install AnkiDroid to track review deltas."
            IntegrationId.TASKS -> "Install Tasks.org to mirror external lists."
            IntegrationId.HEALTH_CONNECT -> "Install Health Connect from Play Store."
            IntegrationId.FITNESS_OPENGYM -> "Install openGym or import a JSON backup."
            IntegrationId.CALENDAR,
            IntegrationId.FINANCE_ALERTS -> "Open Setup Wizard to continue."
        }
        SpokeLiveStatus.NEEDS_PERMISSION -> when (id) {
            IntegrationId.CURBOX -> "Approve Habitat inside Curbox → Connected Apps."
            IntegrationId.ANKI -> "Grant AnkiDroid access & enable AnkiDroid API."
            IntegrationId.TASKS -> "Grant READ_TASKS permission to mirror tasks."
            IntegrationId.CALENDAR -> "Grant READ_CALENDAR for the Today timeline strip."
            IntegrationId.HEALTH_CONNECT -> "Grant read-only Health Connect permissions."
            IntegrationId.FINANCE_ALERTS -> "Enable Notification Access (allow restricted settings) or SMS scan."
            IntegrationId.FITNESS_OPENGYM -> "Open Setup Wizard to pick your openGym JSON."
        }
        SpokeLiveStatus.OFF -> when (id) {
            IntegrationId.CURBOX -> "Optional: link focus sessions with zero bypass controls."
            IntegrationId.ANKI -> "Optional: pull daily AnkiDroid reviews read-only."
            IntegrationId.TASKS -> "Optional: mirror Tasks.org lists read-only."
            IntegrationId.CALENDAR -> "Optional: show today's schedule strip on Today."
            IntegrationId.FITNESS_OPENGYM -> "Optional: import openGym JSON for PR Crits."
            IntegrationId.HEALTH_CONNECT -> "Optional: read steps, sleep & HR in foreground."
            IntegrationId.FINANCE_ALERTS -> "Optional: parse CIB, InstaPay, Telda & NBE locally."
        }
    }

    /** Detects whether the user has meaningfully customized theme/appearance from fresh defaults. */
    fun isUiCustomized(config: HabitatUiConfig): Boolean {
        val defaults = HabitatUiConfig()
        return config.simpleMode != defaults.simpleMode ||
            config.paletteMode != defaults.paletteMode ||
            config.activePresetId != defaults.activePresetId ||
            config.backgroundStyle != defaults.backgroundStyle ||
            config.accentHex != defaults.accentHex ||
            config.backgroundHex != defaults.backgroundHex ||
            config.customPresets.isNotEmpty()
    }
}
