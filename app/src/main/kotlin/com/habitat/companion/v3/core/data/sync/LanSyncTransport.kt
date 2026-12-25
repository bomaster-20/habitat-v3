package com.habitat.companion.v3.core.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.domain.sync.LanPairingCodec
import com.habitat.companion.v3.core.domain.sync.LanPairingGuard
import com.habitat.companion.v3.core.domain.sync.LanPairingPayload
import com.habitat.companion.v3.core.domain.sync.PairedDeviceRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPair
import java.security.SecureRandom
import java.util.Base64

data class LanHostSession(
    val serverSocket: ServerSocket,
    val keyPair: KeyPair,
    val payload: LanPairingPayload,
    val pairingUri: String
) {
    fun close() {
        runCatching { serverSocket.close() }
    }
}

sealed interface LanSyncOutcome {
    data class Success(
        val peerDeviceId: String,
        val peerLabel: String,
        val mergeResult: LanSyncMergeResult,
        val updatedPairingPayload: LanPairingPayload
    ) : LanSyncOutcome

    data class Failure(val userMessage: String) : LanSyncOutcome
}

/**
 * Foreground-only on-demand LAN socket transport (ADR-0006).
 * ZERO background services, ZERO persistent listeners — sockets exist strictly
 * while the user has the Pairing / Sync sheet open.
 */
object LanSyncTransport {

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 12_000
    const val PEER_UNREACHABLE_MESSAGE =
        "Peer unreachable — verify both devices share the same Wi-Fi with AP isolation off. Local use is unaffected."

    fun isLocalWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun findLocalLanIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (LanPairingCodec.isAllowedLanHost(host)) return host
                    }
                }
            }
            null
        }.getOrNull()
    }

    fun generateOneTimeNonce(): String {
        val bytes = ByteArray(18)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun openHostSession(
        localDeviceId: String,
        localDeviceLabel: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        leaseDurationMs: Long = LanPairingPayload.DEFAULT_LEASE_MS
    ): Result<LanHostSession> {
        val ip = findLocalLanIpv4Address()
            ?: return Result.failure(IllegalStateException("Connect to a local Wi-Fi network first to host QR pairing."))
        return runCatching {
            val server = ServerSocket()
            server.reuseAddress = true
            server.bind(InetSocketAddress(ip, 0))
            val keyPair = LanSyncCrypto.generateEcdhKeyPair()
            val payload = LanPairingPayload(
                host = ip,
                port = server.localPort,
                publicKeyB64 = LanSyncCrypto.encodePublicKeyB64(keyPair.public),
                oneTimeNonce = generateOneTimeNonce(),
                deviceId = localDeviceId,
                deviceLabel = localDeviceLabel.take(48),
                leaseExpiresAtEpochMs = nowEpochMs + leaseDurationMs.coerceAtMost(LanPairingPayload.MAX_LEASE_MS)
            )
            val uri = LanPairingCodec.encodeUri(payload)
            LanHostSession(server, keyPair, payload, uri)
        }
    }

    /**
     * Accepts a single authenticated peer sync while the host sheet is open.
     * Both sides exchange allow-listed HabitatBackupDto snapshots strictly over AES-256-GCM.
     */
    suspend fun awaitSingleHostExchange(
        session: LanHostSession,
        localSnapshotProvider: suspend () -> HabitatBackupDto,
        seenNonces: Set<String>,
        pairedDevices: List<PairedDeviceRecord>,
        nowEpochMs: () -> Long = { System.currentTimeMillis() }
    ): LanSyncOutcome = withContext(Dispatchers.IO) {
        try {
            session.serverSocket.soTimeout = 90_000
            val socket = session.serverSocket.accept()
            socket.use { sock ->
                sock.soTimeout = READ_TIMEOUT_MS
                val input = DataInputStream(sock.getInputStream())
                val output = DataOutputStream(sock.getOutputStream())

                // 1. Read client hello (deviceId, label, ephemeral pubkey, echoed nonce)
                val clientDeviceId = readBoundedUtf(input, 128)
                val clientLabel = readBoundedUtf(input, 128)
                val clientPubB64 = readBoundedUtf(input, 512)
                val echoedNonce = readBoundedUtf(input, 128)

                if (echoedNonce != session.payload.oneTimeNonce) {
                    return@withContext LanSyncOutcome.Failure("Pairing nonce mismatch — generate a fresh QR code.")
                }
                if (session.payload.isExpired(nowEpochMs())) {
                    return@withContext LanSyncOutcome.Failure("Pairing lease expired — generate a fresh QR code.")
                }
                val peerRecord = pairedDevices.firstOrNull { it.deviceId == clientDeviceId }
                if (peerRecord != null && peerRecord.revoked) {
                    return@withContext LanSyncOutcome.Failure("That device is revoked. Re-pair explicitly to allow sync.")
                }
                if (echoedNonce in seenNonces) {
                    return@withContext LanSyncOutcome.Failure("Pairing nonce already used — generate a fresh QR code.")
                }

                val peerPub = LanSyncCrypto.decodePublicKeyB64(clientPubB64)
                val sessionKey = LanSyncCrypto.deriveSessionKey(session.keyPair, peerPub, echoedNonce)
                val cipher = LanSessionCipher(
                    sessionKey = sessionKey,
                    sendDirection = LanSyncCrypto.DIR_HOST_TO_CLIENT,
                    recvDirection = LanSyncCrypto.DIR_CLIENT_TO_HOST
                )

                // 2. Receive encrypted client HabitatBackupDto
                val clientFrame = readFrame(input)
                val clientJson = cipher.decryptString(clientFrame)
                val remoteDto = BackupCodec.importFromJson(clientJson).getOrElse {
                    return@withContext LanSyncOutcome.Failure("Rejected peer payload: ${it.message}")
                }

                // 3. Merge deterministically and send back encrypted merged snapshot
                val localDto = localSnapshotProvider()
                val merged = LanSyncMerger.merge(localDto, remoteDto)
                val mergedJson = BackupCodec.exportToJson(merged.merged)
                writeFrame(output, cipher.encryptString(mergedJson))
                output.flush()

                val peerPayload = session.payload.copy(
                    deviceId = clientDeviceId,
                    deviceLabel = clientLabel,
                    publicKeyB64 = clientPubB64
                )
                LanSyncOutcome.Success(
                    peerDeviceId = clientDeviceId,
                    peerLabel = clientLabel,
                    mergeResult = merged,
                    updatedPairingPayload = peerPayload
                )
            }
        } catch (ex: LanCryptoException) {
            LanSyncOutcome.Failure(ex.message ?: "Encrypted handshake failed.")
        } catch (_: Exception) {
            LanSyncOutcome.Failure(PEER_UNREACHABLE_MESSAGE)
        }
    }

    /**
     * Connects to a hosting peer using a validated ephemeral pairing payload.
     */
    suspend fun connectAndSync(
        payload: LanPairingPayload,
        localDeviceId: String,
        localDeviceLabel: String,
        localSnapshot: HabitatBackupDto,
        seenNonces: Set<String>,
        pairedDevices: List<PairedDeviceRecord>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): LanSyncOutcome = withContext(Dispatchers.IO) {
        LanPairingGuard.validateForSession(payload, nowEpochMs, seenNonces, pairedDevices)
            .getOrElse { err ->
                return@withContext LanSyncOutcome.Failure(err.message ?: "Invalid pairing code.")
            }

        try {
            val hostKey = LanSyncCrypto.decodePublicKeyB64(payload.publicKeyB64)
            val localKeyPair = LanSyncCrypto.generateEcdhKeyPair()
            val localPubB64 = LanSyncCrypto.encodePublicKeyB64(localKeyPair.public)
            val sessionKey = LanSyncCrypto.deriveSessionKey(localKeyPair, hostKey, payload.oneTimeNonce)
            val cipher = LanSessionCipher(
                sessionKey = sessionKey,
                sendDirection = LanSyncCrypto.DIR_CLIENT_TO_HOST,
                recvDirection = LanSyncCrypto.DIR_HOST_TO_CLIENT
            )

            // Pre-validate local payload through strict allow-list & poison-key guard
            val localJson = BackupCodec.exportToJson(localSnapshot)

            Socket().use { socket ->
                socket.connect(InetSocketAddress(payload.host, payload.port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS
                val output = DataOutputStream(socket.getOutputStream())
                val input = DataInputStream(socket.getInputStream())

                writeBoundedUtf(output, localDeviceId)
                writeBoundedUtf(output, localDeviceLabel.take(48))
                writeBoundedUtf(output, localPubB64)
                writeBoundedUtf(output, payload.oneTimeNonce)
                writeFrame(output, cipher.encryptString(localJson))
                output.flush()

                val hostFrame = readFrame(input)
                val mergedJson = cipher.decryptString(hostFrame)
                val mergedDto = BackupCodec.importFromJson(mergedJson).getOrElse {
                    return@withContext LanSyncOutcome.Failure("Rejected host payload: ${it.message}")
                }
                val finalMerge = LanSyncMerger.merge(localSnapshot, mergedDto)
                LanSyncOutcome.Success(
                    peerDeviceId = payload.deviceId,
                    peerLabel = payload.deviceLabel,
                    mergeResult = finalMerge,
                    updatedPairingPayload = payload
                )
            }
        } catch (ex: LanCryptoException) {
            LanSyncOutcome.Failure(ex.message ?: "Encrypted LAN handshake failed.")
        } catch (_: Exception) {
            LanSyncOutcome.Failure(PEER_UNREACHABLE_MESSAGE)
        }
    }

    private fun writeBoundedUtf(out: DataOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readBoundedUtf(input: DataInputStream, maxBytes: Int): String {
        val len = input.readInt()
        if (len < 0 || len > maxBytes) throw LanCryptoException("Invalid LAN header field length")
        val buf = ByteArray(len)
        input.readFully(buf)
        return String(buf, Charsets.UTF_8)
    }

    private fun writeFrame(out: DataOutputStream, frame: EncryptedLanFrame) {
        out.writeByte(frame.direction.toInt())
        out.writeLong(frame.sequenceNumber)
        out.writeInt(frame.ciphertextWithTag.size)
        out.write(frame.ciphertextWithTag)
    }

    private fun readFrame(input: DataInputStream): EncryptedLanFrame {
        val dir = input.readByte()
        val seq = input.readLong()
        val len = input.readInt()
        if (len <= 0 || len > LanSyncCrypto.MAX_FRAME_BYTES + 32) {
            throw LanCryptoException("Encrypted LAN frame length out of bounds")
        }
        val buf = ByteArray(len)
        input.readFully(buf)
        return EncryptedLanFrame(sequenceNumber = seq, direction = dir, ciphertextWithTag = buf)
    }
}
