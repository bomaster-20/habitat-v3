package com.habitat.companion.v3.core.data.ui

import com.habitat.companion.v3.core.domain.ui.BackgroundStyle
import com.habitat.companion.v3.core.domain.ui.BorderStyle
import com.habitat.companion.v3.core.domain.ui.FontMood
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavLabelMode
import com.habitat.companion.v3.core.domain.ui.ThemePaletteMode
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitatUiConfigCodecTest {

    @Test
    fun encodeAndDecodeConfig_roundTripsFullConfiguration() {
        val original = HabitatUiConfig(
            simpleMode = false,
            paletteMode = ThemePaletteMode.CUSTOM_DIY,
            backgroundStyle = BackgroundStyle.ANIMATED_LIQUID_GRADIENT,
            rpgPixelShapesEnabled = true,
            borderStyle = BorderStyle.ACCENT,
            borderWidthDp = 1.5f,
            cardCornerRadiusDp = 18f,
            segmentedListEnabled = true,
            contentPaddingDp = 20f,
            itemGapDp = 12f,
            maxContentWidthDp = 900f,
            tabletColumns = 3,
            vibrancy = 1.3f,
            stippleOpacity = 0.55f,
            gradientSpeed = 1.4f,
            accentHex = 0xFFFF8844L,
            secondaryHex = 0xFF33BB99L,
            backgroundHex = 0xFF0A0A0CL,
            surfaceHex = 0xFF16161AL,
            fontMood = FontMood.MONO_ACCENT,
            fontScale = 1.1f,
            motionScale = 1.35f,
            buttonExpressiveness = 1.4f,
            hapticsEnabled = false,
            navChromeStyle = NavChromeStyle.TABLET_RAIL_AUTO,
            navLabelMode = NavLabelMode.ALWAYS,
            navDestinations = listOf(UiDestinationId.TODAY, UiDestinationId.PULSE, UiDestinationId.JOURNEY, UiDestinationId.HUB),
            startDestination = UiDestinationId.PULSE,
            activePresetId = "custom_test"
        )

        val json = HabitatUiConfigCodec.encodeConfig(original)
        val decoded = HabitatUiConfigCodec.decodeConfig(json).getOrThrow()
        assertEquals(original, decoded)
    }

    @Test
    fun decodeConfig_rejectsPoisonKeysCaseInsensitively() {
        val poisonSamples = listOf(
            """{"schemaVersion":1,"apiKey":"secret"}""",
            """{"schemaVersion":1,"customPresets":[{"id":"1","name":"n","config":{"schemaVersion":1,"accessToken":"abc"}}]}""",
            """{"schemaVersion":1,"Passphrase":"nope"}"""
        )
        for (sample in poisonSamples) {
            val err = (HabitatUiConfigCodec.decodeConfig(sample).exceptionOrNull() as UiConfigException).error
            assertTrue("Expected PoisonKeyDetected for $sample, got $err", err is UiConfigError.PoisonKeyDetected)
        }
    }

    @Test
    fun decodeConfig_rejectsUnknownKeysUnsupportedSchemaAndInvalidHex() {
        val unknown = """{"schemaVersion":1,"unexpectedField":123}"""
        val unknownErr = (HabitatUiConfigCodec.decodeConfig(unknown).exceptionOrNull() as UiConfigException).error
        assertTrue(unknownErr is UiConfigError.MalformedJson)

        val badSchema = """{"schemaVersion":9}"""
        val schemaErr = (HabitatUiConfigCodec.decodeConfig(badSchema).exceptionOrNull() as UiConfigException).error
        assertTrue(schemaErr is UiConfigError.UnsupportedSchemaVersion)

        val badHex = """{"schemaVersion":1,"accentHex":999999999999}"""
        val hexErr = (HabitatUiConfigCodec.decodeConfig(badHex).exceptionOrNull() as UiConfigException).error
        assertTrue(hexErr is UiConfigError.InvalidColorHex)
    }

    @Test
    fun decodeConfig_andPreset_clampOutOfRangeValuesAndStripNestedPresets() {
        val encoded = """{"schemaVersion":1,"borderWidthDp":9.0,"cardCornerRadiusDp":-5.0,"contentPaddingDp":40.0,"motionScale":5.0,"buttonExpressiveness":4.0,"tabletColumns":9,"fontScale":2.5}"""
        val decoded = HabitatUiConfigCodec.decodeConfig(encoded).getOrThrow()
        assertEquals(3f, decoded.borderWidthDp, 0.001f)
        assertEquals(0f, decoded.cardCornerRadiusDp, 0.001f)
        assertEquals(24f, decoded.contentPaddingDp, 0.001f)
        assertEquals(1.5f, decoded.motionScale, 0.001f)
        assertEquals(1.5f, decoded.buttonExpressiveness, 0.001f)
        assertEquals(3, decoded.tabletColumns)
        assertEquals(1.25f, decoded.fontScale, 0.001f)
        assertTrue(UiDestinationId.HUB in decoded.navDestinations)

        val preset = NamedUiPreset("p1", "My Study", decoded)
        val presetJson = HabitatUiConfigCodec.encodePreset(preset)
        val decodedPreset = HabitatUiConfigCodec.decodePreset(presetJson).getOrThrow()
        assertEquals("My Study", decodedPreset.name)
        assertTrue(decodedPreset.config.customPresets.isEmpty())
    }
}
