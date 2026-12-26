package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatExpressiveMotion
import com.habitat.companion.v3.core.design.theme.HabitatFloatingNavRules
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.habitatTactilePress
import com.habitat.companion.v3.core.design.theme.rememberEffectiveReducedMotion
import com.habitat.companion.v3.core.domain.ui.NavLabelMode

/**
 * Pure descriptor for Wave 12A floating capsule navigation items.
 */
data class HabitatFloatingTabItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Optional broken-out primary quick-action slot beside [HabitatFloatingNavBar].
 */
data class HabitatQuickActionSlot(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val testTag: String = "floating_nav_quick_action"
)

/**
 * Wave 12A floating rounded pill bottom navigation bar:
 * - Hard guardrail enforcing 3..5 items (ideal 3..4) via [HabitatFloatingNavRules.validateFloatingNavCount].
 * - >= 48 dp touch targets on every tab and >= 56 dp quick-action slot.
 * - GPU-friendly tactile spring indicator respecting `LocalReducedMotion` & system reduced motion.
 * - Auto-hide transition via [visible] for deep Focus, Combat, and Editor screens.
 * - Explicit `WindowInsets.navigationBars` safe padding for gesture pill / 3-button bars.
 */
@Composable
fun HabitatFloatingNavBar(
    items: List<HabitatFloatingTabItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    labelMode: NavLabelMode = NavLabelMode.ALWAYS,
    quickAction: HabitatQuickActionSlot? = null
) {
    HabitatFloatingNavRules.validateFloatingNavCount(items.size)

    val reducedMotion = rememberEffectiveReducedMotion()
    val tokens = LocalHabitatStyleTokens.current
    val barShape = HabitatShapeTokens.shapeFor(
        radius = HabitatShapeTokens.FloatingNavRadius,
        pixelShapesEnabled = tokens.rpgPixelShapesEnabled
    )
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(HabitatExpressiveMotion.effectsFast(reducedMotion)) +
            slideInVertically(
                animationSpec = HabitatExpressiveMotion.spatialStandard(reducedMotion),
                initialOffsetY = { it }
            ),
        exit = fadeOut(HabitatExpressiveMotion.effectsFast(reducedMotion)) +
            slideOutVertically(
                animationSpec = HabitatExpressiveMotion.spatialStandard(reducedMotion),
                targetOffsetY = { it }
            ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = HabitatSpacing.Lg, vertical = HabitatSpacing.Md),
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = barShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = if (tokens.simpleMode) 0.dp else 8.dp,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 460.dp)
                    .height(HabitatTouchTargets.FloatingNavBarHeight)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(HabitatSpacing.Xs)
                ) {
                    val slotWidth = maxWidth / items.size
                    val indicatorX by animateDpAsState(
                        targetValue = slotWidth * selectedIndex,
                        animationSpec = HabitatExpressiveMotion.spatialFast(reducedMotion),
                        label = "wave12a_floating_nav_indicator_x"
                    )

                    Box(
                        modifier = Modifier
                            .offset(x = indicatorX)
                            .width(slotWidth)
                            .fillMaxHeight()
                            .clip(HabitatShapeTokens.Pill)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { item ->
                            val selected = item.id == selectedId
                            val interactionSource = remember { MutableInteractionSource() }
                            val tint by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = HabitatExpressiveMotion.effectsFast(reducedMotion),
                                label = "wave12a_floating_nav_tint_${item.id}"
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = HabitatTouchTargets.Minimum)
                                    .fillMaxHeight()
                                    .clip(HabitatShapeTokens.Pill)
                                    .habitatTactilePress(interactionSource, pressedScale = 0.94f)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        onClick = { onSelect(item.id) }
                                    )
                                    .testTag(item.testTag),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                val showLabel = when (labelMode) {
                                    NavLabelMode.ALWAYS -> true
                                    NavLabelMode.SELECTED_ONLY -> selected
                                    NavLabelMode.ICON_ONLY -> false
                                }
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (showLabel) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (quickAction != null) {
                val fabInteraction = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = quickAction.onClick,
                    shape = HabitatShapeTokens.Pill,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    interactionSource = fabInteraction,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = if (tokens.simpleMode) 0.dp else 4.dp
                    ),
                    modifier = Modifier
                        .size(HabitatTouchTargets.QuickActionSlot)
                        .habitatTactilePress(fabInteraction, pressedScale = 0.93f)
                        .testTag(quickAction.testTag)
                ) {
                    Icon(
                        imageVector = quickAction.icon,
                        contentDescription = quickAction.contentDescription,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
