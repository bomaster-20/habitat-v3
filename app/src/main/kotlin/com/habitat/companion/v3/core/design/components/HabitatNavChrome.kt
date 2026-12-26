@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailItemDefaults
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.ui.NavLabelMode

/**
 * Pure UI descriptor for adaptive navigation destinations, keeping
 * @OptIn(ExperimentalMaterial3ExpressiveApi::class) strictly inside core/design/.
 */
data class HabitatNavItemSpec(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating capsule navigation bar with a kinematic spring sliding active pill.
 * Respects `WindowInsets.navigationBars`, `NavLabelMode`, `hapticsEnabled`, and Simple Mode.
 */
@Composable
fun HabitatFloatingPillNavBar(
    items: List<HabitatNavItemSpec>,
    selectedId: String,
    labelMode: NavLabelMode,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val haptic = LocalHapticFeedback.current
    val safeItems = items.ifEmpty { return }
    val selectedIndex = safeItems.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val pillShape = tokens.buttonShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = pillShape,
            color = colors.elevated.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            shadowElevation = if (tokens.simpleMode) 0.dp else 10.dp,
            border = tokens.borderStroke(colors.border, colors.gold),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                val count = safeItems.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val indicatorX by animateDpAsState(
                    targetValue = slotWidth * selectedIndex,
                    animationSpec = HabitatMotion.expressiveSpring(
                        motionScale = tokens.motionScale,
                        expressiveness = tokens.buttonExpressiveness,
                        reducedMotion = reducedMotion,
                        simpleMode = tokens.simpleMode
                    ),
                    label = "floating_pill_indicator_x"
                )

                // Sliding active indicator capsule
                Box(
                    modifier = Modifier
                        .offset(x = indicatorX)
                        .width(slotWidth)
                        .height(50.dp)
                        .clip(pillShape)
                        .background(colors.gold.copy(alpha = 0.16f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    safeItems.forEach { item ->
                        val selected = item.id == selectedId
                        val interaction = remember { MutableInteractionSource() }
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !tokens.simpleMode) 1.12f else 1f,
                            animationSpec = HabitatMotion.expressiveSpring(
                                motionScale = tokens.motionScale,
                                expressiveness = tokens.buttonExpressiveness,
                                reducedMotion = reducedMotion,
                                simpleMode = tokens.simpleMode
                            ),
                            label = "floating_nav_icon_scale_${item.id}"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (selected) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "floating_nav_tint_${item.id}"
                        )
                        val showLabel = when (labelMode) {
                            NavLabelMode.ALWAYS -> true
                            NavLabelMode.SELECTED_ONLY -> selected && safeItems.size <= 5
                            NavLabelMode.ICON_ONLY -> false
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .clip(pillShape)
                                .expressivePressScale(interaction, pressedScale = 0.92f)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null
                                ) {
                                    if (tokens.hapticsEnabled && !selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(item.id)
                                }
                                .padding(horizontal = 4.dp)
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                AnimatedVisibility(
                                    visible = showLabel,
                                    enter = fadeIn() + expandHorizontally(),
                                    exit = fadeOut() + shrinkHorizontally()
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tint,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact phone navigation chrome using M3 Expressive ShortNavigationBar.
 */
@Composable
fun HabitatShortNavigationBar(
    items: List<HabitatNavItemSpec>,
    selectedId: String,
    labelMode: NavLabelMode = NavLabelMode.ALWAYS,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val haptic = LocalHapticFeedback.current

    Box(modifier = modifier) {
        HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp.coerceAtLeast(1.dp))
        ShortNavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !tokens.simpleMode) 1.08f else 1f,
                    animationSpec = HabitatMotion.expressiveSpring(
                        motionScale = tokens.motionScale,
                        expressiveness = tokens.buttonExpressiveness,
                        reducedMotion = reducedMotion,
                        simpleMode = tokens.simpleMode
                    ),
                    label = "short_nav_scale_${item.id}"
                )
                val showLabel = when (labelMode) {
                    NavLabelMode.ALWAYS -> true
                    NavLabelMode.SELECTED_ONLY -> selected
                    NavLabelMode.ICON_ONLY -> false
                }
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = {
                        if (tokens.hapticsEnabled && !selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(item.id)
                    },
                    icon = {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                        )
                    },
                    label = if (showLabel) {
                        {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    } else null,
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = colors.gold,
                        selectedTextColorTopIconPosition = colors.gold,
                        selectedTextColorStartIconPosition = colors.gold,
                        selectedIndicatorColor = colors.gold.copy(alpha = 0.14f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(item.testTag)
                )
            }
        }
    }
}

/**
 * Expanded tablet navigation chrome (Honor Pad 10 PaperMatte) using M3 Expressive WideNavigationRail.
 */
@Composable
fun HabitatWideNavigationRail(
    items: List<HabitatNavItemSpec>,
    selectedId: String,
    labelMode: NavLabelMode = NavLabelMode.ALWAYS,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    forceCollapsed: Boolean = false
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = rememberEffectiveReducedMotion()
    val haptic = LocalHapticFeedback.current
    val railExpanded = !forceCollapsed && labelMode != NavLabelMode.ICON_ONLY
    val railState = rememberWideNavigationRailState(
        initialValue = if (railExpanded) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed
    )
    LaunchedEffect(railExpanded) {
        if (railExpanded) railState.expand() else railState.collapse()
    }

    Row(modifier = modifier.fillMaxHeight()) {
        WideNavigationRail(
            state = railState,
            colors = WideNavigationRailDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxHeight()
                .width(if (railExpanded) 184.dp else 80.dp),
            header = {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (railExpanded) "HABITAT" else "HV3",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.gold
                    )
                    if (railExpanded) {
                        Text(
                            text = "Companion V3",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        ) {
            Spacer(Modifier.height(8.dp))
            items.forEach { item ->
                val selected = item.id == selectedId
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !tokens.simpleMode) 1.06f else 1f,
                    animationSpec = HabitatMotion.expressiveSpring(
                        motionScale = tokens.motionScale,
                        expressiveness = tokens.buttonExpressiveness,
                        reducedMotion = reducedMotion,
                        simpleMode = tokens.simpleMode
                    ),
                    label = "wide_rail_scale_${item.id}"
                )
                val showLabel = when (labelMode) {
                    NavLabelMode.ALWAYS -> true
                    NavLabelMode.SELECTED_ONLY -> selected
                    NavLabelMode.ICON_ONLY -> false
                }
                WideNavigationRailItem(
                    railExpanded = railExpanded,
                    selected = selected,
                    onClick = {
                        if (tokens.hapticsEnabled && !selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelect(item.id)
                    },
                    icon = {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                        )
                    },
                    label = if (showLabel) {
                        {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    } else null,
                    colors = WideNavigationRailItemDefaults.colors(
                        selectedIconColor = colors.gold,
                        selectedTextColorTopIconPosition = colors.gold,
                        selectedTextColorStartIconPosition = colors.gold,
                        selectedIndicatorColor = colors.gold.copy(alpha = 0.14f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(item.testTag)
                )
            }
        }
    }
}
