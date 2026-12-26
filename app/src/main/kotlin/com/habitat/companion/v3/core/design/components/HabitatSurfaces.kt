package com.habitat.companion.v3.core.design.components

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.BuildConfig
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.habitatTactilePress

/**
 * Tracks card nesting depth so debug builds flag accidental card-inside-card stacks.
 */
val LocalHabitatCardNestingDepth = compositionLocalOf { 0 }

/**
 * Single-level tonal surface encouraging whitespace grouping rather than nested border boxes.
 * In debug builds, logs a warning and shows a subtle top hairline if nested inside another card.
 */
@Composable
fun HabitatSectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    accentStripColor: Color? = null,
    shape: Shape = HabitatShapeTokens.shapeFor(
        radius = HabitatShapeTokens.CardRadius,
        pixelShapesEnabled = LocalHabitatStyleTokens.current.rpgPixelShapesEnabled
    ),
    contentPadding: Dp = HabitatSpacing.Lg,
    tonalElevation: Dp = 1.dp,
    border: BorderStroke? = null,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val nestingDepth = LocalHabitatCardNestingDepth.current
    val isNested = nestingDepth > 0
    if (BuildConfig.DEBUG && isNested) {
        Log.w(
            "HabitatSectionCard",
            "Nested card detected (depth=$nestingDepth, title=${title ?: "<untitled>"}). Prefer HabitatWhitespaceGroup inside cards."
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val tagModifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    val baseModifier = modifier
        .fillMaxWidth()
        .then(
            if (onClick != null) {
                Modifier
                    .heightIn(min = HabitatTouchTargets.Minimum)
                    .semantics { role = Role.Button }
                    .habitatTactilePress(interactionSource)
            } else {
                Modifier
            }
        )
        .then(tagModifier)

    val innerContent: @Composable () -> Unit = {
        CompositionLocalProvider(LocalHabitatCardNestingDepth provides nestingDepth + 1) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (BuildConfig.DEBUG && isNested) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
                    verticalAlignment = Alignment.Top
                ) {
                    if (accentStripColor != null) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(32.dp)
                                .clip(HabitatShapeTokens.Pill)
                                .background(accentStripColor)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.InternalGroupGap)
                    ) {
                        if (!title.isNullOrBlank() || !subtitle.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)) {
                                if (!title.isNullOrBlank()) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = contentColor
                                    )
                                }
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        content()
                    }
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = baseModifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            border = border,
            interactionSource = interactionSource,
            content = innerContent
        )
    } else {
        Surface(
            modifier = baseModifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            border = border,
            content = innerContent
        )
    }
}

/**
 * One-axis section grouping primitive that separates items using clean whitespace
 * and an optional subtle hairline instead of wrapping children in nested bordered cards.
 */
@Composable
fun HabitatWhitespaceGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    showBottomDivider: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = HabitatSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.InternalGroupGap)
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
        if (showBottomDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(top = HabitatSpacing.Sm),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}
