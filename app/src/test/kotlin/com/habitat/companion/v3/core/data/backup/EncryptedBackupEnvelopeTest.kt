package com.habitat.companion.v3.core.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class EncryptedBackupEnvelopeTest {

    private val sampleDto = HabitatBackupDto(
        schemaVersion = 1,
        tasks = listOf(
            HabitatTaskBackupDto(
                id = "t_enc_1",
                title = "Cardiology Review",
                isFrog = true,
                isPr = false,
                completed = true,
                completedAtEpochMs = 1_700_000_000_000L,
                createdAtEpochMs = 1_699_999_000_000L
            )
        )
    )

    @Test
    fun encryptDecrypt_roundTripsWithCorrectPassphrase() {
        val sealed = EncryptedBackupEnvelope.encrypt(sampleDto, "correct-horse-battery").getOrThrow()
        assertTrue(String(sealed, 0, 7, StandardCharsets.US_ASCII) == "HBTENC1")

        val restored = EncryptedBackupEnvelope.decrypt(sealed, "correct-horse-battery").getOrThrow()
        assertEquals(sampleDto, restored)
    }

    @Test
    fun wrongPassphrase_andTamperedByte_areRejected() {
        val sealed = EncryptedBackupEnvelope.encrypt(sampleDto, "strong-passphrase").getOrThrow()

        val wrong = EncryptedBackupEnvelope.decrypt(sealed, "wrong-passphrase")
        assertTrue(wrong.isFailure)
        assertEquals(
            EncryptedBackupError.DecryptionFailed,
            (wrong.exceptionOrNull() as EncryptedBackupException).error
        )

        val tampered = sealed.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
        val badMac = EncryptedBackupEnvelope.decrypt(tampered, "strong-passphrase")
        assertTrue(badMac.isFailure)
    }

    @Test
    fun poisonKeys_areRejectedBeforeEncryptAndAfterDecrypt() {
        val poisonPayloads = listOf(
            """{"schemaVersion":1,"apiKey":"AIzaFake123"}""",
            """{"schemaVersion":1,"geminiApiKey":"secret"}""",
            """{"schemaVersion":1,"tasks":[],"token":"bearer-abc"}"""
        )
        for (poison in poisonPayloads) {
            // Before encrypt
            val encResult = EncryptedBackupEnvelope.encryptValidatedJson(poison, "valid-passphrase")
            assertTrue("Expected pre-encrypt rejection for $poison", encResult.isFailure)

            // Simulate externally crafted .hbtenc containing poison key -> rejected after decrypt!
            val forcedEnvelope = EncryptedBackupEnvelope.sealRawBytes(
                poison.toByteArray(StandardCharsets.UTF_8),
                "valid-passphrase"
            )
            val decResult = EncryptedBackupEnvelope.decrypt(forcedEnvelope, "valid-passphrase")
            assertTrue("Expected post-decrypt rejection for $poison", decResult.isFailure)
        }
    }
}
