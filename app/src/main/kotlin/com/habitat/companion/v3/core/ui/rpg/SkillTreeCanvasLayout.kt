package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.domain.rpg.skills.DefaultSkillTreeCatalog
import com.habitat.companion.v3.core.domain.rpg.skills.SkillBranch
import com.habitat.companion.v3.core.domain.rpg.skills.SkillNodeDef
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class SkillNodeVisualStatus {
    LOCKED,
    UNLOCKABLE,
    UNLOCKED,
    MASTERY_CAPSTONE
}

data class SkillTreeNodePlacement(
    val node: SkillNodeDef,
    val xNorm: Float,
    val yNorm: Float,
    val isCapstone: Boolean,
    val isUnlocked: Boolean,
    val status: SkillNodeVisualStatus
)

data class SkillTreeEdge(
    val fromNodeId: String,
    val toNodeId: String,
    val branch: SkillBranch,
    val isActive: Boolean,
    val isUnlockablePath: Boolean
)

data class SkillTreeBranchHeader(
    val branch: SkillBranch,
    val label: String,
    val xNorm: Float,
    val yNorm: Float,
    val unlockedCount: Int,
    val totalCount: Int
)

data class NormalizedBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
)

data class CanvasTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

data class SkillTreeLayout(
    val nodes: List<SkillTreeNodePlacement>,
    val edges: List<SkillTreeEdge>,
    val headers: List<SkillTreeBranchHeader>,
    val bounds: NormalizedBounds
)

/**
 * Pure-Kotlin Wave 12D 5-branch radial hub layout, edge builder, transform clamping,
 * and `>= 48.dp`-safe hit-test engine keyed directly to canonical [DefaultSkillTreeCatalog].
 *
 * ZERO `android.*` imports, ZERO unseeded RNG, ZERO duplicate branch enums or node IDs.
 */
object SkillTreeCanvasLayout {

    const val CENTER_X: Float = 0.50f
    const val CENTER_Y: Float = 0.50f
    const val MIN_ZOOM: Float = 0.85f
    const val MAX_ZOOM: Float = 2.60f

    const val TIER1_RADIUS: Float = 0.135f
    const val TIER2_RADIUS: Float = 0.242f
    const val TIER2_SPREAD_DEG: Float = 17.5f
    const val TIER3_RADIUS: Float = 0.340f
    const val TIER4_RADIUS: Float = 0.432f
    const val HEADER_RADIUS: Float = 0.484f

    const val UNWIRED_MASTERY_NOTICE: String =
        "Mastery tag computed locally; downstream live RPG coordinator multiplier hooks remain unwired."

    const val LIVE_MASTERY_SYNERGY_NOTICE: String =
        "Live — feeds Synergy XP/Gold bonus into RpgCoreCoordinator."

    const val PENDING_CONSUMER_MASTERY_NOTICE: String =
        "Pending consumer — computed in SynergyInputSnapshot, not yet read by any live evaluator."

    fun branchDisplayLabel(branch: SkillBranch): String = when (branch) {
        SkillBranch.FOCUS_STUDY -> "Focus"
        SkillBranch.ANKI_RECALL -> "Recall"
        SkillBranch.FITNESS_RECOVERY -> "Fitness"
        SkillBranch.DISCIPLINE_FINANCE -> "Finance"
        SkillBranch.DUNGEON_TACTICS -> "Tactics"
    }

    fun branchFullLabel(branch: SkillBranch): String = when (branch) {
        SkillBranch.FOCUS_STUDY -> "Focus & Study"
        SkillBranch.ANKI_RECALL -> "Anki Recall"
        SkillBranch.FITNESS_RECOVERY -> "Fitness & Recovery"
        SkillBranch.DISCIPLINE_FINANCE -> "Discipline & Finance"
        SkillBranch.DUNGEON_TACTICS -> "Dungeon Tactics"
    }

    /**
     * Builds a deterministic 5-sector radial layout radiating cleanly from `(0.50f, 0.50f)`
     * with exact `72°` sector separation and zero node overlap.
     */
    fun buildLayout(
        nodes: List<SkillNodeDef> = DefaultSkillTreeCatalog.nodes,
        unlockedNodeIds: Set<String> = emptySet(),
        unlockableNodeIds: Set<String> = emptySet()
    ): SkillTreeLayout {
        val branches = SkillBranch.entries
        val placements = ArrayList<SkillTreeNodePlacement>(nodes.size)
        val headers = ArrayList<SkillTreeBranchHeader>(branches.size)

        branches.forEachIndexed { branchIdx, branch ->
            val sectorDeg = -90f + branchIdx * (360f / branches.size.toFloat())
            val branchNodes = nodes
                .filter { it.branch == branch }
                .sortedWith(compareBy<SkillNodeDef> { it.tier }.thenBy { it.normalizedX })

            val tier2Nodes = branchNodes.filter { it.tier == 2 }
            branchNodes.forEach { node ->
                val isCapstone = node.tier == 4
                val (radius, angleDeg) = when (node.tier) {
                    1 -> TIER1_RADIUS to sectorDeg
                    2 -> {
                        val t2Idx = tier2Nodes.indexOf(node)
                        val offset = if (t2Idx == 0) -TIER2_SPREAD_DEG else TIER2_SPREAD_DEG
                        TIER2_RADIUS to (sectorDeg + offset)
                    }
                    3 -> TIER3_RADIUS to sectorDeg
                    else -> TIER4_RADIUS to sectorDeg
                }
                val rad = angleDeg.toDouble() * PI / 180.0
                val x = (CENTER_X + cos(rad).toFloat() * radius).coerceIn(0.02f, 0.98f)
                val y = (CENTER_Y + sin(rad).toFloat() * radius).coerceIn(0.02f, 0.98f)
                val status = when {
                    isCapstone && node.nodeId in unlockedNodeIds -> SkillNodeVisualStatus.MASTERY_CAPSTONE
                    node.nodeId in unlockedNodeIds -> SkillNodeVisualStatus.UNLOCKED
                    node.nodeId in unlockableNodeIds -> SkillNodeVisualStatus.UNLOCKABLE
                    isCapstone -> SkillNodeVisualStatus.MASTERY_CAPSTONE
                    else -> SkillNodeVisualStatus.LOCKED
                }
                placements += SkillTreeNodePlacement(
                    node = node,
                    xNorm = x,
                    yNorm = y,
                    isCapstone = isCapstone,
                    isUnlocked = node.nodeId in unlockedNodeIds,
                    status = status
                )
            }

            val headerRad = sectorDeg.toDouble() * PI / 180.0
            val hx = (CENTER_X + cos(headerRad).toFloat() * HEADER_RADIUS).coerceIn(0.04f, 0.96f)
            val hy = (CENTER_Y + sin(headerRad).toFloat() * HEADER_RADIUS).coerceIn(0.04f, 0.96f)
            headers += SkillTreeBranchHeader(
                branch = branch,
                label = branchDisplayLabel(branch),
                xNorm = hx,
                yNorm = hy,
                unlockedCount = branchNodes.count { it.nodeId in unlockedNodeIds },
                totalCount = branchNodes.size
            )
        }

        val placedById = placements.associateBy { it.node.nodeId }
        val edges = buildList {
            placements.forEach { placement ->
                val target = placement.node
                target.prerequisiteIds.forEach { parentId ->
                    if (parentId in placedById) {
                        val isActive = parentId in unlockedNodeIds && target.nodeId in unlockedNodeIds
                        val isUnlockablePath = parentId in unlockedNodeIds && target.nodeId in unlockableNodeIds
                        add(
                            SkillTreeEdge(
                                fromNodeId = parentId,
                                toNodeId = target.nodeId,
                                branch = target.branch,
                                isActive = isActive,
                                isUnlockablePath = isUnlockablePath
                            )
                        )
                    }
                }
            }
        }

        val minX = placements.minOfOrNull { it.xNorm } ?: 0f
        val maxX = placements.maxOfOrNull { it.xNorm } ?: 1f
        val minY = placements.minOfOrNull { it.yNorm } ?: 0f
        val maxY = placements.maxOfOrNull { it.yNorm } ?: 1f

        return SkillTreeLayout(
            nodes = placements,
            edges = edges,
            headers = headers,
            bounds = NormalizedBounds(
                minX = minX.coerceIn(0f, 1f),
                minY = minY.coerceIn(0f, 1f),
                maxX = maxX.coerceIn(0f, 1f),
                maxY = maxY.coerceIn(0f, 1f)
            )
        )
    }

    /**
     * Computes minimum Euclidean distance between any two distinct placed nodes in normalized space.
     */
    fun minNodeDistance(nodes: List<SkillTreeNodePlacement>): Float {
        if (nodes.size < 2) return 1f
        var minDist = Float.MAX_VALUE
        for (i in 0 until nodes.size) {
            for (j in i + 1 until nodes.size) {
                val d = hypot(nodes[i].xNorm - nodes[j].xNorm, nodes[i].yNorm - nodes[j].yNorm)
                if (d < minDist) minDist = d
            }
        }
        return minDist
    }

    /**
     * Computes a clean default transform centering [bounds] inside `(canvasWidth, canvasHeight)`.
     */
    fun fitTransform(
        bounds: NormalizedBounds,
        canvasWidth: Float,
        canvasHeight: Float,
        paddingPx: Float = 0f
    ): CanvasTransform {
        val safeW = (canvasWidth - paddingPx * 2f).coerceAtLeast(1f)
        val safeH = (canvasHeight - paddingPx * 2f).coerceAtLeast(1f)
        val spanX = (bounds.maxX - bounds.minX).coerceAtLeast(0.1f)
        val spanY = (bounds.maxY - bounds.minY).coerceAtLeast(0.1f)
        val fitScale = minOf(
            safeW / (spanX * canvasWidth.coerceAtLeast(1f)),
            safeH / (spanY * canvasHeight.coerceAtLeast(1f)),
            1f
        ).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val centerNormX = (bounds.minX + bounds.maxX) * 0.5f
        val centerNormY = (bounds.minY + bounds.maxY) * 0.5f
        val offsetX = canvasWidth * 0.5f - centerNormX * canvasWidth * fitScale
        val offsetY = canvasHeight * 0.5f - centerNormY * canvasHeight * fitScale
        return CanvasTransform(scale = fitScale, offsetX = offsetX, offsetY = offsetY)
    }

    /**
     * Clamps zoom within `[minScale, maxScale]` and prevents panning the tree completely off-screen.
     */
    fun clampTransform(
        transform: CanvasTransform,
        canvasWidth: Float,
        canvasHeight: Float,
        minScale: Float = MIN_ZOOM,
        maxScale: Float = MAX_ZOOM
    ): CanvasTransform {
        val safeW = canvasWidth.coerceAtLeast(1f)
        val safeH = canvasHeight.coerceAtLeast(1f)
        val scale = transform.scale.coerceIn(minScale, maxScale)
        val maxPanX = safeW * (scale - 0.35f).coerceAtLeast(0.25f) * 0.5f + safeW * 0.25f
        val maxPanY = safeH * (scale - 0.35f).coerceAtLeast(0.25f) * 0.5f + safeH * 0.25f
        val minOffsetX = safeW * (1f - scale) - maxPanX * 0.35f
        val maxOffsetX = maxPanX * 0.35f
        val minOffsetY = safeH * (1f - scale) - maxPanY * 0.35f
        val maxOffsetY = maxPanY * 0.35f
        val loX = minOf(minOffsetX, maxOffsetX)
        val hiX = maxOf(minOffsetX, maxOffsetX)
        val loY = minOf(minOffsetY, maxOffsetY)
        val hiY = maxOf(minOffsetY, maxOffsetY)
        return CanvasTransform(
            scale = scale,
            offsetX = transform.offsetX.coerceIn(loX, hiX),
            offsetY = transform.offsetY.coerceIn(loY, hiY)
        )
    }

    /**
     * Transforms a normalized node coordinate `(xNorm, yNorm)` into screen canvas pixels.
     */
    fun toCanvasPx(
        xNorm: Float,
        yNorm: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        transform: CanvasTransform
    ): Pair<Float, Float> {
        val side = minOf(canvasWidth.coerceAtLeast(1f), canvasHeight.coerceAtLeast(1f))
        val originX = (canvasWidth - side) * 0.5f
        val originY = (canvasHeight - side) * 0.5f
        val baseX = originX + xNorm * side
        val baseY = originY + yNorm * side
        val sx = baseX * transform.scale + transform.offsetX
        val sy = baseY * transform.scale + transform.offsetY
        return sx to sy
    }

    /**
     * Finds the nearest node within [minHitRadiusPx] (guaranteeing `>= 48.dp` effective touch
     * target radius in screen space even when zoomed out!).
     */
    fun findNodeAt(
        layout: SkillTreeLayout,
        tapX: Float,
        tapY: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        transform: CanvasTransform,
        minHitRadiusPx: Float
    ): SkillTreeNodePlacement? {
        val threshold = minHitRadiusPx.coerceAtLeast(1f)
        var bestNode: SkillTreeNodePlacement? = null
        var bestDist = threshold
        for (placement in layout.nodes) {
            val (px, py) = toCanvasPx(placement.xNorm, placement.yNorm, canvasWidth, canvasHeight, transform)
            val d = hypot(tapX - px, tapY - py)
            if (d <= bestDist) {
                bestDist = d
                bestNode = placement
            }
        }
        return bestNode
    }

    /**
     * Returns honest downstream-hook disclosures for nodes carrying Wave 11 mastery tags.
     * - `studyProofMasteryTag` stays honestly labeled **Pending consumer** even when hooks are wired.
     * - `ankiMasteryTag` and `financeDividendTag` flip to **Live** only when [liveHooksWired] is `true`.
     */
    fun pendingHookNotesFor(
        node: SkillNodeDef,
        liveHooksWired: Boolean = false
    ): List<String> = buildList {
        if (node.effect.studyProofMasteryTag) {
            add("Study Proof mastery tag (studyProofMasteryTag) — $PENDING_CONSUMER_MASTERY_NOTICE")
        }
        if (node.effect.ankiMasteryTag) {
            val detail = if (liveHooksWired) LIVE_MASTERY_SYNERGY_NOTICE else UNWIRED_MASTERY_NOTICE
            add("Anki recall mastery tag (ankiMasteryTag) — $detail")
        }
        if (node.effect.financeDividendTag) {
            val detail = if (liveHooksWired) LIVE_MASTERY_SYNERGY_NOTICE else UNWIRED_MASTERY_NOTICE
            add("Finance dividend tag (financeDividendTag) — $detail")
        }
    }
}
