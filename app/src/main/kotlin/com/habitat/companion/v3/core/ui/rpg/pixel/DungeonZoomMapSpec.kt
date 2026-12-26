package com.habitat.companion.v3.core.ui.rpg.pixel

import com.habitat.companion.v3.core.domain.rpg.DungeonNodeType as LegacyDungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType as CanonicalDungeonNodeType
import kotlin.math.hypot

/**
 * Pure-Kotlin Wave 12G mode, zoom/pan, hit-testing, and fog-of-war visibility spec governing
 * `ROOM_VIEW <-> FLOOR_MAP_OVERVIEW` transitions without spoiling unrevealed rooms.
 *
 * Zero Android SDK imports, zero non-deterministic generators, zero clock reads.
 */
enum class DungeonDisplayMode {
    ROOM_VIEW,
    FLOOR_MAP_OVERVIEW
}

enum class DungeonNodeVisibility {
    CURRENT,
    VISITED,
    REACHABLE,
    LOCKED_VISIBLE,
    FOG_SHROUDED
}

data class MapTransformState(
    val zoom: Float,
    val panX: Float,
    val panY: Float
)

data class PositionedDungeonNode(
    val nodeId: String,
    val centerX: Float,
    val centerY: Float
)

object DungeonZoomMapSpec {

    const val MAX_ZOOM_TRANSITION_MS: Long = 320L
    const val MIN_MAP_ZOOM: Float = 0.85f
    const val MAX_MAP_ZOOM: Float = 2.40f

    fun toggleMode(current: DungeonDisplayMode): DungeonDisplayMode = when (current) {
        DungeonDisplayMode.ROOM_VIEW -> DungeonDisplayMode.FLOOR_MAP_OVERVIEW
        DungeonDisplayMode.FLOOR_MAP_OVERVIEW -> DungeonDisplayMode.ROOM_VIEW
    }

    fun effectiveTransitionMs(reducedMotion: Boolean): Long =
        if (reducedMotion) 0L else MAX_ZOOM_TRANSITION_MS

    fun clampTransform(
        zoom: Float,
        panX: Float,
        panY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): MapTransformState {
        val safeZoom = zoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
        val maxPanX = ((viewportWidthPx.coerceAtLeast(1f) * (safeZoom - 1f)).coerceAtLeast(0f)) * 0.65f + 48f
        val maxPanY = ((viewportHeightPx.coerceAtLeast(1f) * (safeZoom - 1f)).coerceAtLeast(0f)) * 0.65f + 48f
        return MapTransformState(
            zoom = safeZoom,
            panX = panX.coerceIn(-maxPanX, maxPanX),
            panY = panY.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Strict fog-of-war visibility classifier preventing deep-layer spoilers.
     * Any room that is not current, visited, reachable, or within the immediate next layer
     * resolves strictly to [DungeonNodeVisibility.FOG_SHROUDED].
     */
    fun resolveNodeVisibility(
        nodeId: String,
        nodeLayer: Int,
        currentNodeId: String,
        currentLayer: Int,
        visitedIds: Set<String>,
        reachableIds: Set<String>
    ): DungeonNodeVisibility = when {
        nodeId == currentNodeId -> DungeonNodeVisibility.CURRENT
        nodeId in visitedIds -> DungeonNodeVisibility.VISITED
        nodeId in reachableIds -> DungeonNodeVisibility.REACHABLE
        nodeLayer <= currentLayer + 1 -> DungeonNodeVisibility.LOCKED_VISIBLE
        else -> DungeonNodeVisibility.FOG_SHROUDED
    }

    /**
     * Minimum-48dp-safe hit testing honoring zoom without shrinking effective touch targets.
     */
    fun findDungeonNodeAt(
        tapX: Float,
        tapY: Float,
        positions: List<PositionedDungeonNode>,
        minHitRadiusPx: Float
    ): PositionedDungeonNode? {
        val safeRadius = minHitRadiusPx.coerceAtLeast(1f)
        var best: PositionedDungeonNode? = null
        var bestDist = Float.MAX_VALUE
        for (pos in positions) {
            val d = hypot(tapX - pos.centerX, tapY - pos.centerY)
            if (d <= safeRadius && d < bestDist) {
                best = pos
                bestDist = d
            }
        }
        return best
    }

    /**
     * Bridges legacy Slice 5C `rpg.DungeonNodeType` onto Wave 10C canonical
     * `rpg.dungeon.DungeonNodeType` so Wave 12F's atlas is reused with zero duplicate enums.
     */
    fun toCanonicalNodeType(legacy: LegacyDungeonNodeType): CanonicalDungeonNodeType = when (legacy) {
        LegacyDungeonNodeType.START -> CanonicalDungeonNodeType.START
        LegacyDungeonNodeType.TASK_ROOM -> CanonicalDungeonNodeType.COMBAT
        LegacyDungeonNodeType.LOOT_CACHE -> CanonicalDungeonNodeType.TREASURE_CHEST
        LegacyDungeonNodeType.CRIT_SHRINE -> CanonicalDungeonNodeType.SHRINE_REST
        LegacyDungeonNodeType.REST_CAMP -> CanonicalDungeonNodeType.SHRINE_REST
        LegacyDungeonNodeType.STORY_BEACON -> CanonicalDungeonNodeType.CRITTER
        LegacyDungeonNodeType.WEEKLY_BOSS -> CanonicalDungeonNodeType.ACT_BOSS_GATE
    }
}
