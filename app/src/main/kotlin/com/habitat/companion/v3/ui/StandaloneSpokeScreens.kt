package com.habitat.companion.v3.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.feature.budget.FinanceBudgetLedgerCard
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult

@Composable
fun StandaloneBudgetScreen(
    financeSpokeEnabled: Boolean,
    smsScanEnabled: Boolean,
    transactions: List<ParsedTransaction>,
    lastSmsScanResult: FinanceSmsScanResult?,
    onOpenNotificationAccessSettings: () -> Unit,
    onToggleSmsScan: (Boolean) -> Unit,
    onRunSmsScanNow: () -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onClearAllTransactions: () -> Unit,
    onSaveParsedTransaction: (ParsedTransaction) -> Unit,
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("standalone_budget_screen"),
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
                Text("BUDGET MODULE", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                Spacer(Modifier.height(4.dp))
                Text("Budget", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        item {
            FinanceBudgetLedgerCard(
                financeSpokeEnabled = financeSpokeEnabled,
                smsScanEnabled = smsScanEnabled,
                transactions = transactions,
                lastSmsScanResult = lastSmsScanResult,
                onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                onToggleSmsScan = onToggleSmsScan,
                onRunSmsScanNow = onRunSmsScanNow,
                onDeleteTransaction = onDeleteTransaction,
                onClearAllTransactions = onClearAllTransactions,
                onSaveParsedTransaction = onSaveParsedTransaction
            )
        }
        if (!financeSpokeEnabled) {
            item {
                EnableModuleCallout("Finance Alerts spoke is OFF. Activate it in Hub to enable live parsing.", onOpenHub)
            }
        }
    }
}

@Composable
fun StandaloneFitnessScreen(
    enabled: Boolean,
    state: SpokeDashboardState,
    onImportJson: () -> Unit,
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("standalone_fitness_screen"),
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
                Text("OPENGYM MODULE", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                Spacer(Modifier.height(4.dp))
                Text("Fitness", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (enabled) {
            item { OpenGymSpokeCard(state = state, onImportJson = onImportJson) }
        } else {
            item { EnableModuleCallout("openGym spoke is OFF. Activate it in Hub to import workout JSON backups.", onOpenHub) }
        }
    }
}

@Composable
fun StandaloneHealthScreen(
    enabled: Boolean,
    state: SpokeDashboardState,
    onRequestPermissions: () -> Unit,
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("standalone_health_screen"),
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
                Text("HEALTH CONNECT 1.1", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                Spacer(Modifier.height(4.dp))
                Text("Health", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (enabled) {
            item { HealthConnectSpokeCard(result = state.healthResult, onRequestPermissions = onRequestPermissions) }
        } else {
            item { EnableModuleCallout("Health Connect spoke is OFF. Activate it in Hub for read-only foreground telemetry.", onOpenHub) }
        }
    }
}

@Composable
fun StandaloneAnkiScreen(
    enabled: Boolean,
    state: SpokeDashboardState,
    onRequestPermission: () -> Unit,
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("standalone_anki_screen"),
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
                Text("ANKIDROID READ-ONLY", style = MaterialTheme.typography.labelMedium, color = colors.gold)
                Spacer(Modifier.height(4.dp))
                Text("Anki", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        if (enabled) {
            item {
                AnkiSpokeCard(
                    result = state.ankiResult,
                    deltaToday = state.ankiDeltaToday,
                    onRequestPermission = onRequestPermission
                )
            }
        } else {
            item { EnableModuleCallout("AnkiDroid spoke is OFF. Activate it in Hub to read review counts.", onOpenHub) }
        }
    }
}

@Composable
private fun EnableModuleCallout(message: String, onOpenHub: () -> Unit) {
    val tokens = LocalHabitatStyleTokens.current
    HabitatSegmentedCard(position = SegmentPosition.SINGLE, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(tokens.contentPaddingDp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HabitatExpressiveButton(onClick = onOpenHub, outlined = true) {
                Text("Go to Hub", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
