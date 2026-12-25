package com.habitat.companion.v3.core.data.sync

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanSyncCryptoTest {

    @Test
    fun ecdhP256Handshake_derivesIdenticalSessionKeysOnBothPeers() {
        val alice = LanSyncCrypto.generateEcdhKeyPair()
        val bob = LanSyncCrypto.generateEcdhKeyPair()
        val nonce = "ephemeral_nonce_1234"

        val alicePub = LanSyncCrypto.decodePublicKeyB64(LanSyncCrypto.encodePublicKeyB64(alice.public))
        val bobPub = LanSyncCrypto.decodePublicKeyB64(LanSyncCrypto.encodePublicKeyB64(bob.public))

        val keyAlice = LanSyncCrypto.deriveSessionKey(alice, bobPub, nonce)
        val keyBob = LanSyncCrypto.deriveSessionKey(bob, alicePub, nonce)

        assertEquals(32, keyAlice.size)
        assertArrayEquals(keyAlice, keyBob)
    }

    @Test
    fun aesGcmRoundTrip_succeedsAndPreservesUtf8() {
        val alice = LanSyncCrypto.generateEcdhKeyPair()
        val bob = LanSyncCrypto.generateEcdhKeyPair()
        val key = LanSyncCrypto.deriveSessionKey(alice, bob.public, "session_nonce_5678")

        val hostCipher = LanSessionCipher(key, LanSyncCrypto.DIR_HOST_TO_CLIENT, LanSyncCrypto.DIR_CLIENT_TO_HOST)
        val clientCipher = LanSessionCipher(key, LanSyncCrypto.DIR_CLIENT_TO_HOST, LanSyncCrypto.DIR_HOST_TO_CLIENT)

        val message = "{\"hello\":\"مرحبا Habitat V3\"}"
        val frame = hostCipher.encryptString(message)
        assertEquals(message, clientCipher.decryptString(frame))
    }

    @Test
    fun tamperedCiphertext_isRejected() {
        val key = ByteArray(32) { (it * 7 + 3).toByte() }
        val sender = LanSessionCipher(key, LanSyncCrypto.DIR_HOST_TO_CLIENT, LanSyncCrypto.DIR_CLIENT_TO_HOST)
        val receiver = LanSessionCipher(key, LanSyncCrypto.DIR_CLIENT_TO_HOST, LanSyncCrypto.DIR_HOST_TO_CLIENT)

        val frame = sender.encryptString("sensitive-sync-payload")
        val tampered = frame.copy(
            ciphertextWithTag = frame.ciphertextWithTag.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        )

        val caught = runCatching { receiver.decryptString(tampered) }
        assertTrue(caught.isFailure)
        assertTrue(caught.exceptionOrNull() is LanCryptoException)
    }

    @Test
    fun replayedAndOutOfOrderSequence_isRejected() {
        val key = ByteArray(32) { (it + 11).toByte() }
        val sender = LanSessionCipher(key, LanSyncCrypto.DIR_CLIENT_TO_HOST, LanSyncCrypto.DIR_HOST_TO_CLIENT)
        val receiver = LanSessionCipher(key, LanSyncCrypto.DIR_HOST_TO_CLIENT, LanSyncCrypto.DIR_CLIENT_TO_HOST)

        val f1 = sender.encryptString("frame-1")
        val f2 = sender.encryptString("frame-2")

        assertEquals("frame-2", receiver.decryptString(f2))
        val replay = runCatching { receiver.decryptString(f2) }
        assertTrue(replay.isFailure)
        val outOfOrder = runCatching { receiver.decryptString(f1) }
        assertTrue(outOfOrder.isFailure)
    }
}
