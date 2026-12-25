package com.habitat.companion.v3.core.domain.ui

/**
 * Built-in presets and locked Boss Theme slot descriptors (Slice 5A).
 *
 * Fresh installs ship with `unlockedBossThemeIds = emptySet()` — zero fake unlocked rewards.
 * Slice 5C unlocks boss themes on real Weekly Boss defeats.
 *
 * ZERO android.* imports.
 */
data class BuiltInUiPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val config: HabitatUiConfig
)

data class BossThemeSlot(
    val id: String,
    val name: String,
    val unlockHint: String,
    val previewAccentHex: Long,
    val previewSecondaryHex: Long,
    val previewBackgroundHex: Long,
    val previewSurfaceHex: Long
)

object HabitatBuiltInPresets {

    val m3eCranked = BuiltInUiPreset(
        id = "m3e_cranked",
        name = "M3E Cranked",
        subtitle = "Bouncy springs, floating pill, segmented cards",
        config = HabitatUiConfig(
            activePresetId = "m3e_cranked",
            simpleMode = false,
            paletteMode = ThemePaletteMode.SYSTEM,
            backgroundStyle = BackgroundStyle.SOLID,
            borderStyle = BorderStyle.HAIRLINE,
            borderWidthDp = 1f,
            cardCornerRadiusDp = 22f,
            segmentedListEnabled = true,
            contentPaddingDp = 16f,
            itemGapDp = 10f,
            vibrancy = 1.15f,
            stippleOpacity = 0.35f,
            gradientSpeed = 0.8f,
            motionScale = 1.25f,
            buttonExpressiveness = 1.3f,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            navLabelMode = NavLabelMode.SELECTED_ONLY
        )
    )

    val dig206Minimal = BuiltInUiPreset(
        id = "dig206_minimal",
        name = "DIG206 Minimal",
        subtitle = "Calm Simple Mode, crisp contrast, docked bar",
        config = HabitatUiConfig(
            activePresetId = "dig206_minimal",
            simpleMode = true,
            paletteMode = ThemePaletteMode.AMOLED_DARK,
            backgroundStyle = BackgroundStyle.SOLID,
            borderStyle = BorderStyle.HAIRLINE,
            borderWidthDp = 1f,
            cardCornerRadiusDp = 14f,
            segmentedListEnabled = false,
            contentPaddingDp = 16f,
            itemGapDp = 8f,
            vibrancy = 0.85f,
            stippleOpacity = 0.1f,
            gradientSpeed = 0f,
            motionScale = 0.4f,
            buttonExpressiveness = 0.2f,
            navChromeStyle = NavChromeStyle.DOCKED_BAR,
            navLabelMode = NavLabelMode.ALWAYS
        )
    )

    val amoledVoid = BuiltInUiPreset(
        id = "amoled_void",
        name = "AMOLED Void",
        subtitle = "True #000000 black, tight stipple, hairline gold",
        config = HabitatUiConfig(
            activePresetId = "amoled_void",
            simpleMode = false,
            paletteMode = ThemePaletteMode.AMOLED_DARK,
            backgroundStyle = BackgroundStyle.SOLID,
            borderStyle = BorderStyle.HAIRLINE,
            borderWidthDp = 1f,
            cardCornerRadiusDp = 20f,
            segmentedListEnabled = true,
            contentPaddingDp = 16f,
            itemGapDp = 10f,
            accentHex = 0xFFE0B85AL,
            secondaryHex = 0xFF5CA87BL,
            backgroundHex = 0xFF000000L,
            surfaceHex = 0xFF0D0D0DL,
            vibrancy = 1.05f,
            stippleOpacity = 0.28f,
            gradientSpeed = 0.4f,
            motionScale = 1.1f,
            buttonExpressiveness = 1.15f,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            navLabelMode = NavLabelMode.SELECTED_ONLY
        )
    )

    val paperMatteDesk = BuiltInUiPreset(
        id = "papermatte_desk",
        name = "PaperMatte Desk",
        subtitle = "Warm matte light canvas tuned for Honor Pad 10",
        config = HabitatUiConfig(
            activePresetId = "papermatte_desk",
            simpleMode = false,
            paletteMode = ThemePaletteMode.WARM_PAPER,
            backgroundStyle = BackgroundStyle.TINTED,
            borderStyle = BorderStyle.HAIRLINE,
            borderWidthDp = 1f,
            cardCornerRadiusDp = 20f,
            segmentedListEnabled = true,
            contentPaddingDp = 18f,
            itemGapDp = 12f,
            maxContentWidthDp = 960f,
            tabletColumns = 2,
            accentHex = 0xFF9A6B16L,
            secondaryHex = 0xFF3A7A54L,
            backgroundHex = 0xFFF7F3EAL,
            surfaceHex = 0xFFEFE9DCL,
            vibrancy = 0.95f,
            stippleOpacity = 0.24f,
            gradientSpeed = 0.3f,
            motionScale = 1.0f,
            buttonExpressiveness = 1.0f,
            navChromeStyle = NavChromeStyle.TABLET_RAIL_AUTO,
            navLabelMode = NavLabelMode.ALWAYS
        )
    )

    val all: List<BuiltInUiPreset> = listOf(
        m3eCranked,
        dig206Minimal,
        amoledVoid,
        paperMatteDesk
    )

    val bossThemeSlots: List<BossThemeSlot> = listOf(
        BossThemeSlot(
            id = "boss_obsidian_ember",
            name = "Obsidian Ember",
            unlockHint = "Locked — Defeat a Weekly Boss (Slice 5C)",
            previewAccentHex = 0xFFFF7A45L,
            previewSecondaryHex = 0xFFFFC15EL,
            previewBackgroundHex = 0xFF0A0605L,
            previewSurfaceHex = 0xFF1A1210L
        ),
        BossThemeSlot(
            id = "boss_linen_sage",
            name = "Linen Sage",
            unlockHint = "Locked — Defeat a Weekly Boss (Slice 5C)",
            previewAccentHex = 0xFF2E6F52L,
            previewSecondaryHex = 0xFF7FA98AL,
            previewBackgroundHex = 0xFFF2F0E8L,
            previewSurfaceHex = 0xFFE6E3D7L
        )
    )

    fun byId(id: String): BuiltInUiPreset? = all.firstOrNull { it.id == id }
    fun bossSlotById(id: String): BossThemeSlot? = bossThemeSlots.firstOrNull { it.id == id }
}
