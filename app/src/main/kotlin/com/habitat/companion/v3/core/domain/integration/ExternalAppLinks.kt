package com.habitat.companion.v3.core.domain.integration

import com.habitat.companion.v3.core.domain.model.IntegrationId

/**
 * Pure-Kotlin registry of verified official HTTPS install links, step-by-step Setup Wizard steps,
 * and cross-module synergy relationships for all 7 Tier-1 Habitat spokes (Slice 5B).
 *
 * ZERO android.* imports.
 */
data class ExternalAppLink(
    val spokeId: IntegrationId,
    val appName: String,
    val packageName: String?,
    val installUrl: String,
    val sourceLabel: String
)

enum class WizardStepAction {
    OPEN_INSTALL_LINK,
    OPEN_APP_OR_SETTINGS,
    GRANT_PERMISSION_OR_PICK_FILE,
    REFRESH_STATUS
}

data class SpokeWizardStep(
    val number: Int,
    val title: String,
    val instruction: String,
    val actionLabel: String,
    val action: WizardStepAction
)

data class SpokeSynergyNode(
    val spokeId: IntegrationId,
    val roleCategory: String,
    val feedsInto: String,
    val loopBenefit: String,
    val suggestedPeers: List<IntegrationId>,
    val suggestionReason: String
)

object ExternalAppLinks {
    const val CURBOX_INSTALL_URL = "https://play.google.com/store/apps/details?id=neth.iecal.curbox"
    const val ANKI_INSTALL_URL = "https://play.google.com/store/apps/details?id=com.ichi2.anki"
    const val TASKS_INSTALL_URL = "https://play.google.com/store/apps/details?id=org.tasks"
    const val HEALTH_CONNECT_INSTALL_URL = "https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata"
    const val OPENGYM_INSTALL_URL = "https://github.com/DuarteSantos8/openGym/releases"

    private val linksBySpoke: Map<IntegrationId, ExternalAppLink> = mapOf(
        IntegrationId.CURBOX to ExternalAppLink(
            spokeId = IntegrationId.CURBOX,
            appName = "Curbox",
            packageName = "neth.iecal.curbox",
            installUrl = CURBOX_INSTALL_URL,
            sourceLabel = "Google Play"
        ),
        IntegrationId.ANKI to ExternalAppLink(
            spokeId = IntegrationId.ANKI,
            appName = "AnkiDroid",
            packageName = "com.ichi2.anki",
            installUrl = ANKI_INSTALL_URL,
            sourceLabel = "Google Play"
        ),
        IntegrationId.TASKS to ExternalAppLink(
            spokeId = IntegrationId.TASKS,
            appName = "Tasks.org",
            packageName = "org.tasks",
            installUrl = TASKS_INSTALL_URL,
            sourceLabel = "Google Play"
        ),
        IntegrationId.HEALTH_CONNECT to ExternalAppLink(
            spokeId = IntegrationId.HEALTH_CONNECT,
            appName = "Health Connect",
            packageName = "com.google.android.apps.healthdata",
            installUrl = HEALTH_CONNECT_INSTALL_URL,
            sourceLabel = "Google Play"
        ),
        IntegrationId.FITNESS_OPENGYM to ExternalAppLink(
            spokeId = IntegrationId.FITNESS_OPENGYM,
            appName = "openGym",
            packageName = null,
            installUrl = OPENGYM_INSTALL_URL,
            sourceLabel = "GitHub Releases"
        )
    )

    val all: List<ExternalAppLink> = linksBySpoke.values.toList()

    fun forSpoke(id: IntegrationId): ExternalAppLink? = linksBySpoke[id]
}

object SpokeSetupWizardRegistry {

    fun stepsFor(id: IntegrationId): List<SpokeWizardStep> = when (id) {
        IntegrationId.CURBOX -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Install Curbox",
                instruction = "Install Curbox from Google Play (or keep your existing release/debug build). Habitat discovers both flavors automatically.",
                actionLabel = "Install App",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 2,
                title = "Review v8 & Commitment Lock",
                instruction = "Play Store Curbox v8 shares AIDL v7 (UI hider & grayscale aren't on the Play flavor). Enable anti-uninstall inside Curbox's own Commitment Lock.",
                actionLabel = "Open Curbox Settings",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Approve Connected App",
                instruction = "Launch Curbox's interactive approval dialog so Habitat can read active focus status and start user-confirmed sessions (zero bypass or stop controls).",
                actionLabel = "Approve in Curbox",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Live Connection",
                instruction = "Run a foreground status check to confirm AIDL v7 binds cleanly and lists your focus groups.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.ANKI -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Install AnkiDroid",
                instruction = "Install AnkiDroid from Google Play if you haven't already.",
                actionLabel = "Install App",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 2,
                title = "Enable AnkiDroid API",
                instruction = "Open AnkiDroid → Settings → Advanced → turn ON \"Enable AnkiDroid API\" so read-only queries succeed.",
                actionLabel = "Open AnkiDroid",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Grant Read Access",
                instruction = "AnkiDroid requires READ_WRITE_DATABASE for FlashCardsContract queries, but Habitat performs strictly read-only SELECT queries (zero writes).",
                actionLabel = "Grant Anki Access",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Deck Sync",
                instruction = "Pull your read-only deck due counts and establish today's idempotent review baseline.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.TASKS -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Install Tasks.org",
                instruction = "Install Tasks.org from Google Play to mirror external task lists alongside Habitat's native tasks & subtasks.",
                actionLabel = "Install App",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 2,
                title = "Check Local Lists",
                instruction = "Open Tasks.org once to initialize its OpenTasks provider (org.tasks.opentasks).",
                actionLabel = "Open Tasks.org",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Grant READ_TASKS Only",
                instruction = "Approve read-only org.tasks.permission.READ_TASKS access. Habitat never requests WRITE_TASKS.",
                actionLabel = "Grant Read Tasks",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Provider Status",
                instruction = "Run a foreground read to confirm open/completed counts load cleanly.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.CALENDAR -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Use System Calendar",
                instruction = "No extra app install required. Habitat reads directly from your device's existing calendar provider.",
                actionLabel = "Refresh Info",
                action = WizardStepAction.REFRESH_STATUS
            ),
            SpokeWizardStep(
                number = 2,
                title = "Verify Today's Calendars",
                instruction = "Make sure your lecture, exam, or deep-work calendars are visible and synced inside your Calendar app.",
                actionLabel = "Open App Settings",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Grant READ_CALENDAR",
                instruction = "Grant read-only READ_CALENDAR permission so today's blocks appear inside the Today Timeline strip (never WRITE_CALENDAR).",
                actionLabel = "Allow Read Calendar",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Agenda Strip",
                instruction = "Refresh to confirm today's time blocks populate beside your expandable tasks.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.FITNESS_OPENGYM -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Install openGym",
                instruction = "Get the latest openGym release APK from GitHub Releases if you want local workout & PR tracking.",
                actionLabel = "Install App",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 2,
                title = "Export JSON Backup",
                instruction = "Inside openGym, export a local JSON backup file to your phone storage or Drive.",
                actionLabel = "Open openGym Page",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 3,
                title = "Pick Backup via SAF",
                instruction = "Select your exported openGym JSON via Android's system file picker (zero storage permissions). PRs trigger 2.5× PR Crit Boss damage.",
                actionLabel = "Pick openGym JSON",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Confirm Imported PRs",
                instruction = "Verify latest workout volume, sets, and PR count inside Pulse or Today.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.HEALTH_CONNECT -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Install Health Connect",
                instruction = "On Android 13 and below install Health Connect from Google Play. Android 14+ includes it as a system module.",
                actionLabel = "Install App",
                action = WizardStepAction.OPEN_INSTALL_LINK
            ),
            SpokeWizardStep(
                number = 2,
                title = "Connect a Data Source",
                instruction = "Ensure Samsung Health, Pixel Watch, or another tracker writes steps, sleep, or workouts into Health Connect.",
                actionLabel = "Open App Settings",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Grant Read-Only Permissions",
                instruction = "Approve foreground read access (steps, sleep, exercise, HR, nutrition, calories). Zero background or write permissions are requested.",
                actionLabel = "Grant Health Access",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Recovery Summary",
                instruction = "Refresh to pull today's foreground summary and record idempotent 2,500-step milestone deltas.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )

        IntegrationId.FINANCE_ALERTS -> listOf(
            SpokeWizardStep(
                number = 1,
                title = "Zero Extra App Required",
                instruction = "Habitat parses CIB Arabic, InstaPay, Telda, myCIB, and NBE Phone Cash alerts locally on-device with zero raw message storage.",
                actionLabel = "Refresh Info",
                action = WizardStepAction.REFRESH_STATUS
            ),
            SpokeWizardStep(
                number = 2,
                title = "Allow Restricted Settings (If Sideloaded)",
                instruction = "For sideloaded APKs on Android 13+, open App Info → ⋮ → \"Allow restricted settings\" before enabling Notification Access or READ_SMS.",
                actionLabel = "Open App Info",
                action = WizardStepAction.OPEN_APP_OR_SETTINGS
            ),
            SpokeWizardStep(
                number = 3,
                title = "Enable Notification Access (or READ_SMS)",
                instruction = "Turn on Notification Access for live deduplicated alerts, or use optional foreground READ_SMS / Dry-Run Paste (zero RECEIVE_SMS).",
                actionLabel = "Notification Access",
                action = WizardStepAction.GRANT_PERMISSION_OR_PICK_FILE
            ),
            SpokeWizardStep(
                number = 4,
                title = "Verify Local Ledger",
                instruction = "Check that parsed EGP inflow/outflow entries appear tokenized in Pulse & Hub with 10-min sliding-window dedup.",
                actionLabel = "Check Live Status",
                action = WizardStepAction.REFRESH_STATUS
            )
        )
    }
}

object SpokeSynergyGraph {
    val allNodes: List<SpokeSynergyNode> = listOf(
        SpokeSynergyNode(
            spokeId = IntegrationId.CURBOX,
            roleCategory = "Focus",
            feedsInto = "Boss Damage & Heatmap",
            loopBenefit = "Lock distractions while executing deep-work study or coding sessions.",
            suggestedPeers = listOf(IntegrationId.ANKI, IntegrationId.TASKS),
            suggestionReason = "Pair immutable focus blocks with AnkiDroid reviews and Tasks.org checklists."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.ANKI,
            roleCategory = "Study",
            feedsInto = "Heatmap & Boss Damage",
            loopBenefit = "Every review delta feeds today's heatmap intensity and chips down the Weekly Boss.",
            suggestedPeers = listOf(IntegrationId.CURBOX, IntegrationId.CALENDAR),
            suggestionReason = "Lock Anki sessions in Curbox and schedule review blocks on Calendar."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.TASKS,
            roleCategory = "Execution",
            feedsInto = "Boss Damage & Today List",
            loopBenefit = "Mirrors external task completions alongside Habitat's expandable subtasks.",
            suggestedPeers = listOf(IntegrationId.CALENDAR, IntegrationId.CURBOX),
            suggestionReason = "See Calendar time blocks right next to tasks and start focused blocks in Curbox."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.CALENDAR,
            roleCategory = "Schedule",
            feedsInto = "Today Timeline Strip",
            loopBenefit = "Places lectures, exams, and deep-work blocks right above your task list.",
            suggestedPeers = listOf(IntegrationId.TASKS, IntegrationId.CURBOX),
            suggestionReason = "Turn scheduled blocks into actionable tasks and distraction-free focus sprints."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.FITNESS_OPENGYM,
            roleCategory = "Training",
            feedsInto = "Heatmap & 2.5× PR Crits",
            loopBenefit = "Imported sessions fill your 12-week heatmap; personal records deal 2.5× PR Crit Boss damage.",
            suggestedPeers = listOf(IntegrationId.HEALTH_CONNECT),
            suggestionReason = "Pair lifting PRs with Health Connect sleep, steps, and recovery metrics."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.HEALTH_CONNECT,
            roleCategory = "Recovery",
            feedsInto = "Pulse Summary & Step Deltas",
            loopBenefit = "Balances boss grinds with sleep, heart rate, nutrition, and 2,500-step milestones.",
            suggestedPeers = listOf(IntegrationId.FITNESS_OPENGYM),
            suggestionReason = "Combine daily recovery signals with openGym workout sessions in Pulse."
        ),
        SpokeSynergyNode(
            spokeId = IntegrationId.FINANCE_ALERTS,
            roleCategory = "Finance",
            feedsInto = "Local EGP Ledger",
            loopBenefit = "Tracks deduplicated EGP spending & inflow privately on-device with zero raw SMS retention.",
            suggestedPeers = listOf(IntegrationId.CALENDAR),
            suggestionReason = "Review recurring bills alongside your upcoming monthly schedule."
        )
    )

    private val byId = allNodes.associateBy { it.spokeId }

    fun nodeFor(id: IntegrationId): SpokeSynergyNode = byId.getValue(id)

    fun suggestedInactivePeers(
        activatedId: IntegrationId,
        enabledSpokes: Set<IntegrationId>
    ): List<IntegrationId> = nodeFor(activatedId).suggestedPeers.filter { it !in enabledSpokes }
}
