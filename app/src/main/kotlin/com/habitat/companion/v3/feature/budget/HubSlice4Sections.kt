package com.habitat.companion.v3.feature.budget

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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.data.hub.ExtensionManifestValidator
import com.habitat.companion.v3.core.design.components.HabitatBottomSheet
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.hub.ExtensionManifestDto
import com.habitat.companion.v3.integration.financealerts.FinanceAlertIngestion
import com.habitat.companion.v3.integration.financealerts.FinanceFormatting
import com.habitat.companion.v3.integration.financealerts.FinanceSmsScanResult

sealed interface ExtensionValidationBanner {
    data object Idle : ExtensionValidationBanner
    data class Verified(val manifest: ExtensionManifestDto) : ExtensionValidationBanner
    data class Rejected(val reason: String) : ExtensionValidationBanner
}

@Composable
fun FinanceBudgetLedgerCard(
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
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val summary = remember(transactions) { FinanceFormatting.summarize(transactions) }
    var showDryRunSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("finance_budget_ledger_card"),
        shape = tokens.cardShape(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = tokens.borderStroke(colors.border)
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
                    Text("Local Finance Ledger", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = if (financeSpokeEnabled) "On-device parsing active • 10-min sliding-window dedup" else "Spoke OFF • Test alerts safely via Dry-Run Paste below",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${summary.count}",
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    color = colors.gold
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = tokens.cardShape((tokens.cardCornerRadiusDp - 6.dp).coerceAtLeast(6.dp)),
                    color = colors.elevated,
                    border = tokens.borderStroke(colors.border)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("INFLOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(FinanceFormatting.formatEgp(summary.inflowMinorUnits), style = MaterialTheme.typography.titleSmall.tabular(), color = colors.positive)
                        }
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = tokens.cardShape((tokens.cardCornerRadiusDp - 6.dp).coerceAtLeast(6.dp)),
                    color = colors.elevated,
                    border = tokens.borderStroke(colors.border)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("OUTFLOW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(FinanceFormatting.formatEgp(summary.outflowMinorUnits), style = MaterialTheme.typography.titleSmall.tabular(), color = colors.danger)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showDryRunSheet = true },
                    border = BorderStroke(tokens.borderWidthDp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("finance_dry_run_button")
                ) {
                    Text("Dry-Run Paste", color = MaterialTheme.colorScheme.onSurface)
                }
                if (financeSpokeEnabled) {
                    OutlinedButton(
                        onClick = onOpenNotificationAccessSettings,
                        border = BorderStroke(tokens.borderWidthDp, colors.gold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("finance_notification_access_button")
                    ) {
                        Text("Notif Access", color = colors.gold)
                    }
                }
            }

            if (financeSpokeEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Foreground SMS Scan (Optional)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text("Uses READ_SMS only on pull/resume. NO background RECEIVE_SMS.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = smsScanEnabled,
                        onCheckedChange = onToggleSmsScan,
                        modifier = Modifier.testTag("finance_sms_scan_switch")
                    )
                }
                if (smsScanEnabled) {
                    OutlinedButton(
                        onClick = onRunSmsScanNow,
                        border = BorderStroke(tokens.borderWidthDp, colors.border),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("finance_scan_sms_now_button")
                    ) {
                        Text("Scan Recent SMS Inbox", color = colors.gold)
                    }
                }
                lastSmsScanResult?.let { res ->
                    val statusText = when (res) {
                        FinanceSmsScanResult.PermissionDenied -> "READ_SMS denied — inbox scan skipped."
                        is FinanceSmsScanResult.Error -> res.message
                        is FinanceSmsScanResult.Success ->
                            "Scanned ${res.scannedCount} SMS → ${res.insertedCount} new, ${res.duplicatesSkipped} deduped."
                    }
                    Text(statusText, style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (transactions.isNotEmpty()) {
                HorizontalDivider(color = colors.border, thickness = tokens.borderWidthDp)
                transactions.take(5).forEach { tx ->
                    val isCredit = tx.direction == TransactionDirection.CREDIT
                    val hasArabic = tx.merchantOrCounterparty.any { it in '\u0600'..'\u06FF' }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (hasArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Text(
                                    text = tx.merchantOrCounterparty,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = FinanceFormatting.sourceLabel(tx.source),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = FinanceFormatting.formatEgp(
                                    if (isCredit) tx.amountMinorUnits else -tx.amountMinorUnits,
                                    currency = tx.currency,
                                    signed = true
                                ),
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = if (isCredit) colors.positive else colors.danger
                            )
                        }
                        IconButton(onClick = { onDeleteTransaction(tx.dedupHash) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(
                    onClick = onClearAllTransactions,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
                ) {
                    Text("Clear Ledger", color = colors.danger)
                }
            }
        }
    }

    if (showDryRunSheet) {
        FinanceDryRunSheet(
            onDismiss = { showDryRunSheet = false },
            onSave = { tx ->
                onSaveParsedTransaction(tx)
                showDryRunSheet = false
            }
        )
    }
}

@Composable
private fun FinanceDryRunSheet(
    onDismiss: () -> Unit,
    onSave: (ParsedTransaction) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var sender by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    val preview = remember(sender, body) {
        if (body.isBlank()) null
        else FinanceAlertIngestion.parseInMemory(sender, body, System.currentTimeMillis())
    }

    HabitatBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.contentPaddingDp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Dry-Run Alert Parser", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "Paste a synthetic alert to test CIB Arabic, InstaPay, Telda, myCIB, or NBE Phone Cash parsing in memory. Raw text is never saved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = sender,
                onValueChange = { sender = it },
                label = { Text("Sender (e.g., InstaPay, CIB, Telda)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("dry_run_sender_input")
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Alert body (in-memory only)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("dry_run_body_input")
            )
            if (body.isNotBlank()) {
                if (preview != null) {
                    Text(
                        text = "Parsed: ${FinanceFormatting.sourceLabel(preview.source)} • ${preview.direction.name} • ${FinanceFormatting.formatEgp(preview.amountMinorUnits, preview.currency)} • ${preview.merchantOrCounterparty}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.positive
                    )
                } else {
                    Text(
                        text = "Discarded (OTP, decline, promo, balance-only, or unrecognized alert).",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.gold
                    )
                }
            }
            Button(
                onClick = { preview?.let(onSave) },
                enabled = preview != null,
                colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dry_run_save_button")
            ) {
                Text("Save Parsed Transaction")
            }
        }
    }
}

@Composable
fun DeclarativeExtensionsCard(
    banner: ExtensionValidationBanner,
    onImportManifestFile: () -> Unit,
    onValidateManifestJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var showPasteSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("declarative_extensions_card"),
        shape = tokens.cardShape(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = tokens.borderStroke(colors.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Declarative Extensions (Tier-2)", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Offline manifest validator (schema v${ExtensionManifestDto.CURRENT_SCHEMA_VERSION}, strict SHA-256 + poison-key + zero-DEX guard). Manifests never make network calls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onImportManifestFile,
                    border = BorderStroke(tokens.borderWidthDp, colors.border),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_extension_manifest_button")
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.gold)
                    Spacer(Modifier.width(6.dp))
                    Text("Pick JSON", color = MaterialTheme.colorScheme.onSurface)
                }
                OutlinedButton(
                    onClick = { showPasteSheet = true },
                    border = BorderStroke(tokens.borderWidthDp, colors.border),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("paste_extension_manifest_button")
                ) {
                    Text("Paste JSON", color = MaterialTheme.colorScheme.onSurface)
                }
            }

            when (banner) {
                ExtensionValidationBanner.Idle -> Unit
                is ExtensionValidationBanner.Verified -> {
                    Surface(
                        shape = RoundedCornerShape(tokens.cardCornerRadiusDp - 6.dp),
                        color = colors.positive.copy(alpha = 0.14f),
                        border = BorderStroke(tokens.borderWidthDp, colors.positive.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.positive, modifier = Modifier.size(18.dp))
                            Text(
                                text = "VERIFIED: ${banner.manifest.name} v${banner.manifest.version} (${banner.manifest.kind.name}) • SHA-256 ${banner.manifest.expectedSha256.take(12)}…",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                is ExtensionValidationBanner.Rejected -> {
                    Surface(
                        shape = RoundedCornerShape(tokens.cardCornerRadiusDp - 6.dp),
                        color = colors.danger.copy(alpha = 0.14f),
                        border = BorderStroke(tokens.borderWidthDp, colors.danger.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                            Text(banner.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }

    if (showPasteSheet) {
        var raw by remember { mutableStateOf("") }
        HabitatBottomSheet(onDismissRequest = { showPasteSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.contentPaddingDp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Validate Extension Manifest", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Strict offline check: rejects unknown keys, secrets, executable fields, wrong schemaVersion, and SHA-256 mismatches.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it },
                    label = { Text("Declarative manifest JSON") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("extension_manifest_input")
                )
                Button(
                    onClick = {
                        onValidateManifestJson(raw)
                        showPasteSheet = false
                    },
                    enabled = raw.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.gold),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("validate_extension_manifest_button")
                ) {
                    Text("Verify Offline")
                }
            }
        }
    }
}
