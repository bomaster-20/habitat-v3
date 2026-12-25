package com.habitat.companion.v3.core.data.backup

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class EncryptedBackupError(open val message: String) {
    data object WeakPassphrase :
        EncryptedBackupError("Passphrase must be at least 6 characters long.")

    data object InvalidHeader :
        EncryptedBackupError("Not a valid Habitat encrypted backup (.hbtenc / HBTENC1).")

    data object UnsafeIterationCount :
        EncryptedBackupError("Backup KDF iteration count is outside safe bounds.")

    data object DecryptionFailed :
        EncryptedBackupError("Wrong passphrase or tampered backup file.")

    data class PayloadRejected(val reason: String) :
        EncryptedBackupError(reason)
}

class EncryptedBackupException(
    val error: EncryptedBackupError,
    cause: Throwable? = null
) : RuntimeException(error.message, cause)

/**
 * End-to-end passphrase-encrypted backup envelope (`HBTENC1`, ADR-0005).
 *
 * Binary layout:
 * - Magic header: 8 bytes (`HBTENC1\n`)
 * - PBKDF2 iterations: 4 bytes big-endian (enforced >= 100,000, <= 1,000,000)
 * - Salt length: 1 byte (16..64 bytes)
 * - Salt: random bytes
 * - IV length: 1 byte (12 bytes)
 * - IV: random bytes
 * - Ciphertext + 128-bit GCM auth tag
 *
 * Strictly enforces BackupCodec allow-list + recursive poison-key rejection
 * BOTH before encryption AND after decryption so secrets can never enter .hbtenc or Drive.
 */
object EncryptedBackupEnvelope {

    const val FILE_EXTENSION: String = "hbtenc"
    const val DEFAULT_ITERATIONS: Int = 120_000
    const val MIN_ITERATIONS: Int = 100_000
    const val MAX_ITERATIONS: Int = 1_000_000
    const val MIN_PASSPHRASE_LENGTH: Int = 6

    private val MAGIC_HEADER: ByteArray = "HBTENC1\n".toByteArray(StandardCharsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MAX_ENVELOPE_BYTES = 8 * 1024 * 1024 // 8 MiB hard cap

    fun encrypt(
        dto: HabitatBackupDto,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): Result<ByteArray> {
        // 1. Serialize through strict allow-list + poison-key guard first
        val json = try {
            BackupCodec.exportToJson(dto)
        } catch (ex: BackupException) {
            return Result.failure(
                EncryptedBackupException(EncryptedBackupError.PayloadRejected(ex.message ?: "Backup rejected"), ex)
            )
        }
        return encryptValidatedJson(json, passphrase, iterations)
    }

    /**
     * Validates raw JSON through BackupCodec (poison-key + schema + allow-list) before sealing.
     */
    fun encryptValidatedJson(
        rawJson: String,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): Result<ByteArray> {
        val dto = BackupCodec.importFromJson(rawJson).getOrElse { err ->
            return Result.failure(
                EncryptedBackupException(EncryptedBackupError.PayloadRejected(err.message ?: "Invalid backup JSON"), err)
            )
        }
        return runCatching {
            val cleanJson = BackupCodec.exportToJson(dto)
            sealRawBytes(cleanJson.toByteArray(StandardCharsets.UTF_8), passphrase, iterations)
        }.recoverCatching { ex ->
            throw if (ex is EncryptedBackupException) ex else EncryptedBackupException(EncryptedBackupError.PayloadRejected(ex.message ?: "Encryption error"), ex)
        }
    }

    /**
     * Low-level AEAD sealing helper kept internal so only validated callers and unit tests
     * verifying post-decrypt poison-key rejection can invoke it directly.
     */
    internal fun sealRawBytes(
        plaintext: ByteArray,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): ByteArray {
        if (passphrase.length < MIN_PASSPHRASE_LENGTH) {
            throw EncryptedBackupException(EncryptedBackupError.WeakPassphrase)
        }
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            throw EncryptedBackupException(EncryptedBackupError.UnsafeIterationCount)
        }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt, iterations)

        val header = ByteBuffer.allocate(MAGIC_HEADER.size + 4 + 1 + salt.size + 1 + iv.size)
            .put(MAGIC_HEADER)
            .putInt(iterations)
            .put(salt.size.toByte())
            .put(salt)
            .put(iv.size.toByte())
            .put(iv)
            .array()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(plaintext)

        return ByteBuffer.allocate(header.size + ciphertext.size)
            .put(header)
            .put(ciphertext)
            .array()
    }

    fun decrypt(
        envelopeBytes: ByteArray,
        passphrase: String
    ): Result<HabitatBackupDto> {
        if (passphrase.isEmpty()) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.WeakPassphrase))
        }
        if (envelopeBytes.size < MAGIC_HEADER.size + 4 + 1 + SALT_BYTES + 1 + IV_BYTES + 16 ||
            envelopeBytes.size > MAX_ENVELOPE_BYTES
        ) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.InvalidHeader))
        }

        val buffer = ByteBuffer.wrap(envelopeBytes)
        val headerMagic = ByteArray(MAGIC_HEADER.size)
        buffer.get(headerMagic)
        if (!headerMagic.contentEquals(MAGIC_HEADER)) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.InvalidHeader))
        }

        val iterations = buffer.int
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.UnsafeIterationCount))
        }

        val saltLen = buffer.get().toInt() and 0xFF
        if (saltLen !in 16..64 || buffer.remaining() < saltLen + 2) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.InvalidHeader))
        }
        val salt = ByteArray(saltLen)
        buffer.get(salt)

        val ivLen = buffer.get().toInt() and 0xFF
        if (ivLen != IV_BYTES || buffer.remaining() < ivLen + 16) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.InvalidHeader))
        }
        val iv = ByteArray(ivLen)
        buffer.get(iv)

        val headerEnd = buffer.position()
        val aad = envelopeBytes.copyOfRange(0, headerEnd)
        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)

        val plaintext = try {
            val key = deriveKey(passphrase, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(ciphertext)
        } catch (ex: Exception) {
            return Result.failure(EncryptedBackupException(EncryptedBackupError.DecryptionFailed, ex))
        }

        // 2. Post-decrypt strict allow-list + recursive poison-key guard
        val rawJson = String(plaintext, StandardCharsets.UTF_8)
        return BackupCodec.importFromJson(rawJson).fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(
                    EncryptedBackupException(
                        EncryptedBackupError.PayloadRejected(err.message ?: "Decrypted payload rejected"),
                        err
                    )
                )
            }
        )
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = passphrase.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val bytes = factory.generateSecret(spec).encoded
            spec.clearPassword()
            SecretKeySpec(bytes, "AES")
        } finally {
            chars.fill('\u0000')
        }
    }
}
