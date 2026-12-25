package com.habitat.companion.v3.core.domain.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleModeOverrideTest {

    @Test
    fun simpleMode_flattensEffectiveTokensWithoutMutatingSavedSliders() {
        val saved = HabitatUiConfig(
            simpleMode = true,
            backgroundStyle = BackgroundStyle.ANIMATED_LIQUID_GRADIENT,
            rpgPixelShapesEnabled = true,
            segmentedListEnabled = true,
            borderStyle = BorderStyle.ACCENT,
            borderWidthDp = 2.5f,
            cardCornerRadiusDp = 26f,
            stippleOpacity = 0.85f,
            gradientSpeed = 1.8f,
            motionScale = 1.45f,
            buttonExpressiveness = 1.5f,
            navChromeStyle = NavChromeStyle.FLOATING_PILL,
            navLabelMode = NavLabelMode.ICON_ONLY
        )

        val effective = saved.resolveEffectiveStyle()
        assertTrue(effective.simpleMode)
        assertEquals(BackgroundStyle.SOLID, effective.backgroundStyle)
        assertFalse(effective.rpgPixelShapesEnabled)
        assertFalse(effective.segmentedListEnabled)
        assertEquals(0.15f, effective.motionScale, 0.001f)
        assertEquals(0.0f, effective.buttonExpressiveness, 0.001f)
        assertEquals(0f, effective.gradientSpeed, 0.001f)
        assertEquals(NavChromeStyle.DOCKED_BAR, effective.navChromeStyle)
        assertEquals(NavLabelMode.ALWAYS, effective.navLabelMode)

        // Saved user sliders remain completely untouched!
        assertEquals(1.45f, saved.motionScale, 0.001f)
        assertEquals(1.5f, saved.buttonExpressiveness, 0.001f)
        assertEquals(26f, saved.cardCornerRadiusDp, 0.001f)
        assertEquals(BackgroundStyle.ANIMATED_LIQUID_GRADIENT, saved.backgroundStyle)
        assertEquals(NavChromeStyle.FLOATING_PILL, saved.navChromeStyle)

        // Turning Simple Mode back OFF immediately restores saved values
        val restored = saved.copy(simpleMode = false).resolveEffectiveStyle()
        assertFalse(restored.simpleMode)
        assertEquals(1.45f, restored.motionScale, 0.001f)
        assertEquals(1.5f, restored.buttonExpressiveness, 0.001f)
        assertEquals(BackgroundStyle.ANIMATED_LIQUID_GRADIENT, restored.backgroundStyle)
        assertEquals(NavChromeStyle.FLOATING_PILL, restored.navChromeStyle)
    }
}
