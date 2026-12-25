package com.habitat.companion.v3.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.data.ai.RewardEvaluatorResult
import com.habitat.companion.v3.core.design.components.HabitatBossProgressBar
import com.habitat.companion.v3.core.design.components.HabitatBottomSheet
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveLoader
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.ai.RewardEvaluationSource
import com.habitat.companion.v3.core.domain.ai.TaskRewardRequest
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Collapsible read-only Today Timeline section merging Calendar blocks alongside tasks.
 * Never requests READ_CALENDAR on cold launch — shows an explicit activation shortcut if OFF.
 */
@Composable
fun TodayTimelineStrip(
    calendarEnabled: Boolean,
    calendarResult: CalendarSyncResult?,
    onActivateCalendar: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    var expanded by rememberSaveable { mutableStateOf(calendarEnabled) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val zone = remember { ZoneId.systemDefault() }

    val subtitle = when {
        !calendarEnabled -> "Calendar spoke OFF"
        calendarResult is CalendarSyncResult.Success -> "${calendarResult.items.size} blocks today"
        calendarResult is CalendarSyncResult.PermissionDenied -> "READ_CALENDAR needed"
        calendarResult is CalendarSyncResult.Error -> "Calendar error"
        else -> "Syncing agenda…"
    }

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_timeline_strip")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = colors.gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Today Timeline",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse timeline" else "Expand timeline",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion || tokens.simpleMode) fadeIn()
                else expandVertically(HabitatMotion.morphSpring(tokens.motionScale, false, false)) + fadeIn(),
                exit = if (reducedMotion || tokens.simpleMode) fadeOut()
                else shrinkVertically(HabitatMotion.morphSpring(tokens.motionScale, false, false)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                    when {
                        !calendarEnabled -> {
                            Text(
                                text = "See lectures, exams, and deep-work blocks right alongside your tasks (read-only READ_CALENDAR).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onActivateCalendar,
                                border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("activate_calendar_shortcut_button")
                            ) {
                                Text("Activate Calendar Spoke", color = colors.gold)
                            }
                        }
                        calendarResult is CalendarSyncResult.PermissionDenied -> {
                            Text(
                                text = "Grant read-only READ_CALENDAR access to load today's blocks (never WRITE_CALENDAR).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HabitatExpressiveButton(
                                onClick = onRequestCalendarPermission,
                                testTag = "grant_calendar_timeline_button",
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Allow Read Calendar")
                            }
                        }
                        calendarResult is CalendarSyncResult.Error -> {
                            Text(
                                text = calendarResult.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.danger
                            )
                        }
                        calendarResult is CalendarSyncResult.Success -> {
                            if (calendarResult.items.isEmpty()) {
                                Text(
                                    text = "No calendar blocks scheduled today.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                calendarResult.items.take(6).forEach { block ->
                                    val timeLabel = if (block.isAllDay) {
                                        "ALL DAY"
                                    } else {
                                        Instant.ofEpochMilli(block.startEpochMs).atZone(zone).format(timeFmt)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.gold.copy(alpha = 0.14f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = timeLabel,
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = colors.gold
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = block.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (block.location.isNotBlank()) {
                                                Text(
                                                    text = block.location,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = "Tap sync on Active Spokes to load today's schedule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Expandable task card with subtasks, inline add/delete/toggle, tabular X / Y counter,
 * and expressive wavy progress strip. Inherits Slice 5A spring physics & Simple Mode.
 */
@Composable
fun ExpandableTaskCard(
    task: HabitatTask,
    position: SegmentPosition,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    onAddSubtask: (taskId: String, title: String) -> Unit,
    onToggleSubtask: (subtaskId: String, completed: Boolean) -> Unit,
    onDeleteSubtask: (subtaskId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val damage = remember(task.isFrog, task.isPr, task.evaluatedDamageOverride) {
        BossDamageEngine.calculateDamage(task)
    }
    var expanded by rememberSaveable(task.id) { mutableStateOf(false) }
    var newSubtaskTitle by remember(task.id) { mutableStateOf("") }
    val interactionSource = remember { MutableInteractionSource() }

    HabitatSegmentedCard(
        position = position,
        containerColor = if (task.completed) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.99f)
            .testTag("task_item_${task.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = interactionSource, indication = null) {
                        expanded = !expanded
                    }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onComplete,
                    enabled = !task.completed,
                    modifier = Modifier.testTag("complete_task_${task.id}")
                ) {
                    Icon(
                        imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (task.completed) "Task completed" else "Complete task",
                        tint = if (task.completed) colors.positive else colors.gold
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (task.tag.isNotBlank()) {
                            TaskBadgePill(
                                text = task.tag.uppercase(),
                                containerColor = colors.elevated,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.isFrog && task.isPr) {
                            TaskBadgePill("FROG+PR 3×", colors.gold.copy(alpha = 0.2f), colors.gold)
                        } else if (task.isPr) {
                            TaskBadgePill("PR 2.5×", colors.positive.copy(alpha = 0.18f), colors.positive)
                        } else if (task.isFrog) {
                            TaskBadgePill("FROG 2×", colors.gold.copy(alpha = 0.16f), colors.gold)
                        }
                        Text(
                            text = if (task.evaluatedDamageOverride != null) "$damage HP*" else "$damage HP",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = if (task.completed) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (task.evaluatedXp != null) {
                            Text(
                                text = "${task.evaluatedXp} XP",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = colors.gold
                            )
                        }
                        if (task.totalSubtaskCount > 0) {
                            TaskBadgePill(
                                text = "${task.completedSubtaskCount} / ${task.totalSubtaskCount}",
                                containerColor = if (task.completedSubtaskCount == task.totalSubtaskCount) {
                                    colors.positive.copy(alpha = 0.18f)
                                } else {
                                    colors.elevated
                                },
                                contentColor = if (task.completedSubtaskCount == task.totalSubtaskCount) {
                                    colors.positive
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("expand_task_${task.id}")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse subtasks" else "Expand subtasks",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete task",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (task.totalSubtaskCount > 0) {
                Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                    HabitatBossProgressBar(
                        progress = task.subtaskCompletionFraction,
                        color = if (task.completedSubtaskCount == task.totalSubtaskCount) colors.positive else colors.gold,
                        modifier = Modifier.height(7.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion || tokens.simpleMode) fadeIn()
                else expandVertically(HabitatMotion.morphSpring(tokens.motionScale, false, false)) + fadeIn(),
                exit = if (reducedMotion || tokens.simpleMode) fadeOut()
                else shrinkVertically(HabitatMotion.morphSpring(tokens.motionScale, false, false)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)

                    task.evaluationReason?.takeIf { it.isNotBlank() }?.let { reason ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.gold,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (task.subtasks.isEmpty()) {
                        Text(
                            text = "No subtasks yet. Break this down below to track X / Y progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        task.subtasks.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.elevated.copy(alpha = 0.65f))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleSubtask(sub.id, !sub.isCompleted) },
                                    modifier = Modifier.testTag("toggle_subtask_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = if (sub.isCompleted) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                        contentDescription = if (sub.isCompleted) "Mark subtask incomplete" else "Complete subtask",
                                        tint = if (sub.isCompleted) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (sub.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeleteSubtask(sub.id) },
                                    modifier = Modifier.testTag("delete_subtask_${sub.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Delete subtask",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!task.completed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newSubtaskTitle,
                                onValueChange = { newSubtaskTitle = it.take(120) },
                                placeholder = { Text("Add subtask…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("inline_subtask_input_${task.id}")
                            )
                            IconButton(
                                onClick = {
                                    val clean = newSubtaskTitle.trim()
                                    if (clean.isNotEmpty()) {
                                        onAddSubtask(task.id, clean)
                                        newSubtaskTitle = ""
                                    }
                                },
                                enabled = newSubtaskTitle.trim().isNotEmpty(),
                                modifier = Modifier.testTag("inline_add_subtask_button_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add subtask",
                                    tint = if (newSubtaskTitle.trim().isNotEmpty()) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = contentColor,
            maxLines = 1
        )
    }
}

/**
 * Quick-Add Task bottom sheet with starter subtasks and optional user-initiated Evaluate Rewards.
 */
@Composable
fun QuickAddTaskSheet(
    geminiEnabled: Boolean,
    geminiKeyConfigured: Boolean,
    onEvaluateRewards: suspend (TaskRewardRequest) -> RewardEvaluatorResult,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        tag: String,
        isFrog: Boolean,
        isPr: Boolean,
        subtaskTitles: List<String>,
        evaluatedDamageOverride: Int?,
        evaluatedXp: Int?,
        evaluationReason: String?
    ) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val scope = rememberCoroutineScope()

    var title by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    var isFrog by rememberSaveable { mutableStateOf(false) }
    var isPr by rememberSaveable { mutableStateOf(false) }
    var subtaskDraft by rememberSaveable { mutableStateOf("") }
    val starterSubtasks = remember { mutableStateListOf<String>() }

    var isEvaluating by remember { mutableStateOf(false) }
    var evaluationResult by remember { mutableStateOf<RewardEvaluatorResult?>(null) }

    val standardDamage = BossDamageEngine.calculateStandardDamage(
        HabitatTask(id = "", title = title, isFrog = isFrog, isPr = isPr)
    )
    val effectiveDamage = evaluationResult?.evaluation?.suggestedDamage ?: standardDamage

    HabitatBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.contentPaddingDp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "New Task",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    evaluationResult = null
                },
                label = { Text("Task title") },
                placeholder = { Text("e.g., Solve DIG206 problem set 4") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_title_input")
            )
            OutlinedTextField(
                value = tag,
                onValueChange = { tag = it.take(16) },
                label = { Text("Tag (optional)") },
                placeholder = { Text("e.g., DIG206") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_tag_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = isFrog,
                    onClick = {
                        isFrog = !isFrog
                        evaluationResult = null
                    },
                    label = { Text("Frog (2×)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.gold.copy(alpha = 0.2f),
                        selectedLabelColor = colors.gold
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("task_frog_chip")
                )
                FilterChip(
                    selected = isPr,
                    onClick = {
                        isPr = !isPr
                        evaluationResult = null
                    },
                    label = { Text("PR (2.5×)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.positive.copy(alpha = 0.2f),
                        selectedLabelColor = colors.positive
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("task_pr_chip")
                )
            }

            // Starter subtasks inline editor
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Starter Subtasks (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = subtaskDraft,
                        onValueChange = { subtaskDraft = it.take(120) },
                        placeholder = { Text("e.g., Read chapter summary") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("starter_subtask_input")
                    )
                    IconButton(
                        onClick = {
                            val clean = subtaskDraft.trim()
                            if (clean.isNotEmpty() && starterSubtasks.size < 12) {
                                starterSubtasks.add(clean)
                                subtaskDraft = ""
                                evaluationResult = null
                            }
                        },
                        enabled = subtaskDraft.trim().isNotEmpty(),
                        modifier = Modifier.testTag("add_starter_subtask_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add starter subtask",
                            tint = if (subtaskDraft.trim().isNotEmpty()) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                starterSubtasks.forEachIndexed { index, subTitle ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${index + 1}. $subTitle",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            starterSubtasks.removeAt(index)
                            evaluationResult = null
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove subtask",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Optional user-initiated reward evaluator (BYOK Gemini or local offline fallback)
            Surface(
                shape = tokens.cardShape((tokens.cardCornerRadiusDp - 4.dp).coerceAtLeast(8.dp)),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(tokens.borderWidthDp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Boss damage: $effectiveDamage HP",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = colors.gold
                        )
                        OutlinedButton(
                            onClick = {
                                if (title.trim().isEmpty() || isEvaluating) return@OutlinedButton
                                isEvaluating = true
                                scope.launch {
                                    val res = onEvaluateRewards(
                                        TaskRewardRequest(
                                            title = title.trim(),
                                            tag = tag.trim(),
                                            isFrog = isFrog,
                                            isPr = isPr,
                                            subtaskTitles = starterSubtasks.toList()
                                        )
                                    )
                                    evaluationResult = res
                                    if (res.evaluation.suggestFrog) isFrog = true
                                    if (res.evaluation.suggestPr) isPr = true
                                    isEvaluating = false
                                }
                            },
                            enabled = title.trim().isNotEmpty() && !isEvaluating,
                            border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("evaluate_rewards_button")
                        ) {
                            if (isEvaluating) {
                                HabitatExpressiveLoader(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.gold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (geminiEnabled && geminiKeyConfigured) "Evaluate Rewards" else "Estimate Offline",
                                    color = colors.gold
                                )
                            }
                        }
                    }

                    evaluationResult?.let { result ->
                        val eval = result.evaluation
                        val srcLabel = if (eval.source == RewardEvaluationSource.GEMINI_BYOK) "BYOK Gemini" else "Offline"
                        Text(
                            text = "$srcLabel: ${eval.suggestedDamage} HP • ${eval.suggestedXp} XP — ${eval.reason}",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = colors.positive
                        )
                        result.note?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } ?: Text(
                        text = if (geminiEnabled && geminiKeyConfigured) {
                            "Only task & subtask titles are sent when you tap Evaluate."
                        } else {
                            "Works 100% offline. Optional BYOK Gemini can be enabled in Hub."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
                HabitatExpressiveButton(
                    onClick = {
                        val clean = title.trim()
                        if (clean.isNotEmpty()) {
                            val eval = evaluationResult?.evaluation
                            onSave(
                                clean,
                                tag.trim(),
                                isFrog,
                                isPr,
                                starterSubtasks.toList(),
                                eval?.suggestedDamage,
                                eval?.suggestedXp,
                                eval?.reason
                            )
                        }
                    },
                    enabled = title.trim().isNotEmpty(),
                    testTag = "save_task_button",
                    modifier = Modifier.weight(1.4f)
                ) {
                    Text("Save Task")
                }
            }
        }
    }
}
