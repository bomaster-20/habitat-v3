package com.habitat.companion.v3.core.ui.rpg.pixel

/**
 * Original handcrafted 16x16 hex-nibble pixel grids for Habitat's explorer hero,
 * dungeon architectural tiles, and interactive props.
 *
 * Palette key reminders:
 * - `.` = transparent (index 0)
 * - `1` = crisp dark silhouette outline
 * Zero Android SDK imports.
 */
internal object HabitatPixelSpriteTiles {

    private fun frame(paletteId: String, vararg rows: String): PixelSpriteFrame {
        val size = requireNotNull(HabitatPixelPalettes.byId(paletteId)?.size) {
            "Missing palette '$paletteId'"
        }
        return PixelSpriteCodec.decodeIndexedGrid(rows.toList(), size)
    }

    val heroSprites: List<PixelSpriteSpec> = listOf(
        // HERO_DOWN — hood, satchel, cloak, boots (idle + step A + step B)
        PixelSpriteSpec(
            id = "HERO_DOWN",
            displayName = "Explorer (Front)",
            width = 16,
            height = 16,
            defaultPaletteId = HabitatPixelPalettes.HERO_EXPLORER,
            frameDurationMs = 190L,
            category = PixelSpriteCategory.HERO,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455555541...",
                    "...1447777441...",
                    "...1471771741...",
                    "...1477777741...",
                    "....11899811....",
                    "...1455885541...",
                    "..145533335541..",
                    "..145658856541..",
                    "...1245555421...",
                    "...1224444221...",
                    "....122..221....",
                    "....122..221....",
                    "....111..111....",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455555541...",
                    "...1447777441...",
                    "...1471771741...",
                    "...1477777741...",
                    "....11899811....",
                    "...1455885541...",
                    "..145533335541..",
                    "..145658856541..",
                    "...1245555421...",
                    "...1224444221...",
                    "...122...221....",
                    "..122.....221...",
                    "..111.....111...",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455555541...",
                    "...1447777441...",
                    "...1471771741...",
                    "...1477777741...",
                    "....11899811....",
                    "...1455885541...",
                    "..145533335541..",
                    "..145658856541..",
                    "...1245555421...",
                    "...1224444221...",
                    "....122...221...",
                    "...122.....221..",
                    "...111.....111..",
                    "................"
                )
            )
        ),
        // HERO_UP — back of cloak & travel pack (idle + step A + step B)
        PixelSpriteSpec(
            id = "HERO_UP",
            displayName = "Explorer (Back)",
            width = 16,
            height = 16,
            defaultPaletteId = HabitatPixelPalettes.HERO_EXPLORER,
            frameDurationMs = 190L,
            category = PixelSpriteCategory.HERO,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455665541...",
                    "...1455555541...",
                    "...1445555441...",
                    "...1444554441...",
                    "....11333311....",
                    "...1433883341...",
                    "..145332233541..",
                    "..145333333541..",
                    "...1244334421...",
                    "...1224444221...",
                    "....122..221....",
                    "....122..221....",
                    "....111..111....",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455665541...",
                    "...1455555541...",
                    "...1445555441...",
                    "...1444554441...",
                    "....11333311....",
                    "...1433883341...",
                    "..145332233541..",
                    "..145333333541..",
                    "...1244334421...",
                    "...1224444221...",
                    "...122...221....",
                    "...122....11....",
                    "...111..........",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...1455665541...",
                    "...1455555541...",
                    "...1445555441...",
                    "...1444554441...",
                    "....11333311....",
                    "...1433883341...",
                    "..145332233541..",
                    "..145333333541..",
                    "...1244334421...",
                    "...1224444221...",
                    "....122...221...",
                    "....11....1221..",
                    "..........111...",
                    "................"
                )
            )
        ),
        // HERO_RIGHT — profile facing right (LEFT uses PixelSpriteCodec.flipHorizontal)
        PixelSpriteSpec(
            id = "HERO_RIGHT",
            displayName = "Explorer (Side)",
            width = 16,
            height = 16,
            defaultPaletteId = HabitatPixelPalettes.HERO_EXPLORER,
            frameDurationMs = 190L,
            category = PixelSpriteCategory.HERO,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...145555641....",
                    "...144557771....",
                    "...144577171....",
                    "...144577771....",
                    "....1139881.....",
                    "...13355881.....",
                    "..1333565841....",
                    "..1334555541....",
                    "...124554421....",
                    "....1244421.....",
                    "....122.221.....",
                    "....122.221.....",
                    "....111.111.....",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...145555641....",
                    "...144557771....",
                    "...144577171....",
                    "...144577771....",
                    "....1139881.....",
                    "...13355881.....",
                    "..1333565841....",
                    "..1334555541....",
                    "...124554421....",
                    "....1244421.....",
                    "...122...221....",
                    "..122.....221...",
                    "..111.....111...",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.HERO_EXPLORER,
                    ".....111111.....",
                    "....14566541....",
                    "...145555641....",
                    "...144557771....",
                    "...144577171....",
                    "...144577771....",
                    "....1139881.....",
                    "...13355881.....",
                    "..1333565841....",
                    "..1334555541....",
                    "...124554421....",
                    "....1244421.....",
                    ".....12221......",
                    ".....12221......",
                    ".....11111......",
                    "................"
                )
            )
        )
    )

    val tileSprites: List<PixelSpriteSpec> = listOf(
        PixelSpriteSpec(
            id = "TILE_FLOOR_PLAIN",
            displayName = "Stone Floor",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "3333333223333333",
                    "3444444324444443",
                    "3444444324444543",
                    "3445444324444443",
                    "3444444324444443",
                    "3444444324444443",
                    "3333333223333333",
                    "2222222222222222",
                    "3332333333332333",
                    "4432444444442444",
                    "4432444445442444",
                    "4432444444442444",
                    "4432445444442444",
                    "4432444444442444",
                    "3332333333332333",
                    "2222222222222222"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_FLOOR_CRACKED",
            displayName = "Cracked Floor",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "3333333223333333",
                    "3444444324444443",
                    "3444144324444443",
                    "3441444324441443",
                    "3411444324414443",
                    "3444144324144443",
                    "3333133223133333",
                    "2222212221222222",
                    "3332313313332333",
                    "4432441144442444",
                    "4432444144442444",
                    "4432444414442444",
                    "4432444414442444",
                    "4432444444442444",
                    "3332333333332333",
                    "2222222222222222"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_FLOOR_MOSS",
            displayName = "Mossy Floor",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "3388333223333333",
                    "3899844324444443",
                    "3889444324488443",
                    "3444444324898443",
                    "3444444324484443",
                    "3444444324444443",
                    "3333333223333333",
                    "2222222222222882",
                    "3332333333338998",
                    "4432444444442888",
                    "4432488444442444",
                    "4432898444442444",
                    "4432484444442444",
                    "4432444444442444",
                    "3332333333332333",
                    "2222222222222222"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_WALL_SOLID",
            displayName = "Solid Stone Wall",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "1344444134444441",
                    "1345544134555441",
                    "1344444134444441",
                    "1222222122222221",
                    "1111111111111111",
                    "1444134444441341",
                    "1544134555441341",
                    "1444134444441341",
                    "1222122222221221",
                    "1111111111111111",
                    "1344444134444441",
                    "1345444134455441",
                    "1344444134444441",
                    "1222222122222221",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_WALL_FACE",
            displayName = "Wall Front Face",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "6666666666666666",
                    "5555555555555555",
                    "1111111111111111",
                    "1455544145555441",
                    "1444444144444441",
                    "1333333133333331",
                    "1111111111111111",
                    "1441455554414541",
                    "1441444444414441",
                    "1331333333313331",
                    "1111111111111111",
                    "1333333133333331",
                    "1222222122222221",
                    "1222222222222221",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_WALL_TOP_EDGE",
            displayName = "Wall Top Cap",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "7777777777777777",
                    "6666666666666666",
                    "5555555555555555",
                    "4444444144444444",
                    "4454444144445444",
                    "4444444144444444",
                    "3333333133333333",
                    "3331333333331333",
                    "3441444444441443",
                    "3441444444441443",
                    "3331333333331333",
                    "2222222222222222",
                    "2222222222222222",
                    "1111111111111111",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_WALL_CORNER",
            displayName = "Wall Corner",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "1777777777777777",
                    "1766666666666666",
                    "1765555555555555",
                    "1765444444444444",
                    "1765444144445444",
                    "1765444144444444",
                    "1765333133333333",
                    "1765333333331333",
                    "1765444444441443",
                    "1765444444441443",
                    "1765333333331333",
                    "1765222222222222",
                    "1664222222222222",
                    "1553111111111111",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_STONE_BRICK_FRAME",
            displayName = "Stone Brick Frame",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.UI_FRAME,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "1666666116666661",
                    "1555554115555541",
                    "1444443114444431",
                    "1111111111111111",
                    "1661166666611661",
                    "1541155555411541",
                    "1431144444311431",
                    "1111111111111111",
                    "1666666116666661",
                    "1555554115555541",
                    "1444443114444431",
                    "1111111111111111",
                    "1661166666611661",
                    "1431144444311431",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_DOOR_CLOSED",
            displayName = "Closed Gate",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TOWN_TIMBER,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TOWN_TIMBER,
                    "1111111111111111",
                    "1666666666666661",
                    "1611111111111161",
                    "1613433113343161",
                    "1613433113343161",
                    "1612222112222161",
                    "1613433113343161",
                    "1613433113343161",
                    "1613438118343161",
                    "1613438118343161",
                    "1612222112222161",
                    "1613433113343161",
                    "1613433113343161",
                    "1612222112222161",
                    "1611111111111161",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_DOOR_OPEN",
            displayName = "Open Passage",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TOWN_TIMBER,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TOWN_TIMBER,
                    "1111111111111111",
                    "1666666666666661",
                    "1611111111111161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "161..........161",
                    "111..........111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_STAIRS_DOWN",
            displayName = "Stairs Down",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "1111111111111111",
                    "1666666666666661",
                    "1555555555555551",
                    "1111111111111111",
                    "1555555555555551",
                    "1444444444444441",
                    "1111111111111111",
                    "1444444444444441",
                    "1333333333333331",
                    "1111111111111111",
                    "1333333333333331",
                    "1222222222222221",
                    "1111111111111111",
                    "1222222222222221",
                    "1111111111111111",
                    "1111111111111111"
                )
            )
        ),
        PixelSpriteSpec(
            id = "TILE_FOG_SHROUD",
            displayName = "Fog Shroud",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.SLATE_SILHOUETTE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.TILE,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "1111111111111111",
                    "1222222222222221",
                    "1223322222232221",
                    "1233332222333221",
                    "1223322222232221",
                    "1222222222222221",
                    "1222223332222221",
                    "1222233333222221",
                    "1222223332222221",
                    "1222222222222221",
                    "1233222222223321",
                    "1233322222233321",
                    "1223222222223221",
                    "1222222222222221",
                    "1222222222222221",
                    "1111111111111111"
                )
            )
        )
    )

    val propSprites: List<PixelSpriteSpec> = listOf(
        PixelSpriteSpec(
            id = "PROP_TORCH",
            displayName = "Wall Torch",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TORCH_EMBER,
            frameDurationMs = 220L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TORCH_EMBER,
                    ".......5........",
                    "......565.......",
                    ".....56765......",
                    ".....57875......",
                    ".....46764......",
                    "......454.......",
                    ".....12221......",
                    ".....12321......",
                    "......131.......",
                    "......131.......",
                    "......131.......",
                    "......121.......",
                    "......121.......",
                    "......111.......",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.TORCH_EMBER,
                    "........5.......",
                    ".......565......",
                    "......56765.....",
                    ".....567875.....",
                    ".....457644.....",
                    "......454.......",
                    ".....12221......",
                    ".....12321......",
                    "......131.......",
                    "......131.......",
                    "......131.......",
                    "......121.......",
                    "......121.......",
                    "......111.......",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_CHEST_CLOSED",
            displayName = "Treasure Chest",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.GOLD_AND_RELIC,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.GOLD_AND_RELIC,
                    "................",
                    "................",
                    "...1111111111...",
                    "..155333333551..",
                    "..153333333351..",
                    "..166666666661..",
                    "..122227722221..",
                    "..133336733331..",
                    "..133336633331..",
                    "..155333333551..",
                    "..152222222251..",
                    "..166666666661..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_CHEST_OPEN",
            displayName = "Open Chest",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.GOLD_AND_RELIC,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.GOLD_AND_RELIC,
                    "...1111111111...",
                    "..155222222551..",
                    "..166666666661..",
                    "..111111111111..",
                    "..111887788111..",
                    "..118766667811..",
                    "..166666666661..",
                    "..122226622221..",
                    "..133333333331..",
                    "..133333333331..",
                    "..152222222251..",
                    "..166666666661..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_SHRINE",
            displayName = "Rest Shrine",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.EMISSIVE_VERDANT,
            frameDurationMs = 360L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.EMISSIVE_VERDANT,
                    ".......56.......",
                    "......5655......",
                    "......4565......",
                    ".......45.......",
                    ".....111111.....",
                    "....13444431....",
                    "....13455431....",
                    "....13444431....",
                    "...1223333221...",
                    "...1223883221...",
                    "...1223333221...",
                    "..177777777771..",
                    "..172222222271..",
                    "..111111111111..",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.EMISSIVE_VERDANT,
                    ".......65.......",
                    ".....5.56.5.....",
                    "......5665......",
                    ".......45.......",
                    ".....111111.....",
                    "....13455431....",
                    "....13566531....",
                    "....13455431....",
                    "...1223333221...",
                    "...1223883221...",
                    "...1223333221...",
                    "..177777777771..",
                    "..172222222271..",
                    "..111111111111..",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_TRAP_IDLE",
            displayName = "Inactive Trap Plate",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.CAVERN_STONE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.CAVERN_STONE,
                    "................",
                    "................",
                    "..111111111111..",
                    "..144444444441..",
                    "..141313313141..",
                    "..143333333341..",
                    "..141333333141..",
                    "..143332233341..",
                    "..143332233341..",
                    "..141333333141..",
                    "..143333333341..",
                    "..141313313141..",
                    "..144444444441..",
                    "..111111111111..",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_TRAP_ARMED",
            displayName = "Armed Spike Trap",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.SLATE_SILHOUETTE,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.SLATE_SILHOUETTE,
                    "................",
                    "................",
                    "..111111111111..",
                    "..133333333331..",
                    "..131813318131..",
                    "..136613316631..",
                    "..131633336131..",
                    "..133336633331..",
                    "..133368863331..",
                    "..131633336131..",
                    "..136613316631..",
                    "..131813318131..",
                    "..133333333331..",
                    "..111111111111..",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_ANVIL",
            displayName = "Forge Anvil",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TORCH_EMBER,
            frameDurationMs = 340L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TORCH_EMBER,
                    "................",
                    "................",
                    "................",
                    ".....676........",
                    "....56765.......",
                    "..11111111111...",
                    ".1222222222221..",
                    "..11122222211...",
                    "....12222221....",
                    "....11222211....",
                    "...1222222221...",
                    "..122222222221..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................"
                ),
                frame(
                    HabitatPixelPalettes.TORCH_EMBER,
                    "................",
                    ".......6........",
                    "......787.......",
                    ".....67876......",
                    "....4567654.....",
                    "..11111111111...",
                    ".1222222222221..",
                    "..11122222211...",
                    "....12222221....",
                    "....11222211....",
                    "...1222222221...",
                    "..122222222221..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_SHOP_COUNTER",
            displayName = "Merchant Counter",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TOWN_TIMBER,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TOWN_TIMBER,
                    "................",
                    "................",
                    ".11111111111111.",
                    ".18877887788771.",
                    ".18877887788771.",
                    ".11111111111111.",
                    "..155555555551..",
                    "..144444444441..",
                    "..133313313331..",
                    "..133313313331..",
                    "..133313313331..",
                    "..122212212221..",
                    "..111111111111..",
                    "................",
                    "................",
                    "................"
                )
            )
        ),
        PixelSpriteSpec(
            id = "PROP_LANTERN",
            displayName = "Wayfinder Lantern",
            width = 16, height = 16,
            defaultPaletteId = HabitatPixelPalettes.TORCH_EMBER,
            frameDurationMs = 0L,
            category = PixelSpriteCategory.PROP,
            frames = listOf(
                frame(
                    HabitatPixelPalettes.TORCH_EMBER,
                    "......1111......",
                    ".....12..21.....",
                    "....11111111....",
                    "...1222222221...",
                    "....12777721....",
                    "....12788721....",
                    "....12788721....",
                    "....12677621....",
                    "....12566521....",
                    "....12222221....",
                    "...1222222221...",
                    "....11111111....",
                    ".....122221.....",
                    "......1111......",
                    "................",
                    "................"
                )
            )
        )
    )
}
