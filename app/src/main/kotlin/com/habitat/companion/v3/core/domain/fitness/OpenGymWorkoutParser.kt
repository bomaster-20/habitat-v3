package com.habitat.companion.v3.core.domain.fitness

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Pure-Kotlin openGym JSON & CSV export parser using `kotlinx.serialization.json` (zero `org.json`).
 * Preserves 100% compatibility with existing `OpenGymBackupParser` JSON containers/fields
 * (derived from `docs/reference/opengym/docs/INTEGRATIONS.md` & `MOBILE.md`).
 *
 * ZERO `android.*` imports, ZERO system clock calls.
 */
object OpenGymWorkoutParser {

    const val MAX_IMPORT_BYTES: Int = 5 * 1024 * 1024 // 5 MB
    const val MAX_SESSIONS_PER_IMPORT: Int = 500
    const val DEFAULT_SOURCE_PACKAGE: String = "ch.opengym.app"
    private const val LB_TO_KG = 0.45359237

    private val externalJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
        explicitNulls = false
    }

    fun computeSha256(rawText: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawText.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeWorkoutKey(
        remoteId: String?,
        localDateIso: String,
        title: String,
        startEpochMs: Long,
        totalWorkingSets: Int,
        totalVolumeKg: Double
    ): String {
        val seed = if (!remoteId.isNullOrBlank()) {
            "id:${remoteId.trim()}"
        } else {
            "$localDateIso|${title.trim().lowercase()}|$startEpochMs|$totalWorkingSets|${totalVolumeKg.toLong()}"
        }
        val hex20 = computeSha256(seed).take(20)
        return "og_$hex20"
    }

    fun detectFormat(rawText: String, fileName: String? = null): OpenGymImportFormat {
        val lowerName = fileName?.lowercase().orEmpty()
        if (lowerName.endsWith(".db") || lowerName.endsWith(".sqlite") || lowerName.endsWith(".sqlite3")) {
            return OpenGymImportFormat.UNSUPPORTED
        }
        if (rawText.startsWith("SQLite format 3") || rawText.any { it == '\u0000' }) {
            return OpenGymImportFormat.UNSUPPORTED
        }
        val trimmed = rawText.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (trimmed.isEmpty()) return OpenGymImportFormat.UNSUPPORTED

        return when {
            lowerName.endsWith(".json") -> OpenGymImportFormat.JSON
            lowerName.endsWith(".csv") -> OpenGymImportFormat.CSV
            trimmed.startsWith("{") || trimmed.startsWith("[") -> OpenGymImportFormat.JSON
            trimmed.lineSequence().firstOrNull()?.contains(",") == true -> OpenGymImportFormat.CSV
            else -> OpenGymImportFormat.UNSUPPORTED
        }
    }

    fun parse(
        rawText: String,
        fileName: String? = null,
        existingFileHashes: Set<String> = emptySet(),
        sourcePackageName: String = DEFAULT_SOURCE_PACKAGE,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneOffset.UTC
    ): OpenGymImportResult {
        val byteSize = rawText.toByteArray(Charsets.UTF_8).size
        val fileHash = computeSha256(rawText)
        if (byteSize > MAX_IMPORT_BYTES) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.UNSUPPORTED,
                fileSha256 = fileHash,
                errorReason = "Export exceeds 5 MB safety limit ($byteSize bytes)"
            )
        }
        val format = detectFormat(rawText, fileName)
        if (format == OpenGymImportFormat.UNSUPPORTED) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.UNSUPPORTED,
                fileSha256 = fileHash,
                errorReason = "Unsupported or binary file format (expected openGym JSON or CSV export)"
            )
        }
        if (fileHash in existingFileHashes) {
            return OpenGymImportResult(
                format = format,
                fileSha256 = fileHash,
                skippedDuplicateFile = true
            )
        }
        val cleaned = rawText.trimStart('\uFEFF')
        return when (format) {
            OpenGymImportFormat.JSON -> parseJson(cleaned, fileHash, sourcePackageName, nowEpochMs, zoneId)
            OpenGymImportFormat.CSV -> parseCsv(cleaned, fileHash, sourcePackageName, nowEpochMs, zoneId)
            OpenGymImportFormat.UNSUPPORTED -> OpenGymImportResult(format, fileHash, errorReason = "Unsupported format")
        }
    }

    private fun parseJson(
        rawJson: String,
        fileHash: String,
        sourcePackageName: String,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): OpenGymImportResult {
        val root: JsonElement = try {
            externalJson.parseToJsonElement(rawJson)
        } catch (ex: Exception) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.JSON,
                fileSha256 = fileHash,
                errorReason = ex.message ?: "Malformed openGym JSON"
            )
        }
        val workoutElements = extractWorkoutElements(root)
            ?: return OpenGymImportResult(
                format = OpenGymImportFormat.JSON,
                fileSha256 = fileHash,
                errorReason = "No workouts array or workout object found in JSON"
            )

        var skipped = 0
        val parsed = mutableListOf<OpenGymWorkoutSession>()
        for (elem in workoutElements.take(MAX_SESSIONS_PER_IMPORT)) {
            val obj = elem as? JsonObject
            if (obj == null) {
                skipped++
                continue
            }
            val session = parseJsonWorkoutObject(obj, sourcePackageName, nowEpochMs, zoneId)
            if (session == null) skipped++ else parsed += session
        }

        val deduped = parsed.distinctBy { it.workoutKey }
        if (deduped.isEmpty()) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.JSON,
                fileSha256 = fileHash,
                skippedMalformedRows = skipped,
                errorReason = "No valid workout entries found in JSON"
            )
        }
        return OpenGymImportResult(
            format = OpenGymImportFormat.JSON,
            fileSha256 = fileHash,
            importedSessions = deduped,
            skippedMalformedRows = skipped
        )
    }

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
                ?: if (root.containsKey("exercises") || root.containsKey("sets") || root.containsKey("totals")) {
                    listOf(root)
                } else {
                    null
                }
        }
        else -> null
    }

    private fun parseJsonWorkoutObject(
        obj: JsonObject,
        sourcePackageName: String,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): OpenGymWorkoutSession? {
        val remoteId = obj.stringOrNull("id")
        val title = (obj.stringOrNull("title") ?: obj.stringOrNull("name"))
            ?.trim()?.takeIf { it.isNotEmpty() } ?: "Workout"
        val isLb = obj.stringOrNull("unit")?.equals("lb", ignoreCase = true) == true

        val sets = mutableListOf<WorkoutSetRecord>()
        val muscleGroups = mutableSetOf<String>()

        val exercisesArr = obj["exercises"] as? JsonArray
        if (exercisesArr != null) {
            for (exElem in exercisesArr) {
                val exObj = exElem as? JsonObject ?: continue
                val exName = (exObj.stringOrNull("name") ?: exObj.stringOrNull("title"))
                    ?.trim()?.takeIf { it.isNotEmpty() } ?: "Exercise"
                val muscle = (exObj.stringOrNull("muscleGroup") ?: exObj.stringOrNull("muscle") ?: exObj.stringOrNull("bodyPart"))
                    ?.trim()?.takeIf { it.isNotEmpty() }
                if (muscle != null) muscleGroups += muscle
                val setsArr = exObj["sets"] as? JsonArray ?: continue
                setsArr.forEachIndexed { idx, setElem ->
                    val setObj = setElem as? JsonObject ?: return@forEachIndexed
                    sets += parseJsonSet(exName, idx + 1, setObj, isLb, muscle)
                }
            }
        } else {
            val flatSetsArr = obj["sets"] as? JsonArray
            flatSetsArr?.forEachIndexed { idx, setElem ->
                val setObj = setElem as? JsonObject ?: return@forEachIndexed
                val exName = (setObj.stringOrNull("exerciseName") ?: setObj.stringOrNull("exercise") ?: setObj.stringOrNull("name"))
                    ?.trim()?.takeIf { it.isNotEmpty() } ?: "Exercise"
                val muscle = setObj.stringOrNull("muscleGroup")?.trim()?.takeIf { it.isNotEmpty() }
                if (muscle != null) muscleGroups += muscle
                sets += parseJsonSet(exName, idx + 1, setObj, isLb, muscle)
            }
        }

        val totalsObj = obj["totals"] as? JsonObject
        val (computedWorkingSets, computedVolume) = FitnessDomainEngine.evaluateWorkoutMetrics(sets)
        val totalWorkingSets = totalsObj?.intOrNull("sets")?.takeIf { computedWorkingSets == 0 && it > 0 } ?: computedWorkingSets
        val totalVolumeKg = totalsObj?.doubleOrNull("volume")?.let { raw ->
            if (computedVolume == 0.0 && raw > 0.0) (if (isLb) raw * LB_TO_KG else raw) else computedVolume
        } ?: computedVolume

        if (title == "Workout" && sets.isEmpty() && totalWorkingSets == 0) return null

        val startedMs = parseTimestampMs(
            obj["startedAt"] ?: obj["startTime"] ?: obj["timestamp"],
            obj.stringOrNull("date"),
            nowEpochMs,
            zoneId
        )
        val durationMin = (obj.intOrNull("durationMin")
            ?: obj.intOrNull("durationMinutes")
            ?: obj.intOrNull("duration")
            ?: 0).coerceAtLeast(0)
        val endedMs = obj["endedAt"]?.let { elem ->
            parseTimestampMs(elem, null, startedMs + durationMin * 60_000L, zoneId)
        } ?: (startedMs + durationMin * 60_000L)
        val effectiveDuration = if (durationMin > 0) {
            durationMin
        } else {
            ((endedMs - startedMs).coerceAtLeast(0L) / 60_000L).toInt()
        }
        val dateIso = obj.stringOrNull("date")?.takeIf { it.isNotBlank() }
            ?: Instant.ofEpochMilli(startedMs).atZone(zoneId).toLocalDate().toString()
        val calories = obj.doubleOrNull("caloriesKcal") ?: obj.doubleOrNull("calories")

        return OpenGymWorkoutSession(
            workoutKey = computeWorkoutKey(remoteId, dateIso, title, startedMs, totalWorkingSets, totalVolumeKg),
            remoteId = remoteId,
            title = title,
            startEpochMs = startedMs,
            endEpochMs = maxOf(startedMs, endedMs),
            durationMinutes = effectiveDuration,
            localDateIso = dateIso,
            sets = sets,
            totalWorkingSets = totalWorkingSets,
            totalVolumeKg = totalVolumeKg,
            muscleGroups = muscleGroups,
            sourceFormat = OpenGymImportFormat.JSON,
            sourcePackageName = sourcePackageName,
            caloriesKcal = calories
        )
    }

    private fun parseJsonSet(
        exerciseName: String,
        setIndex: Int,
        setObj: JsonObject,
        workoutIsLb: Boolean,
        muscleHint: String?
    ): WorkoutSetRecord {
        val rawWeight = setObj.doubleOrNull("weightKg") ?: setObj.doubleOrNull("weight") ?: 0.0
        val explicitKg = setObj.containsKey("weightKg")
        val weightKg = (if (workoutIsLb && !explicitKg) rawWeight * LB_TO_KG else rawWeight).coerceAtLeast(0.0)
        val reps = (setObj.intOrNull("reps") ?: 0).coerceAtLeast(0)
        val isWarmup = setObj.booleanOrNull("isWarmup") ?: setObj.booleanOrNull("warmup") ?: false
        val rpe = setObj.doubleOrNull("rpe")
        val distMeters = setObj.doubleOrNull("distanceMeters")
            ?: setObj.doubleOrNull("distanceKm")?.let { it * 1000.0 }
        val durationSec = setObj.intOrNull("durationSeconds")
            ?: setObj.intOrNull("seconds")
            ?: setObj.doubleOrNull("minutes")?.let { (it * 60.0).toInt() }
        return WorkoutSetRecord(
            exerciseName = exerciseName,
            setIndex = setObj.intOrNull("setIndex") ?: setIndex,
            reps = reps,
            weightKg = weightKg,
            isWarmup = isWarmup,
            rpe = rpe,
            distanceMeters = distMeters,
            durationSeconds = durationSec,
            muscleGroupHint = muscleHint
        )
    }

    private fun parseCsv(
        rawCsv: String,
        fileHash: String,
        sourcePackageName: String,
        nowEpochMs: Long,
        zoneId: ZoneId
    ): OpenGymImportResult {
        val lines = rawCsv.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.size < 2) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.CSV,
                fileSha256 = fileHash,
                errorReason = "CSV export has no data rows"
            )
        }
        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase().replace(" ", "_") }
        fun idxOf(vararg aliases: String): Int = aliases.firstNotNullOfOrNull { a ->
            headers.indexOf(a).takeIf { it >= 0 }
        } ?: -1

        val dateIdx = idxOf("date", "workout_date", "start_time", "started_at")
        val titleIdx = idxOf("workout", "workout_name", "title", "routine", "name")
        val exerciseIdx = idxOf("exercise", "exercise_name")
        val setIdxCol = idxOf("set", "set_order", "set_index")
        val weightKgIdx = idxOf("weight_kg", "weight")
        val weightLbIdx = idxOf("weight_lb", "weight_lbs")
        val repsIdx = idxOf("reps", "repetitions")
        val warmupIdx = idxOf("warmup", "is_warmup", "set_type")
        val rpeIdx = idxOf("rpe")
        val distMIdx = idxOf("distance_m", "distance_meters")
        val distKmIdx = idxOf("distance_km")
        val durSecIdx = idxOf("duration_s", "duration_seconds", "seconds")
        val durMinIdx = idxOf("duration_min", "duration_minutes")
        val muscleIdx = idxOf("muscle_group", "muscle", "body_part")

        if (exerciseIdx < 0 || (weightKgIdx < 0 && weightLbIdx < 0 && repsIdx < 0)) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.CSV,
                fileSha256 = fileHash,
                errorReason = "CSV missing required exercise / weight / reps headers"
            )
        }

        data class GroupKey(val dateIso: String, val title: String)
        val grouped = LinkedHashMap<GroupKey, MutableList<Pair<WorkoutSetRecord, Int>>>()
        var skipped = 0

        for (line in lines.drop(1)) {
            val cols = splitCsvLine(line)
            val exerciseName = cols.getOrNull(exerciseIdx)?.trim()?.takeIf { it.isNotEmpty() }
            if (exerciseName == null) {
                skipped++
                continue
            }
            val rawDate = cols.getOrNull(dateIdx)?.trim().orEmpty()
            val dateIso = rawDate.take(10).takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
                ?: Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
            val title = cols.getOrNull(titleIdx)?.trim()?.takeIf { it.isNotEmpty() } ?: "Workout"
            val repsStr = cols.getOrNull(repsIdx)?.trim()
            val reps = if (repsStr.isNullOrEmpty()) 0 else repsStr.toIntOrNull() ?: run { skipped++; continue }
            val weightKg = when {
                weightKgIdx >= 0 -> {
                    val s = cols.getOrNull(weightKgIdx)?.trim()
                    if (s.isNullOrEmpty()) 0.0 else s.toDoubleOrNull() ?: run { skipped++; continue }
                }
                weightLbIdx >= 0 -> {
                    val s = cols.getOrNull(weightLbIdx)?.trim()
                    if (s.isNullOrEmpty()) 0.0 else (s.toDoubleOrNull() ?: run { skipped++; continue }) * LB_TO_KG
                }
                else -> 0.0
            }.coerceAtLeast(0.0)
            val warmupRaw = cols.getOrNull(warmupIdx)?.trim()?.lowercase().orEmpty()
            val isWarmup = warmupRaw == "true" || warmupRaw == "1" || warmupRaw == "warmup" || warmupRaw == "w"
            val setIndex = cols.getOrNull(setIdxCol)?.trim()?.toIntOrNull()
                ?: ((grouped[GroupKey(dateIso, title)]?.size ?: 0) + 1)
            val rpe = cols.getOrNull(rpeIdx)?.trim()?.toDoubleOrNull()
            val distM = cols.getOrNull(distMIdx)?.trim()?.toDoubleOrNull()
                ?: cols.getOrNull(distKmIdx)?.trim()?.toDoubleOrNull()?.let { it * 1000.0 }
            val durSec = cols.getOrNull(durSecIdx)?.trim()?.toIntOrNull()
            val durMin = cols.getOrNull(durMinIdx)?.trim()?.toIntOrNull() ?: 0
            val muscle = cols.getOrNull(muscleIdx)?.trim()?.takeIf { it.isNotEmpty() }

            val rec = WorkoutSetRecord(
                exerciseName = exerciseName,
                setIndex = setIndex,
                reps = reps.coerceAtLeast(0),
                weightKg = weightKg,
                isWarmup = isWarmup,
                rpe = rpe,
                distanceMeters = distM,
                durationSeconds = durSec,
                muscleGroupHint = muscle
            )
            grouped.getOrPut(GroupKey(dateIso, title)) { mutableListOf() }.add(rec to durMin)
        }

        val sessions = grouped.entries.take(MAX_SESSIONS_PER_IMPORT).map { (key, rows) ->
            val sets = rows.map { it.first }
            val (workingSets, volumeKg) = FitnessDomainEngine.evaluateWorkoutMetrics(sets)
            val durationMin = rows.maxOfOrNull { it.second }?.coerceAtLeast(0) ?: 0
            val startMs = LocalDate.parse(key.dateIso).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endMs = startMs + durationMin * 60_000L
            val muscles = sets.mapNotNull { it.muscleGroupHint }.toSet()
            OpenGymWorkoutSession(
                workoutKey = computeWorkoutKey(null, key.dateIso, key.title, startMs, workingSets, volumeKg),
                remoteId = null,
                title = key.title,
                startEpochMs = startMs,
                endEpochMs = endMs,
                durationMinutes = durationMin,
                localDateIso = key.dateIso,
                sets = sets,
                totalWorkingSets = workingSets,
                totalVolumeKg = volumeKg,
                muscleGroups = muscles,
                sourceFormat = OpenGymImportFormat.CSV,
                sourcePackageName = sourcePackageName
            )
        }

        if (sessions.isEmpty()) {
            return OpenGymImportResult(
                format = OpenGymImportFormat.CSV,
                fileSha256 = fileHash,
                skippedMalformedRows = skipped,
                errorReason = "No valid workout rows found in CSV"
            )
        }
        return OpenGymImportResult(
            format = OpenGymImportFormat.CSV,
            fileSha256 = fileHash,
            importedSessions = sessions,
            skippedMalformedRows = skipped
        )
    }

    internal fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result += current.toString()
        return result
    }

    private fun parseTimestampMs(
        elem: JsonElement?,
        dateFallbackIso: String?,
        fallbackMs: Long,
        zoneId: ZoneId
    ): Long {
        val prim = elem as? JsonPrimitive
        if (prim != null) {
            prim.longOrNull?.let { num ->
                return if (num in 1_000_000_000L..9_999_999_999L) num * 1000L else num
            }
            val text = prim.contentOrNull?.trim()
            if (!text.isNullOrEmpty()) {
                runCatching { return Instant.parse(text).toEpochMilli() }
                runCatching { return LocalDate.parse(text.take(10)).atStartOfDay(zoneId).toInstant().toEpochMilli() }
            }
        }
        if (!dateFallbackIso.isNullOrBlank()) {
            runCatching { return LocalDate.parse(dateFallbackIso.take(10)).atStartOfDay(zoneId).toInstant().toEpochMilli() }
        }
        return fallbackMs
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString || it.contentOrNull != null }?.contentOrNull

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
