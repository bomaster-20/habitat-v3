package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.ActiveBossState
import com.habitat.companion.v3.core.domain.rpg.BossStatus
import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.domain.rpg.combat.CombatEnemyState
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class StippleTone {
    PRIMARY,
    HIGHLIGHT,
    SHADOW,
    ACCENT,
    EMBER_RIM
}

enum class StippleBossArchetype {
    CROWN,
    HORN,
    SHIELD,
    WING,
    SPIRAL,
    MONOLITH
}

enum class StippleBossState {
    LOCKED,
    ACTIVE,
    LOW_HP,
    DEFEATED,
    DOWNED_RECOVERY
}

data class StippleDot(
    val x: Float,
    val y: Float,
    val radiusNorm: Float,
    val tone: StippleTone,
    val alpha: Float
)

data class StippleRing(
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
    val strokeWidthNorm: Float,
    val tone: StippleTone,
    val alpha: Float
)

data class StipplePoint(
    val x: Float,
    val y: Float
)

data class StippleTint(
    val alphaMultiplier: Float,
    val useMutedTone: Boolean,
    val showLowHpRim: Boolean,
    val showDefeatedSlash: Boolean,
    val useCoolRecoveryTone: Boolean
)

data class StippleBossBlueprint(
    val bossKey: String,
    val tier: BossTier,
    val archetype: StippleBossArchetype,
    val accentKey: String,
    val seed: Long,
    val dots: List<StippleDot>,
    val silhouetteRings: List<StippleRing>,
    val coreGlyphPoints: List<StipplePoint>,
    val isThumbnail: Boolean
)

/**
 * Pure-Kotlin deterministic procedural stipple portrait generator (Wave 12D).
 *
 * - 100% original geometric silhouettes (crown, horn, shield, wing, spiral, monolith).
 * - FNV-1a 64-bit cross-runtime deterministic seeding (zero `String.hashCode()` drift).
 * - Strictly capped dot budgets (`<= 520` portrait, `<= 160` thumbnail) for smooth 60/120 Hz pacing.
 * - ZERO `android.*` imports, ZERO unseeded RNG, ZERO wall-clock calls.
 */
object StippleBossGenerator {

    const val MAX_PORTRAIT_DOTS: Int = 520
    const val MAX_THUMBNAIL_DOTS: Int = 160
    const val LOW_HP_THRESHOLD_RATIO: Float = 0.30f

    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325UL
    private const val FNV_PRIME: Long = 1099511628211L // 0x100000001b3UL

    fun fnv1a64(input: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (i in input.indices) {
            hash = hash xor input[i].code.toLong()
            hash *= FNV_PRIME
        }
        return hash
    }

    fun deriveSeed(bossId: String, tier: BossTier, elementTag: String = ""): Long =
        fnv1a64("habitat_stipple_v1|$bossId|${tier.name}|${elementTag.lowercase()}")

    fun resolveArchetype(
        bossId: String,
        tier: BossTier,
        elementTag: String = ""
    ): StippleBossArchetype {
        val tag = elementTag.lowercase()
        val hash = fnv1a64("$bossId|${tier.name}|$tag")
        val pick = ((hash ushr 16) and 0x7FFF_FFFFL).toInt()

        return when {
            tier == BossTier.MEGA_BOSS -> StippleBossArchetype.CROWN
            tier == BossTier.ACT_FINALE_BOSS -> if (pick % 2 == 0) StippleBossArchetype.MONOLITH else StippleBossArchetype.CROWN
            tag in setOf("ember", "fire", "ash", "soot", "obsidian") -> {
                if (pick % 2 == 0) StippleBossArchetype.HORN else StippleBossArchetype.MONOLITH
            }
            tag in setOf("frost", "prism", "dusk", "shadow", "tide", "echo") -> {
                if (pick % 2 == 0) StippleBossArchetype.SPIRAL else StippleBossArchetype.WING
            }
            tag in setOf("iron", "stone", "brass", "bronze", "marble", "clay", "earth") -> {
                if (pick % 2 == 0) StippleBossArchetype.SHIELD else StippleBossArchetype.MONOLITH
            }
            tag in setOf("mist", "spark", "storm", "dawn", "silver", "gold", "amber") -> {
                if (pick % 2 == 0) StippleBossArchetype.WING else StippleBossArchetype.CROWN
            }
            else -> StippleBossArchetype.entries[pick % StippleBossArchetype.entries.size]
        }
    }

    fun resolveAccentKey(elementTag: String): String = when (elementTag.lowercase()) {
        "ember", "fire", "ash", "soot", "copper", "obsidian" -> "ember"
        "frost", "ice", "tide", "mist", "slate", "silver" -> "frost"
        "prism", "dusk", "velvet", "shadow", "storm", "ink", "echo", "spark" -> "arcane"
        "vine", "moss", "thorn", "dawn", "hemp", "parchment" -> "verdant"
        else -> "shield"
    }

    fun resolveBossState(
        boss: ActiveBossState?,
        isDowned: Boolean = false
    ): StippleBossState {
        if (isDowned) return StippleBossState.DOWNED_RECOVERY
        if (boss == null) return StippleBossState.LOCKED
        return when (boss.status) {
            BossStatus.DEFEATED,
            BossStatus.DELETED_VIA_FRICTION -> StippleBossState.DEFEATED
            BossStatus.LOCKED -> StippleBossState.LOCKED
            BossStatus.ACTIVE -> {
                val maxHp = boss.effectiveMaxHp.coerceAtLeast(1)
                val ratio = boss.currentHp.toFloat() / maxHp.toFloat()
                if (ratio <= LOW_HP_THRESHOLD_RATIO) StippleBossState.LOW_HP else StippleBossState.ACTIVE
            }
        }
    }

    fun resolveEnemyState(
        enemy: CombatEnemyState,
        isDowned: Boolean = false
    ): StippleBossState {
        if (isDowned) return StippleBossState.DOWNED_RECOVERY
        if (enemy.currentHp <= 0) return StippleBossState.DEFEATED
        val maxHp = enemy.maxHp.coerceAtLeast(1)
        val ratio = enemy.currentHp.toFloat() / maxHp.toFloat()
        return if (ratio <= LOW_HP_THRESHOLD_RATIO) StippleBossState.LOW_HP else StippleBossState.ACTIVE
    }

    fun resolveTierForEnemyKind(kind: EnemyKind): BossTier = when (kind) {
        EnemyKind.ACT_BOSS_GUARDIAN -> BossTier.ACT_FINALE_BOSS
        EnemyKind.ELITE_MONSTER -> BossTier.WEEKLY_BOSS
        EnemyKind.CRITTER,
        EnemyKind.STANDARD_MONSTER -> BossTier.CUSTOM_STORY_BOSS
    }

    fun resolveElementForEnemyKind(kind: EnemyKind): String = when (kind) {
        EnemyKind.CRITTER -> "frost"
        EnemyKind.ELITE_MONSTER -> "prism"
        EnemyKind.ACT_BOSS_GUARDIAN -> "ember"
        EnemyKind.STANDARD_MONSTER -> "iron"
    }

    fun stateTintAndAlpha(state: StippleBossState, tone: StippleTone): StippleTint = when (state) {
        StippleBossState.LOCKED -> StippleTint(
            alphaMultiplier = if (tone == StippleTone.SHADOW) 0.48f else 0.34f,
            useMutedTone = true,
            showLowHpRim = false,
            showDefeatedSlash = false,
            useCoolRecoveryTone = false
        )
        StippleBossState.ACTIVE -> StippleTint(
            alphaMultiplier = 1.0f,
            useMutedTone = false,
            showLowHpRim = false,
            showDefeatedSlash = false,
            useCoolRecoveryTone = false
        )
        StippleBossState.LOW_HP -> StippleTint(
            alphaMultiplier = if (tone == StippleTone.EMBER_RIM || tone == StippleTone.ACCENT) 1.0f else 0.94f,
            useMutedTone = false,
            showLowHpRim = true,
            showDefeatedSlash = false,
            useCoolRecoveryTone = false
        )
        StippleBossState.DEFEATED -> StippleTint(
            alphaMultiplier = 0.36f,
            useMutedTone = true,
            showLowHpRim = false,
            showDefeatedSlash = true,
            useCoolRecoveryTone = false
        )
        StippleBossState.DOWNED_RECOVERY -> StippleTint(
            alphaMultiplier = 0.56f,
            useMutedTone = true,
            showLowHpRim = false,
            showDefeatedSlash = false,
            useCoolRecoveryTone = true
        )
    }

    fun generate(
        bossId: String,
        tier: BossTier,
        elementTag: String = "",
        thumbnailMode: Boolean = false
    ): StippleBossBlueprint {
        val safeKey = bossId.ifBlank { "habitat_unknown_boss" }
        val seed = deriveSeed(safeKey, tier, elementTag)
        val rng = Random(seed)
        val archetype = resolveArchetype(safeKey, tier, elementTag)
        val accentKey = resolveAccentKey(elementTag)

        val fullDots = ArrayList<StippleDot>(MAX_PORTRAIT_DOTS)
        val coreGlyphPoints = buildCoreGlyph(archetype, rng)
        val rings = buildSilhouetteRings(archetype, tier, rng)

        // 1. Bilateral structural contour dots (gives crisp silhouette readability even in thumbnails)
        appendSymmetricContour(fullDots, archetype, tier, rng)

        // 2. Interior tonal fill stippling keyed to archetype geometry
        val remaining = (MAX_PORTRAIT_DOTS - fullDots.size).coerceAtLeast(0)
        appendInteriorStipple(fullDots, archetype, remaining, rng)

        // Ensure strict upper bound and normalized coordinates
        val boundedFull = if (fullDots.size > MAX_PORTRAIT_DOTS) {
            fullDots.subList(0, MAX_PORTRAIT_DOTS).toList()
        } else {
            fullDots.toList()
        }

        val finalDots = if (thumbnailMode) {
            thinDeterministically(boundedFull, MAX_THUMBNAIL_DOTS)
        } else {
            boundedFull
        }

        return StippleBossBlueprint(
            bossKey = safeKey,
            tier = tier,
            archetype = archetype,
            accentKey = accentKey,
            seed = seed,
            dots = finalDots,
            silhouetteRings = rings,
            coreGlyphPoints = coreGlyphPoints,
            isThumbnail = thumbnailMode
        )
    }

    private fun thinDeterministically(
        source: List<StippleDot>,
        cap: Int
    ): List<StippleDot> {
        if (source.size <= cap) return source
        // Prioritize accent/ember/highlight contour dots, then stride evenly across the rest
        val prioritized = source.filter {
            it.tone == StippleTone.ACCENT || it.tone == StippleTone.EMBER_RIM || it.tone == StippleTone.HIGHLIGHT
        }
        val secondary = source.filterNot {
            it.tone == StippleTone.ACCENT || it.tone == StippleTone.EMBER_RIM || it.tone == StippleTone.HIGHLIGHT
        }
        val result = ArrayList<StippleDot>(cap)
        val pStep = (prioritized.size.toFloat() / (cap * 0.55f).coerceAtLeast(1f)).coerceAtLeast(1f)
        var cursor = 0f
        while (cursor < prioritized.size && result.size < cap) {
            result += prioritized[cursor.toInt().coerceIn(0, prioritized.lastIndex)]
            cursor += pStep
        }
        val slotsLeft = cap - result.size
        if (slotsLeft > 0 && secondary.isNotEmpty()) {
            val sStep = secondary.size.toFloat() / slotsLeft.toFloat()
            var sc = 0f
            while (result.size < cap && sc < secondary.size) {
                result += secondary[sc.toInt().coerceIn(0, secondary.lastIndex)]
                sc += sStep
            }
        }
        return result.take(cap)
    }

    private fun buildCoreGlyph(archetype: StippleBossArchetype, rng: Random): List<StipplePoint> {
        val jitterY = (rng.nextFloat() - 0.5f) * 0.02f
        val cy = 0.50f + jitterY
        return when (archetype) {
            StippleBossArchetype.CROWN -> listOf(
                StipplePoint(0.30f, cy - 0.12f),
                StipplePoint(0.40f, cy - 0.04f),
                StipplePoint(0.50f, cy - 0.22f),
                StipplePoint(0.60f, cy - 0.04f),
                StipplePoint(0.70f, cy - 0.12f),
                StipplePoint(0.64f, cy + 0.14f),
                StipplePoint(0.36f, cy + 0.14f)
            )
            StippleBossArchetype.HORN -> listOf(
                StipplePoint(0.50f, cy + 0.22f),
                StipplePoint(0.34f, cy + 0.02f),
                StipplePoint(0.24f, cy - 0.22f),
                StipplePoint(0.42f, cy - 0.08f),
                StipplePoint(0.50f, cy - 0.16f),
                StipplePoint(0.58f, cy - 0.08f),
                StipplePoint(0.76f, cy - 0.22f),
                StipplePoint(0.66f, cy + 0.02f)
            )
            StippleBossArchetype.SHIELD -> listOf(
                StipplePoint(0.50f, cy - 0.22f),
                StipplePoint(0.70f, cy - 0.14f),
                StipplePoint(0.67f, cy + 0.08f),
                StipplePoint(0.50f, cy + 0.26f),
                StipplePoint(0.33f, cy + 0.08f),
                StipplePoint(0.30f, cy - 0.14f)
            )
            StippleBossArchetype.WING -> listOf(
                StipplePoint(0.50f, cy - 0.16f),
                StipplePoint(0.80f, cy - 0.20f),
                StipplePoint(0.68f, cy + 0.04f),
                StipplePoint(0.50f, cy + 0.20f),
                StipplePoint(0.32f, cy + 0.04f),
                StipplePoint(0.20f, cy - 0.20f)
            )
            StippleBossArchetype.SPIRAL -> List(8) { idx ->
                val a = idx * (2.0 * PI / 8.0) - PI / 2.0
                val r = if (idx % 2 == 0) 0.20f else 0.11f
                StipplePoint(
                    (0.50f + cos(a).toFloat() * r).clampNorm(),
                    (cy + sin(a).toFloat() * r).clampNorm()
                )
            }
            StippleBossArchetype.MONOLITH -> listOf(
                StipplePoint(0.50f, cy - 0.26f),
                StipplePoint(0.64f, cy - 0.14f),
                StipplePoint(0.62f, cy + 0.22f),
                StipplePoint(0.38f, cy + 0.22f),
                StipplePoint(0.36f, cy - 0.14f)
            )
        }
    }

    private fun buildSilhouetteRings(
        archetype: StippleBossArchetype,
        tier: BossTier,
        rng: Random
    ): List<StippleRing> {
        val baseRx = 0.29f + rng.nextFloat() * 0.04f
        val baseRy = 0.30f + rng.nextFloat() * 0.04f
        val rings = mutableListOf(
            StippleRing(0.50f, 0.50f, baseRx, baseRy, 0.005f, StippleTone.SHADOW, 0.42f),
            StippleRing(0.50f, 0.50f, baseRx * 0.68f, baseRy * 0.68f, 0.004f, StippleTone.ACCENT, 0.48f)
        )
        if (tier == BossTier.MEGA_BOSS || tier == BossTier.ACT_FINALE_BOSS || archetype == StippleBossArchetype.CROWN) {
            rings += StippleRing(0.50f, 0.50f, (baseRx + 0.08f).coerceAtMost(0.44f), (baseRy + 0.08f).coerceAtMost(0.44f), 0.006f, StippleTone.EMBER_RIM, 0.55f)
        }
        return rings
    }

    private fun appendSymmetricContour(
        out: MutableList<StippleDot>,
        archetype: StippleBossArchetype,
        tier: BossTier,
        rng: Random
    ) {
        val tierBoost = when (tier) {
            BossTier.MEGA_BOSS -> 14
            BossTier.ACT_FINALE_BOSS -> 10
            BossTier.WEEKLY_BOSS -> 4
            BossTier.CUSTOM_STORY_BOSS -> 0
        }
        val pairCount = 74 + tierBoost
        for (i in 0 until pairCount) {
            if (out.size + 2 > MAX_PORTRAIT_DOTS) break
            val t = i.toFloat() / pairCount.toFloat()
            val angle = t * PI.toFloat() - (PI.toFloat() / 2f)
            val shapeR = radiusProfile(archetype, angle, rng)
            val spread = 0.015f + rng.nextFloat() * 0.030f
            val rx = shapeR + (rng.nextFloat() - 0.5f) * spread
            val ry = shapeR * (1.06f + (rng.nextFloat() - 0.5f) * 0.08f)

            val dx = cos(angle) * rx
            val y = (0.52f + sin(angle) * ry).clampNorm()
            val xRight = (0.50f + dx).clampNorm()
            val xLeft = (0.50f - dx).clampNorm()

            val tone = when {
                i % 9 == 0 -> StippleTone.EMBER_RIM
                i % 5 == 0 -> StippleTone.ACCENT
                y < 0.44f -> StippleTone.HIGHLIGHT
                else -> StippleTone.PRIMARY
            }
            val rDot = 0.0065f + rng.nextFloat() * 0.0065f
            val alpha = 0.62f + rng.nextFloat() * 0.34f
            out += StippleDot(xRight, y, rDot, tone, alpha)
            out += StippleDot(xLeft, y, rDot, tone, alpha)
        }
    }

    private fun radiusProfile(
        archetype: StippleBossArchetype,
        angle: Float,
        rng: Random
    ): Float {
        val base = when (archetype) {
            StippleBossArchetype.CROWN -> 0.27f + 0.09f * cos(angle * 3f).coerceAtLeast(0f) + 0.05f * sin(angle)
            StippleBossArchetype.HORN -> 0.24f + 0.14f * ((1f - sin(angle)) * 0.5f) * cos(angle * 2f).let { kotlin.math.abs(it) }
            StippleBossArchetype.SHIELD -> 0.29f - 0.08f * ((sin(angle) + 1f) * 0.5f) * ((sin(angle) + 1f) * 0.5f)
            StippleBossArchetype.WING -> 0.21f + 0.18f * cos(angle) * cos(angle)
            StippleBossArchetype.SPIRAL -> 0.25f + 0.08f * sin(angle * 4f)
            StippleBossArchetype.MONOLITH -> 0.24f + 0.06f * kotlin.math.abs(sin(angle))
        }
        return (base + (rng.nextFloat() - 0.5f) * 0.025f).coerceIn(0.08f, 0.42f)
    }

    private fun appendInteriorStipple(
        out: MutableList<StippleDot>,
        archetype: StippleBossArchetype,
        count: Int,
        rng: Random
    ) {
        val pairs = count / 2
        for (i in 0 until pairs) {
            if (out.size + 2 > MAX_PORTRAIT_DOTS) break
            val theta = rng.nextFloat() * PI.toFloat() - (PI.toFloat() / 2f)
            val radialBias = rng.nextFloat()
            val radial = 0.03f + radialBias * radialBias * (radiusProfile(archetype, theta, rng) * 0.92f)
            val dx = cos(theta) * radial
            val dy = sin(theta) * radial * 1.05f
            val y = (0.52f + dy).clampNorm()
            val xR = (0.50f + dx).clampNorm()
            val xL = (0.50f - dx).clampNorm()

            val tone = when {
                radial < 0.09f && rng.nextFloat() < 0.45f -> StippleTone.ACCENT
                y < 0.42f && rng.nextFloat() < 0.40f -> StippleTone.HIGHLIGHT
                radial > 0.24f -> StippleTone.SHADOW
                rng.nextFloat() < 0.12f -> StippleTone.EMBER_RIM
                else -> StippleTone.PRIMARY
            }
            val dotR = 0.0040f + rng.nextFloat() * 0.0060f
            val alpha = when (tone) {
                StippleTone.SHADOW -> 0.30f + rng.nextFloat() * 0.30f
                StippleTone.ACCENT -> 0.65f + rng.nextFloat() * 0.30f
                StippleTone.HIGHLIGHT -> 0.58f + rng.nextFloat() * 0.32f
                StippleTone.EMBER_RIM -> 0.72f + rng.nextFloat() * 0.24f
                StippleTone.PRIMARY -> 0.45f + rng.nextFloat() * 0.38f
            }
            out += StippleDot(xR, y, dotR, tone, alpha)
            out += StippleDot(xL, y, dotR, tone, alpha)
        }
        // Optional central anchor dot if room remains
        if (out.size < MAX_PORTRAIT_DOTS) {
            out += StippleDot(
                x = 0.50f,
                y = 0.46f,
                radiusNorm = 0.011f,
                tone = StippleTone.ACCENT,
                alpha = 0.92f
            )
        }
    }

    private fun Float.clampNorm(): Float = coerceIn(0.04f, 0.96f)
}
