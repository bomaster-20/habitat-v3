package com.habitat.companion.v3.core.data.backup

import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sampleBackup(): HabitatBackupDto {
        val ts = 1_767_004_200_000L
        val tx = ParsedTransaction(
            amountMinorUnits = 25050L,
            currency = "EGP",
            direction = TransactionDirection.DEBIT,
            source = FinanceSource.TELDA,
            merchantOrCounterparty = "Test Cafe",
            timestampEpochMs = ts,
            dedupHash = FinanceDeduplicator.computeDedupHash(
                FinanceSource.TELDA,
                TransactionDirection.DEBIT,
                25050L,
                "EGP",
                "Test Cafe",
                ts
            )
        )
        return HabitatBackupDto(
            schemaVersion = 1,
            themeMode = ThemeMode.WARM_PAPER.name,
            tasks = listOf(
                HabitatTaskBackupDto.fromDomain(
                    HabitatTask(
                        id = "t1",
                        title = "Finish Chapter 3",
                        tag = "DIG206",
                        isFrog = true,
                        isPr = false,
                        completed = true,
                        completedAtEpochMs = ts,
                        createdAtEpochMs = ts - 1000L
                    )
                )
            ),
            bossStates = listOf(
                BossStateBackupDto.fromDomain(
                    BossState("b1", "Weekly Sentinel", weekStartEpochDay = 20445L, maxHp = 100, currentHp = 80, defeated = false, resetCount = 1)
                )
            ),
            relicRewards = listOf(
                RelicRewardBackupDto.fromDomain(
                    RelicReward("r1", "Amber Citadel Seal", RelicRarity.GOLDEN, seed = 42L, unlockedAtEpochMs = ts)
                )
            ),
            parsedTransactions = listOf(ParsedTransactionBackupDto.fromDomain(tx))
        )
    }

    @Test
    fun exportThenImport_roundTripsCleanly() {
        val original = sampleBackup()
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(original, restored.getOrThrow())
        assertEquals("DIG206", restored.getOrThrow().tasks.single().tag)
    }

    @Test
    fun import_rejectsPoisonSecretKeys() {
        val clean = BackupCodec.exportToJson(sampleBackup())
        val poisonKeys = listOf(
            "apiKey",
            "API_KEY",
            "token",
            "refreshToken",
            "accessToken",
            "Bearer",
            "JWT",
            "PassPhrase",
            "secret",
            "password"
        )

        for (key in poisonKeys) {
            val poisoned = clean.replaceFirst("{", "{\"$key\":\"SHOULD_NEVER_IMPORT\",")
            val result = BackupCodec.importFromJson(poisoned)
            assertTrue("Expected rejection for key '$key'", result.isFailure)
            val err = (result.exceptionOrNull() as BackupException).error
            assertTrue(
                "Expected PoisonKeyDetected for '$key' but got $err",
                err is BackupError.PoisonKeyDetected && err.key == key
            )
        }
    }

    @Test
    fun import_rejectsMixedCaseNestedPoisonKeyBeforeStrictDecode() {
        val nested = """
            {
              "schemaVersion": 1,
              "themeMode": "AMOLED_DARK",
              "tasks": [
                {
                  "id": "t1",
                  "title": "Nested check",
                  "tag": "",
                  "isFrog": false,
                  "isPr": false,
                  "completed": false,
                  "completedAtEpochMs": null,
                  "createdAtEpochMs": 1000,
                  "meta": {
                    "ReFrEsHtOkEn": "leak"
                  }
                }
              ],
              "bossStates": [],
              "relicRewards": [],
              "parsedTransactions": []
            }
        """.trimIndent()
        val result = BackupCodec.importFromJson(nested)
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertEquals(BackupError.PoisonKeyDetected("ReFrEsHtOkEn"), err)
    }

    @Test
    fun import_rejectsUnsupportedFutureSchemaVersion() {
        val clean = BackupCodec.exportToJson(sampleBackup())
        val futureJson = clean.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val result = BackupCodec.importFromJson(futureJson)
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertEquals(BackupError.UnsupportedSchemaVersion(99), err)
    }

    @Test
    fun import_rejectsMalformedJsonWithoutSilentFallback() {
        val result = BackupCodec.importFromJson("{not valid json")
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertTrue(err is BackupError.MalformedJson)
    }

    @Test
    fun import_legacySchemaV1WithoutSlice5cFields_decodesDefaults() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "themeMode": "AMOLED_DARK",
              "tasks": [],
              "bossStates": [],
              "relicRewards": [],
              "parsedTransactions": []
            }
        """.trimIndent()
        val result = BackupCodec.importFromJson(legacyJson)
        assertTrue(result.isSuccess)
        val dto = result.getOrThrow()
        assertTrue(dto.dungeonRuns.isEmpty())
        assertTrue(dto.skillUnlocks.isEmpty())
        assertTrue(dto.storyUnlocks.isEmpty())
        assertTrue(dto.ownedBoons.isEmpty())
    }
}
