package com.habitat.companion.v3.core.data.security

import com.habitat.companion.v3.core.data.backup.BackupCodec
import com.habitat.companion.v3.core.data.backup.BackupError
import com.habitat.companion.v3.core.data.backup.BackupException
import com.habitat.companion.v3.core.data.backup.HabitatBackupDto
import com.habitat.companion.v3.core.data.ui.HabitatUiConfigCodec
import com.habitat.companion.v3.core.data.ui.UiConfigError
import com.habitat.companion.v3.core.data.ui.UiConfigException
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretIsolationTest {

    @Test
    fun backupCodec_neverEmitsApiKeys_andRejectsPoisonKeys() {
        val exported = BackupCodec.exportToJson(HabitatBackupDto()).lowercase()
        assertFalse(exported.contains("apikey"))
        assertFalse(exported.contains("geminiapikey"))
        assertFalse(exported.contains("token"))

        listOf(
            """{"schemaVersion":1,"geminiApiKey":"synthetic-test-value"}""",
            """{"schemaVersion":1,"apiKey":"synthetic-test-value"}""",
            """{"schemaVersion":1,"nested":{"TOKEN":"synthetic-test-value"}}"""
        ).forEach { poisoned ->
            val failure = BackupCodec.importFromJson(poisoned).exceptionOrNull() as BackupException
            assertTrue("Expected PoisonKeyDetected for $poisoned", failure.error is BackupError.PoisonKeyDetected)
        }
    }

    @Test
    fun uiConfigCodec_neverEmitsApiKeys_andRejectsPoisonKeys() {
        val encoded = HabitatUiConfigCodec.encodeConfig(HabitatUiConfig()).lowercase()
        assertFalse(encoded.contains("apikey"))
        assertFalse(encoded.contains("geminiapikey"))
        assertFalse(encoded.contains("token"))

        listOf(
            """{"schemaVersion":1,"geminiApiKey":"synthetic-test-value"}""",
            """{"schemaVersion":1,"apiKey":"synthetic-test-value"}""",
            """{"schemaVersion":1,"nested":{"refreshToken":"synthetic-test-value"}}"""
        ).forEach { poisoned ->
            val failure = HabitatUiConfigCodec.decodeConfig(poisoned).exceptionOrNull() as UiConfigException
            assertTrue("Expected PoisonKeyDetected for $poisoned", failure.error is UiConfigError.PoisonKeyDetected)
        }
    }
}
