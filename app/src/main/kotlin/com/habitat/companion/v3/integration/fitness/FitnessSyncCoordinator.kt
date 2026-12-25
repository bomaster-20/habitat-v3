package com.habitat.companion.v3.integration.fitness

import android.net.Uri
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.devlab.DevLabActionResult
import com.habitat.companion.v3.core.domain.fitness.FitnessDomainEngine
import com.habitat.companion.v3.core.domain.fitness.FitnessSyncSnapshot
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportFormat
import com.habitat.companion.v3.core.domain.fitness.OpenGymImportResult
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutParser
import com.habitat.companion.v3.core.domain.fitness.WorkoutBossDamageSummary
import com.habitat.companion.v3.core.domain.health.HealthExerciseSession
import com.habitat.companion.v3.integration.healthconnect.HealthConnectSyncCoordinator
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Coordinates openGym SAF import parsing, SHA-256 idempotency, PR diffing,
 * Wave 7 Health Connect cross-source workout deduplication, active-boss targeting handoff,
 * and headless Dev Lab simulations.
 *
 * Strictly zero Time Bank inflation in Wave 8 (economy balancing belongs to Waves 10A/11).
 */
class FitnessSyncCoordinator(
    private val fitnessGateway: FitnessGateway,
    private val preferencesStore: FitnessPreferencesStore,
    private val eventBus: HabitatEventBus,
    private val healthConnectSyncCoordinator: HealthConnectSyncCoordinator? = null
) {

    suspend fun importFromSafUri(
        uri: Uri,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        onActiveBossDamage: (suspend (WorkoutBossDamageSummary) -> Unit)? = null
    ): OpenGymImportResult {
        val payload = fitnessGateway.readRawExportFromUri(uri, takePersistablePermission = true)
            .getOrElse { err ->
                return OpenGymImportResult(
                    format = OpenGymImportFormat.UNSUPPORTED,
                    fileSha256 = "",
                    errorReason = err.message ?: "Unable to read openGym SAF export"
                )
            }
        preferencesStore.setPersistedSafUri(payload.uriString)
        return importFromRawText(
            rawText = payload.rawText,
            fileName = payload.fileName,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            onActiveBossDamage = onActiveBossDamage
        )
    }

    suspend fun importFromRawText(
        rawText: String,
        fileName: String? = null,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        onActiveBossDamage: (suspend (WorkoutBossDamageSummary) -> Unit)? = null
    ): OpenGymImportResult {
        val existingHashes = preferencesStore.importedFileHashes.first()
        val selectedPkg = preferencesStore.selectedOpenGymPackage.first()
            ?: OpenGymWorkoutParser.DEFAULT_SOURCE_PACKAGE
        val parsed = OpenGymWorkoutParser.parse(
            rawText = rawText,
            fileName = fileName,
            existingFileHashes = existingHashes,
            sourcePackageName = selectedPkg,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        if (parsed.skippedDuplicateFile || parsed.errorReason != null) {
            return parsed
        }

        val existingHistory = preferencesStore.workoutHistory.first()
        val existingKeys = existingHistory.mapTo(mutableSetOf()) { it.workoutKey }
        val genuinelyNewWorkouts = parsed.importedSessions.filter { it.workoutKey !in existingKeys }

        val existingBests = preferencesStore.exerciseBests.first()
        val (updatedBests, newPrs) = FitnessDomainEngine.detectPersonalRecords(genuinelyNewWorkouts, existingBests)

        val emittedPrKeys = preferencesStore.emittedPrKeys.first()
        val newlyEmittedPrKeys = mutableSetOf<String>()

        for (workout in genuinelyNewWorkouts) {
            val prCount = newPrs.count { it.workoutKey == workout.workoutKey }
            eventBus.tryEmit(
                HabitatEvent.WorkoutSynced(
                    sessionId = workout.workoutKey,
                    prCount = prCount,
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.OPEN_GYM
                )
            )
            if (prCount > 0) {
                val prEventKey = "pr:${workout.workoutKey}"
                if (prEventKey !in emittedPrKeys) {
                    newlyEmittedPrKeys += prEventKey
                    eventBus.tryEmit(
                        HabitatEvent.GymPrLogged(
                            sessionId = workout.workoutKey,
                            prCount = prCount,
                            timestampEpochMs = nowEpochMs,
                            source = EventSource.OPEN_GYM
                        )
                    )
                }
            }
            val bossHook = FitnessDomainEngine.buildBossDamageSummary(workout, newPrs)
            onActiveBossDamage?.invoke(bossHook)
        }

        val mergedHistory = FitnessDomainEngine.upsertWorkoutHistory(existingHistory, genuinelyNewWorkouts)
        val healthSessions = healthConnectSyncCoordinator?.getRecentExerciseSessions().orEmpty()
        val mergedSessions = FitnessDomainEngine.mergeWithHealthConnect(mergedHistory, healthSessions)
        val weekStart = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekly = FitnessDomainEngine.computeWeeklySummary(mergedSessions, newPrs, weekStart, zoneId)
        val snapshot = FitnessSyncSnapshot(
            syncedAtEpochMs = nowEpochMs,
            lastImportFormat = parsed.format,
            persistedSafUriPresent = !preferencesStore.persistedSafUriString.first().isNullOrBlank(),
            totalStoredWorkouts = mergedHistory.size,
            recentMergedSessions = mergedSessions.take(30),
            personalRecords = updatedBests,
            weeklySummary = weekly,
            latestBossDamageHook = genuinelyNewWorkouts.firstOrNull()?.let {
                FitnessDomainEngine.buildBossDamageSummary(it, newPrs)
            }
        )
        val diffKey = FitnessDomainEngine.computeDiffKey(snapshot)

        preferencesStore.recordImportResult(
            fileSha256 = parsed.fileSha256,
            format = parsed.format,
            newWorkouts = genuinelyNewWorkouts,
            updatedBests = updatedBests,
            emittedPrKeysToAdd = newlyEmittedPrKeys,
            epochMs = nowEpochMs,
            diffKey = diffKey
        )

        return parsed.copy(
            importedSessions = genuinelyNewWorkouts,
            newPersonalRecords = newPrs
        )
    }

    suspend fun refreshMergedSnapshot(
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FitnessSyncSnapshot {
        val workouts = preferencesStore.workoutHistory.first()
        val bests = preferencesStore.exerciseBests.first()
        val healthSessions = healthConnectSyncCoordinator?.getRecentExerciseSessions().orEmpty()
        val merged = FitnessDomainEngine.mergeWithHealthConnect(workouts, healthSessions)
        val weekStart = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekly = FitnessDomainEngine.computeWeeklySummary(merged, emptyList(), weekStart, zoneId)
        val snapshot = FitnessSyncSnapshot(
            syncedAtEpochMs = nowEpochMs,
            lastImportFormat = preferencesStore.lastImportFormat.first(),
            persistedSafUriPresent = !preferencesStore.persistedSafUriString.first().isNullOrBlank(),
            totalStoredWorkouts = workouts.size,
            recentMergedSessions = merged.take(30),
            personalRecords = bests,
            weeklySummary = weekly
        )
        val diffKey = FitnessDomainEngine.computeDiffKey(snapshot)
        if (diffKey != preferencesStore.lastSyncDiffKey.first()) {
            preferencesStore.recordSyncDiff(nowEpochMs, diffKey)
        }
        return snapshot
    }

    suspend fun simulateOpenGymImport(
        format: OpenGymImportFormat = OpenGymImportFormat.JSON,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DevLabActionResult {
        val sample = when (format) {
            OpenGymImportFormat.CSV -> """
                date,workout,exercise,set,weight_kg,reps,warmup,duration_min,muscle_group
                2026-12-24,Upper A,Bench Press,1,40,10,true,55,Chest
                2026-12-24,Upper A,Bench Press,2,80,6,false,55,Chest
                2026-12-25,Upper A,Bench Press,1,85,6,false,58,Chest
            """.trimIndent()
            else -> """
                {
                  "workouts": [
                    {
                      "id": "dev_w1",
                      "name": "Upper Power (Dev)",
                      "date": "2026-12-24",
                      "startedAt": "2026-12-24T17:00:00Z",
                      "durationMin": 55,
                      "unit": "kg",
                      "exercises": [
                        { "name": "Bench Press", "muscleGroup": "Chest", "sets": [
                          { "weight": 40, "reps": 10, "warmup": true },
                          { "weight": 80, "reps": 5 }
                        ]}
                      ]
                    },
                    {
                      "id": "dev_w2",
                      "name": "Upper Power B (Dev)",
                      "date": "2026-12-25",
                      "startedAt": "2026-12-25T17:00:00Z",
                      "durationMin": 60,
                      "unit": "kg",
                      "exercises": [
                        { "name": "Bench Press", "muscleGroup": "Chest", "sets": [
                          { "weight": 85, "reps": 5 }
                        ]}
                      ]
                    }
                  ]
                }
            """.trimIndent()
        }
        val parsed = OpenGymWorkoutParser.parse(
            rawText = sample,
            fileName = if (format == OpenGymImportFormat.CSV) "dev.csv" else "dev.json",
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        val (bests, prs) = FitnessDomainEngine.detectPersonalRecords(parsed.importedSessions, emptyMap())
        val latest = parsed.importedSessions.lastOrNull()
        val bossHook = latest?.let { FitnessDomainEngine.buildBossDamageSummary(it, prs) }
        preferencesStore.setSyntheticWorkouts(parsed.importedSessions)
        return DevLabActionResult.Success(
            summary = "Simulated ${parsed.format.name} openGym import: ${parsed.importedSessions.size} session(s), ${prs.size} PR hit(s)",
            details = mapOf(
                "format" to parsed.format.name,
                "sessions" to parsed.importedSessions.size.toString(),
                "prs" to prs.size.toString(),
                "bestsCount" to bests.size.toString(),
                "bossTier" to bossHook?.suggestedIntensityTier.orEmpty()
            )
        )
    }

    suspend fun simulateOpenGymHealthConnectMerge(
        nowEpochMs: Long = System.currentTimeMillis()
    ): DevLabActionResult {
        val sampleJson = """
            [{
              "id": "dev_merge_og",
              "name": "Upper Body Push (openGym)",
              "date": "2026-12-25",
              "startedAt": "2026-12-25T18:00:00Z",
              "durationMin": 50,
              "exercises": [{ "name": "Overhead Press", "sets": [{ "weight": 55, "reps": 6 }] }]
            }]
        """.trimIndent()
        val ogWorkouts = OpenGymWorkoutParser.parse(sampleJson, "merge.json", nowEpochMs = nowEpochMs).importedSessions
        val startMs = ogWorkouts.first().startEpochMs
        val endMs = ogWorkouts.first().endEpochMs
        val hcSession = HealthExerciseSession(
            recordId = "dev_merge_hc",
            title = null,
            exerciseTypeCode = 70,
            exerciseTypeLabel = "Strength Training",
            startEpochMs = startMs + 2L * 60_000L,
            endEpochMs = endMs + 1L * 60_000L,
            durationMinutes = 49,
            sourcePackageName = "com.sec.android.app.shealth",
            caloriesKcal = 310.0
        )
        val merged = FitnessDomainEngine.mergeWithHealthConnect(ogWorkouts, listOf(hcSession))
        val first = merged.first()
        return DevLabActionResult.Success(
            summary = "Merged openGym + Watch/HC: isCrossSourceMerged=${first.isCrossSourceMerged}, sources=${first.mergedSourcePackages.size}",
            details = mapOf(
                "mergedCount" to merged.size.toString(),
                "isCrossSourceMerged" to first.isCrossSourceMerged.toString(),
                "sources" to first.mergedSourcePackages.joinToString(",")
            )
        )
    }
}
