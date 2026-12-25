package com.habitat.companion.v3.core.domain.rpg

/**
 * Pure-Kotlin 3-branch Skill Tree, capped combat modifier bundle, and real Boss Theme unlock resolver (Slice 5C).
 *
 * ZERO fake pre-unlocked nodes, ZERO fake Skill Points, ZERO fake unlocked themes on fresh install.
 * ZERO android.* imports.
 */
enum class SkillBranch(val label: String, val tagline: String) {
    FOCUS("Focus", "Sharpens frog crits & deep work damage"),
    DISCIPLINE("Discipline", "Turns subtasks, PRs & streaks into pace"),
    RESILIENCE("Resilience", "Protects resets & amplifies loot caches")
}

data class CombatModifierBundle(
    val flatBaseDamageBonus: Int = 0,
    val frogDamageBonus: Int = 0,
    val prDamageBonus: Int = 0,
    val subtaskMicroDamage: Int = 0,
    val bonusStepEveryNTasks: Int = 0,
    val critPercentBonus: Int = 0,
    val lootCacheSkillPointBonus: Int = 0,
    val examShieldActive: Boolean = false
) {
    operator fun plus(other: CombatModifierBundle): CombatModifierBundle = CombatModifierBundle(
        flatBaseDamageBonus = flatBaseDamageBonus + other.flatBaseDamageBonus,
        frogDamageBonus = frogDamageBonus + other.frogDamageBonus,
        prDamageBonus = prDamageBonus + other.prDamageBonus,
        subtaskMicroDamage = subtaskMicroDamage + other.subtaskMicroDamage,
        bonusStepEveryNTasks = when {
            bonusStepEveryNTasks == 0 -> other.bonusStepEveryNTasks
            other.bonusStepEveryNTasks == 0 -> bonusStepEveryNTasks
            else -> minOf(bonusStepEveryNTasks, other.bonusStepEveryNTasks)
        },
        critPercentBonus = critPercentBonus + other.critPercentBonus,
        lootCacheSkillPointBonus = lootCacheSkillPointBonus + other.lootCacheSkillPointBonus,
        examShieldActive = examShieldActive || other.examShieldActive
    )

    fun clamped(): CombatModifierBundle = copy(
        flatBaseDamageBonus = flatBaseDamageBonus.coerceIn(0, MAX_FLAT_BASE_BONUS),
        frogDamageBonus = frogDamageBonus.coerceIn(0, MAX_FROG_BONUS),
        prDamageBonus = prDamageBonus.coerceIn(0, MAX_PR_BONUS),
        subtaskMicroDamage = subtaskMicroDamage.coerceIn(0, MAX_SUBTASK_MICRO_DAMAGE),
        bonusStepEveryNTasks = if (bonusStepEveryNTasks <= 0) 0 else bonusStepEveryNTasks.coerceIn(2, 10),
        critPercentBonus = critPercentBonus.coerceIn(0, MAX_CRIT_PERCENT_BONUS),
        lootCacheSkillPointBonus = lootCacheSkillPointBonus.coerceIn(0, 1)
    )

    companion object {
        val ZERO = CombatModifierBundle()
        const val MAX_FLAT_BASE_BONUS = 15
        const val MAX_FROG_BONUS = 20
        const val MAX_PR_BONUS = 20
        const val MAX_SUBTASK_MICRO_DAMAGE = 5
        const val MAX_CRIT_PERCENT_BONUS = 40
    }
}

data class SkillNodeDefinition(
    val id: String,
    val branch: SkillBranch,
    val tier: Int,
    val name: String,
    val effectSummary: String,
    val cost: Int,
    val prerequisiteIds: List<String>,
    val modifiers: CombatModifierBundle
)

sealed class SkillUnlockCheck {
    data object Ready : SkillUnlockCheck()
    data object AlreadyUnlocked : SkillUnlockCheck()
    data class MissingPrerequisites(val missingIds: List<String>) : SkillUnlockCheck()
    data class InsufficientPoints(val required: Int, val available: Int) : SkillUnlockCheck()
    data object UnknownNode : SkillUnlockCheck()
}

data class SkillUnlockOutcome(
    val unlockedIds: Set<String>,
    val remainingPoints: Int,
    val newlyUnlocked: Boolean
)

object SkillTreeCatalog {

    val nodes: List<SkillNodeDefinition> = listOf(
        // FOCUS branch (4 nodes)
        SkillNodeDefinition(
            id = "focus_01_clarity",
            branch = SkillBranch.FOCUS,
            tier = 0,
            name = "Quiet Edge",
            effectSummary = "+2 base task damage",
            cost = 1,
            prerequisiteIds = emptyList(),
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 2)
        ),
        SkillNodeDefinition(
            id = "focus_02_frog",
            branch = SkillBranch.FOCUS,
            tier = 1,
            name = "First Priority",
            effectSummary = "+5 Frog crit damage",
            cost = 1,
            prerequisiteIds = listOf("focus_01_clarity"),
            modifiers = CombatModifierBundle(frogDamageBonus = 5)
        ),
        SkillNodeDefinition(
            id = "focus_03_narrow",
            branch = SkillBranch.FOCUS,
            tier = 2,
            name = "Single Thread",
            effectSummary = "+8% crit multiplier",
            cost = 2,
            prerequisiteIds = listOf("focus_02_frog"),
            modifiers = CombatModifierBundle(critPercentBonus = 8)
        ),
        SkillNodeDefinition(
            id = "focus_04_apex",
            branch = SkillBranch.FOCUS,
            tier = 3,
            name = "Still Lantern",
            effectSummary = "+4 base & +5 Frog crit damage",
            cost = 2,
            prerequisiteIds = listOf("focus_03_narrow"),
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 4, frogDamageBonus = 5)
        ),

        // DISCIPLINE branch (4 nodes)
        SkillNodeDefinition(
            id = "disc_01_micro",
            branch = SkillBranch.DISCIPLINE,
            tier = 0,
            name = "Measured Steps",
            effectSummary = "+1 subtask micro-damage",
            cost = 1,
            prerequisiteIds = emptyList(),
            modifiers = CombatModifierBundle(subtaskMicroDamage = 1)
        ),
        SkillNodeDefinition(
            id = "disc_02_pr",
            branch = SkillBranch.DISCIPLINE,
            tier = 1,
            name = "Iron Rhythm",
            effectSummary = "+5 PR crit damage",
            cost = 1,
            prerequisiteIds = listOf("disc_01_micro"),
            modifiers = CombatModifierBundle(prDamageBonus = 5)
        ),
        SkillNodeDefinition(
            id = "disc_03_pace",
            branch = SkillBranch.DISCIPLINE,
            tier = 2,
            name = "Steady Stride",
            effectSummary = "+1 bonus dungeon step every 4 tasks",
            cost = 2,
            prerequisiteIds = listOf("disc_02_pr"),
            modifiers = CombatModifierBundle(bonusStepEveryNTasks = 4)
        ),
        SkillNodeDefinition(
            id = "disc_04_apex",
            branch = SkillBranch.DISCIPLINE,
            tier = 3,
            name = "Compound Mark",
            effectSummary = "+2 subtask dmg & +6 PR crit",
            cost = 2,
            prerequisiteIds = listOf("disc_03_pace"),
            modifiers = CombatModifierBundle(subtaskMicroDamage = 2, prDamageBonus = 6)
        ),

        // RESILIENCE branch (4 nodes)
        SkillNodeDefinition(
            id = "res_01_margin",
            branch = SkillBranch.RESILIENCE,
            tier = 0,
            name = "Soft Margin",
            effectSummary = "Exam Shield active (+2 base dmg)",
            cost = 1,
            prerequisiteIds = emptyList(),
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 2, examShieldActive = true)
        ),
        SkillNodeDefinition(
            id = "res_02_cache",
            branch = SkillBranch.RESILIENCE,
            tier = 1,
            name = "Field Survey",
            effectSummary = "+1 bonus Skill Point from Loot Caches",
            cost = 2,
            prerequisiteIds = listOf("res_01_margin"),
            modifiers = CombatModifierBundle(lootCacheSkillPointBonus = 1)
        ),
        SkillNodeDefinition(
            id = "res_03_endure",
            branch = SkillBranch.RESILIENCE,
            tier = 2,
            name = "Long Horizon",
            effectSummary = "+10% crit multiplier",
            cost = 2,
            prerequisiteIds = listOf("res_01_margin"),
            modifiers = CombatModifierBundle(critPercentBonus = 10)
        ),
        SkillNodeDefinition(
            id = "res_04_apex",
            branch = SkillBranch.RESILIENCE,
            tier = 3,
            name = "Unbroken Ink",
            effectSummary = "+3 base, +4 Frog & +4 PR damage",
            cost = 2,
            prerequisiteIds = listOf("res_02_cache", "res_03_endure"),
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 3, frogDamageBonus = 4, prDamageBonus = 4)
        )
    )

    fun byId(id: String): SkillNodeDefinition? = nodes.firstOrNull { it.id == id }

    fun nodesForBranch(branch: SkillBranch): List<SkillNodeDefinition> =
        nodes.filter { it.branch == branch }.sortedBy { it.tier }

    fun spentPoints(unlockedIds: Set<String>): Int =
        unlockedIds.sumOf { byId(it)?.cost ?: 0 }

    fun availablePoints(totalEarned: Int, unlockedIds: Set<String>): Int =
        (totalEarned - spentPoints(unlockedIds)).coerceAtLeast(0)

    fun checkUnlock(
        nodeId: String,
        unlockedIds: Set<String>,
        availablePoints: Int
    ): SkillUnlockCheck {
        val node = byId(nodeId) ?: return SkillUnlockCheck.UnknownNode
        if (nodeId in unlockedIds) return SkillUnlockCheck.AlreadyUnlocked
        val missing = node.prerequisiteIds.filterNot { it in unlockedIds }
        if (missing.isNotEmpty()) return SkillUnlockCheck.MissingPrerequisites(missing)
        if (availablePoints < node.cost) {
            return SkillUnlockCheck.InsufficientPoints(required = node.cost, available = availablePoints)
        }
        return SkillUnlockCheck.Ready
    }

    /**
     * Pure idempotent unlock validator.
     * Enforces prerequisites, deducts exact cost once, and never goes negative.
     */
    fun unlock(
        nodeId: String,
        unlockedIds: Set<String>,
        availablePoints: Int
    ): Result<SkillUnlockOutcome> {
        val node = byId(nodeId)
            ?: return Result.failure(IllegalArgumentException("Unknown skill node: $nodeId"))
        return when (val check = checkUnlock(nodeId, unlockedIds, availablePoints)) {
            SkillUnlockCheck.AlreadyUnlocked -> Result.success(
                SkillUnlockOutcome(unlockedIds = unlockedIds, remainingPoints = availablePoints, newlyUnlocked = false)
            )
            SkillUnlockCheck.Ready -> Result.success(
                SkillUnlockOutcome(
                    unlockedIds = unlockedIds + nodeId,
                    remainingPoints = (availablePoints - node.cost).coerceAtLeast(0),
                    newlyUnlocked = true
                )
            )
            is SkillUnlockCheck.MissingPrerequisites -> Result.failure(
                IllegalStateException("Missing prerequisites: ${check.missingIds.joinToString()}")
            )
            is SkillUnlockCheck.InsufficientPoints -> Result.failure(
                IllegalStateException("Need ${check.required} SP (have ${check.available})")
            )
            SkillUnlockCheck.UnknownNode -> Result.failure(
                IllegalArgumentException("Unknown skill node: $nodeId")
            )
        }
    }

    fun aggregateModifiers(unlockedIds: Set<String>): CombatModifierBundle {
        var acc = CombatModifierBundle.ZERO
        unlockedIds.forEach { id ->
            byId(id)?.let { acc = acc + it.modifiers }
        }
        return acc.clamped()
    }
}

/**
 * Single source of truth for real Boss Theme unlocks (Slice 5C).
 * Zero fake unlocked themes on fresh install (0 defeats = emptySet()).
 */
object BossThemeUnlockResolver {
    const val THEME_OBSIDIAN_EMBER = "boss_obsidian_ember"
    const val THEME_LINEN_SAGE = "boss_linen_sage"

    fun resolveUnlockedThemeIds(defeatedBossCount: Int): Set<String> = buildSet {
        if (defeatedBossCount >= 1) add(THEME_OBSIDIAN_EMBER)
        if (defeatedBossCount >= 2) add(THEME_LINEN_SAGE)
    }

    fun resolveUnlockedThemeIds(bosses: List<BossState>): Set<String> {
        val count = bosses.count { it.defeated }
        return resolveUnlockedThemeIds(count)
    }

    fun resolveUnlockedThemeIds(
        bosses: List<BossState>,
        completedRuns: List<DungeonRunState>
    ): Set<String> {
        val bossDefeatCount = bosses.count { it.defeated }
        val runDefeatCount = completedRuns.count { it.isBossDefeated }
        return resolveUnlockedThemeIds(maxOf(bossDefeatCount, runDefeatCount))
    }
}
