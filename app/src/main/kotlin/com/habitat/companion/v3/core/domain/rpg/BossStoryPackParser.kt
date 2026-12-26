package com.habitat.companion.v3.core.domain.rpg

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Pure-JVM validated JSON Story Pack importer (Wave 10B).
 *
 * Security & balance guarantees:
 * - ZERO `android.*` imports, ZERO `org.json`, ZERO code execution.
 * - Rejects payloads `> 512 KB`, malformed JSON, empty or `> 52` bosses, duplicate `bossId`s,
 *   out-of-range `weekIndex`/`actIndex`, and obvious URL/HTML-script payloads.
 * - Sanitizes BiDi/control characters and angle brackets, caps string lengths, and hard-clamps
 *   numeric stats (`maxHp 50..50_000`, `xpReward 10..2_000`, `goldReward 5..1_000`,
 *   `timeBankRewardMinutes 0..90`) while surfacing every clamp transparently in warnings.
 */
object BossStoryPackParser {

    const val MAX_PACK_BYTES: Int = 512 * 1024
    const val MIN_BOSSES: Int = 1
    const val MAX_BOSSES: Int = 52
    const val MIN_HP: Int = 50
    const val MAX_HP: Int = 50_000
    const val MIN_XP: Int = 10
    const val MAX_XP: Int = 2_000
    const val MIN_GOLD: Int = 5
    const val MAX_GOLD: Int = 1_000
    const val MIN_TIME_BANK_MINUTES: Int = 0
    const val MAX_TIME_BANK_MINUTES: Int = BossConfig.HARD_MAX_TIME_BANK_BOUNTY_MINUTES

    private const val MAX_ID_LEN = 48
    private const val MAX_PACK_TITLE_LEN = 60
    private const val MAX_AUTHOR_LEN = 48
    private const val MAX_NAME_LEN = 60
    private const val MAX_TITLE_LEN = 80
    private const val MAX_LORE_LEN = 280
    private const val MAX_ELEMENT_LEN = 24
    private const val MAX_THEME_KEY_LEN = 32

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val forbiddenUrlOrScriptRegex = Regex(
        """(?i)(https?://|ftp://|javascript:|data:|<script|onerror\s*=|onload\s*=|eval\s*\()"""
    )
    private val bidiAndControlRegex = Regex("""[\u0000-\u001F\u007F\u200E\u200F\u202A-\u202E\u2066-\u2069\uFEFF]""")
    private val idSanitizeRegex = Regex("""[^a-zA-Z0-9_\-]""")

    @Serializable
    private data class RawStoryPackDto(
        val packId: String? = null,
        val packTitle: String? = null,
        val packAuthor: String? = null,
        val version: Int = 1,
        val bosses: List<RawBossDto>? = null
    )

    @Serializable
    private data class RawBossDto(
        val bossId: String? = null,
        val weekIndex: Int? = null,
        val actIndex: Int? = null,
        val actTitle: String? = null,
        val name: String? = null,
        val title: String? = null,
        val lore: String? = null,
        val elementTag: String? = null,
        val visualThemeKey: String? = null,
        val baseTier: String? = null,
        val baseMaxHp: Int? = null,
        val baseXpReward: Int? = null,
        val baseGoldReward: Int? = null,
        val baseTimeBankRewardMinutes: Int? = null
    )

    fun parse(rawJson: String): StoryPackImportResult {
        if (rawJson.isBlank()) {
            return StoryPackImportResult.Invalid("Story pack JSON is empty.")
        }
        val byteSize = rawJson.toByteArray(Charsets.UTF_8).size
        if (byteSize > MAX_PACK_BYTES) {
            return StoryPackImportResult.Invalid("Story pack exceeds 512 KB limit ($byteSize bytes).")
        }

        val decoded = try {
            json.decodeFromString(RawStoryPackDto.serializer(), rawJson)
        } catch (ex: Exception) {
            return StoryPackImportResult.Invalid("Malformed story pack JSON: ${ex.message ?: "parse error"}")
        }

        val rawBosses = decoded.bosses
            ?: return StoryPackImportResult.Invalid("Missing required 'bosses' array.")
        if (rawBosses.size !in MIN_BOSSES..MAX_BOSSES) {
            return StoryPackImportResult.Invalid("Story pack must contain between $MIN_BOSSES and $MAX_BOSSES bosses (found ${rawBosses.size}).")
        }

        val rawPackId = decoded.packId?.trim().orEmpty()
        val packId = idSanitizeRegex.replace(rawPackId, "_").trim('_').take(MAX_ID_LEN)
        if (packId.isEmpty()) {
            return StoryPackImportResult.Invalid("Missing or invalid 'packId'.")
        }

        val packTitle = sanitizeText(decoded.packTitle, MAX_PACK_TITLE_LEN)
            ?: return StoryPackImportResult.Invalid("Missing or unsafe 'packTitle'.")
        val packAuthor = sanitizeText(decoded.packAuthor ?: "Community", MAX_AUTHOR_LEN)
            ?: return StoryPackImportResult.Invalid("Unsafe 'packAuthor' text.")
        if (containsForbiddenMarkupOrUrl(decoded.packTitle) || containsForbiddenMarkupOrUrl(decoded.packAuthor)) {
            return StoryPackImportResult.Invalid("Story pack metadata must not contain URLs or script payloads.")
        }

        val warnings = mutableListOf<String>()
        val seenIds = mutableSetOf<String>()
        val parsedBosses = mutableListOf<BossDefinition>()

        rawBosses.forEachIndexed { index, raw ->
            val label = "boss[$index]"
            val cleanBossId = idSanitizeRegex.replace(raw.bossId?.trim().orEmpty(), "_").trim('_').take(MAX_ID_LEN)
            if (cleanBossId.isEmpty()) {
                return StoryPackImportResult.Invalid("$label is missing a valid 'bossId'.")
            }
            if (!seenIds.add(cleanBossId)) {
                return StoryPackImportResult.Invalid("Duplicate bossId '$cleanBossId' in story pack.")
            }

            val weekIndex = raw.weekIndex
                ?: return StoryPackImportResult.Invalid("$label ('$cleanBossId') is missing 'weekIndex'.")
            if (weekIndex !in 1..52) {
                return StoryPackImportResult.Invalid("$label ('$cleanBossId') weekIndex must be in 1..52 (got $weekIndex).")
            }

            val actIndex = raw.actIndex
                ?: return StoryPackImportResult.Invalid("$label ('$cleanBossId') is missing 'actIndex'.")
            if (actIndex !in 1..4) {
                return StoryPackImportResult.Invalid("$label ('$cleanBossId') actIndex must be in 1..4 (got $actIndex).")
            }

            val fieldsToScan = listOf(raw.actTitle, raw.name, raw.title, raw.lore, raw.elementTag, raw.visualThemeKey)
            if (fieldsToScan.any { containsForbiddenMarkupOrUrl(it) }) {
                return StoryPackImportResult.Invalid("$label ('$cleanBossId') contains forbidden URL or script content.")
            }

            val name = sanitizeText(raw.name, MAX_NAME_LEN)
                ?: return StoryPackImportResult.Invalid("$label ('$cleanBossId') is missing 'name'.")
            val title = sanitizeText(raw.title ?: "Custom Encounter", MAX_TITLE_LEN) ?: "Custom Encounter"
            val actTitle = sanitizeText(raw.actTitle ?: "Act $actIndex", MAX_NAME_LEN) ?: "Act $actIndex"
            val lore = sanitizeText(raw.lore ?: "", MAX_LORE_LEN).orEmpty()
            val elementTag = sanitizeText(raw.elementTag ?: "custom", MAX_ELEMENT_LEN) ?: "custom"
            val visualThemeKey = idSanitizeRegex.replace(
                sanitizeText(raw.visualThemeKey ?: "obsidian_ember", MAX_THEME_KEY_LEN) ?: "obsidian_ember",
                "_"
            ).ifBlank { "obsidian_ember" }

            val rawTier = raw.baseTier?.trim()?.uppercase()
            val tier = when {
                rawTier == BossTier.ACT_FINALE_BOSS.name -> BossTier.ACT_FINALE_BOSS
                rawTier == BossTier.WEEKLY_BOSS.name -> BossTier.WEEKLY_BOSS
                else -> BossTier.CUSTOM_STORY_BOSS
            }

            val hp = clampWithWarning(raw.baseMaxHp ?: 300, MIN_HP, MAX_HP, "$cleanBossId.baseMaxHp", warnings)
            val xp = clampWithWarning(raw.baseXpReward ?: 100, MIN_XP, MAX_XP, "$cleanBossId.baseXpReward", warnings)
            val gold = clampWithWarning(raw.baseGoldReward ?: 50, MIN_GOLD, MAX_GOLD, "$cleanBossId.baseGoldReward", warnings)
            val tbMin = clampWithWarning(
                raw.baseTimeBankRewardMinutes ?: 25,
                MIN_TIME_BANK_MINUTES,
                MAX_TIME_BANK_MINUTES,
                "$cleanBossId.baseTimeBankRewardMinutes",
                warnings
            )

            parsedBosses += BossDefinition(
                bossId = cleanBossId,
                weekIndex = weekIndex,
                actIndex = actIndex,
                actTitle = actTitle,
                name = name,
                title = title,
                lore = lore,
                elementTag = elementTag,
                visualThemeKey = visualThemeKey,
                baseTier = tier,
                baseMaxHp = hp,
                baseXpReward = xp,
                baseGoldReward = gold,
                baseTimeBankRewardMinutes = tbMin
            )
        }

        val sortedBosses = parsedBosses.sortedBy { it.weekIndex }
        return StoryPackImportResult.Valid(
            pack = BossStoryPack(
                packId = packId,
                packTitle = packTitle,
                packAuthor = packAuthor,
                version = decoded.version.coerceAtLeast(1),
                bosses = sortedBosses
            ),
            warnings = warnings
        )
    }

    private fun clampWithWarning(
        rawValue: Int,
        min: Int,
        max: Int,
        fieldLabel: String,
        warnings: MutableList<String>
    ): Int {
        val clamped = rawValue.coerceIn(min, max)
        if (clamped != rawValue) {
            warnings += "Clamped $fieldLabel from $rawValue to $clamped ($min..$max)."
        }
        return clamped
    }

    private fun containsForbiddenMarkupOrUrl(input: String?): Boolean {
        if (input.isNullOrBlank()) return false
        return forbiddenUrlOrScriptRegex.containsMatchIn(input)
    }

    private fun sanitizeText(input: String?, maxLen: Int): String? {
        if (input == null) return null
        val cleaned = input
            .replace(bidiAndControlRegex, "")
            .replace('<', ' ')
            .replace('>', ' ')
            .trim()
            .replace(Regex("""\s{2,}"""), " ")
            .take(maxLen)
            .trim()
        return cleaned.ifEmpty { null }
    }
}
