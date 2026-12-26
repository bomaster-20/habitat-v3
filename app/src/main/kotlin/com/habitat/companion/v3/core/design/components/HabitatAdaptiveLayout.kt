package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatAdaptiveBreakpoints
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.ui.layout.HabitatPaneAllocation
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.layout.HabitatWindowMetrics

/**
 * Container-measured adaptive shell switching cleanly between:
 * - [HabitatWindowSizeClass.COMPACT] (`< 600 dp`): phone single-axis view + bottom [floatingBar] slot.
 * - [HabitatWindowSizeClass.MEDIUM] (`600..839 dp`): side [navigationRail] + bounded reading width.
 * - [HabitatWindowSizeClass.EXPANDED] (`>= 840 dp`, e.g. 11-inch tablet): side [navigationRail]
 *   + optional 2-pane split with [supportingPane] or full-width multi-pane child when
 *   [allowFullWidthContent] is `true`.
 *
 * Uses `BoxWithConstraints` rather than `LocalConfiguration.current` so multi-window and
 * foldable transitions adapt fluidly without stale dimensions.
 */
@Composable
fun HabitatAdaptiveScaffold(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
    allowFullWidthContent: Boolean = false,
    floatingBar: @Composable () -> Unit = {},
    navigationRail: @Composable () -> Unit = {},
    supportingPane: (@Composable () -> Unit)? = null,
    content: @Composable (HabitatWindowSizeClass) -> Unit
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val sizeClass = HabitatAdaptiveBreakpoints.resolveWindowSizeClass(maxWidth.value.toInt())
            val showRail = HabitatAdaptiveBreakpoints.useNavigationRail(sizeClass)
            val showTwoPane = HabitatAdaptiveBreakpoints.useTwoPane(sizeClass) && supportingPane != null

            if (showRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    navigationRail()
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    if (showTwoPane) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight()
                                    .padding(horizontal = HabitatSpacing.OneAxisHorizontal)
                            ) {
                                content(sizeClass)
                            }
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Box(
                                modifier = Modifier
                                    .weight(0.85f)
                                    .widthIn(min = HabitatSpacing.TwoPaneDetailMinWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = HabitatSpacing.OneAxisHorizontal)
                            ) {
                                supportingPane.invoke()
                            }
                        }
                    } else if (allowFullWidthContent) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            content(sizeClass)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = HabitatSpacing.MaxReadingWidth)
                                    .padding(horizontal = HabitatSpacing.OneAxisHorizontal)
                            ) {
                                content(sizeClass)
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = if (allowFullWidthContent) 0.dp else HabitatSpacing.OneAxisHorizontal)
                    ) {
                        content(sizeClass)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        floatingBar()
                    }
                }
            }
        }
    }
}

/**
 * Container-measured two-pane layout splitting cleanly on `EXPANDED` (or opt-in `MEDIUM` when
 * wide enough and not short-height), falling back seamlessly to a single column on phones.
 */
@Composable
fun HabitatTwoPaneLayout(
    metrics: HabitatWindowMetrics,
    primaryWeight: Float = 0.44f,
    secondaryWeight: Float = 0.56f,
    gutterDp: Dp = HabitatSpacing.Lg,
    enableOnMedium: Boolean = false,
    modifier: Modifier = Modifier,
    primary: @Composable (Modifier) -> Unit,
    secondary: @Composable (Modifier) -> Unit
) {
    val allocation = HabitatWindowLayoutSpec.computePaneLayout(
        widthDp = metrics.widthDp,
        heightDp = metrics.heightDp,
        primaryWeight = primaryWeight,
        secondaryWeight = secondaryWeight,
        gutterDp = gutterDp.value.toInt(),
        enableOnMedium = enableOnMedium
    )
    when (allocation) {
        is HabitatPaneAllocation.TwoPane -> {
            Row(
                modifier = modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(allocation.gutterDp.dp),
                verticalAlignment = Alignment.Top
            ) {
                primary(
                    Modifier
                        .weight(allocation.primaryWeight)
                        .fillMaxHeight()
                )
                secondary(
                    Modifier
                        .weight(allocation.secondaryWeight)
                        .fillMaxHeight()
                )
            }
        }
        HabitatPaneAllocation.SinglePane -> {
            Column(modifier = modifier.fillMaxWidth()) {
                primary(Modifier.fillMaxWidth())
                secondary(Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Centers content within an optional maximum readable width so wide tablets stay calm and crisp.
 */
@Composable
fun HabitatReadableContainer(
    maxWidthDp: Dp?,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = horizontalAlignment
    ) {
        Box(
            modifier = if (maxWidthDp != null) {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidthDp)
            } else {
                Modifier.fillMaxWidth()
            }
        ) {
            content()
        }
    }
}

/**
 * Non-nested multi-column card grid preserving `LocalHabitatCardNestingDepth` safety.
 */
@Composable
fun <T> HabitatResponsiveCardGrid(
    items: List<T>,
    columns: Int,
    horizontalSpacing: Dp = HabitatSpacing.Md,
    verticalSpacing: Dp = HabitatSpacing.Md,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T, Modifier) -> Unit
) {
    val safeCols = columns.coerceIn(1, 4)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
    ) {
        items.chunked(safeCols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalAlignment = Alignment.Top
            ) {
                rowItems.forEach { item ->
                    itemContent(item, Modifier.weight(1f))
                }
                repeat(safeCols - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

