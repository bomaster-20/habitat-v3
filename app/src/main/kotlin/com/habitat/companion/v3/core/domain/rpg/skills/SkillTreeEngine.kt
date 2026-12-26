package com.habitat.companion.v3.core.domain.rpg.skills

/**
 * Pure deterministic Wave 10E Skill Tree progression, prerequisite validation,
 * capped modifier composition, and respec eligibility engine.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object SkillTreeEngine {

    fun computeEarnedSkillPoints(
        heroLevel: Int,
        config: SkillTreeConfig = SkillTreeConfig()
    ): Int {
        val cfg = config.sanitized()
        val levelBonus = (heroLevel.coerceAtLeast(1) - 1) * cfg.skillPointsPerLevelAboveOne
        return (levelBonus + cfg.bonusSkillPoints).coerceAtLeast(0)
    }

    fun arePrerequisitesMet(
        node: SkillNodeDef,
        unlockedNodeIds: Set<String>
    ): Boolean {
        if (node.prerequisiteIds.isEmpty()) return true
        return when (node.prereqMode) {
            SkillPrereqMode.ALL -> node.prerequisiteIds.all { it in unlockedNodeIds }
            SkillPrereqMode.ANY -> node.prerequisiteIds.any { it in unlockedNodeIds }
        }
    }

    fun missingPrerequisites(
        node: SkillNodeDef,
        unlockedNodeIds: Set<String>
    ): List<String> {
        if (arePrerequisitesMet(node, unlockedNodeIds)) return emptyList()
        return node.prerequisiteIds.filterNot { it in unlockedNodeIds }
    }

    fun buildNeutralModifiers(
        config: SkillTreeConfig = SkillTreeConfig()
    ): RpgSkillModifierSnapshot = RpgSkillModifierSnapshot.neutral(config)

    /**
     * Composes modifiers strictly from currently unlocked nodes and enforces hard safety clamps.
     * Never mutates or compounds external base configs.
     */
    fun composeModifiers(
        nodes: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
        unlockedNodeIds: Set<String>,
        config: SkillTreeConfig = SkillTreeConfig()
    ): RpgSkillModifierSnapshot {
        val cfg = config.sanitized()
        var xpBonus = 0.0
        var goldBonus = 0.0
        var penaltyDelta = 0.0
        var bossDmgBonus = 0.0
        var atkBonus = 0.0
        var defBonus = 0.0
        var critChance = 0.0
        var critMult = 0.0
        var fleeBonus = 0.0
        var shrineHealBonus = 0
        var trapReduction = 0
        var feeRatioDelta = 0.0
        var revealMap = false
        var ankiTag = false
        var studyTag = false
        var financeTag = false

        nodes.asSequence()
            .filter { it.nodeId in unlockedNodeIds }
            .forEach { node ->
                val e = node.effect
                xpBonus += e.xpMultiplierDelta
                goldBonus += e.goldMultiplierDelta
                penaltyDelta += e.penaltyMultiplierDelta
                bossDmgBonus += e.bossDamageMultiplierDelta
                atkBonus += e.attackMultiplierDelta
                defBonus += e.defenseMultiplierDelta
                critChance += e.critChanceDelta
                critMult += e.critMultiplierDelta
                fleeBonus += e.fleeSuccessChanceDelta
                shrineHealBonus += e.shrineHealPercentBonus
                trapReduction += e.trapDamagePercentReduction
                feeRatioDelta += e.permadeathGoldFeeRatioDelta
                revealMap = revealMap || e.revealFullMapForScout
                ankiTag = ankiTag || e.ankiMasteryTag
                studyTag = studyTag || e.studyProofMasteryTag
                financeTag = financeTag || e.financeDividendTag
            }

        return RpgSkillModifierSnapshot(
            xpMultiplierBonus = xpBonus.coerceIn(0.0, (cfg.maxXpMultiplier - 1.0).coerceAtLeast(0.0)),
            goldMultiplierBonus = goldBonus.coerceIn(0.0, (cfg.maxGoldMultiplier - 1.0).coerceAtLeast(0.0)),
            penaltyMultiplierDelta = penaltyDelta.coerceIn(cfg.minPenaltyMultiplier - 1.0, 0.0),
            bossDamageMultiplierBonus = bossDmgBonus.coerceIn(0.0, (cfg.maxBossDamageMultiplier - 1.0).coerceAtLeast(0.0)),
            attackMultiplierBonus = atkBonus.coerceIn(0.0, (cfg.maxAttackMultiplier - 1.0).coerceAtLeast(0.0)),
            defenseMultiplierBonus = defBonus.coerceIn(0.0, (cfg.maxDefenseMultiplier - 1.0).coerceAtLeast(0.0)),
            critChanceBonus = critChance.coerceIn(0.0, cfg.maxCritChance),
            critMultiplierBonus = critMult.coerceIn(0.0, (cfg.maxCritMultiplier - 1.0).coerceAtLeast(0.0)),
            fleeSuccessChanceBonus = fleeBonus.coerceIn(0.0, cfg.maxFleeSuccessChance),
            shrineHealPercentBonus = shrineHealBonus.coerceIn(0, cfg.maxShrineHealPercent),
            trapDamagePercentReduction = trapReduction.coerceIn(0, 50),
            permadeathGoldFeeRatioDelta = feeRatioDelta.coerceIn(cfg.minPermadeathGoldFeeRatio - 1.0, 0.0),
            revealFullMapForScout = revealMap,
            ankiMasteryTag = ankiTag,
            studyProofMasteryTag = studyTag,
            financeDividendTag = financeTag,
            maxXpMultiplier = cfg.maxXpMultiplier,
            maxGoldMultiplier = cfg.maxGoldMultiplier,
            minPenaltyMultiplier = cfg.minPenaltyMultiplier,
            maxBossDamageMultiplier = cfg.maxBossDamageMultiplier,
            maxAttackMultiplier = cfg.maxAttackMultiplier,
            maxDefenseMultiplier = cfg.maxDefenseMultiplier,
            maxCritChance = cfg.maxCritChance,
            maxCritMultiplier = cfg.maxCritMultiplier,
            maxFleeSuccessChance = cfg.maxFleeSuccessChance,
            maxShrineHealPercent = cfg.maxShrineHealPercent,
            minTrapDamagePercent = cfg.minTrapDamagePercent,
            minPermadeathGoldFeeRatio = cfg.minPermadeathGoldFeeRatio
        )
    }

    fun computeUnlockableNow(
        nodes: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
        unlockedNodeIds: Set<String>,
        heroLevel: Int,
        config: SkillTreeConfig = SkillTreeConfig()
    ): Set<String> {
        val total = computeEarnedSkillPoints(heroLevel, config)
        val spent = nodes.filter { it.nodeId in unlockedNodeIds }.sumOf { it.costSkillPoints }
        val available = (total - spent).coerceAtLeast(0)
        return nodes.asSequence()
            .filter { it.nodeId !in unlockedNodeIds }
            .filter { arePrerequisitesMet(it, unlockedNodeIds) }
            .filter { available >= it.costSkillPoints }
            .map { it.nodeId }
            .toSet()
    }

    fun buildSnapshot(
        nodes: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
        unlockedNodeIds: Set<String>,
        heroLevel: Int,
        respecCount: Int = 0,
        config: SkillTreeConfig = SkillTreeConfig(),
        enabled: Boolean = true
    ): SkillTreeSnapshot {
        val cfg = config.sanitized()
        val validIds = nodes.map { it.nodeId }.toSet()
        val cleanUnlocked = unlockedNodeIds.intersect(validIds)
        val totalEarned = computeEarnedSkillPoints(heroLevel, cfg)
        val spent = nodes.filter { it.nodeId in cleanUnlocked }.sumOf { it.costSkillPoints }
        val available = (totalEarned - spent).coerceAtLeast(0)
        val branchSpent = SkillBranch.entries.associateWith { branch ->
            nodes.filter { it.branch == branch && it.nodeId in cleanUnlocked }.sumOf { it.costSkillPoints }
        }
        return SkillTreeSnapshot(
            heroLevel = heroLevel.coerceAtLeast(1),
            totalSkillPointsEarned = totalEarned,
            spentSkillPoints = spent,
            availableSkillPoints = available,
            unlockedNodeIds = cleanUnlocked,
            unlockableNowNodeIds = if (enabled) computeUnlockableNow(nodes, cleanUnlocked, heroLevel, cfg) else emptySet(),
            branchPointsSpent = branchSpent,
            modifiers = if (enabled) composeModifiers(nodes, cleanUnlocked, cfg) else buildNeutralModifiers(cfg),
            respecCount = respecCount.coerceAtLeast(0),
            respecGoldCost = cfg.respecGoldCost,
            canRespec = enabled && cleanUnlocked.isNotEmpty()
        )
    }

    fun attemptUnlock(
        nodes: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
        unlockedNodeIds: Set<String>,
        heroLevel: Int,
        nodeId: String,
        respecCount: Int = 0,
        config: SkillTreeConfig = SkillTreeConfig()
    ): SkillUnlockResult {
        val node = nodes.firstOrNull { it.nodeId == nodeId }
            ?: return SkillUnlockResult.NodeNotFound(nodeId)
        if (nodeId in unlockedNodeIds) {
            return SkillUnlockResult.AlreadyUnlocked(nodeId)
        }
        val missing = missingPrerequisites(node, unlockedNodeIds)
        if (missing.isNotEmpty()) {
            return SkillUnlockResult.PrerequisitesNotMet(
                nodeId = nodeId,
                missingIds = missing,
                mode = node.prereqMode
            )
        }
        val cfg = config.sanitized()
        val totalEarned = computeEarnedSkillPoints(heroLevel, cfg)
        val spent = nodes.filter { it.nodeId in unlockedNodeIds }.sumOf { it.costSkillPoints }
        val available = (totalEarned - spent).coerceAtLeast(0)
        if (available < node.costSkillPoints) {
            return SkillUnlockResult.InsufficientSkillPoints(
                available = available,
                required = node.costSkillPoints
            )
        }
        val nextUnlocked = unlockedNodeIds + nodeId
        return SkillUnlockResult.Unlocked(
            nodeId = nodeId,
            spentCost = node.costSkillPoints,
            newSnapshot = buildSnapshot(nodes, nextUnlocked, heroLevel, respecCount, cfg, enabled = true)
        )
    }

    fun canRespec(
        unlockedNodeIds: Set<String>,
        goldBalance: Int,
        config: SkillTreeConfig = SkillTreeConfig()
    ): SkillRespecResult? {
        if (unlockedNodeIds.isEmpty()) return SkillRespecResult.NothingToRespec
        val cost = config.sanitized().respecGoldCost
        if (goldBalance < cost) {
            return SkillRespecResult.InsufficientGold(available = goldBalance.coerceAtLeast(0), required = cost)
        }
        return null
    }
}
