package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.habitatTactilePress

/**
 * Anchored bottom-thumb-zone primary action ("Lazy-Thumb" + Paved-Path default action).
 * Guarantees >= 56 dp primary height, tactile spring press, optional single secondary ghost link
 * (>= 48 dp target), and zero dark-pattern dual-competing buttons.
 */
@Composable
fun HabitatLazyThumbCta(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    testTag: String = "lazy_thumb_cta",
    secondaryTestTag: String = "lazy_thumb_secondary_cta"
) {
    val tokens = LocalHabitatStyleTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = HabitatShapeTokens.shapeFor(
        radius = HabitatShapeTokens.ControlRadius,
        pixelShapesEnabled = tokens.rpgPixelShapesEnabled
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
    ) {
        Button(
            onClick = onClick,
            enabled = enabled && !loading,
            shape = shape,
            interactionSource = interactionSource,
            contentPadding = PaddingValues(horizontal = HabitatSpacing.Xl, vertical = HabitatSpacing.Md),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HabitatTouchTargets.PrimaryThumbCta)
                .habitatTactilePress(interactionSource)
                .testTag(testTag)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(HabitatSpacing.Sm))
                } else if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(HabitatSpacing.Sm))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!secondaryLabel.isNullOrBlank() && onSecondaryClick != null) {
            TextButton(
                onClick = onSecondaryClick,
                modifier = Modifier
                    .heightIn(min = HabitatTouchTargets.Minimum)
                    .testTag(secondaryTestTag)
            ) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
