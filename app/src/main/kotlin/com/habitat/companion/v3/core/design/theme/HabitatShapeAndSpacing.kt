package com.habitat.companion.v3.core.design.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Canonical 4/8/12/16/20/24/32 dp spacing grid supporting one-axis section layouts
 * and generous whitespace grouping instead of double-nested bordered cards.
 */
object HabitatSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 20.dp
    val Xxl: Dp = 24.dp
    val Xxxl: Dp = 32.dp

    val OneAxisHorizontal: Dp = Lg
    val SectionGap: Dp = Xxl
    val InternalGroupGap: Dp = Md
    val MaxReadingWidth: Dp = 680.dp
    val TwoPaneDetailMinWidth: Dp = 360.dp
}

/**
 * Accessibility-safe minimum touch target constants enforced across Wave 12A primitives.
 */
object HabitatTouchTargets {
    val Minimum: Dp = 48.dp
    val PrimaryThumbCta: Dp = 56.dp
    val FloatingNavBarHeight: Dp = 64.dp
    val QuickActionSlot: Dp = 56.dp
    val DragHandleWidth: Dp = 36.dp
    val DragHandleHeight: Dp = 4.dp
}

/**
 * Expressive corner-radius & shape tokens complementing `HabitatStyleTokens`.
 */
@Immutable
object HabitatShapeTokens {
    val CompactRadius: Dp = 8.dp
    val ChipRadius: Dp = 12.dp
    val ControlRadius: Dp = 16.dp
    val CardRadius: Dp = 20.dp
    val SheetRadius: Dp = 28.dp
    val FloatingNavRadius: Dp = 32.dp

    val Compact: Shape = RoundedCornerShape(CompactRadius)
    val Chip: Shape = RoundedCornerShape(ChipRadius)
    val Control: Shape = RoundedCornerShape(ControlRadius)
    val Card: Shape = RoundedCornerShape(CardRadius)
    val SheetTop: Shape = RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
    val Pill: Shape = RoundedCornerShape(percent = 50)
    val FloatingNav: Shape = RoundedCornerShape(FloatingNavRadius)

    /**
     * Switches cleanly between rounded expressive geometry and chamfered RPG card geometry.
     */
    fun shapeFor(radius: Dp, pixelShapesEnabled: Boolean): Shape {
        val safe = radius.coerceAtLeast(0.dp)
        return if (pixelShapesEnabled) {
            CutCornerShape((safe * 0.42f).coerceAtMost(10.dp))
        } else {
            RoundedCornerShape(safe)
        }
    }
}

/**
 * Mobile-first readability helpers for Wave 12A typography.
 * Reuses `SpaceGroteskFontFamily`, `InterFontFamily`, and `JetBrainsMonoFontFamily`
 * already bundled locally inside `HabitatTypography.kt`.
 */
object HabitatTypeScale {
    val BaseBodySize = 15.sp
    val ComfortableBodySize = 16.sp
    val BaseBodyLineHeight = 22.sp
    val ComfortableBodyLineHeight = 24.sp

    /**
     * Forces tabular numerals (`tnum`) for jitter-free timers, XP, Gold, and minor-unit finance totals.
     */
    fun numeric(style: TextStyle): TextStyle = style.copy(fontFeatureSettings = "tnum")
}
