package com.habitat.companion.v3.feature.rpg.pixel

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.habitat.companion.v3.core.ui.rpg.pixel.HabitatPixelSpriteAtlas
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelPalette
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelSpriteCodec
import com.habitat.companion.v3.core.ui.rpg.pixel.PixelSpriteFrame

/**
 * Key uniquely identifying a rasterized indexed sprite bitmap.
 */
data class PixelSpriteCacheKey(
    val spriteId: String,
    val frameIndex: Int,
    val paletteId: String,
    val flipX: Boolean
)

/**
 * Snapshot metrics for bounded LRU bitmap cache inspection.
 */
data class PixelSpriteCacheStats(
    val currentSize: Int,
    val maxCapacity: Int,
    val hits: Long,
    val misses: Long,
    val evictions: Long
)

/**
 * Thread-safe bounded LRU [ImageBitmap] rasterizer & cache for Wave 12F indexed sprites.
 * Each `(spriteId, frameIndex, paletteId, flipX)` is rasterized exactly once on cache miss;
 * cache hits allocate zero objects.
 */
class PixelSpriteCache(
    val maxCachedBitmaps: Int = MAX_CACHED_BITMAPS
) {
    init {
        require(maxCachedBitmaps in 1..MAX_CACHED_BITMAPS) {
            "maxCachedBitmaps must be in 1..$MAX_CACHED_BITMAPS (got $maxCachedBitmaps)."
        }
    }

    private val lock = Any()
    private var hits: Long = 0L
    private var misses: Long = 0L
    private var evictions: Long = 0L

    private val lru = object : LinkedHashMap<PixelSpriteCacheKey, ImageBitmap>(
        maxCachedBitmaps,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<PixelSpriteCacheKey, ImageBitmap>?
        ): Boolean {
            val shouldEvict = size > maxCachedBitmaps
            if (shouldEvict) {
                evictions += 1L
            }
            return shouldEvict
        }
    }

    /**
     * Resolves or rasterizes an indexed sprite frame. Returns `null` only if the sprite ID
     * or palette ID does not exist in [HabitatPixelSpriteAtlas].
     */
    fun getOrRasterize(
        spriteId: String,
        frameIndex: Int = 0,
        paletteId: String? = null,
        flipX: Boolean = false
    ): ImageBitmap? {
        val spec = HabitatPixelSpriteAtlas.spriteById(spriteId) ?: return null
        val resolvedPaletteId = paletteId ?: spec.defaultPaletteId
        val safeFrameIndex = frameIndex.coerceIn(0, spec.frames.lastIndex)
        val key = PixelSpriteCacheKey(
            spriteId = spec.id,
            frameIndex = safeFrameIndex,
            paletteId = resolvedPaletteId,
            flipX = flipX
        )
        synchronized(lock) {
            val existing = lru[key]
            if (existing != null) {
                hits += 1L
                return existing
            }
            misses += 1L
            val palette = HabitatPixelSpriteAtlas.paletteById(resolvedPaletteId)
                ?: HabitatPixelSpriteAtlas.paletteById(spec.defaultPaletteId)
                ?: return null
            val sourceFrame = spec.frames[safeFrameIndex]
            val targetFrame = if (flipX) PixelSpriteCodec.flipHorizontal(sourceFrame) else sourceFrame
            val bitmap = rasterizeFrame(targetFrame, palette)
            lru[key] = bitmap
            return bitmap
        }
    }

    fun stats(): PixelSpriteCacheStats = synchronized(lock) {
        PixelSpriteCacheStats(
            currentSize = lru.size,
            maxCapacity = maxCachedBitmaps,
            hits = hits,
            misses = misses,
            evictions = evictions
        )
    }

    fun clear() = synchronized(lock) {
        lru.clear()
        hits = 0L
        misses = 0L
        evictions = 0L
    }

    private fun rasterizeFrame(frame: PixelSpriteFrame, palette: PixelPalette): ImageBitmap {
        val w = frame.width
        val h = frame.height
        val pixels = IntArray(w * h)
        val colors = palette.colorsArgb
        val maxIdx = colors.lastIndex
        for (i in frame.indices.indices) {
            val paletteIdx = frame.indices[i].coerceIn(0, maxIdx)
            pixels[i] = colors[paletteIdx].toInt()
        }
        val bitmap = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return bitmap.asImageBitmap()
    }

    companion object {
        const val MAX_CACHED_BITMAPS: Int = 128

        val shared: PixelSpriteCache by lazy { PixelSpriteCache(MAX_CACHED_BITMAPS) }
    }
}
