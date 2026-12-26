package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import kotlin.random.Random

/**
 * Pure-Kotlin Wave 12G deterministic dungeon room layout generator built strictly on top of
 * Wave 12F's [HabitatPixelSpriteAtlas] and [DungeonWallAutotile].
 *
 * Guarantees:
 * - Zero Android SDK imports, zero non-deterministic generators, zero clock reads.
 * - Cross-runtime stable FNV-1a 64-bit room seeding.
 * - Complete stone-brick perimeter frame with zero prop/entity overlap on walls or doors.
 */
enum class RoomDirection {
    NORTH,
    EAST,
    SOUTH,
    WEST
}

enum class HeroFacing {
    DOWN,
    UP,
    RIGHT,
    LEFT
}

data class RoomTileCell(
    val x: Int,
    val y: Int,
    val spriteId: String,
    val paletteId: String? = null,
    val flipX: Boolean = false,
    val rotationQuarterTurns: Int = 0,
    val isPerimeter: Boolean = false,
    val isDoor: Boolean = false,
    val isWalkable: Boolean = false
)

data class RoomEntityPlacement(
    val id: String,
    val x: Int,
    val y: Int,
    val spriteId: String,
    val paletteId: String? = null,
    val flipX: Boolean = false,
    val label: String,
    val isAnimated: Boolean = false,
    val isHero: Boolean = false
)

data class PixelDungeonRoomLayout(
    val seed: Long,
    val nodeId: String,
    val nodeType: DungeonNodeType,
    val cols: Int,
    val rows: Int,
    val isCleared: Boolean,
    val connectedDirections: Set<RoomDirection>,
    val tiles: List<RoomTileCell>,
    val propsAndEntities: List<RoomEntityPlacement>,
    val heroPlacement: RoomEntityPlacement,
    val torchCoords: List<Pair<Int, Int>>,
    val accessibilitySummary: String
) {
    fun tileAt(x: Int, y: Int): RoomTileCell? =
        if (x in 0 until cols && y in 0 until rows) tiles[y * cols + x] else null
}

object PixelDungeonRoomLayoutGenerator {

    const val DEFAULT_ROOM_COLS: Int = 11
    const val DEFAULT_ROOM_ROWS: Int = 9

    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L
    private const val FNV_PRIME: Long = 1099511628211L

    /**
     * Cross-runtime deterministic FNV-1a 64-bit hash.
     */
    fun fnv1a64(input: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (i in input.indices) {
            hash = hash xor input[i].code.toLong()
            hash *= FNV_PRIME
        }
        return hash
    }

    fun generateRoom(
        runSeed: Long,
        nodeId: String,
        nodeType: DungeonNodeType,
        connectedDirections: Set<RoomDirection>,
        isCleared: Boolean,
        hasLoot: Boolean = nodeType == DungeonNodeType.TREASURE_CHEST && !isCleared,
        hasEnemy: Boolean = (nodeType == DungeonNodeType.COMBAT || nodeType == DungeonNodeType.CRITTER || nodeType == DungeonNodeType.ACT_BOSS_GATE) && !isCleared,
        heroFacing: HeroFacing = HeroFacing.UP,
        cols: Int = DEFAULT_ROOM_COLS,
        rows: Int = DEFAULT_ROOM_ROWS,
        doorsUnlocked: Boolean = isCleared || connectedDirections.isNotEmpty()
    ): PixelDungeonRoomLayout {
        val safeCols = cols.coerceIn(7, 17).let { if (it % 2 == 0) it + 1 else it }
        val safeRows = rows.coerceIn(7, 13).let { if (it % 2 == 0) it + 1 else it }
        val roomSeed = fnv1a64("habitat_room_v1|$runSeed|$nodeId|${nodeType.name}|${if (isCleared) "C" else "A"}")
        val rng = Random(roomSeed)

        val midX = safeCols / 2
        val midY = safeRows / 2

        val tiles = ArrayList<RoomTileCell>(safeCols * safeRows)
        for (y in 0 until safeRows) {
            for (x in 0 until safeCols) {
                val frameMask = DungeonWallAutotile.computeBrickFrameBitmask(x, y, safeCols, safeRows)
                if (frameMask >= 0) {
                    val isNorthDoor = y == 0 && x == midX && RoomDirection.NORTH in connectedDirections
                    val isSouthDoor = y == safeRows - 1 && x == midX && RoomDirection.SOUTH in connectedDirections
                    val isWestDoor = x == 0 && y == midY && RoomDirection.WEST in connectedDirections
                    val isEastDoor = x == safeCols - 1 && y == midY && RoomDirection.EAST in connectedDirections
                    val isDoor = isNorthDoor || isSouthDoor || isWestDoor || isEastDoor
                    if (isDoor) {
                        val doorSprite = if (doorsUnlocked) "TILE_DOOR_OPEN" else "TILE_DOOR_CLOSED"
                        tiles += RoomTileCell(
                            x = x,
                            y = y,
                            spriteId = doorSprite,
                            isPerimeter = true,
                            isDoor = true,
                            isWalkable = doorsUnlocked
                        )
                    } else {
                        val placement = DungeonWallAutotile.resolvePlacement(frameMask)
                        tiles += RoomTileCell(
                            x = x,
                            y = y,
                            spriteId = placement.variantSpriteId,
                            flipX = placement.flipX,
                            rotationQuarterTurns = placement.rotationQuarterTurns,
                            isPerimeter = true,
                            isDoor = false,
                            isWalkable = false
                        )
                    }
                } else if (y == 1) {
                    tiles += RoomTileCell(
                        x = x,
                        y = y,
                        spriteId = "TILE_WALL_FACE",
                        isPerimeter = false,
                        isDoor = false,
                        isWalkable = false
                    )
                } else {
                    val roll = rng.nextInt(100)
                    val floorSprite = when {
                        roll < 16 -> "TILE_FLOOR_CRACKED"
                        roll < 28 -> "TILE_FLOOR_MOSS"
                        else -> "TILE_FLOOR_PLAIN"
                    }
                    tiles += RoomTileCell(
                        x = x,
                        y = y,
                        spriteId = floorSprite,
                        isPerimeter = false,
                        isDoor = false,
                        isWalkable = true
                    )
                }
            }
        }

        val props = mutableListOf<RoomEntityPlacement>()
        val occupied = mutableSetOf<Pair<Int, Int>>()
        val torchCoords = mutableListOf<Pair<Int, Int>>()

        fun addProp(
            id: String,
            x: Int,
            y: Int,
            spriteId: String,
            paletteId: String? = null,
            flipX: Boolean = false,
            label: String,
            isAnimated: Boolean = false
        ) {
            val coord = x to y
            if (x in 1 until safeCols - 1 && y in 2 until safeRows - 1 && coord !in occupied) {
                props += RoomEntityPlacement(id, x, y, spriteId, paletteId, flipX, label, isAnimated, isHero = false)
                occupied += coord
            }
        }

        // Flanking animated torches along upper walkable row
        val leftTorchX = 2
        val rightTorchX = safeCols - 3
        addProp("torch_left", leftTorchX, 2, "PROP_TORCH", label = "Lit wall torch", isAnimated = true)
        torchCoords += leftTorchX to 2
        if (rightTorchX != leftTorchX) {
            addProp("torch_right", rightTorchX, 2, "PROP_TORCH", label = "Lit wall torch", isAnimated = true)
            torchCoords += rightTorchX to 2
        }

        val centerFloorY = (midY).coerceIn(3, safeRows - 3)
        when (nodeType) {
            DungeonNodeType.START -> {
                addProp("stairs_entry", midX, 3, "TILE_STAIRS_DOWN", label = "Entrance stairs")
                addProp("lantern_entry", (midX + 2).coerceAtMost(safeCols - 2), 3, "PROP_LANTERN", label = "Wayfinder lantern")
            }
            DungeonNodeType.COMBAT -> {
                if (hasEnemy && !isCleared) {
                    addProp("enemy_striker", midX, centerFloorY, "TOKEN_ENEMY_STRIKER", label = "Dungeon striker", isAnimated = true)
                }
            }
            DungeonNodeType.CRITTER -> {
                if (hasEnemy && !isCleared) {
                    addProp("enemy_caster", midX, centerFloorY, "TOKEN_ENEMY_CASTER", label = "Arcane wisp", isAnimated = true)
                }
            }
            DungeonNodeType.TREASURE_CHEST -> {
                val chestSprite = if (hasLoot && !isCleared) "PROP_CHEST_CLOSED" else "PROP_CHEST_OPEN"
                val chestLabel = if (hasLoot && !isCleared) "Sealed treasure chest" else "Opened treasure chest"
                addProp("room_chest", midX, centerFloorY, chestSprite, label = chestLabel)
            }
            DungeonNodeType.SHRINE_REST -> {
                addProp("room_shrine", midX, centerFloorY, "PROP_SHRINE", label = "Rest shrine", isAnimated = true)
            }
            DungeonNodeType.SHOP -> {
                addProp("shop_counter", midX, centerFloorY, "PROP_SHOP_COUNTER", label = "Merchant counter")
                addProp("shop_lantern", (midX - 2).coerceAtLeast(1), centerFloorY, "PROP_LANTERN", label = "Shop lantern")
            }
            DungeonNodeType.TRAP_HAZARD -> {
                val trapSprite = if (isCleared) "PROP_TRAP_IDLE" else "PROP_TRAP_ARMED"
                val trapLabel = if (isCleared) "Disarmed trap plate" else "Armed spike trap"
                addProp("room_trap", midX, centerFloorY, trapSprite, label = trapLabel)
            }
            DungeonNodeType.ACT_BOSS_GATE -> {
                if (hasEnemy && !isCleared) {
                    addProp(
                        "boss_sigil",
                        midX,
                        centerFloorY,
                        "TOKEN_BOSS_SIGIL",
                        paletteId = HabitatPixelPalettes.TORCH_EMBER,
                        label = "Boss gate guardian",
                        isAnimated = true
                    )
                } else {
                    addProp("boss_stairs", midX, centerFloorY, "TILE_STAIRS_DOWN", label = "Cleared floor stairs")
                }
            }
        }

        // Hero stands cleanly on a free walkable southern tile
        val heroY = (safeRows - 2).coerceIn(3, safeRows - 2)
        val heroX = if ((midX to heroY) !in occupied) midX else (midX - 1).coerceAtLeast(1)
        val (heroSpriteId, heroFlipX) = when (heroFacing) {
            HeroFacing.DOWN -> "HERO_DOWN" to false
            HeroFacing.UP -> "HERO_UP" to false
            HeroFacing.RIGHT -> "HERO_RIGHT" to false
            HeroFacing.LEFT -> "HERO_RIGHT" to true
        }
        val heroPlacement = RoomEntityPlacement(
            id = "hero_explorer",
            x = heroX,
            y = heroY,
            spriteId = heroSpriteId,
            flipX = heroFlipX,
            label = "Explorer",
            isAnimated = true,
            isHero = true
        )

        val exitsText = if (connectedDirections.isEmpty()) {
            "no open exits"
        } else {
            connectedDirections.sortedBy { it.ordinal }.joinToString(", ") { it.name.lowercase() }
        }
        val stateWord = if (isCleared) "cleared" else "active"
        val readableType = nodeType.name.lowercase().replace('_', ' ')
        val summary = "Dungeon room: $readableType ($stateWord). Exits: $exitsText."

        return PixelDungeonRoomLayout(
            seed = roomSeed,
            nodeId = nodeId,
            nodeType = nodeType,
            cols = safeCols,
            rows = safeRows,
            isCleared = isCleared,
            connectedDirections = connectedDirections,
            tiles = tiles,
            propsAndEntities = props,
            heroPlacement = heroPlacement,
            torchCoords = torchCoords,
            accessibilitySummary = summary
        )
    }

    /**
     * Pure validator ensuring intact perimeter frame, zero overlaps on walls/doors,
     * unique coordinates for props/entities/hero, and valid sprite/palette atlas references.
     */
    fun validateRoomLayout(layout: PixelDungeonRoomLayout): List<String> {
        val errors = mutableListOf<String>()
        if (layout.cols < 7 || layout.rows < 7) {
            errors += "Room dimensions too small: ${layout.cols}x${layout.rows}."
        }
        if (layout.tiles.size != layout.cols * layout.rows) {
            errors += "Tile count ${layout.tiles.size} does not match ${layout.cols}x${layout.rows}."
            return errors
        }

        for (tile in layout.tiles) {
            if (HabitatPixelSpriteAtlas.spriteById(tile.spriteId) == null) {
                errors += "Tile (${tile.x},${tile.y}) references missing sprite '${tile.spriteId}'."
            }
            val isEdge = tile.x == 0 || tile.x == layout.cols - 1 || tile.y == 0 || tile.y == layout.rows - 1
            if (isEdge && !tile.isPerimeter) {
                errors += "Edge tile (${tile.x},${tile.y}) must be flagged as perimeter."
            }
        }

        val usedCoords = mutableSetOf<Pair<Int, Int>>()
        val allPlacements = layout.propsAndEntities + layout.heroPlacement
        for (entity in allPlacements) {
            if (HabitatPixelSpriteAtlas.spriteById(entity.spriteId) == null) {
                errors += "Entity '${entity.id}' references missing sprite '${entity.spriteId}'."
            }
            if (entity.paletteId != null && HabitatPixelSpriteAtlas.paletteById(entity.paletteId) == null) {
                errors += "Entity '${entity.id}' references missing palette '${entity.paletteId}'."
            }
            val tile = layout.tileAt(entity.x, entity.y)
            if (tile == null) {
                errors += "Entity '${entity.id}' at (${entity.x},${entity.y}) is out of bounds."
            } else if (tile.isPerimeter || tile.isDoor || !tile.isWalkable) {
                errors += "Entity '${entity.id}' at (${entity.x},${entity.y}) overlaps non-walkable tile '${tile.spriteId}'."
            }
            val coord = entity.x to entity.y
            if (!usedCoords.add(coord)) {
                errors += "Multiple entities overlap at tile (${entity.x},${entity.y})."
            }
        }
        return errors
    }
}
