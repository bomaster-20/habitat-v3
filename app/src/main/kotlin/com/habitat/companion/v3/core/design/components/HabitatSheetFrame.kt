package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens

/**
 * Reusable modal bottom-sheet chrome providing a crisp drag handle, contextual Close/Title/Confirm
 * header (>= 48 dp targets), subtle hairline divider, and bottom navigation-bar safe insets.
 *
 * Pair with `Modifier.habitatSheetBackdropDepth(expansionFraction)` on underlying screen content.
 */
@Composable
fun HabitatSheetFrame(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
    testTag: String = "habitat_sheet_frame",
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalHabitatStyleTokens.current
    val shape = if (tokens.rpgPixelShapesEnabled) {
        HabitatShapeTokens.shapeFor(HabitatShapeTokens.SheetRadius, pixelShapesEnabled = true)
    } else {
        HabitatShapeTokens.SheetTop
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Spacer(Modifier.height(HabitatSpacing.Sm))
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(HabitatTouchTargets.DragHandleWidth)
                    .height(HabitatTouchTargets.DragHandleHeight)
                    .clip(HabitatShapeTokens.Pill)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!confirmLabel.isNullOrBlank() && onConfirm != null) {
                    TextButton(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("sheet_confirm_button")
                    ) {
                        Text(text = confirmLabel, style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Spacer(Modifier.width(HabitatSpacing.Lg))
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(HabitatSpacing.Lg),
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
                content = content
            )
        }
    }
}
