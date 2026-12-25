package com.habitat.companion.v3.core.data.sync

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class LanCryptoException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

data class EncryptedLanFrame(
    val sequenceNumber: Long,
    val direction: Byte,
    val ciphertextWithTag: ByteArray
)

/**
 * Standard-API ECDH P-256 + RFC 5869 HKDF-SHA256 + AES-256-GCM session crypto (ADR-0006).
 * Uses ONLY native JDK/Android APIs (API 26+) — zero BouncyCastle bloat!
 */
object LanSyncCrypto {

    const val DIR_HOST_TO_CLIENT: Byte = 0x01
    const val DIR_CLIENT_TO_HOST: Byte = 0x02
    const val MAX_FRAME_BYTES: Int = 2 * 1024 * 1024 // 2 MiB hard frame limit

    private const val GCM_TAG_BITS: Int = 128
    private const val GCM_NONCE_BYTES: Int = 12
    private const val AES_KEY_BYTES: Int = 32
    private val INFO_BYTES: ByteArray = "habitat-v3-lan-sync-v1".toByteArray(StandardCharsets.UTF_8)

    fun generateEcdhKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    fun encodePublicKeyB64(publicKey: PublicKey): String =
        Base64.getEncoder().encodeToString(publicKey.encoded)

    fun decodePublicKeyB64(publicKeyB64: String): PublicKey {
        return try {
            val bytes = Base64.getDecoder().decode(publicKeyB64)
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
        } catch (ex: Exception) {
            throw LanCryptoException("Invalid peer EC public key", ex)
        }
    }

    /**
     * Derives a 256-bit AES session key using ECDH P-256 shared secret + HKDF-SHA256.
     */
    fun deriveSessionKey(
        localKeyPair: KeyPair,
        peerPublicKey: PublicKey,
        oneTimeNonce: String
    ): ByteArray {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(localKeyPair.private)
        agreement.doPhase(peerPublicKey, true)
        val sharedSecret = agreement.generateSecret()
        val salt = oneTimeNonce.toByteArray(StandardCharsets.UTF_8)
        return hkdfSha256(ikm = sharedSecret, salt = salt, info = INFO_BYTES, length = AES_KEY_BYTES)
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(key = effectiveSalt, data = ikm)
        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val input = ByteBuffer.allocate(t.size + info.size + 1)
                .put(t)
                .put(info)
                .put(counter.toByte())
                .array()
            t = hmacSha256(key = prk, data = input)
            val toCopy = minOf(t.size, length - offset)
            System.arraycopy(t, 0, result, offset, toCopy)
            offset += toCopy
            counter++
        }
        return result
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    internal fun buildNonce(direction: Byte, sequenceNumber: Long): ByteArray {
        return ByteBuffer.allocate(GCM_NONCE_BYTES)
            .put(direction)
            .put(0x00)
            .put(0x00)
            .put(0x00)
            .putLong(sequenceNumber)
            .array()
    }

    internal fun buildAad(direction: Byte, sequenceNumber: Long): ByteArray {
        return ByteBuffer.allocate(9)
            .put(direction)
            .putLong(sequenceNumber)
            .array()
    }

    fun encryptBytes(
        sessionKey: ByteArray,
        direction: Byte,
        sequenceNumber: Long,
        plaintext: ByteArray
    ): EncryptedLanFrame {
        if (plaintext.size > MAX_FRAME_BYTES) {
            throw LanCryptoException("LAN payload exceeds $MAX_FRAME_BYTES bytes")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(GCM_TAG_BITS, buildNonce(direction, sequenceNumber))
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(sessionKey, "AES"), spec)
        cipher.updateAAD(buildAad(direction, sequenceNumber))
        val ct = cipher.doFinal(plaintext)
        return EncryptedLanFrame(
            sequenceNumber = sequenceNumber,
            direction = direction,
            ciphertextWithTag = ct
        )
    }

    fun decryptBytes(
        sessionKey: ByteArray,
        frame: EncryptedLanFrame
    ): ByteArray {
        if (frame.ciphertextWithTag.size > MAX_FRAME_BYTES + 32) {
            throw LanCryptoException("Encrypted LAN frame exceeds maximum size")
        }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(GCM_TAG_BITS, buildNonce(frame.direction, frame.sequenceNumber))
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(sessionKey, "AES"), spec)
            cipher.updateAAD(buildAad(frame.direction, frame.sequenceNumber))
            cipher.doFinal(frame.ciphertextWithTag)
        } catch (ex: Exception) {
            throw LanCryptoException("Authentication failed — frame tampered or wrong session key", ex)
        }
    }
}

/**
 * Stateful monotonic sequence-number guard preventing replay and out-of-order frames.
 */
class LanSessionCipher(
    private val sessionKey: ByteArray,
    private val sendDirection: Byte,
    private val recvDirection: Byte
) {
    private var nextSendSeq: Long = 1L
    private var lastAcceptedRecvSeq: Long = 0L

    fun encrypt(plaintext: ByteArray): EncryptedLanFrame {
        val seq = nextSendSeq++
        return LanSyncCrypto.encryptBytes(sessionKey, sendDirection, seq, plaintext)
    }

    fun encryptString(text: String): EncryptedLanFrame =
        encrypt(text.toByteArray(StandardCharsets.UTF_8))

    fun decrypt(frame: EncryptedLanFrame): ByteArray {
        if (frame.direction != recvDirection) {
            throw LanCryptoException("Unexpected frame direction")
        }
        if (frame.sequenceNumber <= lastAcceptedRecvSeq) {
            throw LanCryptoException(
                "Replayed or out-of-order LAN frame rejected (seq=${frame.sequenceNumber} <= $lastAcceptedRecvSeq)"
            )
        }
        val plaintext = LanSyncCrypto.decryptBytes(sessionKey, frame)
        lastAcceptedRecvSeq = frame.sequenceNumber
        return plaintext
    }

    fun decryptString(frame: EncryptedLanFrame): String =
        String(decrypt(frame), StandardCharsets.UTF_8)
}
