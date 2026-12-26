package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.shop.RelicSlotCategory
import com.habitat.companion.v3.core.domain.rpg.shop.ShopItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatPixelSpriteAtlasTest {

    @Test
    fun atlasValidatesWithZeroErrors() {
        val errors = HabitatPixelSpriteAtlas.validateAtlas()
        assertTrue("Expected clean atlas, found errors: $errors", errors.isEmpty())
    }

    @Test
    fun allPalettesRespectFourBppBoundsAndTransparency() {
        assertEquals(9, HabitatPixelPalettes.allPalettes.size)
        val ids = HabitatPixelPalettes.allPalettes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        HabitatPixelPalettes.allPalettes.forEach { pal ->
            assertTrue(pal.size in 2..16)
            assertEquals(0x00000000L, pal.colorsArgb[0])
        }
    }

    @Test
    fun heroDirectionalWalkLoopsHaveMultipleDistinctFrames() {
        listOf("HERO_DOWN", "HERO_UP", "HERO_RIGHT").forEach { id ->
            val spec = HabitatPixelSpriteAtlas.spriteById(id)
            assertNotNull("Missing hero sprite $id", spec)
            assertTrue("$id must have >= 3 frames", spec!!.frames.size >= 3)
            assertNotEquals("$id idle and walk step A must differ", spec.frames[0], spec.frames[1])
            assertNotEquals("$id idle and walk step B must differ", spec.frames[0], spec.frames[2])
        }
    }

    @Test
    fun canonicalDomainEnumsMapToExistingAtlasEntries() {
        DungeonNodeType.entries.forEach { type ->
            assertNotNull(HabitatPixelSpriteAtlas.spriteById(HabitatPixelSpriteAtlas.spriteIdForNodeType(type)))
        }
        EnemyKind.entries.forEach { kind ->
            assertNotNull(HabitatPixelSpriteAtlas.spriteById(HabitatPixelSpriteAtlas.spriteIdForEnemyKind(kind)))
        }
        BossTier.entries.forEach { tier ->
            assertNotNull(HabitatPixelSpriteAtlas.spriteById(HabitatPixelSpriteAtlas.spriteIdForBossTier(tier)))
            assertNotNull(HabitatPixelSpriteAtlas.paletteById(HabitatPixelSpriteAtlas.paletteIdForBossTier(tier)))
        }
        ShopItemKind.entries.forEach { item ->
            assertNotNull(HabitatPixelSpriteAtlas.spriteById(HabitatPixelSpriteAtlas.spriteIdForShopItemKind(item)))
        }
        RelicSlotCategory.entries.forEach { category ->
            assertNotNull(HabitatPixelSpriteAtlas.spriteById(HabitatPixelSpriteAtlas.spriteIdForRelicCategory(category)))
        }
    }

    @Test
    fun dungeonWallAutotileCoversAll16CardinalMasksAndBrickFrame() {
        for (mask in 0..DungeonWallAutotile.ALL_MASK) {
            val placement = DungeonWallAutotile.resolvePlacement(mask)
            assertNotNull(
                "Autotile mask $mask resolved missing sprite ${placement.variantSpriteId}",
                HabitatPixelSpriteAtlas.spriteById(placement.variantSpriteId)
            )
            assertTrue(placement.rotationQuarterTurns in 0..3)
        }
        // Interior cell of 5x5 frame returns -1; corners/edges return valid cardinal masks
        assertEquals(-1, DungeonWallAutotile.computeBrickFrameBitmask(x = 2, y = 2, cols = 5, rows = 5))
        assertEquals(
            DungeonWallAutotile.EAST or DungeonWallAutotile.SOUTH,
            DungeonWallAutotile.computeBrickFrameBitmask(x = 0, y = 0, cols = 5, rows = 5)
        )
        assertEquals(
            DungeonWallAutotile.NORTH or DungeonWallAutotile.WEST,
            DungeonWallAutotile.computeBrickFrameBitmask(x = 4, y = 4, cols = 5, rows = 5)
        )
    }
}
