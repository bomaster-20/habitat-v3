package com.habitat.companion.v3.feature.rpg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatTwoPaneLayout
import com.habitat.companion.v3.core.ui.layout.HabitatPaneAllocation
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec

/**
 * Wave 12H container-measured layout shell for `JourneyScreen`.
 * - `COMPACT` / `MEDIUM` / short-height landscape: single scrollable `LazyColumn` (zero change).
 * - `EXPANDED` (Honor Pad 10 landscape): `0.44f` left Town Sunlight hub pane and `0.56f` right
 *   Torchstone Cavern / Skill Tree / Relics pane, each independently scrollable.
 */
@Composable
internal fun JourneyAdaptiveLayout(
    contentPaddingDp: Dp,
    itemGapDp: Dp,
    modifier: Modifier = Modifier,
    leftPaneItems: LazyListScope.() -> Unit,
    rightPaneItems: LazyListScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val metrics = remember(maxWidth, maxHeight) {
            HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
        }
        val allocation = remember(metrics) {
            HabitatWindowLayoutSpec.computePaneLayout(
                widthDp = metrics.widthDp,
                heightDp = metrics.heightDp,
                primaryWeight = 0.44f,
                secondaryWeight = 0.56f
            )
        }
        when (allocation) {
            is HabitatPaneAllocation.TwoPane -> {
                HabitatTwoPaneLayout(
                    metrics = metrics,
                    primaryWeight = allocation.primaryWeight,
                    secondaryWeight = allocation.secondaryWeight,
                    gutterDp = allocation.gutterDp.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = contentPaddingDp)
                        .testTag("journey_screen"),
                    primary = { paneMod ->
                        LazyColumn(
                            modifier = paneMod.testTag("journey_left_pane"),
                            contentPadding = PaddingValues(top = contentPaddingDp, bottom = contentPaddingDp + 32.dp),
                            verticalArrangement = Arrangement.spacedBy(itemGapDp + 4.dp),
                            content = leftPaneItems
                        )
                    },
                    secondary = { paneMod ->
                        LazyColumn(
                            modifier = paneMod.testTag("journey_right_pane"),
                            contentPadding = PaddingValues(top = contentPaddingDp, bottom = contentPaddingDp + 32.dp),
                            verticalArrangement = Arrangement.spacedBy(itemGapDp + 4.dp),
                            content = rightPaneItems
                        )
                    }
                )
            }
            HabitatPaneAllocation.SinglePane -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("journey_screen"),
                    contentPadding = PaddingValues(
                        start = contentPaddingDp,
                        end = contentPaddingDp,
                        top = contentPaddingDp,
                        bottom = contentPaddingDp + 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(itemGapDp + 4.dp)
                ) {
                    leftPaneItems()
                    rightPaneItems()
                }
            }
        }
    }
}
