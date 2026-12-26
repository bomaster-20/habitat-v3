package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.DungeonNodeType as LegacyDungeonNodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DungeonZoomMapSpecTest {

    @Test
    fun modeToggleAndReducedMotionTimingWorkCleanly() {
        assertEquals(DungeonDisplayMode.FLOOR_MAP_OVERVIEW, DungeonZoomMapSpec.toggleMode(DungeonDisplayMode.ROOM_VIEW))
        assertEquals(DungeonDisplayMode.ROOM_VIEW, DungeonZoomMapSpec.toggleMode(DungeonDisplayMode.FLOOR_MAP_OVERVIEW))
        assertEquals(0L, DungeonZoomMapSpec.effectiveTransitionMs(reducedMotion = true))
        assertTrue(DungeonZoomMapSpec.effectiveTransitionMs(reducedMotion = false) in 1L..320L)
    }

    @Test
    fun clampTransformEnforcesZoomAndPanBounds() {
        val clampedHigh = DungeonZoomMapSpec.clampTransform(
            zoom = 9.9f,
            panX = 5000f,
            panY = -5000f,
            viewportWidthPx = 400f,
            viewportHeightPx = 300f
        )
        assertEquals(DungeonZoomMapSpec.MAX_MAP_ZOOM, clampedHigh.zoom, 0.0001f)
        assertTrue(clampedHigh.panX < 5000f && clampedHigh.panX > 0f)
        assertTrue(clampedHigh.panY > -5000f && clampedHigh.panY < 0f)

        val clampedLow = DungeonZoomMapSpec.clampTransform(
            zoom = 0.1f,
            panX = 0f,
            panY = 0f,
            viewportWidthPx = 400f,
            viewportHeightPx = 300f
        )
        assertEquals(DungeonZoomMapSpec.MIN_MAP_ZOOM, clampedLow.zoom, 0.0001f)
    }

    @Test
    fun fogOfWarStrictlyMasksDeepUnrevealedLayers() {
        val visited = setOf("n0", "n1")
        val reachable = setOf("n2")
        assertEquals(
            DungeonNodeVisibility.CURRENT,
            DungeonZoomMapSpec.resolveNodeVisibility("n1", 1, "n1", 1, visited, reachable)
        )
        assertEquals(
            DungeonNodeVisibility.VISITED,
            DungeonZoomMapSpec.resolveNodeVisibility("n0", 0, "n1", 1, visited, reachable)
        )
        assertEquals(
            DungeonNodeVisibility.REACHABLE,
            DungeonZoomMapSpec.resolveNodeVisibility("n2", 2, "n1", 1, visited, reachable)
        )
        assertEquals(
            DungeonNodeVisibility.LOCKED_VISIBLE,
            DungeonZoomMapSpec.resolveNodeVisibility("n3", 2, "n1", 1, visited, reachable)
        )
        assertEquals(
            DungeonNodeVisibility.FOG_SHROUDED,
            DungeonZoomMapSpec.resolveNodeVisibility("n_boss", 4, "n1", 1, visited, reachable)
        )
    }

    @Test
    fun findDungeonNodeAtHonorsMinimumHitRadiusAndPicksNearest() {
        val nodes = listOf(
            PositionedDungeonNode("a", 100f, 100f),
            PositionedDungeonNode("b", 140f, 100f)
        )
        assertEquals("a", DungeonZoomMapSpec.findDungeonNodeAt(110f, 100f, nodes, minHitRadiusPx = 24f)?.nodeId)
        assertEquals("b", DungeonZoomMapSpec.findDungeonNodeAt(138f, 102f, nodes, minHitRadiusPx = 24f)?.nodeId)
        assertNull(DungeonZoomMapSpec.findDungeonNodeAt(220f, 220f, nodes, minHitRadiusPx = 24f))
    }

    @Test
    fun allSevenLegacyNodeTypesBridgeToValidAtlasSprites() {
        for (legacy in LegacyDungeonNodeType.entries) {
            val canonical = DungeonZoomMapSpec.toCanonicalNodeType(legacy)
            val spriteId = HabitatPixelSpriteAtlas.spriteIdForNodeType(canonical)
            assertNotNull("Missing atlas sprite for $legacy -> $canonical ($spriteId)", HabitatPixelSpriteAtlas.spriteById(spriteId))
        }
    }
}
