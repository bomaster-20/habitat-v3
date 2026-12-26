package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatAdaptiveBreakpoints
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass

/**
 * Container-measured adaptive shell switching cleanly between:
 * - [HabitatWindowSizeClass.COMPACT] (`< 600 dp`): phone single-axis view + bottom [floatingBar] slot.
 * - [HabitatWindowSizeClass.MEDIUM] (`600..839 dp`): side [navigationRail] + bounded reading width.
 * - [HabitatWindowSizeClass.EXPANDED] (`>= 840 dp`, e.g. 11-inch tablet): side [navigationRail]
 *   + optional 2-pane split with [supportingPane].
 *
 * Uses `BoxWithConstraints` rather than `LocalConfiguration.current` so multi-window and
 * foldable transitions adapt fluidly without stale dimensions.
 */
@Composable
fun HabitatAdaptiveScaffold(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.background,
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
                            .padding(horizontal = HabitatSpacing.OneAxisHorizontal)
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
