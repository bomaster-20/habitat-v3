package com.habitat.companion.v3.core.domain.integration

import com.habitat.companion.v3.core.data.hub.ExtensionManifestValidator
import com.habitat.companion.v3.core.domain.finance.EgyptFinanceAlertParser
import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.fitness.OpenGymBackupParser
import com.habitat.companion.v3.core.domain.hub.DeclarativeRuleDto
import com.habitat.companion.v3.core.domain.hub.ExtensionKind
import com.habitat.companion.v3.core.domain.hub.ExtensionManifestDto
import com.habitat.companion.v3.core.domain.hub.ExtensionPayloadDto
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationError
import com.habitat.companion.v3.core.domain.hub.ExtensionValidationException
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.model.IntegrationRegistry
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import com.habitat.companion.v3.integration.financealerts.FinanceFormatting
import com.habitat.companion.v3.integration.healthconnect.HealthConnectGateway
import com.habitat.companion.v3.integration.healthconnect.HealthConnectReadLogic
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Slice4Tests {

    private val testJson = Json { encodeDefaults = true }

    // ---- 1. Sliding-window 10-min finance dedup ----

    @Test
    fun slidingWindowDedup_collapsesCrossBucketAlertsTwoSecondsApart() {
        val baseBucket = 1_767_000_000_000L / 600_000L * 600_000L
        val t100959 = baseBucket + 599_000L // 10:09:59 relative to bucket
        val t101001 = baseBucket + 601_000L // 10:10:01 (next 10-min bucket, 2s later)
        val t102500 = baseBucket + 1_500_000L // 10:25:00 (15m later -> distinct tx)

        val h1 = FinanceDeduplicator.computeDedupHash(
            FinanceSource.TELDA, TransactionDirection.DEBIT, 25000L, "EGP", "Campus Cafe", t100959
        )
        val h2 = FinanceDeduplicator.computeDedupHash(
            FinanceSource.TELDA, TransactionDirection.DEBIT, 25000L, "EGP", "Campus Cafe", t101001
        )
        val h3 = FinanceDeduplicator.computeDedupHash(
            FinanceSource.TELDA, TransactionDirection.DEBIT, 25000L, "EGP", "Campus Cafe", t102500
        )

        assertNotEquals("Bucket hashes differ across boundary", h1, h2)

        val tx1 = ParsedTransaction(25000L, "EGP", TransactionDirection.DEBIT, FinanceSource.TELDA, "Campus Cafe", t100959, h1)
        val tx2 = ParsedTransaction(25000L, "EGP", TransactionDirection.DEBIT, FinanceSource.TELDA, "campus cafe!", t101001, h2)
        val tx3 = ParsedTransaction(25000L, "EGP", TransactionDirection.DEBIT, FinanceSource.TELDA, "Campus Cafe", t102500, h3)

        assertTrue(FinanceDeduplicator.isSlidingWindowDuplicate(listOf(tx1), tx2))
        assertFalse(FinanceDeduplicator.isSlidingWindowDuplicate(listOf(tx2), tx3))
    }

    @Test
    fun slidingWindowDedup_collapsesOverlappingSyntheticSmsAndPush() {
        val tPush = 1_767_004_200_000L
        val tSms = tPush + 45_000L
        val parsedPush = EgyptFinanceAlertParser.parse(
            sender = "InstaPay",
            body = "You received EGP 500.00 via InstaPay from Study Partner",
            timestampEpochMs = tPush
        )!!
        val parsedSms = EgyptFinanceAlertParser.parse(
            sender = "INSTAPAY",
            body = "You received 500.00 EGP via InstaPay from Study Partner",
            timestampEpochMs = tSms
        )!!
        assertTrue(FinanceDeduplicator.isSlidingWindowDuplicate(listOf(parsedPush), parsedSms))
        assertEquals("EGP 500.00", FinanceFormatting.formatEgp(parsedPush.amountMinorUnits))
    }

    // ---- 2. openGym JSON Importer ----

    @Test
    fun openGymParser_parsesWorkoutAndPrCritAndToleratesFutureFields() {
        val raw = """
            {
              "schemaVersion": 9,
              "futureDbMigration191Field": { "nested": true },
              "workouts": [
                {
                  "id": "w_101",
                  "name": "Push Day",
                  "date": "2027-01-05",
                  "startedAt": "2027-01-05T17:30:00.000Z",
                  "durationMin": 55,
                  "unit": "kg",
                  "unknownMetricV2": 42,
                  "totals": { "sets": 12, "volume": 6420.5 },
                  "exercises": [
                    {
                      "id": "0025",
                      "name": "barbell bench press",
                      "sets": [
                        { "weight": 40, "reps": 10, "warmup": true },
                        { "weight": 82.5, "reps": 5, "pr": true }
                      ]
                    }
                  ],
                  "records": [{ "id": "0025", "name": "barbell bench press", "weight": 82.5, "reps": 5 }]
                },
                {
                  "id": "w_101",
                  "name": "Push Day Duplicate",
                  "date": "2027-01-05",
                  "startedAt": "2027-01-05T17:30:00.000Z",
                  "totals": { "sets": 12, "volume": 6420.5 }
                }
              ]
            }
        """.trimIndent()

        val sessions = OpenGymBackupParser.parseWorkouts(raw, importedAtEpochMs = 1_800_000_000_000L).getOrThrow()
        assertEquals(1, sessions.size)
        val w = sessions.single()
        assertEquals("opengym_w_101", w.id)
        assertEquals("Push Day", w.name)
        assertEquals(12, w.setCount)
        assertEquals(6420.5, w.totalVolumeKg, 0.01)
        assertEquals(1, w.prCount)
        assertEquals(BossDamageEngine.PR_CRIT_DAMAGE, OpenGymBackupParser.bossDamageForWorkout(w))
    }

    @Test
    fun openGymParser_rejectsMalformedJsonGracefully() {
        val result = OpenGymBackupParser.parseWorkouts("{not valid json", importedAtEpochMs = 100L)
        assertTrue(result.isFailure)
    }

    // ---- 3. Health Connect read logic & gateway states ----

    @Test
    fun healthConnectReadLogic_paginatesAndSumsLongStepsAndDelta() = runTest {
        val pages = mapOf(
            null to HealthConnectReadLogic.PageResult(listOf(1_500L, 1_200L), "p2"),
            "p2" to HealthConnectReadLogic.PageResult(listOf(2_800L), "p3"),
            "p3" to HealthConnectReadLogic.PageResult(listOf(500L), null)
        )
        val collected = HealthConnectReadLogic.collectAllPages { token ->
            pages[token] ?: HealthConnectReadLogic.PageResult(emptyList(), null)
        }
        val totalSteps = HealthConnectReadLogic.sumStepsLong(collected)
        assertEquals(6_000L, totalSteps)
        assertEquals(105L, HealthConnectReadLogic.avgHeartRateOrNull(listOf(100L, 110L)))

        val baseline = HealthDeltaCalculator.computeStepDelta(null, 2_000L, 20450L, 1000L)
        assertEquals(0L, baseline.delta)

        val hit5k = HealthDeltaCalculator.computeStepDelta(baseline.updatedState, 5_400L, 20450L, 2000L)
        assertEquals(2L, hit5k.delta)
        assertEquals(10, HealthDeltaCalculator.bossDamageForMilestones(hit5k.delta))

        val duplicate = HealthDeltaCalculator.computeStepDelta(hit5k.updatedState, 5_400L, 20450L, 3000L)
        assertEquals(0L, duplicate.delta)

        val unavailableGw = object : HealthConnectGateway {
            override suspend fun readTodaySummary(
                startOfDayEpochMs: Long,
                endOfDayEpochMs: Long,
                epochDay: Long,
                nowEpochMs: Long
            ) = HealthConnectSyncResult.SdkUnavailable
        }
        assertEquals(HealthConnectSyncResult.SdkUnavailable, unavailableGw.readTodaySummary(0L, 1L, 1L, 1L))
    }

    // ---- 4. Tier-2 Declarative Extension Manifest Validator ----

    @Test
    fun extensionManifestValidator_acceptsValidManifestWithMatchingSha256() {
        val payload = ExtensionPayloadDto(
            rules = listOf(DeclarativeRuleDto(id = "r1", label = "Lecture block", patternHint = "DIG206")),
            presetHints = mapOf("cornerRadius" to "18")
        )
        val sha = ExtensionManifestValidator.computePayloadSha256(payload)
        val manifest = ExtensionManifestDto(
            schemaVersion = 1,
            id = "preset.warm_study",
            name = "Warm Study Preset",
            version = "1.0.0",
            author = "habitat-community",
            kind = ExtensionKind.UI_PRESET_STUB,
            description = "Declarative preset hints only.",
            expectedSha256 = sha,
            payload = payload
        )
        val raw = testJson.encodeToString(ExtensionManifestDto.serializer(), manifest)
        val validated = ExtensionManifestValidator.validate(raw).getOrThrow()
        assertEquals("preset.warm_study", validated.id)
        assertEquals(sha, validated.expectedSha256)
    }

    @Test
    fun extensionManifestValidator_rejectsBadShaPoisonExecutableUnknownAndSchema() {
        val payload = ExtensionPayloadDto()
        val goodSha = ExtensionManifestValidator.computePayloadSha256(payload)
        val wrongSha = "0".repeat(64)

        val badShaJson = """{"schemaVersion":1,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$wrongSha","payload":{"rules":[],"presetHints":{}}}"""
        val badShaErr = (ExtensionManifestValidator.validate(badShaJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(badShaErr is ExtensionValidationError.HashMismatch)

        val poisonJson = """{"schemaVersion":1,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$goodSha","apiKey":"nope","payload":{"rules":[],"presetHints":{}}}"""
        val poisonErr = (ExtensionManifestValidator.validate(poisonJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(poisonErr is ExtensionValidationError.PoisonKeyDetected)

        val execJson = """{"schemaVersion":1,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$goodSha","dexUrl":"https://example.invalid/x.dex","payload":{"rules":[],"presetHints":{}}}"""
        val execErr = (ExtensionManifestValidator.validate(execJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(execErr is ExtensionValidationError.ExecutableFieldRejected)

        val scriptJson = """{"schemaVersion":1,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$goodSha","runScript":"alert(1)","payload":{"rules":[],"presetHints":{}}}"""
        val scriptErr = (ExtensionManifestValidator.validate(scriptJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(scriptErr is ExtensionValidationError.ExecutableFieldRejected)

        val unknownJson = """{"schemaVersion":1,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$goodSha","unexpectedKey":true,"payload":{"rules":[],"presetHints":{}}}"""
        val unknownErr = (ExtensionManifestValidator.validate(unknownJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(unknownErr is ExtensionValidationError.MalformedManifest)

        val badSchemaJson = """{"schemaVersion":2,"id":"x","name":"X","version":"1","author":"a","kind":"METADATA","description":"d","expectedSha256":"$goodSha","payload":{"rules":[],"presetHints":{}}}"""
        val badSchemaErr = (ExtensionManifestValidator.validate(badSchemaJson).exceptionOrNull() as ExtensionValidationException).error
        assertTrue(badSchemaErr is ExtensionValidationError.UnsupportedSchemaVersion)
    }

    // ---- 5. Tasks.org READ_TASKS activation note ----

    @Test
    fun tasksDescriptor_documentsReadTasksWithoutWriteTasks() {
        val desc = IntegrationRegistry.descriptorFor(IntegrationId.TASKS)
        assertTrue(desc.requiredPermissionsNote.contains("org.tasks.permission.READ_TASKS"))
        assertTrue(desc.isReadOnly)
    }
}
