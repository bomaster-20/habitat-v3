package com.habitat.companion.v3.core.design.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.domain.ui.FontMood

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

/**
 * Applies tabular numerals ("tnum") for jitter-free KPIs, clocks, and timers.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

fun habitatTypographyFor(mood: FontMood, scale: Float = 1.0f): Typography {
    val s = scale.coerceIn(0.85f, 1.25f)
    val displayFamily: FontFamily
    val bodyFamily: FontFamily
    val labelFamily: FontFamily
    val displayTracking: Float

    when (mood) {
        FontMood.SYSTEM -> {
            displayFamily = SpaceGroteskFontFamily
            bodyFamily = InterFontFamily
            labelFamily = JetBrainsMonoFontFamily
            displayTracking = -0.5f
        }
        FontMood.GEOMETRIC -> {
            displayFamily = SpaceGroteskFontFamily
            bodyFamily = SpaceGroteskFontFamily
            labelFamily = SpaceGroteskFontFamily
            displayTracking = -0.2f
        }
        FontMood.MONO_ACCENT -> {
            displayFamily = JetBrainsMonoFontFamily
            bodyFamily = InterFontFamily
            labelFamily = JetBrainsMonoFontFamily
            displayTracking = -0.6f
        }
    }

    return Typography(
        displaySmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * s).sp,
            lineHeight = (36f * s).sp,
            letterSpacing = displayTracking.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (24f * s).sp,
            lineHeight = (30f * s).sp,
            letterSpacing = (displayTracking * 0.5f).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * s).sp,
            lineHeight = (26f * s).sp
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * s).sp,
            lineHeight = (24f * s).sp
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15f * s).sp,
            lineHeight = (21f * s).sp
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13f * s).sp,
            lineHeight = (18f * s).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * s).sp,
            lineHeight = (22f * s).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13f * s).sp,
            lineHeight = (19f * s).sp
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * s).sp,
            lineHeight = (17f * s).sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13f * s).sp,
            lineHeight = (18f * s).sp,
            letterSpacing = 0.1.sp
        ),
        labelMedium = TextStyle(
            fontFamily = labelFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * s).sp,
            lineHeight = (15f * s).sp,
            letterSpacing = 0.3.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = labelFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (10f * s).sp,
            lineHeight = (13f * s).sp,
            letterSpacing = 0.3.sp,
            fontFeatureSettings = "tnum"
        )
    )
}

val HabitatTypography = habitatTypographyFor(FontMood.SYSTEM, 1.0f)
