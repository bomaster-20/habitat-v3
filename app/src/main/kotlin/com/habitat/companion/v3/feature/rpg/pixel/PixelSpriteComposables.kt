package com.habitat.companion.v3.feature.rpg.pixel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.ui.rpg.pixel.HabitatPixelPalettes
import com.habitat.companion.v3.core.ui.rpg.pixel.HabitatPixelSpriteAtlas
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelScaleMath
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelSpriteCategory
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelSpriteCodec
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Nearest-neighbor (`FilterQuality.None`) pixel-sprite renderer with integer-snapped bounds.
 * Set [contentDescription] to an explicit label for semantic sprites, or `null` strictly
 * for purely decorative border bricks.
 */
@Composable
fun PixelSpriteImage(
    spriteId: String,
    modifier: Modifier = Modifier,
    paletteId: String? = null,
    frameIndex: Int = 0,
    flipX: Boolean = false,
    integerScale: Int? = null,
    displaySize: Dp = 48.dp,
    contentDescription: String? = null,
    cache: PixelSpriteCache = PixelSpriteCache.shared
) {
    val imageBitmap = remember(spriteId, frameIndex, paletteId, flipX, cache) {
        cache.getOrRasterize(
            spriteId = spriteId,
            frameIndex = frameIndex,
            paletteId = paletteId,
            flipX = flipX
        )
    }
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(displaySize)
            .then(semanticsModifier)
    ) {
        val bmp = imageBitmap ?: return@Canvas
        val availW = size.width.toInt().coerceAtLeast(1)
        val availH = size.height.toInt().coerceAtLeast(1)
        val bounds = if (integerScale != null && integerScale >= 1) {
            val w = bmp.width * integerScale
            val h = bmp.height * integerScale
            PixelScaleMath.computeScaledBoundsPx(
                availableWidthPx = w,
                availableHeightPx = h,
                spriteWidthPx = bmp.width,
                spriteHeightPx = bmp.height,
                maxScale = integerScale
            )
        } else {
            PixelScaleMath.computeScaledBoundsPx(
                availableWidthPx = availW,
                availableHeightPx = availH,
                spriteWidthPx = bmp.width,
                spriteHeightPx = bmp.height
            )
        }
        val offsetX = (availW - bounds.widthPx) / 2
        val offsetY = (availH - bounds.heightPx) / 2
        drawImage(
            image = bmp,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bmp.width, bmp.height),
            dstOffset = IntOffset(offsetX, offsetY),
            dstSize = IntSize(bounds.widthPx, bounds.heightPx),
            filterQuality = FilterQuality.None
        )
    }
}

/**
 * Animated nearest-neighbor pixel sprite honoring `rememberEffectiveReducedMotion()`.
 * Freezes cleanly on frame `0` when reduced motion is enabled or [playing] is `false`.
 */
@Composable
fun AnimatedPixelSprite(
    spriteId: String,
    modifier: Modifier = Modifier,
    paletteId: String? = null,
    flipX: Boolean = false,
    integerScale: Int? = null,
    displaySize: Dp = 48.dp,
    playing: Boolean = true,
    contentDescription: String? = null,
    cache: PixelSpriteCache = PixelSpriteCache.shared
) {
    val reducedMotion = rememberEffectiveReducedMotion()
    val spec = remember(spriteId) { HabitatPixelSpriteAtlas.spriteById(spriteId) }
    var elapsedMs by remember(spriteId) { mutableLongStateOf(0L) }

    val shouldAnimate = playing &&
        !reducedMotion &&
        spec != null &&
        spec.frames.size > 1 &&
        spec.frameDurationMs > 0L

    LaunchedEffect(spriteId, shouldAnimate, spec?.frameDurationMs) {
        if (!shouldAnimate || spec == null) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        val stepMs = spec.frameDurationMs
        var tick = 0L
        while (isActive) {
            elapsedMs = tick
            delay(stepMs)
            tick += stepMs
        }
    }

    val frameIndex = if (spec == null) {
        0
    } else {
        PixelSpriteCodec.resolveFrameIndex(
            frameCount = spec.frames.size,
            frameDurationMs = spec.frameDurationMs,
            elapsedMs = elapsedMs,
            reducedMotion = reducedMotion || !playing
        )
    }

    PixelSpriteImage(
        spriteId = spriteId,
        modifier = modifier,
        paletteId = paletteId,
        frameIndex = frameIndex,
        flipX = flipX,
        integerScale = integerScale,
        displaySize = displaySize,
        contentDescription = contentDescription,
        cache = cache
    )
}

/**
 * Preview-ready atlas showcase composable grouping categorized sprites and 4bpp palette swatches.
 * Not wired into `HabitatNavigationHost.kt` during Wave 12F (consumed by Wave 12G+).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PixelSpriteAtlasPreview(
    modifier: Modifier = Modifier,
    categories: List<PixelSpriteCategory> = PixelSpriteCategory.entries
) {
    val grouped = remember(categories) {
        HabitatPixelSpriteAtlas.allSprites
            .filter { it.category in categories }
            .groupBy { it.category }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(HabitatSpacing.Md)
            .testTag("pixel_sprite_atlas_preview"),
        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
    ) {
        Text("Habitat 4bpp Palettes", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
        ) {
            HabitatPixelPalettes.allPalettes.forEach { pal ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(pal.displayName, style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        pal.colorsArgb.drop(1).forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(argb))
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }

        grouped.forEach { (category, specs) ->
            Text(category.name, style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
            ) {
                specs.forEach { spec ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AnimatedPixelSprite(
                                spriteId = spec.id,
                                displaySize = 32.dp,
                                contentDescription = spec.displayName
                            )
                            Text(spec.displayName, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
