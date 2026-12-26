package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.shop.RelicEquipResult
import com.habitat.companion.v3.core.domain.rpg.shop.RelicForgeResult
import com.habitat.companion.v3.core.domain.rpg.shop.ShopPurchaseResult
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin Wave 12E motion specs for Shop, Forge & Relics (`TOWN_SUNLIGHT`).
 *
 * Guarantees:
 * - ZERO `android.*` imports, ZERO `Math.random()`, ZERO `Random.Default`, ZERO wall-clock calls.
 * - Cross-runtime deterministic FNV-1a 64-bit seeding for forge sparks.
 * - Strictly capped spark budget (`MAX_FORGE_SPARKS = 28`) so `onDraw` allocates nothing.
 * - Every duration cleanly collapses to `0L` under reduced motion.
 */
enum class ForgeBeatKind {
    IDLE,
    FORGED_NEW,
    UPGRADED,
    SALVAGED_MAX_TIER,
    NO_CHANGE
}

enum class ShopReceiptKind {
    IDLE,
    PURCHASED,
    EQUIPPED,
    UNEQUIPPED,
    REJECTED
}

enum class ForgeSparkColorRole {
    ACCENT,
    EMBER,
    ARCANE,
    SHIELD
}

data class ForgeSparkBlueprint(
    val id: Int,
    val dirX: Float,
    val dirY: Float,
    val distanceFraction: Float,
    val radiusDp: Float,
    val alphaPeak: Float,
    val delayFraction: Float,
    val durationFraction: Float,
    val colorRole: ForgeSparkColorRole
)

data class ForgeSparkSample(
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val alpha: Float,
    val radiusScale: Float
)

data class ForgeBeatTimeline(
    val sequenceId: Int,
    val kind: ForgeBeatKind,
    val relicId: String,
    val title: String,
    val detail: String,
    val deltaLabel: String?,
    val durationMs: Long,
    val anvilStrikeFraction: Float,
    val hitImpactTriggerKey: Int,
    val sparks: List<ForgeSparkBlueprint>,
    val announcementText: String
)

data class ShopReceiptBeat(
    val sequenceId: Int,
    val kind: ShopReceiptKind,
    val itemId: String,
    val title: String,
    val detail: String,
    val goldDeltaLabel: String?,
    val durationMs: Long,
    val announcementText: String
)

object ShopForgeMotionSpec {

    const val MAX_FORGE_SPARKS: Int = 28
    const val BASE_PURCHASE_BEAT_MS: Long = 520L
    const val BASE_EQUIP_BEAT_MS: Long = 380L
    const val BASE_FORGE_NEW_BEAT_MS: Long = 760L
    const val BASE_FORGE_UPGRADE_BEAT_MS: Long = 840L
    const val BASE_FORGE_SALVAGE_BEAT_MS: Long = 640L
    const val BASE_NO_CHANGE_BEAT_MS: Long = 420L

    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
    private const val FNV_PRIME: Long = 1099511628211L // 0x100000001b3

    /**
     * Cross-runtime stable FNV-1a 64-bit seed (never uses JVM `String.hashCode()`).
     */
    fun fnv1a64(input: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (i in input.indices) {
            hash = hash xor input[i].code.toLong()
            hash *= FNV_PRIME
        }
        return hash
    }

    fun effectiveDurationMs(baseMs: Long, reducedMotion: Boolean): Long =
        if (reducedMotion) 0L else baseMs.coerceAtLeast(0L)

    /**
     * Smooth monotonic cubic-out progress in `[0f, 1f]`. Instant `1f` under reduced motion.
     */
    fun easeOutCubic(progress: Float, reducedMotion: Boolean = false): Float {
        if (reducedMotion) return 1f
        val t = progress.coerceIn(0f, 1f)
        return 1f - (1f - t).pow(3)
    }

    /**
     * Subtle pop scale for purchase/equip receipt pills (`1f` under reduced motion, no excessive bounce).
     */
    fun receiptPopScale(progress: Float, reducedMotion: Boolean): Float {
        if (reducedMotion) return 1f
        val t = progress.coerceIn(0f, 1f)
        val eased = easeOutCubic(t, reducedMotion = false)
        return 0.92f + 0.08f * eased
    }

    /**
     * Anvil hammer vertical travel fraction: `0f` resting high, `1f` flush strike at [strikeFraction].
     */
    fun anvilHammerDropFraction(
        progress: Float,
        strikeFraction: Float = 0.28f,
        reducedMotion: Boolean = false
    ): Float {
        if (reducedMotion) return 1f
        val t = progress.coerceIn(0f, 1f)
        val strike = strikeFraction.coerceIn(0.1f, 0.6f)
        return when {
            t <= strike -> {
                val u = t / strike
                u * u // crisp gravity-like drop into the anvil
            }
            else -> {
                val u = ((t - strike) / (1f - strike)).coerceIn(0f, 1f)
                1f - easeOutCubic(u, reducedMotion = false) * 0.45f
            }
        }
    }

    /**
     * Generates deterministic radial forge sparks strictly capped at [MAX_FORGE_SPARKS].
     * Pure Kotlin & zero allocations during frame rendering when cached once per outcome.
     */
    fun generateSparkBlueprints(
        relicId: String,
        kind: ForgeBeatKind,
        sequenceId: Int,
        requestedCount: Int = sparkCountFor(kind)
    ): List<ForgeSparkBlueprint> {
        val capped = requestedCount.coerceIn(0, MAX_FORGE_SPARKS)
        if (capped == 0 || kind == ForgeBeatKind.IDLE || kind == ForgeBeatKind.NO_CHANGE) {
            return emptyList()
        }
        val seed = fnv1a64("habitat_forge_v1|$relicId|${kind.name}|$sequenceId")
        val rng = Random(seed)
        val roles = colorRolesFor(kind)
        return List(capped) { index ->
            val baseAngle = (index.toDouble() / capped.toDouble()) * (2.0 * PI)
            // Bias slightly upward while keeping a balanced radial burst
            val jitter = (rng.nextDouble() - 0.5) * 0.34
            val angle = baseAngle + jitter - (PI * 0.15)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat() - 0.18f
            val dist = (0.34f + rng.nextFloat() * 0.54f).coerceIn(0.25f, 0.96f)
            val radiusDp = (2.0f + rng.nextFloat() * 2.8f)
            val alphaPeak = (0.68f + rng.nextFloat() * 0.28f).coerceIn(0.4f, 0.96f)
            val delay = (rng.nextFloat() * 0.14f).coerceIn(0f, 0.18f)
            val dur = (0.56f + rng.nextFloat() * 0.26f).coerceIn(0.4f, 0.85f)
            ForgeSparkBlueprint(
                id = index,
                dirX = dx,
                dirY = dy,
                distanceFraction = dist,
                radiusDp = radiusDp,
                alphaPeak = alphaPeak,
                delayFraction = delay,
                durationFraction = dur,
                colorRole = roles[index % roles.size]
            )
        }
    }

    /**
     * Evaluates a precomputed spark blueprint at normalized beat [progress] (`0f..1f`).
     * Zero allocations; returns `alpha = 0f` when reduced motion is enabled or outside active window.
     */
    fun evaluateSparkAt(
        spark: ForgeSparkBlueprint,
        progress: Float,
        reducedMotion: Boolean = false
    ): ForgeSparkSample {
        if (reducedMotion) {
            return ForgeSparkSample(0f, 0f, alpha = 0f, radiusScale = 0f)
        }
        val t = progress.coerceIn(0f, 1f)
        val local = (t - spark.delayFraction) / spark.durationFraction.coerceAtLeast(0.05f)
        if (local <= 0f || local >= 1f) {
            return ForgeSparkSample(0f, 0f, alpha = 0f, radiusScale = 0f)
        }
        val eased = easeOutCubic(local, reducedMotion = false)
        val travel = spark.distanceFraction * eased
        // Gentle downward gravity drift after burst
        val gravity = 0.14f * local * local
        val alpha = spark.alphaPeak * (1f - local * local)
        val scale = (1f - 0.48f * eased).coerceAtLeast(0.35f)
        return ForgeSparkSample(
            offsetXFraction = spark.dirX * travel,
            offsetYFraction = spark.dirY * travel + gravity,
            alpha = alpha.coerceIn(0f, 1f),
            radiusScale = scale
        )
    }

    fun sparkCountFor(kind: ForgeBeatKind): Int = when (kind) {
        ForgeBeatKind.IDLE, ForgeBeatKind.NO_CHANGE -> 0
        ForgeBeatKind.SALVAGED_MAX_TIER -> 14
        ForgeBeatKind.FORGED_NEW -> 22
        ForgeBeatKind.UPGRADED -> MAX_FORGE_SPARKS
    }

    private fun colorRolesFor(kind: ForgeBeatKind): List<ForgeSparkColorRole> = when (kind) {
        ForgeBeatKind.FORGED_NEW -> listOf(
            ForgeSparkColorRole.ACCENT,
            ForgeSparkColorRole.EMBER,
            ForgeSparkColorRole.ARCANE
        )
        ForgeBeatKind.UPGRADED -> listOf(
            ForgeSparkColorRole.EMBER,
            ForgeSparkColorRole.ACCENT,
            ForgeSparkColorRole.ARCANE,
            ForgeSparkColorRole.EMBER
        )
        ForgeBeatKind.SALVAGED_MAX_TIER -> listOf(
            ForgeSparkColorRole.SHIELD,
            ForgeSparkColorRole.ACCENT
        )
        ForgeBeatKind.IDLE, ForgeBeatKind.NO_CHANGE -> listOf(ForgeSparkColorRole.SHIELD)
    }

    fun mapForgeResultToBeat(
        result: RelicForgeResult,
        relicNameResolver: (String) -> String,
        sequenceId: Int,
        reducedMotion: Boolean
    ): ForgeBeatTimeline {
        return when (result) {
            is RelicForgeResult.ForgedNew -> {
                val name = relicNameResolver(result.relicId)
                val kind = ForgeBeatKind.FORGED_NEW
                ForgeBeatTimeline(
                    sequenceId = sequenceId,
                    kind = kind,
                    relicId = result.relicId,
                    title = "Forged $name",
                    detail = "Tier ${result.newTier} • Balance ${result.newShardBalance} shards",
                    deltaLabel = "-${result.shardCost} Shards",
                    durationMs = effectiveDurationMs(BASE_FORGE_NEW_BEAT_MS, reducedMotion),
                    anvilStrikeFraction = 0.28f,
                    hitImpactTriggerKey = if (reducedMotion) 0 else sequenceId,
                    sparks = if (reducedMotion) emptyList() else generateSparkBlueprints(result.relicId, kind, sequenceId),
                    announcementText = "Forged $name at Tier ${result.newTier}. Spent ${result.shardCost} shards. Remaining ${result.newShardBalance} shards."
                )
            }
            is RelicForgeResult.Upgraded -> {
                val name = relicNameResolver(result.relicId)
                val kind = ForgeBeatKind.UPGRADED
                ForgeBeatTimeline(
                    sequenceId = sequenceId,
                    kind = kind,
                    relicId = result.relicId,
                    title = "Upgraded $name",
                    detail = "Tier ${result.previousTier} -> ${result.newTier} • Balance ${result.newShardBalance} shards",
                    deltaLabel = "-${result.shardCost} Shards",
                    durationMs = effectiveDurationMs(BASE_FORGE_UPGRADE_BEAT_MS, reducedMotion),
                    anvilStrikeFraction = 0.26f,
                    hitImpactTriggerKey = if (reducedMotion) 0 else sequenceId,
                    sparks = if (reducedMotion) emptyList() else generateSparkBlueprints(result.relicId, kind, sequenceId),
                    announcementText = "Upgraded $name from Tier ${result.previousTier} to Tier ${result.newTier}. Remaining ${result.newShardBalance} shards."
                )
            }
            is RelicForgeResult.SalvagedMaxTier -> {
                val name = relicNameResolver(result.relicId)
                val kind = ForgeBeatKind.SALVAGED_MAX_TIER
                ForgeBeatTimeline(
                    sequenceId = sequenceId,
                    kind = kind,
                    relicId = result.relicId,
                    title = "Salvaged $name (Max Tier)",
                    detail = "Refunded +${result.shardsRefunded} shards • Balance ${result.newShardBalance} shards",
                    deltaLabel = "+${result.shardsRefunded} Shards",
                    durationMs = effectiveDurationMs(BASE_FORGE_SALVAGE_BEAT_MS, reducedMotion),
                    anvilStrikeFraction = 0.30f,
                    hitImpactTriggerKey = 0,
                    sparks = if (reducedMotion) emptyList() else generateSparkBlueprints(result.relicId, kind, sequenceId),
                    announcementText = "$name is already max tier. Salvaged for ${result.shardsRefunded} shard refund. Balance ${result.newShardBalance} shards."
                )
            }
            is RelicForgeResult.AlreadyMaxTier -> {
                val name = relicNameResolver(result.relicId)
                ForgeBeatTimeline(
                    sequenceId = sequenceId,
                    kind = ForgeBeatKind.NO_CHANGE,
                    relicId = result.relicId,
                    title = "Already Max Tier",
                    detail = "$name cannot be upgraded further.",
                    deltaLabel = null,
                    durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
                    anvilStrikeFraction = 1f,
                    hitImpactTriggerKey = 0,
                    sparks = emptyList(),
                    announcementText = "$name is already at max tier. No shards spent."
                )
            }
            is RelicForgeResult.InsufficientShards -> ForgeBeatTimeline(
                sequenceId = sequenceId,
                kind = ForgeBeatKind.NO_CHANGE,
                relicId = "",
                title = "Not Enough Shards",
                detail = "Need ${result.required} shards (have ${result.available}).",
                deltaLabel = null,
                durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
                anvilStrikeFraction = 1f,
                hitImpactTriggerKey = 0,
                sparks = emptyList(),
                announcementText = "Forge unchanged. Need ${result.required} shards, have ${result.available}."
            )
            RelicForgeResult.RelicNotFound, RelicForgeResult.Disabled -> ForgeBeatTimeline(
                sequenceId = sequenceId,
                kind = ForgeBeatKind.NO_CHANGE,
                relicId = "",
                title = "Forge Unavailable",
                detail = "No shards were spent.",
                deltaLabel = null,
                durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
                anvilStrikeFraction = 1f,
                hitImpactTriggerKey = 0,
                sparks = emptyList(),
                announcementText = "Forge unavailable. No shards were spent."
            )
        }
    }

    fun mapPurchaseResultToReceipt(
        result: ShopPurchaseResult,
        itemName: String,
        sequenceId: Int,
        reducedMotion: Boolean
    ): ShopReceiptBeat = when (result) {
        is ShopPurchaseResult.Purchased -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.PURCHASED,
            itemId = result.itemId,
            title = "Purchased $itemName",
            detail = if (result.isShardBundleCredited) "Shards credited to Forge" else "Now owned: ${result.newQuantity}",
            goldDeltaLabel = "-${result.goldSpent} Gold",
            durationMs = effectiveDurationMs(BASE_PURCHASE_BEAT_MS, reducedMotion),
            announcementText = "Purchased $itemName for ${result.goldSpent} gold."
        )
        is ShopPurchaseResult.InsufficientGold -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.REJECTED,
            itemId = "",
            title = "Insufficient Gold",
            detail = "Need ${result.required}g (have ${result.available}g).",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
            announcementText = "Purchase declined. Need ${result.required} gold, have ${result.available}."
        )
        is ShopPurchaseResult.InventoryFull -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.REJECTED,
            itemId = "",
            title = "Inventory Full",
            detail = "Max stack (${result.maxOwned}) already held.",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
            announcementText = "Purchase declined. Maximum inventory stack of ${result.maxOwned} reached."
        )
        ShopPurchaseResult.ItemNotFound, ShopPurchaseResult.Disabled -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.REJECTED,
            itemId = "",
            title = "Purchase Unavailable",
            detail = "No gold was spent.",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
            announcementText = "Purchase unavailable. No gold was spent."
        )
    }

    fun mapEquipResultToReceipt(
        result: RelicEquipResult,
        relicName: String,
        sequenceId: Int,
        reducedMotion: Boolean
    ): ShopReceiptBeat = when (result) {
        is RelicEquipResult.Equipped -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.EQUIPPED,
            itemId = result.relicId,
            title = "Equipped $relicName",
            detail = "${result.equippedIds.size} relic slot(s) active",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_EQUIP_BEAT_MS, reducedMotion),
            announcementText = "Equipped $relicName."
        )
        is RelicEquipResult.Unequipped -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.UNEQUIPPED,
            itemId = result.relicId,
            title = "Stored $relicName",
            detail = "${result.equippedIds.size} relic slot(s) active",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_EQUIP_BEAT_MS, reducedMotion),
            announcementText = "Unequipped $relicName."
        )
        is RelicEquipResult.SlotsFull -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.REJECTED,
            itemId = "",
            title = "All Relic Slots Full",
            detail = "Unequip one of your ${result.maxSlots} active relics first.",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
            announcementText = "All ${result.maxSlots} relic slots are full."
        )
        is RelicEquipResult.NotOwned, RelicEquipResult.Disabled -> ShopReceiptBeat(
            sequenceId = sequenceId,
            kind = ShopReceiptKind.REJECTED,
            itemId = "",
            title = "Relic Unavailable",
            detail = "No changes applied.",
            goldDeltaLabel = null,
            durationMs = effectiveDurationMs(BASE_NO_CHANGE_BEAT_MS, reducedMotion),
            announcementText = "Relic equip unchanged."
        )
    }
}
