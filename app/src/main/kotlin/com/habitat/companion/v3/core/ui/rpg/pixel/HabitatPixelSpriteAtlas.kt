package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.shop.RelicSlotCategory
import com.habitat.companion.v3.core.domain.rpg.shop.ShopItemKind

/**
 * Unified Wave 12F original pixel-art atlas and canonical Habitat domain enum mapper.
 * Zero Android SDK imports, zero external assets, zero franchise references.
 */
object HabitatPixelSpriteAtlas {

    private fun frame(paletteId: String, vararg rows: String): PixelSpriteFrame {
        val size = requireNotNull(HabitatPixelPalettes.byId(paletteId)?.size) {
            "Missing palette '$paletteId'"
        }
        return PixelSpriteCodec.decodeIndexedGrid(rows.toList(), size)
    }

    private val entityAndItemSprites: List<PixelSpriteSpec> = listOf(
        // Canonical combat & boss tokens
        PixelSpriteSpec(
            id = "TOKEN_ENEMY_STRIKER",
            displayName = "Striker Token",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.SLATE_SILHOUETTE,
            frameDurationMs = 300L,
            category = PixelSpriteCategory.ENTITY,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "................",
                    "....11....11....",
                    "...1421111241...",
                    "..122222222221..",
                    "..122662266221..",
                    "..122222222221..",
                    "...1237777321...",
                    "...1233333321...",
                    "..122233332221..",
                    "..122.1221.221..",
                    "...1..1221..1...",
                    "......1331......",
                    ".....12..21.....",
                    ".....11..11.....",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "....11....11....",
                    "...1421111241...",
                    "..122222222221..",
                    "..122662266221..",
                    "..122222222221..",
                    "...1237777321...",
                    "...1233333321...",
                    "..122233332221..",
                    "..122.1221.221..",
                    "...1..1221..1...",
                    "......1331......",
                    ".....12..21.....",
                    ".....11..11.....",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TOKEN_ENEMY_CASTER",
            displayName = "Caster Token",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_ARCANE,
            frameDurationMs = 320L,
            category = PixelSpriteCategory.ENTITY,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_ARCANE,
                    ".......11.......",
                    "......1441......",
                    ".....135531.....",
                    "....12344321....",
                    "....12155121....",
                    "....12222221....",
                    "...1233883321...",
                    "..123344443321..",
                    "..123345543321..",
                    "...1233333321...",
                    "...1223333221...",
                    "....12222221....",
                    ".....12..21.....",
                    "................",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.EMISSIVE_ARCANE,
                    ".......11.......",
                    "......1551......",
                    ".....146641.....",
                    "....12355321....",
                    "....12166121....",
                    "....12222221....",
                    "...1233883321...",
                    "..123345543321..",
                    "..123356653321..",
                    "...1233333321...",
                    "...1223333221...",
                    "....122..221....",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TOKEN_ENEMY_GUARD",
            displayName = "Guard Token",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_FROST,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ENTITY,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_FROST,
                    "....11111111....",
                    "...1788888871...",
                    "..173444444371..",
                    "..173553355371..",
                    "..173333333371..",
                    ".17733366333771.",
                    ".17333344333371.",
                    ".17333333333371.",
                    "..173333333371..",
                    "...1733223371...",
                    "...1223223221...",
                    "...122.11.221...",
                    "...111....111...",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TOKEN_BOSS_SIGIL",
            displayName = "Boss Sigil",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.SLATE_SILHOUETTE,
            frameDurationMs = 280L,
            category = PixelSpriteCategory.ENTITY,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "..11...11...11..",
                    ".1771.1881.1771.",
                    ".12711288211721.",
                    "..122222222221..",
                    "..123663366321..",
                    ".12336633663321.",
                    ".12333377333321.",
                    "..123388883321..",
                    "..122333333221..",
                    "...1222222221...",
                    "..171222222171..",
                    "..171.1221.171..",
                    "...1...11...1...",
                    "................",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    ".111...11...111.",
                    ".1871.1881.1781.",
                    "..171128821171..",
                    "..122222222221..",
                    "..123773377321..",
                    ".12336633663321.",
                    ".12333388333321.",
                    "..123377773321..",
                    "..122333333221..",
                    "...1222222221...",
                    "..171222222171..",
                    "..171.1221.171..",
                    "...1...11...1...",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        // Item & UI iconography
        PixelSpriteSpec(
            id = "ICON_POTION",
            displayName = "Tonic Vial",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_VERDANT,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_VERDANT,
                    "......1111......",
                    "......1771......",
                    ".....111111.....",
                    "......1331......",
                    "......1441......",
                    ".....134431.....",
                    "....13455431....",
                    "...1345665431...",
                    "...1345555431...",
                    "...1344444431...",
                    "...1234444321...",
                    "....12333321....",
                    ".....111111.....",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_BLADE",
            displayName = "Forged Blade",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_FROST,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_FROST,
                    "............111.",
                    "...........1661.",
                    "..........16551.",
                    ".........16541..",
                    "........16541...",
                    ".......16541....",
                    "......16541.....",
                    "..11.16541......",
                    "..1716541.......",
                    "...17541........",
                    "...1771.........",
                    "..121171........",
                    ".1221.11........",
                    ".111............",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_SHIELD",
            displayName = "Bastion Shield",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_FROST,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_FROST,
                    "................",
                    "...1111111111...",
                    "..188888888881..",
                    "..183444444381..",
                    "..183466444381..",
                    "..183456544381..",
                    "..183445444381..",
                    "..183333333381..",
                    "...1833333381...",
                    "...1833333381...",
                    "....18333381....",
                    ".....183381.....",
                    "......1881......",
                    ".......11.......",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_TOME",
            displayName = "Field Tome",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_ARCANE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_ARCANE,
                    "................",
                    "...1111111111...",
                    "..123333333321..",
                    "..123444444321..",
                    "..123488884321..",
                    "..123485584321..",
                    "..123485584321..",
                    "..123488884321..",
                    "..123444444321..",
                    "..123333333321..",
                    "..166666666661..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_COIN",
            displayName = "Gold Coin",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.GOLD_AND_RELIC,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.GOLD_AND_RELIC,
                    "................",
                    ".....111111.....",
                    "....15666651....",
                    "...1567766551...",
                    "...1567556651...",
                    "...1565445651...",
                    "...1565445651...",
                    "...1565445651...",
                    "...1565566551...",
                    "...1456666541...",
                    "....14555541....",
                    ".....111111.....",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_RELIC",
            displayName = "Relic Shard",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.GOLD_AND_RELIC,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.GOLD_AND_RELIC,
                    "................",
                    ".......11.......",
                    "......1671......",
                    ".....168761.....",
                    "....15888751....",
                    "...1588778851...",
                    "...1488778841...",
                    "....14888841....",
                    ".....148841.....",
                    "......1441......",
                    ".......11.......",
                    "................",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_KEY",
            displayName = "Gate Key",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.GOLD_AND_RELIC,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.GOLD_AND_RELIC,
                    "................",
                    "................",
                    "................",
                    "...1111.........",
                    "..167761........",
                    "..161161111111..",
                    "..167765666661..",
                    "..155551115151..",
                    "...1111...1111..",
                    "................",
                    "................",
                    "................",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "ICON_SKULL",
            displayName = "Hazard Mark",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.SLATE_SILHOUETTE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.ITEM,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "................",
                    ".....111111.....",
                    "...1188888811...",
                    "..188888888881..",
                    "..188888888881..",
                    "..188118811881..",
                    "..188118811881..",
                    "..188881188881..",
                    "...1888888881...",
                    "....181818181...",
                    "....181818181...",
                    ".....1111111....",
                    "................",
                    "................",
                    "................",
                    "................"
                )
            )
        )
    )

    val allSprites: List<PixelSpriteSpec> =
        HabitatPixelSpriteTiles.heroSprites +
            HabitatPixelSpriteTiles.tileSprites +
            HabitatPixelSpriteTiles.propSprites +
            entityAndItemSprites

    private val spriteMap: Map<String, PixelSpriteSpec> = allSprites.associateBy { it.id }

    fun spriteById(id: String): PixelSpriteSpec? = spriteMap[id]

    fun paletteById(id: String): PixelPalette? = HabitatPixelPalettes.byId(id)

    fun spriteIdForNodeType(type: DungeonNodeType): String = when (type) {
        DungeonNodeType.START -> "TILE_STAIRS_DOWN"
        DungeonNodeType.COMBAT -> "TOKEN_ENEMY_STRIKER"
        DungeonNodeType.CRITTER -> "TOKEN_ENEMY_CASTER"
        DungeonNodeType.TREASURE_CHEST -> "PROP_CHEST_CLOSED"
        DungeonNodeType.SHRINE_REST -> "PROP_SHRINE"
        DungeonNodeType.SHOP -> "PROP_SHOP_COUNTER"
        DungeonNodeType.TRAP_HAZARD -> "PROP_TRAP_ARMED"
        DungeonNodeType.ACT_BOSS_GATE -> "TOKEN_BOSS_SIGIL"
    }

    fun spriteIdForEnemyKind(kind: EnemyKind): String = when (kind) {
        EnemyKind.STANDARD_MONSTER -> "TOKEN_ENEMY_STRIKER"
        EnemyKind.ELITE_MONSTER -> "TOKEN_ENEMY_GUARD"
        EnemyKind.CRITTER -> "TOKEN_ENEMY_CASTER"
        EnemyKind.ACT_BOSS_GUARDIAN -> "TOKEN_BOSS_SIGIL"
    }

    fun spriteIdForBossTier(tier: BossTier): String = when (tier) {
        BossTier.WEEKLY_BOSS -> "TOKEN_ENEMY_GUARD"
        BossTier.ACT_FINALE_BOSS -> "TOKEN_BOSS_SIGIL"
        BossTier.MEGA_BOSS -> "TOKEN_BOSS_SIGIL"
        BossTier.CUSTOM_STORY_BOSS -> "ICON_RELIC"
    }

    fun paletteIdForBossTier(tier: BossTier): String = when (tier) {
        BossTier.WEEKLY_BOSS -> HabitatPixelPalettes.SLATE_SILHOUETTE
        BossTier.ACT_FINALE_BOSS -> HabitatPixelPalettes.EMISSIVE_ARCANE
        BossTier.MEGA_BOSS -> HabitatPixelPalettes.TORCH_EMBER
        BossTier.CUSTOM_STORY_BOSS -> HabitatPixelPalettes.EMISSIVE_FROST
    }

    fun spriteIdForShopItemKind(kind: ShopItemKind): String = when (kind) {
        ShopItemKind.CONSUMABLE_HEAL -> "ICON_POTION"
        ShopItemKind.CONSUMABLE_MANA -> "ICON_TOME"
        ShopItemKind.CONSUMABLE_FULL_RESTORE -> "PROP_SHRINE"
        ShopItemKind.UTILITY_SCOUT_CHARGE -> "PROP_LANTERN"
        ShopItemKind.UTILITY_COMBAT_TONIC -> "ICON_BLADE"
        ShopItemKind.RELIC_SHARD_BUNDLE -> "ICON_RELIC"
    }

    fun spriteIdForRelicCategory(category: RelicSlotCategory): String = when (category) {
        RelicSlotCategory.OFFENSE -> "ICON_BLADE"
        RelicSlotCategory.DEFENSE -> "ICON_SHIELD"
        RelicSlotCategory.PROGRESSION -> "ICON_RELIC"
    }

    /**
     * Pure structural validator verifying uniqueness, valid palette refs, non-blank frames,
     * hero multi-frame loops, and complete coverage of canonical domain enum mappings & autotiles.
     */
    fun validateAtlas(): List<String> {
        val errors = mutableListOf<String>()
        val paletteIds = HabitatPixelPalettes.allPalettes.map { it.id }
        if (paletteIds.toSet().size != paletteIds.size) {
            errors += "Duplicate palette IDs detected."
        }
        val spriteIds = allSprites.map { it.id }
        if (spriteIds.toSet().size != spriteIds.size) {
            errors += "Duplicate sprite IDs detected."
        }

        for (spec in allSprites) {
            val pal = paletteById(spec.defaultPaletteId)
            if (pal == null) {
                errors += "Sprite '${spec.id}' references unknown palette '${spec.defaultPaletteId}'."
                continue
            }
            for ((idx, frame) in spec.frames.withIndex()) {
                if (!frame.hasVisiblePixel()) {
                    errors += "Sprite '${spec.id}' frame $idx has zero visible pixels."
                }
                for (px in frame.indices) {
                    if (px !in 0 until pal.size) {
                        errors += "Sprite '${spec.id}' frame $idx contains index $px >= palette size ${pal.size}."
                        break
                    }
                }
            }
            if (spec.category == PixelSpriteCategory.HERO && spec.frames.size < 2) {
                errors += "Hero sprite '${spec.id}' must include at least 2 animation frames."
            }
        }

        DungeonNodeType.entries.forEach { t ->
            if (spriteById(spriteIdForNodeType(t)) == null) errors += "Missing sprite for DungeonNodeType.$t"
        }
        EnemyKind.entries.forEach { k ->
            if (spriteById(spriteIdForEnemyKind(k)) == null) errors += "Missing sprite for EnemyKind.$k"
        }
        BossTier.entries.forEach { b ->
            if (spriteById(spriteIdForBossTier(b)) == null) errors += "Missing sprite for BossTier.$b"
            if (paletteById(paletteIdForBossTier(b)) == null) errors += "Missing palette for BossTier.$b"
        }
        ShopItemKind.entries.forEach { s ->
            if (spriteById(spriteIdForShopItemKind(s)) == null) errors += "Missing sprite for ShopItemKind.$s"
        }
        RelicSlotCategory.entries.forEach { r ->
            if (spriteById(spriteIdForRelicCategory(r)) == null) errors += "Missing sprite for RelicSlotCategory.$r"
        }
        for (mask in 0..DungeonWallAutotile.ALL_MASK) {
            val placement = DungeonWallAutotile.resolvePlacement(mask)
            if (spriteById(placement.variantSpriteId) == null) {
                errors += "Autotile mask $mask references unknown sprite '${placement.variantSpriteId}'."
            }
        }
        return errors
    }
}
