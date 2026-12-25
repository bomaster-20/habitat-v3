package com.habitat.companion.v3.core.domain.sync

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin ephemeral LAN QR pairing protocol, deep-link URI codec, and
 * paired-device registry with explicit TTL, replay protection, and revocation (ADR-0006).
 *
 * ZERO android.* imports allowed anywhere inside core/domain/.
 */
data class LanPairingPayload(
    val host: String,
    val port: Int,
    val publicKeyB64: String,
    val oneTimeNonce: String,
    val deviceId: String,
    val deviceLabel: String,
    val leaseExpiresAtEpochMs: Long,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val DEFAULT_LEASE_MS: Long = 10 * 60 * 1000L // 10 minutes
        const val MAX_LEASE_MS: Long = 60 * 60 * 1000L // 1 hour hard cap
        const val URI_SCHEME: String = "habitatv3"
        const val URI_HOST: String = "pair"
    }

    fun isExpired(nowEpochMs: Long): Boolean = nowEpochMs >= leaseExpiresAtEpochMs
}

data class PairedDeviceRecord(
    val deviceId: String,
    val deviceLabel: String,
    val publicKeyB64: String,
    val pairedAtEpochMs: Long,
    val leaseExpiresAtEpochMs: Long,
    val revoked: Boolean = false
)

sealed class PairingValidationError(open val message: String) {
    data class InvalidUri(val reason: String) : PairingValidationError("Invalid pairing code: $reason")
    data class UnsupportedVersion(val version: Int) : PairingValidationError("Unsupported pairing schemaVersion: $version")
    data class DisallowedHost(val host: String) : PairingValidationError("Host '$host' is not a valid local Wi-Fi/LAN address")
    data object ExpiredLease : PairingValidationError("Pairing code has expired — generate a fresh QR code")
    data object ReplayedNonce : PairingValidationError("Pairing nonce was already used — generate a fresh QR code")
    data object DeviceRevoked : PairingValidationError("This paired device has been revoked")
}

class PairingException(val error: PairingValidationError) : RuntimeException(error.message)

object LanPairingCodec {

    fun encodeUri(payload: LanPairingPayload): String {
        validateStaticFields(payload).getOrThrow()
        fun enc(v: String): String = URLEncoder.encode(v, StandardCharsets.UTF_8.name())
        return buildString {
            append("${LanPairingPayload.URI_SCHEME}://${LanPairingPayload.URI_HOST}?")
            append("v=${payload.schemaVersion}")
            append("&host=${enc(payload.host)}")
            append("&port=${payload.port}")
            append("&pk=${enc(payload.publicKeyB64)}")
            append("&nonce=${enc(payload.oneTimeNonce)}")
            append("&did=${enc(payload.deviceId)}")
            append("&label=${enc(payload.deviceLabel.take(48))}")
            append("&exp=${payload.leaseExpiresAtEpochMs}")
        }
    }

    fun decodeUri(rawInput: String): Result<LanPairingPayload> {
        val trimmed = rawInput.trim()
        val prefix = "${LanPairingPayload.URI_SCHEME}://${LanPairingPayload.URI_HOST}?"
        if (!trimmed.startsWith(prefix)) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Must start with $prefix")))
        }
        val queryString = trimmed.removePrefix(prefix)
        val params = LinkedHashMap<String, String>()
        for (pair in queryString.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            if (idx <= 0) {
                return Result.failure(PairingException(PairingValidationError.InvalidUri("Malformed query parameter")))
            }
            val key = pair.substring(0, idx)
            val value = try {
                URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
            } catch (ex: Exception) {
                return Result.failure(PairingException(PairingValidationError.InvalidUri("Invalid URL encoding")))
            }
            params[key] = value
        }

        val version = params["v"]?.toIntOrNull()
            ?: return Result.failure(PairingException(PairingValidationError.InvalidUri("Missing schema version")))
        if (version != LanPairingPayload.CURRENT_SCHEMA_VERSION) {
            return Result.failure(PairingException(PairingValidationError.UnsupportedVersion(version)))
        }
        val host = params["host"].orEmpty().trim()
        val port = params["port"]?.toIntOrNull()
            ?: return Result.failure(PairingException(PairingValidationError.InvalidUri("Missing port")))
        val pk = params["pk"].orEmpty().trim()
        val nonce = params["nonce"].orEmpty().trim()
        val did = params["did"].orEmpty().trim()
        val label = params["label"].orEmpty().trim().ifEmpty { "Habitat Device" }.take(48)
        val exp = params["exp"]?.toLongOrNull()
            ?: return Result.failure(PairingException(PairingValidationError.InvalidUri("Missing lease expiry")))

        val payload = LanPairingPayload(
            host = host,
            port = port,
            publicKeyB64 = pk,
            oneTimeNonce = nonce,
            deviceId = did,
            deviceLabel = label,
            leaseExpiresAtEpochMs = exp,
            schemaVersion = version
        )
        return validateStaticFields(payload)
    }

    fun validateStaticFields(payload: LanPairingPayload): Result<LanPairingPayload> {
        if (payload.schemaVersion != LanPairingPayload.CURRENT_SCHEMA_VERSION) {
            return Result.failure(PairingException(PairingValidationError.UnsupportedVersion(payload.schemaVersion)))
        }
        if (payload.port !in 1..65535) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Port out of range")))
        }
        if (payload.host.isBlank() || !isAllowedLanHost(payload.host)) {
            return Result.failure(PairingException(PairingValidationError.DisallowedHost(payload.host)))
        }
        if (payload.publicKeyB64.length < 32 || payload.publicKeyB64.length > 512) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Invalid public key")))
        }
        if (payload.oneTimeNonce.length < 12 || payload.oneTimeNonce.length > 128) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Invalid nonce")))
        }
        if (payload.deviceId.isBlank() || payload.deviceId.length > 80) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Invalid deviceId")))
        }
        if (payload.leaseExpiresAtEpochMs <= 0L) {
            return Result.failure(PairingException(PairingValidationError.InvalidUri("Invalid lease expiry")))
        }
        return Result.success(payload)
    }

    /**
     * Restricts pairing connections strictly to private LAN / link-local / loopback addresses
     * so untrusted QR codes cannot trigger outbound connections to arbitrary public hosts.
     */
    fun isAllowedLanHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h == "localhost" || h == "127.0.0.1" || h == "::1") return true
        // IPv4 literal check
        val parts = h.split('.')
        if (parts.size == 4) {
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val (a, b) = octets[0] to octets[1]
            return a == 10 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254) ||
                a == 127
        }
        // Basic IPv6 link-local / ULA literal check
        if (h.contains(':')) {
            val cleaned = h.substringBefore('%')
            return cleaned.startsWith("fe80:") ||
                cleaned.startsWith("fc") ||
                cleaned.startsWith("fd") ||
                cleaned == "::1"
        }
        return false
    }
}

object LanPairingGuard {

    fun validateForSession(
        payload: LanPairingPayload,
        nowEpochMs: Long,
        seenNonces: Set<String>,
        devices: List<PairedDeviceRecord>
    ): Result<LanPairingPayload> {
        LanPairingCodec.validateStaticFields(payload).getOrElse { return Result.failure(it) }
        if (payload.isExpired(nowEpochMs)) {
            return Result.failure(PairingException(PairingValidationError.ExpiredLease))
        }
        if (payload.oneTimeNonce in seenNonces) {
            return Result.failure(PairingException(PairingValidationError.ReplayedNonce))
        }
        val existing = devices.firstOrNull { it.deviceId == payload.deviceId }
        if (existing != null && existing.revoked) {
            return Result.failure(PairingException(PairingValidationError.DeviceRevoked))
        }
        return Result.success(payload)
    }

    fun registerPairedDevice(
        devices: List<PairedDeviceRecord>,
        payload: LanPairingPayload,
        nowEpochMs: Long
    ): List<PairedDeviceRecord> {
        val record = PairedDeviceRecord(
            deviceId = payload.deviceId,
            deviceLabel = payload.deviceLabel,
            publicKeyB64 = payload.publicKeyB64,
            pairedAtEpochMs = nowEpochMs,
            leaseExpiresAtEpochMs = payload.leaseExpiresAtEpochMs,
            revoked = false
        )
        return devices.filterNot { it.deviceId == payload.deviceId } + record
    }

    fun revokeDevice(
        devices: List<PairedDeviceRecord>,
        deviceId: String
    ): List<PairedDeviceRecord> = devices.map { device ->
        if (device.deviceId == deviceId) device.copy(revoked = true) else device
    }

    fun isDeviceAuthorized(
        devices: List<PairedDeviceRecord>,
        deviceId: String,
        nowEpochMs: Long
    ): Boolean {
        val record = devices.firstOrNull { it.deviceId == deviceId } ?: return false
        return !record.revoked && nowEpochMs < record.leaseExpiresAtEpochMs
    }
}
