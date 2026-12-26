package com.habitat.companion.v3.core.domain.rpg.shop

/**
 * Original, non-copyrighted Wave 10F shop items (6) and forgeable relics (9).
 * Zero franchise IP names, zero pay-to-win items, zero Bum Time purchases.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object DefaultShopAndRelicCatalog {

    val shopItems: List<ShopItemDef> = listOf(
        ShopItemDef(
            itemId = "item_hp_potion",
            name = "HP Potion",
            description = "Restores 40% of max HP.",
            kind = ShopItemKind.CONSUMABLE_HEAL,
            goldCost = 25,
            effectValue = 40,
            maxOwned = 5
        ),
        ShopItemDef(
            itemId = "item_mana_draught",
            name = "Mana Draught",
            description = "Restores 50% of max Mana.",
            kind = ShopItemKind.CONSUMABLE_MANA,
            goldCost = 20,
            effectValue = 50,
            maxOwned = 5
        ),
        ShopItemDef(
            itemId = "item_full_elixir",
            name = "Iron Tonic Elixir",
            description = "Restores 60% HP and 60% Mana.",
            kind = ShopItemKind.CONSUMABLE_FULL_RESTORE,
            goldCost = 55,
            effectValue = 60,
            maxOwned = 3
        ),
        ShopItemDef(
            itemId = "item_scout_torch",
            name = "Cartographer Torch",
            description = "Reveals the current dungeon floor fog-of-war.",
            kind = ShopItemKind.UTILITY_SCOUT_CHARGE,
            goldCost = 30,
            effectValue = 1,
            maxOwned = 3
        ),
        ShopItemDef(
            itemId = "item_combat_tonic",
            name = "Whetstone Oil",
            description = "Banks +1 combat tonic charge for upcoming synergy boosts.",
            kind = ShopItemKind.UTILITY_COMBAT_TONIC,
            goldCost = 35,
            effectValue = 1,
            maxOwned = 5
        ),
        ShopItemDef(
            itemId = "item_shard_pouch",
            name = "Raw Shard Pouch",
            description = "Instantly converts virtual Gold into +3 Relic Shards.",
            kind = ShopItemKind.RELIC_SHARD_BUNDLE,
            goldCost = 60,
            effectValue = 3,
            maxOwned = 1
        )
    )

    val relics: List<RelicDef> = listOf(
        // COMMON (4 shards)
        RelicDef(
            relicId = "rel_amber_vial",
            name = "Amber Vial",
            description = "Deepens shrine recovery and softens dungeon traps.",
            rarity = RelicRarity.COMMON,
            category = RelicSlotCategory.DEFENSE,
            baseShardCost = 4,
            perTierEffect = RelicEffectDelta(shrineHealPercentBonus = 4, trapDamagePercentReduction = 1)
        ),
        RelicDef(
            relicId = "rel_steady_compass",
            name = "Steady Compass",
            description = "Steady pace yields bonus XP and safer escapes.",
            rarity = RelicRarity.COMMON,
            category = RelicSlotCategory.PROGRESSION,
            baseShardCost = 4,
            perTierEffect = RelicEffectDelta(xpMultiplierDelta = 0.03, fleeSuccessChanceDelta = 0.04)
        ),
        RelicDef(
            relicId = "rel_ironbound_signet",
            name = "Ironbound Signet",
            description = "Reinforces strikes in dungeons and against weekly bosses.",
            rarity = RelicRarity.COMMON,
            category = RelicSlotCategory.OFFENSE,
            baseShardCost = 4,
            perTierEffect = RelicEffectDelta(attackMultiplierDelta = 0.04, bossDamageMultiplierDelta = 0.03)
        ),
        // RARE (7 shards)
        RelicDef(
            relicId = "rel_chalk_dust_compass",
            name = "Chalk-Dust Compass",
            description = "Reveals dungeon fog-of-war and boosts virtual Gold earned.",
            rarity = RelicRarity.RARE,
            category = RelicSlotCategory.PROGRESSION,
            baseShardCost = 7,
            perTierEffect = RelicEffectDelta(revealFullMapForScout = true, goldMultiplierDelta = 0.04)
        ),
        RelicDef(
            relicId = "rel_echoing_metronome",
            name = "Echoing Metronome",
            description = "Sharpens critical timing and boss damage.",
            rarity = RelicRarity.RARE,
            category = RelicSlotCategory.OFFENSE,
            baseShardCost = 7,
            perTierEffect = RelicEffectDelta(
                critChanceDelta = 0.03,
                critMultiplierDelta = 0.08,
                bossDamageMultiplierDelta = 0.04
            )
        ),
        RelicDef(
            relicId = "rel_threshold_lantern",
            name = "Threshold Lantern",
            description = "Raises defense and softens virtual 48h permadeath Gold fees.",
            rarity = RelicRarity.RARE,
            category = RelicSlotCategory.DEFENSE,
            baseShardCost = 7,
            perTierEffect = RelicEffectDelta(defenseMultiplierDelta = 0.05, permadeathGoldFeeRatioDelta = -0.02)
        ),
        // EPIC (10 shards)
        RelicDef(
            relicId = "rel_sunlit_hourglass",
            name = "Sunlit Hourglass",
            description = "Amplifies XP/Gold and trims virtual RPG penalties slightly.",
            rarity = RelicRarity.EPIC,
            category = RelicSlotCategory.PROGRESSION,
            baseShardCost = 10,
            perTierEffect = RelicEffectDelta(
                xpMultiplierDelta = 0.06,
                goldMultiplierDelta = 0.05,
                penaltyMultiplierDelta = -0.03
            )
        ),
        RelicDef(
            relicId = "rel_onyx_bookmark",
            name = "Onyx Bookmark",
            description = "Balances combat attack, boss damage, and critical precision.",
            rarity = RelicRarity.EPIC,
            category = RelicSlotCategory.OFFENSE,
            baseShardCost = 10,
            perTierEffect = RelicEffectDelta(
                attackMultiplierDelta = 0.06,
                bossDamageMultiplierDelta = 0.07,
                critChanceDelta = 0.03
            )
        ),
        RelicDef(
            relicId = "rel_gilded_ledger",
            name = "Gilded Ledger",
            description = "Fortifies defense, Gold yield, and virtual fee cushion.",
            rarity = RelicRarity.EPIC,
            category = RelicSlotCategory.DEFENSE,
            baseShardCost = 10,
            perTierEffect = RelicEffectDelta(
                defenseMultiplierDelta = 0.06,
                goldMultiplierDelta = 0.06,
                permadeathGoldFeeRatioDelta = -0.03
            )
        )
    )

    private val forbiddenWords = listOf("bum time", "time bank", "buy minutes", "iap", "real money")

    fun validateCatalogInvariants(
        items: List<ShopItemDef> = shopItems,
        relicDefs: List<RelicDef> = relics
    ): List<String> {
        val errors = mutableListOf<String>()
        if (items.size != 6) errors += "Expected 6 shop items, found ${items.size}."
        if (relicDefs.size != 9) errors += "Expected 9 relics, found ${relicDefs.size}."

        val itemIds = mutableSetOf<String>()
        items.forEach { item ->
            if (item.itemId.isBlank()) errors += "Blank itemId."
            if (!itemIds.add(item.itemId)) errors += "Duplicate itemId '${item.itemId}'."
            if (item.goldCost <= 0) errors += "Item '${item.itemId}' has non-positive goldCost."
            if (item.effectValue <= 0) errors += "Item '${item.itemId}' has non-positive effectValue."
            if (item.maxOwned <= 0) errors += "Item '${item.itemId}' has non-positive maxOwned."
            val lower = "${item.name} ${item.description}".lowercase()
            forbiddenWords.forEach { bad ->
                if (lower.contains(bad)) errors += "Item '${item.itemId}' mentions forbidden term '$bad'."
            }
        }

        val relicIds = mutableSetOf<String>()
        relicDefs.forEach { relic ->
            if (relic.relicId.isBlank()) errors += "Blank relicId."
            if (!relicIds.add(relic.relicId)) errors += "Duplicate relicId '${relic.relicId}'."
            if (relic.baseShardCost <= 0) errors += "Relic '${relic.relicId}' has non-positive baseShardCost."
            if (relic.maxTier !in 1..5) errors += "Relic '${relic.relicId}' has out-of-range maxTier ${relic.maxTier}."
            val lower = "${relic.name} ${relic.description}".lowercase()
            forbiddenWords.forEach { bad ->
                if (lower.contains(bad)) errors += "Relic '${relic.relicId}' mentions forbidden term '$bad'."
            }
        }
        return errors
    }
}
