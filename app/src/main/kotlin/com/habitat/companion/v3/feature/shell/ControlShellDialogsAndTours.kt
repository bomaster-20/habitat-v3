package com.habitat.companion.v3.feature.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.shell.HabitatModuleControlCatalog
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NamedUiPreset

@Composable
fun HabitatFullSetupDialog(
    enabledModules: Set<HabitatModuleId>,
    onToggleModule: (HabitatModuleId, Boolean) -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Setup Habitat Modules", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Only Curbox and AI Study Proof start enabled by default. Choose any optional integrations or RPG systems below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HabitatModuleControlCatalog.all.forEachIndexed { idx, spec ->
                    val checked = spec.moduleId in enabledModules
                    HabitatSegmentedCard(position = SegmentPosition.of(idx, HabitatModuleControlCatalog.all.size)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spec.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = if (spec.requiresExplicitOptIn) "Explicit opt-in inside Fair Play" else spec.tagline,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HabitatExpressiveToggle(
                                checked = checked,
                                enabled = !spec.requiresExplicitOptIn,
                                onCheckedChange = { enable -> onToggleModule(spec.moduleId, enable) },
                                testTag = "setup_module_toggle_${spec.moduleId.name.lowercase()}",
                                semanticsLabel = "Enable ${spec.title} during setup"
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = onComplete,
                testTag = "setup_complete_button"
            ) { Text("Finish Setup") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Later")
            }
        }
    )
}

@Composable
fun HabitatWalkthroughDialog(
    onComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val steps = remember {
        listOf(
            "Today & Pulse" to "Capture tasks, track study focus, view your agenda, and review real recovery/finance/review deltas without clutter.",
            "Unified Control Shell" to "Hub now puts Launchpad, all 11 Modules, Appearance/Motion/Nav, Tours & Create, and System Diagnostics into one clean M3E workspace.",
            "Modules & Synergies" to "Optional spokes stay OFF until you turn them on. Enabling paired modules unlocks automatic synergy buffs on the Synergy Board.",
            "Optional RPG & Fair Play" to "Journey, Combat Arena, Skill Tree, and Shop & Forge stay optional. Virtual Gambling stays OFF by default with applyMultipliers = false.",
            "Offline-First Privacy" to "Room DB v6, local JSON/.hbtenc backups, and LAN QR sync keep your data on your devices with zero Firebase, ads, or trackers."
        )
    }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val (title, body) = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val isLast = stepIndex >= steps.lastIndex

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("WALKTHROUGH ${stepIndex + 1} / ${steps.size}", style = MaterialTheme.typography.labelSmall, color = colors.gold)
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = { if (isLast) onComplete() else stepIndex += 1 },
                testTag = "walkthrough_next_button"
            ) { Text(if (isLast) "Done" else "Next") }
        },
        dismissButton = {
            TextButton(
                onClick = { if (stepIndex > 0) stepIndex -= 1 else onDismiss() },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(if (stepIndex > 0) "Back" else "Close") }
        }
    )
}

@Composable
internal fun GamblingOptInDialog(
    onConfirmOptIn: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Enable Fair-Play Virtual Stakes?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                text = "Fair-Play Corner is strictly opt-in and purely virtual (zero real money, zero ads). " +
                    "All rewards stay capped with applyMultipliers = false and a 24-hour self-exclusion pause. " +
                    "You can turn it off anytime.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = onConfirmOptIn,
                testTag = "confirm_gambling_opt_in_button"
            ) { Text("I Understand, Enable") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Keep OFF") }
        }
    )
}

@Composable
internal fun EnableModuleAndOpenDialog(
    featureLabel: String,
    moduleLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Enable $moduleLabel?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                text = "$featureLabel requires $moduleLabel to be enabled. Enable it now and open $featureLabel?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = onConfirm,
                testTag = "enable_and_open_confirm_button"
            ) { Text("Enable & Open") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SaveUiPresetDialog(
    uiConfig: HabitatUiConfig,
    onUpdateUiConfig: (HabitatUiConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Save Custom Preset", style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(32) },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("studio_preset_name_input")
            )
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        val id = "custom_${System.currentTimeMillis()}"
                        val saved = NamedUiPreset(id = id, name = clean, config = uiConfig.withoutNestedPresets().copy(activePresetId = id))
                        onUpdateUiConfig(
                            uiConfig.copy(
                                activePresetId = id,
                                customPresets = (listOf(saved) + uiConfig.customPresets).take(HabitatUiConfig.MAX_CUSTOM_PRESETS)
                            )
                        )
                        onDismiss()
                    }
                },
                enabled = name.trim().isNotEmpty(),
                testTag = "studio_confirm_save_preset"
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
    )
}

@Composable
fun QuickCreateSubtaskDialog(
    tasks: List<HabitatTask>,
    onAddSubtask: (taskId: String, title: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val openTasks = remember(tasks) { tasks.filter { !it.completed }.ifEmpty { tasks } }
    var selectedTaskId by rememberSaveable { mutableStateOf(openTasks.firstOrNull()?.id.orEmpty()) }
    var title by rememberSaveable { mutableStateOf("") }
    val selectedTask = openTasks.firstOrNull { it.id == selectedTaskId } ?: openTasks.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("New Subtask", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (openTasks.isEmpty()) {
                    Text("Create a task first before adding subtasks.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    HabitatExpressiveDropdown(
                        label = "Parent task",
                        options = openTasks.map { it.id },
                        selected = selectedTask?.id.orEmpty(),
                        optionLabel = { id -> openTasks.firstOrNull { it.id == id }?.title ?: "Task" },
                        onSelected = { selectedTaskId = it },
                        testTag = "quick_subtask_parent_dropdown"
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(80) },
                        label = { Text("Subtask title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_subtask_title_input")
                    )
                }
            }
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = {
                    val parent = selectedTask ?: return@HabitatExpressiveButton
                    if (title.trim().isNotEmpty()) {
                        onAddSubtask(parent.id, title.trim())
                        onDismiss()
                    }
                },
                enabled = selectedTask != null && title.trim().isNotEmpty(),
                testTag = "quick_subtask_save_button"
            ) { Text("Add Subtask") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
    )
}

@Composable
fun QuickCreateBossDialog(
    onCreateBoss: (name: String, maxHp: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    var name by rememberSaveable { mutableStateOf("") }
    var hpText by rememberSaveable { mutableStateOf("200") }
    val parsedHp = hpText.toIntOrNull()?.coerceIn(20, 5000)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("New Weekly Boss", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Boss name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick_boss_name_input")
                )
                OutlinedTextField(
                    value = hpText,
                    onValueChange = { hpText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Max HP (20–5000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("quick_boss_hp_input")
                )
            }
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = {
                    val hp = parsedHp ?: 200
                    if (name.trim().isNotEmpty()) {
                        onCreateBoss(name.trim(), hp)
                        onDismiss()
                    }
                },
                enabled = name.trim().isNotEmpty() && parsedHp != null,
                testTag = "quick_boss_save_button"
            ) { Text("Create Boss") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
    )
}

@Composable
fun QuickStartCurboxFocusDialog(
    defaultPackage: String?,
    onStartFocus: (pkg: String, groupId: String, minutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHabitatColors.current
    var minutesText by rememberSaveable { mutableStateOf("25") }
    var groupId by rememberSaveable { mutableStateOf("default") }
    val minutes = minutesText.toIntOrNull()?.coerceIn(5, 240)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevated,
        title = { Text("Start Curbox Focus Session", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (defaultPackage != null) "Target package: $defaultPackage" else "Select a Curbox installation inside Modules first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = groupId,
                    onValueChange = { groupId = it.take(40) },
                    label = { Text("Focus group ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick_curbox_group_input")
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Duration (5–240 minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("quick_curbox_minutes_input")
                )
            }
        },
        confirmButton = {
            HabitatExpressiveButton(
                onClick = {
                    val pkg = defaultPackage ?: return@HabitatExpressiveButton
                    val mins = minutes ?: 25
                    onStartFocus(pkg, groupId.trim().ifEmpty { "default" }, mins)
                    onDismiss()
                },
                enabled = defaultPackage != null && minutes != null,
                testTag = "quick_curbox_start_button"
            ) { Text("Start Lock") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
    )
}
