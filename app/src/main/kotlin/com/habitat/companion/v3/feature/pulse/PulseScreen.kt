package com.habitat.companion.v3.feature.pulse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.R
import com.habitat.companion.v3.core.design.components.HabitatActivityHeatmap
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.integration.ActivityEvent
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.rpg.CombatModifierBundle
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.feature.budget.FinanceBudgetLedgerCard
import com.habitat.companion.v3.feature.rpg.RunRecapCard
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult
import com.habitat.companion.v3.ui.HealthConnectSpokeCard
import com.habitat.companion.v3.ui.OpenGymSpokeCard
import com.habitat.companion.v3.ui.SpokeDashboardState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Unified Pulse view (Slice 5A default middle tab):
 * Combines the live 12-week Activity Heatmap with cards for active
 * openGym, Health Connect, and Egypt Finance modules.
 */
@Composable
fun PulseScreen(
    tasks: List<HabitatTask>,
    activityEvents: List<ActivityEvent>,
    enabledSpokes: Set<IntegrationId>,
    spokeState: SpokeDashboardState,
    financeSmsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    onImportOpenGymJson: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleFinanceSmsScan: (Boolean) -> Unit,
    onRunFinanceSmsScanNow: () -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onClearAllTransactions: () -> Unit,
    onSaveParsedTransaction: (ParsedTransaction) -> Unit,
    onOpenHubSpokes: () -> Unit,
    activeRun: DungeonRunState? = null,
    relics: List<RelicReward> = emptyList(),
    ownedBoonCount: Int = 0,
    modifiers: CombatModifierBundle = CombatModifierBundle.ZERO,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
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

    val totalEvents = remember(countsByDate) { countsByDate.values.sum() }
    val doneToday = countsByDate[today] ?: 0

    val fitnessOn = IntegrationId.FITNESS_OPENGYM in enabledSpokes
    val healthOn = IntegrationId.HEALTH_CONNECT in enabledSpokes
    val financeOn = IntegrationId.FINANCE_ALERTS in enabledSpokes
    val anyPulseSpokeActive = fitnessOn || healthOn || financeOn

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("pulse_screen"),
        contentPadding = PaddingValues(
            start = tokens.contentPaddingDp,
            end = tokens.contentPaddingDp,
            top = tokens.contentPaddingDp,
            bottom = tokens.contentPaddingDp + 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.itemGapDp + 4.dp)
    ) {
        item {
            Column {
                Text(
                    text = "HABITAT TELEMETRY",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.gold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.pulse_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Quick tabular pulse KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(tokens.itemGapDp)
            ) {
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("TODAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(doneToday.toString(), style = MaterialTheme.typography.headlineMedium.tabular(), color = colors.positive)
                    }
                }
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("12W SIGNALS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(totalEvents.toString(), style = MaterialTheme.typography.headlineMedium.tabular(), color = colors.gold)
                    }
                }
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("WORKOUTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(spokeState.workoutSessions.size.toString(), style = MaterialTheme.typography.headlineMedium.tabular(), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        // 12-week Activity Heatmap
        item {
            HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
                HabitatActivityHeatmap(
                    countsByDate = countsByDate,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        // Hades-style real-data End-of-Day Run Recap
        item {
            RunRecapCard(
                tasks = tasks,
                activityEvents = activityEvents,
                activeRun = activeRun,
                workouts = spokeState.workoutSessions,
                transactions = transactions,
                relics = relics,
                ownedBoonCount = ownedBoonCount,
                modifiers = modifiers
            )
        }

        if (fitnessOn) {
            item {
                OpenGymSpokeCard(
                    state = spokeState,
                    onImportJson = onImportOpenGymJson
                )
            }
        }

        if (healthOn) {
            item {
                HealthConnectSpokeCard(
                    result = spokeState.healthResult,
                    onRequestPermissions = onRequestHealthPermissions
                )
            }
        }

        if (financeOn) {
            item {
                FinanceBudgetLedgerCard(
                    financeSpokeEnabled = true,
                    smsScanEnabled = financeSmsScanEnabled,
                    transactions = transactions,
                    lastSmsScanResult = spokeState.lastFinanceSmsResult,
                    onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                    onToggleSmsScan = onToggleFinanceSmsScan,
                    onRunSmsScanNow = onRunFinanceSmsScanNow,
                    onDeleteTransaction = onDeleteTransaction,
                    onClearAllTransactions = onClearAllTransactions,
                    onSaveParsedTransaction = onSaveParsedTransaction
                )
            }
        }

        if (!anyPulseSpokeActive) {
            item {
                HabitatSegmentedCard(
                    position = SegmentPosition.SINGLE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pulse_empty_modules_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Insights, contentDescription = null, tint = colors.gold, modifier = Modifier.size(26.dp))
                            Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = colors.positive, modifier = Modifier.size(26.dp))
                        }
                        Text(
                            text = "No Pulse modules active yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Enable openGym, Health Connect, or Egypt Finance Alerts in Hub to bring workouts, health telemetry, and your EGP ledger here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HabitatExpressiveButton(
                            onClick = onOpenHubSpokes,
                            testTag = "pulse_open_hub_button"
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Open Spoke Registry", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
