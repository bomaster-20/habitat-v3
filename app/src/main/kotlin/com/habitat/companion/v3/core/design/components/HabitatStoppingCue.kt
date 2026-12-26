package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets

enum class StoppingCueKind {
    FOCUS_BLOCK_COMPLETE,
    TIME_BANK_CAP_REACHED,
    GAMBLING_DAILY_CAP_REACHED
}

/**
 * Intentional ethical stopping cue rendered after completed Focus blocks, Time Bank daily caps,
 * or Gambling daily-limit hits. Calmly invites the user to pause/finish with zero infinite-scroll
 * or "keep going" dark patterns.
 */
@Composable
fun HabitatStoppingCueBanner(
    kind: StoppingCueKind,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    stopLabel: String = "Done for now",
    detailNote: String? = null,
    testTag: String = "habitat_stopping_cue_banner"
) {
    val (icon, defaultTitle, defaultBody, accent) = when (kind) {
        StoppingCueKind.FOCUS_BLOCK_COMPLETE -> StoppingCueCopy(
            icon = Icons.Outlined.CheckCircle,
            title = "Focus block complete",
            body = "You reached your planned stopping point. Step away for a quick breather.",
            accent = MaterialTheme.colorScheme.secondary
        )
        StoppingCueKind.TIME_BANK_CAP_REACHED -> StoppingCueCopy(
            icon = Icons.Outlined.HourglassBottom,
            title = "Daily limit reached",
            body = "Today's leisure balance cap is full. Save the rest for tomorrow.",
            accent = MaterialTheme.colorScheme.primary
        )
        StoppingCueKind.GAMBLING_DAILY_CAP_REACHED -> StoppingCueCopy(
            icon = Icons.Outlined.PauseCircle,
            title = "Session limit reached",
            body = "Your self-set daily safety cap was reached. Take a break and return another day.",
            accent = MaterialTheme.colorScheme.error
        )
    }

    HabitatSectionCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        accentStripColor = accent,
        testTag = testTag
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                Text(
                    text = defaultTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = detailNote?.takeIf { it.isNotBlank() } ?: defaultBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onStop,
                shape = HabitatShapeTokens.Control,
                modifier = Modifier
                    .heightIn(min = HabitatTouchTargets.Minimum)
                    .testTag("stopping_cue_done_button")
            ) {
                Text(text = stopLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private data class StoppingCueCopy(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val body: String,
    val accent: androidx.compose.ui.graphics.Color
)
