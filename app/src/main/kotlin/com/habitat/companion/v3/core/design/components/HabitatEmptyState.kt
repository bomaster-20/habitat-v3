package com.habitat.companion.v3.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.HabitatEmptyStateRules
import com.habitat.companion.v3.core.design.theme.HabitatShapeTokens
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus

/**
 * Three distinct empty-state models aligned with Wave 10H zero-fabrication rules:
 * - [FirstRunEmpty]: welcoming explanation + single primary creation CTA.
 * - [SearchNoResults]: acknowledges the miss, offers gentle suggestions + one-tap clear.
 * - [DataStatusEmpty]: maps directly from [WrappedDataStatus] with zero nagging on `OPTED_OUT`.
 */
sealed interface HabitatEmptyStateModel {
    data class FirstRunEmpty(
        val title: String,
        val description: String,
        val primaryCtaLabel: String,
        val onPrimaryAction: () -> Unit,
        val icon: ImageVector = Icons.Outlined.Inbox
    ) : HabitatEmptyStateModel

    data class SearchNoResults(
        val query: String,
        val suggestion: String = "Try a shorter word or check another category.",
        val clearLabel: String = "Clear search",
        val onClearSearch: () -> Unit
    ) : HabitatEmptyStateModel

    data class DataStatusEmpty(
        val status: WrappedDataStatus,
        val moduleLabel: String? = null
    ) : HabitatEmptyStateModel
}

@Composable
fun HabitatEmptyStateCard(
    state: HabitatEmptyStateModel,
    modifier: Modifier = Modifier,
    testTag: String = "habitat_empty_state_card"
) {
    HabitatSectionCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        testTag = testTag
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = HabitatSpacing.Md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
        ) {
            val icon = when (state) {
                is HabitatEmptyStateModel.FirstRunEmpty -> state.icon
                is HabitatEmptyStateModel.SearchNoResults -> Icons.Outlined.SearchOff
                is HabitatEmptyStateModel.DataStatusEmpty -> when (state.status) {
                    WrappedDataStatus.MODULE_DISABLED -> Icons.Outlined.PowerSettingsNew
                    WrappedDataStatus.OPTED_OUT -> Icons.Outlined.VisibilityOff
                    WrappedDataStatus.NO_DATA,
                    WrappedDataStatus.HAS_DATA -> Icons.Outlined.Inbox
                }
            }

            val (title, body) = when (state) {
                is HabitatEmptyStateModel.FirstRunEmpty -> state.title to state.description
                is HabitatEmptyStateModel.SearchNoResults ->
                    "No matches for \"${state.query.trim()}\"" to state.suggestion
                is HabitatEmptyStateModel.DataStatusEmpty -> {
                    val copy = HabitatEmptyStateRules.copyForDataStatus(state.status, state.moduleLabel)
                    copy.title to copy.message
                }
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(HabitatShapeTokens.Pill)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            when (state) {
                is HabitatEmptyStateModel.FirstRunEmpty -> {
                    Button(
                        onClick = state.onPrimaryAction,
                        shape = HabitatShapeTokens.Control,
                        modifier = Modifier
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("empty_state_primary_action")
                    ) {
                        Text(text = state.primaryCtaLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
                is HabitatEmptyStateModel.SearchNoResults -> {
                    TextButton(
                        onClick = state.onClearSearch,
                        modifier = Modifier
                            .heightIn(min = HabitatTouchTargets.Minimum)
                            .testTag("empty_state_clear_search")
                    ) {
                        Text(text = state.clearLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
                is HabitatEmptyStateModel.DataStatusEmpty -> Unit
            }
        }
    }
}
