package com.habitat.companion.v3.core.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import kotlinx.coroutines.delay

/**
 * Tactile spring-animated dropdown menu with:
 * - Bouncing trigger press
 * - Rotating chevron spring
 * - Staggered cascading item reveal
 * - Active selection pill
 * - Optional haptic tick
 * - Clean flat fallback under Simple Mode or reduced motion
 */
@Composable
fun <T> HabitatExpressiveDropdown(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionSubtitle: ((T) -> String?)? = null,
    testTag: String = "expressive_dropdown"
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val haptic = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }
    val triggerInteraction = remember { MutableInteractionSource() }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = HabitatMotion.expressiveSpring(
            motionScale = tokens.motionScale,
            expressiveness = tokens.buttonExpressiveness,
            reducedMotion = reducedMotion,
            simpleMode = tokens.simpleMode
        ),
        label = "dropdown_chevron_rotation"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            onClick = {
                if (tokens.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                expanded = !expanded
            },
            interactionSource = triggerInteraction,
            shape = tokens.buttonShape((tokens.cardCornerRadiusDp * 0.72f).coerceIn(6.dp, 20.dp)),
            color = if (expanded) colors.gold.copy(alpha = 0.10f) else colors.elevated,
            border = tokens.borderStroke(
                defaultBorder = colors.border,
                accentBorder = if (expanded) colors.gold else colors.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .expressivePressScale(triggerInteraction, pressedScale = 0.97f)
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = optionLabel(selected),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse $label" else "Expand $label",
                    tint = if (expanded) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (reducedMotion || tokens.simpleMode) {
                fadeIn()
            } else {
                expandVertically(
                    animationSpec = HabitatMotion.morphSpring(
                        motionScale = tokens.motionScale,
                        reducedMotion = false,
                        simpleMode = false
                    )
                ) + fadeIn()
            },
            exit = if (reducedMotion || tokens.simpleMode) {
                fadeOut()
            } else {
                shrinkVertically(
                    animationSpec = HabitatMotion.morphSpring(
                        motionScale = tokens.motionScale,
                        reducedMotion = false,
                        simpleMode = false
                    )
                ) + fadeOut()
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(tokens.cardShape((tokens.cardCornerRadiusDp * 0.78f).coerceIn(6.dp, 20.dp)))
                    .background(colors.elevated)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEachIndexed { index, option ->
                    var rowVisible by remember(expanded, index) {
                        mutableStateOf(reducedMotion || tokens.simpleMode)
                    }
                    LaunchedEffect(expanded, index) {
                        if (expanded && !reducedMotion && !tokens.simpleMode) {
                            delay((index * 26L).coerceAtMost(130L))
                            rowVisible = true
                        }
                    }

                    val rowAlpha by animateFloatAsState(
                        targetValue = if (rowVisible) 1f else 0f,
                        animationSpec = HabitatMotion.expressiveSpring(
                            motionScale = tokens.motionScale,
                            expressiveness = tokens.buttonExpressiveness * 0.7f,
                            reducedMotion = reducedMotion,
                            simpleMode = tokens.simpleMode
                        ),
                        label = "dropdown_item_alpha_$index"
                    )
                    val rowOffsetY by animateFloatAsState(
                        targetValue = if (rowVisible) 0f else -10f,
                        animationSpec = HabitatMotion.expressiveSpring(
                            motionScale = tokens.motionScale,
                            expressiveness = tokens.buttonExpressiveness * 0.7f,
                            reducedMotion = reducedMotion,
                            simpleMode = tokens.simpleMode
                        ),
                        label = "dropdown_item_offset_$index"
                    )

                    val isSelected = option == selected
                    val subtitle = optionSubtitle?.invoke(option)
                    val itemInteraction = remember { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = rowAlpha
                                translationY = rowOffsetY
                            }
                            .clip(tokens.buttonShape(12.dp))
                            .background(
                                if (isSelected) colors.gold.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                            .expressivePressScale(itemInteraction, pressedScale = 0.97f)
                            .clickable(
                                interactionSource = itemInteraction,
                                indication = null
                            ) {
                                if (tokens.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelected(option)
                                expanded = false
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("${testTag}_option_$index")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = optionLabel(option),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) colors.gold else MaterialTheme.colorScheme.onSurface
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.gold.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = colors.gold,
                                        modifier = Modifier.size(14.dp)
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
