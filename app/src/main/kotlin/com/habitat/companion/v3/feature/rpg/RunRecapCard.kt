package com.habitat.companion.v3.feature.rpg

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.design.theme.HabitatRpgMoodSurface
import com.habitat.companion.v3.core.design.theme.LocalHabitatRpgPalette
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.core.domain.rpg.CombatModifierBundle
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedPrivacySanitizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Grounded End-of-Day Run Recap Card rendered in the `TORCHSTONE_CAVERN` mood.
 * Built strictly from real persisted Room data — zero mock/placeholder telemetry and
 * integer-only (`Long`) minor-unit currency formatting.
 */
@Composable
fun RunRecapCard(
    tasks: List<HabitatTask>,
    activityEvents: List<ActivityEvent>,
    activeRun: DungeonRunState?,
    workouts: List<WorkoutSessionSummary>,
    transactions: List<ParsedTransaction>,
    relics: List<RelicReward>,
    ownedBoonCount: Int,
    modifiers: CombatModifierBundle,
    modifier: Modifier = Modifier
) {
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }
    val todayEpochDay = today.toEpochDay()

    val recap = remember(tasks, activityEvents, activeRun, workouts, transactions, relics, ownedBoonCount, modifiers, today) {
        val doneTasksToday = tasks.filter { task ->
            task.completed && task.completedAtEpochMs?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == today
            } == true
        }
        val subtasksDoneToday = tasks.flatMap { it.subtasks }.count { sub ->
            sub.isCompleted && sub.completedAtEpochMs?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == today
            } == true
        }
        val dmgToday = doneTasksToday.sumOf { BossDamageEngine.calculateDamage(it, modifiers) } +
            subtasksDoneToday * BossDamageEngine.calculateSubtaskMicroDamage(modifiers)
        val ankiSignals = activityEvents.count { it.epochDay == todayEpochDay && it.source == "ANKI" }
        val workoutCountToday = workouts.count { w ->
            runCatching { LocalDate.parse(w.dateIso) == today }.getOrDefault(false)
        }
        val egpSpentTodayMinor = transactions
            .filter {
                it.currency.equals("EGP", ignoreCase = true) &&
                    it.direction == TransactionDirection.DEBIT &&
                    Instant.ofEpochMilli(it.timestampEpochMs).atZone(zone).toLocalDate() == today
            }
            .sumOf { it.amountMinorUnits }
        RecapMetrics(
            tasksDone = doneTasksToday.size,
            subtasksDone = subtasksDoneToday,
            damageDealt = dmgToday,
            stepsReady = activeRun?.availableSteps ?: 0,
            nodesCleared = activeRun?.nodesTraversedCount ?: 0,
            ankiSignals = ankiSignals,
            workoutsToday = workoutCountToday,
            egpSpentTodayMinor = egpSpentTodayMinor,
            relicsCount = relics.size,
            boonsCount = ownedBoonCount
        )
    }

    HabitatRpgMoodSurface(mood = HabitatRpgMood.TORCHSTONE_CAVERN) {
        val palette = LocalHabitatRpgPalette.current
        HabitatSectionCard(
            modifier = modifier.testTag("run_recap_card"),
            containerColor = palette.surface,
            contentColor = palette.inkPrimary,
            accentStripColor = palette.accentPrimary
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DAILY RUN RECAP",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentPrimary
                    )
                    Text(
                        text = today.toString(),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = palette.inkPrimary
                    )
                }
                Text(
                    text = "${recap.relicsCount} relics • ${recap.boonsCount} boons",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = palette.inkSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecapMetricTile("TASKS", "${recap.tasksDone}", "${recap.subtasksDone} sub", palette.verdant, Modifier.weight(1f))
                RecapMetricTile("DAMAGE", "${recap.damageDealt}", "HP today", palette.ember, Modifier.weight(1f))
                RecapMetricTile("MAP", "${recap.nodesCleared}/5", "${recap.stepsReady} steps", palette.frost, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecapMetricTile("ANKI", "${recap.ankiSignals}", "sync deltas", palette.arcane, Modifier.weight(1f))
                RecapMetricTile("WORKOUTS", "${recap.workoutsToday}", "today", palette.shield, Modifier.weight(1f))
                RecapMetricTile(
                    label = "OUTFLOW",
                    value = WrappedPrivacySanitizer.formatMinorUnitsCompact(recap.egpSpentTodayMinor, "EGP")
                        .removeSuffix(" EGP"),
                    sub = "EGP",
                    accentColor = palette.accentPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private data class RecapMetrics(
    val tasksDone: Int,
    val subtasksDone: Int,
    val damageDealt: Int,
    val stepsReady: Int,
    val nodesCleared: Int,
    val ankiSignals: Int,
    val workoutsToday: Int,
    val egpSpentTodayMinor: Long,
    val relicsCount: Int,
    val boonsCount: Int
)

@Composable
private fun RecapMetricTile(
    label: String,
    value: String,
    sub: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalHabitatRpgPalette.current
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = accentColor
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = palette.inkSecondary
        )
    }
}
