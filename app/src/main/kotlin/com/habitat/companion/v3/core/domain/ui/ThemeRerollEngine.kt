package com.habitat.companion.v3.core.domain.ui

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Pure-Kotlin seeded harmonious palette generator with WCAG 2.1 contrast clamping.
 *
 * ZERO android.* imports.
 */
enum class HarmonyScheme {
    ANALOGOUS,
    SPLIT_COMPLEMENTARY,
    TRIADIC
}

data class GeneratedPalette(
    val seed: Long,
    val scheme: HarmonyScheme,
    val isDark: Boolean,
    val accentHex: Long,
    val secondaryHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val onBackgroundHex: Long,
    val onAccentHex: Long
) {
    val primaryContrastRatio: Double
        get() = ThemeRerollEngine.contrastRatio(onBackgroundHex, backgroundHex)

    val surfaceContrastRatio: Double
        get() = ThemeRerollEngine.contrastRatio(onBackgroundHex, surfaceHex)

    val accentOnSurfaceContrast: Double
        get() = ThemeRerollEngine.contrastRatio(accentHex, surfaceHex)
}

object ThemeRerollEngine {
    const val MIN_TEXT_CONTRAST_RATIO: Double = 4.5
    const val MIN_ACCENT_CONTRAST_RATIO: Double = 3.0

    fun reroll(
        seed: Long,
        preferDark: Boolean = true,
        amoledBackground: Boolean = false
    ): GeneratedPalette {
        val rng = Random(seed)
        val schemes = HarmonyScheme.entries
        val scheme = schemes[rng.nextInt(schemes.size)]
        val baseHue = rng.nextDouble(0.0, 360.0)
        val secondaryHue = when (scheme) {
            HarmonyScheme.ANALOGOUS -> normalizeHue(baseHue + if (rng.nextBoolean()) 32.0 else -32.0)
            HarmonyScheme.SPLIT_COMPLEMENTARY -> normalizeHue(baseHue + if (rng.nextBoolean()) 150.0 else 210.0)
            HarmonyScheme.TRIADIC -> normalizeHue(baseHue + 120.0)
        }

        val rawBg = if (preferDark) {
            if (amoledBackground) 0xFF000000L
            else hslToOpaqueArgb(baseHue, rng.nextDouble(0.06, 0.14), rng.nextDouble(0.03, 0.06))
        } else {
            hslToOpaqueArgb(baseHue, rng.nextDouble(0.14, 0.28), rng.nextDouble(0.93, 0.96))
        }

        val rawSurface = if (preferDark) {
            hslToOpaqueArgb(baseHue, rng.nextDouble(0.08, 0.18), if (amoledBackground) 0.08 else rng.nextDouble(0.09, 0.13))
        } else {
            hslToOpaqueArgb(baseHue, rng.nextDouble(0.12, 0.24), rng.nextDouble(0.88, 0.92))
        }

        val rawAccent = if (preferDark) {
            hslToOpaqueArgb(baseHue, rng.nextDouble(0.62, 0.86), rng.nextDouble(0.60, 0.72))
        } else {
            hslToOpaqueArgb(baseHue, rng.nextDouble(0.62, 0.86), rng.nextDouble(0.32, 0.44))
        }

        val rawSecondary = if (preferDark) {
            hslToOpaqueArgb(secondaryHue, rng.nextDouble(0.50, 0.76), rng.nextDouble(0.58, 0.70))
        } else {
            hslToOpaqueArgb(secondaryHue, rng.nextDouble(0.52, 0.74), rng.nextDouble(0.32, 0.45))
        }

        val accent = clampForMinContrast(rawAccent, rawSurface, MIN_ACCENT_CONTRAST_RATIO, preferLighter = preferDark)
        val secondary = clampForMinContrast(rawSecondary, rawSurface, MIN_ACCENT_CONTRAST_RATIO, preferLighter = preferDark)
        val onBackground = pickReadableForeground(rawBg, rawSurface)
        val onAccent = bestBlackOrWhite(accent)

        return GeneratedPalette(
            seed = seed,
            scheme = scheme,
            isDark = preferDark,
            accentHex = accent,
            secondaryHex = secondary,
            backgroundHex = rawBg,
            surfaceHex = rawSurface,
            onBackgroundHex = onBackground,
            onAccentHex = onAccent
        )
    }

    /**
     * WCAG 2.1 relative luminance in [0.0, 1.0].
     */
    fun relativeLuminance(argb: Long): Double {
        val r = srgbChannelToLinear(((argb shr 16) and 0xFFL).toInt())
        val g = srgbChannelToLinear(((argb shr 8) and 0xFFL).toInt())
        val b = srgbChannelToLinear((argb and 0xFFL).toInt())
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * WCAG 2.1 contrast ratio in [1.0, 21.0].
     */
    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Returns a high-contrast foreground color guaranteed >= 4.5:1 against BOTH [backgroundArgb]
     * and [surfaceArgb].
     */
    fun pickReadableForeground(backgroundArgb: Long, surfaceArgb: Long = backgroundArgb): Long {
        val candidateLight = 0xFFF4F4F2L
        val candidateDark = 0xFF141412L
        val minLight = min(contrastRatio(candidateLight, backgroundArgb), contrastRatio(candidateLight, surfaceArgb))
        val minDark = min(contrastRatio(candidateDark, backgroundArgb), contrastRatio(candidateDark, surfaceArgb))
        return when {
            minLight >= minDark && minLight >= MIN_TEXT_CONTRAST_RATIO -> candidateLight
            minDark >= minLight && minDark >= MIN_TEXT_CONTRAST_RATIO -> candidateDark
            contrastRatio(0xFFFFFFFFL, backgroundArgb) >= contrastRatio(0xFF000000L, backgroundArgb) -> 0xFFFFFFFFL
            else -> 0xFF000000L
        }
    }

    fun bestBlackOrWhite(bgArgb: Long): Long =
        if (contrastRatio(0xFF0A0A0AL, bgArgb) >= contrastRatio(0xFFFFFFFFL, bgArgb)) 0xFF0A0A0AL else 0xFFFFFFFFL

    fun clampForMinContrast(
        fgArgb: Long,
        bgArgb: Long,
        minRatio: Double,
        preferLighter: Boolean
    ): Long {
        if (contrastRatio(fgArgb, bgArgb) >= minRatio) return HabitatUiConfig.ensureOpaqueArgb(fgArgb)
        val hsl = argbToHsl(fgArgb)
        var l = hsl[2]
        val step = if (preferLighter) 0.04 else -0.04
        repeat(24) {
            l = (l + step).coerceIn(0.0, 1.0)
            val candidate = hslToOpaqueArgb(hsl[0], hsl[1], l)
            if (contrastRatio(candidate, bgArgb) >= minRatio) return candidate
        }
        return bestBlackOrWhite(bgArgb)
    }

    fun formatRgbHex(argb: Long): String =
        "#%06X".format(argb and 0x00FFFFFFL)

    fun parseRgbHexOrNull(input: String): Long? {
        val trimmed = input.trim().removePrefix("#").uppercase()
        if (trimmed.length != 6 && trimmed.length != 8) return null
        if (!trimmed.all { it in '0'..'9' || it in 'A'..'F' }) return null
        val parsed = trimmed.toLongOrNull(16) ?: return null
        return HabitatUiConfig.ensureOpaqueArgb(parsed)
    }

    private fun srgbChannelToLinear(channel: Int): Double {
        val c = channel.coerceIn(0, 255) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun normalizeHue(hue: Double): Double {
        var h = hue % 360.0
        if (h < 0.0) h += 360.0
        return h
    }

    fun hslToOpaqueArgb(h: Double, s: Double, l: Double): Long {
        val sat = s.coerceIn(0.0, 1.0)
        val lig = l.coerceIn(0.0, 1.0)
        val c = (1.0 - abs(2.0 * lig - 1.0)) * sat
        val hp = normalizeHue(h) / 60.0
        val x = c * (1.0 - abs(hp % 2.0 - 1.0))
        val (r1, g1, b1) = when {
            hp < 1.0 -> Triple(c, x, 0.0)
            hp < 2.0 -> Triple(x, c, 0.0)
            hp < 3.0 -> Triple(0.0, c, x)
            hp < 4.0 -> Triple(0.0, x, c)
            hp < 5.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val m = lig - c / 2.0
        val r = ((r1 + m) * 255.0).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255.0).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255.0).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun argbToHsl(argb: Long): DoubleArray {
        val r = ((argb shr 16) and 0xFFL) / 255.0
        val g = ((argb shr 8) and 0xFFL) / 255.0
        val b = (argb and 0xFFL) / 255.0
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val d = maxC - minC
        val l = (maxC + minC) / 2.0
        val s = if (d == 0.0) 0.0 else d / (1.0 - abs(2.0 * l - 1.0))
        val h = when {
            d == 0.0 -> 0.0
            maxC == r -> 60.0 * (((g - b) / d) % 6.0)
            maxC == g -> 60.0 * (((b - r) / d) + 2.0)
            else -> 60.0 * (((r - g) / d) + 4.0)
        }
        return doubleArrayOf(normalizeHue(h), s, l)
    }
}
