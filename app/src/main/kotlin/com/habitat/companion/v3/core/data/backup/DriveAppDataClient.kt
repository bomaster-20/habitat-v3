package com.habitat.companion.v3.core.data.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Clean OAuth token seam for Google Drive `appDataFolder` sync (ADR-0005).
 * Zero hardcoded OAuth client IDs and zero fake sign-in stubs.
 */
interface DriveAuthProvider {
    val isConfigured: Boolean
    val accountLabel: String?
    suspend fun getAccessToken(): Result<String>
}

object UnconfiguredDriveAuthProvider : DriveAuthProvider {
    override val isConfigured: Boolean = false
    override val accountLabel: String? = null
    override suspend fun getAccessToken(): Result<String> = Result.failure(
        IllegalStateException(
            "Add your Google Cloud OAuth Client ID (com.habitat.companion.v3, scope drive.appdata) to enable live cloud sign-in."
        )
    )
}

data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedTime: String?
)

/**
 * Lean zero-dependency HTTPS REST client for Google Drive `appDataFolder` (ADR-0005).
 * - Strict host pin: `www.googleapis.com`
 * - `instanceFollowRedirects = false`
 * - Scope: `https://www.googleapis.com/auth/drive.appdata`
 * - Uploads ONLY pre-encrypted `.hbtenc` envelopes (zero plaintext or secrets).
 */
class DriveAppDataClient(
    private val authProvider: DriveAuthProvider = UnconfiguredDriveAuthProvider
) {
    companion object {
        const val DRIVE_HOST: String = "www.googleapis.com"
        const val SCOPE_APP_DATA: String = "https://www.googleapis.com/auth/drive.appdata"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024
        private val json = Json { ignoreUnknownKeys = true }
    }

    val isConfigured: Boolean get() = authProvider.isConfigured

    suspend fun listBackups(): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        val token = authProvider.getAccessToken().getOrElse { return@withContext Result.failure(it) }
        val query = URLEncoder.encode("trashed = false and name contains '.${EncryptedBackupEnvelope.FILE_EXTENSION}'", StandardCharsets.UTF_8.name())
        val url = URL("https://$DRIVE_HOST/drive/v3/files?spaces=appDataFolder&fields=files(id,name,modifiedTime)&q=$query")
        runCatching {
            val conn = openPinnedConnection(url, "GET", token)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Drive list failed (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val files = json.parseToJsonElement(body).jsonObject["files"]?.jsonArray.orEmpty()
                files.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val modified = obj["modifiedTime"]?.jsonPrimitive?.content
                    DriveBackupFile(id, name, modified)
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun uploadEncryptedBackup(
        fileName: String,
        encryptedEnvelopeBytes: ByteArray
    ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "habitat_backup.hbtenc" }
        val finalName = if (safeName.endsWith(".${EncryptedBackupEnvelope.FILE_EXTENSION}")) safeName else "$safeName.${EncryptedBackupEnvelope.FILE_EXTENSION}"
        if (encryptedEnvelopeBytes.size < 8 || !String(encryptedEnvelopeBytes, 0, 8, StandardCharsets.US_ASCII).startsWith("HBTENC1")) {
            return@withContext Result.failure(IllegalArgumentException("Only HBTENC1 encrypted envelopes may be uploaded to Drive."))
        }
        val token = authProvider.getAccessToken().getOrElse { return@withContext Result.failure(it) }
        val boundary = "habitat_${System.nanoTime()}"
        val url = URL("https://$DRIVE_HOST/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime")

        runCatching {
            val conn = openPinnedConnection(url, "POST", token)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            try {
                val metadata = """{"name":"$finalName","parents":["appDataFolder"]}"""
                val out = ByteArrayOutputStream()
                out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n".toByteArray(StandardCharsets.UTF_8))
                out.write("--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray(StandardCharsets.UTF_8))
                out.write(encryptedEnvelopeBytes)
                out.write("\r\n--$boundary--\r\n".toByteArray(StandardCharsets.UTF_8))
                conn.outputStream.use { it.write(out.toByteArray()) }

                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Drive upload failed (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val obj = json.parseToJsonElement(body).jsonObject
                DriveBackupFile(
                    id = obj["id"]?.jsonPrimitive?.content ?: error("Missing file id"),
                    name = obj["name"]?.jsonPrimitive?.content ?: finalName,
                    modifiedTime = obj["modifiedTime"]?.jsonPrimitive?.content
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadEncryptedBackup(fileId: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!fileId.matches(Regex("^[a-zA-Z0-9_-]{4,128}$"))) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Drive file id"))
        }
        val token = authProvider.getAccessToken().getOrElse { return@withContext Result.failure(it) }
        val url = URL("https://$DRIVE_HOST/drive/v3/files/$fileId?alt=media")
        runCatching {
            val conn = openPinnedConnection(url, "GET", token)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Drive download failed (HTTP $code)")
                }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                conn.inputStream.use { stream ->
                    var read = stream.read(buf)
                    while (read != -1) {
                        if (out.size() + read > MAX_DOWNLOAD_BYTES) {
                            throw IllegalStateException("Remote backup exceeds maximum allowed size")
                        }
                        out.write(buf, 0, read)
                        read = stream.read(buf)
                    }
                }
                out.toByteArray()
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun openPinnedConnection(url: URL, method: String, bearerToken: String): HttpURLConnection {
        require(url.protocol == "https" && url.host == DRIVE_HOST) {
            "Drive client refuses non-HTTPS or unpinned host: $url"
        }
        val conn = (url.openConnection() as HttpURLConnection)
        conn.requestMethod = method
        conn.instanceFollowRedirects = false
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Authorization", "Bearer $bearerToken")
        return conn
    }
}
