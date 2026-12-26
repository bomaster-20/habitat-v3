package com.habitat.companion.v3.core.ui.rpg.pixel

/**
 * Original 4bpp (`<= 16`-color) ARGB palettes harmonized with Wave 12A's two-mood RPG system:
 * `TownSunlightHex` (warm sandstone, timber, parchment) and `TorchstoneCavernHex`
 * (obsidian slate, warm torch-gold, crisp emissive accents).
 *
 * Index `0` in every palette is strictly transparent (`0x00000000L`).
 * Zero Android SDK imports.
 */
object HabitatPixelPalettes {

    const val CAVERN_STONE = "CAVERN_STONE"
    const val TORCH_EMBER = "TORCH_EMBER"
    const val TOWN_TIMBER = "TOWN_TIMBER"
    const val HERO_EXPLORER = "HERO_EXPLORER"
    const val EMISSIVE_ARCANE = "EMISSIVE_ARCANE"
    const val EMISSIVE_FROST = "EMISSIVE_FROST"
    const val EMISSIVE_VERDANT = "EMISSIVE_VERDANT"
    const val GOLD_AND_RELIC = "GOLD_AND_RELIC"
    const val SLATE_SILHOUETTE = "SLATE_SILHOUETTE"

    val allPalettes: List<PixelPalette> = listOf(
        PixelPalette(
            id = CAVERN_STONE,
            displayName = "Cavern Stone",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF0B0D12L, // 1 deep outline / abyss
                0xFF151820L, // 2 cavern dark stone
                0xFF1F2430L, // 3 mortar shadow
                0xFF303748L, // 4 base slate brick
                0xFF475166L, // 5 mid slate highlight
                0xFF66728CL, // 6 crisp bevel edge
                0xFF8C98B0L, // 7 bright chip highlight
                0xFF316643L, // 8 damp moss dark
                0xFF6DC9A6L  // 9 damp moss tip
            )
        ),
        PixelPalette(
            id = TORCH_EMBER,
            displayName = "Torch Ember",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF140D0BL, // 1 dark iron outline
                0xFF3A2822L, // 2 forged bronze shadow
                0xFF6B4228L, // 3 wood handle
                0xFF9C4B16L, // 4 deep ember
                0xFFD45A2AL, // 5 bright flame orange
                0xFFFF8A5CL, // 6 hot ember mid
                0xFFF0C15AL, // 7 torch gold
                0xFFFFF1C4L  // 8 flame core
            )
        ),
        PixelPalette(
            id = TOWN_TIMBER,
            displayName = "Town Timber",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF281D13L, // 1 espresso outline
                0xFF4A3524L, // 2 dark oak
                0xFF6B4E35L, // 3 plank base
                0xFF966E4BL, // 4 warm sunlit oak
                0xFFC4A074L, // 5 wood highlight
                0xFFD4C4A8L, // 6 sandstone border
                0xFFEDE2CCL, // 7 parchment linen
                0xFF9C4B16L, // 8 terracotta trim
                0xFF316643L  // 9 courtyard leaf
            )
        ),
        PixelPalette(
            id = HERO_EXPLORER,
            displayName = "Hero Explorer",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF121014L, // 1 crisp dark silhouette
                0xFF2D221BL, // 2 leather boots & belt
                0xFF6B4E35L, // 3 satchel strap
                0xFF285C47L, // 4 cloak shadow
                0xFF438C6CL, // 5 cloak mid
                0xFF7AD6AAL, // 6 cloak sunlit edge
                0xFFD9B08CL, // 7 warm face tone
                0xFFF0C15AL, // 8 lantern buckle gold
                0xFFF7F0E2L  // 9 bright collar highlight
            )
        ),
        PixelPalette(
            id = EMISSIVE_ARCANE,
            displayName = "Emissive Arcane",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF140D20L, // 1 deep violet outline
                0xFF321E52L, // 2 indigo base
                0xFF5D3A8CL, // 3 royal arcane
                0xFF8C5FD1L, // 4 glowing mid
                0xFFC89EFFL, // 5 luminous rim
                0xFFEEE0FFL, // 6 core flash
                0xFF42546BL, // 7 stone socket
                0xFFF0C15AL  // 8 rune accent
            )
        ),
        PixelPalette(
            id = EMISSIVE_FROST,
            displayName = "Emissive Frost",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF0B1622L, // 1 deep slate outline
                0xFF1A3A54L, // 2 winter blue shadow
                0xFF205E80L, // 3 ice mid
                0xFF4DA3C9L, // 4 crystal edge
                0xFF7AD0F8L, // 5 frost glow
                0xFFE1F6FFL, // 6 pure specular
                0xFF303748L, // 7 metal trim
                0xFFA7BFE0L  // 8 cool shield tint
            )
        ),
        PixelPalette(
            id = EMISSIVE_VERDANT,
            displayName = "Emissive Verdant",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF0B1710L, // 1 deep forest outline
                0xFF1E402BL, // 2 pine shadow
                0xFF2C6B3EL, // 3 leaf mid
                0xFF49A364L, // 4 bright leaf
                0xFF7EDB8EL, // 5 healing glow
                0xFFDFFAE4L, // 6 soft core
                0xFF6B4E35L, // 7 bark / base
                0xFFF0C15AL  // 8 pollen gold
            )
        ),
        PixelPalette(
            id = GOLD_AND_RELIC,
            displayName = "Gold & Relic",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF1C1408L, // 1 deep bronze outline
                0xFF523818L, // 2 chest wood shadow
                0xFF7D5324L, // 3 chest oak
                0xFFA87128L, // 4 antique gold shadow
                0xFFD49B35L, // 5 rich gold mid
                0xFFF0C15AL, // 6 gleaming gold rim
                0xFFFFF3C8L, // 7 specular spark
                0xFFC89EFFL, // 8 relic core violet
                0xFF475166L  // 9 iron clasp
            )
        ),
        PixelPalette(
            id = SLATE_SILHOUETTE,
            displayName = "Slate Silhouette",
            colorsArgb = listOf(
                0x00000000L, // 0 transparent
                0xFF080A0EL, // 1 abyss outline
                0xFF181D27L, // 2 silhouette fill
                0xFF2A3242L, // 3 cool slate mid
                0xFF4A566EL, // 4 rim light
                0xFF8C9BB8L, // 5 pale eye / edge
                0xFFFF8282L, // 6 danger eye / mark
                0xFFFF8A5CL, // 7 ember rim
                0xFFD8DEEAL  // 8 bone / sigil highlight
            )
        )
    )

    private val paletteMap: Map<String, PixelPalette> = allPalettes.associateBy { it.id }

    fun byId(id: String): PixelPalette? = paletteMap[id]
}
