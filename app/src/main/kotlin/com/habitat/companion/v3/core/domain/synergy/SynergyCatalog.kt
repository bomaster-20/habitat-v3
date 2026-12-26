package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId

/**
 * Immutable Wave 11 rule catalog built directly over [SynergyRegistry] so module gates
 * and canonical titles have a single source of truth.
 * Pure Kotlin — ZERO `android.*` imports, ZERO wall-clock calls.
 */
object SynergyCatalog {

    private const val ONE_DAY_MS: Long = 24L * 60L * 60L * 1000L
    private const val TWELVE_HOURS_MS: Long = 12L * 60L * 60L * 1000L
    private const val ONE_HOUR_MS: Long = 60L * 60L * 1000L

    val allRules: List<SynergyRuleSpec> = SynergyId.entries.map { id ->
        val base = SynergyRegistry.specFor(id)
        val (cooldownMs, hint) = when (id) {
            SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN ->
                ONE_DAY_MS to "Enable AnkiDroid, Calendar, and RPG Engine and clear a daily review stage."
            SynergyId.FITNESS_RECOVERY_COMBAT_LOOP ->
                TWELVE_HOURS_MS to "Enable openGym, Health Connect, and RPG Engine and sync recovery + workout data."
            SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA ->
                ONE_DAY_MS to "Enable Finance Alerts and Calendar with a configured budget cap."
            SynergyId.EXAM_WEEK_AUTO_LOCKDOWN ->
                ONE_DAY_MS to "Enable Calendar and Curbox with an upcoming exam within 7 days."
            SynergyId.VOICE_TO_PROOF_PIPELINE ->
                ONE_HOUR_MS to "Enable Gemini AI, Tasks.org, Calendar, and Curbox and capture a voice task."
            SynergyId.SENSOR_AND_WAR_ROOM_SPLIT ->
                ONE_HOUR_MS to "Enable LAN Sync and pair a local device or start a focus war-room session."
            SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC ->
                0L to "Keep Curbox and Gemini AI enabled to generate privacy-safe synergy summary cards."
        }
        SynergyRuleSpec(
            id = id,
            title = base.title,
            description = base.description,
            requiredModules = base.requiredModules,
            optionalEnhancerModules = base.enhancedByModules,
            optionalRpgEnhanced = HabitatModuleId.RPG_ENGINE in base.enhancedByModules,
            rewardCooldownMs = cooldownMs,
            discoveryHint = hint
        )
    }

    private val byId: Map<SynergyId, SynergyRuleSpec> = allRules.associateBy { it.id }

    fun ruleFor(id: SynergyId): SynergyRuleSpec = byId.getValue(id)

    /**
     * Validates catalog completeness, uniqueness, copy, cooldown bounds, and module gates.
     * Returns an empty list when valid.
     */
    fun validateSynergyCatalog(rules: List<SynergyRuleSpec> = allRules): List<String> {
        val errors = mutableListOf<String>()
        if (rules.size != 7) {
            errors += "Expected exactly 7 synergy rules, found ${rules.size}."
        }
        val seenIds = mutableSetOf<SynergyId>()
        for (rule in rules) {
            if (!seenIds.add(rule.id)) {
                errors += "Duplicate synergy rule id: ${rule.id}."
            }
            if (rule.title.isBlank()) {
                errors += "Blank title for ${rule.id}."
            }
            if (rule.description.isBlank()) {
                errors += "Blank description for ${rule.id}."
            }
            if (rule.discoveryHint.isBlank()) {
                errors += "Blank discoveryHint for ${rule.id}."
            }
            if (rule.rewardCooldownMs < 0L) {
                errors += "Negative rewardCooldownMs for ${rule.id}: ${rule.rewardCooldownMs}."
            }
            if (rule.requiredModules.isEmpty()) {
                errors += "Empty requiredModules for ${rule.id}."
            }
        }
        val missing = SynergyId.entries.toSet() - seenIds
        if (missing.isNotEmpty()) {
            errors += "Missing synergy ids: $missing."
        }
        return errors
    }
}
