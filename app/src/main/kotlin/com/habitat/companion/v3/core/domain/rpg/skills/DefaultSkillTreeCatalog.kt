package com.habitat.companion.v3.core.domain.rpg.skills

import kotlin.math.abs

/**
 * Original, non-copyrighted 25-node 5-branch Skill Tree DAG (5 branches x 5 nodes).
 * Each branch forms a true branching diamond DAG:
 * - Tier 1 root (1 SP)
 * - Tier 2 left & right forks (1 SP each, require Tier 1)
 * - Tier 3 bridge (1 SP, requires ANY of Tier 2 left/right)
 * - Tier 4 diamond capstone (2 SP, requires ALL of Tier 2 left, Tier 2 right, Tier 3)
 *
 * Total cost per branch = 6 SP (30 SP to max all 5 branches).
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object DefaultSkillTreeCatalog {

    val nodes: List<SkillNodeDef> = listOf(
        // Branch 1: FOCUS_STUDY (cx = 0.10)
        SkillNodeDef(
            nodeId = "focus_t1_anchor",
            branch = SkillBranch.FOCUS_STUDY,
            tier = 1,
            normalizedX = 0.10,
            normalizedY = 0.15,
            name = "Quiet Anchor",
            description = "Steady focus yields +6% virtual RPG XP.",
            costSkillPoints = 1,
            effect = SkillEffectDelta(xpMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "focus_t2_deep_block",
            branch = SkillBranch.FOCUS_STUDY,
            tier = 2,
            normalizedX = 0.045,
            normalizedY = 0.38,
            name = "Deep Block",
            description = "Uninterrupted sessions grant +8% virtual RPG XP.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("focus_t1_anchor"),
            effect = SkillEffectDelta(xpMultiplierDelta = 0.08)
        ),
        SkillNodeDef(
            nodeId = "focus_t2_proof_rigor",
            branch = SkillBranch.FOCUS_STUDY,
            tier = 2,
            normalizedX = 0.155,
            normalizedY = 0.38,
            name = "Proof Rigor",
            description = "Softens virtual RPG penalties by 8% and marks Study Proof mastery.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("focus_t1_anchor"),
            effect = SkillEffectDelta(penaltyMultiplierDelta = -0.08, studyProofMasteryTag = true)
        ),
        SkillNodeDef(
            nodeId = "focus_t3_flow_cadence",
            branch = SkillBranch.FOCUS_STUDY,
            tier = 3,
            normalizedX = 0.10,
            normalizedY = 0.62,
            name = "Flow Cadence",
            description = "Links study focus to +8% XP and +6% boss damage.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("focus_t2_deep_block", "focus_t2_proof_rigor"),
            prereqMode = SkillPrereqMode.ANY,
            effect = SkillEffectDelta(xpMultiplierDelta = 0.08, bossDamageMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "focus_t4_iron_monk",
            branch = SkillBranch.FOCUS_STUDY,
            tier = 4,
            normalizedX = 0.10,
            normalizedY = 0.86,
            name = "Iron Focus",
            description = "Capstone: +12% XP, -10% virtual penalty, Study Proof mastery.",
            costSkillPoints = 2,
            prerequisiteIds = listOf("focus_t2_deep_block", "focus_t2_proof_rigor", "focus_t3_flow_cadence"),
            prereqMode = SkillPrereqMode.ALL,
            effect = SkillEffectDelta(xpMultiplierDelta = 0.12, penaltyMultiplierDelta = -0.10, studyProofMasteryTag = true)
        ),

        // Branch 2: ANKI_RECALL (cx = 0.30)
        SkillNodeDef(
            nodeId = "anki_t1_spacing",
            branch = SkillBranch.ANKI_RECALL,
            tier = 1,
            normalizedX = 0.30,
            normalizedY = 0.15,
            name = "Clean Spacing",
            description = "Timely recall grants +5% virtual RPG XP.",
            costSkillPoints = 1,
            effect = SkillEffectDelta(xpMultiplierDelta = 0.05)
        ),
        SkillNodeDef(
            nodeId = "anki_t2_active_chain",
            branch = SkillBranch.ANKI_RECALL,
            tier = 2,
            normalizedX = 0.245,
            normalizedY = 0.38,
            name = "Recall Chain",
            description = "Consistent decks earn +6% virtual Gold and mark Anki mastery.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("anki_t1_spacing"),
            effect = SkillEffectDelta(goldMultiplierDelta = 0.06, ankiMasteryTag = true)
        ),
        SkillNodeDef(
            nodeId = "anki_t2_retention_edge",
            branch = SkillBranch.ANKI_RECALL,
            tier = 2,
            normalizedX = 0.355,
            normalizedY = 0.38,
            name = "Retention Edge",
            description = "Sharp memory converts to +7% XP and +5% boss damage.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("anki_t1_spacing"),
            effect = SkillEffectDelta(xpMultiplierDelta = 0.07, bossDamageMultiplierDelta = 0.05)
        ),
        SkillNodeDef(
            nodeId = "anki_t3_review_shield",
            branch = SkillBranch.ANKI_RECALL,
            tier = 3,
            normalizedX = 0.30,
            normalizedY = 0.62,
            name = "Review Ward",
            description = "Prepared decks add +8% boss damage and +6% defense.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("anki_t2_active_chain", "anki_t2_retention_edge"),
            prereqMode = SkillPrereqMode.ANY,
            effect = SkillEffectDelta(bossDamageMultiplierDelta = 0.08, defenseMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "anki_t4_codex_mind",
            branch = SkillBranch.ANKI_RECALL,
            tier = 4,
            normalizedX = 0.30,
            normalizedY = 0.86,
            name = "Codex Mind",
            description = "Capstone: +10% XP, +8% Gold, +10% boss damage, Anki mastery.",
            costSkillPoints = 2,
            prerequisiteIds = listOf("anki_t2_active_chain", "anki_t2_retention_edge", "anki_t3_review_shield"),
            prereqMode = SkillPrereqMode.ALL,
            effect = SkillEffectDelta(
                xpMultiplierDelta = 0.10,
                goldMultiplierDelta = 0.08,
                bossDamageMultiplierDelta = 0.10,
                ankiMasteryTag = true
            )
        ),

        // Branch 3: FITNESS_RECOVERY (cx = 0.50)
        SkillNodeDef(
            nodeId = "fit_t1_stamina_base",
            branch = SkillBranch.FITNESS_RECOVERY,
            tier = 1,
            normalizedX = 0.50,
            normalizedY = 0.15,
            name = "Steady Pulse",
            description = "Conditioning adds +8% combat defense.",
            costSkillPoints = 1,
            effect = SkillEffectDelta(defenseMultiplierDelta = 0.08)
        ),
        SkillNodeDef(
            nodeId = "fit_t2_shrine_craft",
            branch = SkillBranch.FITNESS_RECOVERY,
            tier = 2,
            normalizedX = 0.445,
            normalizedY = 0.38,
            name = "Restorative Sleep",
            description = "Dungeon shrines restore +8% extra max HP.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fit_t1_stamina_base"),
            effect = SkillEffectDelta(shrineHealPercentBonus = 8)
        ),
        SkillNodeDef(
            nodeId = "fit_t2_iron_stride",
            branch = SkillBranch.FITNESS_RECOVERY,
            tier = 2,
            normalizedX = 0.555,
            normalizedY = 0.38,
            name = "Iron Stride",
            description = "Reduces dungeon trap damage by 3% and adds +8% defense.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fit_t1_stamina_base"),
            effect = SkillEffectDelta(trapDamagePercentReduction = 3, defenseMultiplierDelta = 0.08)
        ),
        SkillNodeDef(
            nodeId = "fit_t3_second_wind",
            branch = SkillBranch.FITNESS_RECOVERY,
            tier = 3,
            normalizedX = 0.50,
            normalizedY = 0.62,
            name = "Second Wind",
            description = "+7% shrine healing and -5% permadeath virtual Gold fee ratio.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fit_t2_shrine_craft", "fit_t2_iron_stride"),
            prereqMode = SkillPrereqMode.ANY,
            effect = SkillEffectDelta(shrineHealPercentBonus = 7, permadeathGoldFeeRatioDelta = -0.05)
        ),
        SkillNodeDef(
            nodeId = "fit_t4_titan_recovery",
            branch = SkillBranch.FITNESS_RECOVERY,
            tier = 4,
            normalizedX = 0.50,
            normalizedY = 0.86,
            name = "Quiet Endurance",
            description = "Capstone: +15% defense, +10% shrine heal, -4% trap dmg, -7% Gold fee ratio.",
            costSkillPoints = 2,
            prerequisiteIds = listOf("fit_t2_shrine_craft", "fit_t2_iron_stride", "fit_t3_second_wind"),
            prereqMode = SkillPrereqMode.ALL,
            effect = SkillEffectDelta(
                defenseMultiplierDelta = 0.15,
                shrineHealPercentBonus = 10,
                trapDamagePercentReduction = 4,
                permadeathGoldFeeRatioDelta = -0.07
            )
        ),

        // Branch 4: DISCIPLINE_FINANCE (cx = 0.70)
        SkillNodeDef(
            nodeId = "fin_t1_ledger_eye",
            branch = SkillBranch.DISCIPLINE_FINANCE,
            tier = 1,
            normalizedX = 0.70,
            normalizedY = 0.15,
            name = "Clear Ledger",
            description = "Mindful tracking yields +6% virtual Gold.",
            costSkillPoints = 1,
            effect = SkillEffectDelta(goldMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "fin_t2_margin_guard",
            branch = SkillBranch.DISCIPLINE_FINANCE,
            tier = 2,
            normalizedX = 0.645,
            normalizedY = 0.38,
            name = "Margin Guard",
            description = "Softens virtual RPG penalties by 8% (never bypasses Friction).",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fin_t1_ledger_eye"),
            effect = SkillEffectDelta(penaltyMultiplierDelta = -0.08)
        ),
        SkillNodeDef(
            nodeId = "fin_t2_dividend_habit",
            branch = SkillBranch.DISCIPLINE_FINANCE,
            tier = 2,
            normalizedX = 0.755,
            normalizedY = 0.38,
            name = "Thrift Dividend",
            description = "Earns +8% virtual Gold and marks Finance Dividend synergy.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fin_t1_ledger_eye"),
            effect = SkillEffectDelta(goldMultiplierDelta = 0.08, financeDividendTag = true)
        ),
        SkillNodeDef(
            nodeId = "fin_t3_thrift_buffer",
            branch = SkillBranch.DISCIPLINE_FINANCE,
            tier = 3,
            normalizedX = 0.70,
            normalizedY = 0.62,
            name = "Reserve Buffer",
            description = "+6% virtual Gold and -4% permadeath Gold fee ratio.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("fin_t2_margin_guard", "fin_t2_dividend_habit"),
            prereqMode = SkillPrereqMode.ANY,
            effect = SkillEffectDelta(goldMultiplierDelta = 0.06, permadeathGoldFeeRatioDelta = -0.04)
        ),
        SkillNodeDef(
            nodeId = "fin_t4_sovereign_vault",
            branch = SkillBranch.DISCIPLINE_FINANCE,
            tier = 4,
            normalizedX = 0.70,
            normalizedY = 0.86,
            name = "Iron Vault",
            description = "Capstone: +12% Gold, -10% virtual penalty, -4% fee ratio, Dividend tag.",
            costSkillPoints = 2,
            prerequisiteIds = listOf("fin_t2_margin_guard", "fin_t2_dividend_habit", "fin_t3_thrift_buffer"),
            prereqMode = SkillPrereqMode.ALL,
            effect = SkillEffectDelta(
                goldMultiplierDelta = 0.12,
                penaltyMultiplierDelta = -0.10,
                permadeathGoldFeeRatioDelta = -0.04,
                financeDividendTag = true
            )
        ),

        // Branch 5: DUNGEON_TACTICS (cx = 0.90)
        SkillNodeDef(
            nodeId = "dun_t1_keen_blade",
            branch = SkillBranch.DUNGEON_TACTICS,
            tier = 1,
            normalizedX = 0.90,
            normalizedY = 0.15,
            name = "Keen Edge",
            description = "Adds +8% combat attack and +6% boss damage.",
            costSkillPoints = 1,
            effect = SkillEffectDelta(attackMultiplierDelta = 0.08, bossDamageMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "dun_t2_precision_cut",
            branch = SkillBranch.DUNGEON_TACTICS,
            tier = 2,
            normalizedX = 0.845,
            normalizedY = 0.38,
            name = "Precision Cut",
            description = "Adds +6% crit chance and +0.15x crit damage multiplier.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("dun_t1_keen_blade"),
            effect = SkillEffectDelta(critChanceDelta = 0.06, critMultiplierDelta = 0.15)
        ),
        SkillNodeDef(
            nodeId = "dun_t2_quick_step",
            branch = SkillBranch.DUNGEON_TACTICS,
            tier = 2,
            normalizedX = 0.955,
            normalizedY = 0.38,
            name = "Quick Step",
            description = "+10% flee success chance and +6% combat attack.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("dun_t1_keen_blade"),
            effect = SkillEffectDelta(fleeSuccessChanceDelta = 0.10, attackMultiplierDelta = 0.06)
        ),
        SkillNodeDef(
            nodeId = "dun_t3_pathfinder",
            branch = SkillBranch.DUNGEON_TACTICS,
            tier = 3,
            normalizedX = 0.90,
            normalizedY = 0.62,
            name = "Pathfinder",
            description = "Reveals the full dungeon floor map and grants +10% flee chance.",
            costSkillPoints = 1,
            prerequisiteIds = listOf("dun_t2_precision_cut", "dun_t2_quick_step"),
            prereqMode = SkillPrereqMode.ANY,
            effect = SkillEffectDelta(revealFullMapForScout = true, fleeSuccessChanceDelta = 0.10)
        ),
        SkillNodeDef(
            nodeId = "dun_t4_war_cartographer",
            branch = SkillBranch.DUNGEON_TACTICS,
            tier = 4,
            normalizedX = 0.90,
            normalizedY = 0.86,
            name = "Cartographer",
            description = "Capstone: +15% attack, +15% boss dmg, +8% crit, +0.25x crit mult, full map scout.",
            costSkillPoints = 2,
            prerequisiteIds = listOf("dun_t2_precision_cut", "dun_t2_quick_step", "dun_t3_pathfinder"),
            prereqMode = SkillPrereqMode.ALL,
            effect = SkillEffectDelta(
                attackMultiplierDelta = 0.15,
                bossDamageMultiplierDelta = 0.15,
                critChanceDelta = 0.08,
                critMultiplierDelta = 0.25,
                revealFullMapForScout = true
            )
        )
    )

    fun validateSkillTreeInvariants(
        candidateNodes: List<SkillNodeDef> = nodes,
        config: SkillTreeConfig = SkillTreeConfig()
    ): List<String> {
        val errors = mutableListOf<String>()
        val cfg = config.sanitized()
        if (candidateNodes.size != 25) {
            errors += "Expected 25 nodes, found ${candidateNodes.size}."
        }
        val branches = candidateNodes.map { it.branch }.toSet()
        if (branches.size != 5) {
            errors += "Expected 5 distinct branches, found ${branches.size}."
        }
        SkillBranch.entries.forEach { branch ->
            val count = candidateNodes.count { it.branch == branch }
            if (count != 5) {
                errors += "Branch $branch has $count nodes (expected 5)."
            }
        }

        val idMap = mutableMapOf<String, SkillNodeDef>()
        candidateNodes.forEach { node ->
            if (node.nodeId.isBlank()) errors += "Blank nodeId encountered."
            if (idMap.putIfAbsent(node.nodeId, node) != null) {
                errors += "Duplicate nodeId '${node.nodeId}'."
            }
            if (node.costSkillPoints <= 0) {
                errors += "Node '${node.nodeId}' has non-positive cost ${node.costSkillPoints}."
            }
            if (node.tier !in 1..4) {
                errors += "Node '${node.nodeId}' has out-of-range tier ${node.tier}."
            }
            if (node.normalizedX !in 0.0..1.0 || node.normalizedY !in 0.0..1.0) {
                errors += "Node '${node.nodeId}' has out-of-bounds layout coordinates."
            }
            if (node.nodeId in node.prerequisiteIds) {
                errors += "Node '${node.nodeId}' references itself as a prerequisite."
            }
            node.prerequisiteIds.forEach { parentId ->
                if (candidateNodes.none { it.nodeId == parentId }) {
                    errors += "Node '${node.nodeId}' references missing prerequisite '$parentId'."
                }
            }
        }

        // Kahn's algorithm for DAG acyclicity.
        val inDegree = mutableMapOf<String, Int>()
        val children = mutableMapOf<String, MutableList<String>>()
        idMap.keys.forEach {
            inDegree[it] = 0
            children[it] = mutableListOf()
        }
        candidateNodes.forEach { node ->
            node.prerequisiteIds.distinct().forEach { parentId ->
                if (parentId in idMap) {
                    children[parentId]?.add(node.nodeId)
                    inDegree[node.nodeId] = (inDegree[node.nodeId] ?: 0) + 1
                }
            }
        }
        val queue = ArrayDeque<String>()
        inDegree.forEach { (id, deg) -> if (deg == 0) queue.add(id) }
        var visitedCount = 0
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            visitedCount += 1
            children[id]?.forEach { childId ->
                val nextDeg = (inDegree[childId] ?: 1) - 1
                inDegree[childId] = nextDeg
                if (nextDeg == 0) queue.add(childId)
            }
        }
        if (visitedCount != idMap.size) {
            errors += "Cycle detected in skill tree DAG (visited $visitedCount of ${idMap.size})."
        }

        // Reachability from Tier-1 roots.
        val roots = candidateNodes.filter { it.tier == 1 && it.prerequisiteIds.isEmpty() }.map { it.nodeId }
        val reachable = mutableSetOf<String>()
        val bfs = ArrayDeque<String>().apply { addAll(roots) }
        while (bfs.isNotEmpty()) {
            val id = bfs.removeFirst()
            if (!reachable.add(id)) continue
            children[id]?.forEach { childId ->
                if (childId !in reachable) bfs.add(childId)
            }
        }
        val unreachable = idMap.keys - reachable
        if (unreachable.isNotEmpty()) {
            errors += "Unreachable nodes from Tier-1 roots: $unreachable."
        }

        // Sanity check total uncapped sums don't drastically overshoot safety caps.
        val xpSum = candidateNodes.sumOf { it.effect.xpMultiplierDelta }
        val goldSum = candidateNodes.sumOf { it.effect.goldMultiplierDelta }
        val penSum = candidateNodes.sumOf { abs(it.effect.penaltyMultiplierDelta) }
        if (1.0 + xpSum > cfg.maxXpMultiplier + 0.001) {
            errors += "Total XP bonus sum ($xpSum) exceeds maxXpMultiplier (${cfg.maxXpMultiplier})."
        }
        if (1.0 + goldSum > cfg.maxGoldMultiplier + 0.001) {
            errors += "Total Gold bonus sum ($goldSum) exceeds maxGoldMultiplier (${cfg.maxGoldMultiplier})."
        }
        if (1.0 - penSum < cfg.minPenaltyMultiplier - 0.001) {
            errors += "Total penalty reduction ($penSum) drops below minPenaltyMultiplier (${cfg.minPenaltyMultiplier})."
        }
        return errors
    }
}
