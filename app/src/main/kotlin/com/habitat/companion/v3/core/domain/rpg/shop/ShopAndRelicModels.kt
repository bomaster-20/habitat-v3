package com.habitat.companion.v3.core.domain.rpg.shop

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin Wave 10F shop, consumable, chest, relic shard, forging, and
 * combined anti-compound modifier models.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
@Serializable
enum class ShopItemKind {
    CONSUMABLE_HEAL,
    CONSUMABLE_MANA,
    CONSUMABLE_FULL_RESTORE,
    UTILITY_SCOUT_CHARGE,
    UTILITY_COMBAT_TONIC,
    RELIC_SHARD_BUNDLE
}

@Serializable
data class ShopItemDef(
    val itemId: String,
    val name: String,
    val description: String,
    val kind: ShopItemKind,
    val goldCost: Int,
    val effectValue: Int,
    val maxOwned: Int,
    val availableInDungeonShop: Boolean = true,
    val availableInTownShop: Boolean = true
)

@Serializable
enum class RelicRarity {
    COMMON,
    RARE,
    EPIC
}

@Serializable
enum class RelicSlotCategory {
    OFFENSE,
    DEFENSE,
    PROGRESSION
}

@Serializable
data class RelicEffectDelta(
    val xpMultiplierDelta: Double = 0.0,
    val goldMultiplierDelta: Double = 0.0,
    val penaltyMultiplierDelta: Double = 0.0,
    val bossDamageMultiplierDelta: Double = 0.0,
    val attackMultiplierDelta: Double = 0.0,
    val defenseMultiplierDelta: Double = 0.0,
    val critChanceDelta: Double = 0.0,
    val critMultiplierDelta: Double = 0.0,
    val fleeSuccessChanceDelta: Double = 0.0,
    val shrineHealPercentBonus: Int = 0,
    val trapDamagePercentReduction: Int = 0,
    val permadeathGoldFeeRatioDelta: Double = 0.0,
    val revealFullMapForScout: Boolean = false
)

@Serializable
data class RelicDef(
    val relicId: String,
    val name: String,
    val description: String,
    val rarity: RelicRarity,
    val category: RelicSlotCategory,
    val baseShardCost: Int,
    val maxTier: Int = 3,
    val perTierEffect: RelicEffectDelta
)

@Serializable
data class OwnedRelic(
    val relicId: String,
    val tier: Int,
    val acquiredAtEpochMs: Long,
    val lastUpgradedAtEpochMs: Long
)

@Serializable
data class ChestLootRoll(
    val nodeId: String,
    val graphId: String,
    val xpBonus: Int,
    val goldBonus: Int,
    val relicShardsBonus: Int,
    val bonusItemId: String?,
    val referenceId: String
)

/**
 * Editable shop/forging balance and combined hard safety ceilings (`SkillTree + Relics`).
 * Zero real-money IAP, zero direct Bum Time purchases, zero Friction/Curbox bypass.
 */
@Serializable
data class ShopAndRelicConfig(
    val maxEquippedRelics: Int = 3,
    val maxUpgradeTier: Int = 3,
    val upgradeCostMultiplierPerTier: Double = 1.5,
    val mysteryForgeShardCost: Int = DEFAULT_MYSTERY_FORGE_SHARD_COST,
    val salvageRefundRatio: Double = 0.50,
    val maxCombinedShopStockLimit: Int = 20,
    val activeCombatTonicChargesCap: Int = 5,
    val maxXpMultiplier: Double = 1.80,
    val maxGoldMultiplier: Double = 1.80,
    val minPenaltyMultiplier: Double = 0.45,
    val maxBossDamageMultiplier: Double = 2.00,
    val maxAttackMultiplier: Double = 1.95,
    val maxDefenseMultiplier: Double = 1.95,
    val maxCritChance: Double = 0.50,
    val maxCritMultiplier: Double = 2.75,
    val maxFleeSuccessChance: Double = 0.95,
    val maxShrineHealPercent: Int = 60,
    val minTrapDamagePercent: Int = 2,
    val minPermadeathGoldFeeRatio: Double = 0.05
) {
    fun sanitized(): ShopAndRelicConfig = copy(
        maxEquippedRelics = maxEquippedRelics.coerceIn(1, 5),
        maxUpgradeTier = maxUpgradeTier.coerceIn(1, 5),
        upgradeCostMultiplierPerTier = upgradeCostMultiplierPerTier.coerceIn(1.0, 3.0),
        mysteryForgeShardCost = mysteryForgeShardCost.coerceIn(1, 50),
        salvageRefundRatio = salvageRefundRatio.coerceIn(0.1, 1.0),
        maxCombinedShopStockLimit = maxCombinedShopStockLimit.coerceIn(1, 99),
        activeCombatTonicChargesCap = activeCombatTonicChargesCap.coerceIn(1, 20),
        maxXpMultiplier = maxXpMultiplier.coerceIn(1.0, RpgRewardConfig.MAX_MULTIPLIER),
        maxGoldMultiplier = maxGoldMultiplier.coerceIn(1.0, RpgRewardConfig.MAX_MULTIPLIER),
        minPenaltyMultiplier = minPenaltyMultiplier.coerceIn(0.45, 1.0),
        maxBossDamageMultiplier = maxBossDamageMultiplier.coerceIn(1.0, 5.0),
        maxAttackMultiplier = maxAttackMultiplier.coerceIn(1.0, 5.0),
        maxDefenseMultiplier = maxDefenseMultiplier.coerceIn(1.0, 5.0),
        maxCritChance = maxCritChance.coerceIn(0.0, 1.0),
        maxCritMultiplier = maxCritMultiplier.coerceIn(1.0, 4.0),
        maxFleeSuccessChance = maxFleeSuccessChance.coerceIn(0.0, 1.0),
        maxShrineHealPercent = maxShrineHealPercent.coerceIn(0, 100),
        minTrapDamagePercent = minTrapDamagePercent.coerceIn(0, 50),
        minPermadeathGoldFeeRatio = minPermadeathGoldFeeRatio.coerceIn(0.05, 1.0)
    )

    companion object {
        const val DEFAULT_MYSTERY_FORGE_SHARD_COST: Int = 6
    }
}

/**
 * Pure modifier snapshot summed strictly across **equipped** Relics only.
 */
@Serializable
data class RpgRelicModifierSnapshot(
    val xpMultiplierBonus: Double = 0.0,
    val goldMultiplierBonus: Double = 0.0,
    val penaltyMultiplierDelta: Double = 0.0,
    val bossDamageMultiplierBonus: Double = 0.0,
    val attackMultiplierBonus: Double = 0.0,
    val defenseMultiplierBonus: Double = 0.0,
    val critChanceBonus: Double = 0.0,
    val critMultiplierBonus: Double = 0.0,
    val fleeSuccessChanceBonus: Double = 0.0,
    val shrineHealPercentBonus: Int = 0,
    val trapDamagePercentReduction: Int = 0,
    val permadeathGoldFeeRatioDelta: Double = 0.0,
    val revealFullMapForScout: Boolean = false
) {
    companion object {
        val NEUTRAL = RpgRelicModifierSnapshot()
    }
}

/**
 * Pure anti-compound combined modifier snapshot (`SkillTree + Equipped Relics + Scout Charge`).
 * NEVER persist the output of `applyTo*Config(base)` back into another coordinator's base config!
 */
@Serializable
data class RpgCombinedModifierSnapshot(
    val xpMultiplierBonus: Double = 0.0,
    val goldMultiplierBonus: Double = 0.0,
    val penaltyMultiplierDelta: Double = 0.0,
    val bossDamageMultiplierBonus: Double = 0.0,
    val attackMultiplierBonus: Double = 0.0,
    val defenseMultiplierBonus: Double = 0.0,
    val critChanceBonus: Double = 0.0,
    val critMultiplierBonus: Double = 0.0,
    val fleeSuccessChanceBonus: Double = 0.0,
    val shrineHealPercentBonus: Int = 0,
    val trapDamagePercentReduction: Int = 0,
    val permadeathGoldFeeRatioDelta: Double = 0.0,
    val revealFullMapForScout: Boolean = false,
    val ankiMasteryTag: Boolean = false,
    val studyProofMasteryTag: Boolean = false,
    val financeDividendTag: Boolean = false,
    val maxXpMultiplier: Double = 1.80,
    val maxGoldMultiplier: Double = 1.80,
    val minPenaltyMultiplier: Double = 0.45,
    val maxBossDamageMultiplier: Double = 2.00,
    val maxAttackMultiplier: Double = 1.95,
    val maxDefenseMultiplier: Double = 1.95,
    val maxCritChance: Double = 0.50,
    val maxCritMultiplier: Double = 2.75,
    val maxFleeSuccessChance: Double = 0.95,
    val maxShrineHealPercent: Int = 60,
    val minTrapDamagePercent: Int = 2,
    val minPermadeathGoldFeeRatio: Double = 0.05
) {
    fun applyToRewardConfig(base: RpgRewardConfig): RpgRewardConfig {
        val clean = base.sanitized()
        return clean.copy(
            xpMultiplier = (clean.xpMultiplier + xpMultiplierBonus).coerceIn(0.0, maxXpMultiplier),
            goldMultiplier = (clean.goldMultiplier + goldMultiplierBonus).coerceIn(0.0, maxGoldMultiplier),
            penaltyMultiplier = (clean.penaltyMultiplier + penaltyMultiplierDelta).coerceIn(minPenaltyMultiplier, RpgRewardConfig.MAX_MULTIPLIER)
        ).sanitized()
    }

    fun applyToBossConfig(base: BossConfig): BossConfig {
        val clean = base.sanitized()
        return clean.copy(
            damageMultiplier = (clean.damageMultiplier + bossDamageMultiplierBonus).coerceIn(0.1, maxBossDamageMultiplier)
        ).sanitized()
    }

    fun applyToDungeonConfig(base: DungeonConfig): DungeonConfig {
        val clean = base.sanitized()
        return clean.copy(
            shrineHealPercent = (clean.shrineHealPercent + shrineHealPercentBonus).coerceIn(clean.shrineHealPercent, maxShrineHealPercent),
            trapDamagePercent = (clean.trapDamagePercent - trapDamagePercentReduction).coerceIn(minTrapDamagePercent, clean.trapDamagePercent)
        ).sanitized()
    }

    fun applyToCombatConfig(base: CombatConfig): CombatConfig {
        val clean = base.sanitized()
        return clean.copy(
            attackMultiplier = (clean.attackMultiplier + attackMultiplierBonus).coerceIn(0.1, maxAttackMultiplier),
            defenseMultiplier = (clean.defenseMultiplier + defenseMultiplierBonus).coerceIn(0.1, maxDefenseMultiplier),
            critChance = (clean.critChance + critChanceBonus).coerceIn(0.0, maxCritChance),
            critMultiplier = (clean.critMultiplier + critMultiplierBonus).coerceIn(1.0, maxCritMultiplier),
            fleeSuccessChance = (clean.fleeSuccessChance + fleeSuccessChanceBonus).coerceIn(0.0, maxFleeSuccessChance),
            permadeathGoldFeeRatio = (clean.permadeathGoldFeeRatio + permadeathGoldFeeRatioDelta).coerceIn(minPermadeathGoldFeeRatio, 1.0)
        ).sanitized()
    }

    companion object {
        fun neutral(config: ShopAndRelicConfig = ShopAndRelicConfig()): RpgCombinedModifierSnapshot {
            val cfg = config.sanitized()
            return RpgCombinedModifierSnapshot(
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
}

data class ShopAndRelicSnapshot(
    val relicShardsBalance: Int,
    val lastSeenCombatShardBank: Int,
    val inventoryByItemId: Map<String, Int>,
    val ownedRelics: Map<String, OwnedRelic>,
    val equippedRelicIds: Set<String>,
    val maxEquippedRelics: Int,
    val scoutChargesActive: Boolean,
    val combatTonicCharges: Int,
    val openedChestRefs: Int,
    val totalPurchasesCount: Int,
    val totalForgesCount: Int,
    val totalSalvagesCount: Int,
    val relicModifiers: RpgRelicModifierSnapshot
)

data class ConsumableEffectOutcome(
    val hpToRestore: Int = 0,
    val manaToRestore: Int = 0,
    val activatesScout: Boolean = false,
    val addsCombatTonicCharge: Boolean = false
)

sealed interface ShopPurchaseResult {
    data class Purchased(
        val itemId: String,
        val goldSpent: Int,
        val newQuantity: Int,
        val isShardBundleCredited: Boolean
    ) : ShopPurchaseResult

    data object ItemNotFound : ShopPurchaseResult
    data class InventoryFull(val maxOwned: Int) : ShopPurchaseResult
    data class InsufficientGold(val available: Int, val required: Int) : ShopPurchaseResult
    data object Disabled : ShopPurchaseResult
}

sealed interface ConsumableUseResult {
    data class Used(
        val itemId: String,
        val hpRestored: Int,
        val manaRestored: Int,
        val scoutActivated: Boolean,
        val tonicCharged: Boolean,
        val remainingQuantity: Int
    ) : ConsumableUseResult

    data class NotOwned(val itemId: String) : ConsumableUseResult
    data object ItemNotUsable : ConsumableUseResult
    data class NoEffectNeeded(val reason: String) : ConsumableUseResult
    data object Disabled : ConsumableUseResult
}

sealed interface RelicForgeResult {
    data class ForgedNew(
        val relicId: String,
        val shardCost: Int,
        val newTier: Int,
        val newShardBalance: Int
    ) : RelicForgeResult

    data class Upgraded(
        val relicId: String,
        val shardCost: Int,
        val previousTier: Int,
        val newTier: Int,
        val newShardBalance: Int
    ) : RelicForgeResult

    data class SalvagedMaxTier(
        val relicId: String,
        val shardCost: Int,
        val shardsRefunded: Int,
        val newShardBalance: Int
    ) : RelicForgeResult

    data class AlreadyMaxTier(val relicId: String) : RelicForgeResult
    data object RelicNotFound : RelicForgeResult
    data class InsufficientShards(val available: Int, val required: Int) : RelicForgeResult
    data object Disabled : RelicForgeResult
}

sealed interface RelicEquipResult {
    data class Equipped(val relicId: String, val equippedIds: Set<String>) : RelicEquipResult
    data class Unequipped(val relicId: String, val equippedIds: Set<String>) : RelicEquipResult
    data class NotOwned(val relicId: String) : RelicEquipResult
    data class SlotsFull(val maxSlots: Int) : RelicEquipResult
    data object Disabled : RelicEquipResult
}

sealed interface ChestClaimResult {
    data class Claimed(val loot: ChestLootRoll) : ChestClaimResult
    data class AlreadyClaimed(val referenceId: String) : ChestClaimResult
    data object InvalidNodeType : ChestClaimResult
    data object Disabled : ChestClaimResult
}
