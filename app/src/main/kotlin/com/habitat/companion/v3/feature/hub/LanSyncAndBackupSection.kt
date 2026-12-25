package com.habitat.companion.v3.feature.hub

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.data.backup.DriveAppDataClient
import com.habitat.companion.v3.core.data.backup.EncryptedBackupEnvelope
import com.habitat.companion.v3.core.data.sync.LanHostSession
import com.habitat.companion.v3.core.data.sync.LanSyncOutcome
import com.habitat.companion.v3.core.data.sync.LanSyncTransport
import com.habitat.companion.v3.core.data.sync.QrCodeRenderer
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.sync.LanPairingCodec
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import kotlinx.coroutines.launch

/**
 * Encrypted LAN QR Pairing, Paired Devices (Revoke), Encrypted `.hbtenc` Backup,
 * and Google Drive `appDataFolder` setup status cards (Slice 6 — RC1).
 *
 * ZERO CAMERA permission, ZERO Play Services, ZERO background daemons.
 */
@Composable
fun LanQrPairingCard(
    localDeviceId: String,
    pairedDevices: List<PairedDeviceRecord>,
    seenNonces: Set<String>,
    pendingDeepLinkUri: String?,
    onClearPendingDeepLink: () -> Unit,
    onExportCurrentSnapshot: suspend () -> com.habitat.companion.v3.core.data.backup.HabitatBackupDto,
    onApplyMergedSync: suspend (LanSyncOutcome.Success) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var showPairingDialog by rememberSaveable { mutableStateOf(false) }
    var dialogInitialPaste by rememberSaveable { mutableStateOf("") }
    var lastSyncBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    LaunchedEffect(pendingDeepLinkUri) {
        if (!pendingDeepLinkUri.isNullOrBlank()) {
            dialogInitialPaste = pendingDeepLinkUri
            showPairingDialog = true
            onClearPendingDeepLink()
        }
    }

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = colors.gold,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LAN QR Sync (Phone ↔ Tablet)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "ECDH P-256 + AES-256-GCM over Wi-Fi • Zero camera permission • Zero cloud",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HabitatExpressiveButton(
                    onClick = {
                        dialogInitialPaste = ""
                        showPairingDialog = true
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "lan_qr_open_button"
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pair / Sync")
                }
            }

            lastSyncBanner?.let { (ok, msg) ->
                Surface(
                    shape = tokens.cardShape(12.dp),
                    color = (if (ok) colors.positive else colors.danger).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("lan_sync_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (ok) colors.positive else colors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            if (pairedDevices.isNotEmpty()) {
                Text(
                    text = "Paired Devices (${pairedDevices.count { !it.revoked }} active)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                pairedDevices.forEach { device ->
                    Surface(
                        shape = tokens.cardShape(12.dp),
                        color = colors.elevated,
                        border = tokens.borderStroke(colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Devices,
                                contentDescription = null,
                                tint = if (device.revoked) colors.danger else colors.positive,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = device.deviceLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (device.revoked) "Revoked" else "Active lease",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (device.revoked) colors.danger else colors.positive
                                )
                            }
                            if (!device.revoked) {
                                TextButton(
                                    onClick = {
                                        onRevokeDevice(device.deviceId)
                                        onShowMessage("Revoked ${device.deviceLabel}.")
                                    },
                                    modifier = Modifier.testTag("revoke_device_${device.deviceId}")
                                ) {
                                    Text("Revoke", color = colors.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPairingDialog) {
        LanQrPairingDialog(
            localDeviceId = localDeviceId,
            seenNonces = seenNonces,
            pairedDevices = pairedDevices,
            initialPasteUri = dialogInitialPaste,
            onExportCurrentSnapshot = onExportCurrentSnapshot,
            onApplyMergedSync = { outcome ->
                onApplyMergedSync(outcome)
                val s = outcome.mergeResult.stats
                lastSyncBanner = true to
                    "Synced with ${outcome.peerLabel}: ${s.mergedTasks} tasks, ${s.mergedBosses} bosses, ${s.mergedTransactions} txs (${s.collapsedDuplicateTransactions} dupes collapsed)."
                showPairingDialog = false
            },
            onSyncError = { msg ->
                lastSyncBanner = false to msg
            },
            onDismiss = { showPairingDialog = false }
        )
    }
}

@Composable
private fun LanQrPairingDialog(
    localDeviceId: String,
    seenNonces: Set<String>,
    pairedDevices: List<PairedDeviceRecord>,
    initialPasteUri: String,
    onExportCurrentSnapshot: suspend () -> com.habitat.companion.v3.core.data.backup.HabitatBackupDto,
    onApplyMergedSync: suspend (LanSyncOutcome.Success) -> Unit,
    onSyncError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    val deviceLabel = remember {
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim().take(48)
    }

    var modeHost by rememberSaveable { mutableStateOf(initialPasteUri.isBlank()) }
    var hostSession by remember { mutableStateOf<LanHostSession?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var pasteInput by rememberSaveable { mutableStateOf(initialPasteUri) }

    val qrBitmap = remember(hostSession?.pairingUri) {
        hostSession?.pairingUri?.let { uri ->
            QrCodeRenderer.encodeToBitmap(content = uri, sizePx = 440)?.asImageBitmap()
        }
    }

    DisposableEffect(modeHost) {
        if (modeHost) {
            if (!LanSyncTransport.isLocalWifiConnected(context)) {
                isError = true
                statusMessage = LanSyncTransport.PEER_UNREACHABLE_MESSAGE
            } else {
                val opened = LanSyncTransport.openHostSession(
                    localDeviceId = localDeviceId,
                    localDeviceLabel = deviceLabel
                )
                opened.onSuccess { session ->
                    hostSession = session
                    isError = false
                    statusMessage = "Waiting for peer on ${session.payload.host}:${session.payload.port}…"
                    isBusy = true
                    scope.launch {
                        val outcome = LanSyncTransport.awaitSingleHostExchange(
                            session = session,
                            localSnapshotProvider = onExportCurrentSnapshot,
                            seenNonces = seenNonces,
                            pairedDevices = pairedDevices
                        )
                        isBusy = false
                        when (outcome) {
                            is LanSyncOutcome.Success -> onApplyMergedSync(outcome)
                            is LanSyncOutcome.Failure -> {
                                isError = true
                                statusMessage = outcome.userMessage
                                onSyncError(outcome.userMessage)
                            }
                        }
                    }
                }.onFailure { err ->
                    isError = true
                    statusMessage = err.message ?: LanSyncTransport.PEER_UNREACHABLE_MESSAGE
                }
            }
        }
        onDispose {
            hostSession?.close()
            hostSession = null
        }
    }

    AlertDialog(
        onDismissRequest = {
            hostSession?.close()
            onDismiss()
        },
        containerColor = colors.elevated,
        title = {
            Text(
                text = if (modeHost) "Host Encrypted QR Sync" else "Join Paired Device",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HabitatExpressiveButton(
                        onClick = { modeHost = true },
                        outlined = !modeHost,
                        modifier = Modifier.weight(1f),
                        testTag = "lan_mode_host_button"
                    ) {
                        Text("Show QR", color = if (modeHost) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                    HabitatExpressiveButton(
                        onClick = { modeHost = false },
                        outlined = modeHost,
                        modifier = Modifier.weight(1f),
                        testTag = "lan_mode_join_button"
                    ) {
                        Text("Paste Code", color = if (!modeHost) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }

                if (modeHost) {
                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, tokens.cardShape(14.dp))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "Ephemeral LAN pairing QR code",
                                modifier = Modifier.size(196.dp).testTag("lan_qr_bitmap")
                            )
                        }
                        hostSession?.let { session ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${session.payload.host}:${session.payload.port}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = colors.gold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(session.pairingUri))
                                    },
                                    modifier = Modifier.testTag("lan_copy_code_button")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy pairing code")
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, session.pairingUri)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, "Share Pairing Code"))
                                        }
                                    },
                                    modifier = Modifier.testTag("lan_share_code_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = "Share pairing code")
                                }
                            }
                        }
                    }
                    Text(
                        text = "Scan with the other device's stock camera (opens Habitat V3 via habitatv3://pair) or copy & paste the pairing code. API keys are never transmitted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { pasteInput = it },
                        label = { Text("Pairing URI (habitatv3://pair?...)") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("lan_paste_uri_input")
                    )
                    HabitatExpressiveButton(
                        onClick = {
                            val parsed = LanPairingCodec.decodeUri(pasteInput)
                            parsed.onFailure { err ->
                                isError = true
                                statusMessage = err.message ?: "Invalid pairing URI."
                            }.onSuccess { payload ->
                                isBusy = true
                                isError = false
                                statusMessage = "Connecting to ${payload.host}:${payload.port}…"
                                scope.launch {
                                    val snapshot = onExportCurrentSnapshot()
                                    val outcome = LanSyncTransport.connectAndSync(
                                        payload = payload,
                                        localDeviceId = localDeviceId,
                                        localDeviceLabel = deviceLabel,
                                        localSnapshot = snapshot,
                                        seenNonces = seenNonces,
                                        pairedDevices = pairedDevices
                                    )
                                    isBusy = false
                                    when (outcome) {
                                        is LanSyncOutcome.Success -> onApplyMergedSync(outcome)
                                        is LanSyncOutcome.Failure -> {
                                            isError = true
                                            statusMessage = outcome.userMessage
                                            onSyncError(outcome.userMessage)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isBusy && pasteInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "lan_connect_sync_button"
                    ) {
                        Text("Connect & Sync Now")
                    }
                }

                if (isBusy) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(statusMessage ?: "Working…", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) colors.danger else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                hostSession?.close()
                onDismiss()
            }) { Text("Close") }
        }
    )
}

@Composable
fun EncryptedBackupCard(
    statusBanner: Pair<Boolean, String>?,
    onRequestExportEncrypted: (passphrase: String) -> Unit,
    onRequestImportEncrypted: (passphrase: String) -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    var dialogMode by rememberSaveable { mutableStateOf<String?>(null) } // "EXPORT" or "IMPORT"

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EnhancedEncryption,
                    contentDescription = null,
                    tint = colors.gold,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Encrypted Backup (.hbtenc)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "PBKDF2-HMAC-SHA256 (${EncryptedBackupEnvelope.DEFAULT_ITERATIONS / 1000}k) + AES-256-GCM • Double poison-key guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HabitatExpressiveButton(
                    onClick = { dialogMode = "EXPORT" },
                    modifier = Modifier.weight(1f),
                    testTag = "export_hbtenc_button"
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export .hbtenc")
                }
                HabitatExpressiveButton(
                    onClick = { dialogMode = "IMPORT" },
                    outlined = true,
                    modifier = Modifier.weight(1f),
                    testTag = "import_hbtenc_button"
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import", color = MaterialTheme.colorScheme.onSurface)
                }
            }

            statusBanner?.let { (ok, msg) ->
                Surface(
                    shape = tokens.cardShape(12.dp),
                    color = (if (ok) colors.positive else colors.danger).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("hbtenc_status_banner")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    if (dialogMode != null) {
        var pass by rememberSaveable { mutableStateOf("") }
        var confirm by rememberSaveable { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val isExport = dialogMode == "EXPORT"

        AlertDialog(
            onDismissRequest = { dialogMode = null },
            containerColor = colors.elevated,
            title = {
                Text(
                    if (isExport) "Encrypt Backup (.hbtenc)" else "Unlock Encrypted Backup",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it; error = null },
                        label = { Text("Passphrase (min 6 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("hbtenc_passphrase_input")
                    )
                    if (isExport) {
                        OutlinedTextField(
                            value = confirm,
                            onValueChange = { confirm = it; error = null },
                            label = { Text("Confirm passphrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("hbtenc_confirm_input")
                        )
                    }
                    error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.danger)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            pass.length < EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH ->
                                error = "Passphrase must be at least ${EncryptedBackupEnvelope.MIN_PASSPHRASE_LENGTH} characters."
                            isExport && pass != confirm ->
                                error = "Passphrases do not match."
                            else -> {
                                val chosen = pass
                                dialogMode = null
                                if (isExport) onRequestExportEncrypted(chosen)
                                else onRequestImportEncrypted(chosen)
                            }
                        }
                    },
                    modifier = Modifier.testTag("hbtenc_dialog_confirm_button")
                ) {
                    Text(if (isExport) "Continue to Save" else "Pick .hbtenc File")
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogMode = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun DriveAppDataCard() {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current

    HabitatSegmentedCard(
        position = SegmentPosition.SINGLE,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google Drive appDataFolder",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "REST client ready (host-pinned ${DriveAppDataClient.DRIVE_HOST}) • Not configured",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.gold
                    )
                }
            }
            Surface(
                shape = tokens.cardShape(12.dp),
                color = colors.elevated,
                border = tokens.borderStroke(colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Add your Google Cloud OAuth Client ID (com.habitat.companion.v3, scope drive.appdata) to enable live cloud sign-in; encrypted .hbtenc local backup works immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
