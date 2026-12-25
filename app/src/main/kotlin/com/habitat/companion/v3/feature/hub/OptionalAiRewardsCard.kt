package com.habitat.companion.v3.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine

/**
 * Hub -> Optional AI Rewards card for user-initiated BYOK Gemini task scoring (Slice 5B).
 * API keys live strictly inside AndroidKeyStore AES-256-GCM (never DataStore, never backups).
 */
@Composable
fun OptionalAiRewardsCard(
    geminiEnabled: Boolean,
    modelId: String,
    maskedKeyPreview: String?,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectModelId: (String) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var draftKey by remember { mutableStateOf("") }
    var customModelDraft by remember(modelId) { mutableStateOf(modelId) }
    val presetModels = remember { TaskRewardEngine.ALLOWED_MODELS }

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = modifier
            .fillMaxWidth()
            .testTag("optional_ai_rewards_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Optional AI Rewards (BYOK)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (geminiEnabled) "User-initiated HTTPS only" else "OFF — 100% offline estimator active",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (geminiEnabled) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HabitatExpressiveToggle(
                    checked = geminiEnabled,
                    onCheckedChange = onToggleEnabled,
                    testTag = "gemini_rewards_toggle"
                )
            }

            Text(
                text = "Only task & subtask titles are sent when you tap Evaluate. Works 100% offline without a key. Zero SMS, bank, health, calendar, or Curbox data is ever transmitted.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)

            HabitatExpressiveDropdown(
                label = "Gemini Model",
                options = presetModels,
                selected = if (modelId in presetModels) modelId else presetModels.first(),
                optionLabel = { it },
                onSelected = { chosen ->
                    customModelDraft = chosen
                    onSelectModelId(chosen)
                },
                testTag = "gemini_model_dropdown"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customModelDraft,
                    onValueChange = { customModelDraft = it.take(64) },
                    label = { Text("Or custom model ID") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gemini_custom_model_input")
                )
                OutlinedButton(
                    onClick = { onSelectModelId(customModelDraft) },
                    enabled = customModelDraft.isNotBlank(),
                    border = BorderStroke(tokens.borderWidthDp, colors.border),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Set", color = colors.gold)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (maskedKeyPreview != null) {
                        "Saved key (AES-256-GCM vault): $maskedKeyPreview"
                    } else {
                        "No API key stored on this device."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (maskedKeyPreview != null) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draftKey,
                    onValueChange = { draftKey = it },
                    label = { Text("Gemini API key (stored encrypted locally)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitatExpressiveButton(
                        onClick = {
                            onSaveApiKey(draftKey.trim())
                            draftKey = ""
                        },
                        enabled = draftKey.trim().isNotEmpty(),
                        testTag = "save_gemini_key_button",
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Save Encrypted")
                    }
                    if (maskedKeyPreview != null) {
                        OutlinedButton(
                            onClick = onClearApiKey,
                            border = BorderStroke(tokens.borderWidthDp, colors.danger.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clear_gemini_key_button")
                        ) {
                            Text("Remove Key", color = colors.danger)
                        }
                    }
                }
            }
        }
    }
}
