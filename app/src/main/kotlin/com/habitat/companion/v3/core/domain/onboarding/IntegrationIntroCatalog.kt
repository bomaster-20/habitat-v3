package com.habitat.companion.v3.core.domain.onboarding

/**
 * Authoritative intro metadata for all 11 [HabitatModuleId] modules.
 * Grounded strictly in verified capabilities from `docs/DESIGN_BIBLE.md`.
 */
object IntegrationIntroCatalog {

    val all: List<IntegrationIntroSpec> = listOf(
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.CURBOX,
            title = "Curbox",
            tagline = "Immutable focus locks & tamper watch",
            whatItDoes = "Connects over local AIDL v7 to start user-confirmed focus sessions and monitor focus group integrity.",
            howItActsAndPrivacy = "Zero cloud, zero bypass/stop controls. Focus Groups expose sorted packages/websites for exact SHA-256 hash tamper checks; standalone App Blocker, Keyword, and Grayscale groups expose counts and active state only.",
            whatItAddsToHabitat = listOf(
                "Start confirmed focus sessions that earn Time Bank minutes",
                "Exact Focus Group tamper alerts using your editable callouts",
                "Exam-week auto-lockdown hooks when paired with Calendar"
            ),
            interactsWith = listOf(
                HabitatModuleId.CALENDAR,
                HabitatModuleId.GEMINI_AI,
                HabitatModuleId.TASKS_ORG,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.GEMINI_AI,
            title = "AI Study Proof (BYOK)",
            tagline = "Optional user-key study verification",
            whatItDoes = "Evaluates completed study proofs and task difficulty using your own Gemini API key with strict integer reward bounds.",
            howItActsAndPrivacy = "HTTPS-only to generativelanguage.googleapis.com with key stored inside AndroidKeyStore AES-256-GCM (never in backups, logs, or DataStore). Never sends SMS, finance, health, or calendar data. Graceful offline fallback included.",
            whatItAddsToHabitat = listOf(
                "Optional +5m AI Proof Time Bank bonus",
                "Bounded reward overrides (damage/XP clamped deterministically)",
                "Instant synergy discovery alongside Curbox on default setup"
            ),
            interactsWith = listOf(
                HabitatModuleId.CURBOX,
                HabitatModuleId.TASKS_ORG,
                HabitatModuleId.CALENDAR
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.TASKS_ORG,
            title = "Tasks.org",
            tagline = "External task list mirror",
            whatItDoes = "Syncs tasks from OpenTasks (org.tasks.opentasks) into Habitat's dedicated Tasks view.",
            howItActsAndPrivacy = "Foreground-only sync scoped to org.tasks.permission.READ_TASKS (zero background polling). Wave 4 expands optional opt-in write support.",
            whatItAddsToHabitat = listOf(
                "Mirrors open and completed external checklists",
                "Feeds completion deltas into Time Bank, Boss damage, and Heatmap",
                "Links Voice-to-Proof scheduling pipeline with Calendar & Curbox"
            ),
            interactsWith = listOf(
                HabitatModuleId.CALENDAR,
                HabitatModuleId.CURBOX,
                HabitatModuleId.GEMINI_AI,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = true,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.CALENDAR,
            title = "Device Calendar",
            tagline = "Lectures, exams & movie auto-pass windows",
            whatItDoes = "Reads local device calendar instances to surface lectures, exam windows, and Gmail-synced movie tickets.",
            howItActsAndPrivacy = "Uses Android's local CalendarContract provider (zero Gmail OAuth, zero cloud upload). Movie -1h/+1h auto-pass detection uses events already synced to your device calendar.",
            whatItAddsToHabitat = listOf(
                "Single clean agenda card on Today",
                "Exam-week detection blocking Free Weekday Passes & optional Mega Boss mode",
                "Movie window auto-pass cross-checked with Finance cinema tickets"
            ),
            interactsWith = listOf(
                HabitatModuleId.CURBOX,
                HabitatModuleId.ANKI_DROID,
                HabitatModuleId.FINANCE_ALERTS,
                HabitatModuleId.TASKS_ORG,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = true,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.ANKI_DROID,
            title = "AnkiDroid",
            tagline = "Strictly read-only deck & review pulls",
            whatItDoes = "Reads deck metadata and daily review counts via FlashCardsContract to reward consistent spaced repetition.",
            howItActsAndPrivacy = "AnkiDroid names its platform permission READ_WRITE_DATABASE, but Habitat executes ContentResolver.query ONLY — zero writes, zero deck edits, foreground-only. Requires \"Enable AnkiDroid API\" inside AnkiDroid settings.",
            whatItAddsToHabitat = listOf(
                "Two-stage Time Bank earning (S1 +15m, S2 +10m = 25m exact cap)",
                "Review Shield & Recall Chain synergy with Calendar + RPG",
                "Daily review deltas on your 12-week Activity Heatmap"
            ),
            interactsWith = listOf(
                HabitatModuleId.CALENDAR,
                HabitatModuleId.CURBOX,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = true,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.HEALTH_CONNECT,
            title = "Health Connect",
            tagline = "Foreground-only steps, sleep & recovery",
            whatItDoes = "Reads steps, sleep, exercise, heart rate, nutrition, and total calories from Android Health Connect 1.1.0.",
            howItActsAndPrivacy = "Detects Android 14+ system APEX availability via HealthConnectClient.getSdkStatus(context). Strictly foreground-only read permissions (zero READ_HEALTH_DATA_IN_BACKGROUND, zero writes).",
            whatItAddsToHabitat = listOf(
                "2,500-step milestone deltas and recovery strip",
                "Pairs with openGym for Fitness Recovery Combat Loop bonuses",
                "Protects study consistency with real sleep/fatigue context"
            ),
            interactsWith = listOf(
                HabitatModuleId.OPEN_GYM,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = true,
            deviceRoleHint = DeviceRoleHint.PHONE_PRIMARY
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.OPEN_GYM,
            title = "openGym",
            tagline = "Workouts, volume & PR crits",
            whatItDoes = "Imports openGym JSON backups via Android's system file picker to track sessions, sets, volume, and personal records.",
            howItActsAndPrivacy = "Zero broad storage permissions (SAF OpenDocument only). Wave 8 verifies Play Store and GitHub distribution parity alongside Health Connect bridging.",
            whatItAddsToHabitat = listOf(
                "Workout history and PR tracking inside Pulse",
                "PR Crit (25 HP) Boss damage when RPG Engine is active",
                "Fitness Recovery Combat Loop synergy with Health Connect"
            ),
            interactsWith = listOf(
                HabitatModuleId.HEALTH_CONNECT,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.PHONE_PRIMARY
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.FINANCE_ALERTS,
            title = "Egypt Finance Alerts",
            tagline = "On-device EGP ledger & deduplication",
            whatItDoes = "Parses CIB Arabic, InstaPay, Telda, myCIB, and NBE Phone Cash alerts locally using exact integer minor units.",
            howItActsAndPrivacy = "Raw SMS and notification text are NEVER stored. Supports zero-permission manual paste, opt-in Notification Access, or optional foreground READ_SMS (zero RECEIVE_SMS, zero cloud upload).",
            whatItAddsToHabitat = listOf(
                "10-minute sliding-window deduplicated EGP spending ledger",
                "Cinema auto-pass cross-check with Calendar events",
                "Weekly budget dividend & impulse bonus hooks for RPG"
            ),
            interactsWith = listOf(
                HabitatModuleId.CALENDAR,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = true,
            deviceRoleHint = DeviceRoleHint.PHONE_PRIMARY
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.LAN_SYNC,
            title = "Encrypted LAN QR Sync",
            tagline = "Phone ↔ Tablet local Wi-Fi pairing",
            whatItDoes = "Pairs your phone and tablet directly over local Wi-Fi using habitatv3://pair URIs and deterministic LWW/union merging.",
            howItActsAndPrivacy = "Native ECDH P-256 + HKDF-SHA256 + AES-256-GCM with replay protection and explicit revocation. Foreground-only, zero cloud server, zero CAMERA permission (pure-Java ZXing QR rendering).",
            whatItAddsToHabitat = listOf(
                "Phone sensors feed your tablet War Room dashboard",
                "Shared tasks, bosses, relics, ledger & Time Bank entries",
                "Works offline on local routers (AP-isolation safe messaging)"
            ),
            interactsWith = listOf(
                HabitatModuleId.HEALTH_CONNECT,
                HabitatModuleId.FINANCE_ALERTS,
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.TABLET_FRIENDLY
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.RPG_ENGINE,
            title = "RPG Engine",
            tagline = "Optional bosses, dungeon, relics & skills",
            whatItDoes = "Bolts Weekly Bosses, procedural 2D dungeons, deterministic relics, boons, story chapters, and skill trees onto real habits.",
            howItActsAndPrivacy = "100% local and optional — disabling RPG never breaks Today, Tasks, Calendar, Time Bank, Finance, or Curbox. Uses original dark-fantasy pack + local JSON story importer (zero copyrighted bundles).",
            whatItAddsToHabitat = listOf(
                "52-boss rotation, dungeon steps, relic forging & 5-branch skill tree",
                "Boss Defeat +45m Time Bank reward & unlockable themes",
                "Unlocks RPG enhancements across study, fitness & finance synergies"
            ),
            interactsWith = listOf(
                HabitatModuleId.CURBOX,
                HabitatModuleId.ANKI_DROID,
                HabitatModuleId.OPEN_GYM,
                HabitatModuleId.FINANCE_ALERTS,
                HabitatModuleId.GAMBLING_STAKES
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.BOTH
        ),
        IntegrationIntroSpec(
            moduleId = HabitatModuleId.GAMBLING_STAKES,
            title = "Virtual Stakes & Modes",
            tagline = "Optional risk-reward mini-modes",
            whatItDoes = "Provides 5 transparent, purely virtual risk-reward modes with hard loss caps (Bum Time when RPG is OFF; Gold + Bum Time when RPG is ON).",
            howItActsAndPrivacy = "Zero real money, zero ads, zero Play Billing, deterministic RNG. Exam-week safeguards prevent morale-damaging losses.",
            whatItAddsToHabitat = listOf(
                "Five capped virtual stake modes integrated with Time Bank",
                "Optional Gold stakes when RPG Engine is enabled",
                "Jackpot celebration hooks respecting your chosen celebration style"
            ),
            interactsWith = listOf(
                HabitatModuleId.RPG_ENGINE
            ),
            requiresPermissions = false,
            deviceRoleHint = DeviceRoleHint.BOTH
        )
    )

    private val byId: Map<HabitatModuleId, IntegrationIntroSpec> = all.associateBy { it.moduleId }

    fun specFor(moduleId: HabitatModuleId): IntegrationIntroSpec = byId.getValue(moduleId)
}
