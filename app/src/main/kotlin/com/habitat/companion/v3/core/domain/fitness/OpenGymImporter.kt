package com.habitat.companion.v3.core.domain.fitness

import com.habitat.companion.v3.core.domain.integration.WorkoutSessionSummary
import com.habitat.companion.v3.core.domain.rpg.BossDamageEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Pure Kotlin openGym JSON backup importer (AGPL-3.0 contract compatibility).
 *
 * Uses `ignoreUnknownKeys = true` STRICTLY for external openGym JSON backups
 * to stay resilient to openGym's internal DB migration (#191).
 * NEVER weakens HabitatBackupDto's strict `ignoreUnknownKeys = false` codec.
 *
 * Documented field assumptions (derived from docs/reference/opengym/docs/INTEGRATIONS.md):
 * - Root container: `{ "workouts": [...] }`, `{ "data": { "workouts": [...] } }`,
 *   `{ "state": { "workouts": [...] } }`, `{ "history": [...] }`, `{ "workout": {...} }`,
 *   or a top-level array `[...]`.
 * - Workout fields: `id`, `name`, `date` (ISO YYYY-MM-DD), `startedAt` (ISO-8601),
 *   `durationMin`, `unit` (`kg` / `lb`), `totals.{sets,volume}`,
 *   `exercises[].sets[].{weight,reps,warmup,pr,isPr}`, `records[]`.
 *
 * ZERO android.* imports.
 */
@Serializable
data class OpenGymSetDto(
    val weight: Double? = null,
    val reps: Int? = null,
    val warmup: Boolean = false,
    val pr: Boolean = false,
    val isPr: Boolean = false
)

@Serializable
data class OpenGymExerciseDto(
    val id: String? = null,
    val name: String? = null,
    val sets: List<OpenGymSetDto> = emptyList()
)

@Serializable
data class OpenGymTotalsDto(
    val exercises: Int? = null,
    val sets: Int? = null,
    val reps: Int? = null,
    val volume: Double? = null
)

@Serializable
data class OpenGymRecordDto(
    val id: String? = null,
    val name: String? = null,
    val weight: Double? = null,
    val reps: Int? = null
)

@Serializable
data class OpenGymWorkoutDto(
    val id: String? = null,
    val name: String? = null,
    val date: String? = null,
    val startedAt: String? = null,
    val endedAt: String? = null,
    val durationMin: Int? = null,
    val unit: String? = "kg",
    val totals: OpenGymTotalsDto? = null,
    val exercises: List<OpenGymExerciseDto> = emptyList(),
    val records: List<OpenGymRecordDto> = emptyList()
)

sealed interface OpenGymParseError {
    val message: String

    data class MalformedJson(override val message: String) : OpenGymParseError
    data class NoWorkoutsFound(override val message: String) : OpenGymParseError
}

class OpenGymParseException(val error: OpenGymParseError, cause: Throwable? = null) :
    RuntimeException(error.message, cause)

object OpenGymBackupParser {
    const val SPOKE_ID = "FITNESS_OPENGYM"
    private const val LB_TO_KG = 0.45359237

    private val externalJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
        explicitNulls = false
    }

    fun parseWorkouts(rawJson: String, importedAtEpochMs: Long): Result<List<WorkoutSessionSummary>> {
        if (rawJson.isBlank()) {
            return Result.failure(OpenGymParseException(OpenGymParseError.MalformedJson("Selected JSON file is empty")))
        }

        val root: JsonElement = try {
            externalJson.parseToJsonElement(rawJson)
        } catch (ex: Exception) {
            return Result.failure(
                OpenGymParseException(
                    OpenGymParseError.MalformedJson(ex.message ?: "Unable to parse openGym JSON"),
                    ex
                )
            )
        }

        val workoutElements = extractWorkoutElements(root)
            ?: return Result.failure(
                OpenGymParseException(
                    OpenGymParseError.NoWorkoutsFound("No 'workouts' array or workout entry found in selected JSON")
                )
            )

        val summaries = workoutElements.mapNotNull { elem ->
            val dto = try {
                externalJson.decodeFromJsonElement(OpenGymWorkoutDto.serializer(), elem)
            } catch (_: Exception) {
                return@mapNotNull null
            }
            toSummary(dto, importedAtEpochMs)
        }

        if (summaries.isEmpty()) {
            return Result.failure(
                OpenGymParseException(
                    OpenGymParseError.NoWorkoutsFound("No valid workout entries found in openGym JSON")
                )
            )
        }

        // Deduplicate within the same file by deterministic session ID
        return Result.success(summaries.distinctBy { it.id })
    }

    fun bossDamageForWorkout(summary: WorkoutSessionSummary): Int =
        if (summary.prCount > 0) BossDamageEngine.PR_CRIT_DAMAGE
        else BossDamageEngine.BASE_TASK_DAMAGE

    private fun extractWorkoutElements(root: JsonElement): List<JsonElement>? = when (root) {
        is JsonArray -> root.toList()
        is JsonObject -> {
            root["workouts"]?.takeIf { it is JsonArray }?.jsonArray?.toList()
                ?: root["history"]?.takeIf { it is JsonArray }?.jsonArray?.toList()
                ?: root["data"]?.takeIf { it is JsonObject }?.jsonObject?.get("workouts")
                    ?.takeIf { it is JsonArray }?.jsonArray?.toList()
                ?: root["state"]?.takeIf { it is JsonObject }?.jsonObject?.get("workouts")
                    ?.takeIf { it is JsonArray }?.jsonArray?.toList()
                ?: root["workout"]?.takeIf { it is JsonObject }?.let { listOf(it) }
                ?: if (root.containsKey("exercises") || root.containsKey("totals")) listOf(root) else null
        }
        else -> null
    }

    private fun toSummary(dto: OpenGymWorkoutDto, importedAtEpochMs: Long): WorkoutSessionSummary? {
        val workSets = dto.exercises.flatMap { ex -> ex.sets.filter { !it.warmup } }
        val setCount = dto.totals?.sets ?: workSets.size
        if (dto.name.isNullOrBlank() && setCount == 0 && dto.exercises.isEmpty()) return null

        val isLb = dto.unit?.equals("lb", ignoreCase = true) == true
        val rawVolume = dto.totals?.volume ?: workSets.sumOf { set ->
            val w = (set.weight ?: 0.0).coerceAtLeast(0.0)
            val r = (set.reps ?: 0).coerceAtLeast(0)
            w * r
        }
        val volumeKg = (if (isLb) rawVolume * LB_TO_KG else rawVolume).coerceAtLeast(0.0)

        val prFromSets = workSets.count { it.pr || it.isPr }
        val prCount = maxOf(dto.records.size, prFromSets)

        val startedMs = parseStartedAtEpochMs(dto.startedAt, dto.date, importedAtEpochMs)
        val dateIso = dto.date?.takeIf { it.isNotBlank() }
            ?: Instant.ofEpochMilli(startedMs).atZone(ZoneOffset.UTC).toLocalDate().toString()
        val displayName = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Workout"
        val durationMin = (dto.durationMin ?: 0).coerceAtLeast(0)

        val stableId = dto.id?.trim()?.takeIf { it.isNotEmpty() }?.let { "opengym_$it" }
            ?: "opengym_${sha256Short("$dateIso|$displayName|$startedMs|$setCount|${volumeKg.toLong()}")}"

        return WorkoutSessionSummary(
            id = stableId,
            name = displayName,
            dateIso = dateIso,
            startedAtEpochMs = startedMs,
            durationMin = durationMin,
            setCount = setCount.coerceAtLeast(0),
            totalVolumeKg = volumeKg,
            prCount = prCount.coerceAtLeast(0),
            importedAtEpochMs = importedAtEpochMs
        )
    }

    private fun parseStartedAtEpochMs(startedAt: String?, dateIso: String?, fallbackMs: Long): Long {
        if (!startedAt.isNullOrBlank()) {
            runCatching { return Instant.parse(startedAt).toEpochMilli() }
        }
        if (!dateIso.isNullOrBlank()) {
            runCatching {
                return LocalDate.parse(dateIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
        }
        return fallbackMs
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
