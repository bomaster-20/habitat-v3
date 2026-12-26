package com.habitat.companion.v3.core.domain.synergy

import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SynergyEngineTest {

    @Test
    fun synergyRegistry_containsAllSevenValidSpecs() {
        assertEquals(7, SynergyId.entries.size)
        assertEquals(7, SynergyRegistry.all.size)
        for (id in SynergyId.entries) {
            val spec = SynergyRegistry.specFor(id)
            assertTrue("title blank for $id", spec.title.isNotBlank())
            assertTrue("shortBadge blank for $id", spec.shortBadge.isNotBlank())
            assertTrue("description blank for $id", spec.description.isNotBlank())
            assertTrue("requiredModules empty for $id", spec.requiredModules.isNotEmpty())
        }
    }

    @Test
    fun defaultSetup_activatesOnlySynergyDiscoveryAndInfographic() {
        val statuses = SynergyEngine.evaluateSynergies(HabitatModuleId.DEFAULT_ENABLED_MODULES)
        assertEquals(SynergyStatus.ACTIVE, statuses[SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.FITNESS_RECOVERY_COMBAT_LOOP])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.VOICE_TO_PROOF_PIPELINE])
        assertEquals(SynergyStatus.LOCKED_MISSING_MODULES, statuses[SynergyId.SENSOR_AND_WAR_ROOM_SPLIT])

        val graph = SynergyEngine.buildDependencyGraph(HabitatModuleId.DEFAULT_ENABLED_MODULES)
        assertEquals(11, graph.nodes.size)
        assertEquals(setOf(SynergyId.SYNERGY_DISCOVERY_AND_INFOGRAPHIC), graph.activeSynergyIds)
        assertEquals(14, graph.completionPercent) // 1 / 7 = 14%
    }

    @Test
    fun detectNewlyUnlocked_firesAnkiRecallChainOnceWhenCalendarJoins() {
        val before = setOf(HabitatModuleId.CURBOX, HabitatModuleId.GEMINI_AI, HabitatModuleId.ANKI_DROID, HabitatModuleId.RPG_ENGINE)
        val after = before + HabitatModuleId.CALENDAR

        val unlocked = SynergyEngine.detectNewlyUnlocked(before, after, emptySet())
        assertTrue(SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN in unlocked)
        assertTrue(SynergyId.EXAM_WEEK_AUTO_LOCKDOWN in unlocked)

        // Not repeated if already in alreadyUnlocked
        val repeated = SynergyEngine.detectNewlyUnlocked(before, after, unlocked.toSet())
        assertTrue(repeated.isEmpty())
    }

    @Test
    fun enhancementStatus_transitionsActiveToActiveEnhanced() {
        val cinemaBase = setOf(HabitatModuleId.FINANCE_ALERTS, HabitatModuleId.CALENDAR)
        assertEquals(
            SynergyStatus.ACTIVE,
            SynergyEngine.evaluateSynergies(cinemaBase)[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA]
        )
        assertEquals(
            SynergyStatus.ACTIVE_ENHANCED,
            SynergyEngine.evaluateSynergies(cinemaBase + HabitatModuleId.RPG_ENGINE)[SynergyId.FINANCE_BUDGET_DIVIDEND_AND_CINEMA]
        )

        val examBase = setOf(HabitatModuleId.CALENDAR, HabitatModuleId.CURBOX)
        assertEquals(
            SynergyStatus.ACTIVE,
            SynergyEngine.evaluateSynergies(examBase)[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN]
        )
        assertEquals(
            SynergyStatus.ACTIVE_ENHANCED,
            SynergyEngine.evaluateSynergies(examBase + HabitatModuleId.RPG_ENGINE)[SynergyId.EXAM_WEEK_AUTO_LOCKDOWN]
        )
    }

    @Test
    fun graphEdgesAndModuleLookup_areConsistent() {
        val allOn = HabitatModuleId.entries.toSet()
        val graph = SynergyEngine.buildDependencyGraph(allOn)
        assertEquals(7, graph.activeSynergyIds.size)
        assertEquals(100, graph.completionPercent)
        assertTrue(graph.lockedSynergyIds.isEmpty())
        assertTrue(graph.edges.isNotEmpty())
        assertTrue(graph.edges.all { it.active })

        val lockedForAnkiOnDefault = SynergyEngine.getSynergiesForModule(
            moduleId = HabitatModuleId.ANKI_DROID,
            enabledModules = HabitatModuleId.DEFAULT_ENABLED_MODULES,
            onlyUnlocked = true
        )
        assertTrue(lockedForAnkiOnDefault.isEmpty())

        val allForAnki = SynergyEngine.getSynergiesForModule(HabitatModuleId.ANKI_DROID)
        assertEquals(listOf(SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN), allForAnki.map { it.id })
    }

    // --- Wave 11 Tests ---

    @Test
    fun wave11Catalog_validatesAllSevenRulesCleanly() {
        val errors = SynergyCatalog.validateSynergyCatalog()
        assertTrue("Expected zero validation errors, got $errors", errors.isEmpty())
        assertEquals(7, SynergyCatalog.allRules.size)
        assertEquals(SynergyId.entries.toSet(), SynergyCatalog.allRules.map { it.id }.toSet())
    }

    @Test
    fun dualEndpointGating_disablingAnyRequiredModuleForcesModuleDisabledAndZeroBuffs() {
        // Missing CALENDAR disables Anki recall chain even with Anki + RPG ON
        val missingCalendar = SynergyLiveEvaluator.evaluate(
            input = SynergyInputSnapshot(
                enabledModules = setOf(HabitatModuleId.ANKI_DROID, HabitatModuleId.RPG_ENGINE),
                ankiReviewShieldReady = true,
                ankiStage1ClearedToday = true,
                ankiStage2ClearedToday = true,
                ankiMasteryTag = true
            ),
            alreadyDiscovered = emptyMap(),
            seenRefs = emptySet(),
            nowEpochMs = 1_767_004_200_000L,
            localDateIso = "2026-12-25"
        )
        assertEquals(
            SynergyRuntimeStatus.MODULE_DISABLED,
            missingCalendar.statusesById[SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN]
        )
        assertEquals(0.0, missingCalendar.activeBuffs.recallChainXpBonusDelta, 1e-9)
        assertEquals(false, missingCalendar.activeBuffs.reviewShieldActive)
        assertTrue(missingCalendar.newlyTriggeredRecords.none {
            it.synergyId == SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN
        })
    }

    @Test
    fun allSevenSynergies_evaluateCleanlyWithPrivacyAndFairPlayInvariants() {
        val eval = SynergyLiveEvaluator.evaluate(
            input = SynergyInputSnapshot(
                enabledModules = HabitatModuleId.entries.toSet(),
                ankiReviewShieldReady = true,
                ankiStage1ClearedToday = true,
                ankiStage2ClearedToday = true,
                ankiReviewedToday = 140,
                ankiMasteryTag = true,
                hasHealthData = true,
                healthRecoveryScore = 88,
                workoutSyncedToday = true,
                gymPrCountToday = 1,
                financeDividendEligible = true,
                financeMatchedCinemaCount = 1,
                financeCurrencyCode = "EGP",
                financeDividendTag = true,
                examWindowActive = true,
                examWindowLabel = "OSCE AIzaSySecretKey1234567890",
                examDaysRemaining = 4,
                calendarAutoPassActive = true,
                pendingVoiceTaskTitles = listOf("Call user@example.com about https://secret.test/notes"),
                curboxFocusActive = true,
                lanSyncPeerConnected = true
            ),
            alreadyDiscovered = emptyMap(),
            seenRefs = emptySet(),
            nowEpochMs = 1_767_004_200_000L,
            localDateIso = "2026-12-25"
        )

        SynergyId.entries.forEach { id ->
            assertEquals("Expected ACTIVE for $id", SynergyRuntimeStatus.ACTIVE, eval.statusesById[id])
        }
        assertEquals(0.15, eval.activeBuffs.recallChainXpBonusDelta, 1e-9)
        assertTrue(eval.activeBuffs.reviewShieldActive)
        assertEquals(0.15, eval.activeBuffs.fitnessCombatAttackDelta, 1e-9)
        assertEquals(0.10, eval.activeBuffs.fitnessDefenseDelta, 1e-9)
        assertEquals(0.15, eval.activeBuffs.financeDividendGoldBonusDelta, 1e-9)
        assertTrue(eval.activeBuffs.cinemaPassTokenEligible)
        assertTrue(eval.activeBuffs.examLockdownRecommended)
        assertEquals(4, eval.activeBuffs.examDaysRemaining)
        assertTrue(eval.activeBuffs.warRoomSplitActive)

        // Voice-to-proof candidates MUST stay strictly unapproved!
        assertEquals(1, eval.stagedVoiceCandidates.size)
        assertEquals(false, eval.stagedVoiceCandidates.single().autoApproved)
        assertTrue(!eval.stagedVoiceCandidates.single().sanitizedTitle.contains("user@example.com"))
        assertTrue(!eval.stagedVoiceCandidates.single().sanitizedTitle.contains("https://"))

        // Exam label sanitized!
        assertTrue(eval.activeBuffs.examWindowLabel?.contains("AIzaSy") == false)

        // Infographic always emits exactly 7 privacy-safe cards!
        assertEquals(7, eval.infographicCards.size)
        assertTrue(eval.infographicCards.all { it.isSafeToShare })
        assertTrue(eval.infographicCards.none { it.explanationLine.contains("AIzaSy") || it.metricLine.contains("https://") })
    }

    @Test
    fun fitnessLowRecovery_appliesGentleRestDayAdvisoryInsteadOfHarshPenalty() {
        val eval = SynergyLiveEvaluator.evaluate(
            input = SynergyInputSnapshot(
                enabledModules = setOf(
                    HabitatModuleId.OPEN_GYM,
                    HabitatModuleId.HEALTH_CONNECT,
                    HabitatModuleId.RPG_ENGINE
                ),
                hasHealthData = true,
                healthRecoveryScore = 25
            ),
            alreadyDiscovered = emptyMap(),
            seenRefs = emptySet(),
            nowEpochMs = 1_767_004_200_000L,
            localDateIso = "2026-12-25"
        )
        assertEquals(SynergyRuntimeStatus.ACTIVE, eval.statusesById[SynergyId.FITNESS_RECOVERY_COMBAT_LOOP])
        assertEquals(-0.05, eval.activeBuffs.fitnessCombatAttackDelta, 1e-9)
        assertEquals(0.05, eval.activeBuffs.fitnessDefenseDelta, 1e-9)
    }

    @Test
    fun composeEffectiveConfigs_isIdempotentAndClampsUnderWave11Ceilings() {
        val baseReward = com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig(
            xpMultiplier = 1.0,
            goldMultiplier = 1.0,
            penaltyMultiplier = 1.0
        )
        val baseBoss = com.habitat.companion.v3.core.domain.rpg.BossConfig(damageMultiplier = 1.0)
        val baseDungeon = com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig(
            shrineHealPercent = 25,
            trapDamagePercent = 10
        )
        val baseCombat = com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig(
            attackMultiplier = 1.0,
            defenseMultiplier = 1.0,
            critChance = 0.10,
            critMultiplier = 1.50,
            fleeSuccessChance = 0.50,
            permadeathGoldFeeRatio = 0.25
        )
        val extremeCombined = com.habitat.companion.v3.core.domain.rpg.shop.RpgCombinedModifierSnapshot(
            xpMultiplierBonus = 2.0,
            goldMultiplierBonus = 2.0,
            penaltyMultiplierDelta = -0.90,
            bossDamageMultiplierBonus = 2.0,
            attackMultiplierBonus = 2.0,
            defenseMultiplierBonus = 2.0,
            critChanceBonus = 0.90,
            critMultiplierBonus = 3.0,
            fleeSuccessChanceBonus = 0.90,
            shrineHealPercentBonus = 80,
            trapDamagePercentReduction = 50,
            permadeathGoldFeeRatioDelta = -0.50
        )
        val extremeBuffs = SynergyTransientBuffs(
            recallChainXpBonusDelta = 0.99,
            financeDividendGoldBonusDelta = 0.99,
            fitnessCombatAttackDelta = 0.99,
            fitnessDefenseDelta = 0.99
        )

        val pass1 = SynergyLiveEvaluator.composeEffectiveConfigs(
            baseReward, baseBoss, baseDungeon, baseCombat, extremeCombined, extremeBuffs
        )
        val pass2 = SynergyLiveEvaluator.composeEffectiveConfigs(
            baseReward, baseBoss, baseDungeon, baseCombat, extremeCombined, extremeBuffs
        )

        assertEquals(pass1, pass2)
        assertTrue(pass1.rewardConfig.xpMultiplier <= Wave11CombinedCeilings.MAX_XP_MULTIPLIER)
        assertTrue(pass1.rewardConfig.goldMultiplier <= Wave11CombinedCeilings.MAX_GOLD_MULTIPLIER)
        assertTrue(pass1.rewardConfig.penaltyMultiplier >= Wave11CombinedCeilings.MIN_PENALTY_MULTIPLIER)
        assertTrue(pass1.bossConfig.damageMultiplier <= Wave11CombinedCeilings.MAX_BOSS_DAMAGE_MULTIPLIER)
        assertTrue(pass1.combatConfig.attackMultiplier <= Wave11CombinedCeilings.MAX_ATTACK_MULTIPLIER)
        assertTrue(pass1.combatConfig.defenseMultiplier <= Wave11CombinedCeilings.MAX_DEFENSE_MULTIPLIER)
        assertTrue(pass1.combatConfig.critChance <= Wave11CombinedCeilings.MAX_CRIT_CHANCE)
        assertTrue(pass1.combatConfig.critMultiplier <= Wave11CombinedCeilings.MAX_CRIT_MULTIPLIER)
        assertTrue(pass1.combatConfig.fleeSuccessChance <= Wave11CombinedCeilings.MAX_FLEE_SUCCESS_CHANCE)
        assertTrue(pass1.dungeonConfig.shrineHealPercent <= Wave11CombinedCeilings.MAX_SHRINE_HEAL_PERCENT)
        assertTrue(pass1.dungeonConfig.trapDamagePercent >= Wave11CombinedCeilings.MIN_TRAP_DAMAGE_PERCENT)
        assertTrue(pass1.combatConfig.permadeathGoldFeeRatio >= Wave11CombinedCeilings.MIN_PERMADEATH_GOLD_FEE_RATIO)
    }

    @Test
    fun infographicSanitizer_redactsSensitivePatternsFromVoiceAndExamCards() {
        val cards = SynergyLiveEvaluator.buildInfographicCards(
            statuses = SynergyId.entries.associateWith { SynergyRuntimeStatus.ACTIVE },
            buffs = SynergyTransientBuffs(
                examLockdownRecommended = true,
                examWindowLabel = "Bearer secret_tok_999999 /storage/emulated/0/a.txt",
                stagedVoiceProofDraftsCount = 2
            ),
            input = SynergyInputSnapshot(
                enabledModules = HabitatModuleId.entries.toSet(),
                ankiReviewedToday = 42
            ),
            discoveredCount = 7
        )
        assertEquals(7, cards.size)
        cards.forEach { card ->
            assertTrue(card.isSafeToShare)
            assertTrue(!card.title.contains("Bearer"))
            assertTrue(!card.metricLine.contains("/storage/"))
            assertTrue(!card.explanationLine.contains("AIza"))
        }
    }
}
