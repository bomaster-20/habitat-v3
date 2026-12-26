package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillBranch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillTreeCanvasLayoutTest {

    @Test
    fun layout_containsAllFiveBranchesAndEveryCatalogNodeExactlyOnce() {
        val layout = SkillTreeCanvasLayout.buildLayout(
            nodes = DefaultSkillTreeCatalog.nodes,
            unlockedNodeIds = setOf("focus_t1_anchor"),
            unlockableNodeIds = setOf("focus_t2_deep_block", "focus_t2_proof_rigor")
        )
        assertEquals(5, layout.headers.size)
        assertEquals(SkillBranch.entries.toSet(), layout.headers.map { it.branch }.toSet())
        assertEquals(DefaultSkillTreeCatalog.nodes.size, layout.nodes.size)
        assertEquals(
            DefaultSkillTreeCatalog.nodes.map { it.nodeId }.toSet(),
            layout.nodes.map { it.node.nodeId }.toSet()
        )
        val anchor = layout.nodes.first { it.node.nodeId == "focus_t1_anchor" }
        assertTrue(anchor.isUnlocked)
        assertEquals(SkillNodeVisualStatus.UNLOCKED, anchor.status)
        val capstone = layout.nodes.first { it.node.nodeId == "focus_t4_iron_monk" }
        assertTrue(capstone.isCapstone)
        assertEquals(SkillNodeVisualStatus.MASTERY_CAPSTONE, capstone.status)
    }

    @Test
    fun layoutEdges_referenceOnlyValidPlacedNodesAndStayCollisionFree() {
        val layout = SkillTreeCanvasLayout.buildLayout()
        val placedIds = layout.nodes.map { it.node.nodeId }.toSet()
        assertTrue(layout.edges.isNotEmpty())
        layout.edges.forEach { edge ->
            assertTrue("Missing fromNodeId ${edge.fromNodeId}", edge.fromNodeId in placedIds)
            assertTrue("Missing toNodeId ${edge.toNodeId}", edge.toNodeId in placedIds)
        }
        layout.nodes.forEach { p ->
            assertTrue(p.xNorm.isFinite() && p.xNorm in 0f..1f)
            assertTrue(p.yNorm.isFinite() && p.yNorm in 0f..1f)
        }
        val minDist = SkillTreeCanvasLayout.minNodeDistance(layout.nodes)
        assertTrue("Nodes crowded: minNodeDistance=$minDist", minDist > 0.08f)
    }

    @Test
    fun findNodeAt_hitsNodeAcrossZoomedOutAndPannedTransforms() {
        val layout = SkillTreeCanvasLayout.buildLayout()
        val target = layout.nodes.first { it.node.nodeId == "focus_t1_anchor" }
        val width = 900f
        val height = 760f
        val transform = SkillTreeCanvasLayout.clampTransform(
            transform = CanvasTransform(scale = 0.85f, offsetX = 48f, offsetY = -32f),
            canvasWidth = width,
            canvasHeight = height
        )
        val (px, py) = SkillTreeCanvasLayout.toCanvasPx(target.xNorm, target.yNorm, width, height, transform)
        val minHitRadius = 48f

        val directHit = SkillTreeCanvasLayout.findNodeAt(layout, px, py, width, height, transform, minHitRadius)
        assertNotNull(directHit)
        assertEquals(target.node.nodeId, directHit?.node?.nodeId)

        // Offset within 48px tolerance still hits target
        val edgeHit = SkillTreeCanvasLayout.findNodeAt(layout, px + 36f, py, width, height, transform, minHitRadius)
        assertNotNull(edgeHit)
        assertEquals(target.node.nodeId, edgeHit?.node?.nodeId)

        // Far corner outside tolerance returns null
        val miss = SkillTreeCanvasLayout.findNodeAt(layout, -500f, -500f, width, height, transform, minHitRadius)
        assertNull(miss)
    }

    @Test
    fun clampTransform_andFitTransform_keepTreeReachableAndBounded() {
        val layout = SkillTreeCanvasLayout.buildLayout()
        val width = 1000f
        val height = 800f

        val tooSmall = SkillTreeCanvasLayout.clampTransform(CanvasTransform(0.1f, -99_999f, 99_999f), width, height)
        assertEquals(SkillTreeCanvasLayout.MIN_ZOOM, tooSmall.scale, 0.0001f)
        assertTrue(tooSmall.offsetX > -10_000f && tooSmall.offsetY < 10_000f)

        val tooBig = SkillTreeCanvasLayout.clampTransform(CanvasTransform(9.9f, 99_999f, -99_999f), width, height)
        assertEquals(SkillTreeCanvasLayout.MAX_ZOOM, tooBig.scale, 0.0001f)
        assertTrue(tooBig.offsetX < 10_000f && tooBig.offsetY > -10_000f)

        val fit = SkillTreeCanvasLayout.fitTransform(layout.bounds, width, height, paddingPx = 24f)
        assertTrue(fit.scale in SkillTreeCanvasLayout.MIN_ZOOM..SkillTreeCanvasLayout.MAX_ZOOM)
        assertTrue(fit.offsetX.isFinite() && fit.offsetY.isFinite())
    }

    @Test
    fun pendingHookNotes_discloseMasteryTagsHonestly() {
        val studyNode = DefaultSkillTreeCatalog.nodes.first { it.effect.studyProofMasteryTag }
        val ankiNode = DefaultSkillTreeCatalog.nodes.first { it.effect.ankiMasteryTag }
        val finNode = DefaultSkillTreeCatalog.nodes.first { it.effect.financeDividendTag }
        val plainNode = DefaultSkillTreeCatalog.nodes.first {
            !it.effect.studyProofMasteryTag && !it.effect.ankiMasteryTag && !it.effect.financeDividendTag
        }

        assertTrue(SkillTreeCanvasLayout.pendingHookNotesFor(studyNode).any { it.contains("studyProofMasteryTag") && it.contains("Pending consumer") })
        assertTrue(SkillTreeCanvasLayout.pendingHookNotesFor(ankiNode).any { it.contains("ankiMasteryTag") && it.contains("unwired", ignoreCase = true) })
        assertTrue(SkillTreeCanvasLayout.pendingHookNotesFor(finNode).any { it.contains("financeDividendTag") && it.contains("unwired", ignoreCase = true) })
        assertTrue(SkillTreeCanvasLayout.pendingHookNotesFor(plainNode).isEmpty())

        assertTrue(
            SkillTreeCanvasLayout.pendingHookNotesFor(studyNode, liveHooksWired = true)
                .any { it.contains("studyProofMasteryTag") && it.contains("Pending consumer") }
        )
        assertTrue(
            SkillTreeCanvasLayout.pendingHookNotesFor(ankiNode, liveHooksWired = true)
                .any { it.contains("ankiMasteryTag") && it.contains("Live —") }
        )
        assertTrue(
            SkillTreeCanvasLayout.pendingHookNotesFor(finNode, liveHooksWired = true)
                .any { it.contains("financeDividendTag") && it.contains("Live —") }
        )
    }
}
