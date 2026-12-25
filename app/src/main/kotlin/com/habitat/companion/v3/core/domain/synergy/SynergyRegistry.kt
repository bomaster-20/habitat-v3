package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId

/**
 * Authoritative registry of all 7 cross-integration synergies.
 */
object SynergyRegistry {

    val all: List<SynergySpec> = listOf(
        SynergySpec(
            id = SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN,
            title = "Anki Review Shield & Recall Chain",
            shortBadge = "Recall Chain",
            description = "Scheduled Anki blocks on Calendar pair with read-only AnkiDroid review deltas to protect streaks and amplify RPG recall rewards.",
            requiredModules = setOf(
                HabitatModuleId.ANKI_DROID,
                HabitatModuleId.CALENDAR,
                HabitatModuleId.RPG_ENGINE
            ),
            enhancedByModules = emptySet(),
            feedsTargetLabel = "Time Bank + Boss Shield",
            celebrationSubtitle = "AnkiDroid, Calendar, and RPG Engine now link review shields."
        ),
        SynergySpec(
            id = SynergyId.FITNESS_RECOVERY_COMBAT_LOOP,
            title = "Fitness Recovery Combat Loop",
            shortBadge = "Recovery Loop",
            description = "openGym workout PRs combine with Health Connect sleep/steps recovery data to drive fair RPG combat crits and rest pacing.",
            requiredModules = setOf(
                HabitatModuleId.OPEN_GYM,
                HabitatModuleId.HEALTH_CONNECT,
                HabitatModuleId.RPG_ENGINE
            ),
            enhancedByModules = emptySet(),
            feedsTargetLabel = "PR Crits + Recovery Buff",
            celebrationSubtitle = "openGym, Health Connect, and RPG Engine now form a recovery loop."
        ),
        SynergySpec(
            id = SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA,
            title = "Finance Budget Dividend & Cinema",
            shortBadge = "Budget & Cinema",
            description = "On-device Finance Alerts cross-check Gmail-synced Calendar cinema tickets for movie auto-pass; RPG adds weekly budget dividend rewards.",
            requiredModules = setOf(
                HabitatModuleId.FINANCE_ALERTS,
                HabitatModuleId.CALENDAR
            ),
            enhancedByModules = setOf(HabitatModuleId.RPG_ENGINE),
            feedsTargetLabel = "Movie Auto-Pass + Dividend",
            celebrationSubtitle = "Finance Alerts and Calendar now cross-check cinema passes."
        ),
        SynergySpec(
            id = SynergyId.EXAM_WEEK_AUTO_LOCKDOWN,
            title = "Exam Week Auto-Lockdown",
            shortBadge = "Exam Shield",
            description = "Calendar exam windows automatically coordinate with Curbox focus locks and block Free Weekday Passes; RPG enhances with Act Mega Boss promotion.",
            requiredModules = setOf(
                HabitatModuleId.CALENDAR,
                HabitatModuleId.CURBOX
            ),
            enhancedByModules = setOf(HabitatModuleId.RPG_ENGINE),
            feedsTargetLabel = "Immutable Focus + Mega Boss",
            celebrationSubtitle = "Calendar and Curbox now coordinate exam-week lockdown rules."
        ),
        SynergySpec(
            id = SynergyId.VOICE_TO_PROOF_PIPELINE,
            title = "Voice-to-Proof Pipeline",
            shortBadge = "Proof Pipeline",
            description = "Tasks.org checklists scheduled on Calendar launch inside Curbox focus sessions and earn verified AI Study Proof rewards via Gemini BYOK.",
            requiredModules = setOf(
                HabitatModuleId.GEMINI_AI,
                HabitatModuleId.TASKS_ORG,
                HabitatModuleId.CALENDAR,
                HabitatModuleId.CURBOX
            ),
            enhancedByModules = emptySet(),
            feedsTargetLabel = "AI Proof + Time Bank",
            celebrationSubtitle = "Tasks, Calendar, Curbox, and AI Proof now run end to end."
        ),
        SynergySpec(
            id = SynergyId.SENSOR_AND_WAR_ROOM_SPLIT,
            title = "Sensor & War Room Split",
            shortBadge = "Phone ↔ Tablet",
            description = "Encrypted local Wi-Fi QR sync turns your phone into the live sensor/SMS collector and your tablet into the wide-screen study war room.",
            requiredModules = setOf(HabitatModuleId.LAN_SYNC),
            enhancedByModules = setOf(
                HabitatModuleId.HEALTH_CONNECT,
                HabitatModuleId.FINANCE_ALERTS,
                HabitatModuleId.RPG_ENGINE
            ),
            feedsTargetLabel = "Encrypted Local Sync",
            celebrationSubtitle = "Encrypted LAN QR Sync now bridges phone sensors and tablet war room."
        ),
        SynergySpec(
            id = SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC,
            title = "Synergy Discovery & Infographic",
            shortBadge = "Core Mesh",
            description = "Lights up immediately on default setup (Curbox + AI Proof) and grows dynamically as additional integrations join the local event bus.",
            requiredModules = setOf(
                HabitatModuleId.CURBOX,
                HabitatModuleId.GEMINI_AI
            ),
            enhancedByModules = emptySet(),
            feedsTargetLabel = "Live Cohesion Graph",
            celebrationSubtitle = "Your core Habitat synergy graph is live and expanding."
        )
    )

    private val byId: Map<SynergyId, SynergySpec> = all.associateBy { it.id }

    fun specFor(id: SynergyId): SynergySpec = byId.getValue(id)
}
