package com.habitat.companion.v3.core.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanPairingProtocolTest {

    private fun samplePayload(
        host: String = "192.168.1.42",
        port: Int = 45678,
        nonce: String = "nonce_abc123def456",
        exp: Long = 2_000_000L
    ) = LanPairingPayload(
        host = host,
        port = port,
        publicKeyB64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtestKeyMaterial1234567890",
        oneTimeNonce = nonce,
        deviceId = "device-s21fe-01",
        deviceLabel = "Galaxy S21 FE",
        leaseExpiresAtEpochMs = exp
    )

    @Test
    fun encodeDecodeUri_roundTripsCleanly() {
        val original = samplePayload()
        val uri = LanPairingCodec.encodeUri(original)
        assertTrue(uri.startsWith("habitatv3://pair?"))

        val decoded = LanPairingCodec.decodeUri(uri).getOrThrow()
        assertEquals(original, decoded)
    }

    @Test
    fun publicHost_isRejected() {
        val bad = samplePayload(host = "8.8.8.8")
        val res = LanPairingCodec.validateStaticFields(bad)
        assertTrue(res.isFailure)
    }

    @Test
    fun expiredLease_isRejected() {
        val payload = samplePayload(exp = 1_000L)
        val res = LanPairingGuard.validateForSession(
            payload = payload,
            nowEpochMs = 1_000L,
            seenNonces = emptySet(),
            devices = emptyList()
        )
        assertTrue(res.isFailure)
        assertEquals(PairingValidationError.ExpiredLease, (res.exceptionOrNull() as PairingException).error)
    }

    @Test
    fun replayedNonce_isRejected() {
        val payload = samplePayload(nonce = "used_nonce_123456", exp = 9_999_999L)
        val res = LanPairingGuard.validateForSession(
            payload = payload,
            nowEpochMs = 1_000L,
            seenNonces = setOf("used_nonce_123456"),
            devices = emptyList()
        )
        assertTrue(res.isFailure)
        assertEquals(PairingValidationError.ReplayedNonce, (res.exceptionOrNull() as PairingException).error)
    }

    @Test
    fun revokedDevice_isRejectedAndUnauthorized() {
        val payload = samplePayload(exp = 9_999_999L)
        val registered = LanPairingGuard.registerPairedDevice(emptyList(), payload, nowEpochMs = 1_000L)
        assertTrue(LanPairingGuard.isDeviceAuthorized(registered, payload.deviceId, nowEpochMs = 2_000L))

        val revoked = LanPairingGuard.revokeDevice(registered, payload.deviceId)
        assertFalse(LanPairingGuard.isDeviceAuthorized(revoked, payload.deviceId, nowEpochMs = 2_000L))

        val res = LanPairingGuard.validateForSession(
            payload = payload,
            nowEpochMs = 2_000L,
            seenNonces = emptySet(),
            devices = revoked
        )
        assertTrue(res.isFailure)
        assertEquals(PairingValidationError.DeviceRevoked, (res.exceptionOrNull() as PairingException).error)
    }
}
