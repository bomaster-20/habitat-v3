package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.model.ThemeMode
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin versioned UI customization & navigation configuration (ADR-0007, Slice 5A).
 *
 * ZERO android.* imports allowed anywhere inside core/domain/.
 */
@Serializable
enum class ThemePaletteMode {
    SYSTEM,
    AMOLED_DARK,
    WARM_PAPER,
    DYNAMIC_WALLPAPER,
    CUSTOM_DIY,
    BOSS_UNLOCKED
}

@Serializable
enum class BackgroundStyle {
    SOLID,
    TINTED,
    ANIMATED_LIQUID_GRADIENT
}

@Serializable
enum class FontMood {
    SYSTEM,
    GEOMETRIC,
    MONO_ACCENT
}

@Serializable
enum class NavChromeStyle {
    DOCKED_BAR,
    FLOATING_PILL,
    TABLET_RAIL_AUTO
}

@Serializable
enum class NavLabelMode {
    ALWAYS,
    SELECTED_ONLY,
    ICON_ONLY
}

@Serializable
enum class BorderStyle {
    NONE,
    HAIRLINE,
    ACCENT
}

@Serializable
enum class UiDestinationId {
    TODAY,
    PULSE,
    HUB,
    JOURNEY,
    TASKS,
    BUDGET,
    FITNESS,
    HEALTH,
    ANKI
}

@Serializable
data class NamedUiPreset(
    val id: String,
    val name: String,
    val config: HabitatUiConfig
)

@Serializable
data class EffectiveUiStyle(
    val simpleMode: Boolean,
    val backgroundStyle: BackgroundStyle,
    val rpgPixelShapesEnabled: Boolean,
    val borderStyle: BorderStyle,
    val borderWidthDp: Float,
    val cardCornerRadiusDp: Float,
    val segmentedListEnabled: Boolean,
    val contentPaddingDp: Float,
    val itemGapDp: Float,
    val maxContentWidthDp: Float,
    val tabletColumns: Int,
    val vibrancy: Float,
    val stippleOpacity: Float,
    val gradientSpeed: Float,
    val fontMood: FontMood,
    val fontScale: Float,
    val motionScale: Float,
    val buttonExpressiveness: Float,
    val hapticsEnabled: Boolean,
    val navChromeStyle: NavChromeStyle,
    val navLabelMode: NavLabelMode
)

@Serializable
data class HabitatUiConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val uiShellVersion: Int = CURRENT_UI_SHELL_VERSION,
    val simpleMode: Boolean = false,
    val paletteMode: ThemePaletteMode = ThemePaletteMode.SYSTEM,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.SOLID,
    val rpgPixelShapesEnabled: Boolean = false,
    val borderStyle: BorderStyle = BorderStyle.HAIRLINE,
    val borderWidthDp: Float = 1f,
    val cardCornerRadiusDp: Float = 22f,
    val segmentedListEnabled: Boolean = true,
    val contentPaddingDp: Float = 16f,
    val itemGapDp: Float = 10f,
    val maxContentWidthDp: Float = 720f,
    val tabletColumns: Int = 2,
    val vibrancy: Float = 1.15f,
    val stippleOpacity: Float = 0.35f,
    val gradientSpeed: Float = 0.8f,
    val accentHex: Long = DEFAULT_ACCENT_HEX,
    val secondaryHex: Long = DEFAULT_SECONDARY_HEX,
    val backgroundHex: Long = DEFAULT_BACKGROUND_HEX,
    val surfaceHex: Long = DEFAULT_SURFACE_HEX,
    val fontMood: FontMood = FontMood.SYSTEM,
    val fontScale: Float = 1.0f,
    val motionScale: Float = 1.25f,
    val buttonExpressiveness: Float = 1.3f,
    val hapticsEnabled: Boolean = true,
    val navChromeStyle: NavChromeStyle = NavChromeStyle.FLOATING_PILL,
    val navLabelMode: NavLabelMode = NavLabelMode.SELECTED_ONLY,
    val navDestinations: List<UiDestinationId> = DEFAULT_NAV_DESTINATIONS,
    val startDestination: UiDestinationId = UiDestinationId.TODAY,
    val activePresetId: String = DEFAULT_PRESET_ID,
    val customPresets: List<NamedUiPreset> = emptyList(),
    val unlockedBossThemeIds: Set<String> = emptySet()
) {
    /**
     * Clamps every numeric slider to safe bounds, enforces opaque ARGB colors,
     * and guarantees HUB stays reachable in navigation.
     */
    fun sanitized(): HabitatUiConfig {
        val safeNav = buildList {
            navDestinations.forEach { if (it !in this) add(it) }
            if (UiDestinationId.HUB !in this) add(UiDestinationId.HUB)
        }
        val safeStart = if (startDestination in safeNav) startDestination else safeNav.first()
        return copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            uiShellVersion = uiShellVersion.coerceAtLeast(CURRENT_UI_SHELL_VERSION),
            borderWidthDp = borderWidthDp.safeClamp(0f, 3f, 1f),
            cardCornerRadiusDp = cardCornerRadiusDp.safeClamp(0f, 28f, 22f),
            contentPaddingDp = contentPaddingDp.safeClamp(8f, 24f, 16f),
            itemGapDp = itemGapDp.safeClamp(4f, 18f, 10f),
            maxContentWidthDp = maxContentWidthDp.safeClamp(480f, 1200f, 720f),
            tabletColumns = tabletColumns.coerceIn(1, 3),
            vibrancy = vibrancy.safeClamp(0.2f, 1.4f, 1.15f),
            stippleOpacity = stippleOpacity.safeClamp(0f, 1f, 0.35f),
            gradientSpeed = gradientSpeed.safeClamp(0f, 2f, 0.8f),
            accentHex = ensureOpaqueArgb(accentHex),
            secondaryHex = ensureOpaqueArgb(secondaryHex),
            backgroundHex = ensureOpaqueArgb(backgroundHex),
            surfaceHex = ensureOpaqueArgb(surfaceHex),
            fontScale = fontScale.safeClamp(0.85f, 1.25f, 1.0f),
            motionScale = motionScale.safeClamp(0f, 1.5f, 1.25f),
            buttonExpressiveness = buttonExpressiveness.safeClamp(0f, 1.5f, 1.3f),
            navDestinations = safeNav,
            startDestination = safeStart,
            activePresetId = activePresetId.trim().ifEmpty { DEFAULT_PRESET_ID },
            customPresets = customPresets.take(MAX_CUSTOM_PRESETS)
        )
    }

    /**
     * Resolves effective runtime styling tokens.
     * When [simpleMode] is true, overrides motion/expressiveness/gradients to calm flat defaults
     * WITHOUT modifying the user's saved slider values.
     */
    fun resolveEffectiveStyle(): EffectiveUiStyle {
        val clean = sanitized()
        return if (clean.simpleMode) {
            EffectiveUiStyle(
                simpleMode = true,
                backgroundStyle = BackgroundStyle.SOLID,
                rpgPixelShapesEnabled = false,
                borderStyle = BorderStyle.HAIRLINE,
                borderWidthDp = 1f,
                cardCornerRadiusDp = 14f,
                segmentedListEnabled = false,
                contentPaddingDp = clean.contentPaddingDp.coerceAtMost(18f),
                itemGapDp = 8f,
                maxContentWidthDp = clean.maxContentWidthDp,
                tabletColumns = clean.tabletColumns.coerceAtMost(2),
                vibrancy = 0.82f,
                stippleOpacity = 0.08f,
                gradientSpeed = 0f,
                fontMood = clean.fontMood,
                fontScale = clean.fontScale,
                motionScale = 0.15f,
                buttonExpressiveness = 0.0f,
                hapticsEnabled = clean.hapticsEnabled,
                navChromeStyle = NavChromeStyle.DOCKED_BAR,
                navLabelMode = NavLabelMode.ALWAYS
            )
        } else {
            EffectiveUiStyle(
                simpleMode = false,
                backgroundStyle = clean.backgroundStyle,
                rpgPixelShapesEnabled = clean.rpgPixelShapesEnabled,
                borderStyle = clean.borderStyle,
                borderWidthDp = if (clean.borderStyle == BorderStyle.NONE) 0f else clean.borderWidthDp,
                cardCornerRadiusDp = clean.cardCornerRadiusDp,
                segmentedListEnabled = clean.segmentedListEnabled,
                contentPaddingDp = clean.contentPaddingDp,
                itemGapDp = clean.itemGapDp,
                maxContentWidthDp = clean.maxContentWidthDp,
                tabletColumns = clean.tabletColumns,
                vibrancy = clean.vibrancy,
                stippleOpacity = clean.stippleOpacity,
                gradientSpeed = clean.gradientSpeed,
                fontMood = clean.fontMood,
                fontScale = clean.fontScale,
                motionScale = clean.motionScale,
                buttonExpressiveness = clean.buttonExpressiveness,
                hapticsEnabled = clean.hapticsEnabled,
                navChromeStyle = clean.navChromeStyle,
                navLabelMode = clean.navLabelMode
            )
        }
    }

    /** Maps cleanly back to Slice 0–4 legacy ThemeMode for backward compatibility. */
    fun toLegacyThemeMode(): ThemeMode = when (paletteMode) {
        ThemePaletteMode.AMOLED_DARK -> ThemeMode.AMOLED_DARK
        ThemePaletteMode.WARM_PAPER -> ThemeMode.WARM_PAPER
        ThemePaletteMode.SYSTEM,
        ThemePaletteMode.DYNAMIC_WALLPAPER -> ThemeMode.SYSTEM
        ThemePaletteMode.CUSTOM_DIY,
        ThemePaletteMode.BOSS_UNLOCKED ->
            if (ThemeRerollEngine.relativeLuminance(backgroundHex) < 0.35) ThemeMode.AMOLED_DARK
            else ThemeMode.WARM_PAPER
    }

    fun withoutNestedPresets(): HabitatUiConfig = copy(customPresets = emptyList())

    /**
     * Resets ONLY UI theme, layout, motion, chrome, navigation, and custom presets back to
     * defaults while optionally preserving real earned [unlockedBossThemeIds].
     * Never touches Room DB, backups, module toggles, or API keys.
     */
    fun withUiAndNavResetToDefaults(
        preserveUnlockedBossThemes: Boolean = true
    ): HabitatUiConfig = HabitatUiConfig(
        schemaVersion = CURRENT_SCHEMA_VERSION,
        uiShellVersion = CURRENT_UI_SHELL_VERSION,
        unlockedBossThemeIds = if (preserveUnlockedBossThemes) unlockedBossThemeIds else emptySet()
    ).sanitized()

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val LEGACY_UI_SHELL_VERSION: Int = 1
        const val CURRENT_UI_SHELL_VERSION: Int = 2
        const val DEFAULT_PRESET_ID: String = "m3e_cranked"
        const val MAX_CUSTOM_PRESETS: Int = 24

        const val DEFAULT_ACCENT_HEX: Long = 0xFFE0B85AL
        const val DEFAULT_SECONDARY_HEX: Long = 0xFF5CA87BL
        const val DEFAULT_BACKGROUND_HEX: Long = 0xFF000000L
        const val DEFAULT_SURFACE_HEX: Long = 0xFF121212L

        val DEFAULT_NAV_DESTINATIONS: List<UiDestinationId> = listOf(
            UiDestinationId.TODAY,
            UiDestinationId.PULSE,
            UiDestinationId.HUB
        )

        fun ensureOpaqueArgb(value: Long): Long = (value and 0x00FFFFFFL) or 0xFF000000L

        private fun Float.safeClamp(min: Float, max: Float, fallback: Float): Float =
            if (isNaN() || isInfinite()) fallback else coerceIn(min, max)
    }
}
