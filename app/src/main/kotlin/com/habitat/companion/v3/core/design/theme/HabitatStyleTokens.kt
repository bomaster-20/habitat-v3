package com.habitat.companion.v3.core.design.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.BorderStyle
import com.habitat.companion.v3.core.domain.ui.FontMood
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavLabelMode

/**
 * Central visual & kinematic customization seam (ADR-0007, Slice 5A).
 * Driven directly from HabitatUiConfig.resolveEffectiveStyle() so Simple Mode
 * flattens runtime tokens without mutating the user's saved sliders.
 */
@Immutable
data class HabitatStyleTokens(
    val simpleMode: Boolean = false,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.SOLID,
    val rpgPixelShapesEnabled: Boolean = false,
    val borderStyle: BorderStyle = BorderStyle.HAIRLINE,
    val borderWidthDp: Dp = 1.dp,
    val cardCornerRadiusDp: Dp = 22.dp,
    val segmentedListEnabled: Boolean = true,
    val contentPaddingDp: Dp = 16.dp,
    val itemGapDp: Dp = 10.dp,
    val maxContentWidthDp: Dp = 720.dp,
    val tabletColumns: Int = 2,
    val vibrancy: Float = 1.15f,
    val stippleOpacity: Float = 0.35f,
    val gradientSpeed: Float = 0.8f,
    val fontMood: FontMood = FontMood.SYSTEM,
    val fontScale: Float = 1.0f,
    val motionScale: Float = 1.25f,
    val buttonExpressiveness: Float = 1.3f,
    val hapticsEnabled: Boolean = true,
    val navChromeStyle: NavChromeStyle = NavChromeStyle.FLOATING_PILL,
    val navLabelMode: NavLabelMode = NavLabelMode.SELECTED_ONLY
) {
    /**
     * Returns either a crisp RPG-inspired chamfered CutCornerShape or a smooth RoundedCornerShape
     * scaled by [cardCornerRadiusDp].
     */
    fun cardShape(radiusOverride: Dp = cardCornerRadiusDp): Shape {
        val safe = radiusOverride.coerceAtLeast(0.dp)
        return if (rpgPixelShapesEnabled) {
            CutCornerShape((safe * 0.45f).coerceAtMost(10.dp))
        } else {
            RoundedCornerShape(safe)
        }
    }

    fun buttonShape(cornerRadius: Dp = (cardCornerRadiusDp * 0.72f).coerceIn(4.dp, 24.dp)): Shape =
        if (rpgPixelShapesEnabled) {
            CutCornerShape((cornerRadius * 0.4f).coerceAtMost(8.dp))
        } else {
            RoundedCornerShape(cornerRadius)
        }

    fun borderStroke(defaultBorder: Color, accentBorder: Color = defaultBorder): BorderStroke? = when (borderStyle) {
        BorderStyle.NONE -> null
        BorderStyle.HAIRLINE -> if (borderWidthDp > 0.dp) BorderStroke(borderWidthDp, defaultBorder) else null
        BorderStyle.ACCENT -> if (borderWidthDp > 0.dp) BorderStroke(borderWidthDp, accentBorder.copy(alpha = 0.65f)) else null
    }

    fun shellCardRadius(): Dp =
        if (simpleMode) 14.dp else cardCornerRadiusDp.coerceIn(16.dp, 28.dp)

    fun shellHeaderRadius(): Dp =
        if (simpleMode) 18.dp else (cardCornerRadiusDp + 4.dp).coerceIn(20.dp, 32.dp)

    fun segmentedCornerShape(index: Int, count: Int): Shape {
        val outer = shellCardRadius()
        val inner = if (!segmentedListEnabled || simpleMode || count <= 1) outer else 6.dp
        val top = if (index <= 0) outer else inner
        val bottom = if (index >= count - 1) outer else inner
        return if (rpgPixelShapesEnabled) {
            CutCornerShape(
                topStart = (top * 0.45f).coerceAtMost(10.dp),
                topEnd = (top * 0.45f).coerceAtMost(10.dp),
                bottomEnd = (bottom * 0.45f).coerceAtMost(10.dp),
                bottomStart = (bottom * 0.45f).coerceAtMost(10.dp)
            )
        } else {
            RoundedCornerShape(
                topStart = top,
                topEnd = top,
                bottomEnd = bottom,
                bottomStart = bottom
            )
        }
    }

    companion object {
        fun fromConfig(config: HabitatUiConfig): HabitatStyleTokens {
            val eff = config.resolveEffectiveStyle()
            return HabitatStyleTokens(
                simpleMode = eff.simpleMode,
                backgroundStyle = eff.backgroundStyle,
                rpgPixelShapesEnabled = eff.rpgPixelShapesEnabled,
                borderStyle = eff.borderStyle,
                borderWidthDp = eff.borderWidthDp.dp,
                cardCornerRadiusDp = eff.cardCornerRadiusDp.dp,
                segmentedListEnabled = eff.segmentedListEnabled,
                contentPaddingDp = eff.contentPaddingDp.dp,
                itemGapDp = eff.itemGapDp.dp,
                maxContentWidthDp = eff.maxContentWidthDp.dp,
                tabletColumns = eff.tabletColumns,
                vibrancy = eff.vibrancy,
                stippleOpacity = eff.stippleOpacity,
                gradientSpeed = eff.gradientSpeed,
                fontMood = eff.fontMood,
                fontScale = eff.fontScale,
                motionScale = eff.motionScale,
                buttonExpressiveness = eff.buttonExpressiveness,
                hapticsEnabled = eff.hapticsEnabled,
                navChromeStyle = eff.navChromeStyle,
                navLabelMode = eff.navLabelMode
            )
        }
    }
}

val LocalHabitatStyleTokens = staticCompositionLocalOf { HabitatStyleTokens() }
