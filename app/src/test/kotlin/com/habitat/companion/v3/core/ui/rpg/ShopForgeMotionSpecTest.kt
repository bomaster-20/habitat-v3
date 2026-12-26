package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.shop.RelicEquipResult
import com.habitat.companion.v3.core.domain.rpg.shop.RelicForgeResult
import com.habitat.companion.v3.core.domain.rpg.shop.ShopPurchaseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopForgeMotionSpecTest {

    @Test
    fun sparksAreDeterministicAndStrictlyCapped() {
        val first = ShopForgeMotionSpec.generateSparkBlueprints(
            relicId = "focus_prism",
            kind = ForgeBeatKind.UPGRADED,
            sequenceId = 7,
            requestedCount = 999
        )
        val second = ShopForgeMotionSpec.generateSparkBlueprints(
            relicId = "focus_prism",
            kind = ForgeBeatKind.UPGRADED,
            sequenceId = 7,
            requestedCount = 999
        )

        assertEquals(ShopForgeMotionSpec.MAX_FORGE_SPARKS, first.size)
        assertEquals(first, second)
    }

    @Test
    fun reducedMotionCollapsesDurationsSparksAndPopScale() {
        assertEquals(0L, ShopForgeMotionSpec.effectiveDurationMs(760L, reducedMotion = true))
        assertEquals(1f, ShopForgeMotionSpec.receiptPopScale(0.15f, reducedMotion = true), 0.0001f)
        assertEquals(1f, ShopForgeMotionSpec.anvilHammerDropFraction(0.1f, reducedMotion = true), 0.0001f)

        val beat = ShopForgeMotionSpec.mapForgeResultToBeat(
            result = RelicForgeResult.ForgedNew("focus_prism", shardCost = 4, newTier = 1, newShardBalance = 8),
            relicNameResolver = { "Focus Prism" },
            sequenceId = 3,
            reducedMotion = true
        )
        assertEquals(0L, beat.durationMs)
        assertEquals(0, beat.hitImpactTriggerKey)
        assertTrue(beat.sparks.isEmpty())
        assertTrue(beat.announcementText.contains("Focus Prism"))
    }

    @Test
    fun forgeResultMappingDistinguishesNewUpgradeSalvageAndNoChange() {
        val newBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
            result = RelicForgeResult.ForgedNew("r1", 4, 1, 10),
            relicNameResolver = { "Amulet" },
            sequenceId = 1,
            reducedMotion = false
        )
        val upgradeBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
            result = RelicForgeResult.Upgraded("r1", 6, 1, 2, 4),
            relicNameResolver = { "Amulet" },
            sequenceId = 2,
            reducedMotion = false
        )
        val salvageBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
            result = RelicForgeResult.SalvagedMaxTier("r1", 6, 3, 7),
            relicNameResolver = { "Amulet" },
            sequenceId = 3,
            reducedMotion = false
        )
        val noChangeBeat = ShopForgeMotionSpec.mapForgeResultToBeat(
            result = RelicForgeResult.InsufficientShards(available = 2, required = 6),
            relicNameResolver = { "Amulet" },
            sequenceId = 4,
            reducedMotion = false
        )

        assertEquals(ForgeBeatKind.FORGED_NEW, newBeat.kind)
        assertEquals(ForgeBeatKind.UPGRADED, upgradeBeat.kind)
        assertEquals(ForgeBeatKind.SALVAGED_MAX_TIER, salvageBeat.kind)
        assertEquals(ForgeBeatKind.NO_CHANGE, noChangeBeat.kind)
        assertEquals(0, salvageBeat.hitImpactTriggerKey)
        assertEquals(0, noChangeBeat.hitImpactTriggerKey)
        assertTrue(noChangeBeat.sparks.isEmpty())
        assertNull(noChangeBeat.deltaLabel)
    }

    @Test
    fun purchaseAndEquipReceiptsPreserveExactGoldDeltaAndMessages() {
        val bought = ShopForgeMotionSpec.mapPurchaseResultToReceipt(
            result = ShopPurchaseResult.Purchased("heal_potion", goldSpent = 25, newQuantity = 2, isShardBundleCredited = false),
            itemName = "Field Tonic",
            sequenceId = 1,
            reducedMotion = false
        )
        val rejected = ShopForgeMotionSpec.mapPurchaseResultToReceipt(
            result = ShopPurchaseResult.InsufficientGold(available = 10, required = 25),
            itemName = "Field Tonic",
            sequenceId = 2,
            reducedMotion = false
        )
        val equipped = ShopForgeMotionSpec.mapEquipResultToReceipt(
            result = RelicEquipResult.Equipped("r1", setOf("r1")),
            relicName = "Sun Dial",
            sequenceId = 3,
            reducedMotion = false
        )

        assertEquals(ShopReceiptKind.PURCHASED, bought.kind)
        assertEquals("-25 Gold", bought.goldDeltaLabel)
        assertEquals(ShopReceiptKind.REJECTED, rejected.kind)
        assertNull(rejected.goldDeltaLabel)
        assertEquals(ShopReceiptKind.EQUIPPED, equipped.kind)
    }

    @Test
    fun sparkEvaluationIsSilentUnderReducedMotionAndBoundedDuringFlight() {
        val sparks = ShopForgeMotionSpec.generateSparkBlueprints("r1", ForgeBeatKind.FORGED_NEW, sequenceId = 9)
        assertTrue(sparks.isNotEmpty())
        val hidden = ShopForgeMotionSpec.evaluateSparkAt(sparks.first(), progress = 0.4f, reducedMotion = true)
        assertEquals(0f, hidden.alpha, 0.0001f)
        val active = ShopForgeMotionSpec.evaluateSparkAt(sparks.first(), progress = 0.35f, reducedMotion = false)
        assertTrue(active.alpha in 0f..1f)
        val done = ShopForgeMotionSpec.evaluateSparkAt(sparks.first(), progress = 1f, reducedMotion = false)
        assertEquals(0f, done.alpha, 0.0001f)
    }
}
