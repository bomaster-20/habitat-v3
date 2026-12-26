package com.habitat.companion.v3.feature.rpg.pixel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.habitat.companion.v3.core.design.theme.TorchstoneCavernPalette
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.ui.rpg.pixel.HabitatPixelSpriteAtlas
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelDungeonRoomLayout
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelScaleMath
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelSpriteCodec
import com.habitat.companion.v3.core.ui.rpg.pixel.RoomDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val BASE_TILE_PX = 16
private const val ANIMATION_TICK_MS = 180L

private data class PreparedTorchGlow(
    val center: Offset,
    val radius: Float,
    val brush: Brush
)

private data class PreparedEntityFrames(
    val id: String,
    val x: Int,
    val y: Int,
    val isHero: Boolean,
    val frameDurationMs: Long,
    val frames: List<ImageBitmap>
)

private data class PreparedTileDraw(
    val x: Int,
    val y: Int,
    val rotationDegrees: Float,
    val bitmap: ImageBitmap
)

/**
 * Nearest-neighbor (`FilterQuality.None`) pixel-art dungeon room renderer for Wave 12G.
 *
 * Strictly reuses Wave 12F's [PixelSpriteCache.shared] and integer scaling via [PixelScaleMath].
 * Zero allocations occur inside `Canvas` `onDraw`: all tile bitmaps, animated entity frames,
 * and torch-glow radial brushes are prepared outside `onDraw`.
 * Honors [rememberEffectiveReducedMotion] by freezing animated props/enemies/hero on frame `0`.
 */
@Composable
fun PixelDungeonRoomCanvas(
    layout: PixelDungeonRoomLayout,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    curboxFocusActive: Boolean = false,
    onDoorTapped: ((RoomDirection) -> Unit)? = null,
    cache: PixelSpriteCache = PixelSpriteCache.shared
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val cavern = TorchstoneCavernPalette
    val backdropColor = cavern.background
    val torchColor = cavern.accentPrimary
    val focusHaloColor = cavern.verdant

    val preparedTiles = remember(layout, cache) {
        layout.tiles.mapNotNull { cell ->
            val bmp = cache.getOrRasterize(
                spriteId = cell.spriteId,
                frameIndex = 0,
                paletteId = cell.paletteId,
                flipX = cell.flipX
            ) ?: return@mapNotNull null
            PreparedTileDraw(
                x = cell.x,
                y = cell.y,
                rotationDegrees = (cell.rotationQuarterTurns and 3) * 90f,
                bitmap = bmp
            )
        }
    }

    val preparedEntities = remember(layout, cache) {
        (layout.propsAndEntities + layout.heroPlacement).mapNotNull { entity ->
            val spec = HabitatPixelSpriteAtlas.spriteById(entity.spriteId) ?: return@mapNotNull null
            val bitmaps = spec.frames.indices.mapNotNull { idx ->
                cache.getOrRasterize(
                    spriteId = entity.spriteId,
                    frameIndex = idx,
                    paletteId = entity.paletteId,
                    flipX = entity.flipX
                )
            }
            if (bitmaps.isEmpty()) return@mapNotNull null
            PreparedEntityFrames(
                id = entity.id,
                x = entity.x,
                y = entity.y,
                isHero = entity.isHero,
                frameDurationMs = spec.frameDurationMs,
                frames = bitmaps
            )
        }
    }

    val hasAnimated = remember(preparedEntities) {
        preparedEntities.any { it.frames.size > 1 && it.frameDurationMs > 0L }
    }

    var elapsedMs by remember(layout.seed, reducedMotion, playing) { mutableLongStateOf(0L) }
    val shouldAnimate = playing && !reducedMotion && (hasAnimated || curboxFocusActive)

    LaunchedEffect(layout.seed, shouldAnimate) {
        if (!shouldAnimate) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        var tick = 0L
        while (isActive) {
            elapsedMs = tick
            delay(ANIMATION_TICK_MS)
            tick += ANIMATION_TICK_MS
        }
    }

    var canvasW by remember { mutableIntStateOf(0) }
    var canvasH by remember { mutableIntStateOf(0) }

    val gridGeometry = remember(canvasW, canvasH, layout.cols, layout.rows) {
        val availW = canvasW.coerceAtLeast(1)
        val availH = canvasH.coerceAtLeast(1)
        val scaleX = PixelScaleMath.computeIntegerScale(availW, layout.cols * BASE_TILE_PX)
        val scaleY = PixelScaleMath.computeIntegerScale(availH, layout.rows * BASE_TILE_PX)
        val scale = minOf(scaleX, scaleY).coerceIn(1, 8)
        val tilePx = BASE_TILE_PX * scale
        val boardW = tilePx * layout.cols
        val boardH = tilePx * layout.rows
        val originX = (availW - boardW) / 2
        val originY = (availH - boardH) / 2
        RoomGridGeometry(
            scale = scale,
            tilePx = tilePx,
            boardW = boardW,
            boardH = boardH,
            originX = originX,
            originY = originY
        )
    }

    val torchGlows = remember(layout.torchCoords, gridGeometry, torchColor) {
        val radius = gridGeometry.tilePx * 2.25f
        layout.torchCoords.map { (tx, ty) ->
            val cx = gridGeometry.originX + tx * gridGeometry.tilePx + gridGeometry.tilePx / 2f
            val cy = gridGeometry.originY + ty * gridGeometry.tilePx + gridGeometry.tilePx / 2f
            PreparedTorchGlow(
                center = Offset(cx, cy),
                radius = radius,
                brush = Brush.radialGradient(
                    colors = listOf(
                        torchColor.copy(alpha = 0.24f),
                        torchColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radius.coerceAtLeast(1f)
                )
            )
        }
    }

    val srcSize = remember { IntSize(BASE_TILE_PX, BASE_TILE_PX) }
    val shadowColor = remember { Color.Black.copy(alpha = 0.28f) }
    val borderTrimColor = remember(cavern) { cavern.border.copy(alpha = 0.55f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropColor)
            .onSizeChanged { size ->
                canvasW = size.width
                canvasH = size.height
            }
            .semantics { contentDescription = layout.accessibilitySummary }
            .testTag("pixel_dungeon_room_canvas")
            .then(
                if (onDoorTapped != null) {
                    Modifier.pointerInput(layout, gridGeometry, onDoorTapped) {
                        detectTapGestures { tap ->
                            val hitDir = resolveTappedDoor(tap, layout, gridGeometry)
                            if (hitDir != null) {
                                onDoorTapped(hitDir)
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val tilePx = gridGeometry.tilePx
            val ox = gridGeometry.originX
            val oy = gridGeometry.originY
            val dstSize = IntSize(tilePx, tilePx)
            val halfTile = tilePx / 2f

            // Subtle outer pixel-crisp recessed frame backing
            drawRect(
                color = borderTrimColor,
                topLeft = Offset((ox - 2).toFloat(), (oy - 2).toFloat()),
                size = Size((gridGeometry.boardW + 4).toFloat(), (gridGeometry.boardH + 4).toFloat())
            )

            // 1. Tile layer (stone-brick perimeter, wall face, floor variations, open/closed doors)
            for (i in preparedTiles.indices) {
                val tile = preparedTiles[i]
                val dx = ox + tile.x * tilePx
                val dy = oy + tile.y * tilePx
                val dstOffset = IntOffset(dx, dy)
                if (tile.rotationDegrees == 0f) {
                    drawImage(
                        image = tile.bitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = srcSize,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        filterQuality = FilterQuality.None
                    )
                } else {
                    withTransform({
                        rotate(
                            degrees = tile.rotationDegrees,
                            pivot = Offset(dx + halfTile, dy + halfTile)
                        )
                    }) {
                        drawImage(
                            image = tile.bitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = srcSize,
                            dstOffset = dstOffset,
                            dstSize = dstSize,
                            filterQuality = FilterQuality.None
                        )
                    }
                }
            }

            // 2. Warm torchlight ambient pools (precomputed brushes; calm pulse paused under reduced motion)
            val flickerAlpha = if (reducedMotion || !playing) {
                0.85f
            } else {
                val phase = ((elapsedMs / ANIMATION_TICK_MS) % 4L).toInt()
                when (phase) {
                    0 -> 0.88f
                    1 -> 1.00f
                    2 -> 0.80f
                    else -> 0.94f
                }
            }
            for (i in torchGlows.indices) {
                val glow = torchGlows[i]
                drawCircle(
                    brush = glow.brush,
                    radius = glow.radius,
                    center = glow.center,
                    alpha = flickerAlpha
                )
            }

            // 3. Props, enemies, and hero explorer (pixel-crisp shadows + nearest-neighbor frames)
            val shadowH = (gridGeometry.scale * 2).coerceAtLeast(2).toFloat()
            val shadowW = (tilePx * 0.625f)
            val shadowPadX = (tilePx - shadowW) / 2f
            val shadowYOffset = tilePx - shadowH - gridGeometry.scale.toFloat()

            for (i in preparedEntities.indices) {
                val entity = preparedEntities[i]
                val dx = ox + entity.x * tilePx
                val dy = oy + entity.y * tilePx

                if (entity.isHero && curboxFocusActive) {
                    val pulseScale = if (reducedMotion || !playing) 0 else ((elapsedMs / ANIMATION_TICK_MS) % 3L).toInt()
                    val pad = (gridGeometry.scale + pulseScale).toFloat()
                    drawRect(
                        color = focusHaloColor.copy(alpha = 0.45f),
                        topLeft = Offset(dx - pad, dy - pad),
                        size = Size(tilePx + pad * 2f, tilePx + pad * 2f)
                    )
                }

                // Crisp pixel contact shadow
                drawRect(
                    color = shadowColor,
                    topLeft = Offset(dx + shadowPadX, dy + shadowYOffset),
                    size = Size(shadowW, shadowH)
                )

                val frameIdx = PixelSpriteCodec.resolveFrameIndex(
                    frameCount = entity.frames.size,
                    frameDurationMs = entity.frameDurationMs,
                    elapsedMs = elapsedMs,
                    reducedMotion = reducedMotion || !playing
                )
                val frameBmp = entity.frames[frameIdx]
                drawImage(
                    image = frameBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = srcSize,
                    dstOffset = IntOffset(dx, dy),
                    dstSize = dstSize,
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}

private data class RoomGridGeometry(
    val scale: Int,
    val tilePx: Int,
    val boardW: Int,
    val boardH: Int,
    val originX: Int,
    val originY: Int
)

private fun resolveTappedDoor(
    tap: Offset,
    layout: PixelDungeonRoomLayout,
    geom: RoomGridGeometry
): RoomDirection? {
    if (geom.tilePx <= 0 || layout.connectedDirections.isEmpty()) return null
    val midX = layout.cols / 2
    val midY = layout.rows / 2
    val hitHalf = (geom.tilePx * 1.15f)
    for (dir in layout.connectedDirections) {
        val (dx, dy) = when (dir) {
            RoomDirection.NORTH -> midX to 0
            RoomDirection.SOUTH -> midX to (layout.rows - 1)
            RoomDirection.WEST -> 0 to midY
            RoomDirection.EAST -> (layout.cols - 1) to midY
        }
        val cx = geom.originX + dx * geom.tilePx + geom.tilePx / 2f
        val cy = geom.originY + dy * geom.tilePx + geom.tilePx / 2f
        if (kotlin.math.abs(tap.x - cx) <= hitHalf && kotlin.math.abs(tap.y - cy) <= hitHalf) {
            return dir
        }
    }
    return null
}
