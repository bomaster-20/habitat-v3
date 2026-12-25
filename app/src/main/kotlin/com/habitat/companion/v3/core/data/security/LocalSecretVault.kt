package com.habitat.companion.v3.core.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * On-device secret vault backed by AndroidKeyStore AES-256-GCM (ADR-0005, Slice 5B).
 *
 * Security invariants:
 * - Encrypted ciphertext + IV stored in a dedicated file inside `noBackupFilesDir`,
 *   completely separate from DataStore preferences, HabitatBackupDto, HabitatUiConfig, and Drive backups.
 * - Zero bundled/hardcoded keys.
 * - Zero logging of API keys, IVs, or raw ciphertext.
 */
class LocalSecretVault(private val context: Context) {

    private val vaultFile: File
        get() = File(context.noBackupFilesDir, VAULT_FILE_NAME)

    suspend fun saveGeminiApiKey(rawKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawKey.trim().replace("\r", "").replace("\n", "")
            if (cleaned.isEmpty()) {
                clearFileLocked()
                return@runCatching
            }
            val secretKey = getOrCreateAesKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))

            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            synchronized(LOCK) {
                val parent = vaultFile.parentFile
                parent?.mkdirs()
                val tmpFile = File(parent, "$VAULT_FILE_NAME.tmp")
                tmpFile.writeText("$VERSION_PREFIX:$ivB64:$ctB64", Charsets.UTF_8)
                if (!tmpFile.renameTo(vaultFile)) {
                    vaultFile.writeText("$VERSION_PREFIX:$ivB64:$ctB64", Charsets.UTF_8)
                    tmpFile.delete()
                }
            }
        }
    }

    suspend fun getGeminiApiKey(): String? = withContext(Dispatchers.IO) {
        readDecryptedKey()
    }

    suspend fun hasGeminiApiKey(): Boolean = withContext(Dispatchers.IO) {
        synchronized(LOCK) { vaultFile.exists() && vaultFile.length() > 0L } &&
            !readDecryptedKey().isNullOrBlank()
    }

    suspend fun hasKey(): Boolean = hasGeminiApiKey()

    suspend fun getMaskedPreview(): String? = withContext(Dispatchers.IO) {
        val key = readDecryptedKey() ?: return@withContext null
        if (key.length <= 4) "••••" else "••••••${key.takeLast(4)}"
    }

    suspend fun maskedPreview(): String? = getMaskedPreview()

    suspend fun clearGeminiApiKey(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { clearFileLocked() }
    }

    suspend fun clearKey(): Result<Unit> = clearGeminiApiKey()

    private fun clearFileLocked() {
        synchronized(LOCK) {
            val tmpFile = File(vaultFile.parentFile, "$VAULT_FILE_NAME.tmp")
            if (tmpFile.exists()) tmpFile.delete()
            if (vaultFile.exists()) vaultFile.delete()
        }
    }

    private fun readDecryptedKey(): String? = runCatching {
        val payload = synchronized(LOCK) {
            if (!vaultFile.exists()) return null
            vaultFile.readText(Charsets.UTF_8).trim()
        }
        val parts = payload.split(':')
        if (parts.size != 3 || parts[0] != VERSION_PREFIX) return null
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
        val secretKey = getExistingAesKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun getExistingAesKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "habitat_v3_gemini_byok_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val VAULT_FILE_NAME = "habitat_secret_vault.bin"
        private const val VERSION_PREFIX = "v1"
        private val LOCK = Any()
    }
}
