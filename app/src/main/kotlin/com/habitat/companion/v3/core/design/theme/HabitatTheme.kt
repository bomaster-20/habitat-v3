@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.habitat.companion.v3.core.design.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.ui.HabitatBuiltInPresets
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine

val LocalHabitatColors = staticCompositionLocalOf { AmoledHabitatColors }
val LocalHabitatUiConfig = staticCompositionLocalOf { HabitatUiConfig() }

private fun habitatShapes(tokens: HabitatStyleTokens) = if (tokens.rpgPixelShapesEnabled) {
    val cut = (tokens.cardCornerRadiusDp * 0.4f).coerceIn(2.dp, 10.dp)
    Shapes(
        extraSmall = CutCornerShape(2.dp),
        small = CutCornerShape(4.dp),
        medium = CutCornerShape((cut * 0.7f).coerceAtLeast(3.dp)),
        large = CutCornerShape(cut),
        extraLarge = CutCornerShape((cut + 2.dp).coerceAtMost(12.dp))
    )
} else {
    Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape((tokens.cardCornerRadiusDp * 0.65f).coerceIn(4.dp, 18.dp)),
        large = RoundedCornerShape(tokens.cardCornerRadiusDp),
        extraLarge = RoundedCornerShape((tokens.cardCornerRadiusDp + 6.dp).coerceAtMost(32.dp))
    )
}

fun HabitatUiConfig.resolveIsDark(systemDark: Boolean): Boolean = when (paletteMode) {
    ThemePaletteMode.AMOLED_DARK -> true
    ThemePaletteMode.WARM_PAPER -> false
    ThemePaletteMode.SYSTEM,
    ThemePaletteMode.DYNAMIC_WALLPAPER -> systemDark
    ThemePaletteMode.CUSTOM_DIY -> ThemeRerollEngine.relativeLuminance(backgroundHex) < 0.35
    ThemePaletteMode.BOSS_UNLOCKED -> {
        val slot = HabitatBuiltInPresets.bossThemeSlots.firstOrNull {
            it.id == activePresetId && it.id in unlockedBossThemeIds
        }
        val bg = slot?.previewBackgroundHex ?: backgroundHex
        ThemeRerollEngine.relativeLuminance(bg) < 0.35
    }
}

private fun buildCustomColorScheme(
    accentHex: Long,
    secondaryHex: Long,
    backgroundHex: Long,
    surfaceHex: Long,
    vibrancy: Float
): Pair<ColorScheme, HabitatColors> {
    val isDark = ThemeRerollEngine.relativeLuminance(backgroundHex) < 0.35
    val bgColor = Color(HabitatUiConfig.ensureOpaqueArgb(backgroundHex))
    val surfaceColor = Color(HabitatUiConfig.ensureOpaqueArgb(surfaceHex))
    val safeAccentHex = ThemeRerollEngine.clampForMinContrast(
        fgArgb = accentHex,
        bgArgb = surfaceHex,
        minRatio = ThemeRerollEngine.MIN_ACCENT_CONTRAST_RATIO,
        preferLighter = isDark
    )
    val safeSecondaryHex = ThemeRerollEngine.clampForMinContrast(
        fgArgb = secondaryHex,
        bgArgb = surfaceHex,
        minRatio = ThemeRerollEngine.MIN_ACCENT_CONTRAST_RATIO,
        preferLighter = isDark
    )
    val accentBase = Color(safeAccentHex)
    val secondaryBase = Color(safeSecondaryHex)
    val vibrantAccent = lerp(Color(0xFF888888), accentBase, vibrancy.coerceIn(0.45f, 1.35f))
    val vibrantSecondary = lerp(Color(0xFF888888), secondaryBase, vibrancy.coerceIn(0.45f, 1.35f))
    val onBg = Color(ThemeRerollEngine.pickReadableForeground(backgroundHex, surfaceHex))
    val onAccent = Color(ThemeRerollEngine.bestBlackOrWhite(safeAccentHex))
    val onSecondary = Color(ThemeRerollEngine.bestBlackOrWhite(safeSecondaryHex))
    val border = if (isDark) lerp(surfaceColor, onBg, 0.20f) else lerp(surfaceColor, onBg, 0.22f)
    val outlineVariant = if (isDark) lerp(surfaceColor, onBg, 0.13f) else lerp(surfaceColor, onBg, 0.14f)
    val elevated = if (isDark) lerp(surfaceColor, Color.White, 0.08f) else lerp(surfaceColor, onBg, 0.05f)
    val highest = if (isDark) lerp(elevated, onBg, 0.09f) else lerp(surfaceColor, onBg, 0.10f)
    val onVariant = lerp(onBg, bgColor, if (isDark) 0.26f else 0.30f)
    val danger = if (isDark) Color(0xFFD46A6A) else Color(0xFFB34A4A)
    val primaryContainer = lerp(surfaceColor, vibrantAccent, if (isDark) 0.24f else 0.22f)
    val secondaryContainer = lerp(surfaceColor, vibrantSecondary, if (isDark) 0.24f else 0.22f)

    val scheme = if (isDark) {
        darkColorScheme(
            primary = vibrantAccent,
            onPrimary = onAccent,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onBg,
            secondary = vibrantSecondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onBg,
            tertiary = danger,
            onTertiary = Color(0xFF2A0909),
            background = bgColor,
            onBackground = onBg,
            surface = bgColor,
            onSurface = onBg,
            surfaceVariant = surfaceColor,
            onSurfaceVariant = onVariant,
            surfaceContainerLowest = bgColor,
            surfaceContainerLow = lerp(bgColor, surfaceColor, 0.50f),
            surfaceContainer = surfaceColor,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = highest,
            outline = border,
            outlineVariant = outlineVariant,
            error = danger,
            onError = Color(0xFF2A0909)
        )
    } else {
        lightColorScheme(
            primary = vibrantAccent,
            onPrimary = onAccent,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onBg,
            secondary = vibrantSecondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onBg,
            tertiary = danger,
            onTertiary = Color.White,
            background = bgColor,
            onBackground = onBg,
            surface = bgColor,
            onSurface = onBg,
            surfaceVariant = surfaceColor,
            onSurfaceVariant = onVariant,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(bgColor, surfaceColor, 0.45f),
            surfaceContainer = surfaceColor,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = highest,
            outline = border,
            outlineVariant = outlineVariant,
            error = danger,
            onError = Color.White
        )
    }

    val customColors = HabitatColors(
        border = border,
        elevated = elevated,
        gold = vibrantAccent,
        positive = vibrantSecondary,
        danger = danger
    )
    return scheme to customColors
}

@Composable
fun HabitatTheme(
    uiConfig: HabitatUiConfig,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val tokens = remember(uiConfig) { HabitatStyleTokens.fromConfig(uiConfig) }

    val (colorScheme, customColors) = remember(uiConfig, systemDark, tokens.vibrancy) {
        when (uiConfig.paletteMode) {
            ThemePaletteMode.AMOLED_DARK -> AmoledColorScheme to AmoledHabitatColors
            ThemePaletteMode.WARM_PAPER -> WarmPaperColorScheme to WarmPaperHabitatColors
            ThemePaletteMode.SYSTEM ->
                if (systemDark) AmoledColorScheme to AmoledHabitatColors
                else WarmPaperColorScheme to WarmPaperHabitatColors
            ThemePaletteMode.DYNAMIC_WALLPAPER -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val dyn = if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    val custom = HabitatColors(
                        border = dyn.outlineVariant,
                        elevated = dyn.surfaceContainerHigh,
                        gold = dyn.primary,
                        positive = dyn.secondary,
                        danger = dyn.error
                    )
                    dyn to custom
                } else {
                    if (systemDark) AmoledColorScheme to AmoledHabitatColors
                    else WarmPaperColorScheme to WarmPaperHabitatColors
                }
            }
            ThemePaletteMode.CUSTOM_DIY -> buildCustomColorScheme(
                accentHex = uiConfig.accentHex,
                secondaryHex = uiConfig.secondaryHex,
                backgroundHex = uiConfig.backgroundHex,
                surfaceHex = uiConfig.surfaceHex,
                vibrancy = tokens.vibrancy
            )
            ThemePaletteMode.BOSS_UNLOCKED -> {
                val unlockedSlot = HabitatBuiltInPresets.bossThemeSlots.firstOrNull {
                    it.id == uiConfig.activePresetId && it.id in uiConfig.unlockedBossThemeIds
                }
                if (unlockedSlot != null) {
                    buildCustomColorScheme(
                        accentHex = unlockedSlot.previewAccentHex,
                        secondaryHex = unlockedSlot.previewSecondaryHex,
                        backgroundHex = unlockedSlot.previewBackgroundHex,
                        surfaceHex = unlockedSlot.previewSurfaceHex,
                        vibrancy = tokens.vibrancy
                    )
                } else {
                    if (systemDark) AmoledColorScheme to AmoledHabitatColors
                    else WarmPaperColorScheme to WarmPaperHabitatColors
                }
            }
        }
    }

    val typography = remember(tokens.fontMood, tokens.fontScale) {
        habitatTypographyFor(tokens.fontMood, tokens.fontScale)
    }

    val motionScheme = if (tokens.simpleMode || tokens.motionScale < 0.45f) {
        MotionScheme.standard()
    } else {
        MotionScheme.expressive()
    }

    CompositionLocalProvider(
        LocalHabitatColors provides customColors,
        LocalHabitatStyleTokens provides tokens,
        LocalHabitatUiConfig provides uiConfig
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            typography = typography,
            shapes = habitatShapes(tokens),
            content = content
        )
    }
}

/** Backward-compatible overload for Slice 0–4 callers/previews. */
@Composable
fun HabitatTheme(
    themeMode: ThemeMode,
    styleTokens: HabitatStyleTokens = HabitatStyleTokens(),
    content: @Composable () -> Unit
) {
    val mapped = when (themeMode) {
        ThemeMode.SYSTEM -> ThemePaletteMode.SYSTEM
        ThemeMode.AMOLED_DARK -> ThemePaletteMode.AMOLED_DARK
        ThemeMode.WARM_PAPER -> ThemePaletteMode.WARM_PAPER
    }
    HabitatTheme(
        uiConfig = HabitatUiConfig(
            paletteMode = mapped,
            borderWidthDp = styleTokens.borderWidthDp.value,
            cardCornerRadiusDp = styleTokens.cardCornerRadiusDp.value,
            contentPaddingDp = styleTokens.contentPaddingDp.value,
            maxContentWidthDp = styleTokens.maxContentWidthDp.value,
            vibrancy = styleTokens.vibrancy,
            stippleOpacity = styleTokens.stippleOpacity,
            motionScale = styleTokens.motionScale
        ),
        content = content
    )
}
