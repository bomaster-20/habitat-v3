package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.BossTier
import com.habitat.companion.v3.core.domain.rpg.DefaultBossCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StippleBossGeneratorTest {

    @Test
    fun sameBossAndTier_producesByteIdenticalBlueprint() {
        val first = StippleBossGenerator.generate(
            bossId = "default_act1_w01",
            tier = BossTier.WEEKLY_BOSS,
            elementTag = "ember",
            thumbnailMode = false
        )
        val second = StippleBossGenerator.generate(
            bossId = "default_act1_w01",
            tier = BossTier.WEEKLY_BOSS,
            elementTag = "ember",
            thumbnailMode = false
        )
        assertEquals(first.seed, second.seed)
        assertEquals(first.archetype, second.archetype)
        assertEquals(first.accentKey, second.accentKey)
        assertEquals(first.dots, second.dots)
        assertEquals(first.silhouetteRings, second.silhouetteRings)
        assertEquals(first.coreGlyphPoints, second.coreGlyphPoints)
    }

    @Test
    fun distinctBossIds_produceDistinctSeedsAndBlueprints() {
        val a = StippleBossGenerator.generate("default_act1_w01", BossTier.WEEKLY_BOSS, "ember")
        val b = StippleBossGenerator.generate("default_act1_w02", BossTier.WEEKLY_BOSS, "mist")
        assertNotEquals(a.seed, b.seed)
        assertNotEquals(a.dots, b.dots)
    }

    @Test
    fun allCatalogBosses_stayInBoundsFiniteAndWithinDotBudgets() {
        assertEquals(52, DefaultBossCatalog.defaultBosses.size)
        DefaultBossCatalog.defaultBosses.forEach { boss ->
            val portrait = StippleBossGenerator.generate(
                bossId = boss.bossId,
                tier = boss.baseTier,
                elementTag = boss.elementTag,
                thumbnailMode = false
            )
            assertTrue(portrait.dots.isNotEmpty())
            assertTrue(
                "Portrait dots ${portrait.dots.size} exceeded ${StippleBossGenerator.MAX_PORTRAIT_DOTS}",
                portrait.dots.size <= StippleBossGenerator.MAX_PORTRAIT_DOTS
            )
            portrait.dots.forEach { dot ->
                assertTrue(dot.x.isFinite() && dot.x in 0f..1f)
                assertTrue(dot.y.isFinite() && dot.y in 0f..1f)
                assertTrue(dot.radiusNorm.isFinite() && dot.radiusNorm > 0f)
                assertTrue(dot.alpha.isFinite() && dot.alpha in 0f..1f)
            }

            val thumb = StippleBossGenerator.generate(
                bossId = boss.bossId,
                tier = boss.baseTier,
                elementTag = boss.elementTag,
                thumbnailMode = true
            )
            assertTrue(thumb.dots.isNotEmpty())
            assertTrue(
                "Thumbnail dots ${thumb.dots.size} exceeded ${StippleBossGenerator.MAX_THUMBNAIL_DOTS}",
                thumb.dots.size <= StippleBossGenerator.MAX_THUMBNAIL_DOTS
            )
            thumb.dots.forEach { dot ->
                assertTrue(dot.x.isFinite() && dot.x in 0f..1f)
                assertTrue(dot.y.isFinite() && dot.y in 0f..1f)
            }
        }
    }

    @Test
    fun allFiveBossStates_produceDistinctValidTintOutputs() {
        val tints = StippleBossState.entries.map { state ->
            StippleBossGenerator.stateTintAndAlpha(state, StippleTone.PRIMARY)
        }
        assertEquals(5, tints.size)
        tints.forEach { tint ->
            assertTrue(tint.alphaMultiplier.isFinite() && tint.alphaMultiplier in 0f..1f)
        }
        assertEquals(5, tints.toSet().size)
        assertTrue(StippleBossGenerator.stateTintAndAlpha(StippleBossState.LOW_HP, StippleTone.EMBER_RIM).showLowHpRim)
        assertTrue(StippleBossGenerator.stateTintAndAlpha(StippleBossState.DEFEATED, StippleTone.PRIMARY).showDefeatedSlash)
        assertTrue(StippleBossGenerator.stateTintAndAlpha(StippleBossState.DOWNED_RECOVERY, StippleTone.PRIMARY).useCoolRecoveryTone)
    }

    @Test
    fun fnv1a64_isStableAndSensitiveToInput() {
        assertEquals(
            StippleBossGenerator.fnv1a64("default_act4_w52"),
            StippleBossGenerator.fnv1a64("default_act4_w52")
        )
        assertNotEquals(
            StippleBossGenerator.fnv1a64("default_act4_w51"),
            StippleBossGenerator.fnv1a64("default_act4_w52")
        )
    }
}
