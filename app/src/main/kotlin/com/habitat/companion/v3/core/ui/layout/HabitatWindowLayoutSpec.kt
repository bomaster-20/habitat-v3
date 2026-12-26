package com.habitat.companion.v3.core.ui.layout

import com.habitat.companion.v3.core.design.theme.HabitatAdaptiveBreakpoints
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass

/**
 * Semantic width-cap roles preventing wide 12.1-inch tablets (Honor Pad 10) from stretching
 * narrow single-focus content (Gambling, Wrapped posters, forms) into unreadable strips.
 */
enum class HabitatContentRole {
    STANDARD_FEED,
    DETAIL_PANE,
    GAMBLING_CARD,
    WRAPPED_POSTER,
    MULTI_PANE_WORKSPACE
}

/**
 * Canonical navigation chrome mode resolved from container width class and auto-hide rules.
 */
enum class HabitatChromeMode {
    HIDDEN,
    BOTTOM_BAR,
    NAVIGATION_RAIL
}

/**
 * Safe pane layout decision for single-column phones/split-screens vs. side-by-side tablets.
 */
sealed interface HabitatPaneAllocation {
    data object SinglePane : HabitatPaneAllocation
    data class TwoPane(
        val primaryWeight: Float,
        val secondaryWeight: Float,
        val gutterDp: Int
    ) : HabitatPaneAllocation
}

/**
 * Container-measured viewport metrics derived purely from `BoxWithConstraints` dimensions.
 */
data class HabitatWindowMetrics(
    val widthDp: Int,
    val heightDp: Int,
    val widthClass: HabitatWindowSizeClass,
    val isShortHeight: Boolean
)

/**
 * Crisp integer-scale verification result for the 11×9 stone-brick dungeon room canvas.
 */
data class RoomCanvasScaleCheck(
    val cols: Int,
    val rows: Int,
    val tilePx: Int,
    val integerScale: Int,
    val drawnWidthPx: Int,
    val drawnHeightPx: Int,
    val fitsWidth: Boolean,
    val fitsHeight: Boolean
) {
    val fitsCleanly: Boolean get() = integerScale >= 1 && fitsWidth && fitsHeight
}

/**
 * Pure-Kotlin Wave 12H responsive layout specification for phone (Samsung Galaxy S21 FE)
 * and tablet (Honor Pad 10 PaperMatte portrait, split-screen, and landscape).
 *
 * ZERO `android.*` imports — unit-testable directly on the JVM without Robolectric.
 */
object HabitatWindowLayoutSpec {

    const val SHORT_HEIGHT_THRESHOLD_DP: Int = 480
    const val DEFAULT_GUTTER_DP: Int = 16

    const val MAX_GAMBLING_WIDTH_DP: Int = 560
    const val MAX_WRAPPED_POSTER_WIDTH_DP: Int = 540
    const val MAX_DETAIL_PANE_WIDTH_DP: Int = 720
    const val MAX_STANDARD_FEED_WIDTH_DP: Int = 960

    const val DEFAULT_ROOM_COLS: Int = 11
    const val DEFAULT_ROOM_ROWS: Int = 9
    const val DEFAULT_TILE_PX: Int = 16

    fun resolveMetrics(widthDp: Int, heightDp: Int): HabitatWindowMetrics {
        val safeW = widthDp.coerceAtLeast(0)
        val safeH = heightDp.coerceAtLeast(0)
        return HabitatWindowMetrics(
            widthDp = safeW,
            heightDp = safeH,
            widthClass = HabitatAdaptiveBreakpoints.resolveWindowSizeClass(safeW),
            isShortHeight = safeH in 1 until SHORT_HEIGHT_THRESHOLD_DP
        )
    }

    /**
     * Resolves `SinglePane` vs. `TwoPane`. Avoids cramming side-by-side panes on narrow split
     * screens or phone landscape (`isShortHeight == true`).
     */
    fun computePaneLayout(
        widthDp: Int,
        heightDp: Int,
        primaryWeight: Float = 0.44f,
        secondaryWeight: Float = 0.56f,
        gutterDp: Int = DEFAULT_GUTTER_DP,
        enableOnMedium: Boolean = false
    ): HabitatPaneAllocation {
        val metrics = resolveMetrics(widthDp, heightDp)
        val allowTwoPane = when (metrics.widthClass) {
            HabitatWindowSizeClass.EXPANDED -> true
            HabitatWindowSizeClass.MEDIUM -> enableOnMedium && !metrics.isShortHeight && metrics.widthDp >= 700
            HabitatWindowSizeClass.COMPACT -> false
        }
        if (!allowTwoPane) return HabitatPaneAllocation.SinglePane

        val safePrimary = primaryWeight.takeIf { it.isFinite() && it > 0f } ?: 0.5f
        val safeSecondary = secondaryWeight.takeIf { it.isFinite() && it > 0f } ?: 0.5f
        return HabitatPaneAllocation.TwoPane(
            primaryWeight = safePrimary,
            secondaryWeight = safeSecondary,
            gutterDp = gutterDp.coerceIn(8, 32)
        )
    }

    /**
     * Computes a safe grid column count in `1..maxColumns` without overflowing narrow viewports.
     */
    fun resolveGridColumns(
        widthDp: Int,
        minCardWidthDp: Int = 260,
        maxColumns: Int = 3
    ): Int {
        val safeMax = maxColumns.coerceIn(1, 4)
        if (widthDp <= 0 || minCardWidthDp <= 0) return 1
        val raw = widthDp / minCardWidthDp
        return raw.coerceIn(1, safeMax)
    }

    /**
     * Returns the recommended readable max width in dp, or `null` when a multi-pane workspace
     * should consume the full available width.
     */
    fun resolveReadableMaxWidthDp(
        widthClass: HabitatWindowSizeClass,
        contentRole: HabitatContentRole
    ): Int? = when (contentRole) {
        HabitatContentRole.GAMBLING_CARD -> MAX_GAMBLING_WIDTH_DP
        HabitatContentRole.WRAPPED_POSTER -> MAX_WRAPPED_POSTER_WIDTH_DP
        HabitatContentRole.DETAIL_PANE -> MAX_DETAIL_PANE_WIDTH_DP
        HabitatContentRole.STANDARD_FEED -> when (widthClass) {
            HabitatWindowSizeClass.COMPACT -> null
            HabitatWindowSizeClass.MEDIUM -> 800
            HabitatWindowSizeClass.EXPANDED -> MAX_STANDARD_FEED_WIDTH_DP
        }
        HabitatContentRole.MULTI_PANE_WORKSPACE -> null
    }

    /**
     * Auto-hide chrome always wins across all three width classes.
     */
    fun resolveChromeMode(
        widthClass: HabitatWindowSizeClass,
        autoHideActive: Boolean
    ): HabitatChromeMode = when {
        autoHideActive -> HabitatChromeMode.HIDDEN
        HabitatAdaptiveBreakpoints.useNavigationRail(widthClass) -> HabitatChromeMode.NAVIGATION_RAIL
        else -> HabitatChromeMode.BOTTOM_BAR
    }

    /**
     * Collapses the side rail to compact width (`80.dp`) on `MEDIUM` portrait / split-screen
     * windows so primary content keeps maximum horizontal room.
     */
    fun shouldCollapseNavRail(
        widthClass: HabitatWindowSizeClass,
        labelModeAllowsExpanded: Boolean
    ): Boolean = !labelModeAllowsExpanded || widthClass == HabitatWindowSizeClass.MEDIUM

    /**
     * Verifies that the pixel dungeon room (`11×9` × `16px`) renders at a crisp integer scale
     * `>= 1` inside the given pixel bounds without clipping horizontally or vertically.
     */
    fun computeRoomCanvasScaleCheck(
        availableWidthPx: Int,
        availableHeightPx: Int,
        cols: Int = DEFAULT_ROOM_COLS,
        rows: Int = DEFAULT_ROOM_ROWS,
        tilePx: Int = DEFAULT_TILE_PX
    ): RoomCanvasScaleCheck {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val safeTile = tilePx.coerceAtLeast(1)
        val baseW = safeCols * safeTile
        val baseH = safeRows * safeTile
        val scaleW = if (availableWidthPx > 0) availableWidthPx / baseW else 0
        val scaleH = if (availableHeightPx > 0) availableHeightPx / baseH else 0
        val integerScale = minOf(scaleW, scaleH).coerceAtLeast(1)
        val drawnW = baseW * integerScale
        val drawnH = baseH * integerScale
        return RoomCanvasScaleCheck(
            cols = safeCols,
            rows = safeRows,
            tilePx = safeTile,
            integerScale = integerScale,
            drawnWidthPx = drawnW,
            drawnHeightPx = drawnH,
            fitsWidth = availableWidthPx >= drawnW,
            fitsHeight = availableHeightPx >= drawnH
        )
    }

    /**
     * Resolves the effective max width for a route, honoring the user's customized
     * `maxContentWidthDp` slider on `STANDARD_FEED` while keeping `MULTI_PANE_WORKSPACE`
     * unclamped (`null`) on wide tablets.
     */
    fun resolveRouteMaxWidthDp(
        widthClass: HabitatWindowSizeClass,
        contentRole: HabitatContentRole,
        userMaxContentWidthDp: Int
    ): Int? = when (contentRole) {
        HabitatContentRole.MULTI_PANE_WORKSPACE -> null
        HabitatContentRole.GAMBLING_CARD -> MAX_GAMBLING_WIDTH_DP
        HabitatContentRole.WRAPPED_POSTER -> MAX_WRAPPED_POSTER_WIDTH_DP
        HabitatContentRole.DETAIL_PANE -> MAX_DETAIL_PANE_WIDTH_DP
        HabitatContentRole.STANDARD_FEED -> when (widthClass) {
            HabitatWindowSizeClass.COMPACT -> null
            HabitatWindowSizeClass.MEDIUM,
            HabitatWindowSizeClass.EXPANDED -> userMaxContentWidthDp.coerceIn(480, 1200)
        }
    }

    /**
     * Route-to-content-role lookup keeping single-focus cards readable while letting true
     * multi-pane workspaces fill `EXPANDED` tablet canvases.
     */
    fun contentRoleForRoute(routeKey: String): HabitatContentRole = when (routeKey) {
        "GAMBLING_OVERLAY" -> HabitatContentRole.GAMBLING_CARD
        "HUB",
        "JOURNEY",
        "BOSSES_OVERLAY",
        "COMBAT_ARENA_OVERLAY",
        "SKILL_TREE_OVERLAY",
        "SHOP_FORGE_OVERLAY",
        "WRAPPED_OVERLAY",
        "WRAPPED_YEARLY_OVERLAY",
        "SYNERGY_DISCOVERY_OVERLAY" -> HabitatContentRole.MULTI_PANE_WORKSPACE
        else -> HabitatContentRole.STANDARD_FEED
    }
}
