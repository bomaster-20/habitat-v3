package com.habitat.companion.v3.core.domain.rpg.shop

import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import com.habitat.companion.v3.core.domain.rpg.skills.RpgSkillModifierSnapshot
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure deterministic Wave 10F economy engine covering:
 * - monotonic combat shard watermark sync (zero double-claim, zero lost shards on reset)
 * - seeded chest loot rolls
 * - directed relic forge / upgrade & mystery-forge auto-upgrade / 50% salvage
 * - safe consumable effect checks (never waste potion at full HP/Mana)
 * - equipped-only relic modifiers & anti-compound combined `SkillTree + Relics` stacking
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json, ZERO unseeded Random.
 */
object ShopAndRelicEngine {

    /**
     * Syncs Wave 10D's `pendingRelicShardsBanked` counter into Wave 10F's spendable balance
     * via a monotonic watermark without modifying `RpgCombatCoordinator`.
     */
    fun syncCombatShardWatermark(
        currentCombatBank: Int,
        lastSeenWatermark: Int,
        currentShardBalance: Int
    ): Pair<Int, Int> {
        val bank = currentCombatBank.coerceAtLeast(0)
        val watermark = lastSeenWatermark.coerceAtLeast(0)
        val balance = currentShardBalance.coerceAtLeast(0)
        return when {
            bank > watermark -> (balance + (bank - watermark)) to bank
            bank < watermark -> balance to bank // Combat reset: keep earned shards intact!
            else -> balance to watermark
        }
    }

    fun rollChestLoot(
        trigger: PendingNodeTrigger,
        graphId: String,
        prestigeCycle: Int = trigger.prestigeCycle,
        items: List<ShopItemDef> = DefaultShopAndRelicCatalog.shopItems
    ): ChestLootRoll? {
        if (trigger.nodeType != DungeonNodeType.TREASURE_CHEST) return null
        val rng = Random(trigger.rewardSeed + 104_729L)
        val actScale = 1.0 + (trigger.actIndex.coerceIn(1, 4) - 1) * 0.15 + prestigeCycle.coerceIn(0, 10) * 0.10
        val xpBonus = (rng.nextInt(25, 56) * actScale).roundToInt()
        val goldBonus = (rng.nextInt(20, 46) * actScale).roundToInt()
        val shardsBonus = rng.nextInt(2, 6)
        val eligibleConsumables = items.filter { it.kind != ShopItemKind.RELIC_SHARD_BUNDLE }
        val bonusItem = if (eligibleConsumables.isNotEmpty() && rng.nextDouble() < 0.35) {
            eligibleConsumables[rng.nextInt(eligibleConsumables.size)].itemId
        } else {
            null
        }
        return ChestLootRoll(
            nodeId = trigger.nodeId,
            graphId = graphId,
            xpBonus = xpBonus,
            goldBonus = goldBonus,
            relicShardsBonus = shardsBonus,
            bonusItemId = bonusItem,
            referenceId = "chest:$graphId:${trigger.nodeId}"
        )
    }

    fun upgradeCostForTier(
        relicDef: RelicDef,
        currentTier: Int,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): Int {
        val cfg = config.sanitized()
        val base = relicDef.baseShardCost.coerceAtLeast(1)
        return when (currentTier) {
            0 -> base
            1 -> ceil(base * cfg.upgradeCostMultiplierPerTier).toInt().coerceAtLeast(base)
            else -> (base * currentTier).coerceAtLeast(base)
        }
    }

    fun salvageRefundFor(
        relicDef: RelicDef,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): Int {
        val cfg = config.sanitized()
        return floor(relicDef.baseShardCost * cfg.salvageRefundRatio).toInt().coerceAtLeast(1)
    }

    /**
     * Directed forge: creates Tier 1 or upgrades Tier 1→2→3.
     * Already-maxed relics return [RelicForgeResult.AlreadyMaxTier] (no wasted shards).
     */
    fun planDirectedForge(
        relicId: String,
        ownedRelics: Map<String, OwnedRelic>,
        shardBalance: Int,
        nowEpochMs: Long,
        relics: List<RelicDef> = DefaultShopAndRelicCatalog.relics,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): Pair<RelicForgeResult, OwnedRelic?> {
        val cfg = config.sanitized()
        val def = relics.firstOrNull { it.relicId == relicId }
            ?: return RelicForgeResult.RelicNotFound to null
        val maxTier = minOf(def.maxTier, cfg.maxUpgradeTier)
        val existing = ownedRelics[relicId]
        val currentTier = existing?.tier ?: 0
        if (currentTier >= maxTier) {
            return RelicForgeResult.AlreadyMaxTier(relicId) to existing
        }
        val cost = upgradeCostForTier(def, currentTier, cfg)
        if (shardBalance < cost) {
            return RelicForgeResult.InsufficientShards(shardBalance.coerceAtLeast(0), cost) to existing
        }
        val nextTier = currentTier + 1
        val newBalance = shardBalance - cost
        return if (existing == null) {
            val created = OwnedRelic(
                relicId = relicId,
                tier = 1,
                acquiredAtEpochMs = nowEpochMs,
                lastUpgradedAtEpochMs = nowEpochMs
            )
            RelicForgeResult.ForgedNew(relicId, cost, 1, newBalance) to created
        } else {
            val upgraded = existing.copy(tier = nextTier, lastUpgradedAtEpochMs = nowEpochMs)
            RelicForgeResult.Upgraded(relicId, cost, currentTier, nextTier, newBalance) to upgraded
        }
    }

    /**
     * Mystery forge: charges flat `mysteryForgeShardCost`, picks deterministically via [seed]:
     * creates Tier 1, auto-upgrades Tier 1/2, or auto-salvages maxed Tier 3 for 50% of `baseShardCost`.
     */
    fun planMysteryForge(
        seed: Long,
        ownedRelics: Map<String, OwnedRelic>,
        shardBalance: Int,
        nowEpochMs: Long,
        relics: List<RelicDef> = DefaultShopAndRelicCatalog.relics,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): Pair<RelicForgeResult, OwnedRelic?> {
        if (relics.isEmpty()) return RelicForgeResult.RelicNotFound to null
        val cfg = config.sanitized()
        val cost = cfg.mysteryForgeShardCost
        if (shardBalance < cost) {
            return RelicForgeResult.InsufficientShards(shardBalance.coerceAtLeast(0), cost) to null
        }
        val def = relics[Random(seed).nextInt(relics.size)]
        val maxTier = minOf(def.maxTier, cfg.maxUpgradeTier)
        val existing = ownedRelics[def.relicId]
        val balanceAfterCost = shardBalance - cost
        return when {
            existing == null -> {
                val created = OwnedRelic(def.relicId, 1, nowEpochMs, nowEpochMs)
                RelicForgeResult.ForgedNew(def.relicId, cost, 1, balanceAfterCost) to created
            }
            existing.tier < maxTier -> {
                val nextTier = existing.tier + 1
                val upgraded = existing.copy(tier = nextTier, lastUpgradedAtEpochMs = nowEpochMs)
                RelicForgeResult.Upgraded(def.relicId, cost, existing.tier, nextTier, balanceAfterCost) to upgraded
            }
            else -> {
                val refund = salvageRefundFor(def, cfg)
                RelicForgeResult.SalvagedMaxTier(def.relicId, cost, refund, balanceAfterCost + refund) to existing
            }
        }
    }

    fun computeConsumableEffect(
        item: ShopItemDef,
        heroCurrentHp: Int,
        heroMaxHp: Int,
        heroCurrentMana: Int,
        heroMaxMana: Int,
        scoutAlreadyActive: Boolean,
        currentTonicCharges: Int,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): Result<ConsumableEffectOutcome> {
        val cfg = config.sanitized()
        return when (item.kind) {
            ShopItemKind.CONSUMABLE_HEAL -> {
                val missing = (heroMaxHp - heroCurrentHp).coerceAtLeast(0)
                if (missing <= 0) Result.failure(IllegalStateException("HP is already full."))
                else Result.success(
                    ConsumableEffectOutcome(
                        hpToRestore = (heroMaxHp * (item.effectValue / 100.0)).roundToInt().coerceIn(1, missing)
                    )
                )
            }
            ShopItemKind.CONSUMABLE_MANA -> {
                val missing = (heroMaxMana - heroCurrentMana).coerceAtLeast(0)
                if (missing <= 0) Result.failure(IllegalStateException("Mana is already full."))
                else Result.success(
                    ConsumableEffectOutcome(
                        manaToRestore = (heroMaxMana * (item.effectValue / 100.0)).roundToInt().coerceIn(1, missing)
                    )
                )
            }
            ShopItemKind.CONSUMABLE_FULL_RESTORE -> {
                val missHp = (heroMaxHp - heroCurrentHp).coerceAtLeast(0)
                val missMana = (heroMaxMana - heroCurrentMana).coerceAtLeast(0)
                if (missHp <= 0 && missMana <= 0) Result.failure(IllegalStateException("HP and Mana are already full."))
                else Result.success(
                    ConsumableEffectOutcome(
                        hpToRestore = if (missHp > 0) (heroMaxHp * (item.effectValue / 100.0)).roundToInt().coerceIn(1, missHp) else 0,
                        manaToRestore = if (missMana > 0) (heroMaxMana * (item.effectValue / 100.0)).roundToInt().coerceIn(1, missMana) else 0
                    )
                )
            }
            ShopItemKind.UTILITY_SCOUT_CHARGE -> {
                if (scoutAlreadyActive) Result.failure(IllegalStateException("Scout charge is already active for this floor."))
                else Result.success(ConsumableEffectOutcome(activatesScout = true))
            }
            ShopItemKind.UTILITY_COMBAT_TONIC -> {
                if (currentTonicCharges >= cfg.activeCombatTonicChargesCap) {
                    Result.failure(IllegalStateException("Combat tonic charges already capped (${cfg.activeCombatTonicChargesCap})."))
                } else {
                    Result.success(ConsumableEffectOutcome(addsCombatTonicCharge = true))
                }
            }
            ShopItemKind.RELIC_SHARD_BUNDLE -> Result.failure(UnsupportedOperationException("Shard pouch converts immediately on purchase."))
        }
    }

    /**
     * Sums modifiers strictly from **equipped** Relics only (unequipped owned Relics contribute 0).
     */
    fun composeRelicModifiers(
        ownedRelics: Map<String, OwnedRelic>,
        equippedRelicIds: Set<String>,
        relics: List<RelicDef> = DefaultShopAndRelicCatalog.relics,
        config: ShopAndRelicConfig = ShopAndRelicConfig()
    ): RpgRelicModifierSnapshot {
        val cfg = config.sanitized()
        var xp = 0.0
        var gold = 0.0
        var pen = 0.0
        var boss = 0.0
        var atk = 0.0
        var def = 0.0
        var critC = 0.0
        var critM = 0.0
        var flee = 0.0
        var shrine = 0
        var trap = 0
        var fee = 0.0
        var scout = false

        val relicMap = relics.associateBy { it.relicId }
        equippedRelicIds
            .take(cfg.maxEquippedRelics)
            .forEach { id ->
                val owned = ownedRelics[id] ?: return@forEach
                val defn = relicMap[id] ?: return@forEach
                val tier = owned.tier.coerceIn(1, minOf(defn.maxTier, cfg.maxUpgradeTier))
                val e = defn.perTierEffect
                xp += e.xpMultiplierDelta * tier
                gold += e.goldMultiplierDelta * tier
                pen += e.penaltyMultiplierDelta * tier
                boss += e.bossDamageMultiplierDelta * tier
                atk += e.attackMultiplierDelta * tier
                def += e.defenseMultiplierDelta * tier
                critC += e.critChanceDelta * tier
                critM += e.critMultiplierDelta * tier
                flee += e.fleeSuccessChanceDelta * tier
                shrine += e.shrineHealPercentBonus * tier
                trap += e.trapDamagePercentReduction * tier
                fee += e.permadeathGoldFeeRatioDelta * tier
                scout = scout || e.revealFullMapForScout
            }

        return RpgRelicModifierSnapshot(
            xpMultiplierBonus = xp.coerceIn(0.0, (cfg.maxXpMultiplier - 1.0).coerceAtLeast(0.0)),
            goldMultiplierBonus = gold.coerceIn(0.0, (cfg.maxGoldMultiplier - 1.0).coerceAtLeast(0.0)),
            penaltyMultiplierDelta = pen.coerceIn(cfg.minPenaltyMultiplier - 1.0, 0.0),
            bossDamageMultiplierBonus = boss.coerceIn(0.0, (cfg.maxBossDamageMultiplier - 1.0).coerceAtLeast(0.0)),
            attackMultiplierBonus = atk.coerceIn(0.0, (cfg.maxAttackMultiplier - 1.0).coerceAtLeast(0.0)),
            defenseMultiplierBonus = def.coerceIn(0.0, (cfg.maxDefenseMultiplier - 1.0).coerceAtLeast(0.0)),
            critChanceBonus = critC.coerceIn(0.0, cfg.maxCritChance),
            critMultiplierBonus = critM.coerceIn(0.0, (cfg.maxCritMultiplier - 1.0).coerceAtLeast(0.0)),
            fleeSuccessChanceBonus = flee.coerceIn(0.0, cfg.maxFleeSuccessChance),
            shrineHealPercentBonus = shrine.coerceIn(0, cfg.maxShrineHealPercent),
            trapDamagePercentReduction = trap.coerceIn(0, 50),
            permadeathGoldFeeRatioDelta = fee.coerceIn(cfg.minPermadeathGoldFeeRatio - 1.0, 0.0),
            revealFullMapForScout = scout
        )
    }

    /**
     * Pure anti-compound combination of Wave 10E Skill Tree + Wave 10F equipped Relics
     * + optional active Scout Charge under hard combined safety ceilings.
     */
    fun composeCombinedModifiers(
        skillModifiers: RpgSkillModifierSnapshot,
        relicModifiers: RpgRelicModifierSnapshot,
        config: ShopAndRelicConfig = ShopAndRelicConfig(),
        scoutChargeActive: Boolean = false
    ): RpgCombinedModifierSnapshot {
        val cfg = config.sanitized()
        return RpgCombinedModifierSnapshot(
            xpMultiplierBonus = (skillModifiers.xpMultiplierBonus + relicModifiers.xpMultiplierBonus)
                .coerceIn(0.0, (cfg.maxXpMultiplier - 1.0).coerceAtLeast(0.0)),
            goldMultiplierBonus = (skillModifiers.goldMultiplierBonus + relicModifiers.goldMultiplierBonus)
                .coerceIn(0.0, (cfg.maxGoldMultiplier - 1.0).coerceAtLeast(0.0)),
            penaltyMultiplierDelta = (skillModifiers.penaltyMultiplierDelta + relicModifiers.penaltyMultiplierDelta)
                .coerceIn(cfg.minPenaltyMultiplier - 1.0, 0.0),
            bossDamageMultiplierBonus = (skillModifiers.bossDamageMultiplierBonus + relicModifiers.bossDamageMultiplierBonus)
                .coerceIn(0.0, (cfg.maxBossDamageMultiplier - 1.0).coerceAtLeast(0.0)),
            attackMultiplierBonus = (skillModifiers.attackMultiplierBonus + relicModifiers.attackMultiplierBonus)
                .coerceIn(0.0, (cfg.maxAttackMultiplier - 1.0).coerceAtLeast(0.0)),
            defenseMultiplierBonus = (skillModifiers.defenseMultiplierBonus + relicModifiers.defenseMultiplierBonus)
                .coerceIn(0.0, (cfg.maxDefenseMultiplier - 1.0).coerceAtLeast(0.0)),
            critChanceBonus = (skillModifiers.critChanceBonus + relicModifiers.critChanceBonus)
                .coerceIn(0.0, cfg.maxCritChance),
            critMultiplierBonus = (skillModifiers.critMultiplierBonus + relicModifiers.critMultiplierBonus)
                .coerceIn(0.0, (cfg.maxCritMultiplier - 1.0).coerceAtLeast(0.0)),
            fleeSuccessChanceBonus = (skillModifiers.fleeSuccessChanceBonus + relicModifiers.fleeSuccessChanceBonus)
                .coerceIn(0.0, cfg.maxFleeSuccessChance),
            shrineHealPercentBonus = (skillModifiers.shrineHealPercentBonus + relicModifiers.shrineHealPercentBonus)
                .coerceIn(0, cfg.maxShrineHealPercent),
            trapDamagePercentReduction = (skillModifiers.trapDamagePercentReduction + relicModifiers.trapDamagePercentReduction)
                .coerceIn(0, 50),
            permadeathGoldFeeRatioDelta = (skillModifiers.permadeathGoldFeeRatioDelta + relicModifiers.permadeathGoldFeeRatioDelta)
                .coerceIn(cfg.minPermadeathGoldFeeRatio - 1.0, 0.0),
            revealFullMapForScout = skillModifiers.revealFullMapForScout || relicModifiers.revealFullMapForScout || scoutChargeActive,
            ankiMasteryTag = skillModifiers.ankiMasteryTag,
            studyProofMasteryTag = skillModifiers.studyProofMasteryTag,
            financeDividendTag = skillModifiers.financeDividendTag,
            maxXpMultiplier = cfg.maxXpMultiplier,
            maxGoldMultiplier = cfg.maxGoldMultiplier,
            minPenaltyMultiplier = cfg.minPenaltyMultiplier,
            maxBossDamageMultiplier = cfg.maxBossDamageMultiplier,
            maxAttackMultiplier = cfg.maxAttackMultiplier,
            maxDefenseMultiplier = cfg.maxDefenseMultiplier,
            maxCritChance = cfg.maxCritChance,
            maxCritMultiplier = cfg.maxCritMultiplier,
            maxFleeSuccessChance = cfg.maxFleeSuccessChance,
            maxShrineHealPercent = cfg.maxShrineHealPercent,
            minTrapDamagePercent = cfg.minTrapDamagePercent,
            minPermadeathGoldFeeRatio = cfg.minPermadeathGoldFeeRatio
        )
    }
}
