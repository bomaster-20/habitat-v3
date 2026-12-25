package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.curbox.CurboxFocusGroupSnapshot
import com.habitat.companion.v3.core.domain.curbox.CurboxStandaloneGroupKind
import com.habitat.companion.v3.core.domain.curbox.CurboxStandaloneGroupSnapshot
import com.habitat.companion.v3.core.domain.curbox.CurboxStatusSummary
import com.habitat.companion.v3.core.domain.curbox.CurboxTamperEngine
import com.habitat.companion.v3.core.domain.integration.CurboxFocusGroup
import com.habitat.companion.v3.core.domain.integration.CurboxFocusSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Pure-JVM JSON parser for Curbox AIDL v7 responses using `kotlinx.serialization.json`.
 * Never uses `org.json` so unit tests run directly on the JVM without Robolectric stubs.
 *
 * Matches exact shapes documented in `docs/reference/curbox/CURBOX_API.md`:
 * - `query()` responses contain STRING values for every field.
 * - `list()` responses contain typed JSON arrays (except `STATUS`, which is a JSON object).
 */
object CurboxJsonParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseFocusActive(raw: String?): CurboxFocusSnapshot? {
        val obj = parseObjectOrNull(raw) ?: return null
        return CurboxFocusSnapshot(
            active = obj.stringOrDefault("active", "false").equals("true", ignoreCase = true),
            groupId = obj.stringOrDefault("focus_group_id", ""),
            groupName = obj.stringOrDefault("focus_group", ""),
            remainingMinutes = obj.stringOrDefault("focus_remaining", "0").toIntOrNull() ?: 0,
            endsAtEpochMs = obj.stringOrDefault("focus_ends_at", "0").toLongOrNull() ?: 0L,
            phase = obj.stringOrDefault("focus_phase", "")
        )
    }

    fun parseScreenTimeToday(raw: String?): Int? {
        val obj = parseObjectOrNull(raw) ?: return null
        return obj.stringOrNull("screentime")?.toIntOrNull()
    }

    fun parseReelsToday(raw: String?): Int? {
        val obj = parseObjectOrNull(raw) ?: return null
        return obj.stringOrNull("reels")?.toIntOrNull()
    }

    fun parseFocusGroups(raw: String?): List<CurboxFocusGroup> {
        val arr = parseArrayOrNull(raw) ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.stringOrDefault("id", "")
            if (id.isBlank()) return@mapNotNull null
            CurboxFocusGroup(
                id = id,
                name = obj.stringOrDefault("name", id),
                appsCount = obj.intOrDefault("apps", 0),
                websitesCount = obj.websitesCount(),
                blockMode = obj.stringOrDefault("blockMode", "BLOCK_SELECTED"),
                exitable = obj.booleanOrDefault("exitable", true)
            )
        }
    }

    /**
     * Parses v7 `FOCUS_GROUP_DETAILS` with full sorted `packages` and `websites` lists.
     * Falls back honestly to `FOCUS_GROUPS` counts-only snapshots (`detailsAvailable = false`)
     * when running against an older Curbox build (< v7) or when details return `null`.
     */
    fun parseFocusGroupDetails(
        detailsRaw: String?,
        fallbackGroupsRaw: String? = null
    ): List<CurboxFocusGroupSnapshot> {
        val detailsArr = parseArrayOrNull(detailsRaw)
        if (detailsArr != null) {
            return detailsArr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj.stringOrDefault("id", "")
                if (id.isBlank()) return@mapNotNull null
                val packages = obj.stringList("packages").sorted()
                val websites = obj.stringList("websites").sorted()
                val blockMode = obj.stringOrDefault("blockMode", "BLOCK_SELECTED")
                val exitable = obj.booleanOrDefault("exitable", true)
                val autoTurnOnDnd = obj.booleanOrDefault("autoTurnOnDnd", false)
                val packagesCount = obj.intOrDefault("apps", packages.size)
                val websitesCount = if (obj["websites"] is JsonArray) websites.size else obj.websitesCount()
                CurboxFocusGroupSnapshot(
                    id = id,
                    name = obj.stringOrDefault("name", id),
                    blockMode = blockMode,
                    exitable = exitable,
                    autoTurnOnDnd = autoTurnOnDnd,
                    packagesCount = packagesCount,
                    websitesCount = websitesCount,
                    packages = packages,
                    websites = websites,
                    detailsAvailable = true,
                    configHash = CurboxTamperEngine.computeGroupHash(
                        packages = packages,
                        websites = websites,
                        blockMode = blockMode,
                        exitable = exitable
                    )
                )
            }
        }

        val fallbackArr = parseArrayOrNull(fallbackGroupsRaw) ?: return emptyList()
        return fallbackArr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.stringOrDefault("id", "")
            if (id.isBlank()) return@mapNotNull null
            val blockMode = obj.stringOrDefault("blockMode", "BLOCK_SELECTED")
            val exitable = obj.booleanOrDefault("exitable", true)
            CurboxFocusGroupSnapshot(
                id = id,
                name = obj.stringOrDefault("name", id),
                blockMode = blockMode,
                exitable = exitable,
                autoTurnOnDnd = obj.booleanOrDefault("autoTurnOnDnd", false),
                packagesCount = obj.intOrDefault("apps", 0),
                websitesCount = obj.websitesCount(),
                packages = emptyList(),
                websites = emptyList(),
                detailsAvailable = false,
                configHash = CurboxTamperEngine.computeGroupHash(
                    packages = emptyList(),
                    websites = emptyList(),
                    blockMode = blockMode,
                    exitable = exitable
                )
            )
        }
    }

    fun parseAppBlockerGroups(raw: String?): List<CurboxStandaloneGroupSnapshot> =
        parseStandaloneGroups(raw, CurboxStandaloneGroupKind.APP_BLOCKER, countField = "apps")

    fun parseKeywordGroups(raw: String?): List<CurboxStandaloneGroupSnapshot> =
        parseStandaloneGroups(raw, CurboxStandaloneGroupKind.KEYWORD, countField = "keywords")

    fun parseGrayscaleGroups(raw: String?): List<CurboxStandaloneGroupSnapshot> =
        parseStandaloneGroups(raw, CurboxStandaloneGroupKind.GRAYSCALE, countField = "apps")

    fun parseStatus(raw: String?): CurboxStatusSummary? {
        val obj = parseObjectOrNull(raw) ?: return null
        return CurboxStatusSummary(
            focusActive = obj.booleanOrDefault("focusActive", false),
            focusGroup = obj.stringOrDefault("focusGroup", ""),
            focusRemainingMinutes = obj.intOrDefault("focusRemainingMinutes", 0),
            focusGroupId = obj.stringOrDefault("focusGroupId", ""),
            focusEndsAtEpochMs = obj.longOrDefault("focusEndsAt", 0L),
            focusPhase = obj.stringOrDefault("focusPhase", ""),
            keywordBlocker = obj.booleanOrDefault("keywordBlocker", false),
            reelBlocker = obj.booleanOrDefault("reelBlocker", false),
            reelCounter = obj.booleanOrDefault("reelCounter", false),
            uiHider = obj.booleanOrDefault("uiHider", false)
        )
    }

    private fun parseStandaloneGroups(
        raw: String?,
        kind: CurboxStandaloneGroupKind,
        countField: String
    ): List<CurboxStandaloneGroupSnapshot> {
        val arr = parseArrayOrNull(raw) ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj.stringOrDefault("id", "")
            if (id.isBlank()) return@mapNotNull null
            CurboxStandaloneGroupSnapshot(
                kind = kind,
                id = id,
                name = obj.stringOrDefault("name", id),
                isActive = obj.booleanOrDefault("isActive", false),
                itemCount = obj.intOrDefault(countField, 0),
                excludeSelectedApps = obj.booleanOrDefault("excludeSelectedApps", false)
            )
        }
    }

    private fun parseObjectOrNull(raw: String?): JsonObject? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    private fun parseArrayOrNull(raw: String?): JsonArray? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.stringOrDefault(key: String, default: String): String =
        stringOrNull(key) ?: default

    private fun JsonObject.intOrDefault(key: String, default: Int): Int {
        val elem = this[key] ?: return default
        return runCatching { elem.jsonPrimitive.intOrNull ?: elem.jsonPrimitive.contentOrNull?.toIntOrNull() }
            .getOrNull() ?: default
    }

    private fun JsonObject.longOrDefault(key: String, default: Long): Long {
        val elem = this[key] ?: return default
        return runCatching { elem.jsonPrimitive.longOrNull ?: elem.jsonPrimitive.contentOrNull?.toLongOrNull() }
            .getOrNull() ?: default
    }

    private fun JsonObject.booleanOrDefault(key: String, default: Boolean): Boolean {
        val elem = this[key] ?: return default
        return runCatching {
            elem.jsonPrimitive.booleanOrNull
                ?: elem.jsonPrimitive.contentOrNull?.toBooleanStrictOrNull()
        }.getOrNull() ?: default
    }

    private fun JsonObject.websitesCount(): Int {
        val elem: JsonElement = this["websites"] ?: return 0
        return when (elem) {
            is JsonArray -> elem.size
            else -> runCatching {
                elem.jsonPrimitive.intOrNull ?: elem.jsonPrimitive.contentOrNull?.toIntOrNull()
            }.getOrNull() ?: 0
        }
    }

    private fun JsonObject.stringList(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            runCatching { item.jsonPrimitive.contentOrNull?.trim() }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        }.distinct()
    }
}
