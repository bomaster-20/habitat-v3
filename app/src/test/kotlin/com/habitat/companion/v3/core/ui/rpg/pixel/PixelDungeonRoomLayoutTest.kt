package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelDungeonRoomLayoutTest {

    @Test
    fun fnv1a64AndRoomGenerationAreStrictlyDeterministic() {
        val hashA = PixelDungeonRoomLayoutGenerator.fnv1a64("habitat_room_test_seed")
        val hashB = PixelDungeonRoomLayoutGenerator.fnv1a64("habitat_room_test_seed")
        val hashC = PixelDungeonRoomLayoutGenerator.fnv1a64("habitat_room_test_seed_2")
        assertEquals(hashA, hashB)
        assertNotEquals(hashA, hashC)

        val room1 = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 42L,
            nodeId = "layer_1_slot_0",
            nodeType = DungeonNodeType.COMBAT,
            connectedDirections = setOf(RoomDirection.WEST, RoomDirection.EAST),
            isCleared = false
        )
        val room2 = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 42L,
            nodeId = "layer_1_slot_0",
            nodeType = DungeonNodeType.COMBAT,
            connectedDirections = setOf(RoomDirection.WEST, RoomDirection.EAST),
            isCleared = false
        )
        assertEquals(room1, room2)
    }

    @Test
    fun allEightCanonicalNodeTypesPassValidatorWithIntactPerimeter() {
        for (nodeType in DungeonNodeType.entries) {
            val active = PixelDungeonRoomLayoutGenerator.generateRoom(
                runSeed = 1001L,
                nodeId = "node_${nodeType.name}",
                nodeType = nodeType,
                connectedDirections = setOf(RoomDirection.NORTH, RoomDirection.EAST, RoomDirection.SOUTH, RoomDirection.WEST),
                isCleared = false
            )
            assertEquals(
                "Active room failed for $nodeType: ${PixelDungeonRoomLayoutGenerator.validateRoomLayout(active)}",
                emptyList<String>(),
                PixelDungeonRoomLayoutGenerator.validateRoomLayout(active)
            )
            assertTrue("Missing torch glow coordinates", active.torchCoords.isNotEmpty())
            assertTrue("Accessibility summary blank", active.accessibilitySummary.isNotBlank())

            val cleared = PixelDungeonRoomLayoutGenerator.generateRoom(
                runSeed = 1001L,
                nodeId = "node_${nodeType.name}",
                nodeType = nodeType,
                connectedDirections = setOf(RoomDirection.WEST, RoomDirection.EAST),
                isCleared = true
            )
            assertEquals(
                "Cleared room failed for $nodeType: ${PixelDungeonRoomLayoutGenerator.validateRoomLayout(cleared)}",
                emptyList<String>(),
                PixelDungeonRoomLayoutGenerator.validateRoomLayout(cleared)
            )
        }
    }

    @Test
    fun clearedVsActiveSwapsChestTrapEnemyAndDoorSprites() {
        val chestActive = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "c1",
            nodeType = DungeonNodeType.TREASURE_CHEST,
            connectedDirections = setOf(RoomDirection.EAST),
            isCleared = false,
            hasLoot = true,
            doorsUnlocked = false
        )
        val chestOpened = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "c1",
            nodeType = DungeonNodeType.TREASURE_CHEST,
            connectedDirections = setOf(RoomDirection.EAST),
            isCleared = true,
            hasLoot = false,
            doorsUnlocked = true
        )
        assertTrue(chestActive.propsAndEntities.any { it.spriteId == "PROP_CHEST_CLOSED" })
        assertTrue(chestOpened.propsAndEntities.any { it.spriteId == "PROP_CHEST_OPEN" })
        assertEquals("TILE_DOOR_CLOSED", chestActive.tileAt(chestActive.cols - 1, chestActive.rows / 2)?.spriteId)
        assertEquals("TILE_DOOR_OPEN", chestOpened.tileAt(chestOpened.cols - 1, chestOpened.rows / 2)?.spriteId)

        val trapActive = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "t1",
            nodeType = DungeonNodeType.TRAP_HAZARD,
            connectedDirections = setOf(RoomDirection.WEST),
            isCleared = false
        )
        val trapCleared = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "t1",
            nodeType = DungeonNodeType.TRAP_HAZARD,
            connectedDirections = setOf(RoomDirection.WEST),
            isCleared = true
        )
        assertTrue(trapActive.propsAndEntities.any { it.spriteId == "PROP_TRAP_ARMED" })
        assertTrue(trapCleared.propsAndEntities.any { it.spriteId == "PROP_TRAP_IDLE" })

        val combatActive = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "e1",
            nodeType = DungeonNodeType.COMBAT,
            connectedDirections = setOf(RoomDirection.WEST),
            isCleared = false,
            hasEnemy = true
        )
        val combatCleared = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 7L,
            nodeId = "e1",
            nodeType = DungeonNodeType.COMBAT,
            connectedDirections = setOf(RoomDirection.WEST),
            isCleared = true,
            hasEnemy = false
        )
        assertTrue(combatActive.propsAndEntities.any { it.spriteId == "TOKEN_ENEMY_STRIKER" })
        assertTrue(combatCleared.propsAndEntities.none { it.spriteId == "TOKEN_ENEMY_STRIKER" })
    }

    @Test
    fun heroLeftFacingMirrorsHeroRightSpriteAndEvenSizesNormalizeToOdd() {
        val room = PixelDungeonRoomLayoutGenerator.generateRoom(
            runSeed = 9L,
            nodeId = "h1",
            nodeType = DungeonNodeType.START,
            connectedDirections = setOf(RoomDirection.EAST),
            isCleared = false,
            heroFacing = HeroFacing.LEFT,
            cols = 10,
            rows = 8
        )
        assertEquals("HERO_RIGHT", room.heroPlacement.spriteId)
        assertTrue(room.heroPlacement.flipX)
        assertEquals(11, room.cols)
        assertEquals(9, room.rows)
        assertEquals(emptyList<String>(), PixelDungeonRoomLayoutGenerator.validateRoomLayout(room))
    }
}
