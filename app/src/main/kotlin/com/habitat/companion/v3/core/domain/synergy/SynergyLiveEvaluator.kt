package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.shop.RpgCombinedModifierSnapshot
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedPrivacySanitizer
import java.security.MessageDigest

/**
 * Pure deterministic Wave 11 evaluator for all 7 [SynergyId] cross-module synergies,
 * anti-compound live modifier composition, privacy-safe infographic cards, and 1-hop loop checks.
 *
 * ZERO `android.*` imports, ZERO wall-clock calls, ZERO `org.json`, ZERO unseeded `Random`.
 */
object SynergyLiveEvaluator {

    const val MAX_SEEN_SYNERGY_REFS: Int = 500
    const val MAX_RECENT_ACTIVATIONS: Int = 50
    const val MAX_STAGED_VOICE_CANDIDATES: Int = 25
    const val EXAM_LOCKDOWN_THRESHOLD_DAYS: Int = 7

    /**
     * Strict 1-hop loop prevention: ignores self-emitted synergy and summary events.
     */
    fun isSelfEmittedEvent(event: HabitatEvent): Boolean = when (event) {
        is HabitatEvent.SynergyTriggered,
        is HabitatEvent.SynergyUnlocked,
        is HabitatEvent.WrappedGenerated -> true
        else -> false
    }

    /**
     * Deterministic idempotency key used inside the bounded FIFO `seenSynergyRefs` ring.
     */
    fun buildRefKey(synergyId: SynergyId, sourceEventKey: String): String {
        val clean = sourceEventKey.trim().ifEmpty { "default" }
        return "synergy:${synergyId.name}:$clean"
    }

    /**
     * Evaluates all 7 synergies purely from [input], [alreadyDiscovered], and [seenRefs].
     */
    fun evaluate(
        input: SynergyInputSnapshot,
        alreadyDiscovered: Map<SynergyId, SynergyDiscoveryEntry>,
        seenRefs: Set<String>,
        nowEpochMs: Long,
        localDateIso: String
    ): SynergyEvaluationResult {
        val statuses = linkedMapOf<SynergyId, SynergyRuntimeStatus>()
        val triggered = mutableListOf<SynergyActivationRecord>()
        val newlyDiscovered = mutableListOf<SynergyId>()
        val stagedVoice = mutableListOf<VoiceProofDraftCandidate>()

        val rpgEnabled = HabitatModuleId.RPG_ENGINE in input.enabledModules

        fun recordTrigger(
            id: SynergyId,
            sourceKey: String,
            summaryRaw: String,
            xp: Int,
            gold: Int
        ): SynergyRuntimeStatus {
            val rule = SynergyCatalog.ruleFor(id)
            val refKey = buildRefKey(id, sourceKey)
            // Keep status ACTIVE when the exact source event was already processed (prevents diffKey churn).
            if (refKey in seenRefs) return SynergyRuntimeStatus.ACTIVE
            val lastActivated = alreadyDiscovered[id]?.lastActivatedEpochMs
            if (rule.rewardCooldownMs > 0L && lastActivated != null &&
                (nowEpochMs - lastActivated) in 0L until rule.rewardCooldownMs
            ) {
                return SynergyRuntimeStatus.COOLDOWN
            }
            val grantRpg = rpgEnabled && (HabitatModuleId.RPG_ENGINE in rule.requiredModules || rule.optionalRpgEnhanced)
            triggered += SynergyActivationRecord(
                refKey = refKey,
                synergyId = id,
                epochMs = nowEpochMs,
                localDateIso = localDateIso,
                summarySanitized = WrappedPrivacySanitizer.sanitizeShareText(summaryRaw, maxLen = 140),
                xpDeltaAwarded = if (grantRpg) xp.coerceAtLeast(0) else 0,
                goldDeltaAwarded = if (grantRpg) gold.coerceAtLeast(0) else 0,
                isSyntheticDev = false
            )
            if (id !in alreadyDiscovered) newlyDiscovered += id
            return SynergyRuntimeStatus.ACTIVE
        }

        fun modulesEnabled(id: SynergyId): Boolean =
            input.enabledModules.containsAll(SynergyCatalog.ruleFor(id).requiredModules)

        // 1. ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN
        var recallXpDelta = 0.0
        var reviewShieldActive = false
        run {
            val id = SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else {
                val qualified = input.ankiReviewShieldReady ||
                    input.ankiStage1ClearedToday ||
                    input.ankiStage2ClearedToday
                if (!qualified) {
                    statuses[id] = SynergyRuntimeStatus.STANDBY
                } else {
                    reviewShieldActive = input.ankiReviewShieldReady
                    val rawBonus = (if (input.ankiStage1ClearedToday) 0.05 else 0.0) +
                        (if (input.ankiStage2ClearedToday) 0.05 else 0.0) +
                        (if (input.ankiReviewShieldReady) 0.03 else 0.0) +
                        (if (input.ankiMasteryTag) 0.02 else 0.0)
                    recallXpDelta = rawBonus.coerceIn(0.0, Wave11CombinedCeilings.MAX_RECALL_XP_DELTA)
                    val sFlag = (if (input.ankiStage1ClearedToday) 1 else 0) + (if (input.ankiStage2ClearedToday) 2 else 0)
                    val sourceKey = "$localDateIso:s${sFlag}_sh${if (reviewShieldActive) 1 else 0}"
                    val bonusXp = if (input.ankiMasteryTag) 15 else 12
                    statuses[id] = recordTrigger(
                        id = id,
                        sourceKey = sourceKey,
                        summaryRaw = "Recall chain active (${input.ankiReviewedToday} reviews, shield=${if (reviewShieldActive) "ready" else "off"}).",
                        xp = bonusXp,
                        gold = 5
                    )
                }
            }
        }

        // 2. FITNESS_RECOVERY_COMBAT_LOOP
        var fitAttackDelta = 0.0
        var fitDefenseDelta = 0.0
        run {
            val id = SynergyId.FITNESS_RECOVERY_COMBAT_LOOP
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else if (!input.hasHealthData && !input.workoutSyncedToday && input.gymPrCountToday <= 0) {
                statuses[id] = SynergyRuntimeStatus.STANDBY
            } else {
                val score = input.healthRecoveryScore.coerceIn(0, 100)
                when {
                    !input.hasHealthData && input.workoutSyncedToday -> {
                        fitAttackDelta = 0.05
                        fitDefenseDelta = 0.03
                    }
                    score >= 75 -> {
                        fitAttackDelta = (0.10 + if (input.workoutSyncedToday || input.gymPrCountToday > 0) 0.05 else 0.0)
                            .coerceIn(Wave11CombinedCeilings.MIN_FITNESS_COMBAT_DELTA, Wave11CombinedCeilings.MAX_FITNESS_COMBAT_DELTA)
                        fitDefenseDelta = 0.10
                    }
                    score >= 55 -> {
                        fitAttackDelta = 0.05
                        fitDefenseDelta = 0.05
                    }
                    score >= 40 -> {
                        fitAttackDelta = 0.0
                        fitDefenseDelta = 0.0
                    }
                    else -> {
                        // Gentle rest-day advisory nudge — never punishingly brutal.
                        fitAttackDelta = -0.05
                        fitDefenseDelta = 0.05
                    }
                }
                val qualifiedReward = (input.workoutSyncedToday || input.gymPrCountToday > 0) && score >= 55
                statuses[id] = if (qualifiedReward) {
                    recordTrigger(
                        id = id,
                        sourceKey = "$localDateIso:r${score / 10}_pr${input.gymPrCountToday}",
                        summaryRaw = "Recovery combat loop synced (recovery $score/100, PRs=${input.gymPrCountToday}).",
                        xp = 10,
                        gold = 4
                    )
                } else {
                    if (id !in alreadyDiscovered && score > 0) newlyDiscovered += id
                    SynergyRuntimeStatus.ACTIVE
                }
            }
        }

        // 3. FINANCE_BUDGET_DIVIDEND_AND_CINEMA (strictly merchant-free!)
        var financeGoldDelta = 0.0
        var cinemaPassEligible = false
        run {
            val id = SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else {
                cinemaPassEligible = input.financeMatchedCinemaCount > 0 || input.calendarAutoPassActive
                if (!input.financeDividendEligible && !cinemaPassEligible) {
                    statuses[id] = SynergyRuntimeStatus.STANDBY
                } else {
                    if (input.financeDividendEligible && rpgEnabled) {
                        financeGoldDelta = (0.08 + if (input.financeDividendTag) 0.07 else 0.0)
                            .coerceIn(0.0, Wave11CombinedCeilings.MAX_FINANCE_DIVIDEND_GOLD_DELTA)
                    }
                    statuses[id] = if (input.financeDividendEligible) {
                        val currency = input.financeCurrencyCode.trim().uppercase().ifEmpty { "EGP" }
                        recordTrigger(
                            id = id,
                            sourceKey = "$localDateIso:div1_cin${input.financeMatchedCinemaCount}",
                            summaryRaw = "Budget dividend eligible ($currency, cinema passes=${input.financeMatchedCinemaCount}).",
                            xp = 10,
                            gold = if (input.financeDividendTag) 12 else 8
                        )
                    } else {
                        if (id !in alreadyDiscovered) newlyDiscovered += id
                        SynergyRuntimeStatus.ACTIVE
                    }
                }
            }
        }

        // 4. EXAM_WEEK_AUTO_LOCKDOWN (tightening/advisory ONLY — zero lock bypass!)
        var examLockdownRecommended = false
        var examLabelSanitized: String? = null
        var examDaysRemainingClean: Int? = null
        run {
            val id = SynergyId.EXAM_WEEK_AUTO_LOCKDOWN
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else {
                val days = input.examDaysRemaining?.takeIf { it >= 0 }
                val withinWindow = input.examWindowActive || (days != null && days <= EXAM_LOCKDOWN_THRESHOLD_DAYS)
                if (!withinWindow) {
                    statuses[id] = SynergyRuntimeStatus.STANDBY
                } else {
                    examLockdownRecommended = true
                    examDaysRemainingClean = days
                    examLabelSanitized = input.examWindowLabel?.let {
                        WrappedPrivacySanitizer.sanitizeShareText(it, maxLen = 60).takeIf { s -> s.isNotEmpty() }
                    }
                    val daysKey = days?.toString() ?: "active"
                    statuses[id] = recordTrigger(
                        id = id,
                        sourceKey = "$localDateIso:exam_$daysKey",
                        summaryRaw = "Exam lockdown advisory active${days?.let { " ($it day(s) remaining)" } ?: ""}.",
                        xp = 0,
                        gold = 0
                    )
                }
            }
        }

        // 5. VOICE_TO_PROOF_PIPELINE (strictly staged draft — autoApproved = false!)
        run {
            val id = SynergyId.VOICE_TO_PROOF_PIPELINE
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else {
                val cleanTitles = input.pendingVoiceTaskTitles
                    .map { WrappedPrivacySanitizer.sanitizeShareText(it, maxLen = 64) }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(MAX_STAGED_VOICE_CANDIDATES)
                if (cleanTitles.isEmpty()) {
                    statuses[id] = SynergyRuntimeStatus.STANDBY
                } else {
                    cleanTitles.forEachIndexed { idx, title ->
                        val digest = sha256Hex("$localDateIso|$idx|$title").take(12)
                        stagedVoice += VoiceProofDraftCandidate(
                            candidateId = "vdraft_$digest",
                            sanitizedTitle = title,
                            capturedAtEpochMs = nowEpochMs,
                            autoApproved = false
                        )
                    }
                    statuses[id] = recordTrigger(
                        id = id,
                        sourceKey = "$localDateIso:voice_${cleanTitles.size}_${sha256Hex(cleanTitles.joinToString("|")).take(8)}",
                        summaryRaw = "Staged ${cleanTitles.size} draft Study Proof candidate(s) awaiting verification.",
                        xp = 0,
                        gold = 0
                    )
                }
            }
        }

        // 6. SENSOR_AND_WAR_ROOM_SPLIT (strictly read-only — zero new permissions!)
        var warRoomSplitActive = false
        run {
            val id = SynergyId.SENSOR_AND_WAR_ROOM_SPLIT
            if (!modulesEnabled(id)) {
                statuses[id] = SynergyRuntimeStatus.MODULE_DISABLED
            } else {
                warRoomSplitActive = input.curboxFocusActive || input.lanSyncPeerConnected || input.lanSyncRecentMerge
                if (!warRoomSplitActive) {
                    statuses[id] = SynergyRuntimeStatus.STANDBY
                } else {
                    statuses[id] = recordTrigger(
                        id = id,
                        sourceKey = "$localDateIso:wr_f${if (input.curboxFocusActive) 1 else 0}_p${if (input.lanSyncPeerConnected) 1 else 0}_m${if (input.lanSyncRecentMerge) 1 else 0}",
                        summaryRaw = "War Room split ready (focus=${if (input.curboxFocusActive) "on" else "off"}, peer=${if (input.lanSyncPeerConnected) "linked" else "idle"}).",
                        xp = 0,
                        gold = 0
                    )
                }
            }
        }

        // 7. SYNERGY_DISCOVERY_AND_INFOGRAPHIC (exact 7 sanitized cards!)
        run {
            val id = SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC
            statuses[id] = if (modulesEnabled(id)) {
                if (id !in alreadyDiscovered) newlyDiscovered += id
                SynergyRuntimeStatus.ACTIVE
            } else {
                SynergyRuntimeStatus.MODULE_DISABLED
            }
        }

        val activeBuffs = SynergyTransientBuffs(
            recallChainXpBonusDelta = recallXpDelta,
            reviewShieldActive = reviewShieldActive,
            fitnessCombatAttackDelta = fitAttackDelta,
            fitnessDefenseDelta = fitDefenseDelta,
            financeDividendGoldBonusDelta = financeGoldDelta,
            cinemaPassTokenEligible = cinemaPassEligible,
            examLockdownRecommended = examLockdownRecommended,
            examWindowLabel = examLabelSanitized,
            examDaysRemaining = examDaysRemainingClean,
            stagedVoiceProofDraftsCount = stagedVoice.size,
            warRoomSplitActive = warRoomSplitActive,
            revealFullMapForScout = input.revealFullMapForScout
        ).sanitized()

        val cards = buildInfographicCards(
            statuses = statuses,
            buffs = activeBuffs,
            input = input,
            discoveredCount = (alreadyDiscovered.keys + newlyDiscovered).size
        )

        val preliminary = SynergyEvaluationResult(
            statusesById = statuses,
            activeBuffs = activeBuffs,
            newlyTriggeredRecords = triggered,
            newlyDiscoveredIds = newlyDiscovered.distinct(),
            stagedVoiceCandidates = stagedVoice,
            infographicCards = cards,
            diffKey = ""
        )
        return preliminary.copy(diffKey = computeSynergyDiffKey(preliminary))
    }

    /**
     * Builds exactly **7** privacy-sanitized [SynergyInfographicCard] items (one per [SynergyId]).
     */
    fun buildInfographicCards(
        statuses: Map<SynergyId, SynergyRuntimeStatus>,
        buffs: SynergyTransientBuffs,
        input: SynergyInputSnapshot,
        discoveredCount: Int
    ): List<SynergyInfographicCard> {
        return SynergyId.entries.map { id ->
            val rule = SynergyCatalog.ruleFor(id)
            val status = statuses[id] ?: SynergyRuntimeStatus.MODULE_DISABLED
            val (metricRaw, explanationRaw) = when (id) {
                SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN -> {
                    val pct = (buffs.recallChainXpBonusDelta * 100.0).toInt()
                    val shield = if (buffs.reviewShieldActive) "Shield ready" else "Shield standby"
                    "+$pct% recall XP | $shield" to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "${input.ankiReviewedToday} reviews tracked today across linked exam decks."
                    }
                }
                SynergyId.FITNESS_RECOVERY_COMBAT_LOOP -> {
                    val atkPct = (buffs.fitnessCombatAttackDelta * 100.0).toInt()
                    val defPct = (buffs.fitnessDefenseDelta * 100.0).toInt()
                    val atkSign = if (atkPct >= 0) "+" else ""
                    val defSign = if (defPct >= 0) "+" else ""
                    "Recovery ${input.healthRecoveryScore}/100 | ATK $atkSign$atkPct% DEF $defSign$defPct%" to when {
                        status == SynergyRuntimeStatus.MODULE_DISABLED -> rule.discoveryHint
                        input.hasHealthData && input.healthRecoveryScore in 1..39 -> "Rest-day pacing active with gentle protection."
                        else -> "Links daily recovery and workouts to combat pacing."
                    }
                }
                SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA -> {
                    val goldPct = (buffs.financeDividendGoldBonusDelta * 100.0).toInt()
                    val pass = if (buffs.cinemaPassTokenEligible) "Cinema pass ready" else "No pass window"
                    "+$goldPct% dividend | $pass" to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "Aggregated local budget check only; no merchant names included."
                    }
                }
                SynergyId.EXAM_WEEK_AUTO_LOCKDOWN -> {
                    val metric = when {
                        buffs.examLockdownRecommended && buffs.examDaysRemaining != null ->
                            "Advisory ON (${buffs.examDaysRemaining}d left)"
                        buffs.examLockdownRecommended -> "Advisory ON"
                        else -> "Advisory standby"
                    }
                    metric to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "Tightening recommendation only; Curbox hard locks stay immutable."
                    }
                }
                SynergyId.VOICE_TO_PROOF_PIPELINE -> {
                    "${buffs.stagedVoiceProofDraftsCount} draft(s) pending review" to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "Draft candidates always require manual Study Proof verification."
                    }
                }
                SynergyId.SENSOR_AND_WAR_ROOM_SPLIT -> {
                    val state = if (buffs.warRoomSplitActive) "Split ready" else "Idle"
                    state to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "Read-only local focus and encrypted LAN split coordination."
                    }
                }
                SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC -> {
                    "$discoveredCount / ${SynergyId.entries.size} discovered" to if (status == SynergyRuntimeStatus.MODULE_DISABLED) {
                        rule.discoveryHint
                    } else {
                        "Privacy-sanitized local summary across all 7 synergies."
                    }
                }
            }
            SynergyInfographicCard(
                cardId = "synergy_card_${id.name.lowercase()}",
                synergyId = id,
                title = WrappedPrivacySanitizer.sanitizeShareText(rule.title, maxLen = 64),
                metricLine = WrappedPrivacySanitizer.sanitizeShareText(metricRaw, maxLen = 64),
                explanationLine = WrappedPrivacySanitizer.sanitizeShareText(explanationRaw, maxLen = 120),
                status = status,
                isSafeToShare = true
            )
        }
    }

    /**
     * Pure, non-mutating anti-compound modifier composition:
     * `(baseConfig, skillMods + relicMods, synergyBuffs) -> effectiveConfig`
     * strictly clamped within [Wave11CombinedCeilings].
     *
     * Calling this twice with the same inputs produces bit-identical results.
     */
    fun composeEffectiveConfigs(
        baseReward: RpgRewardConfig,
        baseBoss: BossConfig,
        baseDungeon: DungeonConfig,
        baseCombat: CombatConfig,
        combinedSkillRelic: RpgCombinedModifierSnapshot,
        synergyBuffs: SynergyTransientBuffs
    ): EffectiveRpgConfigs {
        val cleanBuffs = synergyBuffs.sanitized()
        val srReward = combinedSkillRelic.applyToRewardConfig(baseReward)
        val srBoss = combinedSkillRelic.applyToBossConfig(baseBoss)
        val srDungeon = combinedSkillRelic.applyToDungeonConfig(baseDungeon)
        val srCombat = combinedSkillRelic.applyToCombatConfig(baseCombat)

        val effectiveReward = srReward.copy(
            xpMultiplier = (srReward.xpMultiplier + cleanBuffs.recallChainXpBonusDelta)
                .coerceIn(0.0, Wave11CombinedCeilings.MAX_XP_MULTIPLIER),
            goldMultiplier = (srReward.goldMultiplier + cleanBuffs.financeDividendGoldBonusDelta)
                .coerceIn(0.0, Wave11CombinedCeilings.MAX_GOLD_MULTIPLIER),
            penaltyMultiplier = srReward.penaltyMultiplier
                .coerceIn(Wave11CombinedCeilings.MIN_PENALTY_MULTIPLIER, RpgRewardConfig.MAX_MULTIPLIER)
        ).sanitized()

        val effectiveBoss = srBoss.copy(
            damageMultiplier = srBoss.damageMultiplier
                .coerceIn(0.1, Wave11CombinedCeilings.MAX_BOSS_DAMAGE_MULTIPLIER)
        ).sanitized()

        val effectiveDungeon = srDungeon.copy(
            shrineHealPercent = srDungeon.shrineHealPercent
                .coerceIn(baseDungeon.sanitized().shrineHealPercent, Wave11CombinedCeilings.MAX_SHRINE_HEAL_PERCENT),
            trapDamagePercent = srDungeon.trapDamagePercent
                .coerceIn(Wave11CombinedCeilings.MIN_TRAP_DAMAGE_PERCENT, baseDungeon.sanitized().trapDamagePercent)
        ).sanitized()

        val effectiveCombat = srCombat.copy(
            attackMultiplier = (srCombat.attackMultiplier + cleanBuffs.fitnessCombatAttackDelta)
                .coerceIn(0.1, Wave11CombinedCeilings.MAX_ATTACK_MULTIPLIER),
            defenseMultiplier = (srCombat.defenseMultiplier + cleanBuffs.fitnessDefenseDelta)
                .coerceIn(0.1, Wave11CombinedCeilings.MAX_DEFENSE_MULTIPLIER),
            critChance = srCombat.critChance.coerceIn(0.0, Wave11CombinedCeilings.MAX_CRIT_CHANCE),
            critMultiplier = srCombat.critMultiplier.coerceIn(1.0, Wave11CombinedCeilings.MAX_CRIT_MULTIPLIER),
            fleeSuccessChance = srCombat.fleeSuccessChance.coerceIn(0.0, Wave11CombinedCeilings.MAX_FLEE_SUCCESS_CHANCE),
            permadeathGoldFeeRatio = srCombat.permadeathGoldFeeRatio
                .coerceIn(Wave11CombinedCeilings.MIN_PERMADEATH_GOLD_FEE_RATIO, 1.0)
        ).sanitized()

        return EffectiveRpgConfigs(
            rewardConfig = effectiveReward,
            bossConfig = effectiveBoss,
            dungeonConfig = effectiveDungeon,
            combatConfig = effectiveCombat,
            revealFullMapForScout = combinedSkillRelic.revealFullMapForScout || cleanBuffs.revealFullMapForScout
        )
    }

    /**
     * Deterministic timestamp-independent SHA-256 content diff key to skip redundant writes.
     */
    fun computeSynergyDiffKey(result: SynergyEvaluationResult): String {
        val sb = StringBuilder(256)
        SynergyId.entries.forEach { id ->
            sb.append(id.name).append('=').append(result.statusesById[id]?.name ?: "NONE").append(';')
        }
        val b = result.activeBuffs
        sb.append("buff=").append(b.recallChainXpBonusDelta)
            .append(',').append(b.reviewShieldActive)
            .append(',').append(b.fitnessCombatAttackDelta)
            .append(',').append(b.fitnessDefenseDelta)
            .append(',').append(b.financeDividendGoldBonusDelta)
            .append(',').append(b.cinemaPassTokenEligible)
            .append(',').append(b.examLockdownRecommended)
            .append(',').append(b.examWindowLabel.orEmpty())
            .append(',').append(b.examDaysRemaining ?: -1)
            .append(',').append(b.stagedVoiceProofDraftsCount)
            .append(',').append(b.warRoomSplitActive)
            .append(',').append(b.revealFullMapForScout)
            .append(';')
        result.stagedVoiceCandidates.forEach { c ->
            sb.append("v=").append(c.candidateId).append(':').append(c.sanitizedTitle).append(';')
        }
        result.infographicCards.forEach { card ->
            sb.append("c=").append(card.cardId).append('|').append(card.metricLine).append('|').append(card.status.name).append(';')
        }
        return sha256Hex(sb.toString())
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val chars = CharArray(digest.size * 2)
        val hex = "0123456789abcdef"
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }
}

/**
 * Pure non-mutating bundle of effective RPG configs after combining
 * `Base + Skill Tree + Equipped Relics + Wave 11 Synergy Buffs`.
 */
data class EffectiveRpgConfigs(
    val rewardConfig: RpgRewardConfig,
    val bossConfig: BossConfig,
    val dungeonConfig: DungeonConfig,
    val combatConfig: CombatConfig,
    val revealFullMapForScout: Boolean
)
