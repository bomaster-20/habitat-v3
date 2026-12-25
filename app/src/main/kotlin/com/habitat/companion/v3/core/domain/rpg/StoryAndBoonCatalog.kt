package com.habitat.companion.v3.core.domain.rpg

import kotlin.random.Random

/**
 * Pure-Kotlin grounded overarching story beats and Hades/Megabonk-style Boon synergy pool (Slice 5C).
 * Zero childish humor, zero cartoon tropes, zero fake pre-unlocked items.
 *
 * ZERO android.* imports.
 */
enum class StoryUnlockTrigger {
    STORY_BEACON,
    BOSS_DEFEAT
}

data class StoryBeat(
    val id: String,
    val chapterNumber: Int,
    val title: String,
    val reflection: String,
    val trigger: StoryUnlockTrigger
)

data class BoonDefinition(
    val id: String,
    val name: String,
    val subtitle: String,
    val statTag: String,
    val rarity: RelicRarity,
    val modifiers: CombatModifierBundle
)

object StoryAndBoonCatalog {

    val storyBeats: List<StoryBeat> = listOf(
        StoryBeat(
            id = "story_01_lantern",
            chapterNumber = 1,
            title = "The Unlit Margin",
            reflection = "You begin without fanfare—one small line drawn on blank paper. Momentum rarely arrives loud; it accumulates in quiet returns.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_02_cadence",
            chapterNumber = 2,
            title = "Cadence Over Rush",
            reflection = "A sprint breaks under its own weight. An hour returned tomorrow outlasts three borrowed from midnight.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_03_notes",
            chapterNumber = 3,
            title = "Footnotes & Friction",
            reflection = "Every difficult page leaves a crease. Those marks are not delays—they are proof the material yielded to attention.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_04_kiln",
            chapterNumber = 4,
            title = "The Quiet Kiln",
            reflection = "Repetition without panic tempers recall the way slow heat strengthens clay. Nothing urgent needs to be frantic.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_05_threshold",
            chapterNumber = 5,
            title = "First Sovereign Cleared",
            reflection = "The week ended lighter than it began. You did not conquer time; you simply kept your footing when it mattered.",
            trigger = StoryUnlockTrigger.BOSS_DEFEAT
        ),
        StoryBeat(
            id = "story_06_weight",
            chapterNumber = 6,
            title = "Weight Without Debt",
            reflection = "Exam weeks bend the path, not the traveler. Resetting cleanly preserves what you built instead of erasing it.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_07_paper",
            chapterNumber = 7,
            title = "Returning to Paper",
            reflection = "Tools step back when the desk grows clear. A single dot on a line is enough to know where you stand.",
            trigger = StoryUnlockTrigger.STORY_BEACON
        ),
        StoryBeat(
            id = "story_08_horizon",
            chapterNumber = 8,
            title = "Second Horizon",
            reflection = "What looked steep a month ago now reads like terrain. Another map unfolds—not to trap you, only to mark the walk.",
            trigger = StoryUnlockTrigger.BOSS_DEFEAT
        )
    )

    val boons: List<BoonDefinition> = listOf(
        BoonDefinition(
            id = "boon_frog_edge",
            name = "Frog Edge",
            subtitle = "Priority tasks cut deeper into the weekly boss.",
            statTag = "+6 Frog Crit",
            rarity = RelicRarity.RARE,
            modifiers = CombatModifierBundle(frogDamageBonus = 6)
        ),
        BoonDefinition(
            id = "boon_pr_momentum",
            name = "PR Momentum",
            subtitle = "Personal-record sessions carry forward into extra strikes.",
            statTag = "+7 PR Crit",
            rarity = RelicRarity.EPIC,
            modifiers = CombatModifierBundle(prDamageBonus = 7)
        ),
        BoonDefinition(
            id = "boon_subtask_cadence",
            name = "Subtask Cadence",
            subtitle = "Every checked subtask chips steady micro-damage.",
            statTag = "+2 Subtask DMG",
            rarity = RelicRarity.COMMON,
            modifiers = CombatModifierBundle(subtaskMicroDamage = 2)
        ),
        BoonDefinition(
            id = "boon_streak_stride",
            name = "Streak Stride",
            subtitle = "Sustained daily focus grants bonus dungeon pace.",
            statTag = "+1 Step / 3 Tasks",
            rarity = RelicRarity.RARE,
            modifiers = CombatModifierBundle(bonusStepEveryNTasks = 3)
        ),
        BoonDefinition(
            id = "boon_exam_shield",
            name = "Exam Shield",
            subtitle = "Soft resets preserve extra steadiness for heavy weeks.",
            statTag = "+10% Base Dmg",
            rarity = RelicRarity.RARE,
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 3, examShieldActive = true)
        ),
        BoonDefinition(
            id = "boon_scavenger_cache",
            name = "Scavenger Cache",
            subtitle = "Loot Cache rooms yield an extra Skill Point roll.",
            statTag = "+1 Cache SP",
            rarity = RelicRarity.GOLDEN,
            modifiers = CombatModifierBundle(lootCacheSkillPointBonus = 1)
        ),
        BoonDefinition(
            id = "boon_deep_focus",
            name = "Deep Focus Pulse",
            subtitle = "Uninterrupted effort amplifies every completed task.",
            statTag = "+4 Base DMG",
            rarity = RelicRarity.EPIC,
            modifiers = CombatModifierBundle(flatBaseDamageBonus = 4)
        ),
        BoonDefinition(
            id = "boon_paper_calm",
            name = "Paper Calm",
            subtitle = "Grounded clarity adds steady edge across frogs and PRs.",
            statTag = "+3 Frog / +3 PR",
            rarity = RelicRarity.COMMON,
            modifiers = CombatModifierBundle(frogDamageBonus = 3, prDamageBonus = 3)
        ),
        BoonDefinition(
            id = "boon_relic_echo",
            name = "Relic Echo",
            subtitle = "Past boss clears sharpen critical strike multipliers.",
            statTag = "+12% Crit Edge",
            rarity = RelicRarity.GOLDEN,
            modifiers = CombatModifierBundle(critPercentBonus = 12)
        )
    )

    fun storyById(id: String): StoryBeat? = storyBeats.firstOrNull { it.id == id }
    fun boonById(id: String): BoonDefinition? = boons.firstOrNull { it.id == id }

    /**
     * Unlocks the next unseen story beat monotonically for the given trigger.
     * Falls back to any unseen beat only if the trigger-specific pool is exhausted.
     */
    fun nextStoryBeatToUnlock(
        unlockedIds: Set<String>,
        trigger: StoryUnlockTrigger
    ): StoryBeat? {
        val matching = storyBeats.firstOrNull { it.trigger == trigger && it.id !in unlockedIds }
        if (matching != null) return matching
        return storyBeats.firstOrNull { it.id !in unlockedIds }
    }

    /**
     * Deterministic 3-choice Hades/Megabonk-style draft of unowned boons.
     * Handles pool exhaustion gracefully by returning 0..3 unique items.
     */
    fun pickThreeBoonChoices(seed: Long, ownedIds: Set<String>): List<BoonDefinition> {
        val pool = boons.filterNot { it.id in ownedIds }.toMutableList()
        if (pool.isEmpty()) return emptyList()
        val rng = Random(seed)
        // Deterministic Fisher-Yates shuffle
        for (i in pool.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = pool[i]
            pool[i] = pool[j]
            pool[j] = tmp
        }
        return pool.take(3)
    }

    fun aggregateBoonModifiers(ownedIds: Set<String>): CombatModifierBundle {
        var acc = CombatModifierBundle.ZERO
        ownedIds.forEach { id ->
            boonById(id)?.let { acc = acc + it.modifiers }
        }
        return acc.clamped()
    }
}
