package com.habitat.companion.v3.feature.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.data.ai.RewardEvaluatorResult
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.ai.TaskRewardRequest
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.ui.ExpandableTaskCard
import com.habitat.companion.v3.ui.QuickAddTaskSheet

/**
 * Dedicated minimal Tasks host screen (fixes the Wave 0 bug where the Tasks tab
 * aliased `TodayScreen`). Full Tasks.org read+write upgrade lands in Wave 4 and
 * visual overhaul lands in Wave 12C.
 */
@Composable
fun TasksScreen(
    tasks: List<HabitatTask>,
    geminiRewardsEnabled: Boolean,
    geminiKeyConfigured: Boolean,
    onEvaluateTaskRewards: suspend (TaskRewardRequest) -> RewardEvaluatorResult,
    onAddTask: (
        title: String,
        tag: String,
        isFrog: Boolean,
        isPr: Boolean,
        subtaskTitles: List<String>,
        evaluatedDamageOverride: Int?,
        evaluatedXp: Int?,
        evaluationReason: String?
    ) -> Unit,
    onAddSubtask: (taskId: String, title: String) -> Unit,
    onToggleSubtask: (subtaskId: String, completed: Boolean) -> Unit,
    onDeleteSubtask: (subtaskId: String) -> Unit,
    onCompleteTask: (HabitatTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val openTasks = remember(tasks) { tasks.filter { !it.completed } }
    val completedTasks = remember(tasks) { tasks.filter { it.completed } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tasks_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${openTasks.size} OPEN • ${completedTasks.size} DONE",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = colors.gold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.nav_tasks),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.gold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tasks_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Task", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (openTasks.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasks_empty_state"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(tokens.borderWidthDp, colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No open tasks",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Add a task above to track subtasks and drive progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(openTasks, key = { _, t -> t.id }) { index, task ->
                ExpandableTaskCard(
                    task = task,
                    position = SegmentPosition.of(index, openTasks.size),
                    onComplete = { onCompleteTask(task) },
                    onDelete = { onDeleteTask(task.id) },
                    onAddSubtask = onAddSubtask,
                    onToggleSubtask = onToggleSubtask,
                    onDeleteSubtask = onDeleteSubtask
                )
            }
        }

        if (completedTasks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Completed",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${completedTasks.size}",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = colors.positive
                    )
                }
            }
            itemsIndexed(completedTasks, key = { _, t -> "tasks_done_${t.id}" }) { index, task ->
                ExpandableTaskCard(
                    task = task,
                    position = SegmentPosition.of(index, completedTasks.size),
                    onComplete = {},
                    onDelete = { onDeleteTask(task.id) },
                    onAddSubtask = onAddSubtask,
                    onToggleSubtask = onToggleSubtask,
                    onDeleteSubtask = onDeleteSubtask
                )
            }
        }
    }

    if (showAddDialog) {
        QuickAddTaskSheet(
            geminiEnabled = geminiRewardsEnabled,
            geminiKeyConfigured = geminiKeyConfigured,
            onEvaluateRewards = onEvaluateTaskRewards,
            onDismiss = { showAddDialog = false },
            onSave = { title, tag, isFrog, isPr, subtasks, dmg, xp, reason ->
                onAddTask(title, tag, isFrog, isPr, subtasks, dmg, xp, reason)
                showAddDialog = false
            }
        )
    }
}
