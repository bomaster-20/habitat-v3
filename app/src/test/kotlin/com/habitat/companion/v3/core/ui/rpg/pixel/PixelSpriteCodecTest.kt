package com.habitat.companion.v3.core.ui.rpg.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelSpriteCodecTest {

    @Test
    fun decodeIndexedGridAcceptsHexNibblesAndDotTransparency() {
        val rows = listOf(
            "01234567",
            "89ABCDEF",
            "........",
            "abcdef01",
            "11111111",
            "22222222",
            "33333333",
            "44444444"
        )
        val frame = PixelSpriteCodec.decodeIndexedGrid(rows, paletteSize = 16)
        assertEquals(8, frame.width)
        assertEquals(8, frame.height)
        assertEquals(0, frame.pixelAt(0, 0))
        assertEquals(15, frame.pixelAt(7, 1))
        assertEquals(0, frame.pixelAt(3, 2))
        assertEquals(10, frame.pixelAt(0, 3))
        assertEquals(15, frame.pixelAt(5, 3))
        assertTrue(frame.hasVisiblePixel())
    }

    @Test(expected = IllegalArgumentException::class)
    fun decodeRejectsRaggedRows() {
        val rows = List(8) { idx -> if (idx == 4) "1234" else "12345678" }
        PixelSpriteCodec.decodeIndexedGrid(rows, paletteSize = 8)
    }

    @Test(expected = IllegalArgumentException::class)
    fun decodeRejectsOutOfPaletteNibble() {
        val rows = List(8) { idx -> if (idx == 0) "1234567F" else "12345678" }
        PixelSpriteCodec.decodeIndexedGrid(rows, paletteSize = 9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun paletteRejectsNonTransparentIndexZero() {
        PixelPalette(
            id = "BAD",
            displayName = "Bad",
            colorsArgb = listOf(0xFF000000L, 0xFFFFFFFFL)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun paletteRejectsMoreThan16Colors() {
        val tooMany = listOf(0x00000000L) + List(16) { 0xFFFFFFFFL }
        PixelPalette(id = "TOO_BIG", displayName = "Too Big", colorsArgb = tooMany)
    }

    @Test
    fun flipHorizontalIsAnInvolutionAndMirrorsPixels() {
        val rows = listOf(
            "12000000",
            "12300000",
            "00000000",
            "00000000",
            "00000000",
            "00000000",
            "00000000",
            "00000004"
        )
        val original = PixelSpriteCodec.decodeIndexedGrid(rows, paletteSize = 8)
        val flipped = PixelSpriteCodec.flipHorizontal(original)
        assertEquals(1, flipped.pixelAt(7, 0))
        assertEquals(2, flipped.pixelAt(6, 0))
        assertEquals(4, flipped.pixelAt(0, 7))
        assertEquals(original, PixelSpriteCodec.flipHorizontal(flipped))
    }

    @Test
    fun resolveFrameIndexWrapsAndFreezesUnderReducedMotion() {
        assertEquals(0, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = -50L, reducedMotion = false))
        assertEquals(0, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = 0L, reducedMotion = false))
        assertEquals(1, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = 250L, reducedMotion = false))
        assertEquals(2, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = 450L, reducedMotion = false))
        assertEquals(0, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = 600L, reducedMotion = false))
        // Reduced motion strictly freezes on frame 0
        assertEquals(0, PixelSpriteCodec.resolveFrameIndex(frameCount = 3, frameDurationMs = 200L, elapsedMs = 500L, reducedMotion = true))
    }

    @Test
    fun integerScaleMathProducesExactMultiplesOnPhoneAndTablet() {
        assertEquals(1, PixelScaleMath.computeIntegerScale(availablePx = 0, spritePx = 16))
        assertEquals(1, PixelScaleMath.computeIntegerScale(availablePx = 10, spritePx = 16))

        // Phone 1080x2340 tile slot (~100px) -> 6x integer scale (96x96)
        val phoneBounds = PixelScaleMath.computeScaledBoundsPx(100, 100, 16, 16)
        assertEquals(6, phoneBounds.scale)
        assertEquals(96, phoneBounds.widthPx)
        assertEquals(96, phoneBounds.heightPx)
        assertEquals(0, phoneBounds.widthPx % 16)

        // Tablet 2560x1600 hero showcase (~160px) -> 10x integer scale (160x160)
        val tabletBounds = PixelScaleMath.computeScaledBoundsPx(160, 160, 16, 16)
        assertEquals(10, tabletBounds.scale)
        assertEquals(160, tabletBounds.widthPx)
        assertEquals(160, tabletBounds.heightPx)
        assertEquals(0, tabletBounds.widthPx % 16)
    }
}
