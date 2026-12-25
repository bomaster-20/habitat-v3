package com.habitat.companion.v3.core.domain.anki

/**
 * Pure-Kotlin nested `::` deck tree builder, group prefix resolver, exact non-double-counted
 * rollup calculator, and Wave 5 exam module-code matcher.
 *
 * Strictly zero Android framework imports and zero ambient wall-clock/timezone calls.
 */
object AnkiDeckTreeBuilder {

    const val DECK_DELIMITER: String = "::"

    fun canonicalizePath(rawName: String): String =
        rawName.split(DECK_DELIMITER)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(DECK_DELIMITER)

    fun isPathInGroup(path: String, groupPrefix: String): Boolean {
        val cleanPath = canonicalizePath(path)
        val cleanPrefix = canonicalizePath(groupPrefix)
        if (cleanPath.isEmpty() || cleanPrefix.isEmpty()) return false
        return cleanPath == cleanPrefix || cleanPath.startsWith("$cleanPrefix$DECK_DELIMITER")
    }

    fun matchModuleCodes(path: String, activeModuleCodes: Set<String>): List<String> {
        if (activeModuleCodes.isEmpty() || path.isBlank()) return emptyList()
        val upperPath = path.uppercase()
        return activeModuleCodes
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .filter { code ->
                val regex = Regex("""(?<![A-Z0-9])${Regex.escape(code)}(?![A-Z0-9])""")
                regex.containsMatchIn(upperPath)
            }
            .sorted()
    }

    fun build(
        rawRows: List<AnkiRawDeckRow>,
        config: AnkiTrackingConfig = AnkiTrackingConfig(),
        activeModuleCodes: Set<String> = emptySet()
    ): AnkiTreeBuildResult {
        val cleanDirectPaths = config.trackedDeckPaths.map(::canonicalizePath).filter { it.isNotEmpty() }.toSet()
        val cleanGroupPrefixes = config.trackedGroupPrefixes.map(::canonicalizePath).filter { it.isNotEmpty() }.toSet()
        val cleanTargets = config.targetByPath.entries
            .mapNotNull { (path, target) ->
                val clean = canonicalizePath(path)
                if (clean.isEmpty()) null else clean to AnkiTargetPreset.normalize(target)
            }
            .toMap()

        // Deduplicate raw rows by canonical path so repeated provider rows never double-count.
        val rowByPath = linkedMapOf<String, AnkiRawDeckRow>()
        for (row in rawRows) {
            val path = canonicalizePath(row.fullName)
            if (path.isEmpty()) continue
            val existing = rowByPath[path]
            if (existing == null || row.safeReviewedToday > existing.safeReviewedToday) {
                rowByPath[path] = row.copy(fullName = path)
            }
        }

        // Collect all nodes including implicit parent folders (deckId = null).
        val allPaths = linkedSetOf<String>()
        for (path in rowByPath.keys) {
            val segments = path.split(DECK_DELIMITER)
            for (depth in 1..segments.size) {
                allPaths += segments.take(depth).joinToString(DECK_DELIMITER)
            }
        }

        val childrenByParent = mutableMapOf<String?, MutableList<String>>()
        for (path in allPaths) {
            val parent = path.substringBeforeLast(DECK_DELIMITER, "").takeIf { it.isNotEmpty() }
            childrenByParent.getOrPut(parent) { mutableListOf() }.add(path)
        }

        val matchedExamPaths = linkedSetOf<String>()
        var trackedDeckCount = 0
        var trackedReviewedToday = 0
        var trackedDueRemaining = 0
        var examDueRemaining = 0
        var examReviewedToday = 0

        // Track unique roots contributing to effective Stage 1 target (zero overlap double-count).
        val trackedTargetRoots = linkedSetOf<String>()

        fun buildNode(path: String, depth: Int): AnkiDeckNode {
            val raw = rowByPath[path]
            val ownNew = raw?.safeDueNew ?: 0
            val ownLearn = raw?.safeDueLearn ?: 0
            val ownReview = raw?.safeDueReview ?: 0
            val ownReviewed = raw?.safeReviewedToday ?: 0

            val isDirectlyTracked = path in cleanDirectPaths
            val isGroupTracked = path in cleanGroupPrefixes
            val isTrackedViaParentGroup = cleanGroupPrefixes.any { prefix ->
                prefix != path && isPathInGroup(path, prefix)
            }
            val isEffectivelyTracked = isDirectlyTracked || isGroupTracked || isTrackedViaParentGroup

            // Determine top-most tracked root for target summation without double-counting nested selections.
            val hasTrackedAncestor = run {
                val segs = path.split(DECK_DELIMITER)
                (1 until segs.size).any { i ->
                    val ancestor = segs.take(i).joinToString(DECK_DELIMITER)
                    ancestor in cleanDirectPaths || ancestor in cleanGroupPrefixes
                }
            }
            if ((isDirectlyTracked || isGroupTracked) && !hasTrackedAncestor) {
                trackedTargetRoots += path
            }

            val matchedCodes = matchModuleCodes(path, activeModuleCodes)
            if (raw != null) {
                if (isEffectivelyTracked) {
                    trackedDeckCount++
                    trackedReviewedToday += ownReviewed
                    trackedDueRemaining += raw.dueTotal
                }
                if (matchedCodes.isNotEmpty()) {
                    matchedExamPaths += path
                    examDueRemaining += raw.dueTotal
                    examReviewedToday += ownReviewed
                }
            }

            val childNodes = childrenByParent[path]
                .orEmpty()
                .sortedWith(String.CASE_INSENSITIVE_ORDER)
                .map { childPath -> buildNode(childPath, depth + 1) }

            val subNew = ownNew + childNodes.sumOf { it.subtreeDueNew }
            val subLearn = ownLearn + childNodes.sumOf { it.subtreeDueLearn }
            val subReview = ownReview + childNodes.sumOf { it.subtreeDueReview }
            val subReviewed = ownReviewed + childNodes.sumOf { it.subtreeReviewedToday }

            val segmentName = path.substringAfterLast(DECK_DELIMITER)
            return AnkiDeckNode(
                pathKey = path,
                segmentName = segmentName,
                depth = depth,
                deckId = raw?.deckId,
                ownDueNew = ownNew,
                ownDueLearn = ownLearn,
                ownDueReview = ownReview,
                ownReviewedToday = ownReviewed,
                subtreeDueNew = subNew,
                subtreeDueLearn = subLearn,
                subtreeDueReview = subReview,
                subtreeDueTotal = subNew + subLearn + subReview,
                subtreeReviewedToday = subReviewed,
                isDirectlyTracked = isDirectlyTracked,
                isTrackedViaParentGroup = isTrackedViaParentGroup,
                isEffectivelyTracked = isEffectivelyTracked,
                isGroupTracked = isGroupTracked,
                assignedTarget = cleanTargets[path],
                matchedModuleCodes = matchedCodes,
                children = childNodes
            )
        }

        val rootNodes = childrenByParent[null]
            .orEmpty()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .map { rootPath -> buildNode(rootPath, depth = 0) }

        val effectiveTarget = if (trackedTargetRoots.isEmpty()) {
            AnkiTargetPreset.normalize(config.defaultDailyTarget)
        } else {
            trackedTargetRoots.sumOf { rootPath ->
                cleanTargets[rootPath] ?: AnkiTargetPreset.normalize(config.defaultDailyTarget)
            }.coerceAtLeast(1)
        }

        val reviewShieldReady = activeModuleCodes.isNotEmpty() &&
            matchedExamPaths.isNotEmpty() &&
            examReviewedToday > 0 &&
            examDueRemaining == 0

        return AnkiTreeBuildResult(
            rootNodes = rootNodes,
            trackedDeckCount = trackedDeckCount,
            trackedReviewedToday = trackedReviewedToday,
            trackedDueRemaining = trackedDueRemaining,
            examMatchSummary = AnkiExamMatchSummary(
                activeModuleCodes = activeModuleCodes.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.toSortedSet(),
                matchedDeckPaths = matchedExamPaths,
                examDueRemaining = examDueRemaining,
                examReviewedToday = examReviewedToday,
                reviewShieldReady = reviewShieldReady
            ),
            effectiveStage1Target = effectiveTarget
        )
    }
}
