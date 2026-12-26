package com.habitat.companion.v3.core.domain.rpg

/**
 * Original, non-copyrighted 52-boss roster organized into 4 Acts × 13 weeks (Wave 10B).
 * Weeks 13, 26, 39, and 52 are [BossTier.ACT_FINALE_BOSS] encounters with a `45m`
 * Time Bank bounty matching Wave 1B's `TimeBankConfig.bossDefeatRewardMinutes` verbatim.
 *
 * ZERO `android.*` imports.
 */
object DefaultBossCatalog {

    const val DEFAULT_PACK_ID: String = "habitat_default_52"
    const val DEFAULT_PACK_TITLE: String = "Chronicles of Quiet Iron"
    const val DEFAULT_PACK_AUTHOR: String = "Habitat Original"

    private data class BossSeed(
        val name: String,
        val title: String,
        val lore: String,
        val elementTag: String,
        val visualThemeKey: String
    )

    private val actTitles = mapOf(
        1 to "Foundations of Focus",
        2 to "Trials of Endurance",
        3 to "Crucible of Mastery",
        4 to "Citadel of Discipline"
    )

    private val act1Seeds = listOf(
        BossSeed("Cinder Scribe", "Herald of Unopened Tabs", "Collects half-started drafts in quiet dust until the first honest line breaks its ink.", "ember", "obsidian_ember"),
        BossSeed("Fog Warden", "Keeper of Morning Drift", "Cloaks the first waking hour in tepid hesitation; clarity cuts clean through its veil.", "mist", "slate_mist"),
        BossSeed("Rusted Pendulum", "Staller of Simple Tasks", "Ticks loudly while moving nothing; one decisive strike sets real motion back in swing.", "iron", "charcoal_iron"),
        BossSeed("Scroll Moth", "Feeder on Spare Glances", "Circles bright panes after dusk, multiplying every idle tap into a lost quarter-hour.", "dusk", "indigo_dusk"),
        BossSeed("Brittle Lantern", "Omen of Scattered Plans", "Flickers between five unfinished priorities at once, starving the one that counts.", "amber", "warm_amber"),
        BossSeed("Hollow Chime", "Echo of False Alerts", "Rings urgent when nothing is at stake, training attention to shatter on command.", "echo", "steel_echo"),
        BossSeed("Silt Collector", "Hoarder of Small Delays", "Turns five-minute errands into a heavy dike blocking the rest of the afternoon.", "earth", "umber_earth"),
        BossSeed("Glass Mirror", "Critic of Draft One", "Reflects every flaw before a sentence finishes forming; steady output dulls its glare.", "frost", "silver_frost"),
        BossSeed("Velvet Snare", "Broker of Soft Excuses", "Offers one more break wrapped in soothing math until the daylight ledger runs dry.", "velvet", "plum_velvet"),
        BossSeed("Ash Hourglass", "Counter of Wasted Noon", "Drains silence into static whenever the desk stays open without a single clear goal.", "ash", "basalt_ash"),
        BossSeed("Tangle Weaver", "Architect of Side Quests", "Spins busywork ribbons over real study until structure shears the knots apart.", "vine", "linen_sage"),
        BossSeed("Dull Compass", "Guide to Easy Corners", "Points steadily toward low-friction comfort instead of the chapter waiting ahead.", "brass", "aged_brass"),
        BossSeed("The Inertia Colossus", "Sovereign of Act I", "A towering slab of postponed mornings forged from a hundred unstarted hours. Sustained cadence cracks its foundation.", "stone", "obsidian_ember")
    )

    private val act2Seeds = listOf(
        BossSeed("Grey Pulse", "Drainer of Mid-Week Grit", "Settles behind the eyes on Wednesday afternoons when novelty has already faded.", "slate", "slate_mist"),
        BossSeed("Sunken Bell", "Toll of Broken Streaks", "Convinced one missed evening ruins a whole month; returning tomorrow silences it.", "bronze", "aged_brass"),
        BossSeed("Paper Mirage", "Illusion of Passive Reading", "Piles neat highlights without a single recalled fact; active testing shatters the haze.", "parchment", "warm_paper"),
        BossSeed("Split Anvil", "Hammer of Context Switches", "Splits one deep hour into twelve thin shards that never quite hold an edge.", "iron", "charcoal_iron"),
        BossSeed("Mossy Gate", "Watcher of the Plateau", "Guards the flat middle weeks where visible scores pause while real skill sets.", "moss", "linen_sage"),
        BossSeed("Copper Leech", "Thief of Late Sleep", "Promises ten extra minutes after midnight and invoices double the next morning.", "copper", "warm_amber"),
        BossSeed("Drift Hound", "Chaser of Tangent Notes", "Bolts down every intriguing footnote until the core syllabus vanishes behind trees.", "shadow", "indigo_dusk"),
        BossSeed("Static Choir", "Chorus of Mild Boredom", "Hums whenever review decks grow repetitive, begging for any sharper noise.", "spark", "steel_echo"),
        BossSeed("Clay Mask", "Hider of Weak Topics", "Paints over shaky chapters with familiar drills so blind spots survive until exams.", "clay", "umber_earth"),
        BossSeed("Slack Cord", "Unraveler of Standards", "Loosens one small rule on Friday and asks for two more by Monday dawn.", "hemp", "warm_paper"),
        BossSeed("Salt Frost", "Sting of First Setbacks", "Freezes confidence right after a tough quiz score instead of logging the lesson.", "frost", "silver_frost"),
        BossSeed("Heavy Quiver", "Weight of Over-Planning", "Stacks ten fancy trackers atop the desk until none of the arrows leave the bow.", "ash", "basalt_ash"),
        BossSeed("The Attrition Regent", "Sovereign of Act II", "Neither loud nor cruel—simply patient enough to outlast rushed enthusiasm. Consistent weeks break its long siege.", "iron", "steel_echo")
    )

    private val act3Seeds = listOf(
        BossSeed("Prism Viper", "Twister of Hard Proofs", "Coils around multi-step logic until slow diagramming pins every variable down.", "prism", "silver_frost"),
        BossSeed("Storm Conduit", "Herald of Feed Noise", "Funnels rapid outrage and bright headlines into the calmest stretch of focus.", "storm", "indigo_dusk"),
        BossSeed("Gilded Crow", "Tempter of Quick Wins", "Drops shiny trivial tasks beside difficult frogs to siphon pride without progress.", "gold", "warm_amber"),
        BossSeed("Hollow Scholar", "Phantom of Cramming", "Trades deep retention for frantic midnight stacks that dissolve after sunrise.", "ink", "basalt_ash"),
        BossSeed("Iron Vice", "Squeezer of Tight Weeks", "Compresses lectures, labs, and recovery into a narrow corridor demanding ruthless triage.", "iron", "charcoal_iron"),
        BossSeed("Brimstone Wasp", "Trigger of Impatience", "Stings when mastery takes three passes instead of one effortless glance.", "ember", "obsidian_ember"),
        BossSeed("Mirror Tide", "Flood of Comparison", "Measures quiet personal craft against loud highlight reels far off the path.", "tide", "slate_mist"),
        BossSeed("Shatter Kiln", "Furnace of Rough Reviews", "Burns away guesswork during dense recall blocks until durable memory remains.", "fire", "obsidian_ember"),
        BossSeed("Knot Warden", "Custodian of Edge Cases", "Lurks in exception tables and subtle distinctions where skimmed notes fall flat.", "thorn", "linen_sage"),
        BossSeed("Pale Metronome", "Tempter of Fast Slips", "Drives pace just beyond accuracy until careless errors drain steady gains.", "bone", "warm_paper"),
        BossSeed("Blindfold Sage", "Voice of Overconfidence", "Whispers that you already know this section right before skipping the practice set.", "dusk", "plum_velvet"),
        BossSeed("Vane Sentinel", "Shifter of Weekly Goals", "Rewrites Friday targets on Tuesday night so nothing ever lands finished.", "brass", "aged_brass"),
        BossSeed("The Tempest Archon", "Sovereign of Act III", "Commands storms of complexity, ego, and overlapping deadlines all at once. Grounded execution strips its crown.", "storm", "indigo_dusk")
    )

    private val act4Seeds = listOf(
        BossSeed("Ember Husk", "Ghost of Late Burnout", "Smolders after months of effort, asking for rest disguised as cynicism; disciplined recovery starves it.", "ash", "basalt_ash"),
        BossSeed("Obsidian Quill", "Judge of Perfect Lines", "Crosses out working drafts until midnight chasing elegance instead of completion.", "obsidian", "obsidian_ember"),
        BossSeed("Winter Hearth", "Lure of Final Drift", "Whispers that the hardest stretch is nearly over—why keep holding the line now?", "frost", "silver_frost"),
        BossSeed("Debt Wraith", "Keeper of Old Excuses", "Reopens settled doubts from earlier months to tax the final push.", "shadow", "plum_velvet"),
        BossSeed("Basalt Shield", "Wall of Tough Chapters", "Absorbs lazy effort without flinching, yielding only to timed, honest reps.", "stone", "charcoal_iron"),
        BossSeed("Flicker Crown", "Mirage of One Last Rush", "Offers heroic chaos over calm checklists when the margin for error is thinnest.", "gold", "warm_amber"),
        BossSeed("Hollow Harbor", "Dock of Premature Ease", "Invites anchors down a mile short of the goal while energy still holds.", "mist", "slate_mist"),
        BossSeed("Soot Reaper", "Thief of Quiet Health", "Trades water, sleep, and walks for thin extra hours that cost twice as much later.", "soot", "basalt_ash"),
        BossSeed("Chiseled Echo", "Test of Long Recall", "Pulls threads from Act I forward to verify foundations stayed true beneath weight.", "marble", "warm_paper"),
        BossSeed("Brazen Lock", "Guard of the Vault Door", "Tests every habit built across forty-nine weeks under calm, deliberate pressure.", "bronze", "aged_brass"),
        BossSeed("Silent Zenith", "Watcher of the Thin Air", "Quiet enough that only genuine self-command keeps the cadence steady.", "silver", "silver_frost"),
        BossSeed("Dawn Sentinel", "Last Herald of the Citadel", "Stands before the final week refusing shortcuts; ordinary excellence unlocks the arch.", "dawn", "linen_sage"),
        BossSeed("The Sovereign of Quiet Iron", "Final Sovereign of the Year", "The sum of fifty-one conquered weeks—forged from patience, honest ledgers, and unglamorous daily return. Defeating it seals the cycle.", "iron", "obsidian_ember")
    )

    val defaultBosses: List<BossDefinition> = buildDefaultBosses()

    val defaultPack: BossStoryPack = BossStoryPack(
        packId = DEFAULT_PACK_ID,
        packTitle = DEFAULT_PACK_TITLE,
        packAuthor = DEFAULT_PACK_AUTHOR,
        version = 1,
        bosses = defaultBosses
    )

    private fun buildDefaultBosses(): List<BossDefinition> {
        val allActs = listOf(act1Seeds, act2Seeds, act3Seeds, act4Seeds)
        return buildList(52) {
            var week = 1
            allActs.forEachIndexed { actIdxZero, seeds ->
                val actIndex = actIdxZero + 1
                val actTitle = actTitles.getValue(actIndex)
                seeds.forEachIndexed { inActIdx, seed ->
                    val isActFinale = inActIdx == 12
                    val tier = if (isActFinale) BossTier.ACT_FINALE_BOSS else BossTier.WEEKLY_BOSS
                    val baseHp = if (isActFinale) {
                        550 + actIdxZero * 130
                    } else {
                        220 + (week - 1) * 6 + actIdxZero * 15
                    }
                    val baseXp = if (isActFinale) {
                        180 + actIdxZero * 40
                    } else {
                        75 + (week - 1) * 2
                    }
                    val baseGold = if (isActFinale) {
                        90 + actIdxZero * 20
                    } else {
                        35 + week
                    }
                    val timeBankMinutes = when {
                        isActFinale -> 45
                        actIndex == 1 -> 20
                        actIndex == 2 -> 25
                        actIndex == 3 -> 30
                        else -> 35
                    }
                    val paddedWeek = week.toString().padStart(2, '0')
                    add(
                        BossDefinition(
                            bossId = "default_act${actIndex}_w$paddedWeek",
                            weekIndex = week,
                            actIndex = actIndex,
                            actTitle = actTitle,
                            name = seed.name,
                            title = seed.title,
                            lore = seed.lore,
                            elementTag = seed.elementTag,
                            visualThemeKey = seed.visualThemeKey,
                            baseTier = tier,
                            baseMaxHp = baseHp,
                            baseXpReward = baseXp,
                            baseGoldReward = baseGold,
                            baseTimeBankRewardMinutes = timeBankMinutes
                        )
                    )
                    week += 1
                }
            }
        }
    }
}
