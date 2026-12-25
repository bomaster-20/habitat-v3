package com.habitat.companion.v3.core.domain.model

/**
 * Pure Kotlin registry of all 7 Tier-1 locked Habitat spokes (ADR-0003).
 * ZERO android.* imports.
 */
enum class IntegrationId {
    CURBOX,
    TASKS,
    CALENDAR,
    ANKI,
    FITNESS_OPENGYM,
    HEALTH_CONNECT,
    FINANCE_ALERTS
}

enum class IntegrationTier {
    ACTIVE_SLICE_3,
    ACTIVE_SLICE_4
}

data class IntegrationDescriptor(
    val id: IntegrationId,
    val displayName: String,
    val packagePath: String,
    val tier: IntegrationTier,
    val summary: String,
    val whatItTiesInto: String,
    val requiredAppPackage: String?,
    val requiredPermissionsNote: String,
    val isReadOnly: Boolean,
    val isImmutableLock: Boolean = false,
    val deactivationNote: String
) {
    val isActive: Boolean
        get() = tier == IntegrationTier.ACTIVE_SLICE_3 || tier == IntegrationTier.ACTIVE_SLICE_4
}

object IntegrationRegistry {
    val all: List<IntegrationDescriptor> = listOf(
        IntegrationDescriptor(
            id = IntegrationId.CURBOX,
            displayName = "Curbox",
            packagePath = "integration.curbox",
            tier = IntegrationTier.ACTIVE_SLICE_3,
            summary = "Local Binder AIDL v7 bridge to start user-confirmed focus sessions and observe live focus state.",
            whatItTiesInto = "Completed focus sessions deal Boss damage & record Activity Heatmap entries.",
            requiredAppPackage = "neth.iecal.curbox",
            requiredPermissionsNote = "No Android manifest permission needed. Approval is granted interactively inside Curbox (connected apps).",
            isReadOnly = false,
            isImmutableLock = true,
            deactivationNote = "Deactivating the Curbox spoke never disables, pauses, or bypasses an active Curbox lock inside Curbox itself. Anti-uninstall lives in Curbox Commitment Lock."
        ),
        IntegrationDescriptor(
            id = IntegrationId.ANKI,
            displayName = "AnkiDroid",
            packagePath = "integration.anki",
            tier = IntegrationTier.ACTIVE_SLICE_3,
            summary = "Strictly read-only deck & review counter pull via AnkiDroid's FlashCardsContract.",
            whatItTiesInto = "Idempotent daily review count deltas feed the Today Anki card, Boss damage, and Activity Heatmap.",
            requiredAppPackage = "com.ichi2.anki",
            requiredPermissionsNote = "AnkiDroid requires com.ichi2.anki.permission.READ_WRITE_DATABASE even for reads — Habitat executes ZERO writes (ContentResolver.query only). Enable AnkiDroid API in AnkiDroid settings.",
            isReadOnly = true,
            deactivationNote = "Turning off AnkiDroid stops foreground review pulls. Previously recorded heatmap entries remain intact."
        ),
        IntegrationDescriptor(
            id = IntegrationId.TASKS,
            displayName = "Tasks.org",
            packagePath = "integration.tasks",
            tier = IntegrationTier.ACTIVE_SLICE_3,
            summary = "Foreground read-only sync against the OpenTasks ContentProvider (org.tasks.opentasks).",
            whatItTiesInto = "Shows open/completed external tasks on Today and feeds completion deltas into Boss damage & Heatmap.",
            requiredAppPackage = "org.tasks",
            requiredPermissionsNote = "Requests read-only org.tasks.permission.READ_TASKS strictly at activation time (NO WRITE_TASKS). SecurityException and missing providers are handled gracefully.",
            isReadOnly = true,
            deactivationNote = "Habitat's native tasks, bosses, relics, and heatmap keep working identically when Tasks.org is off."
        ),
        IntegrationDescriptor(
            id = IntegrationId.CALENDAR,
            displayName = "Calendar",
            packagePath = "integration.calendar",
            tier = IntegrationTier.ACTIVE_SLICE_3,
            summary = "Read-only foreground query of today's device calendar instances (lectures, exams, blocks).",
            whatItTiesInto = "Displays today's schedule inside a compact read-only agenda card on Today.",
            requiredAppPackage = null,
            requiredPermissionsNote = "Requests android.permission.READ_CALENDAR only when activated (never WRITE_CALENDAR).",
            isReadOnly = true,
            deactivationNote = "Revokes in-app agenda queries immediately; your system calendar is never modified."
        ),
        IntegrationDescriptor(
            id = IntegrationId.FITNESS_OPENGYM,
            displayName = "openGym",
            packagePath = "integration.fitness",
            tier = IntegrationTier.ACTIVE_SLICE_4,
            summary = "User-selected SAF JSON backup importer for workouts, volume, and personal records (PRs).",
            whatItTiesInto = "Imported sessions record idempotent Heatmap entries and PRs trigger PR Crit (2.5x) Boss damage.",
            requiredAppPackage = null,
            requiredPermissionsNote = "Zero storage permissions needed — uses Android's system OpenDocument file picker only.",
            isReadOnly = true,
            deactivationNote = "Deactivating hides the openGym card on Today. Previously imported workouts and heatmap blocks remain intact."
        ),
        IntegrationDescriptor(
            id = IntegrationId.HEALTH_CONNECT,
            displayName = "Health Connect",
            packagePath = "integration.healthconnect",
            tier = IntegrationTier.ACTIVE_SLICE_4,
            summary = "Foreground-only Health Connect 1.1.0 reads (steps, sleep, exercise, HR, nutrition, calories).",
            whatItTiesInto = "Compact recovery strip on Today plus idempotent daily activity deltas for Heatmap & Bosses.",
            requiredAppPackage = "com.google.android.apps.healthdata",
            requiredPermissionsNote = "Read-only permissions only: READ_STEPS, READ_SLEEP, READ_EXERCISE, READ_HEART_RATE, READ_NUTRITION, READ_TOTAL_CALORIES_BURNED. Zero background or write permissions.",
            isReadOnly = true,
            deactivationNote = "Stops foreground reads immediately; Habitat never writes to or modifies Health Connect."
        ),
        IntegrationDescriptor(
            id = IntegrationId.FINANCE_ALERTS,
            displayName = "Finance Alerts",
            packagePath = "integration.financealerts",
            tier = IntegrationTier.ACTIVE_SLICE_4,
            summary = "On-device Egypt debit/wallet parser (CIB Arabic, InstaPay, Telda, myCIB, NBE Phone Cash) with 10-min sliding-window deduplication.",
            whatItTiesInto = "Local deduplicated EGP spending & inflow ledger in Hub. Zero raw SMS/notification text is ever stored.",
            requiredAppPackage = null,
            requiredPermissionsNote = "Supports opt-in Notification Access (early-returns when OFF), optional foreground-only READ_SMS inbox scan (NO RECEIVE_SMS), or zero-permission manual alert paste.",
            isReadOnly = true,
            deactivationNote = "Immediately stops notification & SMS parsing. Existing parsed ledger rows stay local until cleared."
        )
    )

    fun descriptorFor(id: IntegrationId): IntegrationDescriptor =
        all.first { it.id == id }
}
