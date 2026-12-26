package com.habitat.companion.v3.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import androidx.compose.foundation.lazy.itemsIndexed
import com.habitat.companion.v3.core.data.ai.RewardEvaluatorResult
import com.habitat.companion.v3.core.design.components.HabitatActivityHeatmap
import com.habitat.companion.v3.core.design.components.HabitatBossProgressBar
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatLazyThumbCta
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatStoppingCueBanner
import com.habitat.companion.v3.core.design.components.HabitatWhitespaceGroup
import com.habitat.companion.v3.core.design.components.ParticleEmitter
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.expressivePressScale
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.ui.shell.HabitatHomeNextActionResolver
import com.habitat.companion.v3.core.ui.shell.HomeActionKind
import com.habitat.companion.v3.core.domain.ai.TaskRewardEngine
import com.habitat.companion.v3.core.domain.ai.TaskRewardRequest
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonMapGenerator
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.feature.rpg.DungeonMiniPathBar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun TodayScreen(
    tasks: List<HabitatTask>,
    activityEvents: List<ActivityEvent>,
    activeBoss: BossState?,
    enabledSpokes: Set<IntegrationId>,
    spokeState: SpokeDashboardState,
    onRefreshSpokes: () -> Unit,
    onRequestCurboxPermission: (String) -> Unit,
    onSelectCurboxPackage: (String) -> Unit,
    onStartCurboxFocus: (packageName: String, groupId: String, minutes: Int) -> Unit,
    onRequestAnkiPermission: () -> Unit,
    onRequestTasksPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onImportOpenGymJson: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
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
    onAddSubtask: (taskId: String, title: String) -> Unit = { _, _ -> },
    onToggleSubtask: (subtaskId: String, completed: Boolean) -> Unit = { _, _ -> },
    onDeleteSubtask: (subtaskId: String) -> Unit = {},
    onCompleteTask: (HabitatTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onActivateCalendarSpoke: () -> Unit = {},
    geminiRewardsEnabled: Boolean = false,
    geminiKeyConfigured: Boolean = false,
    onEvaluateTaskRewards: suspend (TaskRewardRequest) -> RewardEvaluatorResult = { req ->
        RewardEvaluatorResult(TaskRewardEngine.evaluateOffline(req))
    },
    lastUnlockedRelic: RelicReward?,
    onDismissRelicDialog: () -> Unit,
    burstKey: Int,
    dungeonCurrentLayer: Int = 0,
    dungeonLayerCount: Int = DungeonMapGenerator.LAYER_COUNT,
    dungeonStepsReady: Int = 0,
    curboxFocusActive: Boolean = false,
    examLockdownRecommended: Boolean = false,
    examWindowLabel: String? = null,
    reviewShieldActive: Boolean = false,
    stagedVoiceDraftCount: Int = 0,
    warRoomSplitActive: Boolean = false,
    timeBankDailyCapReached: Boolean = false,
    onOpenAnki: () -> Unit = {},
    onOpenBosses: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }

    val countsByDate = remember(tasks, activityEvents, zone) {
        val map = mutableMapOf<LocalDate, Int>()
        tasks.asSequence()
            .filter { it.completed && it.completedAtEpochMs != null }
            .map { Instant.ofEpochMilli(it.completedAtEpochMs!!).atZone(zone).toLocalDate() }
            .forEach { date -> map[date] = (map[date] ?: 0) + 1 }
        activityEvents.forEach { event ->
            val date = LocalDate.ofEpochDay(event.epochDay)
            map[date] = (map[date] ?: 0) + event.count.coerceAtLeast(1)
        }
        map
    }
    val doneTodayCount = countsByDate[today] ?: 0
    val openTasks = remember(tasks) { tasks.filter { !it.completed } }
    val completedTasks = remember(tasks) {
        tasks.filter { it.completed }.sortedByDescending { it.completedAtEpochMs ?: it.createdAtEpochMs }
    }
    var dismissStoppingCue by rememberSaveable { mutableStateOf(false) }
    val nextAction = remember(
        curboxFocusActive,
        stagedVoiceDraftCount,
        reviewShieldActive,
        openTasks,
        enabledSpokes
    ) {
        HabitatHomeNextActionResolver.resolveNextAction(
            curboxFocusActive = curboxFocusActive,
            stagedVoiceDraftCount = stagedVoiceDraftCount,
            reviewShieldActive = reviewShieldActive,
            topOpenTaskTitle = openTasks.firstOrNull()?.title,
            ankiEnabled = IntegrationId.ANKI in enabledSpokes
        )
    }
    val stoppingCueKind = remember(timeBankDailyCapReached, dismissStoppingCue) {
        if (dismissStoppingCue) null
        else HabitatHomeNextActionResolver.resolveStoppingCue(
            focusBlockCompletedNow = false,
            timeBankDailyCapReached = timeBankDailyCapReached
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("today_screen"),
            contentPadding = PaddingValues(
                start = tokens.contentPaddingDp,
                end = tokens.contentPaddingDp,
                top = tokens.contentPaddingDp,
                bottom = tokens.contentPaddingDp + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.slice_badge).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.gold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.today_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    val addInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = { showAddDialog = true },
                        interactionSource = addInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.gold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .expressivePressScale(addInteraction)
                            .testTag("add_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add Task",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Read-only upstream advisory strip (strictly shown only when real flags fire)
            if (examLockdownRecommended || warRoomSplitActive || stagedVoiceDraftCount > 0) {
                item {
                    HabitatSectionCard(
                        title = if (examLockdownRecommended) {
                            "Exam lockdown advisory${examWindowLabel?.let { " • $it" } ?: ""}"
                        } else if (stagedVoiceDraftCount > 0) {
                            "Staged voice drafts"
                        } else {
                            "War-room split active"
                        },
                        subtitle = when {
                            examLockdownRecommended ->
                                "Tightening advisory only — existing Curbox locks and Friction rules remain unchanged."
                            stagedVoiceDraftCount > 0 ->
                                "$stagedVoiceDraftCount draft(s) — needs manual proof check before credit applies."
                            else ->
                                "Local LAN focus companion state active."
                        },
                        accentStripColor = if (examLockdownRecommended) colors.danger else colors.gold,
                        testTag = "today_advisory_card"
                    ) {}
                }
            }

            // Intentional ethical stopping cue (never shows "keep going" dark patterns)
            if (stoppingCueKind != null) {
                item {
                    HabitatStoppingCueBanner(
                        kind = stoppingCueKind,
                        onStop = { dismissStoppingCue = true }
                    )
                }
            }

            // Paved-Path + Lazy-Thumb primary CTA (>= 56 dp)
            item {
                HabitatSectionCard(
                    title = nextAction.title,
                    subtitle = nextAction.subtitle,
                    accentStripColor = colors.gold,
                    testTag = "today_next_action_card"
                ) {
                    HabitatLazyThumbCta(
                        label = nextAction.ctaLabel,
                        onClick = {
                            when (nextAction.kind) {
                                HomeActionKind.CLEAR_ANKI_REVIEW_SHIELD -> onOpenAnki()
                                HomeActionKind.RESUME_FOCUS_SESSION -> onRefreshSpokes()
                                HomeActionKind.REVIEW_STAGED_VOICE_DRAFT,
                                HomeActionKind.COMPLETE_TOP_TASK,
                                HomeActionKind.START_FOCUS_BLOCK -> showAddDialog = true
                            }
                        },
                        testTag = "today_lazy_thumb_cta"
                    )
                }
            }

            // Tabular KPI summary strip (one-axis whitespace grouping, zero double-nested cards)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                ) {
                    HabitatSectionCard(
                        modifier = Modifier.weight(1f),
                        testTag = "today_done_kpi_card"
                    ) {
                        Text(
                            text = "DONE TODAY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = doneTodayCount.toString(),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = colors.positive
                        )
                    }
                    HabitatSectionCard(
                        onClick = onOpenBosses,
                        modifier = Modifier.weight(1f),
                        accentStripColor = if (activeBoss?.defeated == true) colors.positive else colors.gold,
                        testTag = "today_boss_peek_card"
                    ) {
                        Text(
                            text = activeBoss?.name?.uppercase() ?: "WEEKLY BOSS",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.gold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeBoss != null) {
                            Text(
                                text = "${activeBoss.currentHp}/${activeBoss.maxHp} HP",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                color = if (activeBoss.defeated) colors.positive else colors.gold
                            )
                        } else {
                            Text(
                                text = "Open Journey",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DungeonMiniPathBar(
                            layerCount = dungeonLayerCount,
                            currentLayer = dungeonCurrentLayer,
                            bossDefeated = activeBoss?.defeated == true,
                            curboxFocusActive = curboxFocusActive
                        )
                        Text(
                            text = "$dungeonStepsReady step${if (dungeonStepsReady == 1) "" else "s"} ready • Open →",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live 12-week Activity Heatmap strictly from persisted Room timestamps & spoke events
            item {
                HabitatSectionCard(testTag = "today_heatmap_card") {
                    HabitatActivityHeatmap(countsByDate = countsByDate)
                }
            }

            // Toggleable Slice 3 Tier-1 spoke cards (hidden cleanly when all spokes are OFF)
            item {
                TodaySpokeCardsSection(
                    enabledSpokes = enabledSpokes,
                    state = spokeState,
                    onRefreshSpokes = onRefreshSpokes,
                    onRequestCurboxPermission = onRequestCurboxPermission,
                    onSelectCurboxPackage = onSelectCurboxPackage,
                    onStartCurboxFocus = onStartCurboxFocus,
                    onRequestAnkiPermission = onRequestAnkiPermission,
                    onRequestTasksPermission = onRequestTasksPermission,
                    onRequestCalendarPermission = onRequestCalendarPermission,
                    onImportOpenGymJson = onImportOpenGymJson,
                    onRequestHealthPermissions = onRequestHealthPermissions
                )
            }

            // Open tasks section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Open Tasks",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${openTasks.size}",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (openTasks.isEmpty()) {
                item {
                    HabitatEmptyStateCard(
                        state = HabitatEmptyStateModel.FirstRunEmpty(
                            title = "Your list is clear",
                            description = "No mock tasks are seeded. Add a real task to log completions and advance your day.",
                            primaryCtaLabel = "Add Task",
                            onPrimaryAction = { showAddDialog = true },
                            icon = Icons.Outlined.CheckCircle
                        ),
                        testTag = "today_empty_state"
                    )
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

            // Completed tasks section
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
                itemsIndexed(completedTasks, key = { _, t -> "done_${t.id}" }) { index, task ->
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

        // Capped auto-stopping particle burst honoring reduced motion
        ParticleEmitter(
            burstKey = burstKey,
            primaryColor = colors.gold,
            secondaryColor = colors.positive,
            accentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize()
        )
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

    if (lastUnlockedRelic != null) {
        AlertDialog(
            onDismissRequest = onDismissRelicDialog,
            containerColor = colors.elevated,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Relic unlocked",
                    tint = colors.gold
                )
            },
            title = {
                Text(
                    text = "Relic Chest Unlocked",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = lastUnlockedRelic.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.gold
                    )
                    Text(
                        text = "Rarity: ${lastUnlockedRelic.rarity.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.positive
                    )
                    Text(
                        text = "Earned by defeating your active Milestone Boss. Saved locally to your Relic Collection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismissRelicDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.testTag("dismiss_relic_dialog_button")
                ) {
                    Text("Collect")
                }
            }
        )
    }
}

