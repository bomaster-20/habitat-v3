package com.habitat.companion.v3.core.ui.rpg.pixel

/**
 * Pure-Kotlin Wave 12F 4bpp indexed pixel-art codec, integer scaling helpers,
 * frame-loop timing resolver, and 4-bit dungeon wall autotile mapper.
 *
 * Guarantees:
 * - Zero Android SDK imports, zero non-deterministic generators, zero clock reads.
 * - Restrained 4bpp palettes (`2..16` ARGB colors, index `0` strictly transparent).
 * - Integer-only scaling math so rendered pixels stay crisp without fractional distortion.
 */
enum class PixelSpriteCategory {
    HERO,
    TILE,
    ENTITY,
    ITEM,
    PROP,
    UI_FRAME
}

data class PixelPalette(
    val id: String,
    val displayName: String,
    val colorsArgb: List<Long>
) {
    init {
        require(id.isNotBlank()) { "Palette id must not be blank." }
        require(colorsArgb.size in MIN_COLORS..MAX_COLORS) {
            "Palette '$id' must have between $MIN_COLORS and $MAX_COLORS colors (got ${colorsArgb.size})."
        }
        require(colorsArgb[0] == TRANSPARENT_ARGB) {
            "Palette '$id' index 0 must be strictly transparent (0x00000000)."
        }
    }

    val size: Int get() = colorsArgb.size

    companion object {
        const val MIN_COLORS: Int = 2
        const val MAX_COLORS: Int = 16
        const val TRANSPARENT_ARGB: Long = 0x00000000L
    }
}

data class PixelSpriteFrame(
    val width: Int,
    val height: Int,
    val indices: IntArray
) {
    init {
        require(width in MIN_DIMENSION..MAX_DIMENSION) {
            "Frame width must be in $MIN_DIMENSION..$MAX_DIMENSION (got $width)."
        }
        require(height in MIN_DIMENSION..MAX_DIMENSION) {
            "Frame height must be in $MIN_DIMENSION..$MAX_DIMENSION (got $height)."
        }
        require(indices.size == width * height) {
            "Frame indices size (${indices.size}) must equal width*height (${width * height})."
        }
        for (i in indices.indices) {
            val idx = indices[i]
            require(idx in 0 until PixelPalette.MAX_COLORS) {
                "Pixel index $idx at offset $i outside 4bpp bounds 0..${PixelPalette.MAX_COLORS - 1}."
            }
        }
    }

    fun pixelAt(x: Int, y: Int): Int {
        require(x in 0 until width && y in 0 until height) {
            "Coordinates ($x, $y) outside frame bounds ${width}x${height}."
        }
        return indices[y * width + x]
    }

    fun hasVisiblePixel(): Boolean = indices.any { it != 0 }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PixelSpriteFrame) return false
        return width == other.width && height == other.height && indices.contentEquals(other.indices)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + indices.contentHashCode()
        return result
    }

    companion object {
        const val MIN_DIMENSION: Int = 8
        const val MAX_DIMENSION: Int = 32
    }
}

data class PixelSpriteSpec(
    val id: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val defaultPaletteId: String,
    val frames: List<PixelSpriteFrame>,
    val frameDurationMs: Long,
    val category: PixelSpriteCategory
) {
    init {
        require(id.isNotBlank()) { "Sprite id must not be blank." }
        require(defaultPaletteId.isNotBlank()) { "Sprite '$id' must reference a non-blank palette id." }
        require(frames.isNotEmpty()) { "Sprite '$id' must contain at least one frame." }
        require(frameDurationMs >= 0L) { "Sprite '$id' frameDurationMs must be non-negative." }
        for (i in frames.indices) {
            require(frames[i].width == width && frames[i].height == height) {
                "Sprite '$id' frame $i dimensions mismatch expected ${width}x${height}."
            }
        }
    }
}

object PixelSpriteCodec {

    /**
     * Decodes a compact ASCII hex-nibble grid (`'0'..'9'`, `'A'..'F'`, `'a'..'f'`,
     * and `'.'` as an alias for transparent index `0`) into an indexed [PixelSpriteFrame].
     */
    fun decodeIndexedGrid(rows: List<String>, paletteSize: Int): PixelSpriteFrame {
        require(paletteSize in PixelPalette.MIN_COLORS..PixelPalette.MAX_COLORS) {
            "paletteSize must be in ${PixelPalette.MIN_COLORS}..${PixelPalette.MAX_COLORS} (got $paletteSize)."
        }
        require(rows.isNotEmpty()) { "Grid rows must not be empty." }
        val height = rows.size
        val width = rows.first().length
        require(width > 0) { "Grid row width must be positive." }

        val indices = IntArray(width * height)
        for (y in 0 until height) {
            val row = rows[y]
            require(row.length == width) {
                "Ragged row at y=$y: expected width $width, got ${row.length}."
            }
            val rowOffset = y * width
            for (x in 0 until width) {
                val ch = row[x]
                val value = when (ch) {
                    '.', '0' -> 0
                    in '1'..'9' -> ch - '0'
                    in 'A'..'F' -> 10 + (ch - 'A')
                    in 'a'..'f' -> 10 + (ch - 'a')
                    else -> throw IllegalArgumentException("Invalid hex-nibble character '$ch' at ($x, $y).")
                }
                require(value in 0 until paletteSize) {
                    "Palette index $value ('$ch') at ($x, $y) exceeds palette size $paletteSize."
                }
                indices[rowOffset + x] = value
            }
        }
        return PixelSpriteFrame(width = width, height = height, indices = indices)
    }

    /**
     * Mirrors a frame horizontally without mutating the source array.
     * Applying twice returns an exact structural equal of the original frame.
     */
    fun flipHorizontal(frame: PixelSpriteFrame): PixelSpriteFrame {
        val w = frame.width
        val h = frame.height
        val mirrored = IntArray(w * h)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                mirrored[rowOffset + x] = frame.indices[rowOffset + (w - 1 - x)]
            }
        }
        return PixelSpriteFrame(width = w, height = h, indices = mirrored)
    }

    /**
     * Deterministically resolves the current frame index for an animated sprite loop.
     * Strictly freezes on frame `0` whenever [reducedMotion] is enabled.
     */
    fun resolveFrameIndex(
        frameCount: Int,
        frameDurationMs: Long,
        elapsedMs: Long,
        reducedMotion: Boolean
    ): Int {
        if (reducedMotion || frameCount <= 1 || frameDurationMs <= 0L) return 0
        val safeElapsed = elapsedMs.coerceAtLeast(0L)
        return ((safeElapsed / frameDurationMs) % frameCount.toLong()).toInt()
    }
}

data class ScaledPixelBounds(
    val scale: Int,
    val widthPx: Int,
    val heightPx: Int
)

object PixelScaleMath {

    /**
     * Returns the largest positive integer scale factor that fits [spritePx] inside [availablePx].
     * Always returns at least `1` so sprites never collapse to zero pixels.
     */
    fun computeIntegerScale(availablePx: Int, spritePx: Int): Int {
        if (availablePx <= 0 || spritePx <= 0) return 1
        return (availablePx / spritePx).coerceAtLeast(1)
    }

    /**
     * Computes exact integer-snapped output bounds fitting both axes cleanly.
     */
    fun computeScaledBoundsPx(
        availableWidthPx: Int,
        availableHeightPx: Int,
        spriteWidthPx: Int,
        spriteHeightPx: Int,
        maxScale: Int = 12
    ): ScaledPixelBounds {
        val safeMax = maxScale.coerceAtLeast(1)
        val scaleX = computeIntegerScale(availableWidthPx, spriteWidthPx)
        val scaleY = computeIntegerScale(availableHeightPx, spriteHeightPx)
        val scale = minOf(scaleX, scaleY).coerceIn(1, safeMax)
        return ScaledPixelBounds(
            scale = scale,
            widthPx = spriteWidthPx.coerceAtLeast(1) * scale,
            heightPx = spriteHeightPx.coerceAtLeast(1) * scale
        )
    }
}

data class AutotilePlacement(
    val variantSpriteId: String,
    val flipX: Boolean,
    val rotationQuarterTurns: Int
)

/**
 * Pure 4-bit cardinal wall autotiler ready for Wave 12G's dungeon room frame & map renderer.
 * Bit flags: `NORTH = 1`, `EAST = 2`, `SOUTH = 4`, `WEST = 8`.
 */
object DungeonWallAutotile {
    const val NORTH: Int = 1
    const val EAST: Int = 2
    const val SOUTH: Int = 4
    const val WEST: Int = 8
    const val ALL_MASK: Int = NORTH or EAST or SOUTH or WEST

    const val TILE_WALL_SOLID = "TILE_WALL_SOLID"
    const val TILE_WALL_FACE = "TILE_WALL_FACE"
    const val TILE_WALL_TOP_EDGE = "TILE_WALL_TOP_EDGE"
    const val TILE_WALL_CORNER = "TILE_WALL_CORNER"
    const val TILE_STONE_BRICK_FRAME = "TILE_STONE_BRICK_FRAME"

    /**
     * Builds the 4-bit neighbor mask from cardinal wall occupancy flags.
     */
    fun computeCardinalMask(
        hasNorth: Boolean,
        hasEast: Boolean,
        hasSouth: Boolean,
        hasWest: Boolean
    ): Int {
        var mask = 0
        if (hasNorth) mask = mask or NORTH
        if (hasEast) mask = mask or EAST
        if (hasSouth) mask = mask or SOUTH
        if (hasWest) mask = mask or WEST
        return mask
    }

    /**
     * Maps every 4-bit cardinal mask (`0..15`) deterministically to an existing atlas tile ID,
     * horizontal mirror flag, and quarter-turn rotation (`0..3`).
     */
    fun resolvePlacement(mask: Int): AutotilePlacement {
        val m = mask and ALL_MASK
        val hasN = (m and NORTH) != 0
        val hasE = (m and EAST) != 0
        val hasS = (m and SOUTH) != 0
        val hasW = (m and WEST) != 0
        return when {
            m == ALL_MASK -> AutotilePlacement(TILE_WALL_SOLID, flipX = false, rotationQuarterTurns = 0)
            !hasS && hasN && hasE && hasW -> AutotilePlacement(TILE_WALL_FACE, flipX = false, rotationQuarterTurns = 0)
            !hasN && hasS && hasE && hasW -> AutotilePlacement(TILE_WALL_TOP_EDGE, flipX = false, rotationQuarterTurns = 0)
            !hasW && hasN && hasE && hasS -> AutotilePlacement(TILE_WALL_TOP_EDGE, flipX = false, rotationQuarterTurns = 3)
            !hasE && hasN && hasS && hasW -> AutotilePlacement(TILE_WALL_TOP_EDGE, flipX = false, rotationQuarterTurns = 1)
            !hasN && !hasW && hasS && hasE -> AutotilePlacement(TILE_WALL_CORNER, flipX = false, rotationQuarterTurns = 0)
            !hasN && !hasE && hasS && hasW -> AutotilePlacement(TILE_WALL_CORNER, flipX = true, rotationQuarterTurns = 0)
            !hasS && !hasW && hasN && hasE -> AutotilePlacement(TILE_WALL_CORNER, flipX = false, rotationQuarterTurns = 3)
            !hasS && !hasE && hasN && hasW -> AutotilePlacement(TILE_WALL_CORNER, flipX = false, rotationQuarterTurns = 2)
            hasE && hasW && !hasN && !hasS -> AutotilePlacement(TILE_WALL_FACE, flipX = false, rotationQuarterTurns = 0)
            hasN && hasS && !hasE && !hasW -> AutotilePlacement(TILE_STONE_BRICK_FRAME, flipX = false, rotationQuarterTurns = 0)
            else -> AutotilePlacement(TILE_STONE_BRICK_FRAME, flipX = false, rotationQuarterTurns = 0)
        }
    }

    /**
     * Computes the outer border mask for a rectangular tile frame (`0 <= x < cols`, `0 <= y < rows`).
     * Interior cells return `-1` so callers draw floor/content instead of border brick.
     */
    fun computeBrickFrameBitmask(x: Int, y: Int, cols: Int, rows: Int): Int {
        if (cols <= 0 || rows <= 0) return -1
        val isTop = y == 0
        val isBottom = y == rows - 1
        val isLeft = x == 0
        val isRight = x == cols - 1
        if (!isTop && !isBottom && !isLeft && !isRight) return -1
        return computeCardinalMask(
            hasNorth = !isTop,
            hasEast = !isRight,
            hasSouth = !isBottom,
            hasWest = !isLeft
        )
    }
}
