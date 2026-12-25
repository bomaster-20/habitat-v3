package com.habitat.companion.v3.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.integration.ExternalAppLauncher
import com.habitat.companion.v3.integration.anki.AnkiSyncResult
import com.habitat.companion.v3.integration.calendar.CalendarSyncResult
import com.habitat.companion.v3.integration.curbox.CurboxSyncResult
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import com.habitat.companion.v3.integration.tasks.TasksSyncResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Compact foreground-only Today spoke cards using HabitatStyleTokens.
 * Rendered ONLY for enabled spokes — disabling all spokes keeps Today clean and 100% functional.
 * Immutable lock guardrail (ADR-0003): Curbox card exposes ONLY status read + Start Focus (ZERO stop/pause/bypass).
 */
@Composable
fun TodaySpokeCardsSection(
    enabledSpokes: Set<IntegrationId>,
    state: SpokeDashboardState,
    onRefreshSpokes: () -> Unit,
    onRequestCurboxPermission: (String) -> Unit,
    onSelectCurboxPackage: (String) -> Unit,
    onStartCurboxFocus: (packageName: String, groupId: String, minutes: Int) -> Unit,
    onRequestAnkiPermission: () -> Unit,
    onRequestTasksPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onImportOpenGymJson: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (enabledSpokes.none {
            it == IntegrationId.CURBOX ||
                it == IntegrationId.ANKI ||
                it == IntegrationId.TASKS ||
                it == IntegrationId.CALENDAR ||
                it == IntegrationId.FITNESS_OPENGYM ||
                it == IntegrationId.HEALTH_CONNECT
        }
    ) return

    val colors = LocalHabitatColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Active Spokes",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            IconButton(
                onClick = onRefreshSpokes,
                modifier = Modifier.testTag("refresh_spokes_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Sync active spokes",
                    tint = colors.gold
                )
            }
        }

        if (IntegrationId.CURBOX in enabledSpokes) {
            CurboxSpokeCard(
                state = state,
                onRequestPermission = onRequestCurboxPermission,
                onSelectPackage = onSelectCurboxPackage,
                onStartFocus = onStartCurboxFocus
            )
        }
        if (IntegrationId.ANKI in enabledSpokes) {
            AnkiSpokeCard(
                result = state.ankiResult,
                deltaToday = state.ankiDeltaToday,
                onRequestPermission = onRequestAnkiPermission
            )
        }
        if (IntegrationId.TASKS in enabledSpokes) {
            TasksSpokeCard(
                result = state.tasksResult,
                onRequestPermission = onRequestTasksPermission
            )
        }
        if (IntegrationId.CALENDAR in enabledSpokes) {
            CalendarSpokeCard(
                result = state.calendarResult,
                onRequestPermission = onRequestCalendarPermission
            )
        }
        if (IntegrationId.FITNESS_OPENGYM in enabledSpokes) {
            OpenGymSpokeCard(
                state = state,
                onImportJson = onImportOpenGymJson
            )
        }
        if (IntegrationId.HEALTH_CONNECT in enabledSpokes) {
            HealthConnectSpokeCard(
                result = state.healthResult,
                onRequestPermissions = onRequestHealthPermissions
            )
        }
    }
}

@Composable
private fun SpokeCardContainer(
    title: String,
    badge: String,
    testTag: String,
    content: @Composable () -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(tokens.cardCornerRadiusDp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(tokens.borderWidthDp, colors.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.gold
                )
            }
            content()
        }
    }
}

@Composable
private fun CurboxSpokeCard(
    state: SpokeDashboardState,
    onRequestPermission: (String) -> Unit,
    onSelectPackage: (String) -> Unit,
    onStartFocus: (String, String, Int) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    SpokeCardContainer(title = "Curbox Focus", badge = "LOCKED AIDL v7", testTag = "spoke_card_curbox") {
        when (val result = state.curboxResult) {
            null -> Text("Tap sync to check installed Curbox status.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is CurboxSyncResult.NotInstalled -> {
                Text("Curbox is not installed on this device. Core Habitat features stay 100% active.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    onClick = { ExternalAppLauncher.openInstallLink(context, IntegrationId.CURBOX) },
                    border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Install App", color = colors.gold) }
            }
            is CurboxSyncResult.ApprovalRequired -> {
                Text("API v${result.apiVersion} detected (${result.packageName}). Approve Habitat inside Curbox to read focus state or start sessions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = { onRequestPermission(result.packageName) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Approve in Curbox") }
            }
            is CurboxSyncResult.Error -> Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            is CurboxSyncResult.Connected -> {
                val focus = result.focus
                if (focus != null && focus.active) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Focus active", tint = colors.gold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${focus.groupName.ifBlank { "Focus" }} • ${focus.remainingMinutes} min remaining", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.positive)
                    }
                    Text("Active locks remain immutable inside Curbox.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("No active focus session (API v${result.apiVersion}). Start a user-confirmed session:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (result.groups.isEmpty()) {
                        Text("No focus groups found in Curbox yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        result.groups.take(3).forEach { group ->
                            OutlinedButton(
                                onClick = { onStartFocus(result.packageName, group.id, 25) },
                                border = BorderStroke(tokens.borderWidthDp, colors.border),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("curbox_start_${group.id}")
                            ) { Text("Start ${group.name} (25 min)", color = MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
            }
        }
        if (state.curboxInstallations.size > 1) {
            HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
            Text("Multiple Curbox installs detected — choose target:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.curboxInstallations.forEach { install ->
                val isSelected = install.packageName == state.selectedCurboxPackage
                OutlinedButton(
                    onClick = { onSelectPackage(install.packageName) },
                    border = BorderStroke(tokens.borderWidthDp, if (isSelected) colors.gold else colors.border),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("${install.label} (${install.packageName})", color = if (isSelected) colors.gold else MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}

@Composable
fun AnkiSpokeCard(
    result: AnkiSyncResult?,
    deltaToday: Long,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    SpokeCardContainer(title = "AnkiDroid", badge = "READ-ONLY", testTag = "spoke_card_anki") {
        when (result) {
            null -> Text("Tap sync to pull read-only review counts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnkiSyncResult.NotInstalled -> {
                Text("AnkiDroid is not installed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    onClick = { ExternalAppLauncher.openInstallLink(context, IntegrationId.ANKI) },
                    border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Install App", color = colors.gold) }
            }
            AnkiSyncResult.PermissionDenied -> {
                Text("Permission needed for read-only FlashCardsContract queries (Habitat executes zero writes).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRequestPermission, colors = ButtonDefaults.buttonColors(containerColor = colors.gold), modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Grant Anki Read Access")
                }
            }
            AnkiSyncResult.ApiDisabledOrUninitialized -> Text("Enable \"AnkiDroid API\" in AnkiDroid Settings → Advanced.", style = MaterialTheme.typography.bodySmall, color = colors.gold)
            is AnkiSyncResult.Error -> Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            is AnkiSyncResult.Success -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Due across ${result.snapshot.decks.size} decks: ${result.snapshot.totalDueCount}", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    Text("+$deltaToday today", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.positive)
                }
            }
        }
    }
}

@Composable
private fun TasksSpokeCard(
    result: TasksSyncResult?,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    SpokeCardContainer(title = "Tasks.org", badge = "READ_TASKS", testTag = "spoke_card_tasks") {
        when (result) {
            null -> Text("Tap sync to read Tasks.org snapshot.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TasksSyncResult.NotInstalled -> {
                Text("Tasks.org is not installed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    onClick = { ExternalAppLauncher.openInstallLink(context, IntegrationId.TASKS) },
                    border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Install App", color = colors.gold) }
            }
            TasksSyncResult.PermissionDenied -> {
                Text("Read-only org.tasks.permission.READ_TASKS access is required (NO WRITE_TASKS).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRequestPermission, colors = ButtonDefaults.buttonColors(containerColor = colors.gold), modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Grant Read Tasks")
                }
            }
            TasksSyncResult.ProviderUnavailable -> Text("OpenTasks provider (org.tasks.opentasks) unavailable on this installation.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            is TasksSyncResult.Error -> Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            is TasksSyncResult.Success -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Open: ${result.openCount}", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    Text("Completed: ${result.completedCount}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.positive)
                }
            }
        }
    }
}

@Composable
private fun CalendarSpokeCard(
    result: CalendarSyncResult?,
    onRequestPermission: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    val zone = ZoneId.systemDefault()

    SpokeCardContainer(title = "Today Agenda", badge = "READ-ONLY", testTag = "spoke_card_calendar") {
        when (result) {
            null -> Text("Tap sync to read today's calendar blocks.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CalendarSyncResult.PermissionDenied -> {
                Text("READ_CALENDAR permission is required (never WRITE_CALENDAR).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRequestPermission, colors = ButtonDefaults.buttonColors(containerColor = colors.gold), modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Allow Read Calendar")
                }
            }
            is CalendarSyncResult.Error -> Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            is CalendarSyncResult.Success -> {
                if (result.items.isEmpty()) {
                    Text("No events scheduled today.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    result.items.take(4).forEach { event ->
                        val timeLabel = if (event.isAllDay) "ALL DAY" else Instant.ofEpochMilli(event.startEpochMs).atZone(zone).format(timeFmt)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(timeLabel, style = MaterialTheme.typography.labelSmall.tabular(), color = colors.gold)
                            Text(event.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OpenGymSpokeCard(
    state: SpokeDashboardState,
    onImportJson: () -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val latest = state.workoutSessions.firstOrNull()
    SpokeCardContainer(title = "openGym", badge = "SAF JSON", testTag = "spoke_card_opengym") {
        if (latest != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${latest.name} (${latest.dateIso})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("${latest.totalVolumeKg.toLong()} kg", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.gold)
            }
            Text(
                text = "Sessions imported: ${state.workoutSessions.size} • Latest PRs: ${latest.prCount}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = if (latest.prCount > 0) colors.positive else MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "Import an exported openGym JSON backup via Android SAF (zero storage permissions). PRs trigger 2.5× PR Crit boss damage.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.lastWorkoutImportStatus?.let { status ->
            Text(status, style = MaterialTheme.typography.labelSmall, color = colors.positive)
        }
        OutlinedButton(
            onClick = onImportJson,
            border = BorderStroke(tokens.borderWidthDp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("import_opengym_json_button")
        ) {
            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.gold)
            Spacer(Modifier.width(6.dp))
            Text("Import openGym JSON", color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun HealthConnectSpokeCard(
    result: HealthConnectSyncResult?,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    SpokeCardContainer(title = "Health Connect", badge = "READ-ONLY 1.1", testTag = "spoke_card_health_connect") {
        when (result) {
            null -> Text("Tap sync to read today's foreground health summary.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HealthConnectSyncResult.SdkUnavailable -> Text("Health Connect is unavailable on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HealthConnectSyncResult.ProviderUpdateRequired -> {
                Text("Health Connect requires an app install or update on this Android version.", style = MaterialTheme.typography.bodySmall, color = colors.gold)
                OutlinedButton(
                    onClick = { ExternalAppLauncher.openInstallLink(context, IntegrationId.HEALTH_CONNECT) },
                    border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Install App", color = colors.gold) }
            }
            HealthConnectSyncResult.PermissionDenied -> {
                Text("Grant foreground read-only Health Connect permissions (zero background or write access).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("grant_health_permissions_button")
                ) { Text("Grant Health Access") }
            }
            is HealthConnectSyncResult.Error -> Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            is HealthConnectSyncResult.Success -> {
                val s = result.summary
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${s.steps} steps", style = MaterialTheme.typography.titleMedium.tabular(), color = colors.positive)
                    Text("${s.sleepMinutes / 60}h ${s.sleepMinutes % 60}m sleep", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Workouts: ${s.exerciseSessions}", style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val hrText = s.avgHeartRateBpm?.let { "Avg HR: $it bpm" } ?: "Avg HR: —"
                    Text(hrText, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("In: ${s.nutritionCaloriesKcal.toInt()} kcal", style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Burn: ${s.totalCaloriesBurnedKcal.toInt()} kcal", style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
